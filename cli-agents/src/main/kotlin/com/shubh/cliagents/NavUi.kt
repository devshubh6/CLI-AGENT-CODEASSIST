package com.shubh.cliagents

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
internal fun NavBar(selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(32.dp)
    val items = listOf("Chat" to Ic.Chat, "Agents" to Ic.Sparkle, "Settings" to Ic.Settings)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).glass(shape).padding(4.dp),
    ) {
        items.forEachIndexed { i, (label, icon) ->
            val on = i == selected
            Column(
                modifier = Modifier.weight(1f).clip(shape)
                    .background(if (on) cs.surfaceVariant else Color.Transparent)
                    .clickable { onSelect(i) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Ico(icon, if (on) cs.primary else cs.onSurface, 22.dp)
                Text(label, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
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
                    .background(cs.background)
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
