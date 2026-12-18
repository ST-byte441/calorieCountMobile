package app.caloriecount.ui.nav

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.caloriecount.ui.theme.Fill
import app.caloriecount.ui.theme.LocalAppStyle
import app.caloriecount.ui.theme.panel

internal data class Tab(val route: String, val label: String, @param:DrawableRes val icon: Int)

/** Material's own item highlights only the icon; here the highlight holds the icon and its label. */
@Composable
internal fun BottomBar(tabs: List<Tab>, isSelected: (Tab) -> Boolean, onOpen: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    NavigationBar(
        modifier.panel(LocalAppStyle.current.barShape, Fill(colors.surfaceContainer)), containerColor = Color.Transparent, tonalElevation = 0.dp,
    ) {
        tabs.forEach { tab ->
            val selected = isSelected(tab)
            val tint = if (selected) colors.primary else colors.onSurface
            Column(
                Modifier.weight(1f).align(Alignment.CenterVertically).padding(horizontal = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) colors.secondaryContainer else Color.Transparent)
                    .selectable(selected, role = Role.Tab) { onOpen(tab) }
                    .fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // The visible label already names the tab for screen readers.
                Icon(painterResource(tab.icon), contentDescription = null, tint = tint)
                Text(
                    tab.label, style = MaterialTheme.typography.labelMedium, color = tint,
                    fontWeight = if (selected) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
