package com.shubh.cliagents

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import kotlinx.coroutines.delay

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
            ) { ctx -> CliAgentsPanel(ctx) },
        )
    }
}

@Composable
private fun CliAgentsPanel(ctx: UiContext) {
    // Main view is always Chat once ready. Setup / Settings / Terminal are overlays from the header.
    var showSetup by remember { mutableStateOf(false) }
    var showTerminal by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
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

    Column(
        modifier = Modifier.fillMaxSize().padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Header(
            projectPath = projectPath,
            terminalOpen = showTerminal,
            setupOpen = setupOpen,
            settingsOpen = showSettings,
            onToggleTerminal = {
                showTerminal = !showTerminal
                if (showTerminal) {
                    showSettings = false
                }
            },
            onToggleSetup = {
                if (forceSetup) return@Header
                showSetup = !showSetup
                if (showSetup) {
                    showSettings = false
                    showTerminal = false
                }
            },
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

        when {
            showSettings -> SettingsPanel(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onClose = { showSettings = false },
            )
            setupOpen -> SetupScreen(
                modifier = Modifier.weight(if (showTerminal) 0.5f else 1f).fillMaxWidth(),
                onOpenTerminal = { showTerminal = true },
            )
            else -> ChatScreen(
                projectPath = projectPath,
                activeFile = ctx.activeFilePath,
                onOpenSetup = { showSetup = true },
                modifier = Modifier.weight(if (showTerminal) 0.5f else 1f).fillMaxWidth(),
            )
        }

        if (showTerminal && !showSettings) {
            TerminalPanel(
                modifier = Modifier.weight(0.5f).fillMaxWidth(),
                onClose = { showTerminal = false },
            )
        }
    }
}

@Composable
private fun Header(
    projectPath: String?,
    terminalOpen: Boolean,
    setupOpen: Boolean,
    settingsOpen: Boolean,
    onToggleTerminal: () -> Unit,
    onToggleSetup: () -> Unit,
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
    val agentRunning = AcpChat.active && AcpChat.agentName == "OpenCode"
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(imageVector = Ic.Logo, contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(34.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("CLI Agents", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dot))
                Text(
                    text = if (AcpChat.busy) "${AcpChat.agentName} is working" else state,
                    fontSize = 12.sp,
                    color = muted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconAction(
            icon = Ic.Terminal,
            description = if (terminalOpen) "Hide terminal" else "Show terminal",
            tint = if (terminalOpen) cs.primary else muted(),
            size = 36.dp,
            onClick = onToggleTerminal,
        )
        IconAction(
            icon = Ic.Build,
            description = if (setupOpen) "Hide setup" else "Setup",
            tint = if (setupOpen) cs.primary else muted(),
            size = 36.dp,
            onClick = onToggleSetup,
        )
        IconAction(
            icon = if (agentRunning) Ic.Refresh else Ic.Play,
            description = if (agentRunning) "Restart OpenCode" else "Start OpenCode",
            tint = when {
                !Setup.opencodeReady -> muted()
                agentRunning -> cs.primary
                else -> OkGreen
            },
            size = 36.dp,
            enabled = Setup.opencodeReady && !AcpChat.busy,
            onClick = onStartOpenCode,
        )
        IconAction(
            icon = Ic.Settings,
            description = if (settingsOpen) "Hide settings" else "Settings",
            tint = if (settingsOpen) cs.primary else muted(),
            size = 36.dp,
            onClick = onToggleSettings,
        )
    }
}

@Composable
private fun TabPill(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val bg = if (selected) cs.primaryContainer else Color.Transparent
    val fg = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant
    Row(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, if (selected) cs.primary else cs.outlineVariant, shape)
            .clickable { onClick() }
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Ico(icon, fg, 18.dp)
        Text(
            text = label,
            color = fg,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 14.sp,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

/** Settings panel opened from the gear icon next to the terminal. */
@Composable
private fun SettingsPanel(modifier: Modifier, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var ask by remember { mutableStateOf(AgentConfig.askBeforeActing()) }
    var probeText by remember { mutableStateOf("") }
    val probeCopier = rememberCopier()
    val probeContext = androidx.compose.ui.platform.LocalContext.current

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Ico(Ic.Settings, cs.primary, 20.dp)
            Text("Settings", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            IconAction(Ic.Close, "Close settings", muted(), size = 36.dp, onClick = onClose)
        }

        SoftCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Ico(Ic.Lock, cs.primary, 20.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Ask before acting", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "On: agent asks before editing files, running commands (build, shell) or downloading. " +
                            "Off: agent can edit, build and download freely. Applies next time you start the agent.",
                        color = muted(),
                        fontSize = 12.sp,
                    )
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
            Text("Developer: read CodeAssist API", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "Lists the real build and diagnostics classes of this CodeAssist, so the plugin can be connected to them. " +
                    "Tap, then Copy and send the text to Claude.",
                color = muted(),
                fontSize = 12.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextAction("Read", Ic.Code) {
                    probeText = "Reading ..."
                    Thread({ probeText = ApiProbe2.run(probeContext) }, "cli-agents-probe").apply { isDaemon = true }.start()
                }
                if (probeText.isNotEmpty()) TextAction("Copy", Ic.Copy) { probeCopier.copy(probeText) }
            }
            if (probeText.isNotEmpty()) {
                Text(probeText, fontSize = 10.sp, color = muted(), maxLines = 12, overflow = TextOverflow.Ellipsis)
            }
        }

        SoftCard {
            Text("Agent powers", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(
                "When Ask is off, the agent can:\n" +
                    "• Edit and create files in the open project\n" +
                    "• Run build / shell commands\n" +
                    "• Download from the internet and add to the project",
                color = muted(),
                fontSize = 12.sp,
            )
        }

        SoftCard {
            Text("Status", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text("Ubuntu: ${if (Setup.rootfsReady) "ready" else "not installed"}", fontSize = 12.sp, color = muted())
            Text("Node.js: ${if (Setup.nodeReady) "ready" else "not installed"}", fontSize = 12.sp, color = muted())
            Text("OpenCode: ${if (Setup.opencodeReady) "ready" else "not installed"}", fontSize = 12.sp, color = muted())
            Text(
                "Project: ${AcpChat.project ?: "none open"}",
                fontSize = 12.sp,
                color = muted(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Text(
            "First install always opens Setup. After OpenCode is ready, Chat opens automatically.",
            color = muted(),
            fontSize = 11.sp,
        )
    }
}
