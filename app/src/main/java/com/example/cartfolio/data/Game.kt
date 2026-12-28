package com.example.cartfolio.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.io.File
import java.text.NumberFormat

enum class GameStatus(val label: String) {
    OWNED("Owned"),
    PREORDERED("Preordered"),
    FOR_TRADE("For Trade"),
    WANTED("Wanted"),
}

/** Games you have in hand. Preordered and wanted ones aren't on your shelf yet. */
val GameStatus.inHand: Boolean
    get() = this == GameStatus.OWNED || this == GameStatus.FOR_TRADE

/** What came with this copy, which is most of what decides its value. */
enum class Completeness(val label: String) {
    UNKNOWN("Not set"),
    SEALED("New, sealed"),
    COMPLETE("Complete"),
    BOXED("Box, no manual"),
    LOOSE("Loose"),
}

enum class Progress(val label: String) {
    UNKNOWN("Not set"),
    BACKLOG("Not played"),
    PLAYING("Playing"),
    FINISHED("Finished"),
}

/** Also used for consoles, controllers and other things that belong with the games: see [type]. */
@Entity(tableName = "games")
data class Game(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** e.g. "Super Nintendo", "PlayStation 2" */
    val platform: String? = null,
    /** Where it was sold, e.g. "USA", "Europe", "Japan" */
    val region: String? = null,
    /** e.g. "Collector's Edition", "Greatest Hits" */
    val edition: String? = null,
    /** "Game", "Console", "Controller"… */
    val type: String? = null,
    val developer: String? = null,
    val publisher: String? = null,
    val genre: String? = null,
    /** The series, e.g. "Metroid" */
    val franchise: String? = null,
    /** The maker's code on the box, disc or cartridge, e.g. "SLUS-00594" */
    val productCode: String? = null,
    val barcode: String? = null,
    /** yyyy, yyyy-MM or yyyy-MM-dd */
    val releaseDate: String? = null,
    val completeness: Completeness = Completeness.UNKNOWN,
    val progress: Progress = Progress.UNKNOWN,
    val quantity: Int = 1,
    val pricePaid: Double? = null,
    /** What one of these is worth now */
    val value: Double? = null,
    val description: String? = null,
    /** Web page with more about this game */
    val infoUrl: String? = null,
    /** Picture found online */
    val imageUrl: String? = null,
    /** The photo the user took */
    val photoPath: String? = null,
    val useOwnPhoto: Boolean = false,
    val status: GameStatus = GameStatus.OWNED,
    /** Position used by the "Custom" sort */
    val customOrder: Int = 0,
    val notes: String = "",
    val dateAdded: Long = System.currentTimeMillis(),
)

/** What to show as the picture: the online image, or the user's own photo. */
fun Game.pictureModel(): Any? = when {
    photoPath != null && (useOwnPhoto || imageUrl.isNullOrBlank()) && File(photoPath).exists() -> File(photoPath)
    !imageUrl.isNullOrBlank() -> imageUrl
    else -> null
}

/** "PlayStation 2 · USA · Greatest Hits", or null if none of it is known. */
fun Game.versionLabel(): String? = versionLabel(platform, region, edition)

fun versionLabel(vararg parts: String?): String? =
    parts.filter { !it.isNullOrBlank() }.joinToString(" · ").ifEmpty { null }

/** Total worth of the games in hand, or null if no values have been entered. */
fun List<Game>.totalValue(): Double? =
    filter { it.status.inHand }
        .mapNotNull { g -> g.value?.let { it * g.quantity } }
        .takeIf { it.isNotEmpty() }?.sum()

fun Double.money(): String = NumberFormat.getCurrencyInstance().format(this)

/** 24.0 -> "24", 24.5 -> "24.50": how a price looks in an edit field or spreadsheet. */
fun Double.plainPrice(): String =
    if (this % 1.0 == 0.0) toLong().toString() else String.format(java.util.Locale.US, "%.2f", this)
