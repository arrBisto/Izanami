package com.arrbisto.izanami.ui.launcher

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.AgentVisualState
import com.arrbisto.izanami.jni.AvatarDisplayMode
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.service.ProotBootstrapManager
import com.arrbisto.izanami.ui.theme.DistroVectorIcon
import com.arrbisto.izanami.ui.theme.IzanamiAvatarCanvas
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import com.arrbisto.izanami.ui.theme.SpaceGroteskFamily
import com.arrbisto.izanami.ui.theme.resolveDistroVisual
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

import androidx.compose.runtime.remember

private data class CyberTileSpec(
    val id: String,
    val title: String,
    val tag: String,
    val icon: ImageVector,
    val tint: Color,
    val route: String,
    val isFrostedRadial: Boolean = false,
    val customIcon: (@Composable (Modifier, Color) -> Unit)? = null
)

@Composable
fun FrostedLauncherScreen(
    onOpenRoute: (String) -> Unit,
    onStartOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val telemetry by NativeIzanamiBridge.telemetry.collectAsStateWithLifecycle()
    val tokenStats by NativeIzanamiBridge.tokenStats.collectAsStateWithLifecycle()
    val avatarMode by NativeIzanamiBridge.avatarMode.collectAsStateWithLifecycle()
    val morph by NativeIzanamiBridge.avatarMorph.collectAsStateWithLifecycle()
    val speech by NativeIzanamiBridge.streamingSpeech.collectAsStateWithLifecycle()
    val dynamicTiles by NativeIzanamiBridge.dynamicTiles.collectAsStateWithLifecycle()
    val installState by ProotBootstrapManager.installState.collectAsStateWithLifecycle()
    val preferredDistro = NativeIzanamiBridge.getSelectedDistro()
    val installedDistroId = remember(
        installState.installed,
        installState.distroId,
        installState.phase,
        preferredDistro
    ) {
        ProotBootstrapManager.getActiveInstalledDistroId(context, preferredDistro)
    }
    val distroVisual = remember(installedDistroId) { resolveDistroVisual(installedDistroId) }
    val anchors = NativeIzanamiBridge.avatarGetAnchors(avatarMode)

    val isTalking = speech.isNotBlank() ||
        morph.mouthEnergy > 0.05f ||
        telemetry.state == AgentVisualState.THINKING ||
        telemetry.state == AgentVisualState.ACTING

    val infiniteTransition = rememberInfiniteTransition(label = "hud_pulse")
    val hudPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isTalking) 600 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hud_pulse_alpha"
    )

    val builtIn = listOf(
        CyberTileSpec("chat", "CHAT", "[ONLINE]", Icons.Filled.Forum, Color(0xFF00FF85), "chat"),
        CyberTileSpec("models", "MODELS", "[READY]", Icons.Filled.Memory, Color(0xFFFF2E5B), "models"),
        CyberTileSpec("orb_skin", "ORB SKIN", "[${avatarMode.label.uppercase()}]", Icons.Filled.FaceRetouchingNatural, Color(0xFF00E5FF), "orb_skin"),

        CyberTileSpec("re_lab", "RE LAB", "[REA]", Icons.Filled.Science, Color(0xFFB24BFF), "re_lab"),
        CyberTileSpec("bot_lab", "BOT STUDIO", "[CONFIG]", Icons.Filled.SmartToy, Color(0xFFFFC400), "bot_lab"),
        CyberTileSpec(
            id = "terminal",
            title = "TERMINAL",
            tag = distroVisual.badge,
            icon = Icons.Filled.Terminal,
            tint = distroVisual.accent,
            route = "terminal",
            isFrostedRadial = true,
            customIcon = { iconModifier, iconTint ->
                DistroVectorIcon(
                    distroId = if (distroVisual.isInstalled) distroVisual.id else null,
                    tint = iconTint,
                    modifier = iconModifier
                )
            }
        ),

        CyberTileSpec("maths_assembly", "ASM LAB", "[0x7F]", Icons.Filled.DeveloperBoard, Color(0xFF3A8BFF), "maths_assembly"),
        CyberTileSpec("blackbox", "BLACK BOX", "[GUARD]", Icons.Filled.HealthAndSafety, Color(0xFF00E676), "blackbox"),
        CyberTileSpec("maths_lab", "MATHS LAB", "[SOLVER]", Icons.Filled.Functions, Color(0xFFFF7A00), "maths_lab"),

        CyberTileSpec("blueprint", "BLUEPRINT", "[${telemetry.kvReusePct.toInt()}%]", Icons.Filled.AccountTree, Color(0xFF38C6FF), "blueprint"),
        CyberTileSpec("scratchpad", "SCRATCH", "[5-CH]", Icons.Filled.NoteAlt, Color(0xFF9B5CFF), "scratchpad"),
        CyberTileSpec("skills", "SKILLS", "[READY]", Icons.Filled.AutoAwesome, Color(0xFF1DE9B6), "skills"),

        CyberTileSpec("plugins", "PLUGINS", "[LOADED]", Icons.Filled.Extension, Color(0xFFFF3B47), "plugins"),
        CyberTileSpec("gotcha_rag", "RAG MEM", "[INDEXED]", Icons.Filled.Psychology, Color(0xFF29FF6D), "gotcha_rag"),
        CyberTileSpec("vault", "VAULT", if (NativeIzanamiBridge.isVaultUnlocked()) "[OPEN]" else "[TEE]", Icons.Filled.Lock, Color(0xFF7C5CFF), "vault"),

        CyberTileSpec("game_lab", "GAME LAB", "[VISION]", Icons.Filled.SportsEsports, Color(0xFFFF4757), "game_lab"),
        CyberTileSpec("vscodroid", "VSCODROID", "[IDE]", Icons.Filled.Code, Color(0xFF2F9BFF), "vscodroid"),
        CyberTileSpec("soul", "SOUL", "[MATRIX]", Icons.Filled.Tune, Color(0xFF4FFFE0), "soul"),

        CyberTileSpec("projects", "PROJECTS", "[REPOS]", Icons.Filled.FolderOpen, Color(0xFF5E9BFF), "projects"),
        CyberTileSpec("voice", "VOICE", "[TALK]", Icons.Filled.RecordVoiceOver, Color(0xFF00E5A3), "voice"),
        CyberTileSpec("gotchas", "GOTCHAS", "[GUARD]", Icons.Filled.Shield, Color(0xFFFF9100), "gotchas"),

        CyberTileSpec("browser", "BROWSER", "[WEB]", Icons.Filled.Language, Color(0xFF00B0FF), "browser"),
        CyberTileSpec("research", "RESEARCH", "[SCALE]", Icons.Filled.TravelExplore, Color(0xFF00E676), "research"),
        CyberTileSpec("assets", "ASSETS", "[ARENA]", Icons.Filled.Inventory2, Color(0xFFFFC400), "assets"),

        CyberTileSpec("cpp_libs", "C++ LIBS", "[NINJA]", Icons.Filled.Build, Color(0xFF0091EA), "cpp_libs"),
        CyberTileSpec("archive", "ARCHIVE", "[ZIP]", Icons.Filled.FolderZip, Color(0xFF00ACC1), "archive"),
        CyberTileSpec("polygon", "POLYGON", "[POLY]", Icons.Filled.Transform, Color(0xFF7C4DFF), "polygon", isFrostedRadial = true)
    )

    val mergedTiles = builtIn + dynamicTiles.map {
        CyberTileSpec(it.id, it.title.uppercase(), "[SO]", Icons.Filled.Extension, Color(it.argbTint.toInt()), it.route)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .drawBehind {
                // Subtle HD ambient OLED glow behind the hero orb area
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF00FF85).copy(alpha = 0.08f + hudPulse * 0.04f),
                            Color(0xFFFF2442).copy(alpha = 0.04f),
                            Color.Transparent
                        ),
                        center = Offset(size.width / 2f, size.height * 0.14f),
                        radius = size.width * 0.72f
                    ),
                    center = Offset(size.width / 2f, size.height * 0.14f),
                    radius = size.width * 0.72f
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Crisp top telemetry strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "IZANAMI // ${telemetry.activeModule.uppercase()}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF66FFB2),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${"%.1f".format(telemetry.tokensPerSec)} t/s • ${tokenStats.sessionTotal} TOK • ${telemetry.state.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isTalking) Color(0xFF00FF85) else Color(0xFF9FB2C2),
                    maxLines = 1
                )
            }

            // Hero Hex-Framed Orb above the IZANAMI title — tap to minimize into the floating draggable bot
            Box(
                modifier = Modifier
                    .size(134.dp)
                    .clickable { onStartOverlay() }
                    .testTag("launcher_corner_avatar"),
                contentAlignment = Alignment.Center
            ) {
                HexCyberHudFrame(
                    isTalking = isTalking,
                    pulse = hudPulse,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .size(if (avatarMode == AvatarDisplayMode.FULL_BODY) 94.dp else 86.dp)
                        .then(if (avatarMode == AvatarDisplayMode.ORB) Modifier.clip(CircleShape) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    IzanamiAvatarCanvas(
                        mode = avatarMode,
                        morph = morph,
                        anchors = anchors,
                        isTalkingOverride = isTalking,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Glowing gradient IZANAMI wordmark right under the hero orb
            Text(
                text = "IZANAMI",
                style = TextStyle(
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp,
                    letterSpacing = 6.sp,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFF00FF85),
                            Color(0xFF5CF6B8),
                            Color(0xFFFFA75E),
                            Color(0xFFFF3A52)
                        )
                    )
                ),
                textAlign = TextAlign.Center
            )
            Text(
                text = "HYBRID MULTI-AGENT OS • com.arrbisto.izanami",
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.sp,
                    letterSpacing = 1.1.sp,
                    color = Color(0xFF889EAD)
                ),
                textAlign = TextAlign.Center,
                maxLines = 1
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Full-height responsive 3-column HD neon cyber grid filling the rest of the screen
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val verticalPadding = 12.dp
                val spacing = 9.dp
                val rowsVisible = 6
                val availableHeight = (maxHeight - verticalPadding - spacing * (rowsVisible - 1))
                val tileHeight: Dp = (availableHeight / rowsVisible).coerceIn(82.dp, 128.dp)

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 2.dp,
                        bottom = 10.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(mergedTiles, key = { it.id }) { tile ->
                        NeonCyberTile(
                            spec = tile,
                            tileHeight = tileHeight,
                            onClick = { onOpenRoute(tile.route) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NeonCyberTile(
    spec: CyberTileSpec,
    tileHeight: Dp,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(11.dp)
    val iconSize = (tileHeight * 0.54f).coerceIn(44.dp, 58.dp)
    val titleFontSize = when {
        spec.title.length <= 5 -> 16.sp
        spec.title.length <= 7 -> 14.5.sp
        spec.title.length <= 9 -> 13.5.sp
        else -> 12.8.sp
    }

    Box(
        modifier = Modifier
            .height(tileHeight)
            .drawBehind {
                val radiusPx = 12.dp.toPx()
                // Soft outer neon bloom halo for HD crisp OLED pop
                drawRoundRect(
                    color = spec.tint.copy(alpha = 0.16f),
                    topLeft = Offset(-2.5.dp.toPx(), -2.5.dp.toPx()),
                    size = Size(size.width + 5.dp.toPx(), size.height + 5.dp.toPx()),
                    cornerRadius = CornerRadius(radiusPx + 2.dp.toPx(), radiusPx + 2.dp.toPx()),
                    style = Stroke(width = 5.5.dp.toPx())
                )
                drawRoundRect(
                    color = spec.tint.copy(alpha = 0.34f),
                    topLeft = Offset(-1.dp.toPx(), -1.dp.toPx()),
                    size = Size(size.width + 2.dp.toPx(), size.height + 2.dp.toPx()),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = 2.2.dp.toPx())
                )
            }
            .clip(shape)
            .background(
                if (spec.isFrostedRadial) {
                    Brush.radialGradient(
                        colors = listOf(
                            spec.tint.copy(alpha = 0.12f),
                            Color(0xFF06090F).copy(alpha = 0.94f),
                            Color(0xFF030508).copy(alpha = 0.98f)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        colors = listOf(
                            spec.tint.copy(alpha = 0.28f),
                            Color(0xFF070A11).copy(alpha = 0.94f),
                            Color(0xFF05070B).copy(alpha = 0.96f),
                            spec.tint.copy(alpha = 0.19f)
                        )
                    )
                }
            )
            .clickable(onClick = onClick)
            .testTag("tile_${spec.id}")
    ) {
        Surface(
            shape = shape,
            color = Color.Transparent,
            border = BorderStroke(
                width = if (spec.isFrostedRadial) 1.dp else 1.6.dp,
                color = lerp(spec.tint, Color.White, 0.22f).copy(alpha = if (spec.isFrostedRadial) 0.78f else 0.96f)
            ),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        // Crisp top glass specular sheen line
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.42f),
                                    Color.Transparent
                                )
                            ),
                            start = Offset(10.dp.toPx(), 1.5.dp.toPx()),
                            end = Offset(size.width - 10.dp.toPx(), 1.5.dp.toPx()),
                            strokeWidth = 1.dp.toPx()
                        )
                        // Subtle top-left corner cyber tick
                        val tick = 7.dp.toPx()
                        val pad = 4.dp.toPx()
                        val tickColor = spec.tint.copy(alpha = 0.65f)
                        drawLine(tickColor, Offset(pad, pad), Offset(pad + tick, pad), 1.2.dp.toPx())
                        drawLine(tickColor, Offset(pad, pad), Offset(pad, pad + tick), 1.2.dp.toPx())
                    }
                    .padding(horizontal = 3.dp, vertical = 4.dp)
            ) {
                // Top-right bracketed monospace status tag
                Text(
                    text = spec.tag,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 8.sp,
                    letterSpacing = 0.2.sp,
                    color = lerp(spec.tint, Color.White, 0.35f),
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 3.dp, top = 1.dp)
                )

                // Large centered HD glowing icon (supports custom distro vector silhouettes)
                val iconTint = lerp(spec.tint, Color.White, 0.34f)
                val iconModifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 2.dp, bottom = 14.dp)
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    spec.tint.copy(alpha = 0.58f),
                                    spec.tint.copy(alpha = 0.16f),
                                    Color.Transparent
                                )
                            ),
                            radius = size.minDimension * 0.72f
                        )
                    }
                    .size(iconSize)
                if (spec.customIcon != null) {
                    spec.customIcon.invoke(iconModifier, iconTint)
                } else {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = spec.title,
                        tint = iconTint,
                        modifier = iconModifier
                    )
                }

                // Bold crisp title sized generously to fill the bottom of the tile
                Text(
                    text = spec.title,
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = titleFontSize,
                    letterSpacing = 0.sp,
                    color = Color(0xFFFFFFFF),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun HexCyberHudFrame(
    isTalking: Boolean,
    pulse: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = size.minDimension * 0.46f
        val innerR = size.minDimension * 0.405f

        val emerald = Color(0xFF00FF85)
        val crimson = Color(0xFFFF2442)
        val primary = if (isTalking) emerald else crimson
        val secondary = if (isTalking) Color(0xFF00E5FF) else emerald

        fun hexPath(radius: Float): Path {
            val p = Path()
            for (i in 0 until 6) {
                val angleRad = (60.0 * i - 90.0) * PI / 180.0
                val x = cx + (radius * cos(angleRad)).toFloat()
                val y = cy + (radius * sin(angleRad)).toFloat()
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            return p
        }

        // Ambient emerald/crimson radial glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primary.copy(alpha = (0.34f + pulse * 0.24f).coerceIn(0f, 1f)),
                    secondary.copy(alpha = 0.12f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = size.minDimension * 0.54f
            ),
            center = Offset(cx, cy),
            radius = size.minDimension * 0.54f
        )

        // Outer neon hex frame (soft bloom + crisp core)
        val outerHex = hexPath(outerR)
        drawPath(
            path = outerHex,
            color = primary.copy(alpha = (0.38f + pulse * 0.34f).coerceIn(0f, 1f)),
            style = Stroke(width = 6.5.dp.toPx(), join = StrokeJoin.Round)
        )
        drawPath(
            path = outerHex,
            color = lerp(primary, Color.White, 0.22f).copy(alpha = (0.82f + pulse * 0.18f).coerceIn(0f, 1f)),
            style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round)
        )

        // Inner counter-colored hex frame
        val innerHex = hexPath(innerR)
        drawPath(
            path = innerHex,
            color = lerp(secondary, Color.White, 0.15f).copy(alpha = (0.52f + pulse * 0.30f).coerceIn(0f, 1f)),
            style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round)
        )

        // Side cyber bracket wings
        val wingColor = lerp(secondary, Color.White, 0.20f).copy(alpha = 0.9f)
        val strokeW = 1.8.dp.toPx()
        // Left wing
        drawLine(wingColor, Offset(cx - outerR, cy), Offset(cx - outerR - 8.dp.toPx(), cy), strokeW, StrokeCap.Round)
        drawLine(wingColor, Offset(cx - outerR - 8.dp.toPx(), cy), Offset(cx - outerR - 12.dp.toPx(), cy - 5.dp.toPx()), strokeW, StrokeCap.Round)
        drawLine(wingColor, Offset(cx - outerR - 8.dp.toPx(), cy), Offset(cx - outerR - 12.dp.toPx(), cy + 5.dp.toPx()), strokeW, StrokeCap.Round)
        // Right wing
        drawLine(wingColor, Offset(cx + outerR, cy), Offset(cx + outerR + 8.dp.toPx(), cy), strokeW, StrokeCap.Round)
        drawLine(wingColor, Offset(cx + outerR + 8.dp.toPx(), cy), Offset(cx + outerR + 12.dp.toPx(), cy - 5.dp.toPx()), strokeW, StrokeCap.Round)
        drawLine(wingColor, Offset(cx + outerR + 8.dp.toPx(), cy), Offset(cx + outerR + 12.dp.toPx(), cy + 5.dp.toPx()), strokeW, StrokeCap.Round)

        // Crisp glowing corner nodes
        for (i in 0 until 6) {
            val angleRad = (60.0 * i - 90.0) * PI / 180.0
            val x = cx + (outerR * cos(angleRad)).toFloat()
            val y = cy + (outerR * sin(angleRad)).toFloat()
            drawCircle(color = primary.copy(alpha = 0.55f), radius = 3.8.dp.toPx(), center = Offset(x, y))
            drawCircle(color = Color.White.copy(alpha = 0.92f), radius = 1.9.dp.toPx(), center = Offset(x, y))
        }
    }
}
