package com.shubh.cliagents

import androidx.compose.runtime.mutableStateListOf
import java.io.File
import java.util.concurrent.Executors

interface ProcessListener {
    fun onOutput(data: String)
    fun onError(data: String)
    fun onExit(code: Int)
}

/** A running process inside the rootfs. */
class RunHandle internal constructor(private val process: Process) {
    private val writer = Executors.newSingleThreadExecutor { r ->
        Thread(r, "cli-agents-stdin").apply { isDaemon = true }
    }

    fun write(text: String) {
        val os = process.outputStream
        val bytes = text.toByteArray(Charsets.UTF_8)
        writer.execute {
            try {
                os.write(bytes)
                os.flush()
            } catch (_: Exception) {
            }
        }
    }

    fun kill() {
        try {
            process.destroyForcibly()
        } catch (_: Exception) {
        }
        writer.shutdown()
    }
}

/**
 * Starts commands inside the Ubuntu rootfs with PRoot. PRoot is packaged in this plugin's APK as native
 * libraries, because Android only lets an app run programs from there.
 */
object Runner {
    /** Setup and debug output shown in the Setup tab. */
    val log = mutableStateListOf<String>()

    /** How many PRoot processes started by [start] are still running. */
    private val live = java.util.concurrent.atomic.AtomicInteger(0)

    fun append(line: String) {
        synchronized(log) {
            log.add(line)
            while (log.size > 400) log.removeAt(0)
        }
    }

    fun clearLog() {
        synchronized(log) { log.clear() }
    }

    /**
     * @param cwd         a path inside the rootfs
     * @param bindProject a real folder on the phone to show inside the rootfs as /workspace, or null
     * @param mergeStderr false keeps stderr separate; ACP needs a clean stdout
     */
    fun start(
        command: List<String>,
        cwd: String,
        bindProject: String?,
        mergeStderr: Boolean,
        extraEnv: Map<String, String>,
        listener: ProcessListener,
    ): RunHandle? {
        val rootfs = PluginEnv.rootfsDir
        val dataDir = PluginEnv.dataDir
        val nativeDir = PluginEnv.nativeDir
        val proot = PluginEnv.nativeLib("libproot.so")
        val loader = PluginEnv.nativeLib("libproot-loader.so")
        if (rootfs == null || dataDir == null || nativeDir == null) {
            listener.onError(PluginEnv.problem ?: "The plugin could not find its folders in this CodeAssist.")
            return null
        }
        if (proot == null || loader == null) {
            listener.onError("PRoot is missing from the plugin APK (this phone's CPU may not be arm64).")
            return null
        }
        // Ubuntu usrmerge: bash lives at usr/bin/bash (/bin is a symlink)
        val bash = File(rootfs, "usr/bin/bash")
        val bashAlt = File(rootfs, "bin/bash")
        if (!bash.exists() && !bashAlt.exists()) {
            listener.onError("Ubuntu is not installed yet. Open the Setup tab first.")
            return null
        }

        // Permissions often get lost on Android after extraction — fix every time
        try {
            Setup.ensureExecutable(rootfs)
            append("[proot] permissions fixed on rootfs")
        } catch (e: Exception) {
            append("[proot] permission fix warning: ${e.message}")
        }

        // Host-side temp dir for PRoot's own files (must be writable + executable)
        val tmp = File(dataDir, "proot-tmp")
        try {
            if (tmp.exists()) {
                // clean stale proot-* files that can confuse later runs; but not while another PRoot process of ours
                // (the team of agents starts several) is running: it still uses its own files in this folder
                if (live.get() == 0) {
                    tmp.listFiles()?.forEach { f ->
                        if (f.name.startsWith("proot-")) f.delete()
                    }
                }
            } else {
                tmp.mkdirs()
            }
            tmp.setReadable(true, false)
            tmp.setWritable(true, false)
            tmp.setExecutable(true, false)
            try {
                android.system.Os.chmod(tmp.absolutePath, 493) // 0755
            } catch (_: Exception) {
            }
        } catch (e: Exception) {
            append("[proot] tmp setup warning: ${e.message}")
        }

        val rootTmp = File(rootfs, "tmp")
        if (!rootTmp.exists()) rootTmp.mkdirs()
        try {
            android.system.Os.chmod(rootTmp.absolutePath, 493)
        } catch (_: Exception) {
            rootTmp.setReadable(true, false)
            rootTmp.setWritable(true, false)
            rootTmp.setExecutable(true, false)
        }

        val args = ArrayList<String>()
        args.add(proot.absolutePath)
        // Android does not allow hard links in app storage; dpkg needs them (status-old backup, etc.).
        // --link2symlink makes PRoot turn every hard link into a symlink.
        args.add("--link2symlink")
        args.addAll(listOf("-r", rootfs.absolutePath))
        args.addAll(listOf("-b", "/dev", "-b", "/proc", "-b", "/sys"))
        args.addAll(listOf("-b", rootfs.absolutePath + "/tmp:/dev/shm"))
        args.addAll(listOf("-b", tmp.absolutePath + ":/tmp/proot-tmp"))
        if (bindProject != null) args.addAll(listOf("-b", "$bindProject:/workspace"))
        // Host log dumps the agent can read (build notes + logcat).
        val logsDir = File(dataDir, "logs")
        try {
            logsDir.mkdirs()
        } catch (_: Exception) {
        }
        args.addAll(listOf("-b", logsDir.absolutePath + ":/logs"))
        args.addAll(listOf("-w", cwd, "-0"))
        // Prefer real path over /bin symlink to avoid extra resolution issues
        val fixedCommand = if (command.isNotEmpty() && (command[0] == "/bin/bash" || command[0] == "bash")) {
            listOf("/usr/bin/bash") + command.drop(1)
        } else {
            command
        }
        args.addAll(fixedCommand)

        val pb = ProcessBuilder(args)
        pb.redirectErrorStream(mergeStderr)
        val env = pb.environment()
        env["PROOT_LOADER"] = loader.absolutePath
        env["PROOT_TMP_DIR"] = tmp.absolutePath
        env["PROOT_NO_SECCOMP"] = "1"
        env["LD_LIBRARY_PATH"] = listOf(
            nativeDir.absolutePath,
            rootfs.absolutePath + "/usr/lib",
            rootfs.absolutePath + "/usr/lib/aarch64-linux-gnu",
        ).joinToString(":")
        env["HOME"] = "/root"
        env["TERM"] = "dumb"
        // Android sets TMPDIR to the IDE's cache folder, which does not exist inside the rootfs.
        env["TMPDIR"] = "/tmp"
        env["PATH"] = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
        env.putAll(extraEnv)

        val p: Process
        try {
            p = pb.start()
        } catch (e: Exception) {
            listener.onError("Could not start PRoot: ${e.message ?: e.javaClass.simpleName}")
            return null
        }

        val handle = RunHandle(p)
        live.incrementAndGet()
        val outThread = pump(p.inputStream, "cli-agents-stdout") { listener.onOutput(it) }
        val errThread = if (mergeStderr) null else pump(p.errorStream, "cli-agents-stderr") { listener.onError(it) }
        val waiter = Thread({
            val code = try {
                p.waitFor()
            } catch (_: Exception) {
                -1
            }
            live.decrementAndGet()
            outThread.join(2000)
            errThread?.join(2000)
            listener.onExit(code)
        }, "cli-agents-wait")
        waiter.isDaemon = true
        waiter.start()
        return handle
    }

    private fun pump(stream: java.io.InputStream, name: String, sink: (String) -> Unit): Thread {
        val t = Thread({
            try {
                val reader = stream.reader(Charsets.UTF_8)
                val buf = CharArray(4096)
                while (true) {
                    val n = reader.read(buf)
                    if (n < 0) break
                    if (n > 0) sink(String(buf, 0, n))
                }
            } catch (_: Exception) {
            }
        }, name)
        t.isDaemon = true
        t.start()
        return t
    }
}
