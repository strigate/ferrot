package org.strigate.ferrot.presentation.component.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import org.strigate.ferrot.presentation.theme.LocalDimens

@Composable
fun SettingsSection(
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    title: String? = null,
    content: @Composable () -> Unit,
) {
    val dimens = LocalDimens.current
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            width = dimens.dividerThin,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
        ),
        tonalElevation = dimens.tonalElevationHigh,
        shadowElevation = dimens.zero,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (title != null || icon != null) {
                SettingsSectionHeader(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = dimens.spacingMedium,
                            top = dimens.spacingMedium,
                            end = dimens.spacingMedium,
                            bottom = dimens.spacingXSmallAlt,
                        ),
                    icon = icon,
                    title = title,
                )
            }
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                content()
            }
        }
    }
}
