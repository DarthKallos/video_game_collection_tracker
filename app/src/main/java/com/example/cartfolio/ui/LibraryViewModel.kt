package com.example.cartfolio.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cartfolio.data.AppDatabase
import android.net.Uri
import com.example.cartfolio.data.Game
import com.example.cartfolio.data.GameCsv
import com.example.cartfolio.data.TitleCase
import com.example.cartfolio.data.GameStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ImportResult(val added: Int, val skipped: Int)

/** A name already used in the collection, and how many games use it. */
data class Choice(val name: String, val count: Int)

data class Suggestions(
    val platforms: List<Choice> = emptyList(),
    val series: List<Choice> = emptyList(),
    val publishers: List<Choice> = emptyList(),
    val developers: List<Choice> = emptyList(),
    val genres: List<Choice> = emptyList(),
)

class LibraryViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = AppDatabase.get(app).gameDao()
    private val prefs = app.getSharedPreferences("cartfolio_prefs", Context.MODE_PRIVATE)

    private val _sort = MutableStateFlow(enumPref("sort", SortMode.PLATFORM))
    val sort: StateFlow<SortMode> = _sort

    private val _view = MutableStateFlow(enumPref("view", ViewMode.SHELF))
    val view: StateFlow<ViewMode> = _view

    private val _filter = MutableStateFlow<GameStatus?>(null)
    val filter: StateFlow<GameStatus?> = _filter

    private val _platform = MutableStateFlow<String?>(null)
    /** Only show this platform. null = all of them. */
    val platform: StateFlow<String?> = _platform

    // ---- Settings ----------------------------------------------------------

    private val _shelfColumns = MutableStateFlow(prefs.getInt("shelf_columns", 3).coerceIn(2, 5))
    /** How many games stand side by side on each shelf (2–5). */
    val shelfColumns: StateFlow<Int> = _shelfColumns

    private val _titleCase = MutableStateFlow(prefs.getBoolean("title_case", false))
    /** Automatically convert game names to Title Case when saving. */
    val titleCase: StateFlow<Boolean> = _titleCase

    private val _cutOut = MutableStateFlow(prefs.getBoolean("cut_out", true))
    /** Remove plain white backgrounds from pictures. */
    val cutOut: StateFlow<Boolean> = _cutOut

    fun setShelfColumns(n: Int) {
        val v = n.coerceIn(2, 5)
        if (v == _shelfColumns.value) return
        _shelfColumns.value = v
        prefs.edit().putInt("shelf_columns", v).apply()
    }

    fun setTitleCase(on: Boolean) {
        _titleCase.value = on
        prefs.edit().putBoolean("title_case", on).apply()
    }

    fun setCutOut(on: Boolean) {
        _cutOut.value = on
        prefs.edit().putBoolean("cut_out", on).apply()
    }

    /** Converts every name in the collection to Title Case. Returns how many changed. */
    suspend fun applyTitleCaseToAll(): Int {
        val changed = dao.getAll().mapNotNull { b ->
            val t = TitleCase.apply(b.name)
            if (t.isNotEmpty() && t != b.name) b.copy(name = t) else null
        }
        if (changed.isNotEmpty()) dao.updateAll(changed)
        return changed.size
    }

    private fun Game.withTitleCase(): Game =
        if (_titleCase.value) copy(name = TitleCase.apply(name).ifEmpty { name }) else this

    // ---- Export --------------------------------------------------------------

    /** Games for an export, in the current sort order. null = whole collection. */
    suspend fun gamesForExport(status: GameStatus?): List<Game> =
        dao.getAll()
            .filter { status == null || it.status == status }
            .sortedWith(comparatorFor(_sort.value))

    suspend fun writeCsv(uri: Uri, status: GameStatus?): Boolean = withContext(Dispatchers.IO) {
        try {
            val text = GameCsv.write(gamesForExport(status))
            getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use {
                it.write(text.toByteArray(Charsets.UTF_8))
            } ?: return@withContext false
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Adds the games from an exported CSV, skipping ones already here. Null if the file isn't a game list. */
    suspend fun importCsv(uri: Uri): ImportResult? = withContext(Dispatchers.IO) {
        val text = runCatching {
            getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull() ?: return@withContext null
        val incoming = GameCsv.read(text) ?: return@withContext null
        val have = dao.getAll().map { it.sameAs() }.toMutableSet()
        val fresh = incoming.filter { have.add(it.sameAs()) }
        val start = dao.nextOrder()
        dao.insertAll(fresh.mapIndexed { i, f -> f.copy(customOrder = start + i) })
        ImportResult(added = fresh.size, skipped = incoming.size - fresh.size)
    }

    /** Two entries with all of these in common are treated as the same game when importing. */
    private fun Game.sameAs() =
        listOf(name, platform.orEmpty(), region.orEmpty(), edition.orEmpty(), barcode.orEmpty(), status.label, completeness.label)
            .map { it.trim().lowercase() }

    // ---- Browsing -------------------------------------------------------------

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    /** null until the database has loaded (avoids flashing the empty state). */
    val allGames: StateFlow<List<Game>?> =
        dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Filtered, searched and sorted games to display. */
    val games: StateFlow<List<Game>?> =
        combine(allGames, _sort, _filter, _platform, _query) { all, sort, filter, platform, q ->
            all?.asSequence()
                ?.filter { filter == null || it.status == filter }
                ?.filter { platform == null || it.platform.equals(platform, ignoreCase = true) }
                ?.filter { q.isBlank() || it.matches(q.trim()) }
                ?.sortedWith(comparatorFor(sort))
                ?.toList()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setSort(mode: SortMode) {
        _sort.value = mode
        prefs.edit().putString("sort", mode.name).apply()
    }

    fun setView(mode: ViewMode) {
        _view.value = mode
        prefs.edit().putString("view", mode.name).apply()
    }

    fun setFilter(status: GameStatus?) { _filter.value = status }
    fun setPlatform(name: String?) { _platform.value = name }
    fun setQuery(q: String) { _query.value = q }

    /** Names already used in the collection, offered as choices when editing a game. */
    val suggestions: StateFlow<Suggestions> = allGames.map { all ->
        val games = all.orEmpty()
        Suggestions(
            platforms = choices(games.map { it.platform }),
            series = choices(games.map { it.franchise }),
            publishers = choices(games.map { it.publisher }),
            developers = choices(games.map { it.developer }),
            genres = choices(games.map { it.genre }),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Suggestions())

    private fun choices(values: List<String?>): List<Choice> =
        values.mapNotNull { it?.trim()?.ifEmpty { null } }
            .groupBy { it.lowercase() }
            // use the most common spelling
            .map { (_, same) -> Choice(same.groupingBy { it }.eachCount().maxBy { it.value }.key, same.size) }
            .sortedBy { nameKey(it.name) }

    fun gameFlow(id: Long): Flow<Game?> = dao.observe(id)

    fun setStatus(game: Game, status: GameStatus) = viewModelScope.launch {
        dao.update(game.copy(status = status))
    }

    fun update(game: Game) = viewModelScope.launch { dao.update(game.withTitleCase()) }

    fun delete(game: Game) = viewModelScope.launch {
        dao.delete(game)
        game.photoPath?.let { withContext(Dispatchers.IO) { File(it).delete() } }
    }

    /** Adds a game the user has reviewed and saved. Returns its id. */
    suspend fun insertNew(game: Game): Long =
        dao.insert(
            game.withTitleCase().copy(id = 0, customOrder = dao.nextOrder(), dateAdded = System.currentTimeMillis())
        )

    /** Adds several search results at once, in the order given. */
    suspend fun insertAllNew(games: List<Game>) {
        val start = dao.nextOrder()
        val now = System.currentTimeMillis()
        dao.insertAll(games.mapIndexed { i, f ->
            f.withTitleCase().copy(id = 0, customOrder = start + i, dateAdded = now)
        })
    }

    /**
     * Saves a drag-and-drop arrangement. Works even when a filter is active:
     * the moved games swap among the positions they already occupied, so games
     * hidden by the filter keep their place.
     */
    fun saveCustomOrder(reordered: List<Game>) = viewModelScope.launch {
        var slots = reordered.map { it.customOrder }.sorted()
        if (slots.toSet().size != slots.size) slots = reordered.indices.toList()
        val changed = reordered.mapIndexedNotNull { i, b ->
            if (b.customOrder != slots[i]) b.copy(customOrder = slots[i]) else null
        }
        if (changed.isNotEmpty()) dao.updateAll(changed)
    }

    /** Every word of the search must appear somewhere in the game's details. */
    private fun Game.matches(q: String): Boolean {
        val details = listOfNotNull(name, platform, region, edition, type, franchise, developer, publisher, genre, productCode, barcode, notes)
            .joinToString(" ")
        return q.split(" ").filter { it.isNotBlank() }.all { details.contains(it, ignoreCase = true) }
    }

    private inline fun <reified T : Enum<T>> enumPref(key: String, default: T): T =
        prefs.getString(key, null)?.let { n -> enumValues<T>().firstOrNull { it.name == n } } ?: default
}
