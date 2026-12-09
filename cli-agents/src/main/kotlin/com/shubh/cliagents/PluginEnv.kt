package com.shubh.cliagents

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Properties

/**
 * Where things live. Filled in by [CliAgentsPlugin.register] from the host:
 *  - [dataDir]   the plugin's private data folder (can hold symlinks, which the Ubuntu rootfs needs)
 *  - [nativeDir] the folder where the installer unpacked this plugin's native libraries (PRoot);
 *                this is the only place Android lets us run programs from
 */
object PluginEnv {
    @Volatile var dataDir: File? = null
    @Volatile var nativeDir: File? = null

    /** Set when the host cannot give us what we need (for example an IDE that is too old). */
    @Volatile var problem: String? = null

    val rootfsDir: File?
        get() = dataDir?.let { File(it, "ubuntu") }

    fun nativeLib(fileName: String): File? =
        nativeDir?.let { File(it, fileName) }?.takeIf { it.exists() }

    private fun settingsFile(): File? = dataDir?.let { File(it, "settings.properties") }

    fun getSetting(key: String): String {
        val f = settingsFile() ?: return ""
        if (!f.exists()) return ""
        return try {
            val p = Properties()
            FileInputStream(f).use { p.load(it) }
            p.getProperty(key, "")
        } catch (_: Exception) {
            ""
        }
    }

    fun putSetting(key: String, value: String) {
        val f = settingsFile() ?: return
        try {
            val p = Properties()
            if (f.exists()) FileInputStream(f).use { p.load(it) }
            p.setProperty(key, value)
            f.parentFile?.mkdirs()
            FileOutputStream(f).use { p.store(it, null) }
        } catch (_: Exception) {
        }
    }

    /** Folder bind-mounted into the rootfs as /logs so the agent can read dumps. */
    fun logsDir(): File? = dataDir?.let { File(it, "logs") }

    /**
     * Dump a recent logcat snapshot for the agent. Written to /logs/logcat.txt inside the rootfs
     * (host path: dataDir/logs/logcat.txt). Safe to call often; failures are ignored.
     */
    fun dumpLogcat(lines: Int = 400) {
        val dir = logsDir() ?: return
        try {
            dir.mkdirs()
            val proc = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", lines.toString()))
            val text = try {
                proc.inputStream.bufferedReader(Charsets.UTF_8).readText()
            } finally {
                try {
                    proc.destroy()
                } catch (_: Exception) {
                }
            }
            File(dir, "logcat.txt").writeText(
                "# logcat dump (${System.currentTimeMillis()})\n$text",
                Charsets.UTF_8,
            )
        } catch (e: Exception) {
            try {
                File(dir, "logcat.txt").writeText(
                    "# logcat dump failed: ${e.message ?: e.javaClass.simpleName}\n",
                    Charsets.UTF_8,
                )
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Write a short build note the agent can read at /logs/build.txt. Call this when you have
     * build output text (for example after a local assemble).
     */
    fun writeBuildLog(text: String) {
        val dir = logsDir() ?: return
        try {
            dir.mkdirs()
            File(dir, "build.txt").writeText(
                "# build log (${System.currentTimeMillis()})\n$text",
                Charsets.UTF_8,
            )
        } catch (_: Exception) {
        }
    }
}
