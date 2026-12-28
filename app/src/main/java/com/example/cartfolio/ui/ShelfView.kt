package com.example.cartfolio.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cartfolio.data.Game
import com.example.cartfolio.data.GameStatus
import com.example.cartfolio.data.inHand

private data class Shelf(val label: String?, val games: List<Game>)

// A dark media shelf with a warm light under each board
private val panelLit = Color(0xFF4A3F3A)
private val panelDim = Color(0xFF272120)
private val boardTop = Color(0xFF8A6A50)
private val boardEdge = Color(0xFF5E4534)
/** Room above each game for its status tag. */
private val tagSpace = 20.dp
private val labelInk = Color(0xFF2B2523)

/**
 * Games stand on wooden shelves, front covers out. When sorted by platform, series, publisher
 * or year, each group starts a new shelf with a small label.
 * Tap a game to open it; long-press to change its status.
 */
@Composable
fun ShelfView(
    games: List<Game>,
    sort: SortMode,
    columns: Int,
    onOpen: (Game) -> Unit,
    onStatus: (Game, GameStatus) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(panelDim)) {
        val sidePad = 14.dp
        val gap = 8.dp
        val perRow = columns.coerceIn(2, 5)
        val slotWidth = (maxWidth - sidePad * 2 - gap * (perRow - 1)) / perRow

        val shelves = remember(games, sort, perRow) {
            val labelled = sort != SortMode.NAME && sort != SortMode.CUSTOM
            val groups = if (labelled) groupGames(games, sort) else listOf(null to games)
            groups.flatMap { (label, group) ->
                group.chunked(perRow).mapIndexed { i, row -> Shelf(if (i == 0) label else null, row) }
            }
        }

        LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
            items(shelves) { shelf -> ShelfRow(shelf, slotWidth, gap, sidePad, onOpen, onStatus) }
        }
    }
}

@Composable
private fun ShelfRow(
    shelf: Shelf,
    slotWidth: Dp,
    gap: Dp,
    sidePad: Dp,
    onOpen: (Game) -> Unit,
    onStatus: (Game, GameStatus) -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(panelLit, panelDim)))) {
        Spacer(Modifier.height(10.dp))
        shelf.label?.let { ShelfLabel(it, Modifier.padding(start = sidePad, bottom = 6.dp)) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = sidePad),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.Bottom,
        ) {
            shelf.games.forEach { game ->
                ShelfGame(game, Modifier.width(slotWidth).height(slotWidth * 1.4f + tagSpace), onOpen, onStatus)
            }
        }
        Board()
    }
}

/** A wooden board seen from slightly above. */
@Composable
private fun Board() {
    Box(Modifier.fillMaxWidth().height(7.dp).background(Brush.verticalGradient(listOf(boardEdge, boardTop))))
    Box(Modifier.fillMaxWidth().height(5.dp).background(boardEdge))
    Box(
        Modifier.fillMaxWidth().height(7.dp).background(
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.5f), Color.Transparent))
        )
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfGame(
    game: Game,
    modifier: Modifier,
    onOpen: (Game) -> Unit,
    onStatus: (Game, GameStatus) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box(
        modifier
            .semantics { contentDescription = "${game.name}, ${game.status.label}" }
            .combinedClickable(
                onClickLabel = "Open",
                onLongClickLabel = "Change status",
                onClick = { onOpen(game) },
                onLongClick = { menu = true },
            )
    ) {
        // Games that aren't here yet appear faded
        GamePicture(
            game,
            Modifier
                .fillMaxSize()
                .padding(top = tagSpace)
                .drawBehind {
                    // soft shadow where it stands
                    val sw = size.width * 0.8f
                    val sh = 8.dp.toPx()
                    drawOval(
                        Color.Black.copy(alpha = 0.45f),
                        topLeft = Offset((size.width - sw) / 2, size.height - sh / 2),
                        size = Size(sw, sh),
                    )
                }
                .alpha(if (game.status.inHand) 1f else 0.45f),
            alignment = Alignment.BottomCenter,
        )

        if (game.quantity > 1) {
            Text(
                "×${game.quantity}",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 4.dp)
                    .background(labelInk, RoundedCornerShape(50))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
        if (game.status != GameStatus.OWNED) {
            Text(
                game.status.label,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .background(game.status.color(), RoundedCornerShape(50))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }

        StatusMenu(menu, game.status, onDismiss = { menu = false }, onSelect = { menu = false; onStatus(game, it) })
    }
}

@Composable
private fun ShelfLabel(text: String, modifier: Modifier = Modifier) {
    Surface(color = Color(0xFFF3EFE8), shape = RoundedCornerShape(2.dp), shadowElevation = 1.dp, modifier = modifier) {
        Text(
            text,
            color = labelInk,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
