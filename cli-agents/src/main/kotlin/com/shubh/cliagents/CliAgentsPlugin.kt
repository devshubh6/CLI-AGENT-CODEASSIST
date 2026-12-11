package com.shubh.cliagents

import dev.ide.plugin.Plugin
import dev.ide.plugin.PluginRegistration
import java.io.File

/**
 * Engine facet. Finds the folders the host gives this plugin and keeps them in [PluginEnv]:
 *  - the private data folder (the Ubuntu rootfs goes here, it needs symlinks)
 *  - the folder with the unpacked native libraries (PRoot)
 */
class CliAgentsPlugin : Plugin {
    override fun register(reg: PluginRegistration) {
        val log = reg.logger("cli-agents")
        IdeBridge.registration = reg

        try {
            PluginEnv.dataDir = File(reg.privateDataDir.toString())
        } catch (t: Throwable) {
            PluginEnv.problem = "This CodeAssist is too old for CLI Agents (it has no private plugin storage). Update CodeAssist."
            log.warn("privateDataDir is not available: ${t.javaClass.simpleName}")
        }

        val nativePath = reg.nativeLibraryDir?.toString()
        if (nativePath != null) {
            PluginEnv.nativeDir = File(nativePath)
        } else if (PluginEnv.problem == null) {
            PluginEnv.problem = "The host did not unpack the plugin's native libraries."
        }

        Setup.refresh()
        log.info("CLI Agents plugin loaded. data=${PluginEnv.dataDir} native=${PluginEnv.nativeDir}")
    }
}
