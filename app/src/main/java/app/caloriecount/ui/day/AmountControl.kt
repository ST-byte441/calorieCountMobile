package app.caloriecount.ui.day

import androidx.annotation.DrawableRes
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.caloriecount.R
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.serving
import app.caloriecount.domain.formatAmount
import app.caloriecount.ui.theme.AmountStyle
import app.caloriecount.ui.theme.LocalAppStyle

/** How much of the food was eaten, with buttons for one less and one more. */
@Composable
internal fun AmountControl(entry: FoodEntry, onChange: (Int) -> Unit) {
    val less = "One less ${entry.name}"
    val more = "One more ${entry.name}"
    val canLess = entry.serving.step(-1) != null
    val canMore = entry.serving.step(1) != null
    // Takes the taps its buttons don't, such as on a disabled one; the row behind would open the edit dialog.
    val ownTaps = Modifier.pointerInput(Unit) { detectTapGestures {} }
    when (LocalAppStyle.current.amount) {
        AmountStyle.OUTLINED_PILL -> Row(ownTaps.pillOutline(MaterialTheme.colorScheme.outline), verticalAlignment = Alignment.CenterVertically) {
            PillButton(R.drawable.ic_remove, less, canLess) { onChange(-1) }
            Amount(entry, Modifier.weight(1f, fill = false).widthIn(min = 28.dp))
            PillButton(R.drawable.ic_add, more, canMore) { onChange(1) }
        }
        AmountStyle.TONAL_BUTTONS -> Row(ownTaps, verticalAlignment = Alignment.CenterVertically) {
            val container = MaterialTheme.colorScheme.secondaryContainer
            PillButton(R.drawable.ic_remove, less, canLess, Modifier.tonalPill(container, canLess)) { onChange(-1) }
            Amount(entry, Modifier.weight(1f, fill = false).widthIn(min = 32.dp))
            PillButton(R.drawable.ic_add, more, canMore, Modifier.tonalPill(container, canMore)) { onChange(1) }
        }
    }
}

/** Shrinks to fit between the buttons, which keep their size. */
@Composable
private fun Amount(entry: FoodEntry, modifier: Modifier) {
    Text(
        formatAmount(entry.amount), modifier, style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = MaterialTheme.typography.titleMedium.fontSize),
    )
}

@Composable
private fun PillButton(@DrawableRes icon: Int, description: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(48.dp)) {
        Icon(painterResource(icon), contentDescription = description, Modifier.size(20.dp))
    }
}

/** A filled pill, 42 by 34.dp, in the middle of the 48.dp the button needs for touch. */
private fun Modifier.tonalPill(color: Color, enabled: Boolean): Modifier = drawBehind {
    val pill = Size(42.dp.toPx(), 34.dp.toPx())
    drawRoundRect(
        color.copy(alpha = if (enabled) color.alpha else color.alpha * 0.5f),
        topLeft = Offset((size.width - pill.width) / 2, (size.height - pill.height) / 2), size = pill, cornerRadius = CornerRadius(pill.height / 2),
    )
}

/** An outline 36.dp tall in the middle of the 48.dp the buttons need for touch. */
private fun Modifier.pillOutline(color: Color): Modifier = drawBehind {
    val stroke = 1.3.dp.toPx()
    val height = 36.dp.toPx() - stroke
    drawRoundRect(
        color, topLeft = Offset(stroke / 2, (size.height - height) / 2), size = Size(size.width - stroke, height),
        cornerRadius = CornerRadius(height / 2), style = Stroke(stroke),
    )
}
