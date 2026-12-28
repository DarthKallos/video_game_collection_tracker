package com.example.cartfolio.ui

import com.example.cartfolio.data.Game

enum class SortMode(val label: String) {
    NAME("Name"),
    PLATFORM("Platform"),
    SERIES("Series"),
    PUBLISHER("Publisher"),
    YEAR("Release year"),
    CUSTOM("Custom"),
}

enum class ViewMode { LIST, SHELF, GALLERY }

private val leadingArticle = Regex("""^(the|a|an)\s+""", RegexOption.IGNORE_CASE)
private const val LAST = "\uFFFF"

/** "The Legend of Zelda" sorts under L. */
fun nameKey(name: String): String = name.trim().replace(leadingArticle, "").lowercase()

private fun String?.keyOrLast(): String = this?.takeIf { it.isNotBlank() }?.let(::nameKey) ?: LAST

/** The platform, or the type of thing ("Controller") when it isn't for one platform. */
fun Game.platformOrType(): String? = platform?.takeIf { it.isNotBlank() } ?: type?.takeIf { it.isNotBlank() && it != "Game" }

private fun Game.year(): String? = releaseDate?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }

fun comparatorFor(sort: SortMode): Comparator<Game> = when (sort) {
    SortMode.NAME -> compareBy<Game>({ nameKey(it.name) }, { it.platformOrType().keyOrLast() })
    SortMode.PLATFORM -> compareBy<Game>({ it.platformOrType().keyOrLast() }, { nameKey(it.name) })
    SortMode.SERIES -> compareBy<Game>({ it.franchise.keyOrLast() }, { it.releaseDate ?: LAST }, { nameKey(it.name) })
    SortMode.PUBLISHER -> compareBy<Game>({ it.publisher.keyOrLast() }, { it.platformOrType().keyOrLast() }, { nameKey(it.name) })
    SortMode.YEAR -> compareBy<Game>({ it.year() ?: LAST }, { it.releaseDate ?: LAST }, { nameKey(it.name) })
    SortMode.CUSTOM -> compareBy<Game>({ it.customOrder }, { it.dateAdded })
}

/** Section header used in the list (and shelf labels in Shelf view). */
fun groupLabel(game: Game, sort: SortMode): String? = when (sort) {
    SortMode.NAME -> nameKey(game.name).firstOrNull()?.takeIf { it.isLetter() }?.uppercase() ?: "#"
    SortMode.PLATFORM -> game.platformOrType()?.trim() ?: "No platform"
    SortMode.SERIES -> game.franchise?.trim()?.ifEmpty { null } ?: "No series"
    SortMode.PUBLISHER -> game.publisher?.trim()?.ifEmpty { null } ?: "Unknown publisher"
    SortMode.YEAR -> game.year() ?: "No date"
    SortMode.CUSTOM -> null
}

/** Groups games under their labels, treating "Pokemon" and "pokemon" as the same. */
fun groupGames(games: List<Game>, sort: SortMode): List<Pair<String?, List<Game>>> =
    games.groupBy { groupLabel(it, sort)?.lowercase() }.values.map { groupLabel(it.first(), sort) to it }
