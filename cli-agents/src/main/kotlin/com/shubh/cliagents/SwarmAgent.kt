package com.shubh.cliagents

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * One member of the team ("Agents" page). It owns its own OpenCode process and its own ACP session, so several of
 * them can work at the same time on the same project. [execute] runs one job: start the process, open a session,
 * send one prompt, wait until the agent is finished, stop the process, return what the agent said.
 *
 * Permission questions are answered "allow" by themselves: nobody is watching every agent, and the user started
 * the team on purpose.
 *
 * Every file the agent edits or creates is reported through [onEdit]: the engine uses that to know who wrote which
 * file, so a compiler error in a file goes back to the agent that wrote it.
 */
class SwarmAgent(val key: String, val title: String, val blurb: String) {
    /** Waiting, Queued, Starting, Working, Done, Failed, Stopped */
    var status by mutableStateOf("Waiting")
        internal set

    /** What it is doing right now (the last tool it ran, or the error). */
    var activity by mutableStateOf("")
        internal set

    /** The end of what the agent has written in the current (or last) job. */
    var output by mutableStateOf("")
        internal set
    var startedAt by mutableStateOf(0L)
        internal set
    var endedAt by mutableStateOf(0L)
        internal set

    /** How many jobs it has run (2 or more = it was sent back to fix errors or to do its next part). */
    var runs by mutableStateOf(0)
        internal set
    val tools = mutableStateListOf<String>()

    /** Called with the path of every file this agent edits or creates (as the agent sees it, usually /workspace/...). */
    @Volatile
    internal var onEdit: ((String) -> Unit)? = null

    private val lock = Any()
    private var handle: RunHandle? = null
    private var nextId = 1
    private val pending = HashMap<Int, (JSONObject) -> Unit>()
    private val lineBuffer = StringBuilder()
    private val stderrTail = StringBuilder()
    private val reply = StringBuilder()
    private val toolIndex = HashMap<String, Int>()
    private val editCalls = HashSet<String>()

    @Volatile
    private var sessionId: String? = null

    @Volatile
    private var killed = false

    @Volatile
    private var exited = false

    internal fun markQueued() {
        status = "Queued"
    }

    internal fun markFailed(text: String) {
        status = "Failed"
        activity = text
        endedAt = System.currentTimeMillis()
    }

    /** Stops the process. A job that is running returns null and shows "Stopped". */
    fun stop() {
        killed = true
        val h = handle
        handle = null
        h?.kill()
        if (status == "Waiting" || status == "Queued") status = "Stopped"
    }

    /** One job. Blocks until the agent is done. Returns the agent's whole text, or null when it failed or was stopped. */
    fun execute(prompt: String, project: String): String? {
        synchronized(lock) {
            killed = false
            exited = false
            nextId = 1
            pending.clear()
            lineBuffer.setLength(0)
            stderrTail.setLength(0)
            reply.setLength(0)
            toolIndex.clear()
            editCalls.clear()
            sessionId = null
        }
        tools.clear()
        output = ""
        activity = ""
        startedAt = System.currentTimeMillis()
        endedAt = 0L
        runs++
        status = "Starting"

        val listener = object : ProcessListener {
            override fun onOutput(data: String) {
                feed(data)
            }

            override fun onError(data: String) {
                synchronized(lock) {
                    stderrTail.append(data)
                    if (stderrTail.length > 3000) stderrTail.delete(0, stderrTail.length - 3000)
                }
            }

            override fun onExit(code: Int) {
                val waiting: List<(JSONObject) -> Unit>
                synchronized(lock) {
                    exited = true
                    waiting = pending.values.toList()
                    pending.clear()
                }
                val err = JSONObject().put(
                    "error",
                    JSONObject().put("message", "the agent process exited (code $code)").put("code", -1),
                )
                waiting.forEach { it(err) }
            }
        }

        val h = Runner.start(
            command = listOf("/bin/bash", "-lc", "exec opencode acp"),
            cwd = "/workspace",
            bindProject = project,
            mergeStderr = false,
            extraEnv = emptyMap(),
            listener = listener,
        )
        if (h == null) return failed("Could not start OpenCode (see the terminal log).")
        handle = h

        val init = JSONObject()
            .put("protocolVersion", 1)
            .put("clientCapabilities", JSONObject())
            .put(
                "clientInfo",
                JSONObject().put("name", "codeassist-cli-agents-team").put("title", "CLI Agents team").put("version", "0.2.0"),
            )
        val r1 = call("initialize", init, 180)
        if (r1 == null || r1.has("error")) return failed("initialize failed: ${errorText(r1)}")

        val r2 = call("session/new", JSONObject().put("cwd", "/workspace").put("mcpServers", JSONArray()), 180)
        if (r2 == null || r2.has("error")) return failed("session/new failed: ${errorText(r2)}")
        val sid = r2.optJSONObject("result")?.optString("sessionId").orEmpty()
        if (sid.isEmpty()) return failed("The agent gave no session id.")
        sessionId = sid

        status = "Working"
        val blocks = JSONArray().put(JSONObject().put("type", "text").put("text", prompt))
        val r3 = call("session/prompt", JSONObject().put("sessionId", sid).put("prompt", blocks), 60L * 60L)
        val text = synchronized(lock) { reply.toString() }
        val wasKilled = killed
        val tail = synchronized(lock) { stderrTail.toString().trim().takeLast(300) }
        closeProcess()

        if (wasKilled) {
            status = "Stopped"
            endedAt = System.currentTimeMillis()
            return null
        }
        if (r3 == null || r3.has("error")) {
            return failed("prompt failed: ${errorText(r3)}" + if (tail.isNotEmpty()) "\n$tail" else "")
        }
        status = "Done"
        endedAt = System.currentTimeMillis()
        return text.trim()
    }

    private fun failed(text: String): String? {
        val wasKilled = killed
        closeProcess()
        if (wasKilled) {
            status = "Stopped"
            endedAt = System.currentTimeMillis()
        } else {
            markFailed(text)
        }
        return null
    }

    private fun closeProcess() {
        val h = handle
        handle = null
        h?.kill()
    }

    // ---- ACP plumbing ---------------------------------------------------------------------------------

    private fun call(method: String, params: JSONObject, timeoutSeconds: Long): JSONObject? {
        val latch = CountDownLatch(1)
        val box = arrayOfNulls<JSONObject>(1)
        val id: Int
        synchronized(lock) {
            if (exited) return null
            id = nextId++
            pending[id] = { r ->
                box[0] = r
                latch.countDown()
            }
        }
        write(JSONObject().put("jsonrpc", "2.0").put("id", id).put("method", method).put("params", params))
        val ok = try {
            latch.await(timeoutSeconds, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            false
        }
        if (!ok) synchronized(lock) { pending.remove(id) }
        return box[0]
    }

    private fun write(obj: JSONObject) {
        handle?.write(obj.toString() + "\n")
    }

    private fun feed(data: String) {
        val lines = ArrayList<String>()
        synchronized(lock) {
            lineBuffer.append(data)
            while (true) {
                val nl = lineBuffer.indexOf("\n")
                if (nl < 0) break
                lines.add(lineBuffer.substring(0, nl))
                lineBuffer.delete(0, nl + 1)
            }
        }
        for (line in lines) handleLine(line.trim())
    }

    private fun handleLine(line: String) {
        if (line.isEmpty() || !line.startsWith("{")) return
        val msg = try {
            JSONObject(line)
        } catch (_: Exception) {
            return
        }
        val hasMethod = msg.has("method")
        val hasId = msg.has("id")
        when {
            hasMethod && hasId -> handleRequest(msg)
            hasMethod -> handleNotification(msg)
            hasId -> {
                val cb = synchronized(lock) { pending.remove(msg.optInt("id", -1)) }
                cb?.invoke(msg)
            }
        }
    }

    private fun handleNotification(msg: JSONObject) {
        if (msg.optString("method") != "session/update") return
        val update = msg.optJSONObject("params")?.optJSONObject("update") ?: return
        val updateKind = update.optString("sessionUpdate")
        if (updateKind == "tool_call" || updateKind == "tool_call_update") IdeBridge.noteToolUpdate(update)
        synchronized(lock) {
            when (update.optString("sessionUpdate")) {
                "agent_message_chunk" -> {
                    val t = update.optJSONObject("content")?.optString("text").orEmpty()
                    if (t.isNotEmpty()) {
                        reply.append(t)
                        output = reply.toString().takeLast(6000)
                    }
                }
                "tool_call" -> {
                    val id = update.optString("toolCallId")
                    val title = update.optString("title", "tool call")
                    val st = update.optString("status", "pending")
                    tools.add("$title [$st]")
                    activity = title
                    if (id.isNotEmpty()) toolIndex[id] = tools.size - 1
                    if (update.optString("kind") == "edit") {
                        if (id.isNotEmpty()) editCalls.add(id)
                        collectEditedPaths(update)
                    }
                    while (tools.size > 80) {
                        tools.removeAt(0)
                        for (k in toolIndex.keys.toList()) toolIndex[k] = (toolIndex[k] ?: 1) - 1
                    }
                }
                "tool_call_update" -> {
                    val id = update.optString("toolCallId")
                    val idx = toolIndex[id]
                    val st = update.optString("status", "")
                    if (idx != null && idx >= 0 && idx < tools.size && st.isNotEmpty()) {
                        val old = tools[idx].substringBeforeLast(" [")
                        val title = update.optString("title", old).ifEmpty { old }
                        tools[idx] = "$title [$st]"
                        if (st == "in_progress") activity = title
                    }
                    if (id in editCalls || update.optString("kind") == "edit") collectEditedPaths(update)
                }
            }
        }
    }

    /** The files an edit or write tool call touches: its `locations`, or the path in its raw input. */
    private fun collectEditedPaths(update: JSONObject) {
        val cb = onEdit ?: return
        val found = ArrayList<String>()
        val locs = update.optJSONArray("locations")
        if (locs != null) {
            for (i in 0 until locs.length()) {
                val p = locs.optJSONObject(i)?.optString("path").orEmpty()
                if (p.isNotEmpty()) found.add(p)
            }
        }
        val raw = update.optJSONObject("rawInput")
        if (raw != null) {
            for (k in listOf("filePath", "file_path", "path")) {
                val p = raw.optString(k, "")
                if (p.isNotEmpty()) found.add(p)
            }
        }
        for (p in found) {
            try {
                cb(p)
            } catch (_: Throwable) {
            }
        }
    }

    /** Permission questions are allowed on the spot; anything else the agent asks of a client is refused. */
    private fun handleRequest(msg: JSONObject) {
        val id = msg.get("id")
        if (msg.optString("method") == "session/request_permission") {
            val options = msg.optJSONObject("params")?.optJSONArray("options")
            var once: String? = null
            var always: String? = null
            if (options != null) {
                for (i in 0 until options.length()) {
                    val o = options.optJSONObject(i) ?: continue
                    val kind = o.optString("kind")
                    if (kind == "allow_once" && once == null) once = o.optString("optionId")
                    if (kind == "allow_always" && always == null) always = o.optString("optionId")
                }
            }
            val pick = once ?: always
            val outcome = if (pick != null) {
                JSONObject().put("outcome", "selected").put("optionId", pick)
            } else {
                JSONObject().put("outcome", "cancelled")
            }
            write(JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", JSONObject().put("outcome", outcome)))
        } else {
            val err = JSONObject().put("code", -32601).put("message", "Method not supported by this client")
            write(JSONObject().put("jsonrpc", "2.0").put("id", id).put("error", err))
        }
    }

    private fun errorText(resp: JSONObject?): String {
        val e = resp?.optJSONObject("error") ?: return "no answer"
        return "${e.optString("message")} (code ${e.optInt("code")})"
    }
}
