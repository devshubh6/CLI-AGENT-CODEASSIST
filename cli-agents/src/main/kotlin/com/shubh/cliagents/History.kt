package com.shubh.cliagents

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors

/** One line of the chat history list. */
class ChatInfo(
    val id: String,
    val title: String,
    val updated: Long,
    val count: Int,
    val agent: String,
)

/** A whole saved chat. [sessionId] is the agent's own session, used to resume it with the agent's memory. */
class SavedChat(
    val id: String,
    val agent: String,
    val sessionId: String?,
    val updated: Long,
    val messages: List<ChatMessage>,
)

/**
 * Saves every chat of every project to disk, so old chats are kept when the user starts a new one, and
 * are still there after the IDE restarts.
 *
 * Layout: `<dataDir>/history/<project key>/<chat id>.json`, plus `current.txt` naming the open chat.
 * The newest copy of each chat is also kept in memory, so a [load] right after a [save] never sees a
 * half-written file.
 */
object History {
    private const val MAX_MESSAGES = 300
    private const val MAX_TEXT = 20000
    private const val MAX_CONTEXT = 6000

    private val io = Executors.newSingleThreadExecutor { r ->
        Thread(r, "cli-agents-history").apply { isDaemon = true }
    }
    private val cache = HashMap<String, SavedChat>()

    fun projectKey(projectPath: String?): String {
        val bytes = MessageDigest.getInstance("SHA-1").digest((projectPath ?: "no-project").toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(16)
    }

    fun newId(): String {
        val rnd = (0 until 3).map { "abcdefghijklmnopqrstuvwxyz0123456789"[(Math.random() * 36).toInt()] }.joinToString("")
        return java.lang.Long.toString(System.currentTimeMillis(), 36) + rnd
    }

    private fun historyRoot(): File? = PluginEnv.dataDir?.let { File(it, "history") }

    private fun projectDir(projectPath: String?): File? =
        historyRoot()?.let { File(it, projectKey(projectPath)) }

    private fun cacheKey(projectPath: String?, id: String) = projectKey(projectPath) + "/" + id

    // ---- the chat that is open ------------------------------------------------------------------------

    fun currentId(projectPath: String?): String? {
        migrateLegacy(projectPath)
        val f = projectDir(projectPath)?.let { File(it, "current.txt") } ?: return null
        return try {
            if (f.exists()) f.readText(Charsets.UTF_8).trim().ifEmpty { null } else null
        } catch (_: Exception) {
            null
        }
    }

    fun setCurrent(projectPath: String?, id: String) {
        val dir = projectDir(projectPath) ?: return
        try {
            dir.mkdirs()
            File(dir, "current.txt").writeText(id, Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }

    // ---- load / save / delete / list -----------------------------------------------------------------

    fun load(projectPath: String?, id: String): SavedChat? {
        synchronized(cache) {
            cache[cacheKey(projectPath, id)]?.let { return it }
        }
        val f = projectDir(projectPath)?.let { File(it, "$id.json") } ?: return null
        if (!f.exists()) return null
        return try {
            val o = JSONObject(f.readText(Charsets.UTF_8))
            val arr = o.optJSONArray("messages") ?: JSONArray()
            val msgs = ArrayList<ChatMessage>()
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                msgs.add(ChatMessage(m.optString("role"), m.optString("text")))
            }
            SavedChat(
                id = id,
                agent = o.optString("agent"),
                sessionId = o.optString("sessionId").ifEmpty { null },
                updated = o.optLong("updated", f.lastModified()),
                messages = msgs,
            )
        } catch (_: Exception) {
            null
        }
    }

    /** [messages] must be a copy the caller will not change. "system" notes are not saved. */
    fun save(projectPath: String?, id: String, agent: String, sessionId: String?, messages: List<ChatMessage>) {
        val keep = messages
            .filter { it.role != "system" }
            .takeLast(MAX_MESSAGES)
            .map { ChatMessage(it.role, it.text.take(MAX_TEXT)) }
        // A chat nobody has written in is not worth keeping.
        if (keep.none { it.role == "user" }) return

        val chat = SavedChat(id, agent, sessionId, System.currentTimeMillis(), keep)
        synchronized(cache) { cache[cacheKey(projectPath, id)] = chat }
        val dir = projectDir(projectPath) ?: return
        io.execute {
            try {
                dir.mkdirs()
                val arr = JSONArray()
                for (m in keep) arr.put(JSONObject().put("role", m.role).put("text", m.text))
                val o = JSONObject()
                    .put("id", id)
                    .put("agent", agent)
                    .put("updated", chat.updated)
                    .put("messages", arr)
                if (sessionId != null) o.put("sessionId", sessionId)
                val target = File(dir, "$id.json")
                val tmp = File(dir, "$id.json.tmp")
                tmp.writeText(o.toString(), Charsets.UTF_8)
                if (!tmp.renameTo(target)) {
                    target.delete()
                    tmp.renameTo(target)
                }
            } catch (_: Exception) {
            }
        }
    }

    fun delete(projectPath: String?, id: String) {
        synchronized(cache) { cache.remove(cacheKey(projectPath, id)) }
        val dir = projectDir(projectPath) ?: return
        try {
            File(dir, "$id.json").delete()
            val cur = File(dir, "current.txt")
            if (cur.exists() && cur.readText(Charsets.UTF_8).trim() == id) cur.delete()
        } catch (_: Exception) {
        }
    }

    /** All saved chats of a project, newest first. */
    fun list(projectPath: String?): List<ChatInfo> {
        migrateLegacy(projectPath)
        val ids = LinkedHashSet<String>()
        projectDir(projectPath)?.listFiles()?.forEach {
            if (it.name.endsWith(".json")) ids.add(it.name.removeSuffix(".json"))
        }
        val prefix = projectKey(projectPath) + "/"
        synchronized(cache) {
            cache.keys.filter { it.startsWith(prefix) }.forEach { ids.add(it.removePrefix(prefix)) }
        }
        val out = ArrayList<ChatInfo>()
        for (id in ids) {
            val c = load(projectPath, id) ?: continue
            if (c.messages.none { it.role == "user" }) continue
            out.add(ChatInfo(id, titleOf(c.messages), c.updated, c.messages.count { it.role == "user" || it.role == "agent" }, c.agent))
        }
        return out.sortedByDescending { it.updated }
    }

    private fun titleOf(messages: List<ChatMessage>): String {
        val first = messages.firstOrNull { it.role == "user" }?.text.orEmpty()
        val line = first.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: "Untitled chat"
        return if (line.length > 48) line.take(48).trimEnd() + "…" else line
    }

    /**
     * The first version of the history kept one file per project (`history/<key>.json`). Turn it into a
     * normal chat once, so nothing the user already has is lost.
     */
    private fun migrateLegacy(projectPath: String?) {
        val root = historyRoot() ?: return
        val old = File(root, projectKey(projectPath) + ".json")
        if (!old.exists()) return
        try {
            val arr = JSONObject(old.readText(Charsets.UTF_8)).optJSONArray("messages") ?: JSONArray()
            val dir = File(root, projectKey(projectPath))
            dir.mkdirs()
            val o = JSONObject()
                .put("id", "earlier")
                .put("agent", "")
                .put("updated", old.lastModified())
                .put("messages", arr)
            File(dir, "earlier.json").writeText(o.toString(), Charsets.UTF_8)
            val cur = File(dir, "current.txt")
            if (!cur.exists()) cur.writeText("earlier", Charsets.UTF_8)
            old.delete()
        } catch (_: Exception) {
        }
    }

    /**
     * A short plain-text summary of an earlier conversation. Used when the agent cannot resume its own
     * session, so it still knows what was said.
     */
    fun contextFor(messages: List<ChatMessage>): String? {
        val talk = messages.filter { it.role == "user" || it.role == "agent" }
        if (talk.isEmpty()) return null
        val sb = StringBuilder()
        for (m in talk) {
            sb.append(if (m.role == "user") "User: " else "Assistant: ")
            sb.append(m.text.take(1500)).append("\n\n")
        }
        val s = sb.toString().trim()
        return if (s.length > MAX_CONTEXT) s.takeLast(MAX_CONTEXT) else s
    }
}
