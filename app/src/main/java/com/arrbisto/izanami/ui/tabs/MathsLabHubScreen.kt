package com.arrbisto.izanami.ui.tabs

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Speed
import androidx.compose.runtime.Composable
import com.arrbisto.izanami.ui.launcher.SubHubCardItem
import com.arrbisto.izanami.ui.launcher.SubHubScreen
import com.arrbisto.izanami.ui.theme.IzanamiPalette

@Composable
fun MathsLabHubScreen(
    onOpenSubRoute: (String) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit
) {
    SubHubScreen(
        hubTitle = "Maths Lab",
        hubSubtitle = "Deterministic Eigen3 / SymEngine / Keystone / Unicorn",
        accent = IzanamiPalette.Violet,
        items = listOf(
            SubHubCardItem("calculus", "Calculus", "Symbolic d/dx & ∫", Icons.Filled.Functions, IzanamiPalette.Violet, "SYM") {
                onOpenSubRoute("maths_calculus")
            },
            SubHubCardItem("physics", "Physics", "Kinematics • Lorentz", Icons.Filled.Speed, IzanamiPalette.Cyan) {
                onOpenSubRoute("maths_physics")
            },
            SubHubCardItem("astro", "Astrophysics", "RK4 Kepler Orbits", Icons.Filled.Public, IzanamiPalette.Emerald, "SIM") {
                onOpenSubRoute("maths_physics")
            },
            SubHubCardItem("assembly", "Assembly CPU", "Keystone • Unicorn", Icons.Filled.Memory, IzanamiPalette.Orange, "ASM") {
                onOpenSubRoute("maths_assembly")
            }
        ),
        onBack = onBack,
        onHome = onHome
    )
}
