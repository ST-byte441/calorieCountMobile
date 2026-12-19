package app.caloriecount.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale

/** A soft patch of [color] that fades to nothing at its radius. Positions and radii are fractions of the screen. */
@Immutable
data class Glow(val color: Color, val centerX: Float, val centerY: Float, val radiusX: Float, val radiusY: Float)

/** What a theme draws behind every screen. */
@Immutable
data class Background(val base: Color, val glows: List<Glow> = emptyList())

fun Modifier.themeBackground(background: Background): Modifier = drawBehind {
    drawRect(background.base)
    for (g in background.glows) {
        val center = Offset(g.centerX * size.width, g.centerY * size.height)
        val radius = g.radiusX * size.width
        // A circle squeezed to the glow's shape, since gradients are only ever round.
        scale(1f, g.radiusY * size.height / radius, pivot = center) {
            drawRect(
                Brush.radialGradient(listOf(g.color, g.color.copy(alpha = 0f)), center, radius),
                topLeft = center - Offset(radius, radius), size = Size(radius * 2, radius * 2),
            )
        }
    }
}
