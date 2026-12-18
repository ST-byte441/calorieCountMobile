package app.caloriecount.ui.trends

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnSeries
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerController
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarkerVisibilityListener
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.DashedShape
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor

private val weekdayFmt = DateTimeFormatter.ofPattern("EEE", Locale.US)
private val dayFmt = DateTimeFormatter.ofPattern("d", Locale.US)
private val monthDayFmt = DateTimeFormatter.ofPattern("M/d", Locale.US)

/**
 * What the chart is currently drawing. A new period reaches the chart a moment after it reaches this screen, so labels
 * must come from here: reading the new, shorter list for the old data gave blank labels, which makes Vico throw.
 */
private class DrawnBars(val bars: List<CalorieBar>, val fastMark: Double)

private val drawnBarsKey = ExtraStore.Key<DrawnBars>()

/** Keeps room for the goal when it's above every bar. */
private val goalInRange = object : CartesianLayerRangeProvider {
    override fun getMaxY(minY: Double, maxY: Double, extraStore: ExtraStore): Double =
        maxOf(maxY, extraStore.getOrNull(drawnBarsKey)?.bars?.maxOfOrNull { it.goal }?.toDouble() ?: 0.0, 1.0)
}

/**
 * Calorie bars (one stacked series per [BarKind] so each kind gets its own color) plus a dashed
 * per-day goal line ([GoalLine]). Tapping a bar calls [onDayClick] with that day's date.
 */
@Composable
fun CalorieChart(bars: List<CalorieBar>, onDayClick: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    if (bars.isEmpty()) return
    ThemedChart { Bars(bars, onDayClick, modifier) }
}

@Composable
private fun Bars(bars: List<CalorieBar>, onDayClick: (LocalDate) -> Unit, modifier: Modifier) {
    val maxY = maxOf(bars.maxOf { maxOf(it.calories, it.goal) }, 1).toDouble()
    // Marker heights are half-integers: logged calories are whole numbers, so a logged bar can never
    // equal fastMark, and only FAST bars get the "F" label. (Vico's data-label formatter sees the y value only.)
    val fastMark = floor(maxY * 0.07) + 0.5
    val missingMark = floor(maxY * 0.03) + 0.5

    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(bars) {
        producer.runTransaction {
            columnSeries {
                series(bars.map { if (it.kind == BarKind.NORMAL) it.calories else 0 })
                series(bars.map { if (it.kind == BarKind.OVER) it.calories else 0 })
                series(bars.map { if (it.kind == BarKind.FAST) fastMark else 0.0 })
                series(bars.map { if (it.kind == BarKind.MISSING) missingMark else 0.0 })
            }
            extras { it[drawnBarsKey] = DrawnBars(bars, fastMark) }
        }
    }

    val axisLabel = rememberAxisLabelComponent(style = chartTextStyle())
    val colors = MaterialTheme.colorScheme
    val columnLayer = rememberColumnCartesianLayer(
        columnProvider = ColumnCartesianLayer.ColumnProvider.series(
            rememberLineComponent(fill = Fill(colors.primary), thickness = 12.dp),
            rememberLineComponent(fill = Fill(colors.error), thickness = 12.dp),
            rememberLineComponent(fill = Fill(colors.tertiary), thickness = 12.dp),
            rememberLineComponent(fill = Fill(colors.onSurfaceVariant.copy(alpha = 0.45f)), thickness = 12.dp),
        ),
        mergeMode = { ColumnCartesianLayer.MergeMode.Stacked },
        dataLabel = rememberTextComponent(style = chartTextStyle().copy(color = colors.tertiary)),
        dataLabelValueFormatter = CartesianValueFormatter { context, value, _ ->
            if (value == context.model.extraStore.getOrNull(drawnBarsKey)?.fastMark) "F" else ""
        },
        rangeProvider = goalInRange,
    )
    val goalComponent = rememberLineComponent(
        fill = Fill(colors.onSurfaceVariant), thickness = 1.5.dp, shape = DashedShape(dashLength = 6.dp, gapLength = 4.dp),
    )
    val decorations = remember(goalComponent) {
        listOf(GoalLine(goalComponent) { extras -> extras.getOrNull(drawnBarsKey)?.bars.orEmpty().map { it.goal } })
    }

    val labelFormatter = CartesianValueFormatter { context, x, _ ->
        val drawn = context.model.extraStore.getOrNull(drawnBarsKey)?.bars.orEmpty()
        val d = drawn.getOrNull(x.toInt())?.date
        when {
            d == null -> "–" // never blank, see DrawnBars
            drawn.size <= 7 -> weekdayFmt.format(d)
            drawn.size <= 31 -> dayFmt.format(d)
            else -> monthDayFmt.format(d)
        }
    }

    val clicked = rememberUpdatedState(onDayClick)
    val barsNow = rememberUpdatedState(bars)
    val marker = remember { object : CartesianMarker {} }
    val listener = remember {
        object : CartesianMarkerVisibilityListener {
            override fun onShown(marker: CartesianMarker, targets: List<CartesianMarker.Target>) {
                val t = targets.firstOrNull() ?: return
                barsNow.value.getOrNull(t.x.toInt())?.let { clicked.value(it.date) }
            }
        }
    }

    val chart = rememberCartesianChart(
        columnLayer,
        startAxis = VerticalAxis.rememberStart(label = axisLabel, valueFormatter = CartesianValueFormatter.decimal(0)),
        bottomAxis = HorizontalAxis.rememberBottom(
            label = axisLabel,
            valueFormatter = labelFormatter,
            itemPlacer = HorizontalAxis.ItemPlacer.aligned(
                spacing = { extras ->
                    val count = extras.getOrNull(drawnBarsKey)?.bars?.size ?: 0
                    if (count <= 7) 1 else if (count <= 31) 5 else 14
                },
            ),
        ),
        decorations = decorations,
        marker = marker,
        markerVisibilityListener = listener,
        markerController = CartesianMarkerController.rememberToggleOnTap(),
    )
    Box(modifier.fillMaxWidth().height(220.dp)) {
        // The chart saves its tapped bar, and a restored tap would open that day again each time Trends comes back
        // (after Back, a tab switch or a rotation). Saving nothing makes every visit start with no bar tapped.
        CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
            CartesianChartHost(chart = chart, modelProducer = producer)
        }
    }
}
