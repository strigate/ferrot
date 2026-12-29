package org.strigate.ferrot.presentation.component.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import org.strigate.ferrot.presentation.theme.LocalDimens

@Composable
internal fun SettingsSectionHeader(
    icon: ImageVector?,
    title: String?,
    modifier: Modifier = Modifier,
) {
    val dimens = LocalDimens.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                modifier = Modifier.size(dimens.iconXSmallAlt),
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (icon != null && title != null) {
            Spacer(modifier = Modifier.width(dimens.spacingMediumAlt))
        }
        if (title != null) {
            Text(
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                text = title,
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}
