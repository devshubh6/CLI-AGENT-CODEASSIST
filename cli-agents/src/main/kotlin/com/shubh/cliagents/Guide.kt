package com.shubh.cliagents

import java.io.File

/**
 * Rules that tell the CLI agent how this phone setup really works, so it stops guessing (no JDK/SDK installs, no
 * downloads, no claiming a build works).
 *
 * It is delivered two ways: written as OpenCode's global AGENTS.md inside the rootfs (OpenCode reads
 * `~/.config/opencode/AGENTS.md`; not yet confirmed on the phone), and put in front of the first message of every
 * agent session (this one is certain to arrive). Only facts that were seen in the IDE's own build log, its module files
 * and its tool descriptions are written here. Keep it that way: no guesses.
 */
object Guide {
    private const val MARK = "<!-- cli-agents-guide v1: written by the plugin, edit freely by removing this line -->"

    val text: String = """
# How this phone setup works. Read it, do not guess.

You are a coding agent started by a plugin inside CodeAssist, an Android IDE that runs on the user's phone.

## Where you are
- You run in an Ubuntu arm64 folder through PRoot (no root). It is NOT a normal dev computer.
- The project that is open in CodeAssist is at /workspace. Work only there. Files you change appear in CodeAssist by themselves.
- This Ubuntu has NO JDK, NO Android SDK, NO Gradle, NO adb. You cannot compile, build an APK or run the app.
  Never try to install them or other big tools (apt, sdkman, wget, curl, npm -g, git clone). It fails or wastes time and mobile data.
- /logs/logcat.txt is a log snapshot taken when you started (can be incomplete). /logs/build.txt may not exist.

## How CodeAssist builds an APK (real behaviour)
- CodeAssist has its own build engine on the phone. It does not use Gradle. Only the USER starts a build, inside CodeAssist,
  with a build task such as assemble:<module>:debug. You cannot start it.
- The result is <module>/build/outputs/apk/debug/<module>-debug.apk in the project. CodeAssist signs the debug APK itself.
- A CodeAssist project has one folder per module. Each module has a module.toml with: [module] type (for example android-app) and name,
  [sourceSets.*] folders, [dependencies] (implementation = [...], compileOnly = [...]) and [android] (namespace, minSdk, compileSdk,
  targetSdk, manifest, versionCode ...). Code is in <module>/src/main/java or src/main/kotlin, resources in src/main/res,
  the manifest in src/main/AndroidManifest.xml. There is no build.gradle in these projects.
- A project imported from Gradle (its folder name starts with gradle-import) is different: the build.gradle files describe the
  modules there. Read the real files first to see which kind you have.
- Dependencies are Maven coordinates group:name:version. CodeAssist downloads and resolves them by itself.
  NEVER download jar/aar files yourself and never copy libraries into the project. Add the coordinate to the module's dependency list
  (module.toml, or build.gradle in a Gradle-imported project), and tell the user to reload/sync the project in CodeAssist.
  Use only versions you are sure exist. If you are not sure, ask the user.
- CodeAssist is not full Gradle. Do not add Gradle plugins, tasks or scripts on your own.

## What you do, in this order
1. Look at the real files first (module.toml or build.gradle, AndroidManifest.xml, the code you will touch). Read AGENTS.md or README in /workspace if present.
2. Tell the user your plan in 2 to 4 short lines ("I will do A, then B"). Then do only that. Do not add extra features.
3. Make small edits. Do not rewrite, rename or delete working files. Do not touch folders outside the project.
4. When you finish, say plainly: "I did not build this. Please build in CodeAssist." Never say it compiles or works unless the user showed a successful build.
5. If the build fails, ask for the exact error text or a screenshot. Fix that exact error. Do not change five things on a guess.
6. If you do not know an API, a library version or a CodeAssist feature, say "I do not know" and check the code, or ask. Never invent.
7. Do not run commands that need a real Android or Java setup: adb, gradle, ./gradlew, sdkmanager, java, javac, kotlinc.
8. Do not download anything unless the user asked for it.
9. Answer in the user's language: Hinglish (Hindi in Latin letters). Short and simple.
""".trimIndent()

    /** Writes the global OpenCode rules file. A file the user wrote himself (without our first line) is left alone. */
    fun writeGlobal() {
        val root = PluginEnv.rootfsDir ?: return
        val file = File(root, "root/.config/opencode/AGENTS.md")
        try {
            if (file.exists() && !file.readText(Charsets.UTF_8).startsWith(MARK)) return
            file.parentFile?.mkdirs()
            file.writeText(MARK + "\n" + text + "\n", Charsets.UTF_8)
        } catch (e: Exception) {
            Runner.append("[config] Could not write the agent guide: ${e.message ?: e.javaClass.simpleName}")
        }
    }
}
