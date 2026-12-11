package com.shubh.cliagents

/**
 * Prints the real methods of CodeAssist's own plugin classes (found at run time), so the plugin can be wired to the build
 * service and the app log with exact signatures instead of guesses. Read only: it loads classes and lists them.
 */
internal object ApiProbe {
    private val names = listOf(
        "dev.ide.build.BuildControl",
        "dev.ide.build.BuildControlKt",
        "dev.ide.plugin.ui.UiContext",
        "dev.ide.analysis.ModuleAnalysis",
        "dev.ide.analysis.ModuleAnalysisKt",
        "dev.ide.platform.ServiceKey",
        "dev.ide.platform.ServiceKeyKt",
    )

    fun run(): String {
        val sb = StringBuilder()
        for (n in names) {
            sb.append("== ").append(n).append('\n')
            try {
                val c = Class.forName(n, false, ApiProbe::class.java.classLoader)
                sb.append("kind: ").append(if (c.isInterface) "interface" else "class").append('\n')
                c.interfaces.forEach { sb.append("implements ").append(it.name).append('\n') }
                c.declaredFields.forEach { sb.append("field ").append(it.toGenericString()).append('\n') }
                c.declaredMethods.sortedBy { it.name }.forEach { sb.append("method ").append(it.toGenericString()).append('\n') }
            } catch (e: Throwable) {
                sb.append("not available: ").append(e.javaClass.simpleName).append('\n')
            }
            sb.append('\n')
        }
        return sb.toString().trim()
    }
}
