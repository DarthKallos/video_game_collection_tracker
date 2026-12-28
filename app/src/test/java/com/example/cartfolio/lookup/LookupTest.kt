package com.example.cartfolio.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LookupTest {

    companion object {
        private val catalog by lazy {
            File("src/main/assets/games.tsv").bufferedReader().use { GameCatalog(it.lineSequence(), "US") }
        }
    }

    private fun first(query: String) = catalog.search(query).first().let { "${it.name}|${it.platform}|${it.region}" }

    @Test fun exactTitleInTheHomeRegionComesFirst() {
        assertEquals("Chrono Trigger|Super Nintendo|USA", first("chrono trigger"))
        assertEquals("The Legend of Zelda: Ocarina of Time|Nintendo 64|USA", first("zelda ocarina n64"))
        assertEquals("Final Fantasy VII|PlayStation|USA", first("final fantasy 7 ps1"))
        // Titles that start with the word don't push the user's own region down
        assertEquals("USA", catalog.search("zelda n64").first().region)
        assertEquals("Super Mario Odyssey|Nintendo Switch|World", first("Super Mario Odyssey"))
    }

    @Test fun looseSpelling() {
        assertEquals("Pokémon Red Version", catalog.search("pokemon red game boy").first().name)
        assertTrue(catalog.search("spiderman ps2").isNotEmpty())
        assertTrue(catalog.search("yoshis island").isNotEmpty())
        assertTrue(catalog.search("mega man 1 nes").none { it.name.contains("Mega Man 2") })
    }

    @Test fun otherSearchesFindNothing() {
        assertTrue(catalog.search("Elden Ring ps5").isEmpty())
        assertTrue(catalog.search("snes").isEmpty())
        assertTrue(catalog.search("  ").isEmpty())
    }

    @Test fun productCodesAndBarcodes() {
        assertEquals("Chrono Trigger", catalog.search("SNS-ACTE-USA").single().name)
        val snake = catalog.byBarcode("083717200734").single()
        assertEquals("Metal Gear Solid 3: Snake Eater", snake.name)
        assertEquals("USA", snake.region)
        assertEquals("SLUS-20915", snake.productCode)
        // The scanner can report the same code with a leading zero
        assertEquals("Metal Gear Solid 3: Snake Eater", catalog.byBarcode("0083717200734").single().name)
    }

    @Test fun coverAddress() = assertEquals(
        "https://raw.githubusercontent.com/libretro-thumbnails/Nintendo_-_Super_Nintendo_Entertainment_System/master/" +
            "Named_Boxarts/Chrono%20Trigger%20%28USA%29.png",
        catalog.search("chrono trigger snes").first().images.single(),
    )

    @Test fun titlesReadFromABox() {
        val hits = catalog.fromBox("SUPER NINTENDO\nENTERTAINMENT SYSTEM\nCHRONO TRIGGER\nSQUARESOFT\nLICENSED BY NINTENDO")
        assertEquals("Chrono Trigger", hits.first().name)
        assertEquals("Super Nintendo", hits.first().platform)
        assertTrue(catalog.fromBox("best before end").isEmpty())
    }

    @Test fun shopTitles() {
        fun parsed(s: String) = TitleParser.parse(s).let { listOf(it.name, it.platform, it.edition, it.type) }
        assertEquals(listOf("Super Mario Odyssey", "Nintendo Switch", null, "Game"), parsed("Super Mario Odyssey - Nintendo Switch"))
        assertEquals(listOf("Halo 3", "Xbox 360", "Limited Edition", "Game"), parsed("Halo 3 Limited Edition (Microsoft Xbox 360) [Video Game]"))
        assertEquals(listOf("Elden Ring", "PlayStation 5", null, "Game"), parsed("Elden Ring for Sony PlayStation 5 - Brand New"))
        assertEquals(listOf("Mario Kart World", "Nintendo Switch 2", null, "Game"), parsed("Mario Kart World, Nintendo Switch 2"))
        assertEquals(listOf("Forza Horizon 5", "Xbox Series X|S", null, "Game"), parsed("Forza Horizon 5 - Xbox Series X, Xbox One"))
        assertEquals(listOf("The Moons of Saturn", null, null, "Game"), parsed("The Moons of Saturn"))
        assertEquals("Controller", TitleParser.parse("Sony DualShock 4 Wireless Controller for PlayStation 4").type)
        assertEquals("Console", TitleParser.parse("Nintendo Switch OLED Console - White").type)
    }

    @Test fun shopResultsGetTheListsDetails() {
        val shop = GameCandidate("Chrono Trigger", "Super Nintendo", barcode = "662248912028", publisher = "Squaresoft Inc", images = listOf("https://x.test/a.jpg"), source = "UPCitemdb")
        val full = GameLookup.withDetails(catalog, shop)
        assertEquals("USA", full.region)
        assertEquals("SNS-ACTE-USA", full.productCode)
        assertEquals("662248912028", full.barcode)
        assertEquals(2, full.images.size)
        assertEquals("UPCitemdb", full.source)
        // Not sold in Europe, so nothing is claimed about that copy's version
        assertNull(GameLookup.withDetails(catalog, shop.copy(barcode = "5030930000000")).region)
        assertEquals(shop.copy(platform = null), GameLookup.withDetails(catalog, shop.copy(platform = null)))
    }

    @Test fun barcodesSayWhereTheyWereSold() {
        assertEquals("USA", GameLookup.soldIn("045496590741"))
        assertEquals("Europe", GameLookup.soldIn("5030930000000"))
        assertEquals("Japan", GameLookup.soldIn("4902370517002"))
        // Sony uses the same numbers in the USA and Europe
        assertNull(GameLookup.soldIn("711719694328"))
    }

    @Test fun barcodes() {
        assertTrue(GameLookup.isBarcode("045496 590741"))
        assertFalse(GameLookup.isBarcode("SLUS-00594"))
        assertFalse(GameLookup.isBarcode("1942"))
    }

    @Test fun nameSearchDropsOtherProducts() {
        val body = """{"code":"OK","items":[
            {"title":"Halo Mug","category":"Kitchen","upc":"1"},
            {"title":"Halo Infinite - Xbox One","brand":"Microsoft","category":"Software > Video Game Software","upc":"2",
             "images":["http://a.com/x.jpg"]}]}"""
        val only = BarcodeDatabase.parse(body, onlyGames = true)!!.single()
        assertEquals("Halo Infinite", only.name)
        assertEquals("Xbox One", only.platform)
        assertEquals("https://a.com/x.jpg", only.images.single())
        assertEquals(2, BarcodeDatabase.parse(body, onlyGames = false)!!.size)
        assertNull(BarcodeDatabase.parse("<html>", false))
    }

    @Test fun searchesSayTheyAreAboutGames() {
        assertEquals("Elden Ring video game", BarcodeDatabase.searchText("Elden Ring"))
        assertEquals("Elden Ring PS5", BarcodeDatabase.searchText("Elden Ring PS5"))
    }

    @Test fun pageWithProductData() {
        val html = """<html><head><title>x</title>
            <meta content="Shop &amp; Co" property='og:site_name'>
            <script type="application/ld+json">{"@context":"https://schema.org","@graph":[{"@type":"BreadcrumbList"},
            {"@type":["Product"],"name":"Celeste - Nintendo Switch","brand":{"@type":"Brand","name":"Limited Run"},
            "gtin13":"0819976020000","image":["/img/c.jpg"],"description":"<p>Climb &amp; dash</p>"}]}</script></head></html>"""
        val c = PageReader.parse(html, "https://www.shop.com/item/1")!!
        assertEquals("Celeste", c.name)
        assertEquals("Nintendo Switch", c.platform)
        assertEquals("Limited Run", c.publisher)
        assertEquals("0819976020000", c.barcode)
        assertEquals("https://www.shop.com/img/c.jpg", c.images.single())
        assertEquals("Climb & dash", c.description)
        assertEquals("shop.com", c.source)
    }

    @Test fun emptyPage() = assertNull(PageReader.parse("<html></html>", "https://a.b/"))

    @Test fun linksInSharedText() {
        assertEquals("https://a.com/x?y=1", PageReader.findLink("Look at this: https://a.com/x?y=1."))
        assertNull(PageReader.findLink("no link"))
    }
}
