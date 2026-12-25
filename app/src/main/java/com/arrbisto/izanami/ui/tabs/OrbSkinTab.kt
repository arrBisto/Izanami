package com.arrbisto.izanami.ui.tabs

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.AgentVisualState
import com.arrbisto.izanami.jni.AvatarDisplayMode
import com.arrbisto.izanami.jni.CustomAvatarSkin
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.SpeechBubbleStyle
import com.arrbisto.izanami.ui.theme.AvatarBitmapCache
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiAvatarCanvas
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.IzanamiSpeechBubble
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
    val customSkins by NativeIzanamiBridge.customSkins.collectAsStateWithLifecycle()
    val activeCustomSkinId by NativeIzanamiBridge.activeCustomSkinId.collectAsStateWithLifecycle()
    val bubbleStyle by NativeIzanamiBridge.speechBubbleStyle.collectAsStateWithLifecycle()
    val anchors = NativeIzanamiBridge.avatarGetAnchors(mode)

    var previewTalking by remember { mutableStateOf(true) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var newSkinName by remember { mutableStateOf("") }

    val activeCustomSkin = customSkins.firstOrNull { it.id == activeCustomSkinId }

    val isLiveTalking = previewTalking ||
        speech.isNotBlank() ||
        morph.mouthEnergy > 0.05f ||
        telemetry.state == AgentVisualState.THINKING ||
        telemetry.state == AgentVisualState.ACTING

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            newSkinName = "Character ${customSkins.size + 1}"
            pendingImportUri = uri
        }
    }

    // Name & save dialog for newly picked custom character skin
    pendingImportUri?.let { pickedUri ->
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            containerColor = Color(0xFF0C1018),
            title = { Text("Save Custom Character", color = IzanamiPalette.Cyan) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Give this character a name so you can swap it in anytime. Standard Izanami brand skins stay saved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = IzanamiPalette.TextSecondary
                    )
                    OutlinedTextField(
                        value = newSkinName,
                        onValueChange = { newSkinName = it },
                        singleLine = true,
                        label = { Text("Character Name") },
                        modifier = Modifier.fillMaxWidth().testTag("custom_skin_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val nameToSave = newSkinName.trim().ifEmpty { "Character ${customSkins.size + 1}" }
                        pendingImportUri = null
                        scope.launch {
                            AvatarBitmapCache.saveCustomSkinFromUri(context, pickedUri, nameToSave)?.let { skin ->
                                NativeIzanamiBridge.addCustomSkin(skin, selectNow = true)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Cyan, contentColor = Color.Black),
                    modifier = Modifier.testTag("custom_skin_save_confirm")
                ) {
                    Text("Save & Use")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportUri = null }) {
                    Text("Cancel", color = IzanamiPalette.TextSecondary)
                }
            }
        )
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
                        text = "Izanami brand, custom characters & speech bubbles",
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

            // Live stage preview showing active bot skin + active minimized speech bubble
            GlassPanel(
                tint = if (isLiveTalking) IzanamiPalette.Emerald else IzanamiPalette.Cyan,
                cornerRadius = 16,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier.size(
                                width = if (mode == AvatarDisplayMode.FULL_BODY) 108.dp else 104.dp,
                                height = if (mode == AvatarDisplayMode.FULL_BODY) 146.dp else 104.dp
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            IzanamiAvatarCanvas(
                                mode = mode,
                                morph = if (previewTalking) {
                                    morph.copy(
                                        visemeAh = 0.42f,
                                        visemeEe = 0.25f,
                                        browTilt = 0.22f,
                                        headTiltDeg = 2.4f,
                                        eyeGlow = 0.95f
                                    )
                                } else morph,
                                anchors = anchors,
                                isTalkingOverride = isLiveTalking,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        IzanamiSpeechBubble(
                            text = if (isLiveTalking) "Ready whenever you are!" else "Standing by in orb mode.",
                            style = bubbleStyle,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (activeCustomSkin != null) {
                                "Active: ${activeCustomSkin.name} (${mode.label})"
                            } else {
                                "Active: Izanami Brand (${mode.label})"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = IzanamiPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { previewTalking = !previewTalking },
                            modifier = Modifier.testTag("orb_skin_toggle_glow")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = if (previewTalking) IzanamiPalette.Emerald else IzanamiPalette.Crimson,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (previewTalking) "Show Idle" else "Show Talk",
                                color = if (previewTalking) IzanamiPalette.Emerald else IzanamiPalette.Crimson,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Section 1: Standard built-in Izanami Brand skins
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("IZANAMI BRAND", style = MaterialTheme.typography.titleSmall, color = IzanamiPalette.Emerald)
                Text("[STANDARD]", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val specs = listOf(
                    Triple(AvatarDisplayMode.ORB, IzanamiPalette.Emerald, "[ORB]"),
                    Triple(AvatarDisplayMode.BUST, IzanamiPalette.Cyan, "[BUST]"),
                    Triple(AvatarDisplayMode.FULL_BODY, IzanamiPalette.Magenta, "[BODY]")
                )
                specs.forEach { (skinMode, tint, tag) ->
                    val selected = activeCustomSkinId == null && mode == skinMode
                    val shape = RoundedCornerShape(12.dp)
                    Surface(
                        shape = shape,
                        color = tint.copy(alpha = if (selected) 0.20f else 0.08f),
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) tint else tint.copy(alpha = 0.42f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(142.dp)
                            .clickable {
                                NativeIzanamiBridge.selectCustomSkin(null)
                                NativeIzanamiBridge.avatarSetMode(skinMode)
                            }
                            .testTag("orb_skin_card_${skinMode.name.lowercase()}")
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
                                    Icon(Icons.Filled.CheckCircle, "Selected", tint = tint, modifier = Modifier.size(16.dp))
                                } else {
                                    Spacer(modifier = Modifier.size(16.dp))
                                }
                                Text(tag, style = MaterialTheme.typography.labelMedium, color = tint)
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
                                    useBrandOnly = true,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Text(
                                text = skinMode.label.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Section 2: Saved Custom Characters library (never overwrites Izanami Brand!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("CUSTOM CHARACTERS", style = MaterialTheme.typography.titleSmall, color = IzanamiPalette.Cyan)
                Text("[${customSkins.size} SAVED]", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Cyan)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // + Add Character card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = IzanamiPalette.Cyan.copy(alpha = 0.12f),
                    border = BorderStroke(1.5.dp, IzanamiPalette.Cyan.copy(alpha = 0.72f)),
                    modifier = Modifier
                        .size(width = 108.dp, height = 136.dp)
                        .clickable {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        .testTag("orb_skin_import_button")
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddPhotoAlternate,
                            contentDescription = "Add custom character",
                            tint = IzanamiPalette.Cyan,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "ADD\nCHARACTER",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                customSkins.forEach { skin ->
                    CustomSkinSavedCard(
                        skin = skin,
                        selected = activeCustomSkinId == skin.id,
                        onSelect = { NativeIzanamiBridge.selectCustomSkin(skin.id) },
                        onDelete = {
                            AvatarBitmapCache.evictCustomSkin(skin.id)
                            NativeIzanamiBridge.deleteCustomSkin(skin.id)
                        }
                    )
                }
            }

            // Section 3: Speech Bubble Skin settings (for minimized Orb mode)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SPEECH BUBBLE SKIN", style = MaterialTheme.typography.titleSmall, color = IzanamiPalette.Gold)
                Text(bubbleStyle.tag, style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Gold)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpeechBubbleStyle.entries.forEach { style ->
                    val selected = bubbleStyle == style
                    val accent = when (style) {
                        SpeechBubbleStyle.CYBER_GLASS -> IzanamiPalette.Emerald
                        SpeechBubbleStyle.NEON_HUD -> IzanamiPalette.Cyan
                        SpeechBubbleStyle.COMIC_CLASSIC -> Color(0xFFF5F1E3)
                        SpeechBubbleStyle.CRIMSON_AURA -> IzanamiPalette.Crimson
                        SpeechBubbleStyle.MINIMAL_PILL -> Color(0xFFB4C5D4)
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = if (selected) 0.22f else 0.08f),
                        border = BorderStroke(if (selected) 2.dp else 1.dp, accent.copy(alpha = if (selected) 0.95f else 0.45f)),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable { NativeIzanamiBridge.setSpeechBubbleStyle(style) }
                            .testTag("bubble_style_${style.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (selected) {
                                Icon(Icons.Filled.CheckCircle, null, tint = accent, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = style.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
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

@Composable
private fun CustomSkinSavedCard(
    skin: CustomAvatarSkin,
    selected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    var bmp by remember(skin.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(skin.id) {
        bmp = AvatarBitmapCache.getCustomSkinBitmap(skin)
    }
    val tint = if (selected) IzanamiPalette.Emerald else IzanamiPalette.Cyan

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = if (selected) 0.20f else 0.08f),
        border = BorderStroke(if (selected) 2.dp else 1.dp, tint.copy(alpha = if (selected) 0.95f else 0.42f)),
        modifier = Modifier
            .size(width = 108.dp, height = 136.dp)
            .clickable(onClick = onSelect)
            .testTag("custom_skin_card_${skin.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selected) {
                        Icon(Icons.Filled.CheckCircle, "Selected", tint = tint, modifier = Modifier.size(16.dp))
                    } else {
                        Spacer(modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.size(20.dp))
                }
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF06090E)),
                    contentAlignment = Alignment.Center
                ) {
                    bmp?.let {
                        Image(
                            bitmap = it,
                            contentDescription = skin.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Text(
                    text = skin.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .testTag("custom_skin_delete_${skin.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete ${skin.name}",
                    tint = IzanamiPalette.Crimson.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
