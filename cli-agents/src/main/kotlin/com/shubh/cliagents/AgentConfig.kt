package com.shubh.cliagents

import org.json.JSONObject
import java.io.File

/**
 * Settings that change how the agents behave.
 *
 * "Ask before acting": OpenCode decides what needs approval from the `permission` block of its config
 * (`"ask"` = prompt, `"allow"` = run). OpenCode reads its global config from
 * `~/.config/opencode/opencode.json`, which inside our Ubuntu is `<rootfs>/root/.config/opencode/opencode.json`.
 * When it asks, it sends ACP `session/request_permission`, which the chat shows as Allow / Deny buttons.
 */
object AgentConfig {
    private const val KEY_ASK = "ask_permission"
    private val GUARDED = listOf("edit", "bash", "webfetch")

    /** Off by default so the agent can edit, build and download freely. User can turn it on in Settings. */
    fun askBeforeActing(): Boolean = PluginEnv.getSetting(KEY_ASK) == "1"

    fun setAskBeforeActing(on: Boolean) {
        PluginEnv.putSetting(KEY_ASK, if (on) "1" else "0")
    }

    /**
     * Writes the OpenCode permission block that matches the setting. Only touches a `permission` block that
     * we wrote ourselves: if the user has their own, it is left alone.
     */
    fun applyOpenCode() {
        val root = PluginEnv.rootfsDir ?: return
        val file = File(root, "root/.config/opencode/opencode.json")
        try {
            val cfg: JSONObject = if (file.exists()) {
                try {
                    JSONObject(file.readText(Charsets.UTF_8))
                } catch (_: Exception) {
                    file.copyTo(File(file.parentFile, "opencode.json.bak"), overwrite = true)
                    JSONObject()
                }
            } else {
                JSONObject()
            }

            val current = cfg.optJSONObject("permission")
            val isOurs = isOurBlock(current)
            if (askBeforeActing()) {
                if (current != null && !isOurs) {
                    Runner.append("[config] OpenCode already has its own permission settings; left unchanged.")
                    return
                }
                val block = JSONObject()
                for (name in GUARDED) block.put(name, "ask")
                cfg.put("permission", block)
            } else {
                if (current != null && !isOurs) return
                cfg.remove("permission")
            }
            if (!cfg.has("\$schema")) cfg.put("\$schema", "https://opencode.ai/config.json")

            file.parentFile?.mkdirs()
            file.writeText(cfg.toString(2), Charsets.UTF_8)
        } catch (e: Exception) {
            Runner.append("[config] Could not update OpenCode permissions: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /**
     * Earlier versions let you paste a CodeAssist "Connect an AI app" link, which was written into OpenCode's config as
     * `mcp.codeassist`. That feature is gone: this removes the saved link and that config entry, so the secret does not
     * stay on the phone. Does nothing when there is nothing to remove.
     */
    fun removeOldMcpLink() {
        try {
            if (PluginEnv.getSetting("codeassist_link").isNotEmpty()) PluginEnv.putSetting("codeassist_link", "")
        } catch (_: Exception) {
        }
        val file = configFile() ?: return
        try {
            val cfg = readConfig(file)
            val mcp = cfg.optJSONObject("mcp") ?: return
            if (!mcp.has("codeassist")) return
            mcp.remove("codeassist")
            if (mcp.length() == 0) cfg.remove("mcp") else cfg.put("mcp", mcp)
            file.writeText(cfg.toString(2), Charsets.UTF_8)
        } catch (e: Exception) {
            Runner.append("[config] Could not remove the old tool link: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun configFile(): File? {
        val root = PluginEnv.rootfsDir ?: return null
        return File(root, "root/.config/opencode/opencode.json")
    }

    private fun readConfig(file: File): JSONObject =
        if (file.exists()) {
            try {
                JSONObject(file.readText(Charsets.UTF_8))
            } catch (_: Exception) {
                JSONObject()
            }
        } else {
            JSONObject()
        }

    /** The `model` key ("provider/model") of OpenCode's global config, or null if none is set. */
    fun currentModel(): String? {
        val file = configFile() ?: return null
        return readConfig(file).optString("model").ifEmpty { null }
    }

    /** Saves the model OpenCode uses next time it starts. Restart the agent for it to take effect. */
    fun setModel(id: String) {
        val file = configFile() ?: return
        try {
            val cfg = readConfig(file)
            cfg.put("model", id)
            if (!cfg.has("\$schema")) cfg.put("\$schema", "https://opencode.ai/config.json")
            file.parentFile?.mkdirs()
            file.writeText(cfg.toString(2), Charsets.UTF_8)
        } catch (e: Exception) {
            Runner.append("[config] Could not save the model: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /**
     * The thinking level ("variant": low, medium, high ...) saved for the Build agent, or null if none. The same level is
     * written for the Plan agent, so both think the same.
     */
    fun currentVariant(): String? {
        val file = configFile() ?: return null
        return readConfig(file).optJSONObject("agent")?.optJSONObject("build")?.optString("variant")?.ifEmpty { null }
    }

    /**
     * Saves the thinking level OpenCode uses next time it starts (null removes it, so the model's normal behaviour is
     * used). It goes into `agent.build.variant` and `agent.plan.variant`. Restart the agent for it to take effect.
     */
    fun setVariant(variant: String?) {
        val file = configFile() ?: return
        try {
            val cfg = readConfig(file)
            val agent = cfg.optJSONObject("agent") ?: JSONObject()
            for (name in listOf("build", "plan")) {
                val a = agent.optJSONObject(name) ?: JSONObject()
                if (variant == null) a.remove("variant") else a.put("variant", variant)
                if (a.length() == 0) agent.remove(name) else agent.put(name, a)
            }
            if (agent.length() == 0) cfg.remove("agent") else cfg.put("agent", agent)
            if (!cfg.has("\$schema")) cfg.put("\$schema", "https://opencode.ai/config.json")
            file.parentFile?.mkdirs()
            file.writeText(cfg.toString(2), Charsets.UTF_8)
        } catch (e: Exception) {
            Runner.append("[config] Could not save the thinking level: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun isOurBlock(block: JSONObject?): Boolean {
        if (block == null) return false
        if (block.length() != GUARDED.size) return false
        return GUARDED.all { block.optString(it) == "ask" }
    }
}
