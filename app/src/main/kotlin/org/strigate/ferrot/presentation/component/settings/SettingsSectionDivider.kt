package org.strigate.ferrot.presentation.component.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.strigate.ferrot.presentation.theme.LocalDimens

@Composable
fun SettingsSectionDivider() {
    val dimens = LocalDimens.current
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = dimens.spacingMedium),
        thickness = dimens.dividerThin,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
fun IconAlignedSettingsSectionDivider() {
    val dimens = LocalDimens.current
    HorizontalDivider(
        modifier = Modifier.padding(
            start = dimens.spacingMedium + dimens.iconXSmallAlt + dimens.spacingMediumAlt,
            end = dimens.spacingMedium,
        ),
        thickness = dimens.dividerThin,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}
