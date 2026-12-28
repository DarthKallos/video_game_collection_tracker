package com.example.cartfolio.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Turns games into a spreadsheet (CSV) and back again, so an export doubles
 * as a backup. Also makes a plain-text list to share.
 */
object GameCsv {

    private class Column(
        val title: String,
        val write: (Game) -> String,
        val read: Game.(String) -> Game,
    )

    private fun dates() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private val columns = listOf(
        Column("Name", { it.name }) { copy(name = it) },
        Column("Platform", { it.platform.orEmpty() }) { copy(platform = it) },
        Column("Region", { it.region.orEmpty() }) { copy(region = it) },
        Column("Edition", { it.edition.orEmpty() }) { copy(edition = it) },
        Column("Type", { it.type.orEmpty() }) { copy(type = it) },
        Column("Status", { it.status.label }) { v ->
            copy(status = GameStatus.entries.firstOrNull { it.label.equals(v, true) } ?: GameStatus.OWNED)
        },
        Column("Completeness", { if (it.completeness == Completeness.UNKNOWN) "" else it.completeness.label }) { v ->
            copy(completeness = Completeness.entries.firstOrNull { it.label.equals(v, true) } ?: Completeness.UNKNOWN)
        },
        Column("Played", { if (it.progress == Progress.UNKNOWN) "" else it.progress.label }) { v ->
            copy(progress = Progress.entries.firstOrNull { it.label.equals(v, true) } ?: Progress.UNKNOWN)
        },
        Column("Quantity", { it.quantity.toString() }) { v -> copy(quantity = v.toIntOrNull()?.coerceAtLeast(1) ?: 1) },
        Column("Price Paid", { it.pricePaid?.plainPrice().orEmpty() }) { copy(pricePaid = parsePrice(it)) },
        Column("Value", { it.value?.plainPrice().orEmpty() }) { copy(value = parsePrice(it)) },
        Column("Release Date", { it.releaseDate.orEmpty() }) { copy(releaseDate = it) },
        Column("Developer", { it.developer.orEmpty() }) { copy(developer = it) },
        Column("Publisher", { it.publisher.orEmpty() }) { copy(publisher = it) },
        Column("Genre", { it.genre.orEmpty() }) { copy(genre = it) },
        Column("Series", { it.franchise.orEmpty() }) { copy(franchise = it) },
        Column("Product Code", { it.productCode.orEmpty() }) { copy(productCode = it) },
        Column("Barcode", { it.barcode.orEmpty() }) { copy(barcode = it) },
        Column("Notes", { it.notes }) { copy(notes = it) },
        Column("Description", { it.description.orEmpty() }) { copy(description = it) },
        Column("Info Page", { it.infoUrl.orEmpty() }) { copy(infoUrl = it) },
        Column("Picture", { it.imageUrl.orEmpty() }) { copy(imageUrl = it) },
        Column("Date Added", { dates().format(Date(it.dateAdded)) }) { v ->
            copy(dateAdded = runCatching { dates().parse(v)?.time }.getOrNull() ?: dateAdded)
        },
    )

    fun write(games: List<Game>): String {
        val rows = listOf(columns.map { it.title }) + games.map { f -> columns.map { it.write(f) } }
        // Byte-order mark so Excel opens accented and Japanese characters correctly
        return "\uFEFF" + rows.joinToString("\r\n") { row -> row.joinToString(",") { escape(it) } } + "\r\n"
    }

    /** Reads an export back in. Columns can be in any order. Null if this isn't a game list. */
    fun read(text: String): List<Game>? {
        val rows = parse(text.removePrefix("\uFEFF"))
        val header = rows.firstOrNull()?.map { it.trim().lowercase() } ?: return null
        if ("name" !in header) return null
        val byIndex = header.map { title -> columns.firstOrNull { it.title.lowercase() == title } }

        return rows.drop(1).mapNotNull { row ->
            var game = Game(name = "")
            row.forEachIndexed { i, raw ->
                val value = unescapeFormula(raw).trim()
                val column = byIndex.getOrNull(i)
                if (column != null && value.isNotEmpty()) game = column.read(game, value)
            }
            game.takeIf { it.name.isNotBlank() }
        }
    }

    fun text(games: List<Game>, listName: String): String = buildString {
        append(listName).append(" (").append(games.size).append(if (games.size == 1) " game)" else " games)")
        append("\n\n")
        games.forEach { f ->
            append("• ").append(f.name)
            listOfNotNull(f.versionLabel(), f.completeness.takeIf { it != Completeness.UNKNOWN }?.label)
                .joinToString(", ")
                .let { if (it.isNotEmpty()) append(" (").append(it).append(")") }
            if (f.quantity > 1) append(" ×").append(f.quantity)
            append('\n')
        }
    }

    private val formulaStarts = setOf('=', '+', '-', '@')

    private fun escape(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        // Stop spreadsheet apps from treating text starting with = + - @ as a formula
        val safe = if (value.firstOrNull() in formulaStarts) "'$value" else value
        return if (needsQuotes || safe != value) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    private fun unescapeFormula(value: String): String =
        if (value.length > 1 && value[0] == '\'' && value[1] in formulaStarts) value.drop(1) else value

    /** Splits CSV text into rows, handling quoted values that contain commas or line breaks. */
    private fun parse(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0

        fun endCell() { row.add(cell.toString()); cell.clear() }
        fun endRow() {
            endCell()
            if (row.any { it.isNotBlank() }) rows.add(row)
            row = mutableListOf()
        }

        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                quoted && c == '"' -> quoted = false
                quoted -> cell.append(c)
                c == '"' -> quoted = true
                c == ',' -> endCell()
                c == '\n' -> endRow()
                c == '\r' -> Unit
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }
}

/** Reads "24.99", "$1,299.00" or "24,99". Null if there's no number in it. */
fun parsePrice(text: String): Double? {
    var s = text.filter { it.isDigit() || it == '.' || it == ',' }
    val lastComma = s.lastIndexOf(',')
    val lastDot = s.lastIndexOf('.')
    // A comma is a decimal point only when it's the last separator with 1 or 2 digits after it
    s = if (lastComma > lastDot && s.length - lastComma - 1 in 1..2) {
        s.replace(".", "").replace(',', '.')
    } else {
        s.replace(",", "")
    }
    return s.toDoubleOrNull()
}
