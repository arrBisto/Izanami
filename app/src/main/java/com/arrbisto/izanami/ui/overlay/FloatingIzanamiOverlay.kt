package com.arrbisto.izanami.ui.overlay

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.AgentVisualState
import com.arrbisto.izanami.jni.AvatarDisplayMode
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.OrbGestureMode
import com.arrbisto.izanami.ui.theme.AmoledGlassTheme
import com.arrbisto.izanami.ui.theme.IzanamiAvatarCanvas
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.IzanamiSpeechBubble
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
        val bubbleStyle by NativeIzanamiBridge.speechBubbleStyle.collectAsStateWithLifecycle()
        val pttActive by NativeIzanamiBridge.orbPushToTalk.collectAsStateWithLifecycle()
        val anchors = NativeIzanamiBridge.avatarGetAnchors(mode)
        val scope = rememberCoroutineScope()
        var lastTapTimeMs by remember { mutableLongStateOf(0L) }

        val isTalking = pttActive ||
            speech.isNotBlank() ||
            morph.mouthEnergy > 0.05f ||
            telemetry.state == AgentVisualState.LISTENING ||
            telemetry.state == AgentVisualState.THINKING ||
            telemetry.state == AgentVisualState.ACTING

        val smoothTilt by animateFloatAsState(
            targetValue = morph.headTiltDeg,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 190f),
            label = "overlay_head_tilt"
        )

        val bubbleText = when {
            pttActive -> "Listening... release when done."
            speech.isNotBlank() -> speech
            else -> ""
        }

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
            // Smart gesture detector separates DRAG (move orb) vs PRESS-TO-TALK vs TAP (open UI / toggle talk)
            Box(
                modifier = Modifier
                    .size(width = boxWidth, height = boxHeight)
                    .graphicsLayer { rotationZ = if (mode == AvatarDisplayMode.ORB) smoothTilt * 0.55f else smoothTilt }
                    .pointerInput(voiceCfg.pressToTalkEnabled, voiceCfg.orbGestureMode, voiceCfg.holdToTalkDelayMs) {
                        val slop = viewConfiguration.touchSlop
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var isDragging = false
                                var holdTriggered = false
                                var totalDx = 0f
                                var totalDy = 0f
                                var lastPos = down.position

                                val holdJob = if (voiceCfg.pressToTalkEnabled && voiceCfg.orbGestureMode == OrbGestureMode.HOLD_TO_TALK) {
                                    scope.launch {
                                        delay(voiceCfg.holdToTalkDelayMs.toLong())
                                        if (!isDragging) {
                                            holdTriggered = true
                                            NativeIzanamiBridge.setOrbPushToTalk(true)
                                        }
                                    }
                                } else null

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        holdJob?.cancel()
                                        if (holdTriggered) {
                                            NativeIzanamiBridge.setOrbPushToTalk(false)
                                        } else if (!isDragging) {
                                            if (voiceCfg.pressToTalkEnabled && voiceCfg.orbGestureMode == OrbGestureMode.TAP_TO_TALK) {
                                                val now = System.currentTimeMillis()
                                                if (now - lastTapTimeMs < 320L) {
                                                    lastTapTimeMs = 0L
                                                    NativeIzanamiBridge.setOrbPushToTalk(false)
                                                    onOpenLauncher()
                                                } else {
                                                    lastTapTimeMs = now
                                                    val cur = NativeIzanamiBridge.orbPushToTalk.value
                                                    NativeIzanamiBridge.setOrbPushToTalk(!cur)
                                                }
                                            } else {
                                                onOpenLauncher()
                                            }
                                        }
                                        break
                                    }
                                    val delta = change.position - lastPos
                                    lastPos = change.position
                                    totalDx += delta.x
                                    totalDy += delta.y
                                    if (!isDragging && !holdTriggered && (totalDx * totalDx + totalDy * totalDy) > slop * slop) {
                                        isDragging = true
                                        holdJob?.cancel()
                                    }
                                    if (isDragging) {
                                        change.consume()
                                        onDragDelta(delta.x, delta.y)
                                    }
                                }
                            }
                        }
                    }
                    .semantics {
                        contentDescription = "Izanami floating bot (${mode.label}). Drag to move, press to talk, or tap to open."
                    }
                    .testTag("floating_avatar_button"),
                contentAlignment = Alignment.Center
            ) {
                if (mode == AvatarDisplayMode.ORB) {
                    IzanamiAvatarCanvas(
                        mode = AvatarDisplayMode.ORB,
                        morph = morph,
                        anchors = anchors,
                        isTalkingOverride = isTalking,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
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

            if (bubbleText.isNotBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                IzanamiSpeechBubble(
                    text = bubbleText,
                    style = bubbleStyle,
                    modifier = Modifier.widthIn(max = 228.dp),
                    controls = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    NativeIzanamiBridge.setOrbPushToTalk(false)
                                    NativeIzanamiBridge.interruptCurrentTask()
                                },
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
                )
            }
        }
    }
}
