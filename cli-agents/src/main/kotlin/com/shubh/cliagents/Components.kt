package com.shubh.cliagents

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

// ---- Colours that mean something (the rest comes from the IDE's own theme) ---------------------------

internal val OkGreen = Color(0xFF4CAF50)
internal val WarnOrange = Color(0xFFFF9800)
internal val ErrRed = Color(0xFFE57373)

private val TerminalBg = Color(0xFF1E1E1E)
private val TerminalFg = Color(0xFFD4D4D4)
private val TerminalHeader = Color(0xFF2D2D2D)

internal fun clock(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

/** Secondary text colour that follows the IDE theme. */
@Composable
internal fun muted(): Color = MaterialTheme.colorScheme.onSurfaceVariant

/** Copies text with the current (suspend based) clipboard API. */
internal class Copier(
    private val clipboard: androidx.compose.ui.platform.Clipboard,
    private val scope: kotlinx.coroutines.CoroutineScope,
) {
    fun copy(text: String) {
        scope.launch {
            clipboard.setClipEntry(androidx.compose.ui.platform.ClipEntry(android.content.ClipData.newPlainText("text", text)))
        }
    }
}

@Composable
internal fun rememberCopier(): Copier {
    val clipboard = LocalClipboard.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    return androidx.compose.runtime.remember(clipboard, scope) { Copier(clipboard, scope) }
}

// ---- Small building blocks ---------------------------------------------------------------------------

@Composable
internal fun Ico(icon: ImageVector, tint: Color, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = modifier.size(size))
}

/** A round icon-only button. */
@Composable
internal fun IconAction(
    icon: ImageVector,
    description: String,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(size)) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(size * 0.58f),
        )
    }
}

/** Button with an icon in front of the label. [primary] = filled, otherwise outlined. */
@Composable
internal fun ActionButton(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
    onClick: () -> Unit,
) {
    val content: @Composable RowScope.() -> Unit = {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, maxLines = 1, fontSize = 13.sp)
    }
    val padding = PaddingValues(horizontal = 16.dp, vertical = 9.dp)
    if (primary) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            shape = RoundedCornerShape(24.dp),
            contentPadding = padding,
            content = content,
        )
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            shape = RoundedCornerShape(24.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            contentPadding = padding,
            content = content,
        )
    }
}

/** A text link with a small icon, for low-key actions. */
@Composable
internal fun TextAction(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) {
    val tint = if (enabled) MaterialTheme.colorScheme.primary else muted().copy(alpha = 0.5f)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Ico(icon, tint, 16.dp)
        Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** A rounded card that follows the IDE theme. */
@Composable
internal fun SoftCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, borderColor, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

/** First tap arms the button, second tap (within 4 seconds) does it. Used for things that delete data. */
@Composable
internal fun ConfirmButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onConfirmed: () -> Unit,
) {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed) {
            delay(4000)
            armed = false
        }
    }
    ActionButton(
        label = if (armed) "Tap again to confirm" else label,
        icon = if (armed) Ic.Warning else icon,
        enabled = enabled,
        primary = false,
        onClick = {
            if (armed) {
                armed = false
                onConfirmed()
            } else {
                armed = true
            }
        },
    )
}

// ---- Terminal --------------------------------------------------------------------------------------

@Composable
internal fun TerminalPanel(modifier: Modifier, onClose: () -> Unit) {
    val clipboard = rememberCopier()
    val scroll = rememberScrollState()
    val lines = Runner.log.toList()

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) scroll.animateScrollTo(scroll.maxValue)
    }

    // Installs can take many minutes, so show how long this one has been running.
    var seconds by remember { mutableStateOf(0) }
    LaunchedEffect(Setup.busy) {
        seconds = 0
        while (Setup.busy) {
            delay(1000)
            seconds++
        }
    }

    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(TerminalBg)
            .border(1.dp, Color(0xFF444444), shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TerminalHeader)
                .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Ico(Ic.Terminal, TerminalFg, 16.dp)
            Text(
                text = if (Setup.busy) "Running  ${clock(seconds)}" else "Terminal",
                color = if (Setup.busy) WarnOrange else TerminalFg,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            if (Setup.cancellable) {
                TextAction("Cancel", Ic.Stop) { Setup.cancel() }
            }
            IconAction(Ic.Copy, "Copy log", TerminalFg) {
                clipboard.copy(Runner.log.joinToString("\n"))
            }
            IconAction(Ic.Delete, "Clear log", TerminalFg) { Runner.clearLog() }
            IconAction(Ic.Close, "Close terminal", TerminalFg, onClick = onClose)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(8.dp)
                .verticalScroll(scroll),
        ) {
            if (lines.isEmpty()) {
                Text(
                    "Logs appear here when you download or install something.",
                    color = Color(0xFF9E9E9E),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                )
            } else {
                lines.forEach { line ->
                    Text(
                        text = line,
                        color = terminalLineColor(line),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 15.sp,
                    )
                }
            }
        }
    }
}

private fun terminalLineColor(line: String): Color {
    val l = line.lowercase()
    return when {
        l.contains("error") || l.contains("failed") || l.contains("permission denied") -> ErrRed
        l.contains("warning") || l.contains("warn") -> WarnOrange
        l.startsWith("[setup]") && (l.contains("ready") || l.contains("installed") || l.contains("finished with code 0")) -> OkGreen
        l.startsWith("[setup]") -> Color(0xFF64B5F6)
        else -> TerminalFg
    }
}
