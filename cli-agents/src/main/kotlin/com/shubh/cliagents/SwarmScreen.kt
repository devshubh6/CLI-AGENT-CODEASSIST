package com.shubh.cliagents

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * The "Agents" page: the user types one goal, a team of agents (see [Swarm]) builds it, and every agent's state is
 * shown live. The work goes on when the page is closed; the summary also lands in the chat.
 */
@Composable
internal fun SwarmScreen(projectPath: String?, onBack: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    var goalText by remember { mutableStateOf("") }
    val idle = Swarm.phase == "idle"

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Top bar
        Row(
            modifier = Modifier.fillMaxWidth().height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconAction(Ic.Close, "Back to chat", cs.onSurface, size = 42.dp, onClick = onBack)
            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Agents", fontSize = 15.sp, fontWeight = FontWeight.Medium, fontFamily = ClaudeSerif)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    val dot = when {
                        Swarm.running -> WarnOrange
                        Swarm.phase == "done" -> OkGreen
                        Swarm.phase == "failed" -> ErrRed
                        else -> muted()
                    }
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(dot))
                    androidx.compose.material3.Text(
                        Swarm.phaseText(),
                        fontSize = 11.sp,
                        color = muted(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(modifier = Modifier.size(42.dp))
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (idle) {
                Intro()
            } else {
                GoalCard()
                if (Swarm.summary.isNotEmpty()) SummaryCard()
                PhaseRow()
                Swarm.agents.toList().forEach { AgentCard(it, now) }
                if (Swarm.buildVerdict.isNotEmpty()) BuildCard()
                LogCard()
            }
        }

        // Bottom: the goal box while idle, Stop while running, New task when finished.
        when {
            idle -> GoalComposer(goalText, { goalText = it }, projectPath) {
                Swarm.start(goalText, projectPath)
                goalText = ""
            }
            Swarm.running -> ActionButton("Stop all agents", Ic.Stop, modifier = Modifier.fillMaxWidth(), primary = false) { Swarm.stop() }
            else -> ActionButton("New task", Ic.Add, modifier = Modifier.fillMaxWidth()) { Swarm.reset() }
        }
    }
}


@Composable
private fun Intro() {
    SoftCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Agents running at once", fontSize = 13.sp, modifier = Modifier.weight(1f))
            IconAction(Ic.ArrowDown, "Fewer", muted(), size = 34.dp, enabled = Swarm.maxParallel > 1) {
                Swarm.maxParallel = (Swarm.maxParallel - 1).coerceAtLeast(1)
            }
            androidx.compose.material3.Text("${Swarm.maxParallel}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            IconAction(Ic.ArrowUp, "More", muted(), size = 34.dp, enabled = Swarm.maxParallel < 8) {
                Swarm.maxParallel = (Swarm.maxParallel + 1).coerceAtMost(8)
            }
        }
    }
}

@Composable
private fun GoalComposer(text: String, onText: (String) -> Unit, projectPath: String?, onStart: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val ready = Setup.opencodeReady && projectPath != null
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cs.surface)
            .border(1.dp, cs.outlineVariant, shape)
            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
    ) {
        TextField(
            value = text,
            onValueChange = onText,
            modifier = Modifier.fillMaxWidth(),
            textStyle = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
            placeholder = {
                Text(
                    when {
                        !Setup.opencodeReady -> "OpenCode is not installed (see Setup)"
                        projectPath == null -> "Open a project first"
                        else -> "What should the team build?"
                    },
                )
            },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                errorContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
            ),
            maxLines = 8,
        )
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.End) {
            ActionButton("Start team", Ic.Play, enabled = ready && text.isNotBlank(), onClick = onStart)
        }
    }
}

@Composable
private fun GoalCard() {
    var open by remember { mutableStateOf(false) }
    SoftCard(modifier = Modifier.clickable { open = !open }) {
        Text("Goal", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        androidx.compose.material3.Text(
            Swarm.goal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            maxLines = if (open) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PhaseRow() {
    val current = if (Swarm.phase == "stopped" || Swarm.phase == "failed") -1 else Swarm.stage
    val steps = listOf("Plan", "Foundation", "Features", "Review", "Verify", "Summary")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        steps.forEachIndexed { i, label ->
            val cs = MaterialTheme.colorScheme
            val active = i == current
            val passed = current > i
            val shape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(if (active) cs.primaryContainer else cs.surface)
                    .border(1.dp, if (active) cs.primary else cs.outlineVariant, shape)
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) cs.onPrimaryContainer else if (passed) cs.onSurface else muted(),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AgentCard(a: SwarmAgent, now: Long) {
    var open by remember { mutableStateOf(false) }
    val color = when (a.status) {
        "Working", "Starting" -> WarnOrange
        "Done" -> OkGreen
        "Failed" -> ErrRed
        else -> muted()
    }
    val end = if (a.endedAt > 0L) a.endedAt else now
    val seconds = if (a.startedAt > 0L) ((end - a.startedAt) / 1000L).toInt().coerceAtLeast(0) else 0
    SoftCard(modifier = Modifier.clickable { open = !open }, borderColor = if (a.status == "Working") WarnOrange else MaterialTheme.colorScheme.outlineVariant) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
            Column(modifier = Modifier.weight(1f)) {
                Text(a.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(a.blurb, fontSize = 11.sp, color = muted(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                androidx.compose.material3.Text(
                    I18n.tr(a.status) + if (a.runs > 1) " · " + I18n.trf("run {0}", a.runs) else "",
                    fontSize = 12.sp,
                    color = color,
                    fontWeight = FontWeight.Medium,
                )
                if (a.startedAt > 0L) androidx.compose.material3.Text(clock(seconds), fontSize = 11.sp, color = muted())
            }
        }
        if (a.activity.isNotEmpty()) {
            androidx.compose.material3.Text(
                a.activity,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = if (a.status == "Failed") ErrRed else muted(),
                maxLines = if (open) 8 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (open) {
            val tools = a.tools.toList().takeLast(12)
            tools.forEach { line ->
                androidx.compose.material3.Text(
                    "• $line",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (a.output.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                androidx.compose.material3.Text(a.output.takeLast(1500), fontSize = 12.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun SummaryCard() {
    val copier = rememberCopier()
    SoftCard(borderColor = OkGreen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Ico(Ic.Tick, OkGreen, 18.dp)
            Text("Summary (also in the chat)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            IconAction(Ic.Copy, "Copy summary", muted(), size = 32.dp) { copier.copy(Swarm.summary) }
        }
        Text(renderMarkdown(Swarm.summary), fontSize = 14.sp, lineHeight = 21.sp)
    }
}

@Composable
private fun BuildCard() {
    val v = Swarm.buildVerdict
    val (color, text) = when (v) {
        "SUCCESS" -> OkGreen to "Build successful"
        "FAILED" -> ErrRed to "Build failed"
        else -> WarnOrange to "Build result unknown (CodeAssist did not answer)"
    }
    SoftCard(borderColor = color) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Ico(if (v == "SUCCESS") Ic.Tick else Ic.Error, color, 18.dp)
            Text(text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = color)
        }
        if (v == "SUCCESS") {
            Text("A build only proves it compiles. Run the app on your phone to see that it works.", fontSize = 11.sp, color = muted())
        }
    }
}

@Composable
private fun LogCard() {
    val lines = Swarm.log.toList()
    if (lines.isEmpty()) return
    SoftCard {
        Text("Team log", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        lines.takeLast(12).forEach { androidx.compose.material3.Text(it, fontSize = 11.sp, color = muted(), lineHeight = 15.sp) }
    }
}
