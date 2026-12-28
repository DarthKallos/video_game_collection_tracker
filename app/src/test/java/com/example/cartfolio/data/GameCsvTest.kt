package com.example.cartfolio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameCsvTest {

    private val zelda = Game(
        name = "Zelda, \"Majora's Mask\"", platform = "Nintendo 64", region = "USA", edition = "Collector's Edition", type = "Game",
        developer = "Nintendo EAD", publisher = "", genre = "Adventure", franchise = "The Legend of Zelda",
        productCode = "NUS-NZSE-USA", barcode = "045496870690", releaseDate = "2000-10-26",
        completeness = Completeness.COMPLETE, progress = Progress.FINISHED, quantity = 2, pricePaid = 189.5, value = 240.0,
        description = "Line one\nline two", infoUrl = "https://example.com/z", imageUrl = "https://example.com/z.jpg",
        status = GameStatus.FOR_TRADE, notes = "=SUM(A1), 日本語", dateAdded = 0,
    )

    @Test fun exportReadsBackTheSame() {
        val back = GameCsv.read(GameCsv.write(listOf(zelda)))!!.single()
        assertEquals(zelda.copy(publisher = null, dateAdded = back.dateAdded), back)
    }

    @Test fun formulasAreMadeSafe() = assertTrue(GameCsv.write(listOf(zelda)).contains("\"'=SUM(A1), 日本語\""))

    @Test fun columnsInAnyOrderAndUnknownOnesIgnored() {
        val g = GameCsv.read("Shoe size,platform,NAME\r\n9,Saturn,Nights\r\n,,\r\n")!!.single()
        assertEquals("Nights", g.name)
        assertEquals("Saturn", g.platform)
        assertEquals(GameStatus.OWNED, g.status)
    }

    @Test fun otherFilesAreRejected() = assertNull(GameCsv.read("Title,Author(s)\r\nDune,Frank Herbert"))

    @Test fun textList() = assertEquals(
        "Wanted (1 game)\n\n• EarthBound (Super Nintendo · USA, Loose)\n",
        GameCsv.text(
            listOf(Game(name = "EarthBound", platform = "Super Nintendo", region = "USA", completeness = Completeness.LOOSE)),
            "Wanted",
        ),
    )

    @Test fun prices() {
        assertEquals(24.99, parsePrice("$24.99")!!, 0.0)
        assertEquals(1299.0, parsePrice("1,299.00")!!, 0.0)
        assertEquals(24.9, parsePrice("24,9")!!, 0.0)
        assertEquals(1299.5, parsePrice("1.299,50")!!, 0.0)
        assertNull(parsePrice(""))
    }

    @Test fun totalCountsOnlyGamesInHand() {
        val list = listOf(zelda, Game(name = "a", value = 10.0), Game(name = "b", value = 99.0, status = GameStatus.WANTED))
        assertEquals(490.0, list.totalValue()!!, 0.0)
        assertNull(listOf(Game(name = "c")).totalValue())
    }
}
