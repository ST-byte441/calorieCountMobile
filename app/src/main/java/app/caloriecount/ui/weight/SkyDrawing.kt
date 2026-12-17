package app.caloriecount.ui.weight

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.caloriecount.data.db.WeightLog
import app.caloriecount.domain.MoonPhase
import app.caloriecount.domain.TimeOfDay
import app.caloriecount.domain.moonPhase
import app.caloriecount.domain.timeOfDay
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

internal val DaySun = Color(0xFFF6C443)
internal val SunriseSun = Color(0xFFFFC94A)
internal val SunriseHorizon = Color(0xFFF2A0B5)
internal val SunsetSun = Color(0xFFD9433A)
internal val SunsetHorizon = Color(0xFF7A5EA8)
internal val MoonDark = Color(0xFF3D3650)
internal val MoonLit = Color(0xFFFFE27A)
internal val MoonOutline = Color(0xFF2A2438)
internal val SavedGreen = Color(0xFF2E7D4F)
private val NoTimeGrey = Color(0xFFAAAAAA)

/** The "layered sky" card's colours for one time of day: a sky gradient, three hill layers (far to near) and the arc. */
data class SkyPalette(
    val top: Color,
    val bottom: Color,
    val farHill: Color,
    val midHill: Color,
    val nearHill: Color,
    val arc: Color,
)

// Sampled from the "layered sky" mockup: an orange morning, a yellow midday, a blue-lilac afternoon, a pink sunset and a
// purple night.
fun skyPalette(window: TimeOfDay): SkyPalette = when (window) {
    TimeOfDay.SUNRISE -> SkyPalette(
        Color(0xFFFEDCBE), Color(0xFFFEF0F3), Color(0xFFFEDCC0), Color(0xFFFDD0BC), Color(0xFFFEDFCF), Color(0xFFD7B09E),
    )
    TimeOfDay.MIDDAY -> SkyPalette(
        Color(0xFFFDEFC6), Color(0xFFFAEEF6), Color(0xFFF6E4CC), Color(0xFFF1DCCB), Color(0xFFF3E3DA), Color(0xFFCDB695),
    )
    TimeOfDay.AFTERNOON -> SkyPalette(
        Color(0xFFD2D8FB), Color(0xFFECEBFD), Color(0xFFCDD3F8), Color(0xFFC3CAF5), Color(0xFFC9CFF6), Color(0xFF9EA5DA),
    )
    TimeOfDay.SUNSET -> SkyPalette(
        Color(0xFFF6CAE2), Color(0xFFF7E6F8), Color(0xFFEDC6E2), Color(0xFFE1BEE9), Color(0xFFE5C4EB), Color(0xFFC691B7),
    )
    TimeOfDay.NIGHT -> SkyPalette(
        Color(0xFFBBA8EE), Color(0xFFEEE4FD), Color(0xFFC3B0EF), Color(0xFFB5A4EA), Color(0xFFC9B8F1), Color(0xFF8F7BCB),
    )
}

/** The soft light around the sun or moon: a wide pale-yellow halo at midday, a tighter warm one at either end. */
internal fun glowColor(window: TimeOfDay): Color = when (window) {
    TimeOfDay.SUNRISE -> Color(0xFFFFE6B0)
    TimeOfDay.MIDDAY -> Color(0xFFFFF8DE)
    TimeOfDay.AFTERNOON -> Color(0xFFF2F3FF)
    TimeOfDay.SUNSET -> Color(0xFFFFE3DC)
    TimeOfDay.NIGHT -> Color(0xFFF4DEFD)
}

/**
 * Three rolling hill layers, far to near, across the whole width. [u] is one grid unit; the hills' middles sit at
 * [farY], [farY] + 18u and [farY] + 40u (in pixels), and every layer runs down to the bottom edge. Each wave is [waveLength]
 * pixels long, so the hills keep their shape on any width.
 */
fun DrawScope.drawLayeredHills(palette: SkyPalette, u: Float, farY: Float, waveLength: Float) {
    val waves = size.width / waveLength
    drawHill(SolidColor(palette.farHill), baseY = farY, amplitude = 7f * u, waves = waves * 1.3f, phase = 0.4f)
    drawHill(
        SolidColor(palette.midHill.copy(alpha = 0.85f)), baseY = farY + 18f * u, amplitude = 9f * u, waves = waves,
        phase = 2.6f,
    )
    // The nearest hill fades into the sky's bottom colour, so the screen gets lighter toward the bottom.
    drawHill(
        Brush.verticalGradient(
            listOf(palette.nearHill, palette.bottom), startY = farY + 33f * u, endY = farY + 260f * u,
        ),
        baseY = farY + 40f * u, amplitude = 7f * u, waves = waves * 1.2f, phase = 4.4f,
    )
}

private fun DrawScope.drawHill(brush: Brush, baseY: Float, amplitude: Float, waves: Float, phase: Float) {
    val w = size.width
    val path = Path().apply {
        val steps = 48
        for (i in 0..steps) {
            val x = w * i / steps
            val y = baseY + amplitude * sin(2 * PI * waves * i / steps + phase).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        lineTo(w, size.height)
        lineTo(0f, size.height)
        close()
    }
    drawPath(path, brush)
}

/** A dotted half-ellipse from ([cx] − [halfWidth], [baseY]) over the top to ([cx] + [halfWidth], [baseY]). */
fun DrawScope.drawDottedArc(cx: Float, baseY: Float, halfWidth: Float, height: Float, color: Color, dot: Float) {
    val path = Path().apply {
        val steps = 64
        for (i in 0..steps) {
            val a = PI * i / steps
            val x = cx - halfWidth * cos(a).toFloat()
            val y = baseY - height * sin(a).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
    }
    drawPath(
        path, color,
        style = Stroke(dot, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, dot * 3f))),
    )
}

/** A soft round glow behind the sun or moon. */
fun DrawScope.drawGlow(center: Offset, radius: Float, color: Color) {
    drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, radius), radius, center)
}

/** A four-pointed twinkle star of half-size [r]. */
fun DrawScope.drawStar(center: Offset, r: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        quadraticTo(center.x, center.y, center.x + r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + r)
        quadraticTo(center.x, center.y, center.x - r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - r)
        close()
    }
    drawPath(path, color)
}

/**
 * A small cloud of width [width] whose base is centred on [center]. Not drawn yet: it is for when the sky follows the
 * real weather, and then sits in front of the sun on cloudy days.
 */
fun DrawScope.drawCloud(center: Offset, width: Float, color: Color) {
    val h = width * 0.22f
    drawRoundRect(color, Offset(center.x - width / 2, center.y - h), Size(width, h), CornerRadius(h / 2))
    drawCircle(color, width * 0.2f, Offset(center.x - width * 0.12f, center.y - h))
    drawCircle(color, width * 0.27f, Offset(center.x + width * 0.1f, center.y - h * 1.2f))
}

/** Sunrise and sunset suns get their own colours; any other time is the day sun. */
internal fun sunColor(window: TimeOfDay): Color = when (window) {
    TimeOfDay.SUNRISE -> SunriseSun
    TimeOfDay.SUNSET -> SunsetSun
    else -> DaySun
}

/** A disc of [radius] with eight short rays. The rays reach out to twice the radius. */
fun DrawScope.drawSun(center: Offset, radius: Float, color: Color) {
    val inner = radius * 1.35f
    val outer = radius * 2f
    for (i in 0 until 8) {
        val a = i * Math.PI / 4
        val dx = cos(a).toFloat()
        val dy = sin(a).toFloat()
        drawLine(
            color,
            start = Offset(center.x + dx * inner, center.y + dy * inner),
            end = Offset(center.x + dx * outer, center.y + dy * outer),
            strokeWidth = radius * 0.32f,
            cap = StrokeCap.Round,
        )
    }
    drawCircle(color, radius, center)
}

/**
 * The moon in [phase]: a dark disc, the lit part on top, then an outline. The lit part is the outer half on the lit
 * side (right when waxing) closed by a terminator half-ellipse of half-width `r·|1−2k|`, where k is the lit fraction.
 * The terminator bulges toward the lit side for a crescent and away from it for a gibbous moon.
 */
fun DrawScope.drawMoon(center: Offset, radius: Float, phase: MoonPhase) {
    drawCircle(MoonDark, radius, center)
    val k = phase.illuminated.coerceIn(0.0, 1.0)
    val halfWidth = max(radius * abs(1 - 2 * k).toFloat(), 0.01f)
    val crescent = k < 0.5
    val bulgeRight = phase.waxing == crescent
    val lit = Path().apply {
        moveTo(center.x, center.y - radius)
        arcTo(
            Rect(center, radius), startAngleDegrees = -90f,
            sweepAngleDegrees = if (phase.waxing) 180f else -180f, forceMoveTo = false,
        )
        arcTo(
            Rect(center.x - halfWidth, center.y - radius, center.x + halfWidth, center.y + radius),
            startAngleDegrees = 90f, sweepAngleDegrees = if (bulgeRight) -180f else 180f, forceMoveTo = false,
        )
        close()
    }
    drawPath(lit, MoonLit)
    drawCircle(MoonOutline, radius, center, style = Stroke(width = radius * 0.115f))
}

/** A 28×22dp picture of when [log] was weighed: a rising or setting sun, the day sun, the moon, or a dash. */
@Composable
fun TimeIcon(log: WeightLog, modifier: Modifier = Modifier) {
    val minute = log.minuteOfDay
    val window = minute?.let(::timeOfDay)
    val phase = remember(log.date, minute) {
        if (window == TimeOfDay.NIGHT) moonPhase(log.date, minute, ZoneId.systemDefault()) else null
    }
    val description = when (window) {
        TimeOfDay.SUNRISE -> "Sunrise"
        TimeOfDay.MIDDAY, TimeOfDay.AFTERNOON -> "Day"
        TimeOfDay.SUNSET -> "Sunset"
        TimeOfDay.NIGHT -> "Night"
        null -> "No time"
    }
    Canvas(modifier.size(28.dp, 22.dp).semantics { contentDescription = description }) {
        // The mockup is drawn on a 28×22 grid; u is one grid unit.
        val u = size.width / 28f
        fun at(x: Float, y: Float) = Offset(x * u, y * u)
        when (window) {
            TimeOfDay.SUNRISE, TimeOfDay.SUNSET -> {
                clipRect(bottom = 15f * u) { drawSun(at(14f, 15f), 4.5f * u, sunColor(window)) }
                val horizon = if (window == TimeOfDay.SUNRISE) SunriseHorizon else SunsetHorizon
                drawLine(horizon, at(3f, 15.5f), at(25f, 15.5f), strokeWidth = 1.3f * u, cap = StrokeCap.Round)
            }
            TimeOfDay.MIDDAY, TimeOfDay.AFTERNOON -> drawSun(at(14f, 11f), 4.5f * u, DaySun)
            TimeOfDay.NIGHT -> drawMoon(at(14f, 11f), 6.5f * u, phase!!)
            null -> drawLine(NoTimeGrey, at(9f, 11f), at(19f, 11f), strokeWidth = 1.6f * u, cap = StrokeCap.Round)
        }
    }
}
