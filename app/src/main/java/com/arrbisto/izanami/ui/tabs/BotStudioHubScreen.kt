package com.arrbisto.izanami.ui.tabs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import com.arrbisto.izanami.ui.launcher.SubHubCardItem
import com.arrbisto.izanami.ui.launcher.SubHubScreen
import com.arrbisto.izanami.ui.theme.IzanamiPalette

@Composable
fun BotStudioHubScreen(
    onOpenSubRoute: (String) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit
) {
    SubHubScreen(
        hubTitle = "Bot Studio",
        hubSubtitle = "Avatar Rig • Plugin Forge • SlotComposer • Speculative Draft • Image Gen",
        accent = IzanamiPalette.Gold,
        items = listOf(
            SubHubCardItem(
                id = "avatar_studio",
                title = "Avatar & Lip-Sync",
                subtitle = "Anchors & Skin Rig",
                icon = Icons.Filled.FaceRetouchingNatural,
                tint = IzanamiPalette.Cyan,
                badge = "LIVE"
            ) { onOpenSubRoute("bot_avatar_studio") },
            SubHubCardItem(
                id = "plugin_forge",
                title = "Plugin Forge",
                subtitle = "Cordis C++ Fibers",
                icon = Icons.Filled.Extension,
                tint = IzanamiPalette.Crimson
            ) { onOpenSubRoute("plugins") },
            SubHubCardItem(
                id = "kernel_tuner",
                title = "Kernel & Prompt",
                subtitle = "Slot 1-4 Budgets",
                icon = Icons.Filled.Tune,
                tint = IzanamiPalette.Gold,
                badge = "v0.6"
            ) { onOpenSubRoute("bot_kernel_tuner") },
            SubHubCardItem(
                id = "spec_lab",
                title = "Swarm & Spec Lab",
                subtitle = "Draft Model Speed",
                icon = Icons.Filled.Speed,
                tint = IzanamiPalette.Emerald,
                badge = "TOK/S"
            ) { onOpenSubRoute("bot_spec_lab") },
            SubHubCardItem(
                id = "image_gen",
                title = "Local Image Gen",
                subtitle = "SD v1.5 / Anything-v5",
                icon = Icons.Filled.AutoFixHigh,
                tint = IzanamiPalette.Violet,
                badge = "OFFLINE"
            ) { onOpenSubRoute("bot_image_gen") }
        ),
        onBack = onBack,
        onHome = onHome
    )
}
