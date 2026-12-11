package com.shubh.cliagents

import android.content.Context

/**
 * Prints the real methods of CodeAssist's own plugin classes (found at run time), so the plugin can be wired to the build
 * service, the diagnostics and the app log with exact signatures instead of guesses. Read only: it loads classes and lists them.
 */
internal object ApiProbe2 {
    private val detail = listOf(
        "dev.ide.platform.MessageBus",
        "dev.ide.platform.MessageBusConnection",
        "dev.ide.platform.Topic",
        "dev.ide.platform.Disposable",
        "dev.ide.platform.ServiceLookup",
        "dev.ide.analysis.AnalysisEventListener",
        "dev.ide.analysis.AnalysisEvent",
        "dev.ide.lang.dom.Diagnostic",
        "dev.ide.lang.dom.Severity",
        "dev.ide.lang.dom.TextRange",
        "dev.ide.vfs.VirtualFile",
        "dev.ide.build.RunEvent",
        "dev.ide.build.RunEvent\$Finished",
    )

    /** Every public service key (static getters returning ServiceKey) in the IDE's top-level "...Kt" classes. */
    @Suppress("DEPRECATION")
    private fun serviceKeys(ctx: Context): List<String> {
        val out = sortedSetOf<String>()
        val info = ctx.applicationInfo
        val paths = ArrayList<String>()
        info.sourceDir?.let { paths.add(it) }
        info.splitSourceDirs?.let { paths.addAll(it) }
        for (p in paths) {
            try {
                val df = dalvik.system.DexFile(p)
                val e = df.entries()
                while (e.hasMoreElements()) {
                    val n = e.nextElement()
                    if (!n.startsWith("dev.ide.") || !n.endsWith("Kt")) continue
                    try {
                        val c = Class.forName(n, false, ApiProbe2::class.java.classLoader)
                        for (m in c.declaredMethods) {
                            if (java.lang.reflect.Modifier.isStatic(m.modifiers) && m.parameterCount == 0 &&
                                m.returnType.name == "dev.ide.platform.ServiceKey"
                            ) out.add("$n.${m.name}  ${m.toGenericString().substringAfter("ServiceKey")}")
                        }
                    } catch (_: Throwable) {
                    }
                }
                df.close()
            } catch (_: Throwable) {
            }
        }
        return out.toList()
    }

    /** Classes of the IDE (its own APK) whose name starts with one of the prefixes or contains one of the words. */
    @Suppress("DEPRECATION")
    private fun findClasses(ctx: Context, prefixes: List<String>, words: List<String>): List<String> {
        val out = sortedSetOf<String>()
        val info = ctx.applicationInfo
        val paths = ArrayList<String>()
        info.sourceDir?.let { paths.add(it) }
        info.splitSourceDirs?.let { paths.addAll(it) }
        for (p in paths) {
            try {
                val df = dalvik.system.DexFile(p)
                val e = df.entries()
                while (e.hasMoreElements()) {
                    val n = e.nextElement()
                    if (!n.startsWith("dev.ide.")) continue
                    if (prefixes.any { n.startsWith(it) } || words.any { n.contains(it, ignoreCase = true) }) out.add(n)
                }
                df.close()
            } catch (t: Throwable) {
                out.add("(could not read $p: ${t.javaClass.simpleName})")
            }
        }
        return out.toList()
    }

    private fun describe(sb: StringBuilder, name: String) {
        sb.append("== ").append(name).append('\n')
        try {
            val c = Class.forName(name, false, ApiProbe2::class.java.classLoader)
            sb.append("kind: ").append(if (c.isInterface) "interface" else "class").append('\n')
            c.interfaces.forEach { sb.append("implements ").append(it.name).append('\n') }
            c.declaredFields.forEach { sb.append("field ").append(it.toGenericString()).append('\n') }
            c.declaredMethods.sortedBy { it.name }.forEach { sb.append("method ").append(it.toGenericString()).append('\n') }
        } catch (t: Throwable) {
            sb.append("not available: ").append(t.javaClass.simpleName).append('\n')
        }
        sb.append('\n')
    }

    fun run(ctx: Context): String {
        val sb = StringBuilder()
        sb.append("# service keys the IDE offers\n")
        serviceKeys(ctx).forEach { sb.append(it).append('\n') }
        sb.append('\n')
        detail.forEach { describe(sb, it) }
        return sb.toString().trim()
    }
}
