package com.shubh.cliagents

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A square preview like in the Claude app: the picture itself, or the file's name and type. */
@Composable
internal fun AttachmentCard(name: String, file: File?, onRemove: (() -> Unit)? = null) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val isImage = Attachments.isImageName(name)
    val bitmap by produceState<ImageBitmap?>(null, file) {
        value = if (file == null || !isImage) null else withContext(Dispatchers.IO) { thumbnail(file) }
    }
    Box(Modifier.size(92.dp).clip(shape).background(cs.surface).border(1.dp, cs.outlineVariant, shape)) {
        val picture = bitmap
        if (picture != null) {
            Image(picture, name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.SpaceBetween) {
                androidx.compose.material3.Text(name, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                androidx.compose.material3.Text(
                    name.substringAfterLast('.', "file").uppercase().take(6),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary,
                )
            }
        }
        if (onRemove != null) {
            Box(Modifier.align(Alignment.TopEnd).padding(3.dp).clip(RoundedCornerShape(12.dp)).background(cs.surfaceVariant)) {
                IconAction(Ic.Close, "Remove", cs.onSurface, size = 24.dp, onClick = onRemove)
            }
        }
    }
}

private fun thumbnail(file: File): ImageBitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 320) sample *= 2
    BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
} catch (e: Exception) {
    null
}

/** A long message is shown as a small file card. A tap opens it, a tap on the header closes it again. */
@Composable
internal fun Collapsible(text: String, streaming: Boolean, content: @Composable () -> Unit) {
    val lines = text.count { it == '\n' } + 1
    if (streaming || (text.length <= 900 && lines <= 18)) {
        content()
        return
    }
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    var open by rememberSaveable(AcpChat.chatId) { mutableStateOf(false) }
    val title = text.lineSequence().map { it.trim().trimStart('#', '*', '-', ' ') }.firstOrNull { it.isNotEmpty() }.orEmpty()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(shape).background(cs.surface)
                .border(1.dp, cs.outlineVariant, shape).clickable { open = !open }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Ico(Ic.File, cs.primary, 24.dp)
            Column(Modifier.weight(1f)) {
                androidx.compose.material3.Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (open) "Tap to minimise" else "Long message, tap to open", fontSize = 12.sp, color = muted())
            }
            Ico(if (open) Ic.ArrowUp else Ic.ArrowDown, muted(), 20.dp)
        }
        if (open) {
            Box(Modifier.clickable { open = false }) { content() }
        }
    }
}
