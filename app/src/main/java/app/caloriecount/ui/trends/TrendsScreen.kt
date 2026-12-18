package app.caloriecount.ui.trends

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caloriecount.ui.theme.Fill
import app.caloriecount.ui.theme.glassPanel
import app.caloriecount.ui.theme.panel
import app.caloriecount.R
import app.caloriecount.domain.TrendRange
import app.caloriecount.ui.common.ArrowButton
import java.time.LocalDate

@Composable
fun TrendsScreen(vm: TrendsViewModel, onOpenDay: (LocalDate) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val ranges = listOf(TrendRange.WEEK to "Week", TrendRange.MONTH to "Month", TrendRange.THREE_MONTHS to "3M")
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box {
            // The buttons are 40.dp tall inside the 48.dp they need for touch.
            Box(Modifier.matchParentSize().padding(vertical = 4.dp).glassPanel(CircleShape))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ranges.forEachIndexed { i, (r, label) ->
                    SegmentedButton(
                        selected = s.range == r,
                        onClick = { vm.setRange(r) },
                        shape = SegmentedButtonDefaults.itemShape(i, ranges.size),
                        colors = SegmentedButtonDefaults.colors(inactiveContainerColor = Color.Transparent),
                    ) { Text(label) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            ArrowButton(R.drawable.ic_chevron_left, "Previous period", vm::previous)
            Text(s.label, style = MaterialTheme.typography.titleMedium)
            ArrowButton(R.drawable.ic_chevron_right, "Next period", vm::next, enabled = s.canGoForward)
        }
        Text("Calories", style = MaterialTheme.typography.titleSmall)
        CalorieChart(s.bars, onDayClick = onOpenDay)
        StatRow(s.tiles)
        s.counts?.let { SubtleLine(it) }
        Text("Weight", style = MaterialTheme.typography.titleSmall)
        WeightChart(s.weights, s.goalWeightLb, s.period)
        if (s.weightTiles.isNotEmpty()) StatRow(s.weightTiles)
        s.weightRate?.let { SubtleLine(it) }
    }
}

private val TileGap = 8.dp
private val TilePadding = 8.dp
private val MinTileText = 8.sp

/**
 * Stat tiles sharing one row equally, each value and label on one line, shrinking to fit at large font sizes. If even
 * the smallest text would be cut off, the tiles wrap onto more rows instead. (No IntrinsicSize.Min for equal heights:
 * it measures auto-sized text too short.)
 */
@Composable
internal fun StatRow(tiles: List<StatTile>) {
    val valueStyle = MaterialTheme.typography.titleMedium
    val labelStyle = MaterialTheme.typography.bodySmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val share = (maxWidth - TileGap * (tiles.size - 1)) / tiles.size - TilePadding * 2
        val sharePx = with(density) { share.toPx() }
        val fitsOneRow = tiles.all { t ->
            listOf(t.value to valueStyle, t.label to labelStyle).all { (text, style) ->
                measurer.measure(text, style.copy(fontSize = MinTileText), softWrap = false, maxLines = 1).size.width <= sharePx
            }
        }
        if (fitsOneRow) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                tiles.forEach { StatTileBox(it, Modifier.weight(1f)) }
            }
        } else {
            val rowWidth = maxWidth
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TileGap), verticalArrangement = Arrangement.spacedBy(TileGap),
            ) {
                tiles.forEach { StatTileBox(it, Modifier.widthIn(max = rowWidth)) }
            }
        }
    }
}

@Composable
private fun StatTileBox(t: StatTile, modifier: Modifier) {
    Box(modifier.panel(MaterialTheme.shapes.medium, Fill(MaterialTheme.colorScheme.surfaceContainerHigh))) {
        Column(Modifier.padding(TilePadding)) {
            OneLine(t.value, MaterialTheme.typography.titleMedium, MaterialTheme.colorScheme.onSurface)
            OneLine(t.label, MaterialTheme.typography.bodySmall, MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun OneLine(text: String, style: TextStyle, color: Color) {
    Text(
        text, style = style, color = color, maxLines = 1, softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = MinTileText, maxFontSize = style.fontSize),
    )
}

@Composable
private fun SubtleLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
