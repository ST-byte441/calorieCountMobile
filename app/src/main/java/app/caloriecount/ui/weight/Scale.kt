package app.caloriecount.ui.weight

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import app.caloriecount.ui.format.formatWeight
import app.caloriecount.ui.theme.Fill
import app.caloriecount.ui.theme.LocalAppStyle
import app.caloriecount.ui.theme.panel
import java.util.Locale

/** The display glows the same green in every theme. */
private val LcdDigits = Color(0xFFB6F5C2)

// The scale is drawn on a grid 280 wide and 252 high, with its caption underneath. The sky behind it (SkyBackdrop) uses
// the same grid, so the arc sits above the platform and the hills behind it wherever the scale is on screen.
internal const val GRID_W = 280f
internal const val GRID_H = 252f
private const val PLATFORM_X = 60f
private const val PLATFORM_Y = 92f

/**
 * A digital bathroom scale showing [shown]'s weight, with "Tap the scale to log" underneath. `null` blanks the display.
 * [flash] tints the display "saved" green. The sky and the sun or moon behind it are drawn by [SkyBackdrop].
 */
@Composable
fun Scale(
    shown: WeightLog?, flash: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier,
    caption: Color = MaterialTheme.colorScheme.primary,
) {
    val style = LocalAppStyle.current.weight.scale
    val glass = LocalAppStyle.current.glass
    val target = shown?.weightLb?.toFloat()
    // Keep the last weight so a blank day doesn't make the next weight count up from zero.
    val held = remember { floatArrayOf(target ?: 0f) }
    if (target != null) held[0] = target
    val animatedWeight by animateFloatAsState(held[0], label = "weight")
    val lcd by animateColorAsState(if (flash) SavedGreen else style.display, label = "lcd")
    val digits by animateColorAsState(if (flash) Color.White else LcdDigits, label = "digits")

    val description = if (shown == null) "Scale, no weigh-in. Tap to log"
    else "Scale, ${formatWeight(shown.weightLb)}. Tap to log"
    val number = when {
        shown == null -> ""
        animatedWeight == target -> formatWeight(shown.weightLb).removeSuffix(" lb")
        else -> String.format(Locale.US, "%.1f", animatedWeight)
    }

    Column(modifier.widthIn(max = 320.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(GRID_W / GRID_H)) {
            val unit = maxWidth / GRID_W
            if (glass != null) {
                Box(
                    Modifier.offset(unit * PLATFORM_X, unit * PLATFORM_Y).size(unit * 160, unit * 150)
                        .panel(RoundedCornerShape(unit * 28), Fill(style.platform)),
                )
            }
            Canvas(Modifier.fillMaxSize()) {
                val u = size.width / GRID_W
                val origin = Offset(PLATFORM_X * u, PLATFORM_Y * u)
                if (glass == null) {
                    drawRoundRect(style.platform, origin, Size(160f * u, 150f * u), CornerRadius(28f * u))
                    drawRoundRect(style.edge, origin, Size(160f * u, 150f * u), CornerRadius(28f * u), style = Stroke(2f * u))
                }
                drawRoundRect(lcd, origin + Offset(30f * u, 18f * u), Size(100f * u, 40f * u), CornerRadius(9f * u))
                for (x in listOf(26f, 94f)) {
                    val pad = origin + Offset(x * u, 72f * u)
                    drawRoundRect(style.footPad, pad, Size(40f * u, 66f * u), CornerRadius(19f * u))
                    if (glass != null) drawRoundRect(glass.rim, pad, Size(40f * u, 66f * u), CornerRadius(19f * u), style = Stroke(1.2f * u))
                }
            }
            // The platform is the button, so its ripple follows the platform's shape and the sky stays inert.
            Box(
                Modifier
                    .offset(unit * PLATFORM_X, unit * PLATFORM_Y)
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
        Text(
            "Tap the scale to log",
            style = MaterialTheme.typography.bodySmall,
            color = caption,
            modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
        )
    }
}
