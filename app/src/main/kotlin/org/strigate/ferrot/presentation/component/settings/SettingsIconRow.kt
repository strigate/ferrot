package org.strigate.ferrot.presentation.component.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import org.strigate.ferrot.presentation.theme.LocalDimens

data class SettingsIconRowItem(
    val painter: Painter,
    val contentDescription: String?,
    val onClick: () -> Unit,
)

@Composable
fun SettingsIconRow(
    items: List<SettingsIconRowItem>,
    modifier: Modifier = Modifier,
) {
    val dimens = LocalDimens.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = dimens.spacingSmallAlt,
                vertical = dimens.spacingSmall,
            ),
        horizontalArrangement = Arrangement.spacedBy(dimens.zero),
    ) {
        CompositionLocalProvider(
            LocalMinimumInteractiveComponentSize provides dimens.zero,
        ) {
            items.forEach { item ->
                IconButton(
                    modifier = Modifier.size(dimens.iconSmall + dimens.spacingXSmallAlt),
                    onClick = item.onClick,
                ) {
                    Icon(
                        modifier = Modifier.size(dimens.iconXSmall),
                        painter = item.painter,
                        contentDescription = item.contentDescription,
                    )
                }
            }
        }
    }
}
