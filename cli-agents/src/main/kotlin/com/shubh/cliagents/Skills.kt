package com.shubh.cliagents

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.util.zip.ZipInputStream

/**
 * Agent Skills for OpenCode: a skill is a folder with a SKILL.md inside it.
 *
 * The user gives a source (a GitHub link, a link to a .zip or SKILL.md, or a file / folder path on the phone). This
 * object fetches it on the host (no Ubuntu command needed), finds every folder that has a SKILL.md, and copies each one to
 * the global skills folder of OpenCode inside the Ubuntu rootfs: `<rootfs>/root/.config/opencode/skills/<name>/`.
 * OpenCode docs: a skill's `name` must match its folder name, so the folder is named after the skill.
 */
object Skills {
    private const val MAX_DOWNLOAD = 300L * 1024 * 1024
    private const val MAX_ENTRY = 50L * 1024 * 1024
    private val NAME_OK = Regex("^[a-z0-9]+(-[a-z0-9]+)*$")

    /** github.com/owner/repo[.git] and github.com/owner/repo/tree|blob/ref/path */
    private val GITHUB = Regex(
        "^https?://(?:www\\.)?github\\.com/([^/\\s]+)/([^/\\s#?]+?)(?:\\.git)?" +
            "(?:/(tree|blob)/([^/\\s#?]+)(?:/([^\\s#?]*))?)?/?(?:[#?].*)?$",
    )

    var busy by mutableStateOf(false)
        private set

    /** What is happening right now (only while [busy]). */
    var status by mutableStateOf("")
        private set

    /** The result of the last add / remove. Empty until something was done. */
    var resultText by mutableStateOf("")
        private set
    var resultOk by mutableStateOf(false)
        private set

    /** Names of the skills that are installed now. */
    var installed by mutableStateOf<List<String>>(emptyList())
        private set

    fun skillsDir(): File? = PluginEnv.rootfsDir?.let { File(it, "root/.config/opencode/skills") }

    /** Looks at the folder on disk. Cheap. */
    fun refresh() {
        val dir = skillsDir()
        installed = if (dir == null || !dir.isDirectory) {
            emptyList()
        } else {
            (dir.listFiles() ?: emptyArray())
                .filter { it.isDirectory && File(it, "SKILL.md").isFile }
                .map { it.name }
                .sorted()
        }
    }

    /** Shows a message in the Skills card (used by the screen, for example when the file picker cannot open). */
    fun report(ok: Boolean, text: String) {
        resultOk = ok
        resultText = text
        status = ""
    }

    // ---- Add ----------------------------------------------------------------------------------------------------

    fun add(raw: String) {
        if (busy) return
        val source = raw.trim().trim('"', '\'')
        if (source.isEmpty()) {
            report(false, "Paste a link or a path first.")
            return
        }
        val dir = skillsDir()
        val data = PluginEnv.dataDir
        if (dir == null || data == null || !Setup.rootfsReady) {
            report(false, "Install Ubuntu first (Setup). Skills are stored inside it.")
            return
        }
        busy = true
        resultText = ""
        status = "Starting ..."
        Runner.append("[skills] Adding: $source")
        val t = Thread({
            val work = File(data, "skills-tmp")
            try {
                if (work.exists()) work.deleteRecursively()
                work.mkdirs()
                val root = fetch(source, work)
                status = "Looking for skills ..."
                val found = findSkills(root)
                if (found.isEmpty()) {
                    throw IllegalStateException("No SKILL.md found there. A skill is a folder with a SKILL.md file inside it.")
                }
                dir.mkdirs()

                var added = 0
                var updated = 0
                val skipped = ArrayList<String>()
                val names = ArrayList<String>()
                val seen = HashSet<String>()
                for ((i, sdir) in found.withIndex()) {
                    status = "Adding skill ${i + 1} / ${found.size} ..."
                    val text = try {
                        File(sdir, "SKILL.md").readText(Charsets.UTF_8)
                    } catch (_: Exception) {
                        skipped.add("${sdir.name} (cannot read SKILL.md)")
                        continue
                    }
                    val info = meta(text, sdir.name)
                    if (!info.hasDescription) {
                        skipped.add("${sdir.name} (no description in SKILL.md)")
                        continue
                    }
                    val destName = if (NAME_OK.matches(info.name)) info.name else cleanName(info.name)
                    if (destName.isEmpty()) {
                        skipped.add("${sdir.name} (no valid name)")
                        continue
                    }
                    if (!seen.add(destName)) {
                        skipped.add("$destName (same name twice)")
                        continue
                    }
                    val target = File(dir, destName)
                    val existed = target.exists()
                    if (existed) target.deleteRecursively()
                    sdir.copyRecursively(target, overwrite = true)
                    if (destName != info.name) rewriteName(File(target, "SKILL.md"), destName)
                    names.add(destName)
                    if (existed) updated++ else added++
                }

                val total = added + updated
                if (total == 0) {
                    val why = skipped.take(3).joinToString("; ")
                    report(false, "No skill could be added. $why")
                    Runner.append("[skills] Nothing added. $why")
                } else {
                    val sb = StringBuilder("Done! ")
                    sb.append(if (total == 1) "1 skill is ready" else "$total skills are ready")
                    val extra = ArrayList<String>()
                    if (added > 0 && updated > 0) extra.add("$added new, $updated updated")
                    if (added == 0 && updated > 0) extra.add("updated")
                    if (skipped.isNotEmpty()) extra.add("${skipped.size} skipped")
                    if (extra.isNotEmpty()) sb.append(" (").append(extra.joinToString(", ")).append(")")
                    sb.append(".")
                    if (total <= 5) sb.append(" ").append(names.joinToString(", ")).append(".")
                    sb.append(" Restart the agent so OpenCode sees them.")
                    report(true, sb.toString())
                    Runner.append("[skills] $total skill(s) installed: ${names.take(20).joinToString(", ")}")
                    if (skipped.isNotEmpty()) Runner.append("[skills] Skipped: ${skipped.joinToString("; ")}")
                }
            } catch (e: Exception) {
                val msg = e.message ?: e.javaClass.simpleName
                report(false, "Failed: $msg")
                Runner.append("[skills] Failed: $msg")
            } finally {
                try {
                    work.deleteRecursively()
                } catch (_: Exception) {
                }
                busy = false
                refresh()
            }
        }, "cli-agents-skills")
        t.isDaemon = true
        t.start()
    }

    // ---- Remove -------------------------------------------------------------------------------------------------

    fun remove(name: String) {
        if (busy || !NAME_OK.matches(name)) return
        val dir = skillsDir() ?: return
        try {
            File(dir, name).deleteRecursively()
            report(true, "Removed \"$name\". Restart the agent to apply.")
            Runner.append("[skills] Removed $name")
        } catch (e: Exception) {
            report(false, "Could not remove \"$name\": ${e.message ?: e.javaClass.simpleName}")
        }
        refresh()
    }

    fun removeAll() {
        if (busy) return
        val dir = skillsDir() ?: return
        var n = 0
        try {
            for (name in installed) {
                if (NAME_OK.matches(name)) {
                    File(dir, name).deleteRecursively()
                    n++
                }
            }
            report(true, "Removed $n skill(s). Restart the agent to apply.")
            Runner.append("[skills] Removed $n skill(s)")
        } catch (e: Exception) {
            report(false, "Could not remove all: ${e.message ?: e.javaClass.simpleName}")
        }
        refresh()
    }

    // ---- Getting the files --------------------------------------------------------------------------------------

    /** Returns the folder to search for skills. Anything downloaded or unpacked goes into [work]. */
    private fun fetch(source: String, work: File): File {
        val isUrl = source.startsWith("http://") || source.startsWith("https://")
        if (!isUrl) return fromLocal(source, work)

        val file = File(work, "download.bin")
        var subPath = ""
        val gh = GITHUB.matchEntire(source)
        if (gh != null) {
            val (owner, repo, kind, ref, path) = gh.destructured
            if (kind == "blob") {
                // A link to one file on GitHub: take the raw file.
                status = "Downloading ..."
                download("https://raw.githubusercontent.com/$owner/$repo/$ref/$path", file)
            } else {
                subPath = path
                val refs = if (ref.isNotEmpty()) listOf(ref) else listOf("HEAD", "main", "master")
                var lastError: Exception? = null
                for (r in refs) {
                    try {
                        status = "Downloading $owner/$repo ..."
                        download("https://github.com/$owner/$repo/archive/$r.zip", file)
                        lastError = null
                        break
                    } catch (e: Exception) {
                        lastError = e
                    }
                }
                lastError?.let { throw it }
            }
        } else {
            status = "Downloading ..."
            download(source, file)
        }
        return fromFile(file, work, subPath)
    }

    private fun fromLocal(source: String, work: File): File {
        val path = if (source.startsWith("file://")) source.removePrefix("file://") else source
        val f = File(path)
        if (!f.exists()) {
            throw IllegalStateException(
                "Cannot find \"$path\". If the path is right, CodeAssist may need \"All files access\" " +
                    "(Android Settings, Apps, CodeAssist, Permissions).",
            )
        }
        if (f.isDirectory) return f
        return fromFile(f, work, "")
    }

    /** A .zip is unpacked; a plain text file must be one SKILL.md. */
    private fun fromFile(file: File, work: File, subPath: String): File {
        if (isZip(file)) {
            val out = File(work, "extracted")
            out.mkdirs()
            unzip(file, out)
            val sub = subPath.trim('/')
            if (sub.isEmpty()) return out
            // GitHub zips have one top folder that holds everything.
            val top = out.listFiles()?.singleOrNull { it.isDirectory } ?: out
            val dir = File(top, sub)
            if (!dir.exists()) throw IllegalStateException("The folder \"$sub\" is not in that repo.")
            return dir
        }
        val head = try {
            file.readText(Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
        if (!head.startsWith("---")) {
            throw IllegalStateException(
                "That is not a .zip and not a SKILL.md (a SKILL.md starts with ---). " +
                    "For a GitHub repo paste the repo link.",
            )
        }
        val fallback = file.parentFile?.name?.takeIf { it != work.name } ?: "skill"
        val name = cleanName(meta(head, fallback).name).ifEmpty { "skill" }
        val single = File(work, "single")
        val folder = File(single, name)
        folder.mkdirs()
        file.copyTo(File(folder, "SKILL.md"), overwrite = true)
        return single
    }

    private fun isZip(f: File): Boolean = try {
        FileInputStream(f).use { it.read() == 0x50 && it.read() == 0x4B }
    } catch (_: Exception) {
        false
    }

    private fun download(url: String, target: File) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 20000
        conn.readTimeout = 60000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "CLI-Agents/1.0")
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Download failed: HTTP $code. Is the link right, and is the repo public?")
            }
            var done = 0L
            var lastShown = 0L
            conn.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buf = ByteArray(65536)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (done > MAX_DOWNLOAD) throw IllegalStateException("The download is too big.")
                        if (done - lastShown > 512 * 1024) {
                            lastShown = done
                            status = "Downloading: ${done / 1048576} MB"
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun unzip(zip: File, outDir: File) {
        val base = outDir.canonicalPath + File.separator
        var total = 0L
        var count = 0
        ZipInputStream(BufferedInputStream(FileInputStream(zip), 65536)).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                val name = e.name.replace('\\', '/')
                val parts = name.split('/')
                if (name.startsWith("/") || parts.contains("..") || parts.contains(".git")) continue
                val dest = File(outDir, name)
                if (!dest.canonicalPath.startsWith(base)) continue
                if (e.isDirectory) {
                    dest.mkdirs()
                    continue
                }
                dest.parentFile?.mkdirs()
                var size = 0L
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(65536)
                    while (true) {
                        val n = zin.read(buf)
                        if (n < 0) break
                        size += n
                        total += n
                        if (size > MAX_ENTRY || total > MAX_DOWNLOAD * 2) {
                            throw IllegalStateException("The archive is too big.")
                        }
                        out.write(buf, 0, n)
                    }
                }
                count++
                if (count % 200 == 0) status = "Unpacking: $count files"
            }
        }
    }

    // ---- Reading skills -----------------------------------------------------------------------------------------

    /** Every folder under [root] (or [root] itself) that holds a SKILL.md. */
    private fun findSkills(root: File): List<File> {
        val out = ArrayList<File>()
        fun walk(d: File, depth: Int) {
            if (depth > 8 || out.size >= 500) return
            if (File(d, "SKILL.md").isFile) {
                out.add(d)
                return
            }
            val kids = d.listFiles() ?: return
            for (k in kids.sortedBy { it.name }) {
                if (!k.isDirectory || Files.isSymbolicLink(k.toPath())) continue
                val n = k.name.lowercase()
                if (n.startsWith(".") || n.startsWith("_") || n == "node_modules" || n == "template" || n == "templates") continue
                walk(k, depth + 1)
            }
        }
        walk(root, 0)
        return out
    }

    private class Meta(val name: String, val hasDescription: Boolean)

    /** Reads `name` and whether there is a `description` in the YAML header of a SKILL.md. */
    private fun meta(text: String, fallback: String): Meta {
        var name = ""
        var hasDescription = false
        if (text.startsWith("---")) {
            val end = text.indexOf("\n---", 3)
            val head = if (end > 0) text.substring(3, end) else ""
            for (line in head.lines()) {
                val l = line.trimEnd()
                if (l.startsWith("name:")) {
                    name = l.substringAfter(':').trim().trim('"', '\'')
                } else if (l.startsWith("description:")) {
                    hasDescription = true
                }
            }
        }
        return Meta(name.ifEmpty { fallback }, hasDescription)
    }

    /** OpenCode wants lowercase letters, digits and single hyphens, at most 64 characters. */
    private fun cleanName(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(64).trim('-')

    /** Makes the `name:` line match the folder name (OpenCode requires that). */
    private fun rewriteName(md: File, name: String) {
        try {
            val text = md.readText(Charsets.UTF_8)
            if (!text.startsWith("---")) return
            val end = text.indexOf("\n---", 3)
            if (end < 0) return
            val head = text.substring(0, end)
            val rest = text.substring(end)
            val line = Regex("(?m)^name:.*$")
            val newHead = if (line.containsMatchIn(head)) head.replace(line, "name: $name") else "$head\nname: $name"
            md.writeText(newHead + rest, Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }
}
