package com.shubh.cliagents

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import kotlin.math.roundToInt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Bottom bar like the Claude app. [selected]: 0 Chat, 1 Agents, 2 Settings. */
@Composable
internal fun NavBar(backdrop: com.kyant.backdrop.Backdrop, selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(32.dp)
    val items = listOf("Chat" to Ic.Chat, "Agents" to Ic.Sparkle, "Settings" to Ic.Settings)
    val current by androidx.compose.runtime.rememberUpdatedState(selected)
    val select by androidx.compose.runtime.rememberUpdatedState(onSelect)
    // Where the finger holds the lens while swiping; null when it rests on the selected tab.
    var drag by remember { androidx.compose.runtime.mutableStateOf<Float?>(null) }
    var tabPx by remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    val x by animateFloatAsState(drag ?: (selected * tabPx))
    val scale by animateFloatAsState(if (drag != null) 1.1f else 1f)
    val shown = if (drag != null) (x / tabPx).roundToInt() else selected
    Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).liquidGlass(backdrop, shape).padding(4.dp)
            .onSizeChanged { tabPx = it.width / 3f }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = current * tabPx },
                    onDragEnd = {
                        val target = drag?.let { (it / tabPx).roundToInt() }
                        drag = null
                        if (target != null && target != current) select(target)
                    },
                    onDragCancel = { drag = null },
                ) { change, amount ->
                    change.consume()
                    drag = ((drag ?: 0f) + amount).coerceIn(0f, 2 * tabPx)
                }
            },
    ) {
        Box(Modifier.matchParentSize()) {
            Box(
                Modifier.offset { IntOffset(x.roundToInt(), 0) }.fillMaxWidth(1f / 3f).fillMaxHeight()
                    .graphicsLayer { scaleX = scale; scaleY = scale }
                    .clip(shape).background(cs.surface.copy(alpha = 0.6f))
                    .border(1.dp, Color.White.copy(alpha = 0.8f), shape),
            )
        }
        Row(Modifier.fillMaxWidth()) {
            items.forEachIndexed { i, (label, icon) ->
                val on = i == shown
                // Only the tab under the lens shows its name, stands a little raised and is sharp.
                // The tab the lens reaches rises and sharpens gradually, the one it leaves settles back.
                val lift by animateFloatAsState(if (on) 1f else 0f, androidx.compose.animation.core.tween(320))
                Column(
                    modifier = Modifier.weight(1f)
                        .clickable(interactionSource = null, indication = null) { onSelect(i) }
                        .padding(vertical = 6.dp)
                        .graphicsLayer {
                            translationY = (6f - 8f * lift).dp.toPx()
                            scaleX = 0.95f + 0.13f * lift
                            scaleY = scaleX
                        }
                        .blur((1f - lift).dp)
                        .alpha(0.65f + 0.35f * lift),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Ico(icon, if (on) cs.primary else cs.onSurface, 22.dp)
                    Box(Modifier.alpha(lift)) {
                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Chat history as a side menu over the page. A tap outside closes it. */
@Composable
internal fun HistoryDrawer(open: Boolean, onClose: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable { onClose() })
        }
        AnimatedVisibility(
            open,
            enter = slideInHorizontally { -it },
            exit = slideOutHorizontally { -it },
        ) {
            Column(
                modifier = Modifier.fillMaxHeight().fillMaxWidth(0.84f)
                    .glass(RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp))
                    .pointerInput(Unit) { detectTapGestures { } }
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Chats", fontSize = 22.sp, fontFamily = ClaudeSerif, fontWeight = FontWeight.Medium)
                ActionButton("New chat", Ic.Add, modifier = Modifier.fillMaxWidth()) {
                    AcpChat.newChat()
                    onClose()
                }
                HistoryPane(onDone = onClose, modifier = Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

/** A round badge with the agent's first letter; every agent keeps its own colour. */
@Composable
internal fun AgentAvatar(name: String) {
    val colors = listOf(0xFFC2603F, 0xFF3F7CC2, 0xFF4E8F5B, 0xFF8A62B8, 0xFFB5812B, 0xFF2E8C8C, 0xFFB85475)
    val color = Color(colors[(name.hashCode() and 0x7fffffff) % colors.size])
    Box(Modifier.size(38.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Text(name.take(1), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

/** The team shown before a task starts: who is in it and what each one does. */
@Composable
internal fun TeamRoster() {
    Text("Your team", fontSize = 18.sp, fontFamily = ClaudeSerif, fontWeight = FontWeight.Medium)
    Swarm.roster().forEach { (name, job) ->
        SoftCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AgentAvatar(name)
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(job, fontSize = 12.sp, color = muted())
                }
            }
        }
    }
}
