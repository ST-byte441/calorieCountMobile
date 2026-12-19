package app.caloriecount.ui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** A progress bar with round ends. Material's own can't be filled with a gradient. [progress] is 0 to 1. */
@Composable
fun GoalBar(progress: Float, fill: Brush, track: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(9.dp).progressSemantics(progress)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = round)
        // Never shorter than it is tall, so a little progress is still a round dot.
        if (progress > 0f) drawRoundRect(fill, size = Size((size.width * progress).coerceAtLeast(size.height), size.height), cornerRadius = round)
    }
}
