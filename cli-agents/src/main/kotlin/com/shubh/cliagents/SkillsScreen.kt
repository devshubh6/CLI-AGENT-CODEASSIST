package com.shubh.cliagents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Settings > Skills. The user pastes a link or a path (or picks a file), taps "Save & add", and the skills are downloaded
 * or copied by themselves. When it is done a green message says so (a red one says what went wrong).
 */
@Composable
internal fun SkillsCard(onRestart: () -> Unit) {
    val context = LocalContext.current
    var source by remember { mutableStateOf("") }
    var showList by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { Skills.refresh() }

    SoftCard {
        Text("Add skills", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text(
            "Paste a GitHub link, a link to a .zip or SKILL.md, or a file or folder path on your phone.",
            color = muted(),
            fontSize = 12.sp,
        )
        OutlinedTextField(
            value = source,
            onValueChange = { source = it },
            modifier = Modifier.fillMaxWidth(),
            enabled = !Skills.busy,
            placeholder = { Text("https://github.com/user/repo") },
            shape = RoundedCornerShape(14.dp),
            maxLines = 3,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            ActionButton(
                label = "Choose file",
                icon = Ic.File,
                primary = false,
                enabled = !Skills.busy,
                modifier = Modifier.weight(1f),
            ) {
                val opened = SystemPicker.pick(context, "*/*") { f -> source = f.absolutePath }
                if (!opened) Skills.report(false, "Could not open the file picker. Type the path instead.")
            }
            ActionButton(
                label = "Save & add",
                icon = Ic.Download,
                primary = true,
                enabled = !Skills.busy && source.isNotBlank(),
                modifier = Modifier.weight(1f),
            ) {
                Skills.add(source)
            }
        }

        if (Skills.busy) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ico(Ic.Hourglass, WarnOrange, 18.dp)
                Text(Skills.status.ifEmpty { "Working ..." }, fontSize = 13.sp, modifier = Modifier.weight(1f))
            }
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else if (Skills.resultText.isNotEmpty()) {
            val ok = Skills.resultOk
            SoftCard(borderColor = if (ok) OkGreen else ErrRed) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Ico(if (ok) Ic.Check else Ic.Warning, if (ok) OkGreen else ErrRed, 20.dp)
                    Text(Skills.resultText, fontSize = 13.sp, modifier = Modifier.weight(1f))
                }
                if (ok && AcpChat.active) {
                    ActionButton(
                        label = "Restart agent now",
                        icon = Ic.Refresh,
                        primary = false,
                        enabled = Setup.opencodeReady && !AcpChat.busy,
                    ) { onRestart() }
                }
            }
        }

        if (Skills.installed.isNotEmpty()) {
            TextAction(
                label = tr("Installed skills") + " (" + Skills.installed.size + ")",
                icon = Ic.Folder,
            ) { showList = !showList }
            if (showList) {
                Skills.installed.forEach { name ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Ico(Ic.Sparkle, MaterialTheme.colorScheme.primary, 16.dp)
                        Text(
                            name,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconAction(Ic.Delete, "Remove", muted(), size = 34.dp, enabled = !Skills.busy) {
                            Skills.remove(name)
                        }
                    }
                }
                ConfirmButton("Remove all skills", Ic.Delete, enabled = !Skills.busy) { Skills.removeAll() }
            }
        }
    }
}
