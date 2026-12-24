package com.shubh.cliagents

import androidx.compose.foundation.layout.ime
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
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

/**
 * The chat, drawn like the Claude phone app: a slim top bar, the conversation on the plain page (your messages in
 * soft bubbles, the agent's answers as serif text), and one big rounded composer at the bottom with a "+" button,
 * the Plan / Build switch and a round send button.
 */
@Composable
internal fun ChatScreen(
    projectPath: String?,
    activeFile: String?,
    onOpenSetup: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartAgent: () -> Unit,
    onOpenAgents: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier,
) {
    // Which panel replaces the conversation: "" (none), history, tokens, photos, files, models.
    var pane by remember { mutableStateOf("") }
    // Permission must stay visible above the input; do not let it get scrolled away.
    val hasPermission = AcpChat.permission != null
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val paneModifier = Modifier.weight(1f).fillMaxWidth()
        TopBar(
            projectPath = projectPath,
            pane = pane,
            onToggleHistory = onOpenHistory,
            onToggleTokens = { pane = if (pane == "tokens") "" else "tokens" },
            onNewChat = {
                pane = ""
                AcpChat.newChat()
            },
            onOpenSettings = onOpenSettings,
            onStartAgent = onStartAgent,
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
        if (pane == "") InputBar(onPick = { pane = it }, onOpenAgents = onOpenAgents)
    }
}

// ---- Top bar ------------------------------------------------------------------------------------------

@Composable
private fun TopBar(
    projectPath: String?,
    pane: String,
    onToggleHistory: () -> Unit,
    onToggleTokens: () -> Unit,
    onNewChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartAgent: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val state = AcpChat.agentState
    val dot = when {
        AcpChat.busy -> WarnOrange
        state.startsWith("Ready") -> OkGreen
        state.startsWith("Failed") || state.contains("exited") -> ErrRed
        AcpChat.active -> WarnOrange
        else -> muted()
    }
    val statusText = when {
        AcpChat.busy -> "Working"
        state.startsWith("Ready") -> "Ready"
        else -> state
    }
    val title = when (pane) {
        "history" -> tr("Chat history")
        "tokens" -> tr("Token usage")
        else -> chatTitle(projectPath)
    }
    Row(
        modifier = Modifier.fillMaxWidth().height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(
            icon = if (pane == "history") Ic.Close else Ic.Menu,
            description = if (pane == "history") "Back to chat" else "Chat history",
            tint = cs.onSurface,
            size = 42.dp,
            onClick = onToggleHistory,
        )
        Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.material3.Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(dot))
                Text(statusText, fontSize = 11.sp, color = muted(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!AcpChat.active && Setup.opencodeReady) {
            IconAction(Ic.Play, "Start agent", OkGreen, size = 38.dp, onClick = onStartAgent)
        }
        IconAction(
            icon = Ic.Chart,
            description = if (pane == "tokens") "Back to chat" else "Token usage",
            tint = if (pane == "tokens") cs.primary else muted(),
            size = 38.dp,
            onClick = onToggleTokens,
        )
        IconAction(Ic.Compose, "New chat", cs.onSurface, size = 38.dp, onClick = onNewChat)
    }
}

private fun projectLabel(path: String?): String =
    if (path == null) "No project open" else path.trimEnd('/').substringAfterLast('/')

/** The first thing the user wrote, like the Claude app names a chat; the project name while the chat is empty. */
private fun chatTitle(projectPath: String?): String {
    val first = AcpChat.messages.firstOrNull { it.role == "user" }
        ?.text?.lineSequence()?.map { it.trim() }?.firstOrNull { it.isNotEmpty() }
    return (first ?: projectLabel(projectPath)).take(48)
}

// ---- Conversation ---------------------------------------------------------------------------------

@Composable
private fun MessagesPane(onOpenSetup: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val snapshot = AcpChat.messages.toList()

    // Follow the newest text, unless the user scrolled up to read something.
    var stick by remember { mutableStateOf(true) }
    // While a chat is being opened the list is still measuring (message heights are only known when they are laid out), so
    // "am I at the bottom?" is not true yet: do not let it switch following off.
    var pinning by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val showJump by remember { derivedStateOf { listState.canScrollForward && !stick && !pinning } }
    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress && !pinning) stick = !listState.canScrollForward
    }
    // A chat was opened (or another one chosen from the history): go to its end, and keep going until the list has settled.
    LaunchedEffect(AcpChat.chatId, snapshot.isNotEmpty()) {
        if (!snapshot.isNotEmpty()) return@LaunchedEffect
        pinning = true
        stick = true
        var settled = 0
        var tries = 0
        while (tries < 40 && settled < 3) {
            val n = AcpChat.messages.size
            if (n > 0) listState.scrollToItem(n)
            delay(50)
            if (!listState.canScrollForward) settled++ else settled = 0
            tries++
        }
        pinning = false
        stick = true
    }
    val lastLength = snapshot.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(snapshot.size, lastLength) {
        // The last item is a 1 dp spacer, so scrolling to it shows the very bottom.
        if (stick && !pinning && snapshot.isNotEmpty()) listState.scrollToItem(snapshot.size)
    }

    Box(modifier = modifier) {
        if (snapshot.isEmpty()) {
            EmptyState(onOpenSetup, Modifier.fillMaxSize())
        } else {
            SelectionContainer {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(snapshot, key = { index, _ -> index }) { _, m -> MessageItem(m) }
                    item(key = "end") { Spacer(Modifier.height(1.dp)) }
                }
            }
            // Jump-to-bottom button: only while the user has scrolled away from the newest text.
            if (showJump) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(cs.surface)
                        .border(1.dp, cs.outlineVariant, CircleShape)
                        .clickable {
                            stick = true
                            scope.launch { listState.animateScrollToItem(snapshot.size) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Ico(Ic.ArrowDown, cs.onSurface, 22.dp)
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onOpenSetup: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val noAgent = !Setup.opencodeReady
    Column(
        modifier = modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(imageVector = Ic.Starburst, contentDescription = null, tint = cs.primary, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(14.dp))
        Text(
            if (noAgent) "OpenCode is not installed" else "What should we work on?",
            fontFamily = ClaudeSerif,
            fontSize = 26.sp,
            lineHeight = 32.sp,
            textAlign = TextAlign.Center,
        )
        if (!noAgent && AcpChat.mode == "plan") {
            Spacer(Modifier.height(8.dp))
            Text(
                "Plan mode: the agent only reads and plans. Switch to Build to let it edit.",
                fontSize = 12.sp,
                color = muted(),
                textAlign = TextAlign.Center,
            )
        }
        if (noAgent) {
            Spacer(Modifier.height(14.dp))
            ActionButton("Open Setup", Ic.Build, onClick = onOpenSetup)
        }
    }
}

@Composable
private fun MessageItem(m: ChatMessage) {
    when (m.role) {
        "user" -> UserBubble(m.text)
        "agent" -> Collapsible(m.text, AcpChat.busy && AcpChat.messages.lastOrNull() === m) { AgentBubble(m.text) }
        "thought" -> ThoughtRow(m.text)
        "tool" -> ToolChip(m.text)
        else -> Collapsible(m.text, false) { SystemNote(m.text) }
    }
}

@Composable
private fun UserBubble(message: String) {
    val cs = MaterialTheme.colorScheme
    // Lines that name attachments are shown as cards above the bubble.
    val (attached, rest) = message.lines().partition { it.startsWith("\uD83D\uDCCE ") }
    val text = rest.joinToString("\n").trim()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (attached.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                attached.forEach { AttachmentCard(it.substringAfter(' '), null) }
            }
        }
        var open by androidx.compose.runtime.saveable.rememberSaveable(AcpChat.chatId, message) { mutableStateOf(false) }
        var long by remember(message) { mutableStateOf(false) }
        if (text.isNotEmpty()) Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .animateContentSize()
                .clip(RoundedCornerShape(20.dp))
                .background(cs.surfaceVariant)
                .clickable(enabled = long) { open = !open }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            // A long question shows its first 3 lines; a tap shows all of it, the next tap folds it again.
            androidx.compose.material3.Text(
                text,
                color = cs.onSurface,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                maxLines = if (open) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!open) long = it.hasVisualOverflow },
            )
            if (long) Text(if (open) "Show less" else "Show more", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = muted())
        }
    }
}

/** The agent's answer: no bubble, serif text on the page, a quiet copy button under it. */
@Composable
private fun AgentBubble(text: String) {
    val clipboard = rememberCopier()
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        RichText(text, MaterialTheme.colorScheme.onSurface)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconAction(Ic.Copy, "Copy message", muted(), size = 32.dp) {
                clipboard.copy(text)
            }
        }
    }
}

/** Plain text with ``` code blocks ``` shown in their own boxes. */
@Composable
private fun RichText(text: String, color: Color) {
    val parts = remember(text) { splitFences(text) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        parts.forEach { (isCode, body) ->
            if (isCode) {
                CodeBlock(body)
            } else if (body.isNotBlank()) {
                Text(
                    renderMarkdown(body),
                    color = color,
                    fontSize = 15.5.sp,
                    lineHeight = 24.sp,
                    fontFamily = ClaudeSerif,
                )
            }
        }
    }
}

private val headingRe = Regex("^(#{1,6})\\s+(.*)$")
private val bulletRe = Regex("^(\\s*)[-*+]\\s+(.*)$")

/** Small markdown renderer for chat: headings, bullets, **bold**, *italic* and `code`. No markers are shown. */
internal fun renderMarkdown(src: String): AnnotatedString = buildAnnotatedString {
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
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = (20 - level).coerceAtLeast(15).sp)) { appendInline(line) }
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
                withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 13.5.sp, background = Color(0x33808080))) {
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
    val cs = MaterialTheme.colorScheme
    val clipboard = rememberCopier()
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cs.surfaceVariant)
            .border(1.dp, cs.outlineVariant, shape),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("code", fontSize = 11.sp, color = muted(), modifier = Modifier.weight(1f))
            IconAction(Ic.Copy, "Copy code", muted(), size = 30.dp) {
                clipboard.copy(code)
            }
        }
        Text(
            text = code,
            color = cs.onSurface,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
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
            .padding(horizontal = 2.dp, vertical = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Ico(Ic.Starburst, MaterialTheme.colorScheme.primary, 14.dp)
            Text(
                text = if (open) "Thinking" else thoughtTitle(text),
                fontSize = 13.sp,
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
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = muted(),
                fontFamily = ClaudeSerif,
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
        "completed" -> Ic.Tick to OkGreen
        "failed" -> Ic.Error to ErrRed
        else -> Ic.Hourglass to WarnOrange
    }
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cs.surface)
            .border(1.dp, cs.outlineVariant, shape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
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
        fontSize = 12.sp,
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
                    .background(cs.surface)
                    .border(1.dp, cs.outlineVariant, shape)
                    .clickable { AcpChat.send(prompt) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, fontSize = 13.sp, maxLines = 1)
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
    val cs = MaterialTheme.colorScheme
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
                    color = cs.onSurface,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(cs.surfaceVariant)
                        .padding(8.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                p.options.forEach { o ->
                    val allow = o.kind.startsWith("allow")
                    ActionButton(
                        label = o.name.ifEmpty { o.optionId },
                        icon = if (allow) Ic.Tick else Ic.Close,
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

// ---- Composer -----------------------------------------------------------------------------------

@Composable
private fun InputBar(onPick: (String) -> Unit, onOpenAgents: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var text by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    // Plan / Build is hidden until the bar is dragged up a little (or while the "+" menu is open).
    var modeOpen by remember { mutableStateOf(false) }
    // "+" and the model buttons appear only once the bar is tapped (or while it holds something to send).
    var focused by remember { mutableStateOf(false) }
    val expanded = focused || menu || openPickers > 0 || Attachments.items.isNotEmpty()
    // When the keyboard is closed, drop the focus so the bar folds back to one thin line.
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val keyboardHeight = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(density)
    var lastHeight by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var closing by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(keyboardHeight) {
        // Fold as soon as the keyboard starts to go down, so both move together and nothing jumps.
        val goingDown = keyboardHeight < lastHeight
        if (goingDown && !closing && openPickers == 0) focusManager.clearFocus()
        closing = goingDown
        lastHeight = keyboardHeight
    }
    val dragStep = with(LocalDensity.current) { 22.dp.toPx() }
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
        AcpChat.alert?.let { ErrorPopup(it) }
        if (AcpChat.busy) {
            Row(
                modifier = Modifier.padding(start = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Ico(Ic.Starburst, cs.primary, 14.dp)
                Text("Working ${clock(seconds)}", fontSize = 12.sp, color = muted())
            }
        }
        // The "+" menu: camera, photo, file. It slides in; Plan / Build is not shown while it is open.
        AnimatedVisibility(
            visible = menu,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MenuChip("Camera", Ic.Camera) {
                    menu = false
                    // No camera available from here: fall back to the gallery.
                    if (!SystemPicker.camera(context) && !SystemPicker.pick(context, "image/*")) onPick("photos")
                }
                MenuChip("Photo", Ic.Image) {
                    menu = false
                    // Android's own gallery first; the plugin's own browser only if that cannot open.
                    if (!SystemPicker.pick(context, "image/*")) onPick("photos")
                }
                MenuChip("File", Ic.File) {
                    menu = false
                    if (!SystemPicker.pick(context, "*/*")) onPick("files")
                }
            }
        }

        val sendButton: @Composable () -> Unit = {
            if (AcpChat.busy) {
                CircleButton(Ic.Stop, "Stop reply", cs.onSurface, cs.surface, enabled = true) { AcpChat.cancel() }
            } else {
                val canSend = AcpChat.ready && (text.isNotBlank() || Attachments.items.isNotEmpty())
                CircleButton(Ic.ArrowUpward, "Send", cs.primary, Color.White, enabled = canSend) {
                    val files = Attachments.items.toList()
                    AcpChat.send(text, files)
                    Attachments.clear()
                    text = ""
                    menu = false
                }
            }
        }

        val shape = RoundedCornerShape(26.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .glass(shape)
                // Drag the bar up a little to show Plan / Build, drag it down to hide them again.
                .pointerInput(menu) {
                    var dragged = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragged = 0f },
                        onVerticalDrag = { change, dy ->
                            dragged += dy
                            if (!menu) {
                                if (dragged < -dragStep) {
                                    modeOpen = true
                                    dragged = 0f
                                } else if (dragged > dragStep) {
                                    modeOpen = false
                                    dragged = 0f
                                }
                            }
                            change.consume()
                        },
                    )
                }
                .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
        ) {
            // A thin grip: a hint that the bar can be pulled up. Always there, so Plan / Build can be reached.
            Box(
                modifier = Modifier.fillMaxWidth().height(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(30.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(cs.outlineVariant),
                )
            }
            // Files and photos waiting to be sent with the next message.
            if (Attachments.items.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp, start = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Attachments.items.toList().forEach { a ->
                        AttachmentCard(a.name, a.file) { Attachments.remove(a) }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
                enabled = AcpChat.ready,
                textStyle = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
                placeholder = {
                    Text(
                        when {
                            !AcpChat.ready -> "Starting the agent ..."
                            AcpChat.mode == "plan" -> "Plan mode: message the agent"
                            else -> "Message the agent"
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
                maxLines = if (expanded) 6 else 1,
            )
            if (!expanded) sendButton()
            }

            if (expanded) Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // "+", the model and the thinking level appear only once the bar is tapped.
                Box(modifier = Modifier.weight(1f)) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = expanded,
                        enter = fadeIn() + expandHorizontally(expandFrom = Alignment.Start),
                        exit = fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.Start),
                    ) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val turn by animateFloatAsState(if (menu) 45f else 0f, label = "plus")
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, cs.outline, CircleShape)
                                    .clickable {
                                        menu = !menu
                                        if (menu) modeOpen = false
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(modifier = Modifier.rotate(turn)) { Ico(Ic.Add, cs.onSurface, 20.dp) }
                            }
                            ModelPill()
                            EffortPill()
                        }
                    }
                }

                sendButton()
            }
        }

        // Pulling the bar up reveals Plan / Build underneath it; the bar moves up with it.
        AnimatedVisibility(
            visible = modeOpen && !menu,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                ModeSwitch()
            }
        }
    }
}

/** Opens the Agents page (a team of agents that builds a whole app). A dot shows while the team is working. */
@Composable
private fun AgentsButton(onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(cs.surfaceVariant)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Ico(Ic.Agents, cs.primary, 16.dp)
        Text("Agents", fontSize = 13.sp, color = cs.onSurface, maxLines = 1)
        if (Swarm.running) Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(WarnOrange))
    }
}

/** A small tappable label with a down arrow, like the model name in the Claude app. */
@Composable
private fun SelectorPill(label: String, icon: ImageVector?, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .border(1.dp, cs.outlineVariant, shape)
            .clickable(enabled = enabled) { onClick() }
            .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp)
            .alpha(if (enabled) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) Ico(icon, cs.primary, 15.dp)
        androidx.compose.material3.Text(
            label,
            fontSize = 13.sp,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 110.dp),
        )
        Ico(Ic.ArrowDown, muted(), 16.dp)
    }
}

/** The model OpenCode uses. Tap to open the list (free models first); picking one restarts the agent, the chat stays. */
/** How many of the bar's menus are open. Opening one closes the keyboard, so the bar must not fold then. */
private var openPickers by androidx.compose.runtime.mutableIntStateOf(0)

@Composable
private fun HoldBarOpen(open: Boolean) {
    androidx.compose.runtime.DisposableEffect(open) {
        if (open) openPickers++
        onDispose { if (open) openPickers-- }
    }
}

/** A failure of the agent, shown above the chat bar until it is closed or the next message is sent. */
@Composable
private fun ErrorPopup(text: String) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier.fillMaxWidth().glass(shape)
            .border(1.dp, ErrRed, shape).padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Ico(Ic.Error, ErrRed, 20.dp)
        androidx.compose.material3.Text(
            text,
            modifier = Modifier.weight(1f),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = cs.onSurface,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        IconAction(Ic.Close, "Close", cs.onSurface, size = 32.dp) { AcpChat.dismissAlert() }
    }
}

@Composable
private fun ModelPill() {
    val cs = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    HoldBarOpen(open)
    var showAll by remember { mutableStateOf(false) }
    val fromAgent = AcpChat.modelChoices.isNotEmpty()
    LaunchedEffect(Unit) { Models.loadSelection() }
    // The agent tells us its models; only without that do we ask the OpenCode program for its catalogue.
    LaunchedEffect(AcpChat.ready, fromAgent) { if (AcpChat.ready && !fromAgent) Models.load() }

    val enabled = Setup.opencodeReady && AcpChat.ready && !AcpChat.busy
    val selected = AcpChat.currentModel.ifEmpty { Models.selected.orEmpty() }
    val items: List<ModelItem> = if (fromAgent) {
        AcpChat.modelChoices.map { c ->
            val info = Models.find(c.value)
            ModelItem(c.value, c.name.substringAfterLast('/'), info?.free == true, info?.context ?: 0L)
        }
    } else {
        Models.list.filter { showAll || it.free || it.id == selected }.map { ModelItem(it.id, it.name, it.free, it.context) }
    }.sortedWith(compareBy({ !it.free }, { it.id }))
    val label = (items.firstOrNull { it.id == selected }?.name ?: selected)
        .substringAfterLast('/').ifEmpty { "Default model" }
    Box {
        SelectorPill(label, Ic.Sparkle, enabled) { open = true }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.widthIn(min = 260.dp, max = 320.dp).heightIn(max = 420.dp),
            // Not focusable: the keyboard and the bar stay as they are while the menu is open.
            properties = androidx.compose.ui.window.PopupProperties(focusable = false),
        ) {
            Text(
                "Model",
                fontFamily = ClaudeSerif,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            if (!fromAgent && Models.loading) {
                Text("Loading the model list ...", fontSize = 12.sp, color = muted(), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            } else if (items.isEmpty()) {
                Text(
                    "Could not read the model list from OpenCode.",
                    fontSize = 12.sp,
                    color = muted(),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items.forEach { m ->
                DropdownMenuItem(
                    text = {
                        Column {
                            androidx.compose.material3.Text(
                                m.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                m.id + if (m.context > 0) "  ·  ${m.context / 1000}K" else "",
                                fontSize = 11.sp,
                                color = muted(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    trailingIcon = {
                        if (m.id == selected) {
                            Ico(Ic.Tick, cs.primary, 18.dp)
                        } else if (m.free) {
                            Text("FREE", fontSize = 10.sp, color = OkGreen, fontWeight = FontWeight.Bold)
                        }
                    },
                    onClick = {
                        open = false
                        AcpChat.switchModel(m.id)
                    },
                )
            }
            if (!fromAgent) {
                DropdownMenuItem(
                    text = { Text(if (showAll) "Free models only" else "Show all models", fontSize = 13.sp, color = cs.primary) },
                    onClick = { showAll = !showAll },
                )
            }
        }
    }
}

private class ModelItem(val id: String, val name: String, val free: Boolean, val context: Long)

/**
 * How hard the model thinks (low, medium, high ...). It lists only what OpenCode reports for the chosen model: a model
 * with no such levels shows no button at all.
 */
@Composable
private fun EffortPill() {
    val cs = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    HoldBarOpen(open)
    val choices = AcpChat.effortChoices
    if (choices.isEmpty()) return

    val effort = AcpChat.currentEffort
    val enabled = Setup.opencodeReady && AcpChat.ready && !AcpChat.busy
    val current = choices.firstOrNull { it.value == effort }
    Box {
        SelectorPill(effortLabel(current?.name ?: effort.ifEmpty { "Default" }), Ic.Starburst, enabled) { open = true }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.widthIn(min = 200.dp),
            properties = androidx.compose.ui.window.PopupProperties(focusable = false),
        ) {
            Text(
                "Thinking effort",
                fontFamily = ClaudeSerif,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            choices.forEach { c ->
                DropdownMenuItem(
                    text = {
                        Text(
                            effortLabel(c.name),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    },
                    trailingIcon = { if (c.value == effort) Ico(Ic.Tick, cs.primary, 18.dp) },
                    onClick = {
                        open = false
                        AcpChat.setEffort(c.value)
                    },
                )
            }
        }
    }
}

private fun effortLabel(variant: String): String = when (variant) {
    "xhigh" -> "Extra high"
    else -> variant.replaceFirstChar { it.uppercase() }
}

/** Plan (the agent only reads and plans) or Build (it may edit files and run commands). */
@Composable
private fun ModeSwitch() {
    val cs = MaterialTheme.colorScheme
    val enabled = AcpChat.ready && !AcpChat.busy
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(cs.surfaceVariant)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ModeChip("Plan", Ic.Plan, AcpChat.mode == "plan", enabled) { AcpChat.switchMode("plan") }
        ModeChip("Build", Ic.Build, AcpChat.mode != "plan", enabled) { AcpChat.switchMode("build") }
    }
}

@Composable
private fun ModeChip(label: String, icon: ImageVector, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    val bg by animateColorAsState(if (selected) cs.surface else Color.Transparent, label = "mode")
    Row(
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .then(if (selected) Modifier.border(1.dp, cs.outlineVariant, shape) else Modifier)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .alpha(if (enabled) 1f else 0.5f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Ico(icon, if (selected) cs.primary else muted(), 15.dp)
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) cs.onSurface else muted(),
            maxLines = 1,
        )
    }
}

@Composable
private fun MenuChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(cs.surface)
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
private fun CircleButton(
    icon: ImageVector,
    description: String,
    container: Color,
    iconTint: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (enabled) container else container.copy(alpha = 0.3f)),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
        )
    }
}
