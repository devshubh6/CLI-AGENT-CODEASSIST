package com.shubh.cliagents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The Setup tab: install the pieces one by one, safety switch, Gemini API key. */
@Composable
internal fun SetupScreen(modifier: Modifier, onOpenTerminal: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var ask by remember { mutableStateOf(AgentConfig.askBeforeActing()) }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PluginEnv.problem?.let { problem ->
            SoftCard(borderColor = ErrRed) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Ico(Ic.Warning, ErrRed, 18.dp)
                    Text(problem, fontSize = 13.sp, modifier = Modifier.weight(1f))
                }
            }
        }

        // What is happening right now
        if (Setup.busy) {
            SoftCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Ico(Ic.Hourglass, WarnOrange, 18.dp)
                    Text(
                        Setup.progress.ifEmpty { "Working ..." },
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                    )
                }
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        // Steps
        SoftCard {
            Text("Install", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            StepRow(
                number = 1,
                title = "Ubuntu",
                subtitle = "A small Linux system (about 30 MB)",
                done = Setup.rootfsReady,
                actionLabel = "Download",
                actionIcon = Ic.Download,
                enabled = !Setup.busy,
                showAction = !Setup.rootfsReady,
            ) {
                onOpenTerminal()
                Setup.installRootfs()
            }
            StepRow(
                number = 2,
                title = "Node.js",
                subtitle = "Official binary download (fast, no apt)",
                done = Setup.nodeReady,
                actionLabel = if (Setup.nodeReady) "Reinstall" else "Install",
                actionIcon = if (Setup.nodeReady) Ic.Refresh else Ic.Download,
                enabled = !Setup.busy && Setup.rootfsReady,
                showAction = true,
            ) {
                // Host-side download — terminal not required, but open it so progress is visible if user wants.
                onOpenTerminal()
                Setup.installNode()
            }
            StepRow(
                number = 3,
                title = "OpenCode",
                subtitle = "Open-source coding agent",
                done = Setup.opencodeReady,
                actionLabel = if (Setup.opencodeReady) "Reinstall" else "Install",
                actionIcon = if (Setup.opencodeReady) Ic.Refresh else Ic.Download,
                enabled = !Setup.busy && Setup.nodeReady,
                showAction = true,
            ) {
                onOpenTerminal()
                Setup.installOpenCode()
            }
        }

        // Gemini CLI was removed from the plugin: offer to clean up an old install.
        if (Setup.geminiLeftover) {
            SoftCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Ico(Ic.Info, cs.primary, 20.dp)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Old Gemini CLI install", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Gemini CLI is no longer part of this plugin. You can remove it to free space.",
                            color = muted(),
                            fontSize = 12.sp,
                        )
                    }
                }
                ConfirmButton("Remove Gemini CLI", Ic.Delete, enabled = !Setup.busy && Setup.nodeReady) {
                    onOpenTerminal()
                    Setup.uninstallGemini()
                }
            }
        }

        // Maintenance
        if (Setup.rootfsReady) {
            SoftCard {
                Text("Maintenance", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(
                    "Use these if an install keeps failing. Re-download and Delete remove everything installed in Ubuntu.",
                    fontSize = 12.sp,
                    color = muted(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionButton(
                        label = "Repair",
                        icon = Ic.Build,
                        primary = false,
                        enabled = !Setup.busy,
                    ) {
                        onOpenTerminal()
                        Setup.repairDpkg()
                    }
                    ActionButton(label = "Refresh", icon = Ic.Refresh, primary = false) { Setup.refresh() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConfirmButton("Re-download", Ic.Download, enabled = !Setup.busy) {
                        onOpenTerminal()
                        Setup.installRootfs()
                    }
                    ConfirmButton("Delete Ubuntu", Ic.Delete, enabled = !Setup.busy) {
                        onOpenTerminal()
                        Setup.deleteRootfs()
                    }
                }
            }
        }

        // Safety
        SoftCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Ico(Ic.Lock, cs.primary, 20.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Ask before acting", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "OpenCode asks before it edits files or runs commands. You answer with Allow or Deny in the chat. Applies the next time you start OpenCode.",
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

        Text(
            "When an install starts, the terminal opens by itself and shows the live log.",
            color = muted(),
            fontSize = 11.sp,
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun StepRow(
    number: Int,
    title: String,
    subtitle: String,
    done: Boolean,
    actionLabel: String,
    actionIcon: ImageVector,
    enabled: Boolean,
    showAction: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (done) {
            Ico(Ic.Check, OkGreen, 24.dp)
        } else {
            Row(modifier = Modifier.width(24.dp), horizontalArrangement = Arrangement.Center) {
                Text("$number", color = muted(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Text(subtitle, fontSize = 11.sp, color = muted())
        }
        if (showAction) {
            ActionButton(
                label = actionLabel,
                icon = actionIcon,
                primary = !done,
                enabled = enabled,
                modifier = Modifier.size(width = 112.dp, height = 40.dp),
                onClick = onClick,
            )
        }
    }
}
