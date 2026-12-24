package com.shubh.cliagents

import com.kyant.backdrop.backdrops.layerBackdrop
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ide.plugin.ui.ToolWindow
import dev.ide.plugin.ui.ToolWindowAnchor
import dev.ide.plugin.ui.UiContext
import dev.ide.plugin.ui.UiPlugin
import dev.ide.plugin.ui.UiRegistration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * UI facet. Contributes the "CLI Agents" tool window on the right side of the IDE.
 *  - Chat tab: talk to the agent on the open project (ChatScreen.kt).
 *  - Setup tab: install Ubuntu, Node.js and the agents (SetupScreen.kt).
 *  - A terminal that shows the live log of installs (Components.kt).
 */
class CliAgentsUiPlugin : UiPlugin {
    override val id = "com.shubh.cliagents"

    override fun contribute(ui: UiRegistration) {
        ui.toolWindow(
            ToolWindow(
                id = "com.shubh.cliagents.panel",
                title = "CLI Agents",
                iconId = "sparkle",
                anchor = ToolWindowAnchor.RIGHT,
            ) { ctx -> ClaudeTheme { CliAgentsPanel(ctx) } },
        )
    }
}

@Composable
private fun CliAgentsPanel(ctx: UiContext) {
    // The plugin follows the language of CodeAssist: its own setting first, the phone's language when that says "system".
    val appLanguage = LocalConfiguration.current.locales[0].language
    val appContext = LocalContext.current
    LaunchedEffect(Unit) { I18n.load() }
    SideEffect { I18n.system = appLanguage }
    LaunchedEffect(appContext) {
        while (true) {
            I18n.appPref = withContext(Dispatchers.IO) { I18n.readAppPref(appContext) }
            delay(3000)
        }
    }
    // A language that is not built in is translated once with OpenCode (or loaded from the saved copy).
    LaunchedEffect(I18n.lang, Setup.opencodeReady) { I18n.refreshLearned() }

    // Main view is always Chat once ready. Setup / Settings / Terminal are overlays from the header.
    var showSetup by remember { mutableStateOf(false) }
    var showTerminal by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showAgents by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        Setup.refresh()
        // First open: force Setup until OpenCode is ready, then stay on Chat.
        if (!initialized) {
            showSetup = !Setup.opencodeReady
            initialized = true
        }
    }

    // When setup finishes, close Setup and land on Chat.
    LaunchedEffect(Setup.opencodeReady) {
        if (Setup.opencodeReady && showSetup && !Setup.busy) {
            showSetup = false
            showSettings = false
        }
    }

    // Follow the project that is open in the IDE. The chat and the agent move with it.
    val projectPath = ctx.projectPath
    LaunchedEffect(projectPath) { AcpChat.onProjectChanged(projectPath) }
    LaunchedEffect(Unit) {
        while (true) {
            // Keeps the build bridge connected to the IDE and aware of the open project.
            IdeBridge.attach(ctx)
            delay(2000)
            AcpChat.onProjectChanged(ctx.projectPath)
        }
    }

    // Start OpenCode by itself the first time the panel opens (once per IDE run), when it is installed and a project is open.
    LaunchedEffect(Setup.opencodeReady, projectPath) {
        if (Setup.opencodeReady && projectPath != null && !AcpChat.autoStarted && !AcpChat.active) {
            AcpChat.autoStarted = true
            AcpChat.start("OpenCode", "opencode acp", projectPath)
        }
    }

    // An install started: show its log.
    LaunchedEffect(Setup.busy) {
        if (Setup.busy) {
            showTerminal = true
            showSetup = true
            showSettings = false
        }
    }

    // Until OpenCode is ready, keep Setup open.
    val forceSetup = !Setup.opencodeReady
    val setupOpen = forceSetup || showSetup

    Box(modifier = Modifier.fillMaxSize()) {
    val glassBackdrop = com.kyant.backdrop.backdrops.rememberLayerBackdrop()
    GlassWallpaper(Modifier.matchParentSize().then(Modifier.layerBackdrop(glassBackdrop)))
    androidx.compose.runtime.CompositionLocalProvider(LocalGlass provides glassBackdrop) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The chat has its own top bar (like the Claude app); Setup uses this one.
        if (setupOpen && !showSettings) {
            Header(
                settingsOpen = showSettings,
                onToggleSettings = {
                    showSettings = !showSettings
                    if (showSettings) {
                        showTerminal = false
                        if (!forceSetup) showSetup = false
                    }
                },
                onStartOpenCode = {
                    if (Setup.opencodeReady) {
                        showSetup = false
                        showSettings = false
                        AcpChat.start("OpenCode", "opencode acp", projectPath)
                    } else {
                        showSetup = true
                    }
                },
            )
        }

        when {
            showSettings -> SettingsPanel(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onClose = { showSettings = false },
                onOpenTerminal = {
                    showSettings = false
                    showTerminal = true
                },
                onOpenSetup = {
                    showSettings = false
                    showSetup = true
                },
                onRestart = {
                    showSettings = false
                    AcpChat.start("OpenCode", "opencode acp", projectPath)
                },
            )
            setupOpen -> Column(
                modifier = Modifier.weight(if (showTerminal) 0.5f else 1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!forceSetup) TextAction("Back to chat", Ic.Close) { showSetup = false }
                SetupScreen(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    onOpenTerminal = { showTerminal = true },
                )
            }
            showAgents -> SwarmScreen(
                projectPath = projectPath,
                onBack = { showAgents = false },
                modifier = Modifier.weight(if (showTerminal) 0.5f else 1f).fillMaxWidth(),
            )
            else -> ChatScreen(
                projectPath = projectPath,
                activeFile = ctx.activeFilePath,
                onOpenSetup = { showSetup = true },
                onOpenSettings = {
                    showSettings = true
                    showTerminal = false
                },
                onStartAgent = {
                    if (Setup.opencodeReady) {
                        AcpChat.start("OpenCode", "opencode acp", projectPath)
                    } else {
                        showSetup = true
                    }
                },
                onOpenAgents = { showAgents = true },
                onOpenHistory = { showHistory = true },
                modifier = Modifier.weight(if (showTerminal) 0.5f else 1f).fillMaxWidth(),
            )
        }

        if (showTerminal && !showSettings) {
            TerminalPanel(
                modifier = Modifier.weight(0.5f).fillMaxWidth(),
                onClose = { showTerminal = false },
            )
        }

        if (!forceSetup) {
            NavBar(glassBackdrop, selected = if (showSettings) 2 else if (showAgents) 1 else 0) { tab ->
                showSettings = tab == 2
                showAgents = tab == 1
                showSetup = false
                if (tab == 2) showTerminal = false
            }
        }
    }
    HistoryDrawer(showHistory) { showHistory = false }
    }
    }
}

@Composable
private fun Header(
    settingsOpen: Boolean,
    onToggleSettings: () -> Unit,
    onStartOpenCode: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val state = AcpChat.agentState
    val dot = when {
        AcpChat.busy -> WarnOrange
        state.startsWith("Ready") -> OkGreen
        state.startsWith("Failed") || state.contains("exited") -> ErrRed
        AcpChat.active -> WarnOrange
        else -> muted()
    }
    val statusText = when {
        AcpChat.busy -> "Working"
        state.startsWith("Ready") -> "Ready"
        else -> state
    }
    val agentRunning = AcpChat.active && AcpChat.agentName == "OpenCode"
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(imageVector = Ic.Starburst, contentDescription = null, tint = cs.primary, modifier = Modifier.size(28.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("CLI Agents", fontWeight = FontWeight.Medium, fontSize = 17.sp, fontFamily = ClaudeSerif)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dot))
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    color = muted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconAction(
            icon = if (agentRunning) Ic.Refresh else Ic.Play,
            description = if (agentRunning) "Restart agent" else "Start agent",
            tint = when {
                !Setup.opencodeReady -> muted()
                agentRunning -> cs.primary
                else -> OkGreen
            },
            size = 38.dp,
            enabled = Setup.opencodeReady && !AcpChat.busy,
            onClick = onStartOpenCode,
        )
        IconAction(
            icon = Ic.Settings,
            description = if (settingsOpen) "Close settings" else "Settings",
            tint = if (settingsOpen) cs.primary else muted(),
            size = 38.dp,
            onClick = onToggleSettings,
        )
    }
}

/** Settings: everything that is not needed every minute lives here. */
@Composable
private fun SettingsPanel(
    modifier: Modifier,
    onClose: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenSetup: () -> Unit,
    onRestart: () -> Unit,
) {
    val copier = rememberCopier()
    val agentRunning = AcpChat.active
    var ask by remember { mutableStateOf(AgentConfig.askBeforeActing()) }
    var showLangs by remember { mutableStateOf(true) }
    var page by remember { mutableStateOf("") }
    var confirmReset by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (page.isNotEmpty()) {
                IconAction(Ic.Back, "Back", MaterialTheme.colorScheme.onSurface, size = 38.dp) {
                    page = ""
                    confirmReset = false
                }
            }
            Text(page.ifEmpty { "Settings" }, fontFamily = ClaudeSerif, fontWeight = FontWeight.Medium, fontSize = 22.sp, modifier = Modifier.weight(1f))
            IconAction(Ic.Close, "Close settings", muted(), size = 38.dp, onClick = onClose)
        }

        // The home page: one row per section, grouped. Each row opens its own page.
        if (page.isEmpty()) {
            SettingsHeading("Assistant")
            SoftCard {
                SettingRow(Ic.Lock, "Agent", "Permissions, restart, stop", true) { page = "Agent" }
                SettingRow(Ic.Bulb, "Skills", "What the agent knows how to do", true) { page = "Skills" }
                SettingRow(Ic.Chat, "Chat", "Copy the conversation", true) { page = "Chat" }
            }
            SettingsHeading("App")
            SoftCard {
                SettingRow(Ic.Build, "Tools", "Terminal log, setup, reset", true) { page = "Tools" }
                SettingRow(Ic.Code, "Language", I18n.choiceLabel(), true) { page = "Language" }
                SettingRow(Ic.Info, "About", "Credits and project", true) { page = "About" }
            }
        }

        if (page == "Agent") {
        SoftCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingIcon(Ic.Lock)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Ask before acting", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("Asks before editing files or running commands.", color = muted(), fontSize = 12.sp)
                }
                Switch(
                    checked = ask,
                    onCheckedChange = {
                        ask = it
                        AgentConfig.setAskBeforeActing(it)
                    },
                )
            }
        }
        SoftCard {
            SettingRow(
                icon = Ic.Refresh,
                title = "Restart agent",
                subtitle = null,
                enabled = Setup.opencodeReady && !AcpChat.busy,
                onClick = onRestart,
            )
            SettingRow(
                icon = Ic.Stop,
                title = "Stop agent",
                subtitle = null,
                enabled = agentRunning,
                onClick = { AcpChat.stop() },
            )
        }

        }

        if (page == "Chat") {
        SoftCard {
            SettingRow(
                icon = Ic.Copy,
                title = "Copy whole chat",
                subtitle = null,
                enabled = AcpChat.messages.isNotEmpty(),
                onClick = { copier.copy(AcpChat.transcript()) },
            )
        }

        }

        if (page == "Skills") {
        SkillsCard(onRestart = onRestart)

        }

        if (page == "Tools") {
        SoftCard {
            SettingRow(icon = Ic.Terminal, title = "Terminal log", subtitle = null, enabled = true, onClick = onOpenTerminal)
            SettingRow(
                icon = Ic.Build,
                title = "Setup",
                subtitle = if (Setup.opencodeReady) "Everything is installed" else "OpenCode is not installed yet",
                enabled = true,
                onClick = onOpenSetup,
            )
            SettingRow(
                icon = Ic.Refresh,
                title = if (confirmReset) "Tap again to reset OpenCode" else "Reset OpenCode",
                subtitle = if (confirmReset) {
                    "Stops the agents, deletes the CLI, downloads it again"
                } else {
                    "Deletes the OpenCode CLI and installs it again. Your chats are kept."
                },
                enabled = Setup.rootfsReady && !Setup.busy,
                onClick = {
                    if (!confirmReset) {
                        confirmReset = true
                    } else {
                        confirmReset = false
                        Swarm.stop()
                        AcpChat.stop()
                        Setup.resetOpenCode()
                        onOpenSetup()
                    }
                },
            )
            SettingRow(
                icon = Ic.Download,
                title = "Install Sculta (3D models)",
                subtitle = "Small 3D modeling engine for agents (GPL-3.0). The Asset Maker uses it to build 3D models (GLB).",
                enabled = Setup.rootfsReady && !Setup.busy,
                onClick = {
                    Setup.installSculta()
                    onOpenSetup()
                },
            )
        }

        }

        if (page == "Language") {
        SoftCard {
            SettingRow(
                icon = Ic.Info,
                title = "Language",
                subtitle = I18n.choiceLabel(),
                enabled = true,
                onClick = { showLangs = !showLangs },
            )
            if (showLangs) {
                Languages.options.forEach { o ->
                    val selected = I18n.choice == o.code
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { I18n.pick(o.code) }
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                            if (selected) Ico(Ic.Check, MaterialTheme.colorScheme.primary, 20.dp)
                        }
                        Text(
                            I18n.optionLabel(o),
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }

        }

        if (page == "About") {
        SettingsHeading("Credits")
        SoftCard {
            listOf(
                "CLI Agents: developed by Shubham",
                "Icons: Lucide (ISC License), lucide.dev",
                "Liquid glass: AndroidLiquidGlass (Backdrop) by Kyant (Apache-2.0)",
                "Floating bar inspired by compose-floating-tab-bar by elyesmansour (Apache-2.0)",
            ).forEach { androidx.compose.material3.Text(it, fontSize = 12.sp, lineHeight = 18.sp) }
        }

        SettingsHeading("Project")
        SoftCard {
            Text(
                AcpChat.project ?: "No project open",
                fontSize = 12.sp,
                color = muted(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        }
    }
}

@Composable
private fun SettingsHeading(text: String) {
    Text(
        text = tr(text).uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
    )
}

@Composable
private fun SettingIcon(icon: ImageVector) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(36.dp).clip(CircleShape).background(cs.primaryContainer),
        contentAlignment = Alignment.Center,
    ) { Ico(icon, cs.onPrimaryContainer, 20.dp) }
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, subtitle: String?, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(vertical = 6.dp)
            .alpha(if (enabled) 1f else 0.4f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingIcon(icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            if (subtitle != null) Text(subtitle, color = muted(), fontSize = 12.sp)
        }
    }
}
