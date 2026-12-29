package com.arrbisto.izanami.ui.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.RemoteModelProfile
import com.arrbisto.izanami.jni.RemoteProviderType
import com.arrbisto.izanami.jni.ScannedModelItem
import com.arrbisto.izanami.ui.theme.GlassPanel
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelsTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokenStats by NativeIzanamiBridge.tokenStats.collectAsStateWithLifecycle()
    val providerBreakdown by NativeIzanamiBridge.providerBreakdown.collectAsStateWithLifecycle()
    val remoteProfiles by NativeIzanamiBridge.remoteProfiles.collectAsStateWithLifecycle()
    val activeRemoteId by NativeIzanamiBridge.activeRemoteProfileId.collectAsStateWithLifecycle()
    val scanned by NativeIzanamiBridge.scannedModels.collectAsStateWithLifecycle()
    val activeLocal by NativeIzanamiBridge.activeLocalModelState.collectAsStateWithLifecycle()
    val activeLocalMmproj by NativeIzanamiBridge.activeLocalMmprojState.collectAsStateWithLifecycle()
    val defaultHomePath by NativeIzanamiBridge.defaultHomeModelPath.collectAsStateWithLifecycle()
    val defaultHomeMmproj by NativeIzanamiBridge.defaultHomeMmprojPath.collectAsStateWithLifecycle()
    val specializedStatus by NativeIzanamiBridge.specializedTaskStatus.collectAsStateWithLifecycle()
    val persistedFolder by NativeIzanamiBridge.modelsFolderState.collectAsStateWithLifecycle()
    var taskSwapNote by remember { mutableStateOf("") }

    var auditExpanded by remember { mutableStateOf(false) }
    var exportStatus by remember { mutableStateOf("") }
    var showOnline by remember { mutableStateOf(true) }
    var uncensoredOnly by remember { mutableStateOf(false) }

    var folderPath by remember(persistedFolder) { mutableStateOf(persistedFolder) }

    LaunchedEffect(Unit) {
        if (scanned.isEmpty()) {
            val dir = File(folderPath)
            if (dir.exists() && dir.isDirectory) {
                NativeIzanamiBridge.scanAndAutoConnectDefault(folderPath, persistFolder = false)
            }
        }
    }

    var selectedProvider by remember { mutableStateOf(RemoteProviderType.GEMINI) }
    var modelName by remember { mutableStateOf(RemoteProviderType.GEMINI.defaultModel) }
    var vaultKey by remember { mutableStateOf("gemini_api_key") }
    var customName by remember { mutableStateOf("") }
    var customBaseUrl by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        // Combined Online Token Counter banner — tap to expand per-provider audit & CSV/JSON export
        GlassPanel(
            tint = IzanamiPalette.Gold,
            cornerRadius = 16,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { auditExpanded = !auditExpanded }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("models_token_banner_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "COMBINED ONLINE TOKENS",
                                style = MaterialTheme.typography.labelMedium,
                                color = IzanamiPalette.Gold
                            )
                            Icon(
                                imageVector = if (auditExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (auditExpanded) "Collapse audit" else "Expand audit",
                                tint = IzanamiPalette.Gold,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${tokenStats.allTimeTotal}",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "total used",
                                style = MaterialTheme.typography.bodySmall,
                                color = IzanamiPalette.TextSecondary,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                        Text(
                            text = "Session: ${tokenStats.sessionTotal} • Connected: ${remoteProfiles.size} • Tap for breakdown",
                            style = MaterialTheme.typography.bodySmall,
                            color = IzanamiPalette.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { NativeIzanamiBridge.remoteResetSessionTokens() },
                        border = BorderStroke(1.dp, IzanamiPalette.Gold.copy(alpha = 0.55f)),
                        modifier = Modifier.height(48.dp).testTag("models_reset_tokens_button")
                    ) {
                        Text("Reset", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Gold)
                    }
                }

                AnimatedVisibility(visible = auditExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(color = IzanamiPalette.Gold.copy(alpha = 0.25f))
                        Text(
                            text = "PER-PROVIDER BREAKDOWN (PROMPT / COMPLETION)",
                            style = MaterialTheme.typography.labelSmall,
                            color = IzanamiPalette.Gold
                        )
                        listOf("gemini", "openai", "anthropic", "openrouter").forEach { key ->
                            val usage = providerBreakdown[key] ?: NativeIzanamiBridge.ProviderTokenUsage(key.replaceFirstChar { it.uppercase() })
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(usage.provider, style = MaterialTheme.typography.bodySmall, color = Color.White, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "${usage.promptTokens}p / ${usage.completionTokens}c (${usage.total})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IzanamiPalette.TextSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Alert Threshold", style = MaterialTheme.typography.labelSmall, color = IzanamiPalette.Gold)
                            Text("${tokenStats.budgetAlertThreshold} tok", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                        Slider(
                            value = tokenStats.budgetAlertThreshold.toFloat().coerceIn(5000f, 1000000f),
                            onValueChange = { NativeIzanamiBridge.remoteSetBudgetThreshold(it.toLong()) },
                            valueRange = 5000f..1000000f,
                            colors = SliderDefaults.colors(thumbColor = IzanamiPalette.Gold, activeTrackColor = IzanamiPalette.Gold)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    val f = NativeIzanamiBridge.exportTokenLedger(asCsv = true)
                                    exportStatus = f?.let { "Exported CSV: ${it.name}" } ?: "CSV export failed"
                                },
                                border = BorderStroke(1.dp, IzanamiPalette.Emerald),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("models_export_csv_button")
                            ) {
                                Text("Export CSV", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Emerald)
                            }
                            OutlinedButton(
                                onClick = {
                                    val f = NativeIzanamiBridge.exportTokenLedger(asCsv = false)
                                    exportStatus = f?.let { "Exported JSON: ${it.name}" } ?: "JSON export failed"
                                },
                                border = BorderStroke(1.dp, IzanamiPalette.Cyan),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("models_export_json_button")
                            ) {
                                Text("Export JSON", style = MaterialTheme.typography.labelMedium, color = IzanamiPalette.Cyan)
                            }
                        }
                        if (exportStatus.isNotBlank()) {
                            Text(exportStatus, style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.Emerald)
                        }
                    }
                }
            }
        }

        // Online / Offline Switch directly above the models
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0C1018))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ModeSwitchSegment(
                label = "ONLINE",
                selected = showOnline,
                accent = IzanamiPalette.Gold,
                icon = Icons.Filled.Cloud,
                testTag = "models_switch_online",
                onClick = { showOnline = true },
                modifier = Modifier.weight(1f)
            )
            ModeSwitchSegment(
                label = "OFFLINE",
                selected = !showOnline,
                accent = IzanamiPalette.Cyan,
                icon = Icons.Filled.PhoneAndroid,
                testTag = "models_switch_offline",
                onClick = { showOnline = false },
                modifier = Modifier.weight(1f)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showOnline) {
                val totalUncensored = remember {
                    RemoteProviderType.entries.sumOf { it.uncensoredModels.size }
                }
                // Uncensored filter button positioned directly under the Online switch & above API Providers
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (uncensoredOnly) IzanamiPalette.Crimson.copy(alpha = 0.22f) else Color(0xFF0C1018),
                    border = BorderStroke(
                        if (uncensoredOnly) 1.5.dp else 1.dp,
                        if (uncensoredOnly) IzanamiPalette.Crimson else IzanamiPalette.Crimson.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable {
                            val next = !uncensoredOnly
                            uncensoredOnly = next
                            if (next && selectedProvider.uncensoredModels.isEmpty() && selectedProvider != RemoteProviderType.CUSTOM) {
                                val firstWithModels = RemoteProviderType.entries.firstOrNull { it.uncensoredModels.isNotEmpty() }
                                if (firstWithModels != null) {
                                    selectedProvider = firstWithModels
                                    modelName = firstWithModels.uncensoredModels.first()
                                    vaultKey = "${firstWithModels.name.lowercase()}_api_key"
                                }
                            } else if (!next && selectedProvider != RemoteProviderType.CUSTOM) {
                                modelName = selectedProvider.defaultModel
                            }
                        }
                        .testTag("models_uncensored_toggle")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LockOpen,
                                contentDescription = "Uncensored models",
                                tint = if (uncensoredOnly) IzanamiPalette.Crimson else IzanamiPalette.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "UNCENSORED",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (uncensoredOnly) Color(0xFFFF8A9D) else IzanamiPalette.TextPrimary
                            )
                        }
                        Text(
                            text = if (uncensoredOnly) "ON • $totalUncensored MODELS" else "SHOW ($totalUncensored)",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (uncensoredOnly) IzanamiPalette.Crimson else IzanamiPalette.TextSecondary
                        )
                    }
                }

                // ONLINE ONLY: API Providers + Free Tier / Uncensored Models + Custom Provider
                Text(
                    text = if (uncensoredOnly) "API Providers (Uncensored)" else "API Providers (Vault-Linked)",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (uncensoredOnly) IzanamiPalette.Crimson else IzanamiPalette.Gold
                )

                val visibleProviders = remember(uncensoredOnly) {
                    if (uncensoredOnly) {
                        RemoteProviderType.entries.filter { it.uncensoredModels.isNotEmpty() || it == RemoteProviderType.CUSTOM }
                    } else {
                        RemoteProviderType.entries
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    visibleProviders.forEach { provider ->
                        val isSelected = selectedProvider == provider
                        val accent = if (uncensoredOnly) IzanamiPalette.Crimson else IzanamiPalette.Gold
                        val badgeText = if (uncensoredOnly) {
                            if (provider.uncensoredModels.isNotEmpty()) "${provider.uncensoredModels.size}" else null
                        } else {
                            if (provider.freeTierModels.isNotEmpty()) "FREE" else null
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) accent.copy(alpha = 0.22f) else Color(0xFF0D1119),
                            border = BorderStroke(
                                if (isSelected) 1.8.dp else 1.dp,
                                if (isSelected) accent else IzanamiPalette.BorderSpec
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable {
                                    selectedProvider = provider
                                    if (provider != RemoteProviderType.CUSTOM) {
                                        modelName = if (uncensoredOnly && provider.uncensoredModels.isNotEmpty()) {
                                            provider.uncensoredModels.first()
                                        } else {
                                            provider.defaultModel
                                        }
                                        vaultKey = "${provider.name.lowercase()}_api_key"
                                    } else {
                                        modelName = ""
                                        vaultKey = "custom_api_key"
                                    }
                                }
                                .testTag("provider_chip_${provider.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = provider.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) accent else IzanamiPalette.TextPrimary
                                )
                                if (badgeText != null) {
                                    val badgeColor = if (uncensoredOnly) IzanamiPalette.Crimson else IzanamiPalette.Emerald
                                    Text(
                                        text = badgeText,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(badgeColor.copy(alpha = 0.16f))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Selected Provider details & Free-Tier / Uncensored Model picker
                val modelsToShow = if (uncensoredOnly) selectedProvider.uncensoredModels else selectedProvider.freeTierModels
                val cardAccent = if (uncensoredOnly) IzanamiPalette.Crimson else IzanamiPalette.Gold
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0B0F17),
                    border = BorderStroke(1.dp, cardAccent.copy(alpha = 0.38f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (uncensoredOnly) {
                                    "${selectedProvider.displayName} • Uncensored Models"
                                } else {
                                    "${selectedProvider.displayName} • Free Tier Models"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (modelsToShow.isNotEmpty()) {
                                    if (uncensoredOnly) Color(0xFFFF8A9D) else IzanamiPalette.Emerald
                                } else IzanamiPalette.TextPrimary
                            )
                            Text(
                                text = if (modelsToShow.isNotEmpty()) "${modelsToShow.size} listed" else "BYO key",
                                style = MaterialTheme.typography.labelMedium,
                                color = IzanamiPalette.TextSecondary
                            )
                        }
                        Text(
                            text = if (uncensoredOnly) {
                                if (modelsToShow.isNotEmpty()) {
                                    "Community less-restricted / uncensored weights hosted via ${selectedProvider.displayName}"
                                } else {
                                    "Enter any uncensored or self-hosted model ID using your Custom endpoint."
                                }
                            } else {
                                selectedProvider.tierNote
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = IzanamiPalette.TextSecondary
                        )
                        if (modelsToShow.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                modelsToShow.forEach { mId ->
                                    val picked = modelName == mId
                                    FilterChip(
                                        selected = picked,
                                        onClick = { modelName = mId },
                                        label = {
                                            Text(
                                                text = mId,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag("model_chip_${mId.take(18)}")
                                    )
                                }
                            }
                        }
                    }
                }

                // Custom provider extra fields
                if (selectedProvider == RemoteProviderType.CUSTOM) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text("Custom Provider Name") },
                        placeholder = { Text("e.g. Ollama Cloud, xAI, Fireworks") },
                        modifier = Modifier.fillMaxWidth().testTag("custom_provider_name_input"),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = customBaseUrl,
                        onValueChange = { customBaseUrl = it },
                        label = { Text("API Endpoint Base URL") },
                        placeholder = { Text("https://api.example.com/v1/chat/completions") },
                        modifier = Modifier.fillMaxWidth().testTag("custom_provider_url_input"),
                        singleLine = true
                    )
                }

                OutlinedTextField(
                    value = modelName,
                    onValueChange = { modelName = it },
                    label = { Text("Model Name") },
                    modifier = Modifier.fillMaxWidth().testTag("models_name_input"),
                    singleLine = true
                )
                OutlinedTextField(
                    value = vaultKey,
                    onValueChange = { vaultKey = it },
                    label = { Text("Vault Key Handle ({{VAULT:name}})") },
                    modifier = Modifier.fillMaxWidth().testTag("models_vault_key_input"),
                    singleLine = true
                )

                val canAdd = modelName.isNotBlank() &&
                    (selectedProvider != RemoteProviderType.CUSTOM || customBaseUrl.isNotBlank())

                Button(
                    onClick = {
                        val effectiveLabel = if (selectedProvider == RemoteProviderType.CUSTOM) {
                            customName.trim().ifEmpty { "Custom" }
                        } else selectedProvider.displayName
                        val effectiveUrl = if (selectedProvider == RemoteProviderType.CUSTOM) {
                            customBaseUrl.trim()
                        } else selectedProvider.defaultUrl
                        val cleanModel = modelName.trim()
                        val id = "${effectiveLabel.lowercase().replace(" ", "_")}_${cleanModel.take(14)}"
                        NativeIzanamiBridge.remoteRegisterProfile(
                            RemoteModelProfile(
                                profileId = id,
                                provider = selectedProvider,
                                baseUrl = effectiveUrl,
                                modelName = cleanModel,
                                vaultKeyName = vaultKey.trim(),
                                displayLabel = effectiveLabel
                            )
                        )
                        NativeIzanamiBridge.remoteActivateProfile(id)
                    },
                    enabled = canAdd,
                    colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Gold, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("models_add_remote_button")
                ) {
                    Text("Connect & Activate Online Model", fontWeight = FontWeight.Bold)
                }

                if (remoteProfiles.isNotEmpty()) {
                    Text(
                        text = "Connected Online Models (${remoteProfiles.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = IzanamiPalette.Gold
                    )
                    remoteProfiles.forEach { rp ->
                        val isAct = rp.profileId == activeRemoteId
                        val providerLabel = rp.displayLabel.ifBlank { rp.provider.displayName }
                        Surface(
                            onClick = { NativeIzanamiBridge.remoteActivateProfile(if (isAct) "" else rp.profileId) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isAct) IzanamiPalette.Gold.copy(alpha = 0.16f) else Color(0xFF0E1218),
                            border = BorderStroke(1.dp, if (isAct) IzanamiPalette.Gold else IzanamiPalette.BorderSpec),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("$providerLabel • ${rp.modelName}", style = MaterialTheme.typography.titleSmall)
                                    Text("Key: {{VAULT:${rp.vaultKeyName}}}", style = MaterialTheme.typography.bodySmall, color = IzanamiPalette.TextSecondary)
                                }
                                Text(
                                    text = if (isAct) "ACTIVE" else "USE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isAct) IzanamiPalette.Emerald else IzanamiPalette.Gold,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                IconButton(
                                    onClick = { NativeIzanamiBridge.remoteDeleteProfile(rp.profileId) },
                                    modifier = Modifier.testTag("delete_remote_${rp.profileId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Remove ${rp.modelName}",
                                        tint = IzanamiPalette.Crimson.copy(alpha = 0.85f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // OFFLINE ONLY: Local GGUF / ONNX folder scanner & sticky slot
                Text(
                    text = "Offline Models (Local Device)",
                    style = MaterialTheme.typography.titleMedium,
                    color = IzanamiPalette.Cyan
                )
                OutlinedTextField(
                    value = folderPath,
                    onValueChange = { folderPath = it },
                    label = { Text("GGUF / ONNX Folder") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { NativeIzanamiBridge.scanAndAutoConnectDefault(folderPath) }
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("models_folder_input"),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { NativeIzanamiBridge.scanAndAutoConnectDefault(folderPath) },
                        colors = ButtonDefaults.buttonColors(containerColor = IzanamiPalette.Cyan, contentColor = Color.Black),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("models_scan_button")
                    ) {
                        Text("Confirm & Scan", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { NativeIzanamiBridge.unloadActiveModel(clearDefault = true) },
                        modifier = Modifier.height(48.dp).testTag("models_unload_button")
                    ) {
                        Text("Unload")
                    }
                }

                // Connected Default Brain Status Card
                val activeFileName = activeLocal.substringAfterLast('/')
                val activeMmName = activeLocalMmproj.substringAfterLast('/')
                val isHomeConnected = activeLocal.isNotBlank() && activeLocal == defaultHomePath
                val statusAccent = when {
                    isHomeConnected -> IzanamiPalette.Emerald
                    activeLocal.isNotBlank() -> IzanamiPalette.Cyan
                    else -> IzanamiPalette.Slate
                }
                GlassPanel(
                    tint = statusAccent,
                    cornerRadius = 14,
                    modifier = Modifier.fillMaxWidth().testTag("models_connection_status_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Model connection status",
                                tint = statusAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when {
                                    isHomeConnected -> "Connected (Default): $activeFileName${if (activeMmName.isNotBlank()) " + mmproj" else ""}"
                                    activeLocal.isNotBlank() -> "Connected: $activeFileName${if (activeMmName.isNotBlank()) " + mmproj" else ""}"
                                    else -> "Disconnected: Confirm folder to auto-connect"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (activeLocal.isNotBlank()) Color.White else IzanamiPalette.TextSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (activeMmName.isNotBlank()) {
                            Text(
                                text = "Vision projector: $activeMmName",
                                style = MaterialTheme.typography.bodySmall,
                                color = IzanamiPalette.Emerald
                            )
                        }
                        if (defaultHomePath.isNotBlank() && !isHomeConnected) {
                            Text(
                                text = "Home base saved: ${defaultHomePath.substringAfterLast('/')}${if (defaultHomeMmproj.isNotBlank()) " + ${defaultHomeMmproj.substringAfterLast('/')}" else ""} (auto-restores on task/settled)",
                                style = MaterialTheme.typography.bodySmall,
                                color = IzanamiPalette.Gold
                            )
                        }
                        if (specializedStatus.isNotBlank()) {
                            Text(
                                text = specializedStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = IzanamiPalette.Cyan
                            )
                        }
                        if (taskSwapNote.isNotBlank()) {
                            Text(
                                text = taskSwapNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = IzanamiPalette.Emerald
                            )
                        }
                    }
                }

                // Specialized Task Swap, Home Restore & Mmap Pre-Warm controls
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("code" to "Code Swap", "reason" to "Reason Swap", "image" to "Image Swap").forEach { (kind, label) ->
                        OutlinedButton(
                            onClick = {
                                val swapped = NativeIzanamiBridge.swapToSpecializedModelForTask(kind)
                                taskSwapNote = if (swapped != null) {
                                    "Swapped to ${swapped.name} ($kind)"
                                } else {
                                    "No local $kind model found in folder"
                                }
                            },
                            border = BorderStroke(1.dp, IzanamiPalette.Cyan.copy(alpha = 0.55f)),
                            modifier = Modifier.height(48.dp).testTag("models_swap_${kind}_button")
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = IzanamiPalette.Cyan)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val target = NativeIzanamiBridge.getActiveLocalModel()
                                .ifBlank { NativeIzanamiBridge.getDefaultHomeModel() }
                            if (target.isNotBlank()) {
                                NativeIzanamiBridge.prewarmModelRegion(target)
                                taskSwapNote = "Pre-warming header pages for ${target.substringAfterLast('/')}"
                            } else {
                                taskSwapNote = "Select or scan a local model first"
                            }
                        },
                        border = BorderStroke(1.dp, IzanamiPalette.Gold.copy(alpha = 0.6f)),
                        modifier = Modifier.height(48.dp).testTag("models_prewarm_button")
                    ) {
                        Text("Pre-Warm", style = MaterialTheme.typography.labelSmall, color = IzanamiPalette.Gold)
                    }
                    OutlinedButton(
                        onClick = {
                            val restored = NativeIzanamiBridge.onTaskSettled()
                            taskSwapNote = if (restored) {
                                "Restored home model: ${NativeIzanamiBridge.getDefaultHomeModel().substringAfterLast('/')}"
                            } else {
                                "Already on home model (or no home model set)"
                            }
                        },
                        border = BorderStroke(1.dp, IzanamiPalette.Emerald.copy(alpha = 0.6f)),
                        modifier = Modifier.height(48.dp).testTag("models_restore_home_button")
                    ) {
                        Text("Restore Home", style = MaterialTheme.typography.labelSmall, color = IzanamiPalette.Emerald)
                    }
                }

                if (scanned.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0A0E15),
                        border = BorderStroke(1.dp, IzanamiPalette.Cyan.copy(alpha = 0.30f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No offline models found in $folderPath yet. Place .gguf/.onnx/.bin files there and tap Confirm & Scan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = IzanamiPalette.TextSecondary,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    scanned.forEach { m ->
                        val isActive = activeLocal == m.path && activeRemoteId.isEmpty()
                        val isDefaultHome = defaultHomePath == m.path
                        val isPrimaryCandidate = m.name.endsWith(".gguf", ignoreCase = true) &&
                            m.role !in setOf("embedder", "tts", "stt_vad", "image_gen")
                        val roleColor = when (m.role) {
                            "primary_vlm", "heavy_vlm" -> IzanamiPalette.Emerald
                            "coder" -> IzanamiPalette.Cyan
                            "embedder" -> IzanamiPalette.Gold
                            "tts", "stt_vad" -> Color(0xFFBA68C8)
                            "draft" -> Color(0xFF4DD0E1)
                            "image_gen" -> IzanamiPalette.Crimson
                            else -> IzanamiPalette.Slate
                        }
                        Surface(
                            onClick = {
                                if (isPrimaryCandidate) {
                                    NativeIzanamiBridge.remoteActivateProfile("")
                                    NativeIzanamiBridge.selectActiveModel(m.path, m.mmproj)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isActive) IzanamiPalette.Emerald.copy(alpha = 0.16f) else Color(0xFF0E1218),
                            border = BorderStroke(
                                if (isActive) 1.5.dp else 1.dp,
                                if (isActive) IzanamiPalette.Emerald else IzanamiPalette.BorderSpec
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = m.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isDefaultHome) {
                                        Text(
                                            text = "DEFAULT",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = IzanamiPalette.Emerald,
                                            modifier = Modifier
                                                .padding(start = 8.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(IzanamiPalette.Emerald.copy(alpha = 0.18f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "role=${m.role} • ${m.sizeBytes / (1024 * 1024)} MB",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = roleColor
                                    )
                                    if (isPrimaryCandidate && !isDefaultHome) {
                                        OutlinedButton(
                                            onClick = {
                                                NativeIzanamiBridge.setDefaultHomeModel(m.path, m.mmproj)
                                                NativeIzanamiBridge.selectActiveModel(m.path, m.mmproj)
                                            },
                                            border = BorderStroke(1.dp, IzanamiPalette.Emerald.copy(alpha = 0.55f)),
                                            modifier = Modifier.height(48.dp).testTag("set_default_${m.name.take(16)}")
                                        ) {
                                            Text("Set Default", style = MaterialTheme.typography.labelSmall, color = IzanamiPalette.Emerald)
                                        }
                                    }
                                }
                                Text(
                                    text = "mmproj=${m.mmproj.substringAfterLast('/').ifBlank { "none" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (m.mmproj.isNotBlank()) IzanamiPalette.Emerald.copy(alpha = 0.9f) else IzanamiPalette.TextSecondary
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        PersistentHomeBackBar("Models", Color(0xFF40C4FF), onBack, onHome)
    }
}

@Composable
private fun ModeSwitchSegment(
    label: String,
    selected: Boolean,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) accent.copy(alpha = 0.22f) else Color.Transparent,
        border = if (selected) BorderStroke(1.5.dp, accent) else null,
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accent else IzanamiPalette.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) accent else IzanamiPalette.TextSecondary
            )
        }
    }
}
