package org.strigate.ferrot.presentation.screen.downloads

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.strigate.ferrot.R
import org.strigate.ferrot.domain.model.SaveDownloadsMediaType
import org.strigate.ferrot.helper.SaveHelper
import org.strigate.ferrot.presentation.component.ActionDialog
import org.strigate.ferrot.presentation.theme.LocalDimens
import org.strigate.ferrot.presentation.theme.TextStyles

@Composable
internal fun SaveSelectedDialog(
    enabled: Boolean,
    onSave: (SaveDownloadsMediaType) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val dimens = LocalDimens.current
    var selection by rememberSaveable { mutableStateOf(SaveDownloadsMediaType.VIDEO) }

    ActionDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                text = stringResource(R.string.save_selected),
                style = TextStyles.dialogTitle(),
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(dimens.spacingMedium),
            ) {
                Text(
                    text = stringResource(
                        R.string.save_selected_dialog_description,
                        SaveHelper.relativePath,
                    ),
                )
                Column(
                    modifier = Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(dimens.spacingSmall),
                ) {
                    SaveDownloadsMediaType.entries.forEach { type ->
                        SaveSelectedOption(
                            type = type,
                            selected = selection == type,
                            onClick = { selection = type },
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(R.string.cancel))
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(selection) }, enabled = enabled) {
                Text(text = stringResource(R.string.save))
            }
        },
    )
}

@Composable
private fun SaveSelectedOption(
    type: SaveDownloadsMediaType,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val dimens = LocalDimens.current

    val colors = MaterialTheme.colorScheme
    val contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
    val (icon, label) = when (type) {
        SaveDownloadsMediaType.VIDEO -> Icons.Outlined.VideoFile to R.string.video
        SaveDownloadsMediaType.AUDIO -> Icons.Outlined.AudioFile to R.string.audio
        SaveDownloadsMediaType.BOTH -> Icons.Outlined.PermMedia to R.string.video_and_audio
    }

    Surface(
        shape = RoundedCornerShape(dimens.radiusMedium),
        color = if (selected) colors.primaryContainer else colors.surfaceVariant,
        contentColor = contentColor,
        border = if (selected) BorderStroke(1.dp, colors.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = dimens.spacingXXLarge)
                .selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    onClick = onClick,
                )
                .padding(
                    horizontal = dimens.spacingMedium,
                    vertical = dimens.spacingMediumAlt,
                ),
            horizontalArrangement = Arrangement.spacedBy(dimens.spacingMedium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) contentColor else contentColor.copy(alpha = 0.72f),
            )
            Text(
                modifier = Modifier.weight(1f),
                text = stringResource(label),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (selected) {
                Icon(imageVector = Icons.Outlined.Check, contentDescription = null)
            }
        }
    }
}
