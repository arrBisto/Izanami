package com.arrbisto.izanami.ui.tabs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.runtime.Composable
import com.arrbisto.izanami.ui.launcher.SubHubCardItem
import com.arrbisto.izanami.ui.launcher.SubHubScreen
import com.arrbisto.izanami.ui.theme.IzanamiPalette

@Composable
fun GameLabHubScreen(
    onOpenSubRoute: (String) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit
) {
    SubHubScreen(
        hubTitle = "Game Lab",
        hubSubtitle = "448×448 Frame-Diff • VLM Copilot • Godot/Blender CLI • 144Hz Physics",
        accent = IzanamiPalette.Crimson,
        items = listOf(
            SubHubCardItem("copilot", "Overlay Copilot", "MediaProjection HUD", Icons.Filled.SportsEsports, IzanamiPalette.Crimson, "LIVE") {
                onOpenSubRoute("game_copilot")
            },
            SubHubCardItem("vision", "Vision Analyzer", "NEON Frame-Diff", Icons.Filled.RemoveRedEye, IzanamiPalette.Cyan) {
                onOpenSubRoute("game_copilot")
            },
            SubHubCardItem("macros", "Macro Studio", "Gaussian Jitter", Icons.Filled.Gesture, IzanamiPalette.Gold) {
                onOpenSubRoute("game_copilot")
            },
            SubHubCardItem("godot_blender", "Godot & Blender", "Headless 3D Studio", Icons.Filled.ViewInAr, IzanamiPalette.Violet, "v0.6") {
                onOpenSubRoute("godot_blender_studio")
            },
            SubHubCardItem("shaders", "Physics & Shaders", "144Hz Eigen3 Canvas", Icons.Filled.RocketLaunch, IzanamiPalette.Emerald, "144HZ") {
                onOpenSubRoute("physics_shader_sandbox")
            }
        ),
        onBack = onBack,
        onHome = onHome
    )
}

