package app.caloriecount.ui.weight

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import app.caloriecount.ui.theme.LocalAppStyle
import app.caloriecount.ui.theme.SkyPalette
import app.caloriecount.domain.TimeOfDay
import app.caloriecount.domain.arcFraction
import app.caloriecount.domain.isSunUp
import app.caloriecount.domain.moonPhase
import app.caloriecount.domain.timeOfDay
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// On the scale's grid (see Scale): the arc is half an ellipse centred above the platform, wider than it and low.
private const val ARC_CX = 140f
private const val ARC_BASE_Y = 62f
private const val ARC_HALF_WIDTH = 110f
private const val ARC_HEIGHT = 36f
private const val HILLS_Y = 70f
private const val SUN_R = 6f
private const val MOON_R = 8f

// Twinkle stars at night: x as a fraction of the width, y and half-size in grid units from the scale's top.
private val Stars = listOf(
    Triple(0.06f, 22f, 3f), Triple(0.2f, 48f, 2.2f), Triple(0.33f, 8f, 2.4f),
    Triple(0.66f, 36f, 2.2f), Triple(0.84f, 12f, 3f), Triple(0.95f, 50f, 2.4f),
)

/**
 * The sky behind the whole Weight tab for the time of day [now]: a gradient down to the hills, the sun or moon (in its
 * real phase) on a dotted arc, stars at night, and three rolling hills that fade out toward the bottom. The arc and hills
 * line up with the scale whose layout [scale] gives, so they move with it when the list scrolls. Without it, they
 * are placed as if the scale were at the top, centred, up to 320dp wide.
 */
@Composable
fun SkyBackdrop(now: LocalDateTime, scale: () -> LayoutCoordinates?, modifier: Modifier = Modifier) {
    val minute = now.hour * 60 + now.minute
    val sunUp = isSunUp(minute)
    val window = timeOfDay(minute)
    val targetFraction = arcFraction(minute)
    // A new Animatable when the body switches between sun and moon, so it appears in place instead of sliding back.
    val fraction = remember(sunUp) { Animatable(targetFraction) }
    LaunchedEffect(fraction, targetFraction) { fraction.animateTo(targetFraction) }
    val palette = LocalAppStyle.current.weight.skies.getValue(window)
    val sunColor by animateColorAsState(palette.sun, label = "sunColor")
    val glow by animateColorAsState(palette.glow, label = "glow")
    val top by animateColorAsState(palette.top, label = "skyTop")
    val bottom by animateColorAsState(palette.bottom, label = "skyBottom")
    val far by animateColorAsState(palette.farHill, label = "farHill")
    val mid by animateColorAsState(palette.midHill, label = "midHill")
    val near by animateColorAsState(palette.nearHill, label = "nearHill")
    val arc by animateColorAsState(palette.arc, label = "arc")
    val starAlpha by animateFloatAsState(if (window == TimeOfDay.NIGHT) 1f else 0f, label = "stars")
    val date = now.toLocalDate()
    val phase = remember(date, minute) { if (!sunUp) moonPhase(date, minute, ZoneId.systemDefault()) else null }
    val own = remember { arrayOfNulls<LayoutCoordinates>(1) }

    Box(
        modifier
            .onGloballyPositioned { own[0] = it }
            .drawBehind {
                val sky = SkyPalette(top, bottom, far, mid, near, arc, sunColor, glow)
                // Where the scale's grid is: its top-left corner and the size of one grid unit.
                val placed = scale()
                val mine = own[0]
                val (origin, u) = if (placed != null && placed.isAttached && mine != null && mine.isAttached) {
                    mine.localPositionOf(placed, Offset.Zero) to placed.size.width / GRID_W
                } else {
                    val w = min(size.width, 320.dp.toPx())
                    Offset((size.width - w) / 2, 0f) to w / GRID_W
                }
                fun at(x: Float, y: Float) = Offset(origin.x + x * u, origin.y + y * u)
                val horizon = origin.y + ARC_BASE_Y * u

                drawRect(Brush.verticalGradient(listOf(sky.top, sky.bottom), endY = origin.y + HILLS_Y * u))
                if (starAlpha > 0f) {
                    for ((x, y, r) in Stars) {
                        drawStar(Offset(x * size.width, origin.y + y * u), r * u, Color.White.copy(alpha = 0.9f * starAlpha))
                    }
                }
                drawDottedArc(
                    origin.x + ARC_CX * u, horizon, ARC_HALF_WIDTH * u, ARC_HEIGHT * u, sky.arc.copy(alpha = 0.7f),
                    1.4f * u,
                )
                val angle = fraction.value * PI
                val center = at(
                    ARC_CX - ARC_HALF_WIDTH * cos(angle).toFloat(), ARC_BASE_Y - ARC_HEIGHT * sin(angle).toFloat(),
                )
                clipRect(bottom = horizon) {
                    if (sunUp) {
                        val reach = if (window == TimeOfDay.MIDDAY) 9f else 6f
                        drawGlow(center, SUN_R * reach * u, glow.copy(alpha = glow.alpha * 0.9f))
                        drawSun(center, SUN_R * u, sunColor)
                    } else if (phase != null) {
                        drawGlow(center, MOON_R * 3.5f * u, glow.copy(alpha = glow.alpha * 0.9f))
                        drawMoon(center, MOON_R * u, phase)
                    }
                }
                // A low sunrise or sunset sun stands on a short horizon line.
                val low = center.y > horizon - 3 * SUN_R * u
                if (sunUp && low && (window == TimeOfDay.SUNRISE || window == TimeOfDay.SUNSET)) {
                    val line = if (window == TimeOfDay.SUNRISE) SunriseHorizon else SunsetHorizon
                    drawLine(
                        line, Offset(center.x - 14f * u, horizon), Offset(center.x + 14f * u, horizon),
                        strokeWidth = 1.6f * u, cap = StrokeCap.Round,
                    )
                }
                drawLayeredHills(sky, u, origin.y + HILLS_Y * u, waveLength = GRID_W * u)
            },
    )
}
