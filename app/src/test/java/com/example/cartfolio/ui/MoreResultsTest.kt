package com.example.cartfolio.ui

import com.example.cartfolio.lookup.GameCandidate
import org.junit.Assert.assertEquals
import org.junit.Test

class MoreResultsTest {

    private fun c(name: String, barcode: String? = null) = GameCandidate(name = name, barcode = barcode, source = "t")

    @Test fun newResultsGoLastAndRepeatsAreLeftOut() {
        val shown = listOf(c("a", "1"), c("b"))
        val more = listOf(c("again", "1"), c("b"), c("c", "2"), c("c", "2"))
        assertEquals(listOf("a", "b", "c"), shown.plusNew(more).map { it.name })
    }
}
