package com.shubh.cliagents

import android.os.Handler
import android.os.Looper
import dev.ide.build.BUILD_CONTROL
import dev.ide.build.BuildControl
import dev.ide.build.BuildEvent
import dev.ide.build.BuildEventListener
import dev.ide.build.BuildTopics
import dev.ide.platform.MessageBus
import dev.ide.platform.MessageBusConnection
import dev.ide.platform.ServiceLookup
import dev.ide.platform.Topic
import dev.ide.plugin.ui.UiContext
import java.io.File
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Lets the CLI agent (which lives inside Ubuntu and has no CodeAssist API) build the project:
 *
 *  - the agent runs `sh /logs/build.sh`; that writes /logs/build-request and waits for /logs/build-result.txt
 *  - this object sees the request, calls CodeAssist's BuildControl.runBuild(), waits for the build-finished event,
 *    and writes the result (success or failure, the failure message, the errors and warnings of the IDE's code checker)
 *
 * The IDE's classes are only reached through the API that CodeAssist publishes for plugins (BuildControl, the build and
 * analysis topics on the message bus). Nothing here is tested on a phone yet.
 */
internal object IdeBridge {
    /** The registration object of the engine facet (kept to look for the message bus). */
    @Volatile
    var registration: Any? = null

    @Volatile
    var status: String = "not started"
        private set

    @Volatile
    private var attached = false

    @Volatile
    private var control: BuildControl? = null

    @Volatile
    private var projectPath: String? = null

    private class Problem(val severity: String, val message: String, val code: String?, val start: Int)

    private val analysisDiagnostics = ConcurrentHashMap<String, List<Problem>>()

    @Volatile
    private var latch: CountDownLatch? = null

    @Volatile
    private var finished: BuildEvent.Finished? = null

    @Volatile
    private var busConnected = false

    @Volatile
    private var uiCtx: UiContext? = null

    @Volatile
    private var connection: MessageBusConnection? = null

    fun attach(ctx: UiContext) {
        uiCtx = ctx
        val p = ctx.projectPath
        if (attached) {
            // A different project was opened: the services and the message bus belong to it, so connect again.
            if (p != projectPath) {
                projectPath = p
                reconnect(ctx)
            }
            return
        }
        projectPath = p
        attached = true
        reconnect(ctx)
        writeHelper()
        startWatcher()
    }

    private fun reconnect(ctx: UiContext) {
        try {
            connection?.dispose()
        } catch (_: Throwable) {
        }
        connection = null
        busConnected = false
        analysisDiagnostics.clear()
        try {
            control = ctx.service(BUILD_CONTROL)
        } catch (t: Throwable) {
            status = "no build control: ${t.javaClass.simpleName}"
        }
        val bus = findOfType(listOf(ctx, registration), MessageBus::class.java)
        if (bus != null) {
            try {
                val conn = bus.connect()
                connection = conn
                conn.subscribe(BuildTopics.BUILD, object : BuildEventListener {
                    override fun onBuildEvent(event: BuildEvent) {
                        if (event is BuildEvent.Finished) {
                            finished = event
                            latch?.countDown()
                        }
                    }
                })
                subscribeAnalysis(conn)
                busConnected = true
                status = "ready"
            } catch (t: Throwable) {
                status = "message bus found but subscribing failed: ${t.javaClass.simpleName}"
            }
        } else {
            status = "ready (no message bus: build errors cannot be read, only the APK is checked)"
        }
    }

    // ---- the code checker's results (reached by reflection: its classes are not in the published API jar) --------

    @Suppress("UNCHECKED_CAST")
    private fun subscribeAnalysis(conn: MessageBusConnection) {
        try {
            val topics = Class.forName("dev.ide.analysis.AnalysisTopics")
            val inst = topics.getField("INSTANCE").get(null)
            val topic = topics.getMethod("getANALYSIS").invoke(inst) as Topic<Any>
            val iface = Class.forName("dev.ide.analysis.AnalysisEventListener")
            val proxy = java.lang.reflect.Proxy.newProxyInstance(iface.classLoader, arrayOf(iface)) { self, m, args ->
                when {
                    m.name == "onAnalysisEvent" && args != null && args.isNotEmpty() -> {
                        rememberAnalysis(args[0])
                        null
                    }
                    m.name == "hashCode" -> System.identityHashCode(self)
                    m.name == "equals" -> self === args?.firstOrNull()
                    m.name == "toString" -> "CliAgentsAnalysisListener"
                    else -> null
                }
            }
            conn.subscribe(topic, proxy)
        } catch (t: Throwable) {
            Runner.append("[bridge] could not listen to the code checker: ${t.javaClass.simpleName}")
        }
    }

    private fun rememberAnalysis(ev: Any) {
        try {
            val path = ev.javaClass.getMethod("getPath").invoke(ev) as String
            val list = ev.javaClass.getMethod("getDiagnostics").invoke(ev) as List<*>
            val out = ArrayList<Problem>()
            for (d in list) {
                if (d == null) continue
                val sev = d.javaClass.getMethod("getSeverity").invoke(d)?.toString() ?: ""
                val msg = d.javaClass.getMethod("getMessage").invoke(d) as? String ?: ""
                val code = d.javaClass.getMethod("getCode").invoke(d) as? String
                val range = d.javaClass.getMethod("getRange").invoke(d)
                val start = range?.javaClass?.getMethod("getStart")?.invoke(range) as? Int ?: 0
                out.add(Problem(sev, msg, code, start))
            }
            analysisDiagnostics[path] = out
        } catch (_: Throwable) {
        }
    }

    // ---- finding the message bus without knowing where the host keeps it ------------------------------

    /** Looks through the getters of the given objects (two levels deep, dev.ide types only) for an object of [type]. */
    private fun <T : Any> findOfType(roots: List<Any?>, type: Class<T>): T? {
        val seen = IdentityHashMap<Any, Boolean>()
        fun visit(o: Any?, depth: Int): T? {
            if (o == null || depth > 2 || seen.put(o, true) != null) return null
            if (type.isInstance(o)) return type.cast(o)
            for (m in o.javaClass.methods) {
                if (m.parameterCount != 0 || m.returnType == Void.TYPE || !m.name.startsWith("get")) continue
                if (m.declaringClass == Any::class.java || m.name == "getClass") continue
                val rt = m.returnType
                if (!type.isAssignableFrom(rt) && !rt.name.startsWith("dev.ide.")) continue
                val v = try {
                    m.invoke(o)
                } catch (_: Throwable) {
                    null
                }
                val r = visit(v, depth + 1)
                if (r != null) return r
            }
            return null
        }
        for (r in roots) {
            val found = visit(r, 0)
            if (found != null) return found
        }
        return null
    }

    // ---- the files the agent talks through ---------------------------------------------------------------

    private fun writeHelper() {
        val dir = PluginEnv.logsDir() ?: return
        dir.mkdirs()
        val script = listOf(
            "#!/bin/sh",
            "# Asks CodeAssist (through the plugin) to build the open project and prints the result.",
            "rm -f /logs/build-result.txt",
            "date +%s > /logs/build-request",
            "echo 'Build requested, waiting for CodeAssist ...'",
            "i=0",
            "while [ \"\$i\" -lt 450 ]; do",
            "  if [ -f /logs/build-result.txt ]; then cat /logs/build-result.txt; exit 0; fi",
            "  sleep 2",
            "  i=\$((i+1))",
            "done",
            "echo 'No answer after 15 minutes. Is the CLI Agents panel loaded in CodeAssist?'",
            "exit 1",
        ).joinToString("\n") + "\n"
        try {
            File(dir, "build.sh").writeText(script, Charsets.UTF_8)
        } catch (e: Exception) {
            Runner.append("[bridge] could not write build.sh: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun startWatcher() {
        Thread({
            while (true) {
                try {
                    val dir = PluginEnv.logsDir()
                    val req = if (dir != null) File(dir, "build-request") else null
                    if (req != null && req.exists()) {
                        req.delete()
                        val result = runOneBuild()
                        val tmp = File(dir, "build-result.tmp")
                        tmp.writeText(result, Charsets.UTF_8)
                        tmp.renameTo(File(dir, "build-result.txt"))
                    }
                } catch (t: Throwable) {
                    Runner.append("[bridge] ${t.javaClass.simpleName}: ${t.message ?: ""}")
                }
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {
                    return@Thread
                }
            }
        }, "cli-agents-bridge").apply { isDaemon = true }.start()
    }

    // ---- one build ---------------------------------------------------------------------------------------

    /** Every BuildControl we can get: from the panel's context, the one saved at connect time, and the engine facet's lookup. */
    private fun candidates(): List<BuildControl> {
        val out = ArrayList<BuildControl>()
        fun add(c: BuildControl?) {
            if (c != null && out.none { it === c }) out.add(c)
        }
        try {
            uiCtx?.let { add(it.service(BUILD_CONTROL)) }
        } catch (_: Throwable) {
        }
        add(control)
        try {
            val lookup = findOfType(listOf(registration, uiCtx), ServiceLookup::class.java)
            add(lookup?.getServiceOrNull(BUILD_CONTROL))
        } catch (_: Throwable) {
        }
        return out
    }

    private fun postBuild(c: BuildControl, l: CountDownLatch) {
        Handler(Looper.getMainLooper()).post {
            try {
                c.runBuild()
            } catch (t: Throwable) {
                Runner.append("[bridge] runBuild failed: ${t.javaClass.simpleName}")
                l.countDown()
            }
        }
    }

    private fun runOneBuild(): String {
        val list = candidates()
        if (list.isEmpty()) return "BUILD NOT STARTED: CodeAssist's build service is not available (status: $status)."
        val project = projectPath
        val startedAt = System.currentTimeMillis()
        val sb = StringBuilder()
        if (busConnected) {
            var result: BuildEvent.Finished? = null
            var done = false
            for ((i, c) in list.withIndex()) {
                finished = null
                val l = CountDownLatch(1)
                latch = l
                postBuild(c, l)
                done = l.await(15, TimeUnit.MINUTES)
                result = finished
                val msg = result?.message ?: ""
                // "no service registered" means this BuildControl belongs to a scope without the build engine: try the next one.
                if (done && result != null && !result.succeeded && msg.contains("no service registered") && i < list.size - 1) continue
                break
            }
            val f = result
            if (!done || f == null) {
                sb.append("BUILD RESULT UNKNOWN: no 'finished' event after 15 minutes.\n")
            } else {
                sb.append(if (f.succeeded) "BUILD SUCCESSFUL" else "BUILD FAILED").append(" (module ").append(f.module).append(")\n")
                if (!f.succeeded) {
                    f.failureKind?.let { sb.append("failure kind: ").append(it).append('\n') }
                    f.message?.let { sb.append("message: ").append(it).append('\n') }
                }
            }
        } else {
            postBuild(list[0], CountDownLatch(1))
            // No events: the best proof is a newer APK.
            var apk: File? = null
            val end = System.currentTimeMillis() + 10 * 60_000L
            while (System.currentTimeMillis() < end) {
                Thread.sleep(2000)
                apk = newestApk(project)
                if (apk != null && apk.lastModified() >= startedAt) break
            }
            sb.append(
                if (apk != null && apk.lastModified() >= startedAt) "BUILD PROBABLY SUCCESSFUL (a new APK appeared)\n"
                else "BUILD RESULT UNKNOWN (no new APK; the plugin could not listen to build events)\n",
            )
        }
        val apk = newestApk(project)
        if (apk != null && apk.lastModified() >= startedAt) sb.append("APK: ").append(workspacePath(apk.path, project)).append('\n')
        sb.append('\n').append(problems(project))
        return sb.toString().trim() + "\n"
    }

    private fun newestApk(project: String?): File? {
        if (project == null) return null
        return File(project).listFiles()?.asSequence()
            ?.filter { it.isDirectory }
            ?.flatMap { m -> File(m, "build/outputs/apk").walkTopDown().filter { it.isFile && it.name.endsWith(".apk") } }
            ?.maxByOrNull { it.lastModified() }
    }

    private fun workspacePath(path: String, project: String?): String =
        if (project != null && path.startsWith(project)) "/workspace" + path.removePrefix(project.trimEnd('/')) else path

    /** Errors and warnings the IDE's code checker has right now for files of the open project. */
    private fun problems(project: String?): String {
        val errors = ArrayList<String>()
        val warnings = ArrayList<String>()
        for ((path, list) in analysisDiagnostics) {
            if (project != null && !path.startsWith(project)) continue
            val file = File(path)
            if (!file.exists()) continue
            val text = try {
                file.readText()
            } catch (_: Exception) {
                ""
            }
            for (d in list) {
                val where = lineCol(text, d.start)
                val line = workspacePath(path, project) + ":" + where + "  " + d.message.replace('\n', ' ') +
                    (if (d.code.isNullOrEmpty()) "" else "  [" + d.code + "]")
                when (d.severity) {
                    "ERROR" -> errors.add(line)
                    "WARNING" -> warnings.add(line)
                    else -> {}
                }
            }
        }
        val sb = StringBuilder()
        sb.append("Errors from the IDE code checker: ").append(errors.size).append('\n')
        errors.sorted().take(60).forEach { sb.append("  ").append(it).append('\n') }
        sb.append("Warnings from the IDE code checker: ").append(warnings.size).append('\n')
        warnings.sorted().take(30).forEach { sb.append("  ").append(it).append('\n') }
        if (!busConnected) sb.append("(The plugin could not listen to the IDE, so these lists are empty.)\n")
        return sb.toString()
    }

    private fun lineCol(text: String, offset: Int): String {
        var line = 1
        var col = 1
        val end = offset.coerceIn(0, text.length)
        for (i in 0 until end) {
            if (text[i] == '\n') {
                line++
                col = 1
            } else {
                col++
            }
        }
        return "$line:$col"
    }
}
