package com.example.cartfolio.lookup

/** One possible match for the game being added. */
data class GameCandidate(
    val name: String,
    val platform: String? = null,
    val region: String? = null,
    val edition: String? = null,
    val type: String? = "Game",
    val developer: String? = null,
    val publisher: String? = null,
    val genre: String? = null,
    val franchise: String? = null,
    val productCode: String? = null,
    val barcode: String? = null,
    val releaseDate: String? = null,
    val description: String? = null,
    val infoUrl: String? = null,
    /** Pictures found online, best first */
    val images: List<String> = emptyList(),
    val source: String,
)

/**
 * Search results, plus a note for the user when something went wrong or a limit was hit.
 * The online database sends a few at a time: [next] is where the rest continue. It's 0 when
 * that's all, or [ASK_SHOPS] when the online database hasn't been asked yet.
 */
data class LookupResult(
    val candidates: List<GameCandidate>,
    val problem: String? = null,
    val next: Int = 0,
) {
    companion object {
        const val ASK_SHOPS = -1
    }
}
