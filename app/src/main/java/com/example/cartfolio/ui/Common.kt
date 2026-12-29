package com.example.cartfolio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VideogameAsset
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.cartfolio.data.Game
import com.example.cartfolio.data.GameStatus
import com.example.cartfolio.data.pictureModel

/** Status colors. White text on any of these is readable. */
fun GameStatus.color(): Color = when (this) {
    GameStatus.OWNED -> Color(0xFF2E7D4F)
    GameStatus.PREORDERED -> Color(0xFF7A4FB5)
    GameStatus.FOR_TRADE -> Color(0xFFB35900)
    GameStatus.WANTED -> Color(0xFF1D6FC0)
}

private val placeholderPalette = listOf(
    Color(0xFF2F6F8F), Color(0xFFA2503C), Color(0xFF3F7A4C), Color(0xFF6B529A),
    Color(0xFF8A6418), Color(0xFF3F5B99), Color(0xFF98445F), Color(0xFF2B7A70),
)

/** The same platform always gets the same color. */
fun placeholderColorFor(name: String): Color = placeholderPalette[(name.lowercase().hashCode() and Int.MAX_VALUE) % placeholderPalette.size]

/** The game's picture, or a plain stand-in if there isn't one. */
@Composable
fun GamePicture(
    game: Game,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    alignment: Alignment = Alignment.Center,
) {
    PictureOrPlaceholder(game.pictureModel(), game.name, game.platformOrType(), modifier, compact, alignment,
        WhiteHeader.of(game.platform, game.type))
}

@Composable
fun PictureOrPlaceholder(
    source: Any?,
    name: String,
    platform: String?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    alignment: Alignment = Alignment.Center,
    header: WhiteHeader = WhiteHeader.of(platform, null),
) {
    val model = rememberPictureModel(source, header)
    Box(modifier) {
        if (model == null) {
            PlaceholderPicture(name, platform, compact)
        } else {
            SubcomposeAsyncImage(
                model = model,
                contentDescription = name,
                contentScale = ContentScale.Fit,
                alignment = alignment,
                modifier = Modifier.fillMaxSize(),
                loading = { PlaceholderPicture(name, platform, compact) },
                error = { PlaceholderPicture(name, platform, compact) },
            )
        }
    }
}

/** A plain game case: a colored band with the platform, and the title on the front. */
@Composable
fun PlaceholderPicture(name: String, platform: String?, compact: Boolean = false) {
    val color = placeholderColorFor(platform ?: name)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier
                .fillMaxHeight(if (compact) 1f else 0.94f)
                .aspectRatio(0.74f, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(if (compact) 3.dp else 4.dp))
                .background(Color(0xFFF3EFE8))
                .border(1.dp, color, RoundedCornerShape(if (compact) 3.dp else 4.dp)),
        ) {
            Box(
                Modifier.fillMaxWidth().fillMaxHeight(if (compact) 0.24f else 0.16f).background(color).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (!compact && platform != null) {
                    Text(platform, color = Color.White, fontSize = 9.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(Modifier.fillMaxSize().padding(4.dp), contentAlignment = Alignment.Center) {
                if (compact) {
                    Icon(Icons.Default.VideogameAsset, null, tint = color, modifier = Modifier.fillMaxWidth(0.6f))
                } else {
                    Text(
                        name.ifBlank { "No picture" },
                        color = Color(0xFF2B2523),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun StatusDot(status: GameStatus, size: Int = 8) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(status.color()))
}

/** A small pill showing the status; tap to change. */
@Composable
fun StatusPill(status: GameStatus, onChange: (GameStatus) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { open = true },
            shape = RoundedCornerShape(50),
            color = status.color().copy(alpha = 0.18f),
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusDot(status)
                Spacer(Modifier.width(6.dp))
                Text(status.label, style = MaterialTheme.typography.labelMedium)
            }
        }
        StatusMenu(open, status, onDismiss = { open = false }, onSelect = { open = false; onChange(it) })
    }
}

@Composable
fun StatusMenu(
    expanded: Boolean,
    current: GameStatus,
    onDismiss: () -> Unit,
    onSelect: (GameStatus) -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        GameStatus.entries.forEach { s ->
            DropdownMenuItem(
                text = { Text(s.label) },
                leadingIcon = { StatusDot(s, 10) },
                trailingIcon = if (s == current) ({ Icon(Icons.Default.Check, null) }) else null,
                onClick = { onSelect(s) },
            )
        }
    }
}

@Composable
fun EmptyState(title: String, message: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Default.VideogameAsset, null,
            Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
        )
        Spacer(Modifier.size(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.size(8.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
