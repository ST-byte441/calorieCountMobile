package app.caloriecount.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.caloriecount.ui.theme.Fill
import app.caloriecount.ui.theme.LocalAppStyle
import app.caloriecount.ui.theme.panel

/** Steps through days, months or periods. [description] is what screen readers say. */
@Composable
fun ArrowButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val style = LocalAppStyle.current
    val glass = style.glass != null
    val fill = if (glass) Color.Transparent else style.arrowButton
    val look = if (glass) {
        // Fades each part drawn. An ordinary alpha layer would cut the shadow off square.
        Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.6f; compositingStrategy = CompositingStrategy.ModulateAlpha }
            .panel(CircleShape, Fill(fill))
    } else Modifier
    FilledTonalIconButton(
        onClick = onClick, enabled = enabled, modifier = modifier.size(48.dp).then(look),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = fill, contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = fill.copy(alpha = fill.alpha * 0.5f),
        ),
    ) {
        Icon(painterResource(icon), contentDescription = description)
    }
}
