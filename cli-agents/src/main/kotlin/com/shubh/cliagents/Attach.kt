package com.shubh.cliagents

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

// ---- Files / photos attached to the next message -----------------------------------------------------

class Attachment(val file: File, val isImage: Boolean) {
    val name: String get() = file.name
}

/** A file after it was copied into the project, so the agent can read it under /workspace. */
class StagedFile(val name: String, val workspacePath: String, val file: File, val isImage: Boolean, val mime: String)

object Attachments {
    /** What is waiting to be sent with the next message. */
    val items = mutableStateListOf<Attachment>()

    private const val FOLDER = ".cli-attachments"

    fun add(f: File) {
        if (items.none { it.file == f }) items.add(Attachment(f, isImageName(f.name)))
    }

    fun remove(a: Attachment) {
        items.remove(a)
    }

    fun clear() {
        items.clear()
    }

    fun isImageName(name: String): Boolean = mimeOf(name).startsWith("image/")

    fun mimeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "pdf" -> "application/pdf"
        "txt", "md", "kt", "java", "xml", "json", "log", "html", "css", "js" -> "text/plain"
        else -> "application/octet-stream"
    }

    /** Copies the files into `<project>/.cli-attachments`. Call off the UI thread. */
    fun stage(project: String, files: List<Attachment>): List<StagedFile> {
        val dir = File(project, FOLDER)
        dir.mkdirs()
        val out = ArrayList<StagedFile>()
        for (a in files) {
            try {
                val safe = a.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                var target = File(dir, safe)
                if (target.exists()) target = File(dir, "${System.currentTimeMillis()}_$safe")
                a.file.copyTo(target, overwrite = true)
                out.add(StagedFile(a.name, "/workspace/$FOLDER/${target.name}", target, a.isImage, mimeOf(a.name)))
            } catch (e: Exception) {
                Runner.append("[attach] could not copy ${a.name}: ${e.message ?: e.javaClass.simpleName}")
            }
        }
        return out
    }
}

// ---- Run one short command in the Ubuntu rootfs and return its output -------------------------------

internal object Cli {
    private val ansi = Regex("\u001B\\[[0-9;?]*[ -/]*[@-~]")

    /** Blocks. Never call it on the UI thread. */
    fun run(command: String, timeoutSec: Long = 90): String {
        val out = StringBuffer()
        val latch = CountDownLatch(1)
        val listener = object : ProcessListener {
            override fun onOutput(data: String) {
                out.append(data)
            }

            override fun onError(data: String) {
                out.append(data)
            }

            override fun onExit(code: Int) {
                latch.countDown()
            }
        }
        val h = Runner.start(
            command = listOf("/bin/bash", "-lc", command),
            cwd = "/root",
            bindProject = null,
            mergeStderr = true,
            extraEnv = emptyMap(),
            listener = listener,
        ) ?: return out.toString().ifBlank { "Could not start. See the terminal log." }
        if (!latch.await(timeoutSec, TimeUnit.SECONDS)) {
            h.kill()
            out.append("\n[timed out after ${timeoutSec}s]")
        }
        return ansi.replace(out.toString(), "").trim()
    }
}

// ---- Models that OpenCode knows ---------------------------------------------------------------------

class ModelInfo(
    val id: String,
    val name: String,
    val free: Boolean,
    val context: Long,
    val output: Long,
    /** How hard the model thinks: the names OpenCode lists as variants (low, medium, high ...). Empty if it has none. */
    val variants: List<String> = emptyList(),
)

/**
 * The list comes from `opencode models --verbose` (OpenCode prints each `provider/model` line followed by a JSON
 * block with its cost and limits). A model is "free" when its cost.input and cost.output are 0. If OpenCode prints no
 * JSON, the guess is: provider `opencode` or an id with "free" in it.
 */
object Models {
    var list by mutableStateOf<List<ModelInfo>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var raw by mutableStateOf("")
        private set

    private val idLine = Regex("^[A-Za-z0-9_.\\-]+/\\S+$")

    fun find(id: String?): ModelInfo? = if (id == null) null else list.firstOrNull { it.id == id }

    /** The model OpenCode uses ("provider/model") according to its config file; null when OpenCode picks its own. */
    var selected by mutableStateOf<String?>(null)
        private set

    /** Reads the saved model from OpenCode's config. Cheap. Also removes a thinking level an older version wrote there. */
    fun loadSelection() {
        selected = AgentConfig.currentModel()
        if (AgentConfig.currentVariant() != null) AgentConfig.setVariant(null)
    }

    fun load(force: Boolean = false) {
        if (loading || (!force && list.isNotEmpty())) return
        loading = true
        Thread({
            val text = Cli.run("opencode models --verbose", 120)
            val parsed = parse(text)
            raw = if (parsed.isEmpty()) text.takeLast(1500) else ""
            list = parsed
            loading = false
        }, "cli-agents-models").apply { isDaemon = true }.start()
    }

    private fun parse(text: String): List<ModelInfo> {
        val out = ArrayList<ModelInfo>()
        val lines = text.lines()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (!idLine.matches(line)) {
                i++
                continue
            }
            var json: JSONObject? = null
            var j = i + 1
            if (j < lines.size && lines[j].trim().startsWith("{")) {
                val sb = StringBuilder()
                var depth = 0
                while (j < lines.size) {
                    val l = lines[j]
                    sb.append(l).append('\n')
                    for (c in l) {
                        if (c == '{') depth++ else if (c == '}') depth--
                    }
                    j++
                    if (depth <= 0) break
                }
                json = try {
                    JSONObject(sb.toString())
                } catch (_: Exception) {
                    null
                }
            }
            out.add(build(line, json))
            i = j
        }
        return out
    }

    private fun build(id: String, json: JSONObject?): ModelInfo {
        val cost = json?.optJSONObject("cost")
        val free = if (cost != null) {
            cost.optDouble("input", 1.0) == 0.0 && cost.optDouble("output", 1.0) == 0.0
        } else {
            id.startsWith("opencode/") || id.contains("free")
        }
        val limit = json?.optJSONObject("limit")
        val variants = ArrayList<String>()
        val vObj = json?.optJSONObject("variants")
        if (vObj != null) {
            val keys = vObj.keys()
            while (keys.hasNext()) variants.add(keys.next())
        }
        val order = listOf("none", "minimal", "low", "medium", "high", "xhigh", "max")
        variants.sortWith(compareBy({ val i = order.indexOf(it); if (i < 0) order.size else i }, { it }))
        return ModelInfo(
            id = id,
            name = json?.optString("name").orEmpty().ifEmpty { id.substringAfter('/') },
            free = free,
            context = limit?.optLong("context", 0L) ?: 0L,
            output = limit?.optLong("output", 0L) ?: 0L,
            variants = variants,
        )
    }
}
