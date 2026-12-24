package com.arrbisto.izanami.ui.overlay

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.AgentVisualState
import com.arrbisto.izanami.jni.AvatarDisplayMode
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.AmoledGlassTheme
import com.arrbisto.izanami.ui.theme.IzanamiAvatarCanvas
import com.arrbisto.izanami.ui.theme.IzanamiPalette

@Composable
fun FloatingIzanamiOverlay(
    onDragDelta: (Float, Float) -> Unit,
    onOpenLauncher: () -> Unit,
    modifier: Modifier = Modifier
) {
    AmoledGlassTheme {
        val mode by NativeIzanamiBridge.avatarMode.collectAsStateWithLifecycle()
        val morph by NativeIzanamiBridge.avatarMorph.collectAsStateWithLifecycle()
        val speech by NativeIzanamiBridge.streamingSpeech.collectAsStateWithLifecycle()
        val telemetry by NativeIzanamiBridge.telemetry.collectAsStateWithLifecycle()
        val voiceCfg by NativeIzanamiBridge.voiceConfig.collectAsStateWithLifecycle()
        val anchors = NativeIzanamiBridge.avatarGetAnchors(mode)

        val isTalking = speech.isNotBlank() ||
            morph.jawOpen > 0.05f ||
            telemetry.state == AgentVisualState.THINKING ||
            telemetry.state == AgentVisualState.ACTING

        val infiniteTransition = rememberInfiniteTransition(label = "neon_pulse")
        val pulse by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isTalking) 520 else 2200,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_alpha"
        )

        val boxWidth = when (mode) {
            AvatarDisplayMode.ORB -> 62.dp
            AvatarDisplayMode.BUST -> 88.dp
            AvatarDisplayMode.FULL_BODY -> 88.dp
        }
        val boxHeight = when (mode) {
            AvatarDisplayMode.ORB -> 62.dp
            AvatarDisplayMode.BUST -> 88.dp
            AvatarDisplayMode.FULL_BODY -> 132.dp
        }

        Row(
            modifier = modifier.padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Draggable floating bot — default Orb with neon ring, or switched into Bust / Full Body skin
            Box(
                modifier = Modifier
                    .size(width = boxWidth, height = boxHeight)
                    .pointerInput(Unit) {
                        val slop = viewConfiguration.touchSlop
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var isDragging = false
                                var totalDx = 0f
                                var totalDy = 0f
                                var lastPos = down.position
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        if (!isDragging) onOpenLauncher()
                                        break
                                    }
                                    val delta = change.position - lastPos
                                    lastPos = change.position
                                    totalDx += delta.x
                                    totalDy += delta.y
                                    if (!isDragging && (totalDx * totalDx + totalDy * totalDy) > slop * slop) {
                                        isDragging = true
                                    }
                                    if (isDragging) {
                                        change.consume()
                                        onDragDelta(delta.x, delta.y)
                                    }
                                }
                            }
                        }
                    }
                    .semantics { contentDescription = "Izanami floating bot (${mode.label} skin). Tap to open full screen or drag to move." }
                    .testTag("floating_avatar_button"),
                contentAlignment = Alignment.Center
            ) {
                if (mode == AvatarDisplayMode.ORB) {
                    // Default Orb bot: bust portrait inside the pulsating neon ring (green when talking, red when idle)
                    IzanamiAvatarCanvas(
                        mode = AvatarDisplayMode.ORB,
                        morph = morph,
                        anchors = anchors,
                        isTalkingOverride = isTalking,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    // Bust or Full Body skin: unclipped transparent cutout with a soft talking/idle glow behind it
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val auraColor = if (isTalking) IzanamiPalette.Emerald else IzanamiPalette.Crimson
                        val auraAlpha = if (isTalking) (0.34f + pulse * 0.28f) else (0.16f + pulse * 0.12f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    auraColor.copy(alpha = auraAlpha.coerceIn(0f, 1f)),
                                    Color.Transparent
                                )
                            ),
                            radius = size.minDimension * 0.56f
                        )
                    }
                    IzanamiAvatarCanvas(
                        mode = mode,
                        morph = morph,
                        anchors = anchors,
                        isTalkingOverride = isTalking,
                        cropPortrait = false,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            if (speech.isNotBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xE60A0D12),
                    border = BorderStroke(1.dp, IzanamiPalette.Emerald.copy(alpha = 0.55f)),
                    modifier = Modifier.widthIn(max = 220.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = speech,
                            style = MaterialTheme.typography.bodySmall,
                            color = IzanamiPalette.TextPrimary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { NativeIzanamiBridge.interruptCurrentTask() },
                                modifier = Modifier.testTag("overlay_stop_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Stop,
                                    contentDescription = "Stop",
                                    tint = IzanamiPalette.Crimson,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    NativeIzanamiBridge.voiceSetConfig(voiceCfg.copy(duplexEnabled = !voiceCfg.duplexEnabled))
                                },
                                modifier = Modifier.testTag("overlay_duplex_toggle")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Mic,
                                    contentDescription = "Toggle duplex voice",
                                    tint = if (voiceCfg.duplexEnabled) IzanamiPalette.Emerald else IzanamiPalette.TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
