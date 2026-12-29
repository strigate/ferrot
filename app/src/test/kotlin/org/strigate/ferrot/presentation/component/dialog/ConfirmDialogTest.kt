package org.strigate.ferrot.presentation.component.dialog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmDialogTest {
    @Test
    fun dialogButtonWidth_splitsSpaceEvenly_whenBothLabelsFit() {
        val width = dialogButtonWidth(
            availableWidth = 272,
            gap = 12,
            widestButton = 130,
        )

        assertEquals(130, width)
    }

    @Test
    fun dialogButtonWidth_usesFullWidth_whenOneLabelNeedsMoreSpace() {
        val width = dialogButtonWidth(
            availableWidth = 273,
            gap = 12,
            widestButton = 131,
        )

        assertEquals(273, width)
    }

    @Test
    fun shouldPinDialogActions_keepsButtonsVisible_whenBodyHasRoom() {
        val pinned = shouldPinDialogActions(
            availableHeight = 168,
            actionHeight = 104,
            spacing = 16,
            minimumBodyHeight = 48,
        )

        assertTrue(pinned)
    }

    @Test
    fun shouldPinDialogActions_scrollsWholeDialog_whenStackedButtonsCrowdBody() {
        val pinned = shouldPinDialogActions(
            availableHeight = 167,
            actionHeight = 104,
            spacing = 16,
            minimumBodyHeight = 48,
        )

        assertFalse(pinned)
    }
}
