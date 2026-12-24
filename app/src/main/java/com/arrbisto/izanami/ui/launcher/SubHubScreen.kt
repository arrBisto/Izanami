package com.arrbisto.izanami.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.arrbisto.izanami.ui.theme.GlassTileCard
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar

data class SubHubCardItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val badge: String? = null,
    val onClick: () -> Unit
)

@Composable
fun SubHubScreen(
    hubTitle: String,
    hubSubtitle: String,
    accent: Color,
    items: List<SubHubCardItem>,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(hubTitle, style = MaterialTheme.typography.headlineSmall, color = accent)
            Spacer(modifier = Modifier.height(4.dp))
            Text(hubSubtitle, style = MaterialTheme.typography.bodySmall)
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(items, key = { it.id }) { card ->
                GlassTileCard(
                    title = card.title,
                    subtitle = card.subtitle,
                    icon = card.icon,
                    tint = card.tint,
                    badge = card.badge,
                    testTag = "subhub_tile_${card.id}",
                    onClick = card.onClick,
                    modifier = Modifier.height(142.dp)
                )
            }
        }

        PersistentHomeBackBar(
            currentTitle = hubTitle,
            accent = accent,
            onBack = onBack,
            onHome = onHome
        )
    }
}
