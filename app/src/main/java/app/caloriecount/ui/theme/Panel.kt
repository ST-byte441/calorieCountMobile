package app.caloriecount.ui.theme

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What see-through panels are made of. The fill runs from [edge] at the top left, through [clear], to [corner]. */
@Immutable
data class Glass(
    val edge: Color,
    /** The clearest part, where what's behind shows through most. */
    val clear: Color,
    val corner: Color,
    val rim: Color,
    val shadow: Color,
    /** Colors a folder's header, which would otherwise look like a food. */
    val folderTint: Color,
    /** A soft patch at the right of the totals card. */
    val patch: Color,
)

/**
 * A card, tile or bar: [plain] in most themes, and glass where the theme has it. [tint] colors the glass and [patch] adds
 * a soft patch at its right; [shadowReach] is how far below its shadow ends. They do nothing in other themes. Clips what's inside to [shape].
 */
@Composable
fun Modifier.panel(
    shape: Shape, plain: Fill, tint: Color = Color.Unspecified, patch: Color = Color.Unspecified, shadowReach: Dp = 12.dp,
): Modifier {
    val glass = LocalAppStyle.current.glass ?: return background(plain.brush, shape).clip(shape)
    return drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        fun Color.tinted() = if (tint.isSpecified) tint.copy(alpha = alpha) else this
        val fill = Brush.linearGradient(
            0f to glass.edge.tinted(), 0.38f to glass.clear.tinted(), 0.62f to glass.clear.tinted(), 1f to glass.corner.tinted(),
            start = Offset.Zero, end = Offset(size.width, size.height),
        )
        val patchCenter = Offset(size.width * 0.78f, size.height * 0.42f)
        onDrawBehind {
            softShadow(path, glass.shadow, shadowReach)
            clipPath(path) {
                if (patch.isSpecified) {
                    drawCircle(Brush.radialGradient(listOf(patch, patch.copy(alpha = 0f)), patchCenter, size.width * 0.4f), size.width * 0.4f, patchCenter)
                }
                drawRect(fill)
                // Light gathered just inside the edge. Half of each stroke is clipped away.
                for (i in 1..EDGE_STEPS) drawPath(path, glass.rim.copy(alpha = 0.06f), style = Stroke(i * 2.dp.toPx()))
                drawPath(path, glass.rim, style = Stroke(2.4.dp.toPx()))
            }
        }
    }.clip(shape)
}

/** A [panel] only where the theme has glass, for things that have no card in other themes. */
@Composable
fun Modifier.glassPanel(shape: Shape): Modifier = if (LocalAppStyle.current.glass == null) this else panel(shape, Fill(Color.Transparent))

/** The shine on a glass theme's main button, over its own fill: a light top edge, a darker bottom and a shadow. */
@Composable
fun Modifier.gloss(shape: Shape): Modifier {
    val glass = LocalAppStyle.current.glass ?: return this
    return drawWithCache {
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val shade = Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color(0x40462896))
        val shine = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.5f), 0.3f to Color.Transparent)
        onDrawWithContent {
            softShadow(path, glass.shadow.copy(alpha = glass.shadow.alpha * 1.8f), 12.dp)
            drawContent()
            clipPath(path) {
                drawRect(shade)
                drawPath(path, shine, style = Stroke(3.dp.toPx()))
            }
        }
    }
}

private const val EDGE_STEPS = 10
private const val SHADOW_STEPS = 10

/**
 * A soft shadow a little below [path], and only outside it: what's drawn on top is see-through. Built from wider and
 * wider strokes, because blurs need a newer Android than the oldest this app runs on.
 */
private fun DrawScope.softShadow(path: Path, color: Color, reach: Dp) = clipPath(path, ClipOp.Difference) {
    translate(top = reach.toPx() * 0.4f) {
        for (i in 1..SHADOW_STEPS) drawPath(path, color.copy(alpha = color.alpha / SHADOW_STEPS), style = Stroke(2 * 0.6f * reach.toPx() * i / SHADOW_STEPS))
    }
}

/** Fades everything drawn. An ordinary alpha draws it in a box of its own size first, which cuts shadows off square. */
fun Modifier.fade(alpha: Float): Modifier = if (alpha == 1f) this else graphicsLayer {
    this.alpha = alpha
    compositingStrategy = CompositingStrategy.ModulateAlpha
}
