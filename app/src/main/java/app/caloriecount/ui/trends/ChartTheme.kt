package app.caloriecount.ui.trends

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import app.caloriecount.ui.theme.LocalAppStyle
import app.caloriecount.ui.theme.glassPanel
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme

/**
 * Gives a chart the app's colors. On its own, the library follows the phone's dark setting, whatever the app looks like.
 * In a glass theme the chart also gets a panel behind it.
 */
@Composable
internal fun ThemedChart(content: @Composable () -> Unit) {
    val text = MaterialTheme.colorScheme.onSurfaceVariant
    ProvideVicoTheme(rememberM3VicoTheme(lineColor = text.copy(alpha = 0.28f), textColor = text)) {
        val panel = if (LocalAppStyle.current.glass == null) Modifier else Modifier.glassPanel(MaterialTheme.shapes.large).padding(10.dp)
        Box(panel) { content() }
    }
}

/** For axis labels and the marks on bars. The library knows nothing of the app's font. */
@Composable
internal fun chartTextStyle(): TextStyle =
    MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
