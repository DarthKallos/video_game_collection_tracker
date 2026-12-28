package com.example.cartfolio.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.cartfolio.data.Game
import com.example.cartfolio.data.GameStatus
import com.example.cartfolio.data.Completeness
import com.example.cartfolio.data.versionLabel
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
fun GameListView(
    games: List<Game>,
    sort: SortMode,
    onOpen: (Game) -> Unit,
    onStatus: (Game, GameStatus) -> Unit,
    onReorder: (List<Game>) -> Unit,
) {
    if (sort == SortMode.CUSTOM) {
        ReorderableGameList(games, onOpen, onStatus, onReorder)
    } else {
        GroupedGameList(games, sort, onOpen, onStatus)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupedGameList(
    games: List<Game>,
    sort: SortMode,
    onOpen: (Game) -> Unit,
    onStatus: (Game, GameStatus) -> Unit,
) {
    val groups = remember(games, sort) { groupGames(games, sort) }
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        groups.forEach { (label, items) ->
            if (label != null) {
                stickyHeader(key = "header-${label.lowercase()}") { SectionHeader(label, items.size) }
            }
            items(items, key = { it.id }) { game ->
                GameRow(game, onOpen, onStatus)
            }
        }
    }
}

@Composable
private fun ReorderableGameList(
    games: List<Game>,
    onOpen: (Game) -> Unit,
    onStatus: (Game, GameStatus) -> Unit,
    onReorder: (List<Game>) -> Unit,
) {
    // Local copy so dragging is instant; saved to the database when the drag ends.
    val items = remember(games) { mutableStateOf(games) }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val list = items.value.toMutableList()
        val fromIdx = list.indexOfFirst { it.id == from.key }
        val toIdx = list.indexOfFirst { it.id == to.key }
        if (fromIdx >= 0 && toIdx >= 0) {
            list.add(toIdx, list.removeAt(fromIdx))
            items.value = list
        }
    }

    Column {
        Text(
            "Drag the ≡ handle to arrange your games. Shelf view uses this order too.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 96.dp)) {
            items(items.value, key = { it.id }) { game ->
                ReorderableItem(reorderState, key = game.id) { isDragging ->
                    val elevation by animateDpAsState(if (isDragging) 8.dp else 0.dp, label = "drag")
                    Surface(shadowElevation = elevation) {
                        GameRow(game, onOpen, onStatus) {
                            IconButton(
                                onClick = {},
                                modifier = Modifier.draggableHandle(
                                    onDragStopped = { onReorder(items.value) }
                                ),
                            ) {
                                Icon(Icons.Default.DragHandle, contentDescription = "Reorder")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(label: String, count: Int) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun GameRow(
    game: Game,
    onOpen: (Game) -> Unit,
    onStatus: (Game, GameStatus) -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Column {
        ListItem(
            modifier = Modifier.clickable { onOpen(game) },
            leadingContent = {
                GamePicture(game, Modifier.size(width = 52.dp, height = 66.dp), compact = true)
            },
            headlineContent = {
                Text(game.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val from = listOfNotNull(game.publisher, game.releaseDate?.take(4)).filter { it.isNotBlank() }
                    if (from.isNotEmpty()) {
                        Text(from.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val line = listOfNotNull(
                        game.versionLabel(),
                        game.completeness.takeIf { it != Completeness.UNKNOWN }?.label,
                        if (game.quantity > 1) "×${game.quantity}" else null,
                    )
                    if (line.isNotEmpty()) {
                        Text(
                            line.joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(game.status) { onStatus(game, it) }
                    if (trailing != null) {
                        Spacer(Modifier.width(4.dp))
                        trailing()
                    }
                }
            },
        )
        HorizontalDivider(Modifier.padding(start = 84.dp), thickness = 0.5.dp)
    }
}
