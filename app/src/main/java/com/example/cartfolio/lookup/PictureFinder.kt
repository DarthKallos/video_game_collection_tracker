package com.example.cartfolio.lookup

import android.content.Context
import com.example.cartfolio.data.Game
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Finds other pictures of a game, so the user can pick the one that matches theirs. */
object PictureFinder {

    /** [problem] says why there may be more pictures than were found. */
    class Found(val images: List<String>, val problem: String? = null)

    suspend fun find(context: Context, game: Game): Found = withContext(Dispatchers.IO) {
        // Covers of the same game from every region
        val covers = GameCatalog.get(context).versions(game.name, game.platform?.takeIf { it.isNotBlank() }).flatMap { it.images }
        // The page this game came from often has more angles
        val fromPage = game.infoUrl?.let(PageReader::findLink)
            ?.let { PageReader.read(it).candidates }.orEmpty().flatMap { it.images }
        val products = ProductSearch.get(context)
        val byBarcode = game.barcode?.takeIf { it.isNotBlank() }?.let { products.byBarcode(it) }
        val exact = covers + fromPage + byBarcode?.candidates.orEmpty().flatMap { it.images }
        // Only search by name when nothing better turned up, because searches are limited each day
        val byName =
            if (exact.isNotEmpty() || game.name.isBlank()) null
            else products.byName(listOfNotNull(game.name, game.platform).joinToString(" "))
        Found(
            images = exact.ifEmpty { byName?.candidates.orEmpty().flatMap { it.images } }.distinct().take(48),
            problem = byName?.problem ?: byBarcode?.problem,
        )
    }
}
