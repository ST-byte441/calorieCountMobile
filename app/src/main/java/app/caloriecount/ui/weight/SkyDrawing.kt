package app.caloriecount.ui.weight

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
        TimeOfDay.DAY -> "Day"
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
            TimeOfDay.DAY -> drawSun(at(14f, 11f), 4.5f * u, DaySun)
            TimeOfDay.NIGHT -> drawMoon(at(14f, 11f), 6.5f * u, phase!!)
            null -> drawLine(NoTimeGrey, at(9f, 11f), at(19f, 11f), strokeWidth = 1.6f * u, cap = StrokeCap.Round)
        }
    }
}
