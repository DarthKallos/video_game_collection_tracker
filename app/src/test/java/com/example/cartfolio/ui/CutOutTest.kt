package com.example.cartfolio.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CutOutTest {

    private val white = 0xFFFFFFFF.toInt()
    private val red = 0xFFCC0000.toInt()

    /** A red ring on white, with white inside the ring. */
    private fun ring() = IntArray(40 * 40) { i ->
        val x = i % 40
        val y = i / 40
        val inside = x in 10..29 && y in 5..34
        val hole = x in 15..24 && y in 15..24
        if (inside && !hole) red else white
    }

    @Test fun clearsOutsideKeepsInsideAndCrops() {
        val px = ring()
        val box = CutOut.apply(px, 40, 40)!!
        assertEquals(listOf(10, 5, 20, 30), listOf(box.left, box.top, box.width, box.height))
        assertEquals(white, px[20 * 40 + 20])
        assertEquals(red, px[5 * 40 + 10])
    }

    @Test fun ordinaryPhotosAreLeftAlone() = assertNull(CutOut.apply(IntArray(1600) { 0xFF336699.toInt() }, 40, 40))

    @Test fun allWhiteIsLeftAlone() = assertNull(CutOut.apply(IntArray(1600) { white }, 40, 40))

    /** A PS5 case on white: a white banner with dark logos in the middle of it, then the artwork. */
    private fun ps5(logos: Boolean = true, lean: Int = 0) = IntArray(200 * 200) { i ->
        val y = i / 200
        val x = i % 200 - if (lean > 0) y / lean else 0
        when {
            y in 38..174 && x in 40..159 -> red
            logos && y in 27..32 && (x in 45..52 || x in 85..115) -> 0xFF101010.toInt()
            else -> white
        }
    }

    private fun bounds(b: CutOut.Box?) = b?.let { listOf(it.left, it.top, it.width, it.height) }

    @Test fun keepsTheWhiteBannerOfPs5Cases() {
        for (header in listOf(WhiteHeader.YES, WhiteHeader.MAYBE)) {
            val px = ps5()
            assertEquals(listOf(40, 22, 120, 153), bounds(CutOut.apply(px, 200, 200, header)))
            assertEquals(white, px[22 * 200 + 40]) // the banner stays solid to its corner
            assertEquals(white, px[37 * 200 + 159])
        }
    }

    @Test fun findsTheBannerWithoutItsLogos() =
        assertEquals(listOf(40, 25, 120, 150), bounds(CutOut.apply(ps5(logos = false), 200, 200, WhiteHeader.YES)))

    @Test fun onlyCropsTheMarginsWhenTheBannerCannotBePlaced() {
        val px = ps5(lean = 6)
        val box = CutOut.apply(px, 200, 200, WhiteHeader.YES)!!
        assertEquals(ps5(lean = 6).toList(), px.toList())
        assertEquals(true, box.top in 15..26 && box.left in 36..46 && box.width < 170)
    }

    /** The blue rim of the case closes the banner at the top and right, but not at the left. */
    private fun ps5WithRim(top: Int) = IntArray(200 * 200) { i ->
        val x = i % 200
        val y = i / 200 - top
        when {
            y in 0..3 && x in 40..159 || y in 0..150 && x in 156..159 -> 0xFF1050E0.toInt()
            y in 17..150 && x in 40..159 -> red
            y in 8..13 && x in 50..90 -> 0xFF101010.toInt()
            y in 151..153 && x in 60..165 -> 0xFFE8E8E8.toInt() // a shadow
            else -> white
        }
    }

    @Test fun trimsCasesWhoseRimLeavesTheBannerOpen() {
        val px = ps5WithRim(20)
        assertEquals(listOf(40, 20, 120, 151), bounds(CutOut.apply(px, 200, 200, WhiteHeader.YES)))
        assertEquals(white, px[30 * 200 + 40])
    }

    @Test fun otherPlatformsAreTrimmedAsBefore() =
        assertEquals(listOf(40, 27, 120, 148), bounds(CutOut.apply(ps5(), 200, 200, WhiteHeader.NO)))

    @Test fun onlyPs5GamesMustHaveAWhiteBanner() {
        assertEquals(WhiteHeader.YES, WhiteHeader.of("PlayStation 5", "Game"))
        assertEquals(WhiteHeader.YES, WhiteHeader.of("ps5", null))
        assertEquals(WhiteHeader.MAYBE, WhiteHeader.of(null, null))
        assertEquals(WhiteHeader.NO, WhiteHeader.of("PlayStation 4", "Game"))
        assertEquals(WhiteHeader.NO, WhiteHeader.of("PlayStation 5", "Controller"))
    }
}
