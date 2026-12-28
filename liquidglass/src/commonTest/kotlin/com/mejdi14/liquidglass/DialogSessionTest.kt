package com.mejdi14.liquidglass

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DialogSessionTest {
    @Test
    fun alertIgnoresOutsideAndDisabledConfirmWithoutLosingCancellation() {
        val session = DialogSession()
        val reasons = mutableListOf<GlassDialogDismissReason>()
        assertFalse(session.dismiss(GlassDialogDismissReason.Outside, true, reasons::add))
        assertFalse(session.confirm(false) { error("Disabled") })
        assertFalse(session.pending)
        assertTrue(session.dismiss(GlassDialogDismissReason.Cancel, true, reasons::add))
        assertEquals(listOf(GlassDialogDismissReason.Cancel), reasons)
    }

    @Test
    fun onlyOneRequestPerDecisionEvenOnReentryOrAfterDisposal() {
        val session = DialogSession()
        var confirmations = 0
        assertTrue(session.dismiss(GlassDialogDismissReason.Outside, false) {
            assertFalse(session.confirm(true) { confirmations++ })
        })
        assertFalse(session.dismiss(GlassDialogDismissReason.Back, false) { error("Duplicate") })
        session.resume()
        assertTrue(session.confirm(true) { confirmations++ })
        assertFalse(session.dismiss(GlassDialogDismissReason.Cancel, false) { error("Already confirmed") })
        session.close()
        session.resume()
        assertFalse(session.confirm(true) { confirmations++ })
        assertEquals(1, confirmations)
    }
}
