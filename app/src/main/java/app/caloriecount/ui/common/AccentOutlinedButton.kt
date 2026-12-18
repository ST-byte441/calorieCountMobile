package app.caloriecount.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/** An outlined button in the accent color. Material's own is grey, which looks disabled next to this app's thin lines. */
@Composable
fun AccentOutlinedButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick, enabled = enabled, colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.primary),
        border = BorderStroke(1.3.dp, if (enabled) colors.outline else colors.outlineVariant),
    ) { Text(text) }
}
