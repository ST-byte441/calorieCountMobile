package app.caloriecount.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.caloriecount.ui.theme.LocalAppStyle

/** Steps through days, months or periods, or an amount. [description] is what screen readers say. */
@Composable
fun ArrowButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    container: Color = LocalAppStyle.current.arrowButton,
) {
    FilledTonalIconButton(
        onClick = onClick, enabled = enabled, modifier = modifier.size(48.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = container, contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = container.copy(alpha = 0.5f),
        ),
    ) {
        Icon(painterResource(icon), contentDescription = description)
    }
}
