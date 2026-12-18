package app.caloriecount.ui.day

import androidx.annotation.DrawableRes
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import app.caloriecount.R
import app.caloriecount.data.db.FoodEntry
import app.caloriecount.data.db.serving
import app.caloriecount.domain.formatAmount

/** How much of the food was eaten, with buttons for one less and one more. */
@Composable
internal fun AmountControl(entry: FoodEntry, onChange: (Int) -> Unit) {
    Row(
        // Takes the taps its buttons don't, such as on a disabled one; the row behind would open the edit dialog.
        Modifier.pointerInput(Unit) { detectTapGestures {} }.pillOutline(MaterialTheme.colorScheme.outline),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillButton(R.drawable.ic_remove, "One less ${entry.name}", enabled = entry.serving.step(-1) != null) { onChange(-1) }
        Text(
            formatAmount(entry.amount), Modifier.widthIn(min = 28.dp), style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = 1,
        )
        PillButton(R.drawable.ic_add, "One more ${entry.name}", enabled = entry.serving.step(1) != null) { onChange(1) }
    }
}

@Composable
private fun PillButton(@DrawableRes icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        Icon(painterResource(icon), contentDescription = description, Modifier.size(20.dp))
    }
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
