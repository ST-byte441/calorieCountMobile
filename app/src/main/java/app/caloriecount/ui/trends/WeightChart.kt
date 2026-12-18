package app.caloriecount.ui.trends

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.caloriecount.data.db.WeightLog
import app.caloriecount.domain.Period
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.lineSeries
import com.patrykandpatrick.vico.compose.cartesian.decoration.HorizontalLine
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.DashedShape
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.data.ExtraStore
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val dateFmt = DateTimeFormatter.ofPattern("M/d", Locale.US)

/** Start of the period the chart is currently drawing, which can lag behind the one on screen (see CalorieChart). */
private val drawnStartKey = ExtraStore.Key<LocalDate>()

/** Line through the weigh-in points only; y-axis fitted to min/max (and goal) +/- 1 lb. */
@Composable
fun WeightChart(
    weights: List<WeightLog>,
    goalWeightLb: Double?,
    period: Period,
    modifier: Modifier = Modifier,
) {
    if (weights.isEmpty()) {
        Box(modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
            Text("No weigh-ins in this period", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    ThemedChart { WeightLine(weights, goalWeightLb, period, modifier) }
}

@Composable
private fun WeightLine(weights: List<WeightLog>, goalWeightLb: Double?, period: Period, modifier: Modifier) {
    val xs = weights.map { ChronoUnit.DAYS.between(period.start, it.date).toDouble() }
    val ys = weights.map { it.weightLb }
    val all = if (goalWeightLb != null) ys + goalWeightLb else ys
    val minY = all.min() - 1.0
    val maxY = all.max() + 1.0

    val producer = remember { CartesianChartModelProducer() }
    LaunchedEffect(weights, period.start) { // the x values count days from the start of the period
        producer.runTransaction {
            lineSeries { series(xs, ys) }
            extras { it[drawnStartKey] = period.start }
        }
    }

    val axisLabel = rememberAxisLabelComponent(style = chartTextStyle())
    val colors = MaterialTheme.colorScheme
    val layer = rememberLineCartesianLayer(
        lineProvider = LineCartesianLayer.LineProvider.series(
            LineCartesianLayer.rememberLine(fill = LineCartesianLayer.LineFill.single(Fill(colors.primary))),
        ),
        rangeProvider = CartesianLayerRangeProvider.fixed(minY = minY, maxY = maxY),
    )
    val goalLine = rememberLineComponent(
        fill = Fill(colors.tertiary),
        thickness = 1.5.dp,
        shape = DashedShape(dashLength = 6.dp, gapLength = 4.dp),
    )
    val decorations = remember(goalWeightLb, goalLine) {
        goalWeightLb?.let { g -> listOf(HorizontalLine(y = { g }, line = goalLine)) } ?: emptyList()
    }
    val chart = rememberCartesianChart(
        layer,
        startAxis = VerticalAxis.rememberStart(label = axisLabel, valueFormatter = CartesianValueFormatter.decimal(0)),
        bottomAxis = HorizontalAxis.rememberBottom(
            label = axisLabel,
            valueFormatter = CartesianValueFormatter { context, x, _ ->
                val start = context.model.extraStore.getOrNull(drawnStartKey) ?: period.start
                dateFmt.format(start.plusDays(x.toLong()))
            },
        ),
        decorations = decorations,
    )
    Box(modifier.fillMaxWidth().height(180.dp)) {
        CartesianChartHost(chart = chart, modelProducer = producer)
    }
}
