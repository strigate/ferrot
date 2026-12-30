package org.strigate.ferrot.presentation.component.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.strigate.ferrot.presentation.theme.LocalDimens

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    positiveButtonText: String,
    negativeButtonText: String,
    onPositiveClick: () -> Unit,
    onDismissRequest: () -> Unit,
    isDestructive: Boolean = false,
    confirmEnabled: Boolean = true,
    content: (@Composable () -> Unit)? = null,
) {
    val dimens = LocalDimens.current
    val colors = MaterialTheme.colorScheme

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints {
            val availableWidth = (maxWidth - dimens.dialogHorizontalMargin * 2)
                .coerceAtLeast(dimens.zero)
            Surface(
                modifier = Modifier
                    .widthIn(max = minOf(dimens.dialogMaxWidth, availableWidth))
                    .fillMaxWidth(),
                shape = RoundedCornerShape(dimens.radiusXLarge),
                color = colors.background,
                contentColor = colors.onBackground,
                tonalElevation = dimens.tonalElevationLow,
            ) {
                DialogActionColumn(
                    spacing = if (content == null) dimens.spacingLarge else dimens.spacingMedium,
                    actions = {
                        DialogButtons(
                            positiveButtonText = positiveButtonText,
                            negativeButtonText = negativeButtonText,
                            onPositiveClick = onPositiveClick,
                            onDismissRequest = onDismissRequest,
                            isDestructive = isDestructive,
                            confirmEnabled = confirmEnabled,
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = dimens.dialogHorizontalPadding,
                            top = dimens.spacingLarge,
                            end = dimens.dialogHorizontalPadding,
                            bottom = dimens.spacingMedium,
                        ),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(dimens.spacingMedium),
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(
                                if (content == null) dimens.spacingMedium else dimens.spacingSmall,
                            ),
                        ) {
                            Text(text = title, style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        content?.invoke()
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogButtons(
    positiveButtonText: String,
    negativeButtonText: String,
    onPositiveClick: () -> Unit,
    onDismissRequest: () -> Unit,
    isDestructive: Boolean,
    confirmEnabled: Boolean,
) {
    val dimens = LocalDimens.current
    val colors = MaterialTheme.colorScheme
    val buttonModifier = Modifier.heightIn(min = dimens.spacingXXLarge)

    Layout(
        modifier = Modifier.fillMaxWidth(),
        content = {
            Button(
                onClick = onDismissRequest,
                modifier = buttonModifier,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.surfaceContainerHighest,
                    contentColor = colors.onSurface,
                ),
            ) {
                Text(text = negativeButtonText)
            }
            Button(
                onClick = onPositiveClick,
                modifier = buttonModifier,
                enabled = confirmEnabled,
                colors = if (isDestructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = colors.error,
                        contentColor = colors.onError,
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                Text(text = positiveButtonText)
            }
        },
    ) { buttons, constraints ->
        val width = constraints.maxWidth
        val buttonWidth = dialogButtonWidth(
            availableWidth = width,
            gap = dimens.spacingMediumAlt.roundToPx(),
            widestButton = buttons.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) },
        )
        val buttonConstraints = constraints.copy(minWidth = buttonWidth, maxWidth = buttonWidth)
        val cancel = buttons.first().measure(buttonConstraints)
        val confirm = buttons.last().measure(buttonConstraints)
        val stacked = buttonWidth == width
        val confirmY = if (stacked) cancel.height + dimens.spacingSmall.roundToPx() else 0
        layout(width, maxOf(cancel.height, confirmY + confirm.height)) {
            cancel.placeRelative(0, 0)
            confirm.placeRelative(width - buttonWidth, confirmY)
        }
    }
}

internal fun dialogButtonWidth(availableWidth: Int, gap: Int, widestButton: Int): Int {
    val halfWidth = (availableWidth - gap) / 2
    return if (widestButton <= halfWidth) halfWidth else availableWidth
}
