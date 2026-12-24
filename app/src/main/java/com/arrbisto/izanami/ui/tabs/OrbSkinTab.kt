package com.arrbisto.izanami.ui.tabs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.AgentVisualState
import com.arrbisto.izanami.jni.AvatarDisplayMode
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.AvatarBitmapCache
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiAvatarCanvas
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import kotlinx.coroutines.launch

@Composable
fun OrbSkinTab(
    onOpenAnchorStudio: () -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mode by NativeIzanamiBridge.avatarMode.collectAsStateWithLifecycle()
    val morph by NativeIzanamiBridge.avatarMorph.collectAsStateWithLifecycle()
    val speech by NativeIzanamiBridge.streamingSpeech.collectAsStateWithLifecycle()
    val telemetry by NativeIzanamiBridge.telemetry.collectAsStateWithLifecycle()
    val anchors = NativeIzanamiBridge.avatarGetAnchors(mode)

    var previewTalking by remember { mutableStateOf(false) }
    var customBmp by remember(mode) { mutableStateOf<ImageBitmap?>(null) }

    val isLiveTalking = previewTalking ||
        speech.isNotBlank() ||
        morph.jawOpen > 0.05f ||
        telemetry.state == AgentVisualState.THINKING ||
        telemetry.state == AgentVisualState.ACTING

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                customBmp = AvatarBitmapCache.setCustomFromUri(context, mode, uri)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "ORB SKIN",
                        style = MaterialTheme.typography.headlineSmall,
                        color = IzanamiPalette.Cyan
                    )
                    Text(
                        text = "Choose how your floating bot & hero icon appear",
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = (if (isLiveTalking) IzanamiPalette.Emerald else IzanamiPalette.Crimson).copy(alpha = 0.16f),
                    border = BorderStroke(
                        1.dp,
                        (if (isLiveTalking) IzanamiPalette.Emerald else IzanamiPalette.Crimson).copy(alpha = 0.7f)
                    )
                ) {
                    Text(
                        text = if (isLiveTalking) "[TALKING]" else "[IDLE]",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isLiveTalking) IzanamiPalette.Emerald else IzanamiPalette.Crimson,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Large live stage preview of the selected skin
            GlassPanel(
                tint = if (isLiveTalking) IzanamiPalette.Emerald else IzanamiPalette.Cyan,
                cornerRadius = 16,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        IzanamiAvatarCanvas(
                            mode = mode,
                            morph = if (previewTalking) morph.copy(jawOpen = 0.55f, eyeGlow = 0.95f) else morph,
                            anchors = anchors,
                            overrideBitmap = customBmp,
                            isTalkingOverride = isLiveTalking,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = when (mode) {
                            AvatarDisplayMode.ORB -> "Active Skin: Orb • Green ring when talking, red when idle"
                            AvatarDisplayMode.BUST -> "Active Skin: Bust • Unclipped portrait cutout"
                            AvatarDisplayMode.FULL_BODY -> "Active Skin: Full Body • Full character cutout"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // 3 skin cards: ORB / BUST / FULL BODY
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val specs = listOf(
                    Triple(AvatarDisplayMode.ORB, IzanamiPalette.Emerald, "[DEFAULT]"),
                    Triple(AvatarDisplayMode.BUST, IzanamiPalette.Cyan, "[SKIN]"),
                    Triple(AvatarDisplayMode.FULL_BODY, IzanamiPalette.Magenta, "[SKIN]")
                )
                specs.forEach { (skinMode, tint, tag) ->
                    val selected = mode == skinMode
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(146.dp)
                            .clip(shape)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        tint.copy(alpha = if (selected) 0.24f else 0.08f),
                                        Color(0xFF06090F)
                                    )
                                )
                            )
                            .clickable { NativeIzanamiBridge.avatarSetMode(skinMode) }
                            .testTag("orb_skin_card_${skinMode.name.lowercase()}")
                    ) {
                        Surface(
                            shape = shape,
                            color = Color.Transparent,
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) tint else tint.copy(alpha = 0.42f)
                            ),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = tint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.size(16.dp))
                                    }
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tint.copy(alpha = 0.9f)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .then(if (skinMode == AvatarDisplayMode.ORB) Modifier.clip(CircleShape) else Modifier),
                                    contentAlignment = Alignment.Center
                                ) {
                                    IzanamiAvatarCanvas(
                                        mode = skinMode,
                                        morph = morph,
                                        anchors = NativeIzanamiBridge.avatarGetAnchors(skinMode),
                                        isTalkingOverride = isLiveTalking,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Text(
                                    text = skinMode.label.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else IzanamiPalette.TextPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Glow preview toggle & voice test
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { previewTalking = !previewTalking },
                    border = BorderStroke(1.dp, if (previewTalking) IzanamiPalette.Emerald else IzanamiPalette.Crimson),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("orb_skin_toggle_glow")
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = if (previewTalking) IzanamiPalette.Emerald else IzanamiPalette.Crimson,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (previewTalking) "Show Idle Red" else "Show Talk Green",
                        color = if (previewTalking) IzanamiPalette.Emerald else IzanamiPalette.Crimson,
                        maxLines = 1
                    )
                }
                Button(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = IzanamiPalette.Cyan,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("orb_skin_import_button")
                ) {
                    Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Custom Skin", maxLines = 1)
                }
            }

            OutlinedButton(
                onClick = onOpenAnchorStudio,
                border = BorderStroke(1.dp, IzanamiPalette.Magenta.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("orb_skin_open_studio")
            ) {
                Icon(Icons.Filled.Tune, contentDescription = null, tint = IzanamiPalette.Magenta, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open Bot Studio (Lip-Sync & Voice)", color = IzanamiPalette.Magenta)
            }
        }

        PersistentHomeBackBar("Orb Skin", IzanamiPalette.Cyan, onBack, onHome)
    }
}
