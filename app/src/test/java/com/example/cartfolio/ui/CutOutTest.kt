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
}
