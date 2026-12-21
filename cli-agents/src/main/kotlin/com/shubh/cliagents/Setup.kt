package com.shubh.cliagents

import android.system.Os
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.Paths

/**
 * Everything the Setup tab does: download Ubuntu, then install Node.js and the agents inside it.
 * State is Compose state, so the panel updates by itself; work runs on background threads.
 */
object Setup {
    private const val ROOTFS_URL =
        "https://cdimage.ubuntu.com/ubuntu-base/releases/jammy/release/ubuntu-base-22.04-base-arm64.tar.gz"

    /** Official Node.js Linux arm64 binary tarball (no apt). Pin an LTS build. */
    private const val NODE_VERSION = "v26.15.0"
    private const val NODE_URL =
        "https://nodejs.org/dist/v26.15.0/node-v26.15.0-linux-arm64.tar.gz"

    var busy by mutableStateOf(false)
        private set
    var progress by mutableStateOf("")
        private set
    var rootfsReady by mutableStateOf(false)
        private set
    var nodeReady by mutableStateOf(false)
        private set
    /** Gemini CLI was removed from the plugin. True only while an old install is still on disk. */
    var geminiLeftover by mutableStateOf(false)
        private set
    var opencodeReady by mutableStateOf(false)
        private set

    /** True while an install script is running that can be stopped with [cancel]. */
    var cancellable by mutableStateOf(false)
        private set
    private var currentHandle: RunHandle? = null

    /** Looks at the files on disk. Cheap, safe to call often. */
    fun refresh() {
        val root = PluginEnv.rootfsDir
        if (root == null) {
            rootfsReady = false
            nodeReady = false
            geminiLeftover = false
            opencodeReady = false
            return
        }
        rootfsReady = File(root, "bin/bash").exists()
        nodeReady = hasBinary(root, "node")
        geminiLeftover = hasBinary(root, "gemini")
        opencodeReady = hasBinary(root, "opencode")
    }

    private fun hasBinary(root: File, name: String): Boolean {
        for (dir in listOf("usr/bin", "usr/local/bin")) {
            val f = File(root, "$dir/$name")
            if (f.exists() || Files.isSymbolicLink(f.toPath())) return true
        }
        return false
    }

    // ---- Step 1: Ubuntu -------------------------------------------------------------------------------

    fun installRootfs() {
        if (busy) return
        val data = PluginEnv.dataDir
        val root = PluginEnv.rootfsDir
        if (data == null || root == null) {
            progress = PluginEnv.problem ?: "The plugin could not find its folders in this CodeAssist."
            return
        }
        busy = true
        progress = "Starting download ..."
        Runner.append("[setup] Downloading Ubuntu ...")
        val t = Thread({
            try {
                val archive = File(data, "ubuntu-base.tar.gz")
                download(archive)
                if (root.exists()) root.deleteRecursively()
                root.mkdirs()
                extract(archive, root)
                configure(root)
                archive.delete()
                Runner.append("[setup] Ubuntu is ready.")
                progress = "Ubuntu is ready."
            } catch (e: Exception) {
                Runner.append("[setup] Failed: ${e.message ?: e.javaClass.simpleName}")
                progress = "Failed: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                busy = false
                refresh()
            }
        }, "cli-agents-rootfs")
        t.isDaemon = true
        t.start()
    }

    private fun download(target: File) {
        downloadTo(ROOTFS_URL, target) { done, total ->
            val mb = done / 1048576
            progress = if (total > 0) {
                "Downloading Ubuntu: $mb / ${total / 1048576} MB"
            } else {
                "Downloading Ubuntu: $mb MB"
            }
        }
    }

    /** Host-side HTTP download with progress. Used for Ubuntu and Node.js binaries. */
    private fun downloadTo(url: String, target: File, onProgress: (done: Long, total: Long) -> Unit) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 20000
        conn.readTimeout = 60000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "CLI-Agents/1.0")
        try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("Download failed: HTTP ${conn.responseCode} for $url")
            }
            val total = conn.contentLengthLong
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
                        if (done - lastShown > 512 * 1024) {
                            lastShown = done
                            onProgress(done, total)
                        }
                    }
                }
            }
            onProgress(done, total)
        } finally {
            conn.disconnect()
        }
    }

    private fun extract(archive: File, root: File) {
        val rootPath = root.canonicalPath
        var count = 0
        GzipCompressorInputStream(BufferedInputStream(FileInputStream(archive), 65536)).use { gz ->
            TarArchiveInputStream(gz).use { tar ->
                while (true) {
                    val entry: TarArchiveEntry = tar.nextEntry ?: break
                    val name = entry.name.removePrefix("./").trimEnd('/')
                    if (name.isEmpty()) continue
                    val dest = File(root, name)
                    if (!dest.canonicalPath.startsWith(rootPath)) continue

                    when {
                        entry.isDirectory -> {
                            dest.mkdirs()
                            try {
                                Os.chmod(dest.absolutePath, 493) // 0755
                            } catch (_: Exception) {
                                dest.setReadable(true, false)
                                dest.setWritable(true, true)
                                dest.setExecutable(true, false)
                            }
                        }
                        entry.isSymbolicLink -> {
                            dest.parentFile?.mkdirs()
                            if (dest.exists() || Files.isSymbolicLink(dest.toPath())) dest.delete()
                            Files.createSymbolicLink(dest.toPath(), Paths.get(entry.linkName))
                        }
                        entry.isLink -> {
                            dest.parentFile?.mkdirs()
                            val target = File(root, entry.linkName.removePrefix("./"))
                            if (dest.exists()) dest.delete()
                            try {
                                Files.createLink(dest.toPath(), target.toPath())
                            } catch (_: Exception) {
                                if (target.exists()) target.copyTo(dest, overwrite = true)
                            }
                        }
                        entry.isFile -> {
                            dest.parentFile?.mkdirs()
                            FileOutputStream(dest).use { out -> tar.copyTo(out) }
                            // Prefer Os.chmod — File.setExecutable is unreliable on Android
                            val mode = if ((entry.mode and 0b001_001_001) != 0) 493 else 420 // 0755 or 0644
                            try {
                                Os.chmod(dest.absolutePath, mode)
                            } catch (_: Exception) {
                                dest.setReadable(true, false)
                                dest.setWritable(true, true)
                                if ((entry.mode and 0b001_001_001) != 0) dest.setExecutable(true, false)
                            }
                        }
                        else -> {
                            // device nodes, fifos: not needed (/dev is bound from the phone)
                        }
                    }
                    count++
                    if (count % 400 == 0) progress = "Unpacking Ubuntu: $count files"
                }
            }
        }
    }

    /** Small fixes so apt, network and PRoot can actually run binaries. */
    private fun configure(root: File) {
        val resolv = File(root, "etc/resolv.conf")
        if (resolv.exists() || Files.isSymbolicLink(resolv.toPath())) resolv.delete()
        resolv.parentFile?.mkdirs()
        resolv.writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n")

        val aptConf = File(root, "etc/apt/apt.conf.d/99proot")
        aptConf.parentFile?.mkdirs()
        aptConf.writeText(
            """
            APT::Sandbox::User "root";
            Dpkg::Options {
                "--force-confdef";
                "--force-confold";
            };
            """.trimIndent() + "\n",
        )

        // Directories apt/dpkg must be able to write
        val writableDirs = listOf(
            "tmp", "root", "var", "var/tmp", "var/log", "var/cache",
            "var/cache/apt", "var/cache/apt/archives", "var/cache/apt/archives/partial",
            "var/lib", "var/lib/dpkg", "var/lib/dpkg/updates", "var/lib/dpkg/info",
            "var/lib/dpkg/alternatives", "var/lib/apt", "var/lib/apt/lists",
            "var/lib/apt/lists/partial", "etc/apt/apt.conf.d",
        )
        for (rel in writableDirs) {
            val d = File(root, rel)
            d.mkdirs()
            try {
                Os.chmod(d.absolutePath, 511) // 0777 — proot + android need broad write
            } catch (_: Exception) {
                d.setReadable(true, false)
                d.setWritable(true, false)
                d.setExecutable(true, false)
            }
        }

        // dpkg status file must be writable (backup status-old is created next to it)
        val status = File(root, "var/lib/dpkg/status")
        if (status.exists()) {
            try {
                Os.chmod(status.absolutePath, 438) // 0666
            } catch (_: Exception) {
                status.setReadable(true, false)
                status.setWritable(true, false)
            }
        }

        // Android often drops +x after Java extraction. Force it on everything that must run.
        fixPermissions(root)
    }

    /** Public so Runner can re-apply +x just before starting a process. */
    fun ensureExecutable(root: File) = fixPermissions(root)

    /**
     * Force 0755 on everything PRoot needs to exec.
     * Android's File.setExecutable() is unreliable — use Os.chmod instead.
     */
    private fun fixPermissions(root: File) {
        // 0755 = rwxr-xr-x
        val modeDir = 493
        val modeExe = 493

        fun chmod(path: String, mode: Int) {
            try {
                Os.chmod(path, mode)
            } catch (_: Exception) {
                try {
                    val f = File(path)
                    f.setReadable(true, false)
                    f.setExecutable(true, false)
                    if (f.isDirectory) f.setWritable(true, true)
                } catch (_: Exception) {
                }
            }
        }

        fun chmodFile(f: File, mode: Int) {
            // Resolve symlinks so we chmod the real file, not the link
            val target = try {
                f.canonicalFile
            } catch (_: Exception) {
                f
            }
            if (target.exists()) chmod(target.absolutePath, mode)
            // Also chmod the path itself in case canonical failed
            if (f.exists() || Files.isSymbolicLink(f.toPath())) {
                try {
                    chmod(f.absolutePath, mode)
                } catch (_: Exception) {
                }
            }
        }

        // Critical directories must be searchable (and some writable for apt/dpkg)
        val dirs = listOf(
            "", "bin", "sbin", "usr", "usr/bin", "usr/sbin", "usr/lib", "usr/lib64",
            "lib", "lib64", "lib/aarch64-linux-gnu", "usr/lib/aarch64-linux-gnu",
            "tmp", "root", "etc", "var", "var/tmp", "var/log", "var/cache",
            "var/cache/apt", "var/cache/apt/archives", "var/lib", "var/lib/dpkg",
            "var/lib/apt", "dev", "proc", "sys",
        )
        for (rel in dirs) {
            val d = if (rel.isEmpty()) root else File(root, rel)
            if (d.exists()) {
                // 0777 for var/* so dpkg can write status-old etc.
                val mode = if (rel.startsWith("var") || rel == "tmp") 511 else modeDir
                chmodFile(d, mode)
            }
        }

        // dpkg status + lock files must be writable
        for (rel in listOf("var/lib/dpkg/status", "var/lib/dpkg/lock", "var/lib/dpkg/lock-frontend")) {
            val f = File(root, rel)
            if (f.exists()) {
                try {
                    Os.chmod(f.absolutePath, 438) // 0666
                } catch (_: Exception) {
                    f.setReadable(true, false)
                    f.setWritable(true, false)
                }
            }
        }

        // Every file in bin/sbin trees must be executable (bash, sh, apt, dpkg, ...)
        val binTrees = listOf("bin", "sbin", "usr/bin", "usr/sbin", "usr/local/bin")
        for (rel in binTrees) {
            val dir = File(root, rel)
            // Follow symlink (Ubuntu usrmerge: /bin -> usr/bin)
            val real = try {
                dir.canonicalFile
            } catch (_: Exception) {
                dir
            }
            if (!real.isDirectory) continue
            real.listFiles()?.forEach { f ->
                if (f.isFile || Files.isSymbolicLink(f.toPath())) {
                    chmodFile(f, modeExe)
                }
            }
        }

        // Dynamic linker — without +x every ELF fails with "Permission denied"
        val linkers = listOf(
            "lib/ld-linux-aarch64.so.1",
            "lib64/ld-linux-aarch64.so.1",
            "usr/lib/aarch64-linux-gnu/ld-linux-aarch64.so.1",
            "lib/aarch64-linux-gnu/ld-linux-aarch64.so.1",
            "usr/lib/ld-linux-aarch64.so.1",
        )
        for (rel in linkers) {
            val f = File(root, rel)
            if (f.exists() || Files.isSymbolicLink(f.toPath())) {
                chmodFile(f, modeExe)
            }
        }

        // Shared libs need to be readable; linkers inside lib dirs need +x
        val libDirs = listOf(
            "lib", "lib64", "usr/lib", "usr/lib64",
            "lib/aarch64-linux-gnu", "usr/lib/aarch64-linux-gnu",
        )
        for (rel in libDirs) {
            val dir = File(root, rel)
            val real = try {
                dir.canonicalFile
            } catch (_: Exception) {
                dir
            }
            if (!real.isDirectory) continue
            chmodFile(real, modeDir)
            real.listFiles()?.forEach { f ->
                if (f.isFile || Files.isSymbolicLink(f.toPath())) {
                    val name = f.name
                    if (name.startsWith("ld-") || name.contains("ld-linux")) {
                        chmodFile(f, modeExe)
                    } else {
                        // readable is enough for .so files
                        try {
                            Os.chmod(f.canonicalFile.absolutePath, 420) // 0644
                        } catch (_: Exception) {
                            f.setReadable(true, false)
                        }
                    }
                }
            }
        }

        // Explicitly hit bash / sh no matter where they live
        for (name in listOf("bash", "sh", "dash", "apt-get", "apt", "dpkg")) {
            for (rel in listOf("bin/$name", "usr/bin/$name", "sbin/$name", "usr/sbin/$name")) {
                val f = File(root, rel)
                if (f.exists() || Files.isSymbolicLink(f.toPath())) {
                    chmodFile(f, modeExe)
                }
            }
        }
    }

    // ---- Steps 2-4: install inside Ubuntu ---------------------------------------------------------------

    /** Common preamble: make dpkg/apt writable inside PRoot, then recover. */
    private val aptPreamble = """
        export DEBIAN_FRONTEND=noninteractive
        export APT_LISTCHANGES_FRONTEND=none
        export TMPDIR=/tmp

        # Show dpkg's own messages (a pty can swallow them) and skip fsync work. If the script fails,
        # print the last dpkg lines so the real error is visible in the Setup log.
        mkdir -p /etc/apt/apt.conf.d /etc/dpkg/dpkg.cfg.d
        echo 'Dpkg::Use-Pty "0";' > /etc/apt/apt.conf.d/98nopty
        echo 'force-unsafe-io' > /etc/dpkg/dpkg.cfg.d/90unsafe-io
        trap 'rc=${'$'}?; if [ ${'$'}rc -ne 0 ]; then echo "--- last dpkg messages ---"; tail -n 40 /var/log/apt/term.log 2>/dev/null; tail -n 25 /var/log/dpkg.log 2>/dev/null; fi' EXIT

        # PRoot + Android often leave /var read-only — fix before any dpkg call
        mkdir -p /var/lib/dpkg/updates /var/lib/dpkg/info /var/lib/dpkg/alternatives
        mkdir -p /var/cache/apt/archives/partial /var/lib/apt/lists/partial /var/log
        chmod -R a+rwx /var/lib/dpkg /var/cache/apt /var/lib/apt /var/log /tmp 2>/dev/null || true
        chmod a+rw /var/lib/dpkg/status 2>/dev/null || true

        dpkg --configure -a || true
        apt-get -f install -y || true
    """.trimIndent()

    /**
     * Install Node.js by downloading the official arm64 binary tarball on the host (Java),
     * then unpacking it into the Ubuntu rootfs at /usr/local. No apt, no PRoot, no terminal script.
     * Much faster than the old nodesource + apt path (often under a minute on a normal connection).
     */
    fun installNode() {
        if (busy) return
        val data = PluginEnv.dataDir
        val root = PluginEnv.rootfsDir
        if (data == null || root == null) {
            progress = PluginEnv.problem ?: "The plugin could not find its folders in this CodeAssist."
            return
        }
        if (!rootfsReady) {
            progress = "Install Ubuntu first."
            return
        }
        busy = true
        progress = "Downloading Node.js $NODE_VERSION ..."
        Runner.append("[setup] Downloading Node.js $NODE_VERSION (official binary, no apt) ...")
        val t = Thread({
            try {
                val archive = File(data, "node-linux-arm64.tar.gz")
                downloadTo(NODE_URL, archive) { done, total ->
                    val mb = done / 1048576
                    progress = if (total > 0) {
                        "Downloading Node.js: $mb / ${total / 1048576} MB"
                    } else {
                        "Downloading Node.js: $mb MB"
                    }
                }
                progress = "Extracting Node.js ..."
                Runner.append("[setup] Extracting Node.js ...")
                val staging = File(data, "node-extract")
                if (staging.exists()) staging.deleteRecursively()
                staging.mkdirs()
                extract(archive, staging)

                val top = staging.listFiles()?.firstOrNull { it.isDirectory }
                    ?: throw IllegalStateException("Node archive had no top folder")
                val dest = File(root, "usr/local")
                dest.mkdirs()
                for (name in listOf("bin", "lib", "share", "include")) {
                    val src = File(top, name)
                    if (src.exists()) copyTree(src, File(dest, name))
                }
                // Make sure node/npm/npx are executable inside the rootfs.
                val binDir = File(dest, "bin")
                binDir.listFiles()?.forEach { f ->
                    if (f.isFile || Files.isSymbolicLink(f.toPath())) {
                        try {
                            Os.chmod(f.canonicalFile.absolutePath, 493) // 0755
                        } catch (_: Exception) {
                            f.setExecutable(true, false)
                        }
                    }
                }
                // Drop the archive and staging to free space.
                archive.delete()
                staging.deleteRecursively()

                if (!hasBinary(root, "node")) {
                    throw IllegalStateException("node binary missing after install")
                }
                Runner.append("[setup] Node.js $NODE_VERSION installed into /usr/local.")
                progress = "Node.js installed."
            } catch (e: Exception) {
                Runner.append("[setup] Node.js failed: ${e.message ?: e.javaClass.simpleName}")
                progress = "Failed: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                busy = false
                refresh()
            }
        }, "cli-agents-node")
        t.isDaemon = true
        t.start()
    }

    /** Copy a file or directory tree. Preserves symlinks. Overwrites existing files. */
    private fun copyTree(src: File, dest: File) {
        if (Files.isSymbolicLink(src.toPath())) {
            dest.parentFile?.mkdirs()
            if (dest.exists() || Files.isSymbolicLink(dest.toPath())) dest.delete()
            val target = Files.readSymbolicLink(src.toPath())
            Files.createSymbolicLink(dest.toPath(), target)
            return
        }
        if (src.isDirectory) {
            dest.mkdirs()
            src.listFiles()?.forEach { child ->
                copyTree(child, File(dest, child.name))
            }
        } else {
            dest.parentFile?.mkdirs()
            src.inputStream().use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
        }
    }

    /** Gemini CLI is no longer part of the plugin. This removes an old install to free its space. */
    fun uninstallGemini() = runScript(
        "Gemini CLI",
        """
        set -e
        export TMPDIR=/tmp
        npm uninstall -g @google/gemini-cli
        echo "Gemini CLI removed."
        """.trimIndent(),
        verb = "Removing",
        doneText = "removed",
    )

    fun installOpenCode() = runScript(
        "OpenCode",
        """
        set -e
        $aptPreamble

        # The official Node.js binary needs libatomic.so.1 (Ubuntu package libatomic1). Ubuntu base does not
        # have it, and the Node.js step copies files only, so install it here before Node is used.
        if ! node -v >/dev/null 2>&1; then
          echo "Node.js cannot start yet. Installing libatomic1 ..."
          apt-get update
          apt-get install -y --no-install-recommends libatomic1
        fi
        if ! node -v; then
          echo "Node.js still does not start. Missing libraries:"
          ldd /usr/local/bin/node 2>&1 | grep "not found" || true
          exit 1
        fi

        npm install -g opencode-ai
        opencode --version
        """.trimIndent(),
    )

    /**
     * Installs Sculta (github.com/wrong-nebula/sculta): a small pure-Rust 3D modeling engine made for AI agents
     * (a short script language, watertight meshes, GLB/OBJ/STL export, previews without a GPU). The Asset Maker of
     * the Agents team uses it to make 3D models when no ready one can be downloaded.
     *
     * First the official install script (a static binary of v0.4.x, into ~/.local/bin); if that does not work on this
     * phone, the WebAssembly build from npm (it runs on the Node.js of Ubuntu and has the same `sculta` command).
     * Sculta is GPL-3.0: it is only downloaded and run as a separate program, never bundled into this plugin.
     */
    fun installSculta() = runScript(
        "Sculta",
        """
        set -e
        $aptPreamble

        if ! command -v curl >/dev/null 2>&1; then
          echo "Installing curl ..."
          apt-get update
          apt-get install -y --no-install-recommends curl ca-certificates
        fi

        echo "Installing the Sculta binary ..."
        if curl -fsSL --retry 3 --connect-timeout 20 https://raw.githubusercontent.com/wrong-nebula/sculta/main/scripts/install.sh | sh; then
          ln -sf /root/.local/bin/sculta /usr/local/bin/sculta 2>/dev/null || true
          ln -sf /root/.local/bin/sculta-mcp /usr/local/bin/sculta-mcp 2>/dev/null || true
        fi

        if ! sculta --version >/dev/null 2>&1; then
          echo "The binary does not run here. Using the WebAssembly build from npm ..."
          if ! node -v >/dev/null 2>&1; then
            apt-get update
            apt-get install -y --no-install-recommends libatomic1
          fi
          npm install -g sculta-3d@0.4.7
        fi
        sculta --version
        """.trimIndent(),
        verb = "Installing",
        doneText = "installed",
    )

    /**
     * Settings > Reset OpenCode: removes the OpenCode CLI and its caches, then downloads and installs it again.
     * Chats are NOT touched: the plugin keeps them itself (see History), not OpenCode. The login and the model
     * choice (OpenCode's config and auth files) stay too, so nothing has to be set up again.
     */
    fun resetOpenCode() = runScript(
        "OpenCode",
        """
        set -e
        $aptPreamble

        if ! node -v >/dev/null 2>&1; then
          echo "Node.js cannot start yet. Installing libatomic1 ..."
          apt-get update
          apt-get install -y --no-install-recommends libatomic1
        fi
        node -v

        echo "Removing OpenCode ..."
        npm uninstall -g opencode-ai || true
        rm -rf /usr/local/lib/node_modules/opencode-ai /usr/local/bin/opencode 2>/dev/null || true
        rm -rf /root/.cache/opencode 2>/dev/null || true
        npm cache clean --force || true

        echo "Downloading OpenCode again ..."
        npm install -g opencode-ai
        opencode --version
        """.trimIndent(),
        verb = "Resetting",
        doneText = "deleted and installed again",
    )

    /** Quick repair when dpkg/apt is stuck after a failed install. */
    fun repairDpkg() = runScript(
        "Repair",
        """
        $aptPreamble
        echo "Running apt-get update ..."
        apt-get update || true
        echo "Repair finished."
        """.trimIndent(),
        verb = "Running",
        doneText = "finished",
    )

    /** Delete the whole Ubuntu rootfs so the user can start clean. */
    fun deleteRootfs() {
        if (busy) return
        val root = PluginEnv.rootfsDir ?: run {
            progress = "Nothing to delete."
            return
        }
        busy = true
        progress = "Deleting Ubuntu rootfs ..."
        Runner.append("[setup] Deleting Ubuntu rootfs ...")
        val t = Thread({
            try {
                if (root.exists()) {
                    root.deleteRecursively()
                    Runner.append("[setup] Ubuntu rootfs deleted.")
                    progress = "Ubuntu deleted. You can download it again."
                } else {
                    progress = "Ubuntu was not installed."
                }
            } catch (e: Exception) {
                Runner.append("[setup] Delete failed: ${e.message}")
                progress = "Delete failed: ${e.message}"
            } finally {
                busy = false
                refresh()
            }
        }, "cli-agents-delete-rootfs")
        t.isDaemon = true
        t.start()
    }

    private fun runScript(label: String, script: String, verb: String = "Installing", doneText: String = "installed") {
        if (busy) return
        if (!rootfsReady) {
            progress = "Install Ubuntu first."
            return
        }
        busy = true
        progress = "$verb $label ... (this can take a few minutes)"
        Runner.append("[setup] $verb $label ...")
        val buffer = StringBuilder()
        val handle = Runner.start(
            command = listOf("/bin/bash", "-lc", script),
            cwd = "/root",
            bindProject = null,
            mergeStderr = true,
            extraEnv = emptyMap(),
            listener = object : ProcessListener {
                override fun onOutput(data: String) {
                    buffer.append(data)
                    while (true) {
                        val nl = buffer.indexOf("\n")
                        if (nl < 0) break
                        val line = buffer.substring(0, nl).substringAfterLast('\r').trimEnd()
                        buffer.delete(0, nl + 1)
                        if (line.isNotEmpty()) Runner.append(line)
                    }
                }

                override fun onError(data: String) {
                    Runner.append("[error] ${data.trimEnd()}")
                    progress = data.trim()
                    busy = false
                }

                override fun onExit(code: Int) {
                    val rest = buffer.toString().trim()
                    if (rest.isNotEmpty()) Runner.append(rest)
                    buffer.setLength(0)
                    Runner.append("[setup] $label finished with code $code")
                    progress = if (code == 0) "$label $doneText." else "$label failed (code $code). See the log below."
                    busy = false
                    cancellable = false
                    currentHandle = null
                    refresh()
                }
            },
        )
        currentHandle = handle
        cancellable = handle != null
        if (handle == null) busy = false
    }

    /** Stops the install that is running right now (only works for the Node.js / agent install scripts). */
    fun cancel() {
        val h = currentHandle ?: return
        Runner.append("[setup] Cancelling ...")
        progress = "Cancelling ..."
        h.kill()
    }
}
