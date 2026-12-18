package app.caloriecount.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.caloriecount.settings.ThemeChoice
import app.caloriecount.ui.theme.AppTheme
import app.caloriecount.ui.theme.DarkTheme
import app.caloriecount.ui.theme.LightTheme
import app.caloriecount.ui.theme.label
import app.caloriecount.ui.theme.theme
import app.caloriecount.ui.theme.themeBackground

private const val COLUMNS = 3

/** A small preview of each theme. Tapping one changes the whole app at once. */
@Composable
fun ThemePicker(selected: ThemeChoice, onPick: (ThemeChoice) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeChoice.entries.chunked(COLUMNS).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { Option(it, it == selected, onPick = { onPick(it) }, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Option(choice: ThemeChoice, selected: Boolean, onPick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.clip(MaterialTheme.shapes.large).selectable(selected, role = Role.RadioButton, onClick = onPick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val outline = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
        // Holds the outline 2.dp outside the preview.
        Box(Modifier.fillMaxWidth().border(3.dp, outline, RoundedCornerShape(19.dp)).padding(5.dp)) {
            val edge = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium).clip(MaterialTheme.shapes.medium)
            if (choice == ThemeChoice.MATCH_PHONE) {
                Preview(LightTheme, edge)
                Preview(DarkTheme, edge.clip(RightOfDiagonal))
            } else {
                Preview(choice.theme(phoneIsDark = false), edge)
            }
        }
        Text(choice.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }
}

/** [theme]'s background with stand-ins for its text, progress bar, a folder and the Add food button. */
@Composable
private fun Preview(theme: AppTheme, modifier: Modifier) {
    val style = theme.style
    Box(modifier.fillMaxWidth().height(72.dp).themeBackground(style.background)) {
        Column(Modifier.fillMaxSize().padding(9.dp)) {
            Bar(SolidColor(theme.colors.onSurface), 11, width = 0.6f)
            Spacer(Modifier.height(6.dp))
            Bar(style.progressBar.brush, 5)
            Spacer(Modifier.height(6.dp))
            Bar(SolidColor(style.folderHeader), 11)
            Spacer(Modifier.weight(1f))
            Bar(style.addButton.brush, 12)
        }
    }
}

@Composable
private fun Bar(brush: Brush, heightDp: Int, width: Float = 1f) {
    Box(Modifier.fillMaxWidth(width).height(heightDp.dp).background(brush, RoundedCornerShape(5.dp)))
}

private object RightOfDiagonal : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(
        Path().apply {
            moveTo(size.width * 0.62f, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height)
            lineTo(size.width * 0.38f, size.height)
            close()
        },
    )
}
