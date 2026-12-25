package com.arrbisto.izanami.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class DistroVisualSpec(
    val id: String,
    val displayName: String,
    val badge: String,
    val accent: Color,
    val isInstalled: Boolean
)

/**
 * Maps an installed proot distro ID (or null when no rootfs is installed yet)
 * to its badge label and AMOLED accent tint.
 */
fun resolveDistroVisual(installedDistroId: String?): DistroVisualSpec = when (installedDistroId?.lowercase()) {
    "kali" -> DistroVisualSpec(
        id = "kali",
        displayName = "Kali Linux",
        badge = "[KALI]",
        accent = Color(0xFF00B0FF),
        isInstalled = true
    )
    "ubuntu" -> DistroVisualSpec(
        id = "ubuntu",
        displayName = "Ubuntu 24.04",
        badge = "[UBUNTU]",
        accent = Color(0xFFFF6D00),
        isInstalled = true
    )
    "debian" -> DistroVisualSpec(
        id = "debian",
        displayName = "Debian 12",
        badge = "[DEBIAN]",
        accent = Color(0xFFFF1744),
        isInstalled = true
    )
    "arch" -> DistroVisualSpec(
        id = "arch",
        displayName = "Arch Linux ARM",
        badge = "[ARCH]",
        accent = Color(0xFF40C4FF),
        isInstalled = true
    )
    "alpine" -> DistroVisualSpec(
        id = "alpine",
        displayName = "Alpine Linux",
        badge = "[ALPINE]",
        accent = Color(0xFF1DE9B6),
        isInstalled = true
    )
    else -> DistroVisualSpec(
        id = "setup",
        displayName = "Sandbox Setup",
        badge = "[SETUP]",
        accent = Color(0xFF00E676),
        isInstalled = false
    )
}

/**
 * Crisp custom vector icons for each supported Linux distro sandbox:
 * Kali dragon silhouette, Ubuntu Circle-of-Friends, Debian swirl,
 * Arch peak, Alpine mountain, and default >_ terminal prompt.
 */
@Composable
fun DistroVectorIcon(
    distroId: String?,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = size.minDimension
        val cx = w / 2f
        val cy = h / 2f

        when (distroId?.lowercase()) {
            "kali" -> {
                // Stylized Kali dragon silhouette (sweeping spine, raised wing, arched neck & snout)
                val dragon = Path().apply {
                    // Tail tip sweeping lower-right -> lower-left spine
                    moveTo(cx + s * 0.36f, cy + s * 0.34f)
                    cubicTo(
                        cx + s * 0.14f, cy + s * 0.42f,
                        cx - s * 0.18f, cy + s * 0.32f,
                        cx - s * 0.30f, cy + s * 0.10f
                    )
                    // Back curve up to upper wing crest
                    cubicTo(
                        cx - s * 0.38f, cy - s * 0.06f,
                        cx - s * 0.30f, cy - s * 0.28f,
                        cx - s * 0.08f, cy - s * 0.38f
                    )
                    // Swept dragon horn / wing notch
                    lineTo(cx - s * 0.02f, cy - s * 0.24f)
                    cubicTo(
                        cx + s * 0.08f, cy - s * 0.36f,
                        cx + s * 0.26f, cy - s * 0.36f,
                        cx + s * 0.38f, cy - s * 0.20f
                    )
                    // Sharp snout & jaw
                    lineTo(cx + s * 0.22f, cy - s * 0.16f)
                    lineTo(cx + s * 0.30f, cy - s * 0.06f)
                    cubicTo(
                        cx + s * 0.14f, cy - s * 0.08f,
                        cx + s * 0.02f, cy - s * 0.02f,
                        cx - s * 0.04f, cy + s * 0.08f
                    )
                    // Inner belly swoosh curving back toward tail
                    cubicTo(
                        cx - s * 0.10f, cy + s * 0.20f,
                        cx + s * 0.08f, cy + s * 0.28f,
                        cx + s * 0.28f, cy + s * 0.22f
                    )
                    lineTo(cx + s * 0.36f, cy + s * 0.34f)
                    close()
                }
                drawPath(path = dragon, color = tint.copy(alpha = 0.24f))
                drawPath(
                    path = dragon,
                    color = tint,
                    style = Stroke(width = s * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                // Inner wing slash detail
                val wingSlash = Path().apply {
                    moveTo(cx - s * 0.20f, cy + s * 0.04f)
                    cubicTo(
                        cx - s * 0.18f, cy - s * 0.12f,
                        cx - s * 0.04f, cy - s * 0.18f,
                        cx + s * 0.12f, cy - s * 0.14f
                    )
                }
                drawPath(
                    path = wingSlash,
                    color = tint,
                    style = Stroke(width = s * 0.045f, cap = StrokeCap.Round)
                )
                // Eye highlight dot
                drawCircle(
                    color = Color.White,
                    radius = s * 0.036f,
                    center = Offset(cx + s * 0.16f, cy - s * 0.22f)
                )
            }

            "ubuntu" -> {
                // Ubuntu Circle-of-Friends: 3 segmented arcs + 3 circular friend nodes
                val ringR = s * 0.27f
                val strokeW = s * 0.085f
                val topLeft = Offset(cx - ringR, cy - ringR)
                val arcSize = Size(ringR * 2f, ringR * 2f)
                for (i in 0 until 3) {
                    val startAngle = i * 120f + 22f
                    drawArc(
                        color = tint,
                        startAngle = startAngle,
                        sweepAngle = 76f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                    )
                }
                for (i in 0 until 3) {
                    val rad = (i * 120.0 - 90.0 + 30.0) * PI / 180.0
                    val nx = cx + (ringR * 1.18f * cos(rad)).toFloat()
                    val ny = cy + (ringR * 1.18f * sin(rad)).toFloat()
                    drawCircle(color = Color(0xFF06090F), radius = s * 0.105f, center = Offset(nx, ny))
                    drawCircle(color = tint, radius = s * 0.078f, center = Offset(nx, ny))
                }
            }

            "debian" -> {
                // Debian iconic open spiral swirl
                val swirl = Path().apply {
                    val turns = 2.15f
                    val steps = 64
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps.toFloat()
                        val angle = (-PI * 0.72 + t * turns * 2.0 * PI)
                        val radius = s * (0.38f * (1f - t * 0.80f))
                        val x = cx + (radius * cos(angle)).toFloat()
                        val y = cy + (radius * sin(angle)).toFloat() - s * 0.02f
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                // Trailing curl tail downwards
                val tail = Path().apply {
                    moveTo(cx - s * 0.28f, cy + s * 0.18f)
                    cubicTo(
                        cx - s * 0.22f, cy + s * 0.36f,
                        cx - s * 0.02f, cy + s * 0.44f,
                        cx + s * 0.14f, cy + s * 0.38f
                    )
                }
                drawPath(
                    path = swirl,
                    color = tint,
                    style = Stroke(width = s * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = tail,
                    color = tint.copy(alpha = 0.82f),
                    style = Stroke(width = s * 0.055f, cap = StrokeCap.Round)
                )
            }

            "arch" -> {
                // Arch Linux sharp iconic peak with concave bottom arch & inner notch
                val peak = Path().apply {
                    moveTo(cx, cy - s * 0.38f)
                    lineTo(cx + s * 0.36f, cy + s * 0.36f)
                    quadraticTo(cx + s * 0.18f, cy + s * 0.22f, cx + s * 0.11f, cy + s * 0.26f)
                    quadraticTo(cx + s * 0.12f, cy + s * 0.02f, cx, cy + s * 0.02f)
                    quadraticTo(cx - s * 0.12f, cy + s * 0.02f, cx - s * 0.11f, cy + s * 0.26f)
                    quadraticTo(cx - s * 0.18f, cy + s * 0.22f, cx - s * 0.36f, cy + s * 0.36f)
                    close()
                }
                drawPath(path = peak, color = tint.copy(alpha = 0.26f))
                drawPath(
                    path = peak,
                    color = tint,
                    style = Stroke(width = s * 0.062f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                // Signature side cut notch on left slope
                drawLine(
                    color = Color(0xFF06090F),
                    start = Offset(cx - s * 0.22f, cy - s * 0.02f),
                    end = Offset(cx - s * 0.08f, cy + s * 0.05f),
                    strokeWidth = s * 0.055f,
                    cap = StrokeCap.Round
                )
            }

            "alpine" -> {
                // Alpine double-peak mountain silhouette inside a clean hexagonal shield
                val hex = Path().apply {
                    for (i in 0 until 6) {
                        val rad = (60.0 * i - 90.0) * PI / 180.0
                        val x = cx + (s * 0.39f * cos(rad)).toFloat()
                        val y = cy + (s * 0.39f * sin(rad)).toFloat()
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                drawPath(path = hex, color = tint.copy(alpha = 0.16f))
                drawPath(
                    path = hex,
                    color = tint,
                    style = Stroke(width = s * 0.052f, join = StrokeJoin.Round)
                )
                val peaks = Path().apply {
                    moveTo(cx - s * 0.27f, cy + s * 0.16f)
                    lineTo(cx - s * 0.08f, cy - s * 0.14f)
                    lineTo(cx + s * 0.04f, cy + s * 0.04f)
                    lineTo(cx + s * 0.14f, cy - s * 0.08f)
                    lineTo(cx + s * 0.28f, cy + s * 0.16f)
                }
                drawPath(
                    path = peaks,
                    color = tint,
                    style = Stroke(width = s * 0.068f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            else -> {
                // Default >_ terminal prompt icon for setup / not-yet-installed state
                drawRoundRect(
                    color = tint.copy(alpha = 0.14f),
                    topLeft = Offset(cx - s * 0.36f, cy - s * 0.30f),
                    size = Size(s * 0.72f, s * 0.60f),
                    cornerRadius = CornerRadius(s * 0.10f, s * 0.10f)
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(cx - s * 0.36f, cy - s * 0.30f),
                    size = Size(s * 0.72f, s * 0.60f),
                    cornerRadius = CornerRadius(s * 0.10f, s * 0.10f),
                    style = Stroke(width = s * 0.055f)
                )
                val chevron = Path().apply {
                    moveTo(cx - s * 0.20f, cy - s * 0.12f)
                    lineTo(cx - s * 0.04f, cy)
                    lineTo(cx - s * 0.20f, cy + s * 0.12f)
                }
                drawPath(
                    path = chevron,
                    color = tint,
                    style = Stroke(width = s * 0.068f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawLine(
                    color = tint,
                    start = Offset(cx + s * 0.04f, cy + s * 0.12f),
                    end = Offset(cx + s * 0.22f, cy + s * 0.12f),
                    strokeWidth = s * 0.068f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
