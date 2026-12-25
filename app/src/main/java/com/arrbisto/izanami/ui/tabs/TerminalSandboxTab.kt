package com.arrbisto.izanami.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.service.ProotBootstrapManager
import com.arrbisto.izanami.service.ProotShellSession
import com.arrbisto.izanami.ui.theme.DistroVectorIcon
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import com.arrbisto.izanami.ui.theme.resolveDistroVisual
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MAX_TERMINAL_LINES = 600

@Composable
fun TerminalSandboxTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val installState by ProotBootstrapManager.installState.collectAsStateWithLifecycle()
    var distro by remember {
        mutableStateOf(
            ProotBootstrapManager.getActiveInstalledDistroId(
                context,
                NativeIzanamiBridge.getSelectedDistro()
            ) ?: NativeIzanamiBridge.getSelectedDistro()
        )
    }
    val isSelectedInstalled = remember(distro, installState.installed, installState.distroId, installState.phase) {
        ProotBootstrapManager.isDistroInstalled(context, distro)
    }
    val visual = remember(distro, isSelectedInstalled) {
        resolveDistroVisual(if (isSelectedInstalled) distro else null)
    }
    val accent = visual.accent

    val lines = remember { mutableStateListOf<String>() }
    val commandHistory = remember { mutableStateListOf<String>() }
    var historyCursor by remember { mutableIntStateOf(-1) }
    var cmd by remember { mutableStateOf("") }

    fun pushLine(text: String) {
        if (lines.size >= MAX_TERMINAL_LINES) {
            lines.removeAt(0)
        }
        lines.add(text)
    }

    val session = remember(scope) {
        ProotShellSession(
            scope = scope,
            onClearRequested = {
                scope.launchClear(lines)
            },
            onOutputChunk = { chunk ->
                scope.launchPush(lines, chunk)
            }
        )
    }
    val sessionLabel by session.sessionLabel.collectAsStateWithLifecycle()
    val isRunning by session.isRunning.collectAsStateWithLifecycle()

    fun submitCommand(rawCommand: String) {
        val toRun = rawCommand.trimEnd('\r', '\n')
        if (toRun.isBlank()) {
            session.sendRaw("\n")
            return
        }
        if (toRun.trim() == "clear") {
            lines.clear()
            session.sendRaw("\u000c")
            cmd = ""
            historyCursor = -1
            return
        }
        pushLine("[$distro]$ $toRun")
        if (commandHistory.lastOrNull() != toRun) {
            commandHistory.add(toRun)
            if (commandHistory.size > 100) commandHistory.removeAt(0)
        }
        historyCursor = -1
        cmd = ""
        session.sendLine(toRun)
    }

    fun handleShortcutSequence(seq: String) {
        when (seq) {
            // Arrow keys send exact ANSI escapes to PTY stdin AND cycle local command history for convenience
            "\u001b[A" -> {
                session.sendRaw(seq)
                if (commandHistory.isNotEmpty() && !session.isProotActive.value) {
                    historyCursor = if (historyCursor == -1) commandHistory.lastIndex else (historyCursor - 1).coerceAtLeast(0)
                    cmd = commandHistory[historyCursor]
                }
            }
            "\u001b[B" -> {
                session.sendRaw(seq)
                if (commandHistory.isNotEmpty() && !session.isProotActive.value && historyCursor != -1) {
                    historyCursor++
                    cmd = if (historyCursor >= commandHistory.size) {
                        historyCursor = -1
                        ""
                    } else {
                        commandHistory[historyCursor]
                    }
                }
            }
            "\u000c" -> {
                lines.clear()
                session.sendRaw(seq)
            }
            "|", "/", "~", "-" -> {
                session.sendRaw(seq)
                cmd += seq
            }
            else -> session.sendRaw(seq)
        }
        runCatching { focusRequester.requestFocus() }
    }

    // Start/restart live interactive shell when distro changes
    LaunchedEffect(distro) {
        lines.clear()
        pushLine("[izanami-terminal] Target rootfs: ${distro}_re (${visual.badge})")
        pushLine("[mount] /shared/workspace & /shared/ipc isolated sandbox")
        session.start(context, distro)
    }

    DisposableEffect(session) {
        onDispose { session.stop() }
    }

    // Auto-focus interactive PTY input surface & show Android soft keyboard immediately on open
    LaunchedEffect(Unit) {
        delay(180)
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    // Keep live terminal output pinned to the newest line
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) {
            listState.animateScrollToItem(lines.lastIndex)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact distro-branded frosted terminal header
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF06090F),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.radialGradient(
                                colors = listOf(accent.copy(alpha = 0.14f), Color.Transparent)
                            )
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            DistroVectorIcon(
                                distroId = if (isSelectedInstalled) distro else null,
                                tint = accent,
                                modifier = Modifier.size(26.dp)
                            )
                            Column {
                                Text(
                                    text = "TERMINAL ${visual.badge}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$sessionLabel • ${if (isRunning) "LIVE PTY" else "READY"}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 9.sp,
                                    color = IzanamiPalette.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                lines.clear()
                                session.start(context, distro)
                                runCatching { focusRequester.requestFocus() }
                                keyboardController?.show()
                            },
                            modifier = Modifier.testTag("terminal_restart_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Restart shell session",
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("kali", "ubuntu", "debian", "arch", "alpine").forEach { d ->
                            val dVisual = resolveDistroVisual(d)
                            FilterChip(
                                selected = distro == d,
                                onClick = {
                                    distro = d
                                    NativeIzanamiBridge.setSelectedDistro(d)
                                },
                                label = {
                                    Text(
                                        text = d.uppercase(),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = dVisual.accent.copy(alpha = 0.22f),
                                    selectedLabelColor = dVisual.accent
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = distro == d,
                                    borderColor = Color(0x28FFFFFF),
                                    selectedBorderColor = dVisual.accent.copy(alpha = 0.75f)
                                ),
                                modifier = Modifier.testTag("terminal_distro_chip_$d")
                            )
                        }
                    }
                }
            }

            // Full-screen interactive terminal output surface — tap anywhere to raise soft keypad
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF04060A))
                    .border(BorderStroke(1.dp, accent.copy(alpha = 0.26f)), RoundedCornerShape(12.dp))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) {
                        runCatching { focusRequester.requestFocus() }
                        keyboardController?.show()
                    }
                    .testTag("terminal_output_surface")
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 10.dp, end = 64.dp, top = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(lines) { _, line ->
                        val lineColor = when {
                            line.startsWith("[") && line.contains("]") -> accent.copy(alpha = 0.90f)
                            line.startsWith("^C") || line.contains("error", ignoreCase = true) -> IzanamiPalette.Crimson
                            else -> IzanamiPalette.TextPrimary
                        }
                        Text(
                            text = line,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = lineColor
                        )
                    }
                }
            }

            // Interactive monospace PTY prompt bar anchored cleanly above the soft keypad & home bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF090D14))
                    .border(BorderStroke(1.dp, accent.copy(alpha = 0.48f)), RoundedCornerShape(12.dp))
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$distro#",
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = accent
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp)
                ) {
                    if (cmd.isEmpty()) {
                        Text(
                            text = "Type command...",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.5.sp,
                            color = IzanamiPalette.TextSecondary.copy(alpha = 0.55f)
                        )
                    }
                    BasicTextField(
                        value = cmd,
                        onValueChange = { next ->
                            if (next.contains('\n')) {
                                val firstLine = next.replace("\n", "")
                                submitCommand(firstLine)
                            } else {
                                cmd = next
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.5.sp,
                            color = IzanamiPalette.TextPrimary
                        ),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = { submitCommand(cmd) }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag("terminal_input")
                    )
                }
                IconButton(
                    onClick = {
                        runCatching { focusRequester.requestFocus() }
                        keyboardController?.show()
                    },
                    modifier = Modifier.testTag("terminal_keyboard_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Keyboard,
                        contentDescription = "Show keyboard",
                        tint = IzanamiPalette.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Surface(
                    onClick = { submitCommand(cmd) },
                    shape = CircleShape,
                    color = accent,
                    modifier = Modifier
                        .size(48.dp)
                        .padding(4.dp)
                        .testTag("terminal_run_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                            contentDescription = "Send command",
                            tint = Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            PersistentHomeBackBar("Terminal", accent, onBack, onHome)
        }

        // Floating right-edge vertically draggable shortcut & ANSI directional arrow bubble
        TerminalShortcutBubble(
            accent = accent,
            onSendSequence = { seq -> handleShortcutSequence(seq) },
            onSendCommand = { command ->
                submitCommand(command)
                runCatching { focusRequester.requestFocus() }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 84.dp, bottom = 112.dp)
        )
    }
}

private fun kotlinx.coroutines.CoroutineScope.launchClear(
    lines: androidx.compose.runtime.snapshots.SnapshotStateList<String>
) {
    launch(kotlinx.coroutines.Dispatchers.Main.immediate) {
        lines.clear()
    }
}

private fun kotlinx.coroutines.CoroutineScope.launchPush(
    lines: androidx.compose.runtime.snapshots.SnapshotStateList<String>,
    text: String
) {
    launch(kotlinx.coroutines.Dispatchers.Main.immediate) {
        if (lines.size >= MAX_TERMINAL_LINES) {
            lines.removeAt(0)
        }
        lines.add(text)
    }
}
