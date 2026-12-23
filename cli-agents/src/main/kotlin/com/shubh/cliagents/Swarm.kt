package com.shubh.cliagents

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore

/**
 * The team engine behind the "Agents" page. One goal from the user; this object runs the process in code, so it does not
 * depend on the agents following a long prompt:
 *
 *  0. Architect       plans: PLAN.md (contracts, design direction), CHECKLIST.md, one task for each helper
 *  1. Foundation      Integration, Data, Content, Research & Assets, Asset Maker and the UI agent (design system only)
 *                     work at the same time (at most [maxParallel] processes run at once)
 *  -> BUILD GATE      the ENGINE builds the app itself ([IdeBridge.buildNow]), reads the real errors, and sends each error to the
 *                     agent that wrote that file (known from the edit tool calls). After [ESCALATE_AFTER] failed rounds the Code
 *                     Reviewer fixes what is left. Up to [MAX_FIX_ROUNDS] rounds.
 *  2. Features        Backend (logic) and UI (screens), now working on a base that compiles   -> BUILD GATE
 *  3. Review          Code Reviewer hunts bugs, then the UI Designer applies the design system  -> BUILD GATE
 *  4. Verify          Verifier checks the checklist; missing items go back to their owners (up to [MAX_COMPLETE_ROUNDS]) -> BUILD GATE
 *  5. Summary         Architect writes it, it is put into the chat
 *
 * Knowledge the agents read (design system, Android rules, bug checklist, how to download) is in [SwarmKnowledge]; each agent
 * only gets the files for its job, so its prompt stays short. Nothing here has been tried on the phone yet.
 */
object Swarm {
    const val MAX_FIX_ROUNDS = 4
    const val ESCALATE_AFTER = 2
    const val MAX_COMPLETE_ROUNDS = 2

    /** idle, planning, foundation, features, reviewing, polishing, building, fixing, verifying, summarizing, done, stopped, failed */
    var phase by mutableStateOf("idle")
        private set

    /** The step of the run for the progress row: 0 plan, 1 foundation, 2 features, 3 review, 4 verify, 5 summary, 6 done. */
    var stage by mutableStateOf(-1)
        private set
    var goal by mutableStateOf("")
        private set
    var round by mutableStateOf(0)
        private set
    var summary by mutableStateOf("")
        private set

    /** What the last build said: SUCCESS, FAILED, UNKNOWN or empty (not built yet). */
    var buildVerdict by mutableStateOf("")
        private set

    /** How many agents may run at the same time. A phone has little memory: 3 is a safe start. */
    var maxParallel by mutableStateOf(3)
    val agents = mutableStateListOf<SwarmAgent>()
    val log = mutableStateListOf<String>()

    private val runningPhases = setOf(
        "planning", "foundation", "features", "reviewing", "polishing", "building", "fixing", "verifying", "summarizing",
    )

    val running: Boolean
        get() = phase in runningPhases

    @Volatile
    private var cancelled = false
    private var worker: Thread? = null
    private var gate = Semaphore(3, true)

    /** Who wrote which file: path as the agents see it (/workspace/...) to the key of the agent. The last writer wins. */
    private val owners = ConcurrentHashMap<String, String>()
    private val reports = ArrayList<String>()

    @Volatile
    private var lastBuildText = ""

    /** The team run is also saved as its own chat in the history, so it shows up in the chat menu. */
    @Volatile
    private var historyId: String? = null

    @Volatile
    private var historyProject: String? = null

    private class Role(val key: String, val title: String, val blurb: String, val brief: String, val knowledge: List<String>)

    /** Name and job of everyone in the team, for the Agents page. */
    fun roster(): List<Pair<String, String>> =
        listOf("Architect" to "Plans the work, splits it, writes the summary") +
            roles.map { it.title to it.blurb } +
            ("Verifier" to "Checks the finished project against the checklist")

    private val roles = listOf(
        Role(
            "integration", "Integration", "Manifest, module.toml, dependencies, wiring",
            "You are the Integration agent. You own the project setup: module.toml (dependencies as Maven coordinates, minSdk, " +
                "namespace), AndroidManifest.xml (activities, services, permissions, application class, launcher icon and label), " +
                "the Application class, the entry activity and the wiring that connects the other agents' pieces. If the project " +
                "has no module that fits at all, do NOT hand-write a new module.toml: say clearly in your report that an app " +
                "module must be created first in CodeAssist (the IDE owns module.toml files).",
            listOf("ANDROID_RULES.md"),
        ),
        Role(
            "data", "Data", "Models, storage, repositories",
            "You are the Data agent. You own data classes / models, local storage and the repositories on top of it. Prefer what the " +
                "project already uses. If nothing exists, use simple storage that needs no annotation processor (JSON files, " +
                "SharedPreferences, SQLiteOpenHelper). Add seed data so the first launch has something to show.",
            listOf("ANDROID_RULES.md"),
        ),
        Role(
            "content", "Content & Design", "Story, levels, texts, balance, game/app design",
            "You are the Content & Design agent. You own everything that is invented: the story, characters, names, dialogue and " +
                "all texts, level or stage layouts, missions, items, enemies, numbers and balance (speed, damage, cooldowns, " +
                "prices, difficulty curve), tutorials, onboarding, settings choices. If the user gave only a name or a short idea, " +
                "YOU design the whole thing and write it down as real content files in the project (data classes, JSON, string " +
                "resources, level files) in the format the Data agent's models expect. Make it rich: many levels or screens, not " +
                "one sample. Also write the finished design to /logs/swarm/design.md so the others can follow it.",
            listOf("DESIGN.md", "ANDROID_RULES.md"),
        ),
        Role(
            "assets", "Research & Assets", "Researches online, downloads assets",
            "You are the Research & Assets agent. First research the goal on the internet (web fetch / search tools): good free " +
                "APIs, free libraries (as Maven coordinates, check the version exists), ready data sets. Then DOWNLOAD what the app " +
                "needs: audio (sound effects, music), fonts, sample data. Write your findings (APIs, libraries with exact " +
                "coordinates) to /logs/swarm/research.md for the other agents, and what you downloaded (file, URL, licence) to " +
                "/logs/swarm/assets.md. Do not write app code. Sprites, textures, icons and 3D models belong to the Asset Maker. " +
                "If a download fails after two tries, make a simple placeholder yourself so nothing is missing.",
            listOf("DOWNLOADING.md"),
        ),
        Role(
            "maker", "Asset Maker", "Sprites, textures, icons, 3D models: download first, else generate",
            "You are the Asset Maker. You own the visual assets: characters, sprites, tiles, textures, backgrounds, icons and 3D " +
                "models. Read /logs/swarm/PLAN.md for the asset list. For EVERY asset use this order:\n" +
                "1. DOWNLOAD a ready, free one first (Kenney, Quaternius, Poly Pizza, OpenGameArt, game-icons.net; CC0 or CC-BY only). " +
                "For 3D prefer GLB/glTF.\n" +
                "2. Only if nothing fits or the download failed twice, MAKE it. 2D: write code that draws it (Android vector drawable " +
                "XML, SVG, or Python Pillow PNGs), or call a free image API with curl, for example " +
                "`curl -L -o out.png \"https://image.pollinations.ai/prompt/<url-encoded prompt>?width=512&height=512&nologo=true\"`. " +
                "3D: use SCULTA, see 3D.md.\n" +
                "3. If that fails too, use a plain coloured shape so nothing is missing and the app still builds.\n" +
                "For 3D first look at how the project shows models (libGDX, Filament / SceneView, own OpenGL ES) and use the format " +
                "it loads. Keep one consistent style (the palette from the plan). Textures at most 2048 px, models under 5 MB each. " +
                "Write /logs/swarm/maker.md: for each asset its file path and 'downloaded from <url> (licence)' or 'generated by <script>'.",
            listOf("DOWNLOADING.md", "3D.md", "DESIGN.md"),
        ),
        Role(
            "logic", "Backend", "App logic, services, network",
            "You are the Backend agent. You own the app's logic: use cases, view models or controllers, state holders, the game " +
                "loop, services, network calls (prefer free APIs without a key; if a key is needed, read it from one clearly named " +
                "config file and say so), background work, parsing. Do not write screens. Keep to the names and signatures in the plan.",
            listOf("ANDROID_RULES.md", "QUALITY.md"),
        ),
        Role(
            "ui", "UI", "Screens, layouts, theme, navigation",
            "You are the UI agent. You own everything the user sees. Read /logs/swarm/knowledge/DESIGN.md first and follow it " +
                "strictly: it is the difference between an amateur and a professional app. Use the UI technology the project " +
                "already uses (Compose or XML views). You never hard-code colours, sizes or texts inside a screen.",
            listOf("DESIGN.md", "ANDROID_RULES.md"),
        ),
        Role(
            "reviewer", "Code Reviewer", "Hunts bugs, fixes what is broken, last-resort fixer",
            "You are the Code Reviewer. You read the finished code like a strict senior developer and fix real bugs. You may edit " +
                "any file, with the smallest change that fixes the problem.",
            listOf("QUALITY.md", "ANDROID_RULES.md"),
        ),
        Role(
            "polisher", "UI Designer", "Applies the design system, polishes every screen",
            "You are the UI Designer. The app works; your job is that it looks professional and feels good. You audit every screen " +
                "against DESIGN.md and fix what is amateur: spacing, hierarchy, colours, states, touch targets, consistency, " +
                "motion. You edit UI, theme and resource files only; you do not change the logic.",
            listOf("DESIGN.md", "ANDROID_RULES.md"),
        ),
    )

    private val foundationKeys = listOf("integration", "data", "content", "assets", "maker", "ui")
    private val featureKeys = listOf("logic", "ui")

    private val teamRules = """
# TEAM MODE: you are one member of a team that builds one product for the user
- Several agents work on the SAME project. Each one has its own area: edit only files of your own area (create new files freely inside it). Do not rewrite or delete files of others.
- Read /logs/swarm/PLAN.md first. The files you must read for your job are named below; they are in /logs/swarm/knowledge/.
- The ENGINE builds the app and sends you the real compiler errors for the files you wrote. You never run /logs/build.sh. After you create or change code files run `sleep 5; sh /logs/check.sh` and fix the errors it shows in your files.
- Never ask the user anything and never stop to wait: decide, and invent what is missing (names, story, levels, art, sounds, texts, numbers, screens). The goal can be as short as a name plus a rough idea: build the COMPLETE, polished product, no stubs, no TODO, no placeholders.
- If the project already has code, keep what works and build on it. If it is empty, build from scratch. Files the user attached are in /workspace/.cli-attachments or nearby: read them first.
- Do not invent APIs, classes or library versions: read the real code or docs. Use only dependencies that are in module.toml (or add the Maven coordinate there).
- The internet is allowed (research, download assets): follow DOWNLOADING.md for every download.
- Answer in {LANG}, short. Code, file names and commands stay as they are.
- When you are done reply with at most 10 lines: files you created or changed, assumptions, what the others must know.
""".trimIndent()

    private fun full(role: Role?, extra: List<String>, prompt: String): String {
        val files = ((role?.knowledge ?: emptyList()) + extra).distinct()
        val read = if (files.isEmpty()) "" else
            "\nRead these files NOW, before you do anything else: " + files.joinToString(", ") { "/logs/swarm/knowledge/$it" } + "\n"
        return Guide.text + "\n\n" + teamRules.replace("{LANG}", I18n.answerLanguage()) + read + "\n---\n" + prompt
    }

    // ---- start / stop ---------------------------------------------------------------------------------

    fun start(text: String, project: String?) {
        if (running) return
        val p = project ?: return
        val g = text.trim()
        if (g.isEmpty()) return
        cancelled = false
        agents.clear()
        log.clear()
        reports.clear()
        owners.clear()
        lastBuildText = ""
        summary = ""
        buildVerdict = ""
        round = 0
        stage = 0
        goal = g
        phase = "planning"
        historyId = History.newId()
        historyProject = p
        saveHistory()
        gate = Semaphore(maxParallel.coerceIn(1, 8), true)
        val t = Thread({
            try {
                pipeline(p)
            } catch (t: Throwable) {
                if (!cancelled) {
                    note("Team stopped by an error: ${t.javaClass.simpleName}: ${t.message ?: ""}")
                    phase = "failed"
                }
            }
        }, "cli-agents-team")
        t.isDaemon = true
        worker = t
        t.start()
    }

    /** Stops every agent. */
    fun stop() {
        if (!running) return
        cancelled = true
        agents.toList().forEach { it.stop() }
        worker?.interrupt()
        phase = "stopped"
        note(I18n.tr("Stopped by you."))
    }

    /** Clears a finished run so a new goal can be typed. */
    fun reset() {
        if (running) return
        agents.clear()
        log.clear()
        reports.clear()
        owners.clear()
        summary = ""
        buildVerdict = ""
        goal = ""
        round = 0
        stage = -1
        phase = "idle"
        historyId = null
    }

    /** The state of the team in words, in the language of the plugin (shown on the Agents page and in the saved chat). */
    fun phaseText(): String = when (phase) {
        "planning" -> I18n.tr("Architect is planning")
        "foundation" -> I18n.tr("Foundation is being built")
        "features" -> I18n.tr("Features are being built")
        "reviewing" -> I18n.tr("Reviewing the code")
        "polishing" -> I18n.tr("Polishing the design")
        "building" -> I18n.tr("The engine builds the app")
        "fixing" -> I18n.trf("Fixing errors (round {0})", round)
        "verifying" -> I18n.tr("Verifier checks the checklist")
        "summarizing" -> I18n.tr("Writing the summary")
        "done" -> I18n.tr("Done")
        "stopped" -> I18n.tr("Stopped")
        "failed" -> I18n.tr("Failed")
        else -> I18n.tr("Ready")
    }

    private fun note(text: String) {
        synchronized(log) {
            log.add(text)
            while (log.size > 200) log.removeAt(0)
        }
        Runner.append("[team] $text")
        saveHistory()
    }

    /** Saves this run as a chat in the history: the goal, then a report that is refreshed at every step. */
    private fun saveHistory() {
        val id = historyId ?: return
        try {
            val sb = StringBuilder()
            sb.append("## ").append(I18n.tr("Agents team")).append(": ").append(phaseText()).append("\n\n")
            for (a in agents.toList()) {
                sb.append("- **").append(I18n.tr(a.title)).append("**: ").append(I18n.tr(a.status))
                if (a.runs > 1) sb.append(" (").append(I18n.trf("run {0}", a.runs)).append(")")
                sb.append("\n")
            }
            if (buildVerdict.isNotEmpty()) sb.append("\n").append(I18n.tr("Build result")).append(": ").append(buildVerdict).append("\n")
            val lines = synchronized(log) { log.toList() }
            if (lines.isNotEmpty()) {
                sb.append("\n### ").append(I18n.tr("Team log")).append("\n")
                lines.takeLast(15).forEach { sb.append("- ").append(it).append("\n") }
            }
            val s = summary
            if (s.isNotEmpty()) sb.append("\n---\n").append(s)
            val msgs = listOf(
                ChatMessage("user", I18n.tr("Agents team") + ": " + goal),
                ChatMessage("agent", sb.toString()),
            )
            History.save(historyProject, id, "Agents team", null, msgs)
        } catch (_: Throwable) {
        }
    }

    // ---- the run --------------------------------------------------------------------------------------

    private fun pipeline(project: String) {
        // The same preparation the chat does before it starts OpenCode.
        AgentConfig.applyOpenCode()
        AgentConfig.removeOldMcpLink()
        Guide.writeGlobal()
        prepareNotes()

        val architect = SwarmAgent("architect", "Architect", "Plans the work, splits it, writes the summary")
        val team = LinkedHashMap<String, SwarmAgent>()
        for (r in roles) team[r.key] = SwarmAgent(r.key, r.title, r.blurb)
        val verifier = SwarmAgent("verifier", "Verifier", "Checks the finished project against the checklist")
        agents.add(architect)
        agents.addAll(team.values)
        agents.add(verifier)
        for (a in agents.toList()) {
            val k = a.key
            a.onEdit = { p -> owners[normalizePath(p)] = k }
        }

        // 0. plan
        stage = 0
        phase = "planning"
        note(I18n.tr("Architect is planning") + " ...")
        val planReply = safe(architect, project, full(null, listOf("DESIGN.md", "ANDROID_RULES.md"), planPrompt()))
        if (cancelled) return
        val tasks = parsePlan(planReply)

        // 1. foundation, then the first build
        stage = 1
        phase = "foundation"
        val base = foundationKeys.mapNotNull { team[it] }
        note(I18n.trf("Foundation: {0} agents start ({1} at a time).", base.size, maxParallel.coerceIn(1, 8)))
        runAll(base) { a ->
            val r = roleOf(a)
            safe(a, project, full(r, emptyList(), foundationPrompt(r, tasks[a.key].orEmpty())))
        }
        if (cancelled) return
        buildGate(project, team, I18n.tr("Foundation"))
        if (cancelled) return

        // 2. features, then the build
        stage = 2
        phase = "features"
        val feat = featureKeys.mapNotNull { team[it] }
        note(I18n.trf("Features: {0} agents start ({1} at a time).", feat.size, maxParallel.coerceIn(1, 8)))
        runAll(feat) { a ->
            val r = roleOf(a)
            safe(a, project, full(r, emptyList(), featuresPrompt(r, tasks[a.key].orEmpty())))
        }
        if (cancelled) return
        buildGate(project, team, I18n.tr("Features"))
        if (cancelled) return

        // 3. review: bugs first, then the look
        stage = 3
        phase = "reviewing"
        note(I18n.tr("Reviewing the code") + " ...")
        val reviewer = team.getValue("reviewer")
        runAll(listOf(reviewer)) { a -> safe(a, project, full(roleOf(a), emptyList(), reviewPrompt())) }
        if (cancelled) return
        phase = "polishing"
        note(I18n.tr("Polishing the design") + " ...")
        val polisher = team.getValue("polisher")
        runAll(listOf(polisher)) { a -> safe(a, project, full(roleOf(a), emptyList(), polishPrompt())) }
        if (cancelled) return
        buildGate(project, team, I18n.tr("Review"))
        if (cancelled) return

        // 4. verify against the checklist; what is missing goes back to its owner
        stage = 4
        var verifyText = ""
        var completeRounds = 0
        while (true) {
            phase = "verifying"
            note(I18n.tr("Verifier checks the checklist") + " ...")
            verifyText = safe(verifier, project, full(null, listOf("QUALITY.md"), verifyPrompt())).orEmpty()
            if (cancelled) return
            val complete = parseComplete(verifyText)
            note(I18n.trf("Checklist complete: {0}.", I18n.tr(if (complete) "yes" else "no")))
            if (complete || completeRounds >= MAX_COMPLETE_ROUNDS) break
            completeRounds++
            round = completeRounds
            val missing = parseMissing(verifyText, team.keys)
            if (missing.isEmpty()) break
            phase = "fixing"
            note(I18n.trf("Missing parts go back to their owners (round {0} of {1}) ...", completeRounds, MAX_COMPLETE_ROUNDS))
            val targets = missing.keys.mapNotNull { team[it] }
            runAll(targets) { a ->
                val r = roleOf(a)
                safe(a, project, full(r, emptyList(), missingPrompt(r, missing[a.key].orEmpty())))
            }
            if (cancelled) return
            buildGate(project, team, I18n.tr("Final check"))
            if (cancelled) return
        }

        // 5. summary into the chat
        stage = 5
        phase = "summarizing"
        cleanupDownloads()
        note(I18n.tr("Writing the summary") + " ...")
        val sumReply = safe(architect, project, full(null, emptyList(), summaryPrompt(verifyText)))
        if (cancelled) return
        summary = extractSummary(sumReply) ?: fallbackSummary()
        AcpChat.postSummary(summary)
        stage = 6
        phase = "done"
        note(I18n.tr("Done") + ".")
    }

    // ---- the build gate: the engine builds, reads the real errors, sends them to who wrote the files -------

    private val pathRegex = Regex("(/workspace/[^\\s:'\"<>()\\[\\]]+?\\.(?:kt|java|xml|toml|kts|json|txt|gradle|md))(?::(\\d+))?")

    /** Builds, and while the build fails sends the errors back: to the writers of the files first, then to the Code Reviewer. */
    private fun buildGate(project: String, team: Map<String, SwarmAgent>, label: String): Boolean {
        var attempt = 0
        while (true) {
            phase = "building"
            IdeBridge.scheduleRefresh()
            note(I18n.trf("Engine builds the app ({0}) ...", label))
            val text = IdeBridge.buildNow()
            if (cancelled) return false
            lastBuildText = text
            val verdict = verdictOf(text)
            buildVerdict = verdict
            note(I18n.trf("Build ({0}): {1}", label, verdict))
            if (verdict == "SUCCESS") return true
            if (verdict == "UNKNOWN") {
                note(I18n.tr("Build result unknown (CodeAssist did not answer)"))
                return false
            }
            if (attempt >= MAX_FIX_ROUNDS) return false
            attempt++
            round = attempt
            phase = "fixing"
            val errors = routeErrors(text, project)
            val reviewer = team.getValue("reviewer")
            if (attempt > ESCALATE_AFTER || errors.isEmpty()) {
                note(I18n.trf("The reviewer fixes the remaining errors (round {0} of {1}) ...", attempt, MAX_FIX_ROUNDS))
                runAll(listOf(reviewer)) { a -> safe(a, project, full(roleOf(a), emptyList(), doctorPrompt(text))) }
            } else {
                note(I18n.trf("Errors go to the agents that wrote those files (round {0} of {1}) ...", attempt, MAX_FIX_ROUNDS))
                val targets = errors.keys.mapNotNull { team[it] }
                runAll(targets) { a ->
                    val r = roleOf(a)
                    safe(a, project, full(r, emptyList(), fixPrompt(r, errors[a.key].orEmpty())))
                }
            }
            if (cancelled) return false
        }
    }

    private fun verdictOf(text: String): String {
        val first = text.trimStart()
        return when {
            first.startsWith("BUILD SUCCESSFUL") || first.startsWith("BUILD PROBABLY SUCCESSFUL") -> "SUCCESS"
            first.startsWith("BUILD FAILED") -> "FAILED"
            else -> "UNKNOWN"
        }
    }

    private fun normalizePath(p: String): String {
        var s = p.trim().removePrefix("file://")
        if (!s.startsWith("/")) s = "/workspace/" + s.removePrefix("./")
        return s
    }

    /** Error lines of a build result, grouped by the agent that wrote the file (or by the kind of file when nobody did). */
    private fun routeErrors(buildText: String, project: String): Map<String, List<String>> {
        val t = buildText.replace(project.trimEnd('/'), "/workspace").replace("file:///", "/")
        val out = LinkedHashMap<String, MutableList<String>>()
        val seen = HashSet<String>()
        var inWarnings = false
        for (raw in t.lines()) {
            val s = raw.trim()
            if (s.isEmpty()) continue
            if (s.startsWith("Warnings from the IDE code checker")) {
                inWarnings = true
                continue
            }
            if (s.startsWith("Errors from the IDE code checker")) {
                inWarnings = false
                continue
            }
            if (inWarnings || s.startsWith("APK:")) continue
            val m = pathRegex.find(s) ?: continue
            if (!seen.add(s)) continue
            val path = m.groupValues[1]
            val owner = owners[path] ?: ownerByKind(path)
            val list = out.getOrPut(owner) { ArrayList() }
            if (list.size < 25) list.add(s)
        }
        return out
    }

    /** Nobody is known to have written this file: guess by what it is. */
    private fun ownerByKind(path: String): String = when {
        path.endsWith("AndroidManifest.xml") || path.endsWith(".toml") || path.endsWith(".kts") || path.endsWith(".gradle") -> "integration"
        path.contains("/res/") -> "ui"
        else -> "logic"
    }

    private fun roleOf(a: SwarmAgent): Role = roles.first { it.key == a.key }

    private fun safe(a: SwarmAgent, project: String, prompt: String): String? {
        return try {
            val r = a.execute(prompt, project)
            if (r != null && r.isNotBlank()) {
                synchronized(reports) {
                    reports.add(a.title + ": " + r.takeLast(600))
                    while (reports.size > 40) reports.removeAt(0)
                }
            }
            r
        } catch (t: Throwable) {
            a.markFailed(t.message ?: t.javaClass.simpleName)
            null
        }
    }

    /** Runs [job] for every agent in its own thread; only [maxParallel] run at the same time. Returns when all are finished. */
    private fun runAll(list: List<SwarmAgent>, job: (SwarmAgent) -> Unit) {
        val threads = list.map { a ->
            a.markQueued()
            Thread({
                try {
                    gate.acquire()
                    try {
                        if (!cancelled) job(a)
                    } finally {
                        gate.release()
                    }
                } catch (_: InterruptedException) {
                }
            }, "cli-agents-team-${a.key}").apply { isDaemon = true }
        }
        // A short pause between the starts: Runner cleans PRoot's temp folder while it starts a process, and two starts at the
        // very same moment could disturb each other.
        threads.forEachIndexed { i, t ->
            t.start()
            if (i < threads.lastIndex) {
                try {
                    Thread.sleep(1500)
                } catch (_: InterruptedException) {
                }
            }
        }
        threads.forEach {
            try {
                it.join()
            } catch (_: InterruptedException) {
            }
        }
    }

    /** The agents download into /tmp/swarm-dl inside Ubuntu and delete it when done; this removes anything they left. */
    private fun cleanupDownloads() {
        try {
            val root = PluginEnv.rootfsDir ?: return
            val d = File(root, "tmp/swarm-dl")
            if (d.exists()) d.deleteRecursively()
        } catch (_: Exception) {
        }
    }

    private fun prepareNotes() {
        cleanupDownloads()
        val dir = PluginEnv.logsDir() ?: return
        try {
            val notes = File(dir, "swarm")
            notes.mkdirs()
            notes.listFiles()?.forEach { f -> f.deleteRecursively() }
            SwarmKnowledge.write(File(notes, "knowledge"))
        } catch (e: Exception) {
            note("Could not prepare /logs/swarm: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    // ---- prompts --------------------------------------------------------------------------------------

    private fun planPrompt(): String = """
# Your job: ARCHITECT
The user's goal:
$goal

1. Look at the real project in /workspace first (module.toml files, AndroidManifest.xml, existing code, README or AGENTS.md) and read every file the user attached (/workspace/.cli-attachments).
2. Work out what the user really wants. If the goal is only a name and a rough idea or story, you design the COMPLETE product yourself: type of app or game, features, all screens, all levels or content, art and sound needs, progression, menus, settings, save/load.
3. Write the shared plan to /logs/swarm/PLAN.md (run `mkdir -p /logs/swarm` first). It must say:
   - what is built, which module and package, the technology (Compose or views, libGDX ...), the dependencies to add to module.toml;
   - the DESIGN DIRECTION: pick ONE palette from DESIGN.md (name it and write the hex values for light and dark), the type scale, the corner radius, the feeling in three words, the list of reusable components, the list of screens and how they connect;
   - the exact file names, class names and function signatures that agents share (models, repositories, state holders or ViewModels, screen entry functions), so that Data, Content, Backend and UI can work without waiting for each other;
   - the asset list: visual (sprites, textures, icons, 3D models: the maker) and audio, fonts, data, libraries (the assets agent);
   - which agent owns which files.
4. Write /logs/swarm/CHECKLIST.md: a numbered list of every concrete feature, screen and piece of content that must exist at the end (20 to 60 short, checkable items for a big goal).
5. Do NOT write app code yourself and do not change project files.
6. The helpers: integration (module.toml, manifest, wiring), data (models and storage), content (story, levels, texts, balance), assets (research, audio, fonts, libraries), maker (visual assets and 3D models), logic (backend logic), ui (design system first, then screens).
7. End your final message with ONE json block that gives each helper its task (3 to 8 sentences each, concrete, with file names and quantities):
```json
{"integration":"...","data":"...","content":"...","assets":"...","maker":"...","logic":"...","ui":"..."}
```
""".trimIndent()

    private fun foundationPrompt(role: Role, task: String): String {
        val wave = when (role.key) {
            "integration" -> "WAVE 1, FOUNDATION. Make the project a COMPILING skeleton first: module.toml with the dependencies for EVERYTHING the plan needs (check that each version exists), AndroidManifest.xml with every planned activity and permission, the Application class, and the entry activity that shows a simple real first screen. Other agents create the theme, models and content at the same time: use the names from PLAN.md."
            "data" -> "WAVE 1, FOUNDATION. Create the models, storage and repositories with the exact names from the plan, plus seed data, so the first launch has content. Plain Kotlin, compile-clean."
            "content" -> "WAVE 1, FOUNDATION. Write all the invented content as real files (data, JSON, strings, levels) in the format the Data agent's models expect (read the plan; if the Data files already exist, read them first). Then write /logs/swarm/design.md."
            "assets" -> "WAVE 1, FOUNDATION. Research and download audio, fonts, data and find the libraries; write research.md and assets.md."
            "maker" -> "WAVE 1, FOUNDATION. Download or make the visual assets and 3D models from the plan's asset list, in the palette and style of the plan."
            "ui" -> "WAVE 1, FOUNDATION = DESIGN SYSTEM ONLY. Create: the theme (colours light and dark from the palette in PLAN.md, typography, shapes), the spacing/dimension tokens, every reusable component the app needs from DESIGN.md section 3, and the launcher icon (adaptive vector in the palette). No screens yet. Everything compile-clean."
            else -> "WAVE 1, FOUNDATION."
        }
        return """
# Your job: ${role.title.uppercase()}
${role.brief}

$wave

The user's goal:
$goal

Your task from the Architect:
${task.ifBlank { "The architect gave no separate task: read /logs/swarm/PLAN.md and do the ${role.title} part of the goal." }}

Read /logs/swarm/PLAN.md, look at the real project files, then do your part completely: real, working code and files, no placeholders or TODOs.
""".trimIndent()
    }

    private fun featuresPrompt(role: Role, task: String): String {
        val wave = when (role.key) {
            "logic" -> "WAVE 2, FEATURES. The foundation exists and compiles: read it FIRST (module.toml, manifest, models, repositories, content, theme). Implement the app's logic against those real files: the state holders or ViewModels with the exact names the plan gives for the UI, the game loop, services, network. Every function the UI needs must exist."
            "ui" -> "WAVE 2, FEATURES = SCREENS. The design system exists (theme, tokens, components): read it FIRST and use ONLY it; never hard-code a colour, size or text in a screen. Build EVERY screen of the plan with all its states (loading, empty, error), the navigation, and connect each screen to the Backend's state holders (read them first). Every button must do something real."
            else -> "WAVE 2, FEATURES."
        }
        return """
# Your job: ${role.title.uppercase()}
${role.brief}

$wave

The user's goal:
$goal

Your task from the Architect:
${task.ifBlank { "Read /logs/swarm/PLAN.md and do the ${role.title} part of the goal." }}

The app compiled after wave 1. Keep it compiling: read the files you depend on before you call them.
""".trimIndent()
    }

    private fun reviewPrompt(): String = """
# Your job: CODE REVIEWER
${roles.first { it.key == "reviewer" }.brief}

The user's goal:
$goal

The app compiles. Now find the bugs that a compiler does not find. Read /logs/swarm/PLAN.md and /logs/swarm/CHECKLIST.md, then read the code file by file with QUALITY.md: wiring (every screen reachable, every button works, data flows end to end), crashes (null, empty, threads, lifecycle), game loop problems, resource leaks, logic errors, missing parts of the checklist. Fix each real problem with the smallest edit and run `sleep 5; sh /logs/check.sh`. Do not refactor working code and do not restyle the UI (the UI Designer does that next).
Reply with a list: `file:line - what was wrong - what you changed`, at most 15 lines.
""".trimIndent()

    private fun polishPrompt(): String = """
# Your job: UI DESIGNER
${roles.first { it.key == "polisher" }.brief}

The user's goal:
$goal

Read /logs/swarm/PLAN.md (Design direction) and DESIGN.md. Then go through EVERY screen and component and check it against DESIGN.md: one palette from the theme, spacing on the 4 dp grid with the same margins everywhere, a clear hierarchy (title, supporting text, content), one primary action per screen, touch targets of at least 48 dp, loading / empty / error states, readable text with enough contrast, dark theme, consistent corner radius and icon style, press feedback and short transitions, real texts, a launcher icon, edge-to-edge insets. Games: HUD in the safe area, big buttons in the thumb zones, main menu, pause, game over and win screens. Fix what is amateur by editing the UI, theme and resource files; keep every function name the logic calls. Run `sleep 5; sh /logs/check.sh` after your edits.
Reply with at most 12 lines: what you improved.
""".trimIndent()

    private fun verifyPrompt(): String = """
# Your job: VERIFIER
The user's goal:
$goal

The app was built by the engine and reviewed. You check the work against the checklist. Do NOT build (the engine does that).
1. Read /logs/swarm/CHECKLIST.md and /logs/swarm/PLAN.md.
2. Go through the checklist item by item against the real files. An item counts only if you saw it in the code or files: a stub, a TODO, an empty screen or a button that does nothing is missing.
3. Your final message must start with exactly one of these lines:
COMPLETE: YES
COMPLETE: NO
After COMPLETE: NO add a line `MISSING:` and then every missing or weak item as a bullet that starts with the owner in square brackets, one of [integration] [data] [content] [assets] [maker] [logic] [ui], for example:
- [ui] Level select screen has no locked state
- [logic] Pause does not stop the game loop
Be strict but fair: at most 15 items, the most important first.
""".trimIndent()

    private fun fixPrompt(role: Role, lines: List<String>): String = """
# Your job: FIX BUILD ERRORS (${role.title.uppercase()})
${role.brief}

The user's goal:
$goal

The engine built the app. These are the real errors, in files that YOU wrote:
${lines.joinToString("\n")}

For each error: open the file at that line, read the code around it and the definitions it uses (do not guess), fix the CAUSE with a small edit. If a definition is missing in a file of another agent, add what you need in your own file or adapt your call to what really exists. Run `sleep 5; sh /logs/check.sh`. Do not run the build and do not rewrite whole files.
Reply with 3 to 6 lines: what you fixed.
""".trimIndent()

    private fun doctorPrompt(buildText: String): String = """
# Your job: FIX THE BUILD (CODE REVIEWER)
${roles.first { it.key == "reviewer" }.brief}

The user's goal:
$goal

The engine built the app and it still fails. The agents that wrote the files already tried. You may edit ANY file. This is the build result:
${buildText.takeLast(6000)}

Find the real causes (read the files at the error lines and the definitions they use; look for a wrong import, a missing dependency in module.toml, a missing resource, a signature that does not match, a missing manifest entry), fix them with the smallest edits, and run `sleep 5; sh /logs/check.sh`. Do not run the build.
Reply with 3 to 8 lines: what was wrong and what you changed.
""".trimIndent()

    private fun missingPrompt(role: Role, items: List<String>): String = """
# Your job: FINISH WHAT IS MISSING (${role.title.uppercase()})
${role.brief}

The user's goal:
$goal

The Verifier checked the checklist. These items in YOUR area are missing or weak:
${items.joinToString("\n") { "- $it" }}

Build each one completely and for real (no stubs), keep the app compiling, and run `sleep 5; sh /logs/check.sh`. Do not run the build.
Reply with 3 to 6 lines: what you added.
""".trimIndent()

    private fun summaryPrompt(verifyText: String): String {
        val parts = synchronized(reports) { reports.takeLast(14).joinToString("\n\n") { it.take(500) } }
        return """
# Your job: SUMMARY for the user
The user's goal:
$goal

Reports of the agents (the last ones):
${parts.ifBlank { "(no reports)" }}

The last build result by the engine ($buildVerdict):
${lastBuildText.take(1500).ifBlank { "(no build result)" }}

The Verifier's last report:
${verifyText.takeLast(1500).ifBlank { "(no report)" }}

Write the final summary for the user in ${I18n.answerLanguage()}: short, simple, friendly, honest. Use markdown headings and bullets with these parts (the headings below are English: write them in the same language as the rest):
## What was built
## Which files / modules
## How to run it   (the build task, for example assemble:<module>:debug, and the APK path if the build gave one)
## Build result      (say plainly: built successfully, failed with what, or not built; "builds" does not mean "works on the phone")
## What was downloaded from the internet   (assets, libraries, with licence; "nothing" if nothing)
## What the team invented and added   (story, levels, characters, features that the team invented because the user gave only a short idea)
## Things to watch out for   (what is missing or risky)
Do not edit any files. Put the summary between the lines <<<SUMMARY and SUMMARY>>>, nothing else outside them except one short line.
""".trimIndent()
    }

    // ---- reading what the agents said -----------------------------------------------------------------

    /** The helpers' tasks from the Architect's last json block. A missing or broken block gives an empty map (default tasks). */
    private fun parsePlan(text: String?): Map<String, String> {
        if (text.isNullOrBlank()) {
            note("The plan came back empty: helpers use the default tasks.")
            return emptyMap()
        }
        var body: String? = null
        val fence = text.lastIndexOf("```json")
        if (fence >= 0) {
            val start = text.indexOf('\n', fence)
            val end = text.indexOf("```", start + 1)
            if (start >= 0 && end > start) body = text.substring(start + 1, end)
        }
        if (body == null) {
            val a = text.lastIndexOf('{')
            val b = text.lastIndexOf('}')
            if (a >= 0 && b > a) body = text.substring(a, b + 1)
        }
        if (body == null) {
            note("No task list found in the plan: helpers use the default tasks.")
            return emptyMap()
        }
        return try {
            val o = JSONObject(body.trim())
            val out = HashMap<String, String>()
            for (r in roles) {
                val v = o.optString(r.key, "")
                if (v.isNotBlank()) out[r.key] = v
            }
            out
        } catch (_: Exception) {
            note("The task list in the plan was not valid json: helpers use the default tasks.")
            emptyMap()
        }
    }

    private fun parseComplete(text: String): Boolean {
        val m = Regex("COMPLETE:\\s*(YES|NO)", RegexOption.IGNORE_CASE).findAll(text).lastOrNull() ?: return true
        return m.groupValues[1].equals("YES", ignoreCase = true)
    }

    /** The Verifier's missing items, grouped by the owner in square brackets. An unknown owner means the Backend. */
    private fun parseMissing(text: String, keys: Set<String>): Map<String, List<String>> {
        val rx = Regex("^\\s*[-*]\\s*\\[(\\w+)]\\s*(.+)$")
        val out = LinkedHashMap<String, MutableList<String>>()
        for (line in text.lines()) {
            val m = rx.find(line) ?: continue
            var k = m.groupValues[1].lowercase()
            if (k !in keys || k == "reviewer" || k == "polisher") k = "logic"
            val list = out.getOrPut(k) { ArrayList() }
            if (list.size < 8) list.add(m.groupValues[2].trim())
        }
        return out
    }

    private fun extractSummary(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val a = text.lastIndexOf("<<<SUMMARY")
        if (a < 0) return null
        val from = a + "<<<SUMMARY".length
        val b = text.indexOf("SUMMARY>>>", from)
        val body = (if (b > from) text.substring(from, b) else text.substring(from)).trim()
        return body.ifBlank { null }
    }

    /** Used when the Architect could not write the summary: built from the reports. */
    private fun fallbackSummary(): String {
        val sb = StringBuilder()
        sb.append("## ").append(I18n.tr("Team's work")).append("\n")
        sb.append(I18n.tr("Goal")).append(": ").append(goal).append("\n\n")
        val parts = synchronized(reports) { reports.takeLast(12).toList() }
        if (parts.isEmpty()) sb.append(I18n.tr("(no report)")).append("\n\n")
        for (p in parts) sb.append(p.take(400)).append("\n\n")
        sb.append("## ").append(I18n.tr("Build result")).append("\n")
        sb.append(
            when (buildVerdict) {
                "SUCCESS" -> I18n.tr("Build successful. (Whether it works on the phone is another matter: run it yourself.)")
                "FAILED" -> I18n.trf("Build failed, even after {0} rounds of fixing.", MAX_FIX_ROUNDS)
                else -> I18n.tr("No build happened or no result came. Build in CodeAssist yourself.")
            },
        ).append("\n")
        return sb.toString()
    }
}
