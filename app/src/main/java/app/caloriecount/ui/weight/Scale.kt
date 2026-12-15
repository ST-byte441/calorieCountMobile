package app.caloriecount.ui.weight

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.caloriecount.data.db.WeightLog
import app.caloriecount.domain.arcFraction
import app.caloriecount.domain.isSunUp
import app.caloriecount.domain.moonPhase
import app.caloriecount.domain.timeOfDay
import app.caloriecount.ui.format.formatWeight
import java.time.ZoneId
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Platform = Color(0xFFE8DEF8)
private val PlatformEdge = Color(0xFFB9A8D8)
private val FootPad = Color(0xFFD6C8EF)
private val LcdBackground = Color(0xFF21182E)
private val LcdDigits = Color(0xFFB6F5C2)

// The drawing follows the approved mockup, on a 240×206 grid. The arc is half an ellipse centred above the platform,
// a little wider than it and low: half-width 96, height 30.
private const val GRID_W = 240f
private const val GRID_H = 206f
private const val ARC_CX = 120f
private const val ARC_BASE_Y = 44f
private const val ARC_HALF_WIDTH = 96f
private const val ARC_HEIGHT = 30f
private const val SUN_R = 5f
private const val MOON_R = 7f

/**
 * A digital bathroom scale showing [shown]'s weight, with a small sun or moon above it marking when it was logged.
 * An untimed weigh-in leaves the sky empty, and `null` blanks the display. [flash] tints the display "saved" green.
 */
@Composable
fun Scale(shown: WeightLog?, flash: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val target = shown?.weightLb?.toFloat()
    // Keep the last weight so a blank day doesn't make the next weight count up from zero.
    val held = remember { floatArrayOf(target ?: 0f) }
    if (target != null) held[0] = target
    val animatedWeight by animateFloatAsState(held[0], label = "weight")

    val minute = shown?.minuteOfDay
    val sunUp = minute?.let(::isSunUp)
    val targetFraction = minute?.let(::arcFraction) ?: 0f
    // A new Animatable when the body switches between sun and moon, so it appears in place instead of sliding back.
    val fraction = remember(sunUp) { Animatable(targetFraction) }
    LaunchedEffect(fraction, targetFraction) { fraction.animateTo(targetFraction) }
    val sunColor by animateColorAsState(
        minute?.let { sunColor(timeOfDay(it)) } ?: DaySun, label = "sunColor",
    )
    val phase = remember(shown?.date, minute) {
        if (shown != null && minute != null && !isSunUp(minute)) moonPhase(shown.date, minute, ZoneId.systemDefault())
        else null
    }
    val lcd by animateColorAsState(if (flash) SavedGreen else LcdBackground, label = "lcd")
    val digits by animateColorAsState(if (flash) Color.White else LcdDigits, label = "digits")

    val description = if (shown == null) "Scale, no weigh-in. Tap to log"
    else "Scale, ${formatWeight(shown.weightLb)}. Tap to log"
    val number = when {
        shown == null -> ""
        animatedWeight == target -> formatWeight(shown.weightLb).removeSuffix(" lb")
        else -> String.format(Locale.US, "%.1f", animatedWeight)
    }

    BoxWithConstraints(modifier.width(240.dp).aspectRatio(GRID_W / GRID_H)) {
        val unit = maxWidth / GRID_W
        Canvas(Modifier.fillMaxSize()) {
            val u = size.width / GRID_W
            if (sunUp != null) {
                val angle = fraction.value * PI
                val center = Offset(
                    (ARC_CX - ARC_HALF_WIDTH * cos(angle).toFloat()) * u,
                    (ARC_BASE_Y - ARC_HEIGHT * sin(angle).toFloat()) * u,
                )
                if (sunUp) drawSun(center, SUN_R * u, sunColor) else phase?.let { drawMoon(center, MOON_R * u, it) }
            }
            drawRoundRect(Platform, Offset(40f * u, 52f * u), Size(160f * u, 150f * u), CornerRadius(28f * u))
            drawRoundRect(
                PlatformEdge, Offset(40f * u, 52f * u), Size(160f * u, 150f * u), CornerRadius(28f * u),
                style = Stroke(2f * u),
            )
            drawRoundRect(lcd, Offset(70f * u, 70f * u), Size(100f * u, 40f * u), CornerRadius(9f * u))
            for (x in listOf(66f, 134f)) {
                drawRoundRect(FootPad, Offset(x * u, 124f * u), Size(40f * u, 66f * u), CornerRadius(19f * u))
            }
        }
        // The platform is the button, so its ripple follows the platform's shape and the sky stays inert.
        Box(
            Modifier
                .offset(unit * 40, unit * 52)
                .size(unit * 160, unit * 150)
                .clip(RoundedCornerShape(unit * 28))
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
        ) {
            Box(
                Modifier.offset(unit * 30, unit * 18).size(unit * 100, unit * 40),
                contentAlignment = Alignment.Center,
            ) {
                if (shown != null) {
                    // Sized to the drawing, not the font scale, so the number always fits the display.
                    val density = LocalDensity.current
                    Row {
                        Text(
                            number,
                            Modifier.alignByBaseline(),
                            color = digits,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = with(density) { (unit * 20).toSp() },
                            maxLines = 1,
                        )
                        Text(
                            "lb",
                            Modifier.alignByBaseline().padding(start = unit * 3),
                            color = digits,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = with(density) { (unit * 11).toSp() },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
