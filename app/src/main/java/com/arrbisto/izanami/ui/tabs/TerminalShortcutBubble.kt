package com.arrbisto.izanami.ui.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import kotlin.math.roundToInt

private data class TerminalControlKey(
    val label: String,
    val sequence: String,
    val highlight: Boolean = false
)

private data class SandboxQuickLauncher(
    val title: String,
    val subtitle: String,
    val command: String,
    val icon: ImageVector
)

private val CONTROL_KEYS = listOf(
    TerminalControlKey("TAB", "\t"),
    TerminalControlKey("ESC", "\u001b"),
    TerminalControlKey("CTRL+C", "\u0003", highlight = true),
    TerminalControlKey("CTRL+D", "\u0004"),
    TerminalControlKey("CTRL+Z", "\u001a"),
    TerminalControlKey("CTRL+L", "\u000c"),
    TerminalControlKey("|", "|"),
    TerminalControlKey("/", "/"),
    TerminalControlKey("~", "~"),
    TerminalControlKey("-", "-")
)

private val QUICK_LAUNCHERS = listOf(
    SandboxQuickLauncher(
        title = "izanami_verifierd --status",
        subtitle = "Check AF_UNIX daemon",
        command = "izanami_verifierd --status",
        icon = Icons.Filled.VerifiedUser
    ),
    SandboxQuickLauncher(
        title = "cli-hub list",
        subtitle = "List HKUDS/CLI-Anything tools",
        command = "cli-hub list",
        icon = Icons.Filled.Terminal
    ),
    SandboxQuickLauncher(
        title = "rea-agents --help",
        subtitle = "Launch REA inspector",
        command = "rea-agents --help",
        icon = Icons.Filled.Science
    ),
    SandboxQuickLauncher(
        title = "ninja -C /shared/workspace/build -j8",
        subtitle = "Fast C++ build",
        command = "ninja -C /shared/workspace/build -j8",
        icon = Icons.Filled.Build
    )
)

/**
 * Vertically draggable frosted-glass right-edge floating shortcut & D-pad bubble
 * that expands into a compact AMOLED HUD panel sending raw ANSI escape sequences,
 * control keys, and one-tap sandbox tool commands straight to the active proot PTY.
 */
@Composable
fun TerminalShortcutBubble(
    accent: Color,
    onSendSequence: (String) -> Unit,
    onSendCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var verticalFraction by remember { mutableFloatStateOf(0.25f) }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val availableHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val bubbleSizePx = with(density) { 50.dp.toPx() }
        val maxOffsetYPx = (availableHeightPx - bubbleSizePx).coerceAtLeast(0f)
        val bubbleTopPx = (verticalFraction * maxOffsetYPx).coerceIn(
            (0.06f * availableHeightPx).coerceAtMost(maxOffsetYPx),
            (0.76f * availableHeightPx).coerceAtMost(maxOffsetYPx)
        )
        // Position dropdown panel so it stays cleanly inside the visible viewport
        val panelTopPx = (bubbleTopPx - with(density) { 12.dp.toPx() })
            .coerceIn(with(density) { 8.dp.toPx() }, (availableHeightPx - with(density) { 360.dp.toPx() }).coerceAtLeast(with(density) { 8.dp.toPx() }))

        // Dismiss scrim when tapping outside the expanded HUD panel
        if (expanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x55000000))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { expanded = false }
                    .testTag("terminal_shortcut_scrim")
            )
        }

        // Expanded high-contrast AMOLED frosted-glass dropdown HUD right beside the bubble
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(animationSpec = spring(stiffness = 620f)) +
                scaleIn(
                    initialScale = 0.88f,
                    transformOrigin = TransformOrigin(1f, 0.25f),
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 560f)
                ),
            exit = fadeOut(animationSpec = spring(stiffness = 700f)) +
                scaleOut(
                    targetScale = 0.90f,
                    transformOrigin = TransformOrigin(1f, 0.25f),
                    animationSpec = spring(stiffness = 680f)
                ),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(x = (-with(density) { 64.dp.toPx() }).roundToInt(), y = panelTopPx.roundToInt()) }
        ) {
            val panelShape = RoundedCornerShape(16.dp)
            Column(
                modifier = Modifier
                    .widthIn(min = 248.dp, max = 286.dp)
                    .heightIn(max = (maxHeight - 24.dp).coerceAtLeast(220.dp))
                    .clip(panelShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.14f),
                                Color(0xF506090F),
                                Color(0xFA030509)
                            )
                        )
                    )
                    .border(BorderStroke(1.dp, accent.copy(alpha = 0.62f)), panelShape)
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp)
                    .testTag("terminal_shortcut_panel"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PTY HUD // KEYS",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = accent
                    )
                    Text(
                        text = "DRAG EDGE",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.sp,
                        color = IzanamiPalette.TextSecondary
                    )
                }

                // 1. Directional D-Pad / Arrow Keys (exact ANSI escape sequences)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0A0F17))
                        .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(12.dp))
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DPadArrowButton(
                        icon = Icons.Filled.KeyboardArrowUp,
                        description = "Up Arrow",
                        accent = accent,
                        testTag = "pty_key_up",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSendSequence("\u001b[A")
                        }
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DPadArrowButton(
                            icon = Icons.Filled.KeyboardArrowLeft,
                            description = "Left Arrow",
                            accent = accent,
                            testTag = "pty_key_left",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSendSequence("\u001b[D")
                            }
                        )
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.12f))
                                .border(1.dp, accent.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "ANSI",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                        DPadArrowButton(
                            icon = Icons.Filled.KeyboardArrowRight,
                            description = "Right Arrow",
                            accent = accent,
                            testTag = "pty_key_right",
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSendSequence("\u001b[C")
                            }
                        )
                    }
                    DPadArrowButton(
                        icon = Icons.Filled.KeyboardArrowDown,
                        description = "Down Arrow",
                        accent = accent,
                        testTag = "pty_key_down",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSendSequence("\u001b[B")
                        }
                    )
                }

                // 2. Essential Terminal Control Keys
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "CONTROL KEYS",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp,
                        letterSpacing = 0.8.sp,
                        color = IzanamiPalette.TextSecondary
                    )
                    CONTROL_KEYS.chunked(3).forEach { rowKeys ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            rowKeys.forEach { keySpec ->
                                val keyColor = if (keySpec.highlight) IzanamiPalette.Crimson else accent
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSendSequence(keySpec.sequence)
                                    },
                                    shape = RoundedCornerShape(9.dp),
                                    color = keyColor.copy(alpha = if (keySpec.highlight) 0.16f else 0.10f),
                                    border = BorderStroke(1.dp, keyColor.copy(alpha = if (keySpec.highlight) 0.55f else 0.30f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("pty_ctrl_${keySpec.label.lowercase().replace("+", "_")}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = keySpec.label,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.sp,
                                            color = if (keySpec.highlight) Color(0xFFFF8A9D) else IzanamiPalette.TextPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowKeys.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color(0x22FFFFFF))

                // 3. One-Tap Sandbox Tool Quick-Launchers
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "SANDBOX TOOLS",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp,
                        letterSpacing = 0.8.sp,
                        color = IzanamiPalette.TextSecondary
                    )
                    QUICK_LAUNCHERS.forEach { tool ->
                        Surface(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                expanded = false
                                onSendCommand(tool.command)
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF0C121B),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("pty_quick_${tool.command.substringBefore(' ').replace("-", "_")}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = tool.icon,
                                    contentDescription = tool.subtitle,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tool.title,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 9.5.sp,
                                        color = IzanamiPalette.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = tool.subtitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontSize = 8.5.sp,
                                        color = IzanamiPalette.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Run",
                                    tint = accent.copy(alpha = 0.8f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Compact frosted-glass vertically draggable floating bubble pinned on the right edge
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(x = (-with(density) { 8.dp.toPx() }).roundToInt(), y = bubbleTopPx.roundToInt()) }
                .pointerInput(maxOffsetYPx) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        if (maxOffsetYPx > 0f) {
                            val nextPx = (verticalFraction * maxOffsetYPx + dragAmount).coerceIn(
                                0.06f * availableHeightPx,
                                0.76f * availableHeightPx
                            )
                            verticalFraction = (nextPx / maxOffsetYPx).coerceIn(0f, 1f)
                        }
                    }
                }
        ) {
            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    expanded = !expanded
                },
                shape = RoundedCornerShape(25.dp),
                color = if (expanded) accent.copy(alpha = 0.24f) else Color(0xD80A1019),
                border = BorderStroke(1.2.dp, accent.copy(alpha = if (expanded) 0.95f else 0.72f)),
                modifier = Modifier
                    .size(50.dp)
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accent.copy(alpha = if (expanded) 0.42f else 0.24f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width / 2f, size.height / 2f),
                                radius = size.minDimension * 0.85f
                            ),
                            radius = size.minDimension * 0.85f
                        )
                    }
                    .testTag("terminal_shortcut_bubble")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.Close else Icons.Filled.Gamepad,
                        contentDescription = if (expanded) "Close terminal shortcuts" else "Open terminal shortcuts",
                        tint = if (expanded) Color.White else accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DPadArrowButton(
    icon: ImageVector,
    description: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .width(58.dp)
            .height(48.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
