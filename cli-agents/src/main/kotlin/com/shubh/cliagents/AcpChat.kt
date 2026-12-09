package com.shubh.cliagents

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class ChatMessage(val role: String, val text: String)

class PermissionOption(val optionId: String, val name: String, val kind: String)

class PermissionRequest(
    val rpcId: Any,
    val title: String,
    val options: List<PermissionOption>,
    /** What the agent wants to do, for example the shell command. Can be empty. */
    val detail: String = "",
)

/**
 * A chat with one CLI coding agent that speaks the Agent Client Protocol (ACP): JSON-RPC 2.0, one message
 * per line, over the agent's stdin/stdout. The agent runs inside the Ubuntu rootfs (see [Runner]).
 *
 * Flow: start the agent -> `initialize` -> `session/new` (or `session/resume` for an old chat) ->
 * `session/prompt` per user message. While a prompt runs the agent streams `session/update` notifications
 * (message chunks, tool calls) and may send `session/request_permission`, answered with [answerPermission].
 *
 * Chats belong to a project. Every chat is saved ([History]); "New chat" keeps the old one in the history
 * list, and [openChat] brings it back. When the agent supports `session/resume` (OpenCode does) an old chat
 * continues in the agent's own session, so the agent remembers it. Otherwise the agent is given a short
 * summary of the old chat with the next message.
 *
 * When the user opens another project, [onProjectChanged] moves the chat and the agent there.
 */
object AcpChat {
    val messages = mutableStateListOf<ChatMessage>()
    var busy by mutableStateOf(false)
        private set
    var ready by mutableStateOf(false)
        private set
    var agentState by mutableStateOf("No agent running")
        private set
    var permission by mutableStateOf<PermissionRequest?>(null)
        private set

    /** Name of the agent last started ("OpenCode"), empty if none. */
    var agentName by mutableStateOf("")
        private set

    /** Id of the chat that is open. Empty until a project is shown. */
    var chatId by mutableStateOf("")
        private set

    /** True while an agent process exists (starting, ready or working). */
    val active: Boolean
        get() = handle != null

    /** The project the open chat belongs to. */
    val project: String?
        get() = projectPath

    private val lock = Any()
    private var generation = 0
    private var handle: RunHandle? = null
    private var nextId = 1
    private var sessionId: String? = null
    private var sessionCwd = "/root"
    private var agentCommand = ""
    private var projectPath: String? = null
    private var pendingContext: String? = null

    // What is saved with the open chat: which agent it was with and that agent's session id.
    private var chatAgent = ""
    private var chatSessionId: String? = null
    private var canResume = false

    /** True once the panel started the agent by itself after the IDE opened (only once per process). */
    @Volatile
    var autoStarted = false

    /** Whether the agent accepts images in a prompt (ACP `promptCapabilities.image`). */
    private var promptImage = false

    /** The rules from [Guide] go in front of the first message of each agent start. */
    private var guidePending = true

    private val pending = HashMap<Int, (JSONObject) -> Unit>()
    private val toolMessageIndex = HashMap<String, Int>()
    private val lineBuffer = StringBuilder()
    private val stderrTail = StringBuilder()

    /**
     * Starts [command] (for example "opencode acp") inside the rootfs.
     * [path] is the folder open in CodeAssist; the agent sees it as /workspace.
     * [keepHistory] = true continues the open chat of this project; false starts a new chat (the old one
     * stays in the history).
     */
    fun start(name: String, command: String, path: String?, keepHistory: Boolean = true) {
        stop()
        val gen: Int
        synchronized(lock) {
            generation++
            gen = generation
            toolMessageIndex.clear()
            pending.clear()
            lineBuffer.setLength(0)
            stderrTail.setLength(0)
            nextId = 1
            sessionId = null
            canResume = false
            ready = false
            busy = false
            permission = null
            agentName = name
            agentCommand = command
            projectPath = path
            sessionCwd = if (path != null) "/workspace" else "/root"
            agentState = "Starting $name ..."

            messages.clear()
            val savedId = if (keepHistory) History.currentId(path) else null
            val saved = savedId?.let { History.load(path, it) }
            if (saved != null) {
                chatId = saved.id
                messages.addAll(saved.messages)
                pendingContext = History.contextFor(saved.messages)
                chatSessionId = if (saved.agent == name) saved.sessionId else null
                messages.add(ChatMessage("system", "Earlier chat restored (${saved.messages.size} messages)."))
            } else {
                chatId = savedId ?: History.newId()
                pendingContext = null
                chatSessionId = null
            }
            chatAgent = name
            History.setCurrent(path, chatId)
            messages.add(ChatMessage("system", "Starting $name in $sessionCwd"))
            messages.add(
                ChatMessage(
                    "system",
                    "Agent rules loaded: it cannot build or install tools here. You build in CodeAssist; it reads /workspace and /logs/logcat.txt.",
                ),
            )
            guidePending = true
        }

        if (command.startsWith("opencode")) {
            AgentConfig.applyOpenCode()
            Guide.writeGlobal()
        }

        // Fresh app log for the agent (/logs/logcat.txt inside the rootfs).
        PluginEnv.dumpLogcat()

        val listener = object : ProcessListener {
            override fun onOutput(data: String) {
                if (gen == generation) feed(data)
            }

            override fun onError(data: String) {
                if (gen != generation) return
                synchronized(lock) {
                    stderrTail.append(data)
                    if (stderrTail.length > 4000) stderrTail.delete(0, stderrTail.length - 4000)
                }
                Runner.append("[agent] ${data.trimEnd()}")
            }

            override fun onExit(code: Int) {
                if (gen != generation) return
                synchronized(lock) {
                    ready = false
                    busy = false
                    permission = null
                    pending.clear()
                    handle = null
                    agentState = "Agent exited (code $code)"
                    val tail = stderrTail.toString().trim().takeLast(600)
                    val hint = if (tail.isNotEmpty()) "\n$tail" else " Is it installed? Check the Setup tab."
                    messages.add(ChatMessage("system", "Agent exited with code $code.$hint"))
                }
                persist()
            }
        }

        val h = Runner.start(
            command = listOf("/bin/bash", "-lc", "exec $command"),
            cwd = sessionCwd,
            bindProject = path,
            mergeStderr = false,
            extraEnv = emptyMap(),
            listener = listener,
        )
        if (h == null) {
            // Runner already told the listener why; show it in the chat.
            fail("Could not start the agent. See the terminal log.")
            return
        }
        handle = h

        val init = JSONObject()
            .put("protocolVersion", 1)
            .put("clientCapabilities", JSONObject())
            .put(
                "clientInfo",
                JSONObject().put("name", "codeassist-cli-agents").put("title", "CLI Agents").put("version", "0.4.0"),
            )
        request("initialize", init) { resp ->
            if (resp.has("error")) {
                fail("initialize failed: ${errorText(resp)}")
            } else {
                val caps = resp.optJSONObject("result")?.optJSONObject("agentCapabilities")
                canResume = caps?.optJSONObject("sessionCapabilities")?.has("resume") == true
                promptImage = caps?.optJSONObject("promptCapabilities")?.optBoolean("image", false) == true
                agentState = "Opening session ..."
                openSession()
            }
        }
    }

    fun stop() {
        val h: RunHandle?
        synchronized(lock) {
            generation++
            h = handle
            handle = null
            val wasActive = ready || busy || agentState.startsWith("Starting") || agentState.startsWith("Opening")
            ready = false
            busy = false
            permission = null
            pending.clear()
            if (wasActive) agentState = "Stopped"
        }
        h?.kill()
        persist()
    }

    /**
     * Starts a new, empty chat. The chat that was open stays in the history. If an agent is running it gets
     * a fresh session.
     */
    fun newChat() {
        persist()
        if (handle != null && agentCommand.isNotEmpty()) {
            start(agentName, agentCommand, projectPath, keepHistory = false)
        } else {
            synchronized(lock) {
                chatId = History.newId()
                chatAgent = ""
                chatSessionId = null
                messages.clear()
                pendingContext = null
            }
            History.setCurrent(projectPath, chatId)
        }
    }

    /** Brings an old chat of this project back. A running agent is restarted on it. */
    fun openChat(id: String) {
        if (id == chatId) return
        persist()
        val saved = History.load(projectPath, id) ?: return
        History.setCurrent(projectPath, id)
        if (handle != null && agentCommand.isNotEmpty()) {
            start(agentName, agentCommand, projectPath, keepHistory = true)
        } else {
            synchronized(lock) {
                chatId = saved.id
                chatAgent = saved.agent
                chatSessionId = saved.sessionId
                messages.clear()
                messages.addAll(saved.messages)
                pendingContext = History.contextFor(saved.messages)
            }
        }
    }

    /** Deletes a saved chat. If it is the open one, a new empty chat is started. */
    fun deleteChat(id: String) {
        val wasOpen = id == chatId
        History.delete(projectPath, id)
        if (wasOpen) {
            if (handle != null && agentCommand.isNotEmpty()) {
                start(agentName, agentCommand, projectPath, keepHistory = false)
            } else {
                synchronized(lock) {
                    chatId = History.newId()
                    chatAgent = ""
                    chatSessionId = null
                    messages.clear()
                    pendingContext = null
                }
                History.setCurrent(projectPath, chatId)
            }
        }
    }

    /** The saved chats of the open project, newest first. */
    fun chatList(): List<ChatInfo> {
        persist()
        return History.list(projectPath)
    }

    /** The whole open chat as plain text, for the Copy button. */
    fun transcript(): String {
        val snapshot = synchronized(lock) { messages.toList() }
        return snapshot
            .filter { it.role == "user" || it.role == "agent" }
            .joinToString("\n\n") { (if (it.role == "user") "You: " else "${agentName.ifEmpty { "Agent" }}: ") + it.text }
    }

    /**
     * Called by the panel with the project that is open in the IDE. If it is a different one than the chat
     * belongs to, the running agent is moved to the new project and that project's open chat is shown.
     */
    fun onProjectChanged(newPath: String?) {
        if (newPath == projectPath) return
        if (handle != null && agentCommand.isNotEmpty()) {
            start(agentName, agentCommand, newPath, keepHistory = true)
            synchronized(lock) {
                messages.add(ChatMessage("system", "You opened another project. The agent was restarted there."))
            }
        } else {
            persist()
            val savedId = History.currentId(newPath)
            val saved = savedId?.let { History.load(newPath, it) }
            synchronized(lock) {
                projectPath = newPath
                chatId = saved?.id ?: History.newId()
                chatAgent = saved?.agent.orEmpty()
                chatSessionId = saved?.sessionId
                messages.clear()
                if (saved != null) messages.addAll(saved.messages)
                pendingContext = saved?.let { History.contextFor(it.messages) }
            }
        }
    }

    fun send(text: String, files: List<Attachment> = emptyList()) {
        val sid = sessionId
        if (!ready || sid == null || busy || (text.isBlank() && files.isEmpty())) return
        val project = projectPath
        if (files.isNotEmpty() && project == null) {
            addMessage("system", "Open a project first: attached files are copied into the project so the agent can read them.")
            return
        }
        val prompt: String
        synchronized(lock) {
            busy = true
            val ctx = pendingContext
            pendingContext = null
            val core = if (ctx != null) {
                "Earlier conversation in this project (context only, do not repeat it):\n$ctx\n\nNew message from the user:\n$text"
            } else {
                text
            }
            prompt = if (guidePending) {
                guidePending = false
                Guide.text + "\n\n---\nMessage from the user:\n" + core
            } else {
                core
            }
            val shown = if (files.isEmpty()) text else text + "\n" + files.joinToString("\n") { "\uD83D\uDCCE ${it.name}" }
            messages.add(ChatMessage("user", shown.trim()))
        }
        persist()
        // Copying and encoding files can be slow: not on the UI thread.
        Thread({
            val blocks = JSONArray()
            var body = prompt
            if (files.isNotEmpty() && project != null) {
                val staged = Attachments.stage(project, files)
                if (staged.isNotEmpty()) {
                    body += "\n\nFiles the user attached (they are inside the project):\n" +
                        staged.joinToString("\n") { it.workspacePath }
                }
                blocks.put(JSONObject().put("type", "text").put("text", body))
                if (promptImage) {
                    for (s in staged) {
                        if (!s.isImage || s.file.length() > 4_000_000L) continue
                        try {
                            val data = android.util.Base64.encodeToString(s.file.readBytes(), android.util.Base64.NO_WRAP)
                            blocks.put(JSONObject().put("type", "image").put("data", data).put("mimeType", s.mime))
                        } catch (e: Exception) {
                            Runner.append("[attach] could not read ${s.name}: ${e.message ?: e.javaClass.simpleName}")
                        }
                    }
                }
            } else {
                blocks.put(JSONObject().put("type", "text").put("text", body))
            }
            val params = JSONObject().put("sessionId", sid).put("prompt", blocks)
            request("session/prompt", params) { resp ->
                busy = false
                if (resp.has("error")) {
                    addMessage("system", "Prompt failed: ${errorText(resp)}")
                } else {
                    val reason = resp.optJSONObject("result")?.optString("stopReason").orEmpty()
                    if (reason.isNotEmpty() && reason != "end_turn") addMessage("system", "Stopped: $reason")
                }
                persist()
            }
        }, "cli-agents-send").apply { isDaemon = true }.start()
    }

    fun cancel() {
        val sid = sessionId ?: return
        write(JSONObject().put("jsonrpc", "2.0").put("method", "session/cancel").put("params", JSONObject().put("sessionId", sid)))
    }

    /** Answers the pending permission prompt. Pass null to cancel (deny) it. */
    fun answerPermission(optionId: String?) {
        val p = synchronized(lock) {
            val current = permission
            permission = null
            current
        } ?: return
        val outcome = if (optionId == null) {
            JSONObject().put("outcome", "cancelled")
        } else {
            JSONObject().put("outcome", "selected").put("optionId", optionId)
        }
        write(JSONObject().put("jsonrpc", "2.0").put("id", p.rpcId).put("result", JSONObject().put("outcome", outcome)))
    }

    private fun persist() {
        val snapshot: List<ChatMessage>
        val path: String?
        val id: String
        val agent: String
        val session: String?
        synchronized(lock) {
            snapshot = messages.toList()
            path = projectPath
            id = chatId
            agent = chatAgent
            session = chatSessionId
        }
        if (id.isEmpty()) return
        History.save(path, id, agent, session, snapshot)
    }

    /** Continues the agent's own session when this chat has one and the agent can resume it. */
    private fun openSession() {
        val resumeId = chatSessionId
        if (resumeId != null && canResume) {
            val params = JSONObject().put("sessionId", resumeId).put("cwd", sessionCwd).put("mcpServers", JSONArray())
            request("session/resume", params) { r ->
                if (r.has("error")) {
                    Runner.append("[agent] Could not resume the session: ${errorText(r)}")
                    chatSessionId = null
                    newSession(resumeFailed = true)
                } else {
                    sessionId = resumeId
                    pendingContext = null
                    ready = true
                    agentState = "Ready: $agentName"
                    addMessage("system", "Continuing the agent's earlier session, so it remembers this chat.")
                    persist()
                }
            }
        } else {
            newSession(resumeFailed = false)
        }
    }

    private fun newSession(resumeFailed: Boolean) {
        val params = JSONObject().put("cwd", sessionCwd).put("mcpServers", JSONArray())
        request("session/new", params) { r ->
            if (r.has("error")) {
                fail("session/new failed: ${errorText(r)}")
            } else {
                val id = r.optJSONObject("result")?.optString("sessionId")
                sessionId = id
                chatSessionId = id
                ready = true
                agentState = "Ready: $agentName"
                val note = when {
                    resumeFailed -> "The agent could not continue its old session. It gets a short summary of this chat instead."
                    pendingContext != null -> "New agent session. It gets a short summary of this chat with your next message."
                    else -> "Session ready in $sessionCwd. Say something."
                }
                addMessage("system", note)
                persist()
            }
        }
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
        if (line.isEmpty()) return
        if (!line.startsWith("{")) {
            Runner.append("[agent] $line")
            return
        }
        val msg = try {
            JSONObject(line)
        } catch (e: Exception) {
            Runner.append("[agent] $line")
            return
        }
        val hasMethod = msg.has("method")
        val hasId = msg.has("id")
        when {
            hasMethod && hasId -> handleAgentRequest(msg)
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
        synchronized(lock) {
            when (update.optString("sessionUpdate")) {
                "agent_message_chunk" -> appendChunk("agent", chunkText(update))
                "agent_thought_chunk" -> appendChunk("thought", chunkText(update))
                "tool_call" -> {
                    val id = update.optString("toolCallId")
                    val title = update.optString("title", "tool call")
                    val status = update.optString("status", "pending")
                    messages.add(ChatMessage("tool", "$title [$status]"))
                    if (id.isNotEmpty()) toolMessageIndex[id] = messages.size - 1
                }
                "tool_call_update" -> {
                    val id = update.optString("toolCallId")
                    val idx = toolMessageIndex[id]
                    val status = update.optString("status", "")
                    if (idx != null && idx < messages.size && status.isNotEmpty()) {
                        val old = messages[idx].text.substringBeforeLast(" [")
                        val title = update.optString("title", old).ifEmpty { old }
                        messages[idx] = ChatMessage("tool", "$title [$status]")
                    }
                }
            }
        }
    }

    private fun handleAgentRequest(msg: JSONObject) {
        val id = msg.get("id")
        if (msg.optString("method") == "session/request_permission") {
            val params = msg.optJSONObject("params") ?: JSONObject()
            val toolCall = params.optJSONObject("toolCall")
            val title = toolCall?.optString("title").orEmpty().ifEmpty { "The agent asks for permission" }
            val detail = toolCall?.optJSONObject("rawInput")?.toString().orEmpty().take(600)
            val opts = ArrayList<PermissionOption>()
            val arr = params.optJSONArray("options")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    opts.add(PermissionOption(o.optString("optionId"), o.optString("name"), o.optString("kind")))
                }
            }
            synchronized(lock) { permission = PermissionRequest(id, title, opts, detail) }
        } else {
            // No fs/terminal capabilities are advertised: the agent edits the project files itself.
            val err = JSONObject().put("code", -32601).put("message", "Method not supported by this client")
            write(JSONObject().put("jsonrpc", "2.0").put("id", id).put("error", err))
        }
    }

    private fun request(method: String, params: JSONObject, onResponse: (JSONObject) -> Unit) {
        val id: Int
        synchronized(lock) {
            id = nextId++
            pending[id] = onResponse
        }
        write(JSONObject().put("jsonrpc", "2.0").put("id", id).put("method", method).put("params", params))
    }

    private fun write(obj: JSONObject) {
        handle?.write(obj.toString() + "\n")
    }

    private fun chunkText(update: JSONObject): String =
        update.optJSONObject("content")?.optString("text").orEmpty()

    private fun appendChunk(role: String, text: String) {
        if (text.isEmpty()) return
        val last = messages.lastOrNull()
        if (last != null && last.role == role) {
            messages[messages.size - 1] = ChatMessage(role, last.text + text)
        } else {
            messages.add(ChatMessage(role, text))
        }
    }

    private fun addMessage(role: String, text: String) {
        synchronized(lock) { messages.add(ChatMessage(role, text)) }
    }

    private fun fail(text: String) {
        synchronized(lock) {
            agentState = "Failed"
            messages.add(ChatMessage("system", text))
        }
    }

    private fun errorText(resp: JSONObject): String {
        val e = resp.optJSONObject("error") ?: return "unknown error"
        return "${e.optString("message")} (code ${e.optInt("code")})"
    }
}
