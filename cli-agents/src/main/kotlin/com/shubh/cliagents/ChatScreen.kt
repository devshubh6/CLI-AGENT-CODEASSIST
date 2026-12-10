package com.shubh.cliagents

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The Chat tab: pick the agent, read the conversation, answer permission prompts, type a message. */
@Composable
internal fun ChatScreen(projectPath: String?, activeFile: String?, onOpenSetup: () -> Unit, modifier: Modifier) {
    // Which panel replaces the conversation: "" (none), history, tokens, photos, files, models.
    var pane by remember { mutableStateOf("") }
    // Permission must stay visible above the input; do not let it get scrolled away.
    val hasPermission = AcpChat.permission != null
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val paneModifier = Modifier.weight(1f).fillMaxWidth()
        AgentBar(
            projectPath = projectPath,
            historyOpen = pane == "history",
            tokensOpen = pane == "tokens",
            onToggleHistory = { pane = if (pane == "history") "" else "history" },
            onToggleTokens = { pane = if (pane == "tokens") "" else "tokens" },
        )
        when (pane) {
            "history" -> HistoryPane(onDone = { pane = "" }, modifier = paneModifier)
            "tokens" -> TokensPane(onClose = { pane = "" }, modifier = paneModifier)
            "photos" -> PhotoPickerPane(onClose = { pane = "" }, modifier = paneModifier)
            "files" -> FilePickerPane(onClose = { pane = "" }, modifier = paneModifier)
            "models" -> ModelsPane(onClose = { pane = "" }, modifier = paneModifier)
            else -> {
                MessagesPane(onOpenSetup, paneModifier)
                if (!hasPermission) Suggestions(projectPath, activeFile)
            }
        }
        // Sticky permission card: always above the input, scrollable if the detail is long.
        PermissionCard()
        if (pane == "") InputBar(onPick = { pane = it })
    }
}

// ---- Agent bar ----------------------------------------------------------------------------------------

@Composable
private fun AgentBar(
    projectPath: String?,
    historyOpen: Boolean,
    tokensOpen: Boolean,
    onToggleHistory: () -> Unit,
    onToggleTokens: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    // The OpenCode start/restart chip is gone: the agent starts by itself, and the refresh icon in the header restarts it.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Ico(Ic.Folder, muted(), 15.dp)
        Spacer(Modifier.size(4.dp))
        Text(
            text = projectLabel(projectPath),
            fontSize = 12.sp,
            color = muted(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconAction(Ic.Add, "New chat", cs.primary, size = 36.dp) { AcpChat.newChat() }
        IconAction(
            icon = Ic.Chart,
            description = if (tokensOpen) "Back to chat" else "Token usage",
            tint = if (tokensOpen) cs.primary else muted(),
            size = 36.dp,
            onClick = onToggleTokens,
        )
        IconAction(
            icon = Ic.History,
            description = if (historyOpen) "Back to chat" else "Chat history",
            tint = if (historyOpen) cs.primary else muted(),
            size = 36.dp,
            onClick = onToggleHistory,
        )
        IconAction(Ic.Copy, "Copy whole chat", muted(), size = 36.dp, enabled = AcpChat.messages.isNotEmpty()) {
            clipboard.setText(AnnotatedString(AcpChat.transcript()))
        }
        IconAction(Ic.Stop, "Stop agent", ErrRed, size = 36.dp, enabled = AcpChat.active) { AcpChat.stop() }
    }
}

private fun projectLabel(path: String?): String =
    if (path == null) "No project open" else path.trimEnd('/').substringAfterLast('/')

// ---- Conversation ---------------------------------------------------------------------------------

@Composable
private fun MessagesPane(onOpenSetup: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val snapshot = AcpChat.messages.toList()

    // Follow the newest text, unless the user scrolled up to read something.
    var stick by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val showJump by remember { derivedStateOf { listState.canScrollForward && !stick } }
    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress) stick = !listState.canScrollForward
    }
    val lastLength = snapshot.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(snapshot.size, lastLength) {
        // The last item is a 1 dp spacer, so scrolling to it shows the very bottom.
        if (stick && snapshot.isNotEmpty()) listState.scrollToItem(snapshot.size)
    }

    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .border(1.dp, cs.outlineVariant, shape),
    ) {
        if (snapshot.isEmpty()) {
            EmptyState(onOpenSetup, Modifier.fillMaxSize())
        } else {
            SelectionContainer {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(snapshot, key = { index, _ -> index }) { _, m -> MessageItem(m) }
                    item(key = "end") { Spacer(Modifier.height(1.dp)) }
                }
            }
            // Jump-to-bottom button: only while the user has scrolled away from the newest text.
            if (showJump) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(cs.primaryContainer)
                        .border(1.dp, cs.outlineVariant, CircleShape)
                        .clickable {
                            stick = true
                            scope.launch { listState.animateScrollToItem(snapshot.size) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Ico(Ic.ArrowDown, cs.onPrimaryContainer, 22.dp)
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onOpenSetup: () -> Unit, modifier: Modifier) {
    val noAgent = !Setup.opencodeReady
    Column(
        modifier = modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(imageVector = Ic.Logo, contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text("Chat with a CLI agent", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (noAgent) {
                "OpenCode is not installed yet. Install it in Setup."
            } else {
                "OpenCode starts by itself when the panel opens. If it does not, tap the refresh icon at the top."
            },
            color = muted(),
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
        if (noAgent) {
            Spacer(Modifier.height(12.dp))
            ActionButton("Open Setup", Ic.Build, onClick = onOpenSetup)
        }
    }
}

@Composable
private fun MessageItem(m: ChatMessage) {
    when (m.role) {
        "user" -> UserBubble(m.text)
        "agent" -> AgentBubble(m.text)
        "thought" -> ThoughtRow(m.text)
        "tool" -> ToolChip(m.text)
        else -> SystemNote(m.text)
    }
}

@Composable
private fun UserBubble(text: String) {
    val cs = MaterialTheme.colorScheme
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp))
                .background(cs.primaryContainer)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(text, color = cs.onPrimaryContainer, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun AgentBubble(text: String) {
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp))
            .background(cs.surfaceVariant.copy(alpha = 0.6f))
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico(Ic.Sparkle, cs.primary, 14.dp)
            Spacer(Modifier.size(6.dp))
            Text(
                AcpChat.agentName.ifEmpty { "Agent" },
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = cs.primary,
                modifier = Modifier.weight(1f),
            )
            IconAction(Ic.Copy, "Copy message", muted(), size = 30.dp) {
                clipboard.setText(AnnotatedString(text))
            }
        }
        Column(modifier = Modifier.padding(end = 8.dp)) {
            RichText(text, cs.onSurface)
        }
    }
}

/** Plain text with ``` code blocks ``` shown in their own boxes. */
@Composable
private fun RichText(text: String, color: Color) {
    val parts = remember(text) { splitFences(text) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        parts.forEach { (isCode, body) ->
            if (isCode) {
                CodeBlock(body)
            } else if (body.isNotBlank()) {
                Text(renderMarkdown(body), color = color, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
    }
}

private val headingRe = Regex("^(#{1,6})\\s+(.*)$")
private val bulletRe = Regex("^(\\s*)[-*+]\\s+(.*)$")

/** Small markdown renderer for chat: headings, bullets, **bold**, *italic* and `code`. No markers are shown. */
private fun renderMarkdown(src: String): AnnotatedString = buildAnnotatedString {
    val lines = src.trim('\n').split("\n")
    lines.forEachIndexed { idx, raw ->
        var line = raw
        var level = 0
        val h = headingRe.find(line)
        if (h != null) {
            level = h.groupValues[1].length
            line = h.groupValues[2]
        } else {
            val b = bulletRe.find(line)
            if (b != null) line = "  ".repeat(b.groupValues[1].length / 2) + "\u2022  " + b.groupValues[2]
        }
        if (level > 0) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = (19 - level).coerceAtLeast(14).sp)) { appendInline(line) }
        } else {
            appendInline(line)
        }
        if (idx < lines.lastIndex) append("\n")
    }
}

private fun AnnotatedString.Builder.appendInline(s: String) {
    var i = 0
    while (i < s.length) {
        if (s.startsWith("**", i)) {
            val e = s.indexOf("**", i + 2)
            if (e > i + 2) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { appendInline(s.substring(i + 2, e)) }
                i = e + 2
                continue
            }
        } else if (s[i] == '`') {
            val e = s.indexOf('`', i + 1)
            if (e > i + 1) {
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x33808080))) {
                    append(s.substring(i + 1, e))
                }
                i = e + 1
                continue
            }
        } else if (s[i] == '*' && i + 1 < s.length && s[i + 1] != ' ' && s[i + 1] != '*') {
            val e = s.indexOf('*', i + 1)
            if (e > i + 1 && s[e - 1] != ' ') {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { appendInline(s.substring(i + 1, e)) }
                i = e + 1
                continue
            }
        }
        append(s[i])
        i++
    }
}

private fun splitFences(text: String): List<Pair<Boolean, String>> {
    val out = ArrayList<Pair<Boolean, String>>()
    text.split("```").forEachIndexed { i, chunk ->
        if (i % 2 == 0) {
            if (chunk.isNotEmpty()) out.add(false to chunk)
        } else {
            // The first line of a fence is usually the language name (kotlin, bash, ...): drop it.
            val nl = chunk.indexOf('\n')
            val firstLine = if (nl >= 0) chunk.substring(0, nl).trim() else ""
            val isTag = nl in 0..20 && firstLine.all { it.isLetterOrDigit() || it == '+' || it == '-' || it == '#' }
            out.add(true to (if (isTag) chunk.substring(nl + 1) else chunk).trimEnd())
        }
    }
    return out
}

@Composable
private fun CodeBlock(code: String) {
    val clipboard = LocalClipboardManager.current
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF1E1E1E)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("code", fontSize = 10.sp, color = Color(0xFF9E9E9E), modifier = Modifier.weight(1f))
            IconAction(Ic.Copy, "Copy code", Color(0xFFD4D4D4), size = 28.dp) {
                clipboard.setText(AnnotatedString(code))
            }
        }
        Text(
            text = code,
            color = Color(0xFFD4D4D4),
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
        )
    }
}

/** The agent's "thinking" is long and rarely needed: one line, tap to open. */
@Composable
private fun ThoughtRow(text: String) {
    var open by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { open = !open }
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Ico(Ic.Bulb, muted(), 14.dp)
            Text(
                text = if (open) "Thinking" else thoughtTitle(text),
                fontSize = 12.sp,
                color = muted(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Ico(if (open) Ic.ArrowUp else Ic.ArrowDown, muted(), 16.dp)
        }
        if (open) {
            Text(
                text,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = muted(),
                modifier = Modifier.padding(start = 20.dp, top = 4.dp),
            )
        }
    }
}

private fun thoughtTitle(text: String): String {
    val first = text.lineSequence().map { it.trim().trim('*').trim() }.firstOrNull { it.isNotEmpty() }
    return (first ?: "Thinking").take(80)
}

@Composable
private fun ToolChip(text: String) {
    val cs = MaterialTheme.colorScheme
    val hasStatus = text.contains(" [") && text.endsWith("]")
    val title = if (hasStatus) text.substringBeforeLast(" [") else text
    val status = if (hasStatus) text.substringAfterLast(" [").removeSuffix("]") else ""
    val (icon, tint) = when (status) {
        "completed" -> Ic.Check to OkGreen
        "failed" -> Ic.Error to ErrRed
        else -> Ic.Hourglass to WarnOrange
    }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cs.surfaceVariant.copy(alpha = 0.3f))
            .border(1.dp, cs.outlineVariant, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Ico(Ic.Build, muted(), 16.dp)
        Text(
            title,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            lineHeight = 16.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Ico(icon, tint, 16.dp)
    }
}

@Composable
private fun SystemNote(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        color = muted(),
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
    )
}

// ---- Under the conversation ---------------------------------------------------------------------

/** Quick starters, shown until the user has sent a first message. */
@Composable
private fun Suggestions(projectPath: String?, activeFile: String?) {
    if (!AcpChat.ready || AcpChat.busy || AcpChat.messages.any { it.role == "user" }) return
    val cs = MaterialTheme.colorScheme
    val ideas = ArrayList<Pair<String, String>>()
    val rel = relativeToProject(projectPath, activeFile)
    if (rel != null) ideas.add("Explain ${rel.substringAfterLast('/')}" to "Explain the file $rel in this project.")
    ideas.add("Explain this project" to "Explain this project.")
    ideas.add("Find bugs" to "Look for bugs in this project and list what you find.")
    ideas.add("Write a README" to "Write a README for this project.")
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ideas.forEach { (label, prompt) ->
            val shape = RoundedCornerShape(20.dp)
            Row(
                modifier = Modifier
                    .clip(shape)
                    .border(1.dp, cs.outlineVariant, shape)
                    .clickable { AcpChat.send(prompt) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Ico(Ic.Sparkle, cs.primary, 14.dp)
                Text(label, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

/** The path of [file] inside the project, or null when it is not in the project. */
private fun relativeToProject(projectPath: String?, file: String?): String? {
    if (file.isNullOrEmpty() || projectPath == null) return null
    val base = projectPath.trimEnd('/') + "/"
    return if (file.startsWith(base)) file.removePrefix(base) else null
}

@Composable
private fun PermissionCard() {
    val p = AcpChat.permission ?: return
    // Keep the prompt visible and scrollable so long command details never push Allow/Deny off-screen.
    SoftCard(borderColor = WarnOrange, modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ico(Ic.Lock, WarnOrange, 18.dp)
                Text("Permission needed", fontWeight = FontWeight.SemiBold, color = WarnOrange, fontSize = 14.sp)
            }
            Text(p.title, fontSize = 13.sp)
            if (p.detail.isNotEmpty()) {
                Text(
                    text = p.detail,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 15.sp,
                    color = Color(0xFFD4D4D4),
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1E1E1E))
                        .padding(8.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                p.options.forEach { o ->
                    val allow = o.kind.startsWith("allow")
                    ActionButton(
                        label = o.name.ifEmpty { o.optionId },
                        icon = if (allow) Ic.Check else Ic.Close,
                        primary = allow,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { AcpChat.answerPermission(o.optionId) },
                    )
                }
                ActionButton(
                    label = "Deny",
                    icon = Ic.Close,
                    primary = false,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { AcpChat.answerPermission(null) },
                )
            }
        }
    }
}

@Composable
private fun InputBar(onPick: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var text by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val context = LocalContext.current

    var seconds by remember { mutableStateOf(0) }
    LaunchedEffect(AcpChat.busy) {
        seconds = 0
        while (AcpChat.busy) {
            delay(1000)
            seconds++
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (AcpChat.busy) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LinearProgressIndicator(modifier = Modifier.weight(1f))
                Text("Working ${clock(seconds)}", fontSize = 11.sp, color = muted())
            }
        }
        // Files and photos waiting to be sent with the next message.
        if (Attachments.items.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Attachments.items.toList().forEach { a ->
                    val shape = RoundedCornerShape(16.dp)
                    Row(
                        modifier = Modifier
                            .clip(shape)
                            .background(cs.primaryContainer)
                            .padding(start = 10.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Ico(if (a.isImage) Ic.Image else Ic.File, cs.onPrimaryContainer, 14.dp)
                        Spacer(Modifier.size(6.dp))
                        Text(a.name, fontSize = 12.sp, color = cs.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp))
                        IconAction(Ic.Close, "Remove", cs.onPrimaryContainer, size = 28.dp) { Attachments.remove(a) }
                    }
                }
            }
        }
        // The "+" menu: photo, file, model.
        if (menu) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MenuChip("Photo", Ic.Image) {
                    menu = false
                    // Android's own gallery first; the plugin's own browser only if that cannot open.
                    if (!SystemPicker.pick(context, "image/*")) onPick("photos")
                }
                MenuChip("File", Ic.File) {
                    menu = false
                    if (!SystemPicker.pick(context, "*/*")) onPick("files")
                }
                MenuChip("Model", Ic.Sparkle) {
                    menu = false
                    onPick("models")
                }
            }
        }
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconAction(
                icon = if (menu) Ic.Close else Ic.Add,
                description = "Attach photo, file or pick model",
                tint = cs.primary,
                modifier = Modifier.padding(bottom = 6.dp),
                size = 40.dp,
                onClick = { menu = !menu },
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.weight(1f),
                enabled = AcpChat.ready,
                placeholder = { Text(if (AcpChat.ready) "Message the agent" else "Starting the agent ...") },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
            )
            if (AcpChat.busy) {
                CircleButton(Ic.Stop, "Stop reply", ErrRed, enabled = true) { AcpChat.cancel() }
            } else {
                val canSend = AcpChat.ready && (text.isNotBlank() || Attachments.items.isNotEmpty())
                CircleButton(Ic.Send, "Send", cs.primary, enabled = canSend) {
                    val files = Attachments.items.toList()
                    AcpChat.send(text, files)
                    Attachments.clear()
                    text = ""
                    menu = false
                }
            }
        }
    }
}

@Composable
private fun MenuChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .border(1.dp, cs.outlineVariant, shape)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Ico(icon, cs.primary, 18.dp)
        Text(label, fontSize = 13.sp)
    }
}

@Composable
private fun CircleButton(icon: ImageVector, description: String, color: Color, enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (enabled) color else muted().copy(alpha = 0.25f)),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}
