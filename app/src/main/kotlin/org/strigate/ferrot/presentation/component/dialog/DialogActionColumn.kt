package org.strigate.ferrot.presentation.component.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import org.strigate.ferrot.presentation.theme.LocalDimens

private enum class ActionSlot { Measurement, Content }

@Composable
internal fun DialogActionColumn(
    spacing: Dp,
    actions: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val dimens = LocalDimens.current
    val scrollState = rememberScrollState()
    SubcomposeLayout(modifier = modifier) { constraints ->
        val actionHeight = subcompose(ActionSlot.Measurement) {
            Box(modifier = Modifier.clearAndSetSemantics {}) { actions() }
        }.single().measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)).height

        val pinned = shouldPinDialogActions(
            availableHeight = constraints.maxHeight,
            actionHeight = actionHeight,
            spacing = spacing.roundToPx(),
            minimumBodyHeight = dimens.spacingXXLarge.roundToPx(),
        )
        val column = subcompose(ActionSlot.Content) {
            Column(
                modifier = if (pinned) Modifier else Modifier.verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(spacing),
            ) {
                val body = if (pinned) {
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(scrollState)
                } else {
                    Modifier
                }
                Box(modifier = body) { content() }
                actions()
            }
        }.single().measure(constraints)
        layout(column.width, column.height) {
            column.placeRelative(0, 0)
        }
    }
}

internal fun shouldPinDialogActions(
    availableHeight: Int,
    actionHeight: Int,
    spacing: Int,
    minimumBodyHeight: Int,
): Boolean = availableHeight - actionHeight - spacing >= minimumBodyHeight
