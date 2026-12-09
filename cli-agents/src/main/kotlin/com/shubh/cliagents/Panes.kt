package com.shubh.cliagents

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val SDCARD = "/storage/emulated/0"

@Composable
private fun PaneHeader(title: String, icon: ImageVector, onClose: () -> Unit, extra: @Composable () -> Unit = {}) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Ico(icon, cs.primary, 20.dp)
        Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
        extra()
        IconAction(Ic.Close, "Close", muted(), size = 36.dp, onClick = onClose)
    }
}

@Composable
private fun PaneBox(modifier: Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(10.dp),
    ) { content() }
}

// ---- Photos (gallery) ---------------------------------------------------------------------------------

/**
 * A plugin has no Activity to launch the system gallery from, so this is a small gallery of its own. It reads the
 * usual photo folders of the phone. If CodeAssist has no storage permission it says so.
 */
@Composable
internal fun PhotoPickerPane(onClose: () -> Unit, modifier: Modifier) {
    var photos by remember { mutableStateOf<List<File>?>(null) }
    LaunchedEffect(Unit) { photos = withContext(Dispatchers.IO) { findPhotos() } }

    PaneBox(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PaneHeader("Choose a photo", Ic.Image, onClose)
            val list = photos
            when {
                list == null -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                list.isEmpty() -> Text(
                    "No photos found in DCIM, Pictures, Screenshots or Download. If you have photos there, give CodeAssist " +
                        "\"All files access\" (Android Settings, Apps, CodeAssist, Permissions).",
                    color = muted(),
                    fontSize = 12.sp,
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(list, key = { it.path }) { f ->
                        Thumb(f) {
                            Attachments.add(f)
                            onClose()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Thumb(file: File, onClick: () -> Unit) {
    val bmp by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { decodeThumb(file) }
    }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { onClick() },
    ) {
        val b = bmp
        if (b != null) {
            Image(bitmap = b, contentDescription = file.name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

private fun decodeThumb(file: File): ImageBitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    var sample = 1
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    while (longest / sample > 300) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
} catch (_: Throwable) {
    null
}

private fun findPhotos(): List<File> {
    val root = File(SDCARD)
    val folders = listOf("DCIM/Camera", "DCIM/Screenshots", "Pictures", "Pictures/Screenshots", "Screenshots", "Download", "DCIM")
    val seen = HashSet<String>()
    val out = ArrayList<File>()
    for (f in folders) scanImages(File(root, f), 2, out, seen)
    return out.sortedByDescending { it.lastModified() }.take(300)
}

private fun scanImages(dir: File, depth: Int, out: MutableList<File>, seen: MutableSet<String>) {
    val children = dir.listFiles() ?: return
    for (c in children) {
        if (c.isDirectory) {
            if (depth > 0 && !c.name.startsWith(".")) scanImages(c, depth - 1, out, seen)
        } else if (Attachments.isImageName(c.name) && seen.add(c.path)) {
            out.add(c)
        }
    }
}

// ---- Any file -------------------------------------------------------------------------------------------

@Composable
internal fun FilePickerPane(onClose: () -> Unit, modifier: Modifier) {
    var dir by remember { mutableStateOf(File(SDCARD)) }
    val entries = remember(dir) {
        dir.listFiles()?.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
    }
    PaneBox(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PaneHeader("Choose a file", Ic.File, onClose)
            Text(
                dir.path.removePrefix(SDCARD).ifEmpty { "/" },
                fontSize = 11.sp,
                color = muted(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entries == null) {
                Text(
                    "Cannot read this folder. CodeAssist may need \"All files access\" (Android Settings, Apps, CodeAssist, Permissions).",
                    color = muted(),
                    fontSize = 12.sp,
                )
            }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                if (dir.path != SDCARD) {
                    item(key = "..") {
                        FileRow(Ic.Folder, "..", "") { dir.parentFile?.let { dir = it } }
                    }
                }
                items(entries ?: emptyList(), key = { it.path }) { f ->
                    if (f.isDirectory) {
                        FileRow(Ic.Folder, f.name, "") { dir = f }
                    } else {
                        FileRow(if (Attachments.isImageName(f.name)) Ic.Image else Ic.File, f.name, sizeLabel(f.length())) {
                            Attachments.add(f)
                            onClose()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileRow(icon: ImageVector, name: String, info: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Ico(icon, MaterialTheme.colorScheme.primary, 20.dp)
        Text(name, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (info.isNotEmpty()) Text(info, fontSize = 11.sp, color = muted())
    }
}

private fun sizeLabel(bytes: Long): String = when {
    bytes >= 1_000_000L -> "%.1f MB".format(bytes / 1_000_000.0)
    bytes >= 1_000L -> "${bytes / 1_000L} KB"
    else -> "$bytes B"
}

// ---- Models ---------------------------------------------------------------------------------------------

@Composable
internal fun ModelsPane(onClose: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    var current by remember { mutableStateOf(AgentConfig.currentModel()) }
    var showAll by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { Models.load() }

    PaneBox(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PaneHeader("Model", Ic.Sparkle, onClose) {
                TextAction(if (showAll) "Free only" else "Show all", Ic.Info) { showAll = !showAll }
                IconAction(Ic.Refresh, "Reload list", muted(), size = 36.dp, enabled = !Models.loading) { Models.load(force = true) }
            }
            Text(
                "Now: ${current ?: "OpenCode default"}. Picking a model restarts the agent (your chat stays).",
                fontSize = 11.sp,
                color = muted(),
            )
            if (Models.loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            val shown = Models.list.filter { showAll || it.free }.sortedWith(compareBy({ !it.free }, { it.id }))
            if (!Models.loading && shown.isEmpty()) {
                Text(
                    if (Models.list.isEmpty()) {
                        "Could not read the model list from OpenCode.\n" + Models.raw
                    } else {
                        "No free model found. Tap \"Show all\"."
                    },
                    fontSize = 12.sp,
                    color = muted(),
                )
            }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(shown, key = { it.id }) { m ->
                    val selected = m.id == current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) cs.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable {
                                AgentConfig.setModel(m.id)
                                current = m.id
                                if (AcpChat.active && AcpChat.agentName == "OpenCode") {
                                    AcpChat.start("OpenCode", "opencode acp", AcpChat.project)
                                }
                                onClose()
                            }
                            .padding(horizontal = 8.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                m.id + if (m.context > 0) "  ·  ${m.context / 1000}K context" else "",
                                fontSize = 11.sp,
                                color = muted(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (m.free) Text("FREE", fontSize = 10.sp, color = OkGreen, fontWeight = FontWeight.Bold)
                        if (selected) Ico(Ic.Check, cs.primary, 18.dp)
                    }
                }
            }
        }
    }
}

// ---- Tokens ---------------------------------------------------------------------------------------------

/**
 * Shows what `opencode stats` prints (token use and cost, per model and per tool) and the limits of the model in use.
 * The stats come from OpenCode's own database inside Ubuntu, so they cover every chat you had with OpenCode here.
 */
@Composable
internal fun TokensPane(onClose: () -> Unit, modifier: Modifier) {
    val clipboard = LocalClipboardManager.current
    var days by remember { mutableStateOf(0) }
    var text by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { Models.load() }
    LaunchedEffect(days, reload) {
        text = null
        val flag = if (days > 0) "--days $days " else ""
        text = withContext(Dispatchers.IO) { Cli.run("opencode stats ${flag}--models --tools", 60) }
    }

    val model = Models.find(AgentConfig.currentModel())

    PaneBox(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PaneHeader("Tokens", Ic.Chart, onClose) {
                IconAction(Ic.Copy, "Copy", muted(), size = 36.dp, enabled = text != null) {
                    clipboard.setText(AnnotatedString(text.orEmpty()))
                }
                IconAction(Ic.Refresh, "Reload", muted(), size = 36.dp, enabled = text != null) { reload++ }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(0 to "All time", 30 to "30 days", 7 to "7 days", 1 to "Today").forEach { (d, label) ->
                    val sel = d == days
                    val shape = RoundedCornerShape(16.dp)
                    Text(
                        label,
                        fontSize = 12.sp,
                        color = if (sel) MaterialTheme.colorScheme.onPrimaryContainer else muted(),
                        modifier = Modifier
                            .clip(shape)
                            .background(if (sel) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                            .clickable { days = d }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            SoftCard {
                Text("Model in use", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(AgentConfig.currentModel() ?: "OpenCode default", fontSize = 12.sp, color = muted())
                if (model != null && model.context > 0) {
                    Text(
                        "Context window: ${"%,d".format(model.context)} tokens" +
                            if (model.output > 0) "  ·  max reply: ${"%,d".format(model.output)} tokens" else "",
                        fontSize = 12.sp,
                        color = muted(),
                    )
                }
            }
            val t = text
            if (t == null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                SelectionContainer {
                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        Text(
                            t.ifBlank { "OpenCode printed nothing. Chat with it first, then reload." },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}
