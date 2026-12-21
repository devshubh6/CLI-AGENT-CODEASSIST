package com.shubh.cliagents

import android.content.Context
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The language of the plugin. It follows the language of the app (the Android locale CodeAssist runs with), unless the
 * user picked one in Settings. Only text that exactly matches a known screen label is translated, so messages of the
 * agent, file names, chat titles and logs are never changed.
 *
 * To add a language: add its code to [codes] and a map like [hi].
 */
object I18n {
    /** "auto", "en" or "hi". Saved in the plugin settings. */
    var choice by mutableStateOf("auto")
        private set

    /** The language code of the phone (Android configuration), set by the panel. */
    var system by mutableStateOf("en")

    /**
     * CodeAssist's own language setting (`settings.appearance.language` in its prefs file): "system" or a language code.
     * The panel refreshes it every few seconds, so a change in CodeAssist shows up here without a restart.
     */
    var appPref by mutableStateOf("system")

    /** The choices of the picker: "auto" (follow CodeAssist), the languages of [Languages], and Hinglish. */
    val codes: List<String> get() = Languages.options.map { it.code }

    /** The language CodeAssist itself uses: its own setting, or the phone's language when that is "system". */
    private val appLanguage: String
        get() = if (appPref.isEmpty() || appPref.equals("system", ignoreCase = true)) {
            system.ifEmpty { "en" }
        } else {
            normalize(appPref)
        }

    /** "zh-CN", "zh_TW", "zh-Hans", "Chinese" all become "zh"; "pt-BR" becomes "pt". */
    private fun normalize(pref: String): String {
        val p = pref.trim().lowercase()
        return when {
            p.startsWith("zh") || p.contains("chinese") || p.contains("中文") -> "zh"
            p.contains("hindi") || p.contains("हिन्दी") -> "hi"
            else -> p.substringBefore('-').substringBefore('_')
        }
    }

    /**
     * What is really used: "hinglish" or a language code ("en", "ar", "es", "pt", "ru", "zh", "hi" ...). With "Auto" it
     * is the language CodeAssist is in. A language that has no table in [Languages] is translated once with OpenCode.
     */
    val lang: String
        get() = if (choice == "auto") appLanguage.ifEmpty { "en" } else choice

    /** Reads CodeAssist's language setting. It only looks at that one line and never logs the file. */
    fun readAppPref(ctx: Context): String {
        return try {
            val dir = ctx.getExternalFilesDir(null) ?: return "system"
            val f = File(dir, "codeassist/prefs.properties")
            if (!f.exists()) return "system"
            f.useLines { lines ->
                lines.firstOrNull { it.startsWith("settings.appearance.language=") }?.substringAfter('=')?.trim()
            } ?: "system"
        } catch (_: Throwable) {
            "system"
        }
    }

    fun load() {
        val saved = try {
            PluginEnv.getSetting("language")
        } catch (_: Throwable) {
            ""
        }
        // An older choice ("en" or "hi") from a previous version counts as Auto.
        choice = if (saved in codes) saved else "auto"
    }

    /** The user picked a language in the plugin's Settings. */
    fun pick(code: String) {
        if (code !in codes) return
        failedFor = ""
        choice = code
        try {
            PluginEnv.putSetting("language", code)
        } catch (_: Throwable) {
        }
    }

    /** Name of the current choice, as shown in Settings. */
    fun choiceLabel(): String {
        if (choice != "auto") return Languages.nativeName(choice) ?: choice
        val base = tr("Auto (follows CodeAssist)") + " · " + (Languages.nativeName(lang) ?: lang)
        return when {
            learning -> "$base · translating ..."
            failedFor == lang -> "$base · translation failed (OpenCode needed)"
            else -> base
        }
    }

    /** Label of one picker entry. "Auto" is written in the language that is active now. */
    internal fun optionLabel(o: LangOption): String = if (o.code == "auto") tr("Auto (follows CodeAssist)") else o.label

    fun tr(s: String): String {
        if (s.isEmpty()) return s
        return when (lang) {
            "en" -> s
            "hi" -> hi[s] ?: I18nExtra.hi[s] ?: dynamicHi(s) ?: s
            "hinglish" -> hl[s] ?: I18nExtra.hl[s] ?: dynamicHl(s) ?: s
            else -> {
                val table = Languages.table(lang)
                if (table != null) {
                    table[s] ?: I18nExtra.table(lang)?.get(s) ?: Languages.dynamic(lang, s) ?: s
                } else if (learnedFor == lang) {
                    learned[s] ?: s
                } else {
                    s
                }
            }
        }
    }

    /** [tr] for a text with {0}, {1} ... in it: translates the template, then fills in [args]. */
    fun trf(template: String, vararg args: Any): String {
        var t = tr(template)
        args.forEachIndexed { i, a -> t = t.replace("{$i}", a.toString()) }
        return t
    }

    /** The language the agents of the team answer in (their texts, the summary): follows the plugin's language. */
    fun answerLanguage(): String = when (lang) {
        "en" -> "English"
        "hi" -> "Hindi (Devanagari script)"
        "hinglish" -> "Hinglish (Hindi written in Latin letters)"
        "ar" -> "Arabic"
        "es" -> "Spanish"
        "pt" -> "Portuguese (Brazil)"
        "ru" -> "Russian"
        "zh" -> "Simplified Chinese"
        else -> Languages.nativeName(lang) ?: appPref.ifEmpty { lang }
    }

    // ---- any other language: translated once by OpenCode, then saved ------------------------------------------

    private var learned by mutableStateOf<Map<String, String>>(emptyMap())
    private var learnedFor by mutableStateOf("")
    private var failedFor by mutableStateOf("")

    var learning by mutableStateOf(false)
        private set

    private val builtIn = setOf("en", "hi", "hinglish") + Languages.codes

    private fun cacheFile(code: String): File? {
        val dir = PluginEnv.dataDir ?: return null
        return File(File(dir, "i18n"), code.replace(Regex("[^a-z0-9-]"), "") + ".json")
    }

    /** Every English screen text that a learned language has to translate: the older ones and the team's. */
    private val allKeys: Set<String> get() = hi.keys + I18nExtra.keys

    private fun parseMap(text: String): Map<String, String>? {
        val a = text.indexOf('{')
        val b = text.lastIndexOf('}')
        if (a < 0 || b <= a) return null
        return try {
            val o = JSONObject(text.substring(a, b + 1))
            val out = HashMap<String, String>()
            for (k in allKeys) {
                val v = o.optString(k, "")
                if (v.isNotBlank()) out[k] = v
            }
            if (out.size >= allKeys.size / 2) out else null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Called by the panel whenever [lang] changes. For a language that is not built in: loads the saved translation, or
     * asks OpenCode to translate the screen texts once (needs OpenCode installed and internet) and saves the answer.
     * Until then the texts stay in English.
     */
    fun refreshLearned() {
        val code = lang
        if (code in builtIn || learnedFor == code || learning || failedFor == code) return
        val cache = cacheFile(code)
        if (cache != null && cache.exists()) {
            val m = try {
                parseMap(cache.readText(Charsets.UTF_8))
            } catch (_: Exception) {
                null
            }
            if (m != null) {
                learned = m
                learnedFor = code
                // A saved translation from before the team texts existed lacks them: translate again, keep showing this one.
                if (I18nExtra.keys.all { it in m }) return
            }
        }
        if (!Setup.opencodeReady) return
        learning = true
        val rawCode = appPref.ifEmpty { code }
        Thread({
            var result: Map<String, String>? = null
            try {
                val prompt = "Translate these Android app UI strings from English to the language with code \"$rawCode\". " +
                    "Reply with ONLY one JSON object and nothing else: no code fence, no commentary. " +
                    "The keys are the English strings exactly as given, the values are the translations. " +
                    "Keep the words OpenCode, CodeAssist, Ubuntu, Node.js, Gemini CLI, Linux, Terminal, FREE and file paths unchanged. " +
                    "Keep line breaks (\\n) and quotes. Keep {0} and {1} unchanged. Strings: " + JSONArray(allKeys.toList()).toString()
                val dir = PluginEnv.logsDir()
                if (dir != null) {
                    dir.mkdirs()
                    File(dir, "i18n-prompt.txt").writeText(prompt, Charsets.UTF_8)
                    val out = Cli.run("opencode run \"\$(cat /logs/i18n-prompt.txt)\"", 300)
                    result = parseMap(out)
                    File(dir, "i18n-prompt.txt").delete()
                }
            } catch (_: Throwable) {
            }
            if (result != null) {
                try {
                    val c = cacheFile(code)
                    if (c != null) {
                        c.parentFile?.mkdirs()
                        c.writeText(JSONObject(result as Map<*, *>).toString(), Charsets.UTF_8)
                    }
                } catch (_: Throwable) {
                }
                learned = result
                learnedFor = code
            } else if (learnedFor != code) {
                failedFor = code
            }
            learning = false
        }, "cli-agents-i18n").apply { isDaemon = true }.start()
    }

    private val reWorking = Regex("^Working (\\d+:\\d+)$")
    private val reRunning = Regex("^Running {2}(\\d+:\\d+)$")
    private val reSaved = Regex("^(\\d+) saved$")
    private val reMessages = Regex("^(\\d+) messages · (.+)$")
    private val reMin = Regex("^(\\d+) min ago$")
    private val reHour = Regex("^(\\d+) h ago$")
    private val reDay = Regex("^(\\d+) d ago$")
    private val reNow = Regex("^Now: (.*)\\. Picking a model restarts the agent \\(your chat stays\\)\\.$")

    private fun timeHi(t: String): String {
        if (t == "just now") return "अभी"
        reMin.matchEntire(t)?.let { return "${it.groupValues[1]} मिनट पहले" }
        reHour.matchEntire(t)?.let { return "${it.groupValues[1]} घंटे पहले" }
        reDay.matchEntire(t)?.let { return "${it.groupValues[1]} दिन पहले" }
        return t
    }

    private fun dynamicHi(s: String): String? {
        reWorking.matchEntire(s)?.let { return "काम चल रहा है ${it.groupValues[1]}" }
        reExit.matchEntire(s)?.let { return "एजेंट बंद हो गया (कोड ${it.groupValues[1]})" }
        reRunning.matchEntire(s)?.let { return "चल रहा है  ${it.groupValues[1]}" }
        reSaved.matchEntire(s)?.let { return "${it.groupValues[1]} सेव" }
        reMessages.matchEntire(s)?.let {
            val parts = it.groupValues[2].split(" · ")
            val time = timeHi(parts.first())
            val rest = parts.drop(1).joinToString("") { p -> " · $p" }
            return "${it.groupValues[1]} संदेश · $time$rest"
        }
        reNow.matchEntire(s)?.let { return "अभी: ${it.groupValues[1]}। मॉडल चुनने पर एजेंट फिर से शुरू होगा (चैट बनी रहेगी)।" }
        if (s.startsWith("Context window:")) {
            return s.replace("Context window:", "कॉन्टेक्स्ट विंडो:").replace("max reply:", "अधिकतम जवाब:").replace("tokens", "टोकन")
        }
        if (s.startsWith("Could not read the model list from OpenCode.")) {
            return "OpenCode से मॉडल की सूची नहीं पढ़ सका।" + s.removePrefix("Could not read the model list from OpenCode.")
        }
        return null
    }

    private val reExit = Regex("^Agent exited \\(code (-?\\d+)\\)$")

    private fun timeHl(t: String): String {
        if (t == "just now") return "abhi"
        reMin.matchEntire(t)?.let { return "${it.groupValues[1]} minute pehle" }
        reHour.matchEntire(t)?.let { return "${it.groupValues[1]} ghante pehle" }
        reDay.matchEntire(t)?.let { return "${it.groupValues[1]} din pehle" }
        return t
    }

    private fun dynamicHl(s: String): String? {
        reWorking.matchEntire(s)?.let { return "Kaam chal raha hai ${it.groupValues[1]}" }
        reExit.matchEntire(s)?.let { return "Agent band ho gaya (code ${it.groupValues[1]})" }
        reRunning.matchEntire(s)?.let { return "Chal raha hai  ${it.groupValues[1]}" }
        reSaved.matchEntire(s)?.let { return "${it.groupValues[1]} saved" }
        reMessages.matchEntire(s)?.let {
            val parts = it.groupValues[2].split(" · ")
            val time = timeHl(parts.first())
            val rest = parts.drop(1).joinToString("") { p -> " · $p" }
            return "${it.groupValues[1]} message · $time$rest"
        }
        reNow.matchEntire(s)?.let { return "Abhi: ${it.groupValues[1]}. Model chunne par agent dobara shuru hoga (chat bani rahegi)." }
        if (s.startsWith("Could not read the model list from OpenCode.")) {
            return "OpenCode se model ki list nahi padh paaya." + s.removePrefix("Could not read the model list from OpenCode.")
        }
        return null
    }

    private val hl: Map<String, String> = mapOf(
        "Ready" to "Taiyaar",
        "Working" to "Kaam chal raha hai",
        "Working ..." to "Kaam chal raha hai ...",
        "Starting OpenCode ..." to "OpenCode shuru ho raha hai ...",
        "Opening session ..." to "Session khul raha hai ...",
        "Stopped" to "Ruka hua",
        "Failed" to "Fail",
        "Settings" to "Settings",
        "Agent" to "Agent",
        "Ask before acting" to "Karne se pehle pucho",
        "Asks before editing files or running commands." to "File badalne ya command chalane se pehle puchta hai.",
        "Restart agent" to "Agent dobara shuru karo",
        "Stop agent" to "Agent roko",
        "Chat" to "Chat",
        "Copy whole chat" to "Poori chat copy karo",
        "Tools" to "Tools",
        "Terminal log" to "Terminal log",
        "Setup" to "Setup",
        "Everything is installed" to "Sab kuch install hai",
        "OpenCode is not installed yet" to "OpenCode abhi install nahi hai",
        "Project" to "Project",
        "No project open" to "Koi project khula nahi hai",
        "Language" to "Bhasha",
        "Auto (follows CodeAssist)" to "Auto (CodeAssist ke saath)",
        "Back to chat" to "Chat par wapas",
        "What should we work on?" to "Aaj kis par kaam karein?",
        "OpenCode is not installed" to "OpenCode install nahi hai",
        "Open Setup" to "Setup kholo",
        "Message the agent" to "Agent ko message likho",
        "Starting the agent ..." to "Agent shuru ho raha hai ...",
        "Photo" to "Photo",
        "File" to "File",
        "Model" to "Model",
        "Permission needed" to "Permission chahiye",
        "Allow" to "Allow karo",
        "Allow once" to "Ek baar allow karo",
        "Allow always" to "Hamesha allow karo",
        "Reject" to "Mana karo",
        "Deny" to "Mana karo",
        "Choose a photo" to "Photo chuno",
        "Choose a file" to "File chuno",
        "Free only" to "Sirf free",
        "Show all" to "Sab dikhao",
        "FREE" to "FREE",
        "No free model found. Tap \"Show all\"." to "Koi free model nahi mila. \"Sab dikhao\" dabao.",
        "Tokens" to "Tokens",
        "All time" to "Ab tak",
        "30 days" to "30 din",
        "7 days" to "7 din",
        "Today" to "Aaj",
        "Model in use" to "Use ho raha model",
        "OpenCode default" to "OpenCode ka default",
        "OpenCode printed nothing. Chat with it first, then reload." to "OpenCode ne kuch nahi dikhaya. Pehle usse chat karo, phir reload karo.",
        "No photos found in DCIM, Pictures, Screenshots or Download. If you have photos there, give CodeAssist \"All files access\" (Android Settings, Apps, CodeAssist, Permissions)." to
            "DCIM, Pictures, Screenshots ya Download me koi photo nahi mili. Agar wahan photos hain to CodeAssist ko \"All files access\" do (Android Settings, Apps, CodeAssist, Permissions).",
        "Cannot read this folder. CodeAssist may need \"All files access\" (Android Settings, Apps, CodeAssist, Permissions)." to
            "Ye folder padh nahi sakta. CodeAssist ko \"All files access\" chahiye ho sakta hai (Android Settings, Apps, CodeAssist, Permissions).",
        "Chat history" to "Chat history",
        "No saved chats yet.\nA chat is saved as soon as you send a message in it." to
            "Abhi koi saved chat nahi hai.\nMessage bhejte hi chat save ho jaati hai.",
        "Open now" to "Abhi khuli hai",
        "Install" to "Install",
        "Download" to "Download",
        "Reinstall" to "Dobara install",
        "A small Linux system (about 30 MB)" to "Ek chhota Linux system (lagbhag 30 MB)",
        "Official binary download (fast, no apt)" to "Official binary download (tez, apt nahi)",
        "Open-source coding agent" to "Open-source coding agent",
        "Old Gemini CLI install" to "Purana Gemini CLI install",
        "Gemini CLI is no longer part of this plugin. You can remove it to free space." to
            "Gemini CLI ab is plugin ka hissa nahi hai. Jagah khali karne ke liye ise hata sakte ho.",
        "Remove Gemini CLI" to "Gemini CLI hatao",
        "Maintenance" to "Maintenance",
        "Use these if an install keeps failing. Re-download and Delete remove everything installed in Ubuntu." to
            "Install baar-baar fail ho to inka use karo. Re-download aur Delete se Ubuntu me install ki hui sab cheezein hat jaati hain.",
        "Repair" to "Repair",
        "Refresh" to "Refresh",
        "Re-download" to "Dobara download",
        "Delete Ubuntu" to "Ubuntu hatao",
        "Tap again to confirm" to "Pakka karne ke liye dobara dabao",
        "Terminal" to "Terminal",
        "Cancel" to "Cancel",
        "Logs appear here when you download or install something." to "Download ya install karne par log yahan dikhenge.",
        "Skills" to "Skills",
        "Add skills" to "Skills jodo",
        "Paste a GitHub link, a link to a .zip or SKILL.md, or a file or folder path on your phone." to
            "GitHub link, .zip ya SKILL.md ka link, ya phone ki file ya folder ka path paste karo.",
        "Choose file" to "File chuno",
        "Save & add" to "Save karo aur jodo",
        "Restart agent now" to "Agent abhi dobara shuru karo",
        "Installed skills" to "Installed skills",
        "Remove all skills" to "Saari skills hatao",
        "Remove" to "Hatao",
    )

    private val hi: Map<String, String> = mapOf(
        // header and status
        "Ready" to "तैयार",
        "Working" to "काम चल रहा है",
        "Working ..." to "काम चल रहा है ...",
        "Starting OpenCode ..." to "OpenCode शुरू हो रहा है ...",
        "Opening session ..." to "सेशन खुल रहा है ...",
        "Stopped" to "रुका हुआ",
        "Failed" to "फेल",
        // settings
        "Settings" to "सेटिंग्स",
        "Agent" to "एजेंट",
        "Ask before acting" to "करने से पहले पूछें",
        "Asks before editing files or running commands." to "फ़ाइल बदलने या कमांड चलाने से पहले पूछता है।",
        "Restart agent" to "एजेंट फिर से शुरू करें",
        "Stop agent" to "एजेंट रोकें",
        "Chat" to "चैट",
        "Copy whole chat" to "पूरी चैट कॉपी करें",
        "Tools" to "टूल्स",
        "Terminal log" to "टर्मिनल लॉग",
        "Setup" to "सेटअप",
        "Everything is installed" to "सब कुछ इंस्टॉल है",
        "OpenCode is not installed yet" to "OpenCode अभी इंस्टॉल नहीं है",
        "Project" to "प्रोजेक्ट",
        "No project open" to "कोई प्रोजेक्ट खुला नहीं है",
        "Language" to "भाषा",
        "Auto (follows CodeAssist)" to "ऑटो (CodeAssist के साथ)",
        // chat
        "Back to chat" to "चैट पर वापस",
        "What should we work on?" to "आज किस पर काम करें?",
        "OpenCode is not installed" to "OpenCode इंस्टॉल नहीं है",
        "Open Setup" to "सेटअप खोलें",
        "Message the agent" to "एजेंट को संदेश लिखें",
        "Starting the agent ..." to "एजेंट शुरू हो रहा है ...",
        "Photo" to "फ़ोटो",
        "File" to "फ़ाइल",
        "Model" to "मॉडल",
        "Permission needed" to "अनुमति चाहिए",
        "Allow" to "अनुमति दें",
        "Allow once" to "एक बार अनुमति दें",
        "Allow always" to "हमेशा अनुमति दें",
        "Reject" to "मना करें",
        "Deny" to "मना करें",
        // panes
        "Choose a photo" to "फ़ोटो चुनें",
        "Choose a file" to "फ़ाइल चुनें",
        "Free only" to "सिर्फ़ फ्री",
        "Show all" to "सब दिखाओ",
        "FREE" to "फ्री",
        "No free model found. Tap \"Show all\"." to "कोई फ्री मॉडल नहीं मिला। \"सब दिखाओ\" दबाएं।",
        "Tokens" to "टोकन",
        "All time" to "अब तक",
        "30 days" to "30 दिन",
        "7 days" to "7 दिन",
        "Today" to "आज",
        "Model in use" to "इस्तेमाल हो रहा मॉडल",
        "OpenCode default" to "OpenCode का डिफ़ॉल्ट",
        "OpenCode printed nothing. Chat with it first, then reload." to "OpenCode ने कुछ नहीं दिखाया। पहले उससे चैट करें, फिर रीलोड करें।",
        "No photos found in DCIM, Pictures, Screenshots or Download. If you have photos there, give CodeAssist \"All files access\" (Android Settings, Apps, CodeAssist, Permissions)." to
            "DCIM, Pictures, Screenshots या Download में कोई फ़ोटो नहीं मिली। अगर वहाँ फ़ोटो हैं तो CodeAssist को \"All files access\" दें (Android Settings, Apps, CodeAssist, Permissions)।",
        "Cannot read this folder. CodeAssist may need \"All files access\" (Android Settings, Apps, CodeAssist, Permissions)." to
            "यह फ़ोल्डर पढ़ नहीं सकता। CodeAssist को \"All files access\" चाहिए हो सकता है (Android Settings, Apps, CodeAssist, Permissions)।",
        // history
        "Chat history" to "चैट हिस्ट्री",
        "No saved chats yet.\nA chat is saved as soon as you send a message in it." to
            "अभी कोई सेव की हुई चैट नहीं है।\nसंदेश भेजते ही चैट सेव हो जाती है।",
        "Open now" to "अभी खुली है",
        // setup
        "Install" to "इंस्टॉल",
        "Download" to "डाउनलोड",
        "Reinstall" to "फिर से इंस्टॉल",
        "A small Linux system (about 30 MB)" to "एक छोटा Linux सिस्टम (लगभग 30 MB)",
        "Official binary download (fast, no apt)" to "ऑफिशियल बाइनरी डाउनलोड (तेज़, apt नहीं)",
        "Open-source coding agent" to "ओपन-सोर्स कोडिंग एजेंट",
        "Old Gemini CLI install" to "पुराना Gemini CLI इंस्टॉल",
        "Gemini CLI is no longer part of this plugin. You can remove it to free space." to
            "Gemini CLI अब इस प्लगइन का हिस्सा नहीं है। जगह खाली करने के लिए इसे हटा सकते हैं।",
        "Remove Gemini CLI" to "Gemini CLI हटाएं",
        "Maintenance" to "मरम्मत",
        "Use these if an install keeps failing. Re-download and Delete remove everything installed in Ubuntu." to
            "अगर इंस्टॉल बार-बार फेल हो तो इनका इस्तेमाल करें। Re-download और Delete से Ubuntu में इंस्टॉल की हुई सब चीज़ें हट जाती हैं।",
        "Repair" to "रिपेयर",
        "Refresh" to "रिफ्रेश",
        "Re-download" to "फिर से डाउनलोड",
        "Delete Ubuntu" to "Ubuntu हटाएं",
        "Tap again to confirm" to "पक्का करने के लिए फिर दबाएं",
        // terminal
        "Terminal" to "टर्मिनल",
        "Cancel" to "रद्द करें",
        "Logs appear here when you download or install something." to "डाउनलोड या इंस्टॉल करने पर लॉग यहाँ दिखेंगे।",
        "Skills" to "स्किल्स",
        "Add skills" to "स्किल्स जोड़ें",
        "Paste a GitHub link, a link to a .zip or SKILL.md, or a file or folder path on your phone." to
            "GitHub लिंक, .zip या SKILL.md का लिंक, या फ़ोन की फ़ाइल या फ़ोल्डर का पाथ पेस्ट करें।",
        "Choose file" to "फ़ाइल चुनें",
        "Save & add" to "सेव करें और जोड़ें",
        "Restart agent now" to "एजेंट अभी फिर से शुरू करें",
        "Installed skills" to "इंस्टॉल की हुई स्किल्स",
        "Remove all skills" to "सारी स्किल्स हटाएं",
        "Remove" to "हटाएं",
    )
}

/** Short name used at call sites that build text by hand. */
internal fun tr(s: String): String = I18n.tr(s)

// ---- Text that translates ------------------------------------------------------------------------------
// Same name and parameters as material3's Text. Files of this plugin use these instead (they do not import material3's
// Text), so every label goes through [I18n.tr] without changing each call.

@Composable
internal fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    androidx.compose.material3.Text(
        text = I18n.tr(text),
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = onTextLayout,
        style = style,
    )
}

/** Rich text (the agent's answers) is never translated. */
@Composable
internal fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,
) {
    androidx.compose.material3.Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = onTextLayout,
        style = style,
    )
}
