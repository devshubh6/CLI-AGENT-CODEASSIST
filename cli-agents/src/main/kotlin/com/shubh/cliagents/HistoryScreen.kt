package com.shubh.cliagents

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * All saved chats of the open project, newest first. Tap one to bring it back; the bin deletes it
 * (tap twice, so a chat is not lost by accident).
 */
@Composable
internal fun HistoryPane(onDone: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    var chats by remember { mutableStateOf(AcpChat.chatList()) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico(Ic.History, cs.primary, 18.dp)
            Text(
                "Chat history",
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            Text("${chats.size} saved", fontSize = 12.sp, color = muted())
        }

        if (chats.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    "No saved chats yet.\nA chat is saved as soon as you send a message in it.",
                    color = muted(),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(chats, key = { it.id }) { chat ->
                    HistoryRow(
                        chat = chat,
                        isOpen = chat.id == AcpChat.chatId,
                        onOpen = {
                            AcpChat.openChat(chat.id)
                            onDone()
                        },
                        onDelete = {
                            AcpChat.deleteChat(chat.id)
                            chats = AcpChat.chatList()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(chat: ChatInfo, isOpen: Boolean, onOpen: () -> Unit, onDelete: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed) {
            delay(3000)
            armed = false
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isOpen) cs.primaryContainer.copy(alpha = 0.6f) else cs.surfaceVariant.copy(alpha = 0.35f))
            .border(1.dp, if (isOpen) cs.primary else cs.outlineVariant, shape)
            .clickable { onOpen() }
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                chat.title,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val agent = if (chat.agent.isNotEmpty()) " · ${chat.agent}" else ""
            Text(
                "${chat.count} messages · ${relativeTime(chat.updated)}$agent",
                fontSize = 11.sp,
                color = muted(),
            )
            if (isOpen) Text("Open now", fontSize = 11.sp, color = cs.primary, fontWeight = FontWeight.SemiBold)
        }
        IconAction(
            icon = if (armed) Ic.Check else Ic.Delete,
            description = if (armed) "Tap again to delete" else "Delete chat",
            tint = ErrRed,
            size = 40.dp,
        ) {
            if (armed) {
                armed = false
                onDelete()
            } else {
                armed = true
            }
        }
    }
}

private fun relativeTime(millis: Long): String {
    val minutes = (System.currentTimeMillis() - millis) / 60000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 60 * 24 -> "${minutes / 60} h ago"
        else -> "${minutes / (60 * 24)} d ago"
    }
}
