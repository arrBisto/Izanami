package com.arrbisto.izanami.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.AgentVisualState
import com.arrbisto.izanami.jni.AvatarAnchors
import com.arrbisto.izanami.jni.AvatarDisplayMode
import com.arrbisto.izanami.jni.AvatarMorph
import com.arrbisto.izanami.jni.CustomAvatarSkin
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.SpeechBubbleStyle
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object IzanamiPalette {
    val AmoledBlack = Color(0xFF000000)
    val GlassSurface = Color(0xFF0A0C10)
    val Emerald = Color(0xFF00E676)
    val Crimson = Color(0xFFFF1744)
    val Cyan = Color(0xFF00E5FF)
    val Lime = Color(0xFFAEEA00)
    val Teal = Color(0xFF1DE9B6)
    val Orange = Color(0xFFFF6D00)
    val Ruby = Color(0xFFD50000)
    val Magenta = Color(0xFFF50057)
    val Gold = Color(0xFFFFD600)
    val Violet = Color(0xFFAA00FF)
    val Cobalt = Color(0xFF2979FF)
    val Indigo = Color(0xFF3D5AFE)
    val Slate = Color(0xFF78909C)
    val TextPrimary = Color(0xFFF2F5F8)
    val TextSecondary = Color(0xFF9EA7B3)
    val BorderSpec = Color(0x33FFFFFF)
}

val SpaceGroteskFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val IzanamiTypography = Typography(
    displaySmall = TextStyle(fontFamily = SpaceGroteskFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 32.sp, color = IzanamiPalette.TextPrimary),
    headlineSmall = TextStyle(fontFamily = SpaceGroteskFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 26.sp, color = IzanamiPalette.TextPrimary),
    titleMedium = TextStyle(fontFamily = SpaceGroteskFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp, color = IzanamiPalette.TextPrimary),
    titleSmall = TextStyle(fontFamily = SpaceGroteskFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp, color = IzanamiPalette.TextPrimary),
    bodyMedium = TextStyle(fontFamily = SpaceGroteskFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, color = IzanamiPalette.TextPrimary),
    bodySmall = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp, color = IzanamiPalette.TextSecondary),
    labelMedium = TextStyle(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, color = IzanamiPalette.TextPrimary)
)

private val IzanamiDarkScheme = darkColorScheme(
    primary = IzanamiPalette.Emerald,
    secondary = IzanamiPalette.Cyan,
    tertiary = IzanamiPalette.Crimson,
    background = IzanamiPalette.AmoledBlack,
    surface = IzanamiPalette.GlassSurface,
    surfaceVariant = Color(0xFF12161E),
    onPrimary = Color(0xFF000000),
    onSecondary = Color(0xFF000000),
    onBackground = IzanamiPalette.TextPrimary,
    onSurface = IzanamiPalette.TextPrimary,
    onSurfaceVariant = IzanamiPalette.TextSecondary,
    error = IzanamiPalette.Crimson
)

@Composable
fun AmoledGlassTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = IzanamiDarkScheme,
        typography = IzanamiTypography,
        content = content
    )
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    tint: Color = IzanamiPalette.Cyan,
    cornerRadius: Int = 20,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(tint.copy(alpha = 0.12f), Color(0xFF090B0F).copy(alpha = 0.92f))
                )
            )
            .border(BorderStroke(1.dp, tint.copy(alpha = 0.32f)), shape)
    ) {
        content()
    }
}

@Composable
fun GlassTileCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.radialGradient(
                    colors = listOf(tint.copy(alpha = 0.18f), Color(0xFF090B0F).copy(alpha = 0.94f))
                )
            )
            .border(BorderStroke(1.dp, tint.copy(alpha = 0.42f)), shape)
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.18f))
                        .border(1.dp, tint.copy(alpha = 0.50f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = tint,
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (!badge.isNullOrBlank()) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelMedium,
                        color = tint,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(tint.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = IzanamiPalette.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun PersistentHomeBackBar(
    currentTitle: String,
    accent: Color,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xE6000000))
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onBack,
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF101319),
            border = BorderStroke(1.dp, IzanamiPalette.BorderSpec),
            modifier = Modifier
                .height(48.dp)
                .testTag("nav_back_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Back", style = MaterialTheme.typography.titleSmall)
            }
        }

        Text(
            text = currentTitle.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )

        Surface(
            onClick = onHome,
            shape = RoundedCornerShape(24.dp),
            color = accent.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
            modifier = Modifier
                .height(48.dp)
                .testTag("nav_home_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Home,
                    contentDescription = "Home",
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Home", style = MaterialTheme.typography.titleSmall, color = accent)
            }
        }
    }
}

object AvatarBitmapCache {
    private val cache = mutableMapOf<String, ImageBitmap>()

    suspend fun getKeyedDrawable(context: Context, mode: AvatarDisplayMode): ImageBitmap? {
        val effectiveMode = if (mode == AvatarDisplayMode.ORB) AvatarDisplayMode.BUST else mode
        val key = "brand_${effectiveMode.name}"
        cache[key]?.let { return it }
        return withContext(Dispatchers.Default) {
            val resId = when (effectiveMode) {
                AvatarDisplayMode.BUST, AvatarDisplayMode.ORB -> R.drawable.izanami_bust
                AvatarDisplayMode.FULL_BODY -> R.drawable.izanami_full_body
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            val raw = BitmapFactory.decodeResource(context.resources, resId, opts) ?: return@withContext null
            val keyed = NativeIzanamiBridge.avatarKeyCheckerboardBitmap(raw)
            val img = keyed.asImageBitmap()
            cache[key] = img
            img
        }
    }

    suspend fun getCustomSkinBitmap(skin: CustomAvatarSkin): ImageBitmap? {
        val key = "custom_${skin.id}"
        cache[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            val file = File(skin.filePath)
            if (!file.exists()) return@withContext null
            val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return@withContext null
            val img = decoded.asImageBitmap()
            cache[key] = img
            img
        }
    }

    suspend fun saveCustomSkinFromUri(context: Context, uri: Uri, displayName: String): CustomAvatarSkin? {
        return withContext(Dispatchers.IO) {
            val raw: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
            val scaled = if (raw.width > 768) {
                val h = (raw.height * 768f / raw.width).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(raw, 768, h, true)
            } else raw
            val keyed = NativeIzanamiBridge.avatarKeyCheckerboardBitmap(scaled)
            val dir = File(context.filesDir, "custom_skins").apply { mkdirs() }
            val id = UUID.randomUUID().toString().take(8)
            val outFile = File(dir, "skin_$id.png")
            FileOutputStream(outFile).use { fos ->
                keyed.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            cache["custom_$id"] = keyed.asImageBitmap()
            CustomAvatarSkin(
                id = id,
                name = displayName.trim().ifEmpty { "Character" },
                filePath = outFile.absolutePath
            )
        }
    }

    fun evictCustomSkin(skinId: String) {
        cache.remove("custom_$skinId")
    }

    suspend fun setCustomFromUri(context: Context, mode: AvatarDisplayMode, uri: Uri): ImageBitmap? {
        val effectiveMode = if (mode == AvatarDisplayMode.ORB) AvatarDisplayMode.BUST else mode
        return withContext(Dispatchers.Default) {
            val raw: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }
            val scaled = if (raw.width > 768) {
                val h = (raw.height * 768f / raw.width).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(raw, 768, h, true)
            } else raw
            val keyed = NativeIzanamiBridge.avatarKeyCheckerboardBitmap(scaled).asImageBitmap()
            cache["brand_${effectiveMode.name}"] = keyed
            keyed
        }
    }
}

@Composable
fun IzanamiAvatarCanvas(
    mode: AvatarDisplayMode,
    morph: AvatarMorph,
    anchors: AvatarAnchors,
    modifier: Modifier = Modifier,
    overrideBitmap: ImageBitmap? = null,
    isTalkingOverride: Boolean? = null,
    cropPortrait: Boolean = false,
    useBrandOnly: Boolean = false
) {
    val context = LocalContext.current
    val effectiveMode = if (mode == AvatarDisplayMode.ORB) AvatarDisplayMode.BUST else mode
    val activeCustomId by NativeIzanamiBridge.activeCustomSkinId.collectAsStateWithLifecycle()
    val customSkins by NativeIzanamiBridge.customSkins.collectAsStateWithLifecycle()
    val activeCustomSkin = if (!useBrandOnly && overrideBitmap == null && activeCustomId != null) {
        customSkins.firstOrNull { it.id == activeCustomId }
    } else null

    var keyedBitmap by remember(effectiveMode, activeCustomSkin?.id) { mutableStateOf<ImageBitmap?>(null) }
    val morphSpring = remember { spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 620f) }
    val smoothAh by animateFloatAsState(targetValue = morph.visemeAh, animationSpec = morphSpring, label = "v_ah")
    val smoothEe by animateFloatAsState(targetValue = morph.visemeEe, animationSpec = morphSpring, label = "v_ee")
    val smoothOo by animateFloatAsState(targetValue = morph.visemeOo, animationSpec = morphSpring, label = "v_oo")
    val smoothMbp by animateFloatAsState(targetValue = morph.visemeMbp, animationSpec = morphSpring, label = "v_mbp")
    val smoothFv by animateFloatAsState(targetValue = morph.visemeFv, animationSpec = morphSpring, label = "v_fv")
    val smoothBrow by animateFloatAsState(targetValue = morph.browTilt, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f), label = "brow")
    val smoothSquint by animateFloatAsState(targetValue = morph.eyeSquint, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f), label = "squint")
    val smoothTilt by animateFloatAsState(targetValue = morph.headTiltDeg, animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 190f), label = "tilt")
    val smoothGlow by animateFloatAsState(targetValue = morph.eyeGlow, animationSpec = spring(stiffness = 400f), label = "glow")
    val mouthEnergy = maxOf(smoothAh, smoothEe, smoothOo, smoothMbp, smoothFv)

    val streamingSpeech by NativeIzanamiBridge.streamingSpeech.collectAsStateWithLifecycle()
    val telemetry by NativeIzanamiBridge.telemetry.collectAsStateWithLifecycle()
    val isTalking = isTalkingOverride ?: (
        mouthEnergy > 0.05f ||
            streamingSpeech.isNotBlank() ||
            telemetry.state == AgentVisualState.THINKING ||
            telemetry.state == AgentVisualState.ACTING
        )

    LaunchedEffect(effectiveMode, overrideBitmap, activeCustomSkin?.id) {
        keyedBitmap = when {
            overrideBitmap != null -> overrideBitmap
            activeCustomSkin != null -> AvatarBitmapCache.getCustomSkinBitmap(activeCustomSkin)
                ?: AvatarBitmapCache.getKeyedDrawable(context, effectiveMode)
            else -> AvatarBitmapCache.getKeyedDrawable(context, effectiveMode)
        }
    }

    Box(
        modifier = modifier.graphicsLayer { rotationZ = if (mode == AvatarDisplayMode.ORB) smoothTilt * 0.65f else smoothTilt },
        contentAlignment = Alignment.Center
    ) {
        if (mode == AvatarDisplayMode.ORB) {
            // Orb mode renders the bust portrait inside a true circular pulsating neon ring: green glow when talking, red when idle
            val infiniteTransition = rememberInfiniteTransition(label = "orb_neon_pulse")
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
                label = "orb_pulse_alpha"
            )
            val baseColor = if (isTalking) IzanamiPalette.Emerald else IzanamiPalette.Crimson
            val tubeColor = if (isTalking) Color(0xFFB9FFD8) else Color(0xFFFF8A9D)
            val glowStrength = if (isTalking) {
                0.50f + pulse * 0.45f + (mouthEnergy * 0.25f)
            } else {
                0.28f + pulse * 0.22f
            }.coerceIn(0f, 1f)

            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                val diameter = minOf(maxWidth, maxHeight)
                Box(
                    modifier = Modifier.size(diameter),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ringRadius = (size.minDimension / 2f) - 4.dp.toPx()
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    baseColor.copy(alpha = glowStrength * 0.70f),
                                    baseColor.copy(alpha = glowStrength * 0.22f),
                                    Color.Transparent
                                )
                            ),
                            radius = size.minDimension / 2f
                        )
                        drawCircle(
                            color = baseColor.copy(alpha = glowStrength * 0.62f),
                            radius = ringRadius,
                            style = Stroke(width = (if (isTalking) 5.5f + pulse * 2.5f else 3.8f + pulse * 1.2f).dp.toPx())
                        )
                        drawCircle(
                            color = tubeColor.copy(alpha = (0.72f + pulse * 0.28f).coerceIn(0f, 1f)),
                            radius = ringRadius,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                    keyedBitmap?.let { bmp ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF06090E)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bmp,
                                contentDescription = "Izanami orb portrait avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        }
                    }
                }
            }
        } else {
            keyedBitmap?.let { bmp ->
                Image(
                    bitmap = bmp,
                    contentDescription = "Izanami ${mode.label} avatar",
                    contentScale = if (cropPortrait) ContentScale.Crop else ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                // Overlay 60 FPS emerald eye glow + lip-sync mouth deformation on standard Izanami brand skins
                if (activeCustomSkin == null && overrideBitmap == null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val bmpAspect = bmp.width.toFloat() / bmp.height.toFloat()
                    val viewAspect = size.width / size.height
                    val drawW: Float
                    val drawH: Float
                    val offX: Float
                    val offY: Float
                    if (cropPortrait) {
                        if (bmpAspect > viewAspect) {
                            drawH = size.height
                            drawW = size.height * bmpAspect
                            offX = (size.width - drawW) / 2f
                            offY = 0f
                        } else {
                            drawW = size.width
                            drawH = size.width / bmpAspect
                            offX = 0f
                            offY = (size.height - drawH) / 2f
                        }
                    } else {
                        if (bmpAspect > viewAspect) {
                            drawW = size.width
                            drawH = size.width / bmpAspect
                            offX = 0f
                            offY = (size.height - drawH) / 2f
                        } else {
                            drawH = size.height
                            drawW = size.height * bmpAspect
                            offX = (size.width - drawW) / 2f
                            offY = 0f
                        }
                    }

                    // Emerald eye pulse + eyelid squint/blink + brow acting on eye anchors
                    val eyeScale = if (mode == AvatarDisplayMode.BUST) 0.09f else 0.045f
                    val eyeRadius = drawW * eyeScale * (1.0f + (if (smoothSquint < 0.08f && smoothBrow > 0.35f) 0.14f else 0f))
                    val rx = offX + anchors.rightEyeX * drawW
                    val ry = offY + anchors.rightEyeY * drawH
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                IzanamiPalette.Emerald.copy(alpha = smoothGlow * (0.50f * (1f - smoothSquint * 0.45f))),
                                Color.Transparent
                            ),
                            center = Offset(rx, ry),
                            radius = eyeRadius
                        ),
                        radius = eyeRadius,
                        center = Offset(rx, ry)
                    )
                    if (smoothSquint > 0.12f) {
                        val lidW = eyeRadius * 1.15f
                        val lidH = eyeRadius * (0.14f + smoothSquint * 0.58f)
                        drawOval(
                            color = Color(0xFF0A0D14).copy(alpha = (smoothSquint * 0.85f).coerceIn(0f, 0.92f)),
                            topLeft = Offset(rx - lidW / 2f, ry - lidH / 2f),
                            size = Size(lidW, lidH)
                        )
                    }
                    // Expressive brow arc (raises when intrigued/playful, furrows when fierce/sassy)
                    val browY = ry - eyeRadius * (0.72f + smoothBrow * 0.24f)
                    val browTiltPx = eyeRadius * 0.26f * (-smoothBrow)
                    val browPath = Path().apply {
                        moveTo(rx - eyeRadius * 0.52f, browY + browTiltPx)
                        quadraticTo(rx, browY - eyeRadius * (0.10f + maxOf(0f, smoothBrow) * 0.18f), rx + eyeRadius * 0.52f, browY - browTiltPx * 0.7f)
                    }
                    drawPath(
                        path = browPath,
                        color = IzanamiPalette.Emerald.copy(alpha = 0.26f + kotlin.math.abs(smoothBrow) * 0.40f),
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // 5-viseme coarticulated mouth shape: ah, ee, oo, mbp, fv
                    if (mouthEnergy > 0.04f) {
                        val mx = offX + anchors.mouthCenterX * drawW
                        val my = offY + anchors.mouthCenterY * drawH
                        val baseW = drawW * anchors.mouthWidthRatio
                        val baseH = drawH * (if (mode == AvatarDisplayMode.BUST) 0.036f else 0.014f)

                        if (smoothMbp > maxOf(smoothAh, smoothEe, smoothOo, smoothFv) && smoothMbp > 0.22f) {
                            // Closed pressed lips (M / B / P)
                            val lineW = baseW * (0.82f + 0.18f * (1f - smoothMbp))
                            drawLine(
                                color = Color(0xE02A0A14),
                                start = Offset(mx - lineW / 2f, my),
                                end = Offset(mx + lineW / 2f, my),
                                strokeWidth = (2.0f + smoothMbp * 1.4f).dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        } else if (smoothFv > maxOf(smoothAh, smoothEe, smoothOo) && smoothFv > 0.18f) {
                            // Lower-lip tuck (F / V)
                            val fvW = baseW * 0.88f
                            val fvH = baseH * (0.34f + smoothFv * 0.28f)
                            drawOval(
                                color = Color(0xCC280812),
                                topLeft = Offset(mx - fvW / 2f, my - fvH / 2f),
                                size = Size(fvW, fvH)
                            )
                            drawLine(
                                color = Color(0xFFEAE2E8).copy(alpha = (smoothFv * 0.65f).coerceIn(0f, 0.72f)),
                                start = Offset(mx - fvW * 0.28f, my - fvH * 0.10f),
                                end = Offset(mx + fvW * 0.28f, my - fvH * 0.10f),
                                strokeWidth = 1.4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        } else {
                            // Coarticulated vowel blend (AH tall oval / EE wide spread / OO pursed round)
                            val mw = baseW * (
                                0.72f +
                                    smoothEe * 0.66f +
                                    smoothAh * 0.16f -
                                    smoothOo * 0.42f
                                ).coerceIn(0.42f, 1.45f)
                            val mh = baseH * (
                                0.22f +
                                    smoothAh * 1.28f +
                                    smoothOo * 0.78f +
                                    smoothEe * 0.34f
                                ).coerceIn(0.20f, 1.55f)
                            drawOval(
                                color = Color(0xD424070E),
                                topLeft = Offset(mx - mw / 2f, my - mh / 2f),
                                size = Size(mw, mh)
                            )
                            if (smoothEe > 0.32f && mh > 3.dp.toPx()) {
                                // Subtle tooth glint for wide "ee" / smirk smiles
                                drawLine(
                                    color = Color(0xCCF2ECF0).copy(alpha = (smoothEe * 0.42f).coerceIn(0f, 0.46f)),
                                    start = Offset(mx - mw * 0.30f, my - mh * 0.18f),
                                    end = Offset(mx + mw * 0.30f, my - mh * 0.18f),
                                    strokeWidth = 1.2.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                            drawOval(
                                color = IzanamiPalette.Crimson.copy(alpha = 0.58f),
                                topLeft = Offset(mx - mw / 2f, my - mh / 2f),
                                size = Size(mw, mh),
                                style = Stroke(width = 1.2.dp.toPx())
                            )
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
fun IzanamiSpeechBubble(
    text: String,
    style: SpeechBubbleStyle,
    modifier: Modifier = Modifier,
    controls: (@Composable () -> Unit)? = null
) {
    val shape = when (style) {
        SpeechBubbleStyle.CYBER_GLASS -> RoundedCornerShape(16.dp)
        SpeechBubbleStyle.NEON_HUD -> RoundedCornerShape(4.dp)
        SpeechBubbleStyle.COMIC_CLASSIC -> RoundedCornerShape(18.dp)
        SpeechBubbleStyle.CRIMSON_AURA -> RoundedCornerShape(14.dp)
        SpeechBubbleStyle.MINIMAL_PILL -> RoundedCornerShape(22.dp)
    }
    val containerBrush = when (style) {
        SpeechBubbleStyle.CYBER_GLASS -> Brush.verticalGradient(
            colors = listOf(Color(0xEA0C1614), Color(0xF0070B0E))
        )
        SpeechBubbleStyle.NEON_HUD -> Brush.verticalGradient(
            colors = listOf(Color(0xF004121A), Color(0xF503090E))
        )
        SpeechBubbleStyle.COMIC_CLASSIC -> Brush.verticalGradient(
            colors = listOf(Color(0xFFFDFBF4), Color(0xFFEFECE0))
        )
        SpeechBubbleStyle.CRIMSON_AURA -> Brush.verticalGradient(
            colors = listOf(Color(0xF01C070E), Color(0xF50D0408))
        )
        SpeechBubbleStyle.MINIMAL_PILL -> Brush.horizontalGradient(
            colors = listOf(Color(0xE80A0E12), Color(0xE00A0E12))
        )
    }
    val borderStroke = when (style) {
        SpeechBubbleStyle.CYBER_GLASS -> BorderStroke(1.2.dp, IzanamiPalette.Emerald.copy(alpha = 0.72f))
        SpeechBubbleStyle.NEON_HUD -> BorderStroke(1.5.dp, IzanamiPalette.Cyan.copy(alpha = 0.90f))
        SpeechBubbleStyle.COMIC_CLASSIC -> BorderStroke(2.dp, Color(0xFF12161E))
        SpeechBubbleStyle.CRIMSON_AURA -> BorderStroke(1.4.dp, IzanamiPalette.Crimson.copy(alpha = 0.85f))
        SpeechBubbleStyle.MINIMAL_PILL -> BorderStroke(1.dp, IzanamiPalette.BorderSpec)
    }
    val textColor = when (style) {
        SpeechBubbleStyle.COMIC_CLASSIC -> Color(0xFF11151B)
        SpeechBubbleStyle.CRIMSON_AURA -> Color(0xFFFFE6EC)
        SpeechBubbleStyle.NEON_HUD -> Color(0xFFDFF9FF)
        else -> IzanamiPalette.TextPrimary
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(containerBrush)
            .border(borderStroke, shape)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (style == SpeechBubbleStyle.MINIMAL_PILL) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(42.dp)
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(IzanamiPalette.Emerald)
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                if (style == SpeechBubbleStyle.NEON_HUD) {
                    Text(
                        text = "[IZANAMI // TX]",
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = IzanamiPalette.Cyan,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = if (style == SpeechBubbleStyle.COMIC_CLASSIC) SpaceGroteskFamily else JetBrainsMonoFamily,
                        fontWeight = if (style == SpeechBubbleStyle.COMIC_CLASSIC) FontWeight.Medium else FontWeight.Normal,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    ),
                    color = textColor,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
                if (controls != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    controls()
                }
            }
        }
    }
}
