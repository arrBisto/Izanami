package com.arrbisto.izanami.ui.tabs

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.ui.theme.AvatarBitmapCache
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private val SD_MODELS = listOf(
    "stable-diffusion-v1-5-Q4_0.gguf",
    "anything-v5.q4_1.gguf"
)

@Composable
fun ImageGenStudioTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = IzanamiPalette.Violet

    var selectedModel by remember { mutableStateOf(SD_MODELS.first()) }
    var prompt by remember { mutableStateOf("cyberpunk anime portrait, neon emerald glow, dark obsidian background") }
    var negativePrompt by remember { mutableStateOf("blurry, lowres, watermark, extra limbs") }
    var steps by remember { mutableFloatStateOf(20f) }
    var cfgScale by remember { mutableFloatStateOf(7.0f) }
    var isGenerating by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Exclusive stage ready. LLM weights auto-unmap before rendering.") }
    var outputFile by remember { mutableStateOf<File?>(null) }
    var previewBmp by remember { mutableStateOf<ImageBitmap?>(null) }
    val gallery = remember { mutableStateListOf<File>() }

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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Local Image Gen Studio",
                style = MaterialTheme.typography.headlineSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Offline Stable Diffusion (exclusive_stage LIFO RAM guard)",
                style = MaterialTheme.typography.bodySmall,
                color = IzanamiPalette.TextSecondary
            )

            // Model selector
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SD_MODELS.forEach { m ->
                    FilterChip(
                        selected = selectedModel == m,
                        onClick = { selectedModel = m },
                        label = { Text(m.substringBefore(".gguf")) }
                    )
                }
            }

            GlassPanel(tint = accent, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("Prompt") },
                        modifier = Modifier.fillMaxWidth().testTag("imggen_prompt_input"),
                        minLines = 2,
                        maxLines = 4
                    )
                    OutlinedTextField(
                        value = negativePrompt,
                        onValueChange = { negativePrompt = it },
                        label = { Text("Negative Prompt") },
                        modifier = Modifier.fillMaxWidth().testTag("imggen_negative_input"),
                        singleLine = true
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("STEPS", style = MaterialTheme.typography.labelMedium, color = accent, fontFamily = JetBrainsMonoFamily)
                        Text("${steps.roundToInt()}", style = MaterialTheme.typography.titleSmall, color = Color.White, fontFamily = JetBrainsMonoFamily)
                    }
                    Slider(
                        value = steps,
                        onValueChange = { steps = it },
                        valueRange = 8f..40f,
                        colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("CFG SCALE", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Cyan, fontFamily = JetBrainsMonoFamily)
                        Text("${"%.1f".format(cfgScale)}", style = MaterialTheme.typography.titleSmall, color = Color.White, fontFamily = JetBrainsMonoFamily)
                    }
                    Slider(
                        value = cfgScale,
                        onValueChange = { cfgScale = it },
                        valueRange = 2f..14f,
                        colors = SliderDefaults.colors(thumbColor = IzanamiPalette.Cyan, activeTrackColor = IzanamiPalette.Cyan)
                    )
                }
            }

            Button(
                onClick = {
                    if (isGenerating || prompt.isBlank()) return@Button
                    isGenerating = true
                    statusText = "Isolating exclusive_stage & rendering PNG..."
                    scope.launch {
                        val file = withContext(Dispatchers.Default) {
                            NativeIzanamiBridge.generateImageOffline(
                                modelName = selectedModel,
                                prompt = prompt,
                                negativePrompt = negativePrompt,
                                width = 512,
                                height = 512,
                                steps = steps.roundToInt(),
                                cfgScale = cfgScale
                            )
                        }
                        if (file != null && file.exists()) {
                            val bmp = withContext(Dispatchers.IO) {
                                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                            }
                            outputFile = file
                            previewBmp = bmp
                            gallery.add(0, file)
                            statusText = "Saved ${file.name} and unmapped exclusive_stage weights."
                        } else {
                            statusText = "Generation failed — check workspace storage."
                        }
                        isGenerating = false
                    }
                },
                enabled = !isGenerating && prompt.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("imggen_generate_button")
            ) {
                Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isGenerating) "Rendering..." else "Generate Offline PNG", fontWeight = FontWeight.Bold)
            }

            // Output viewer
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0A0E14),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().aspectRatio(1f)
            ) {
                if (previewBmp != null) {
                    Image(
                        bitmap = previewBmp!!,
                        contentDescription = "Generated offline image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Generated PNG preview appears here",
                            style = MaterialTheme.typography.bodySmall,
                            color = IzanamiPalette.TextSecondary
                        )
                    }
                }
            }

            if (outputFile != null) {
                OutlinedButton(
                    onClick = {
                        val file = outputFile ?: return@OutlinedButton
                        scope.launch {
                            val skin = AvatarBitmapCache.saveCustomSkinFromUri(
                                context,
                                Uri.fromFile(file),
                                "SD_${file.nameWithoutExtension.takeLast(4)}"
                            )
                            if (skin != null) {
                                NativeIzanamiBridge.addCustomSkin(skin)
                                NativeIzanamiBridge.selectCustomSkin(skin.id)
                                statusText = "Activated '${skin.name}' as Izanami avatar skin!"
                            }
                        }
                    },
                    border = BorderStroke(1.dp, IzanamiPalette.Emerald),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("imggen_use_skin_button")
                ) {
                    Icon(Icons.Filled.FaceRetouchingNatural, contentDescription = null, tint = IzanamiPalette.Emerald, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Use as Izanami Avatar Skin", color = IzanamiPalette.Emerald, fontWeight = FontWeight.Bold)
                }
            }

            if (gallery.size > 1) {
                Text("RENDER GALLERY (${gallery.size})", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.TextSecondary, fontFamily = JetBrainsMonoFamily)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    gallery.take(10).forEach { f ->
                        FilterChip(
                            selected = outputFile == f,
                            onClick = {
                                scope.launch {
                                    outputFile = f
                                    previewBmp = withContext(Dispatchers.IO) {
                                        BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()
                                    }
                                }
                            },
                            label = { Text(f.nameWithoutExtension.takeLast(8)) }
                        )
                    }
                }
            }

            Text(statusText, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextSecondary, fontFamily = JetBrainsMonoFamily)
            Spacer(Modifier.height(12.dp))
        }

        PersistentHomeBackBar("Image Gen", accent, onBack, onHome)
    }
}
