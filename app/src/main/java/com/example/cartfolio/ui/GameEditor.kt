package com.example.cartfolio.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.FilterChip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.cartfolio.data.Game
import com.example.cartfolio.data.GameStatus
import com.example.cartfolio.data.Completeness
import com.example.cartfolio.data.Progress
import com.example.cartfolio.lookup.Platforms
import com.example.cartfolio.data.parsePrice
import com.example.cartfolio.data.plainPrice
import com.example.cartfolio.lookup.PageReader
import com.example.cartfolio.data.versionLabel
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Edit
import com.example.cartfolio.data.PhotoFiles

/**
 * Edits a game. Nothing is written until the user taps Save. Leaving with
 * unsaved changes (or leaving a new game that hasn't been added yet) asks first.
 *
 * Used both for a game just found by a scan/search (isNew = true) and for
 * editing a game already in the collection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameEditor(
    initial: Game,
    isNew: Boolean,
    suggestions: Suggestions,
    onSave: (Game) -> Unit,
    onClose: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var name by rememberSaveable(initial) { mutableStateOf(initial.name) }
    var platform by rememberSaveable(initial) { mutableStateOf(initial.platform.orEmpty()) }
    var region by rememberSaveable(initial) { mutableStateOf(initial.region.orEmpty()) }
    var edition by rememberSaveable(initial) { mutableStateOf(initial.edition.orEmpty()) }
    var franchise by rememberSaveable(initial) { mutableStateOf(initial.franchise.orEmpty()) }
    var type by rememberSaveable(initial) { mutableStateOf(initial.type.orEmpty()) }
    var developer by rememberSaveable(initial) { mutableStateOf(initial.developer.orEmpty()) }
    var publisher by rememberSaveable(initial) { mutableStateOf(initial.publisher.orEmpty()) }
    var genre by rememberSaveable(initial) { mutableStateOf(initial.genre.orEmpty()) }
    var productCode by rememberSaveable(initial) { mutableStateOf(initial.productCode.orEmpty()) }
    var barcode by rememberSaveable(initial) { mutableStateOf(initial.barcode.orEmpty()) }
    var released by rememberSaveable(initial) { mutableStateOf(initial.releaseDate.orEmpty()) }
    var completeness by rememberSaveable(initial) { mutableStateOf(initial.completeness) }
    var progress by rememberSaveable(initial) { mutableStateOf(initial.progress) }
    var quantity by rememberSaveable(initial) { mutableStateOf(initial.quantity.toString()) }
    var paid by rememberSaveable(initial) { mutableStateOf(initial.pricePaid?.plainPrice().orEmpty()) }
    var value by rememberSaveable(initial) { mutableStateOf(initial.value?.plainPrice().orEmpty()) }
    var infoUrl by rememberSaveable(initial) { mutableStateOf(initial.infoUrl.orEmpty()) }
    var notes by rememberSaveable(initial) { mutableStateOf(initial.notes) }
    var status by rememberSaveable(initial) { mutableStateOf(initial.status) }
    var useOwnPhoto by rememberSaveable(initial) { mutableStateOf(initial.useOwnPhoto) }
    var imageUrl by rememberSaveable(initial) { mutableStateOf(initial.imageUrl) }
    var photoPath by rememberSaveable(initial) { mutableStateOf(initial.photoPath) }
    // Photos taken on this page; removed again if they end up unused
    var newPhotos by rememberSaveable(initial) { mutableStateOf(arrayListOf<String>()) }
    var showPicturePicker by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val edited = initial.copy(
        name = name.trim(),
        platform = platform.orNull(),
        region = region.orNull(),
        edition = edition.orNull(),
        franchise = franchise.orNull(),
        type = type.orNull(),
        developer = developer.orNull(),
        publisher = publisher.orNull(),
        genre = genre.orNull(),
        productCode = productCode.orNull(),
        barcode = barcode.orNull(),
        releaseDate = released.orNull(),
        completeness = completeness,
        progress = progress,
        quantity = quantity.trim().toIntOrNull()?.coerceIn(1, 9_999) ?: 1,
        // Text that isn't changed keeps its exact stored value
        pricePaid = if (paid == initial.pricePaid?.plainPrice().orEmpty()) initial.pricePaid else parsePrice(paid),
        value = if (value == initial.value?.plainPrice().orEmpty()) initial.value else parsePrice(value),
        infoUrl = infoUrl.orNull(),
        notes = notes,
        status = status,
        useOwnPhoto = useOwnPhoto,
        imageUrl = imageUrl,
        photoPath = photoPath,
    )
    val canSave = name.isNotBlank()
    val hasUnsaved = isNew || edited != initial

    fun save() {
        if (!canSave) return
        // Tidy up photos that are no longer used by this game
        newPhotos.filter { it != edited.photoPath }.forEach(PhotoFiles::delete)
        if (initial.photoPath != null && initial.photoPath != edited.photoPath) PhotoFiles.delete(initial.photoPath)
        onSave(edited)
    }

    fun discard() {
        newPhotos.forEach(PhotoFiles::delete)
        onClose()
    }

    fun tryLeave() {
        if (hasUnsaved) confirmLeave = true else discard()
    }

    BackHandler { tryLeave() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "New game" else "Edit game") },
                navigationIcon = {
                    IconButton(onClick = { tryLeave() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (onDelete != null) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete") }
                    }
                    Button(
                        onClick = { save() },
                        enabled = canSave && hasUnsaved,
                        modifier = Modifier.padding(end = 8.dp),
                    ) { Text("Save") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding() // keep the field being typed in above the keyboard
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isNew) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(
                        "Check the details, then tap Save to add this game to your shelf.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    )
                }
            }

            Header(edited, onPictureClick = { showPicturePicker = true })

            Text("Status", style = MaterialTheme.typography.titleSmall)
            ChoiceChips(GameStatus.entries, status, { it.label }, { StatusDot(it) }) { status = it }

            Spacer(Modifier.height(4.dp))
            Text("Details", style = MaterialTheme.typography.titleSmall)
            Field("Name", name) { name = it }
            SuggestField("Platform", platform, platformChoices(suggestions.platforms)) { platform = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestField("Region", region, regions, Modifier.weight(1f)) { region = it }
                SuggestField("Type", type, gameTypes, Modifier.weight(1f)) { type = it }
            }
            Field("Edition", edition) { edition = it }
            SuggestField("Series", franchise, suggestions.series) { franchise = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestField("Developer", developer, suggestions.developers, Modifier.weight(1f)) { developer = it }
                SuggestField("Publisher", publisher, suggestions.publishers, Modifier.weight(1f)) { publisher = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestField("Genre", genre, suggestions.genres, Modifier.weight(1f)) { genre = it }
                Field("Released", released, Modifier.width(140.dp)) { released = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Barcode", barcode, Modifier.weight(1f), KeyboardType.Number) { barcode = it }
                Field("Product code", productCode, Modifier.weight(1f)) { productCode = it }
            }

            Spacer(Modifier.height(4.dp))
            Text("Your copy", style = MaterialTheme.typography.titleSmall)
            ChoiceChips(Completeness.entries, completeness, { it.label }) { completeness = it }
            if (type.isBlank() || type == "Game") {
                Text("Played", style = MaterialTheme.typography.titleSmall)
                ChoiceChips(Progress.entries, progress, { it.label }) { progress = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Quantity", quantity, Modifier.weight(0.8f), KeyboardType.Number) { quantity = it }
                Field("Price paid", paid, Modifier.weight(1f), KeyboardType.Decimal) { paid = it }
                Field("Value now", value, Modifier.weight(1f), KeyboardType.Decimal) { value = it }
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (label damage, where it is, trade terms…)") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )

            Field("Info page", infoUrl, keyboard = KeyboardType.Uri) { infoUrl = it }
            PageReader.findLink(infoUrl)?.let { link ->
                val context = LocalContext.current
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
                }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open info page")
                }
            }

            initial.description?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(4.dp))
                Text("About this game", style = MaterialTheme.typography.titleSmall)
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmLeave) {
        val shown = name.trim().ifBlank { "This game" }
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(if (isNew) "Game not saved" else "Unsaved changes") },
            text = {
                Text(
                    if (isNew) "“$shown” hasn't been added to your shelf. If you leave now, its info won't be saved."
                    else "Your changes to “$shown” won't be saved if you leave now."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmLeave = false; save() }, enabled = canSave) { Text("Save") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirmLeave = false; discard() }) { Text("Don't save") }
                    TextButton(onClick = { confirmLeave = false }) { Text("Keep editing") }
                }
            },
        )
    }

    if (showPicturePicker) {
        PicturePickerSheet(
            game = edited,
            originalImageUrl = initial.imageUrl,
            onPickUrl = { url ->
                imageUrl = url
                useOwnPhoto = false
            },
            onPickPhoto = { useOwnPhoto = true },
            onNewPhoto = { path ->
                newPhotos = ArrayList(newPhotos + path)
                photoPath = path
                useOwnPhoto = true
            },
            onDismiss = { showPicturePicker = false },
        )
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Remove this game?") },
            text = { Text("“${initial.name}” will be removed from your collection.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

private fun String.orNull(): String? = trim().ifEmpty { null }

/** Common kinds of thing to collect. Any other type can be typed in. */
private val gameTypes = listOf("Game", "Console", "Controller", "Accessory", "Guide or book", "Other").map { Choice(it, 0) }

private val regions = listOf("USA", "Europe", "Japan", "UK", "Australia", "World").map { Choice(it, 0) }

/** Platforms already in the collection first, then every other one the app knows. */
private fun platformChoices(used: List<Choice>): List<Choice> {
    val names = used.mapTo(HashSet()) { it.name.lowercase() }
    return used + Platforms.all.filter { it.name.lowercase() !in names }.map { Choice(it.name, 0) }
}

/** A row of chips where exactly one is chosen. Wraps on narrow screens. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceChips(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    icon: (@Composable (T) -> Unit)? = null,
    onSelect: (T) -> Unit,
) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option)) },
                leadingIcon = if (icon != null) ({ icon(option) }) else null,
            )
        }
    }
}

/** Text field that offers names already used in the collection. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SuggestField(
    label: String,
    value: String,
    options: List<Choice>,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onChange: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val q = value.trim()
    // Show everything until the user types something that narrows it down
    val exact = options.any { it.name.equals(q, ignoreCase = true) }
    val matches = if (q.isEmpty() || exact) options else options.filter { it.name.contains(q, ignoreCase = true) }
    val showMenu = expanded && matches.isNotEmpty()

    ExposedDropdownMenuBox(expanded = showMenu, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                onChange(it)
                expanded = true
            },
            label = { Text(label) },
            singleLine = true,
            trailingIcon = if (options.isNotEmpty()) ({ ExposedDropdownMenuDefaults.TrailingIcon(expanded = showMenu) }) else null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = showMenu, onDismissRequest = { expanded = false }) {
            matches.forEach { opt ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(opt.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (opt.count > 0) {
                                Text(
                                    gameCount(opt.count),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    onClick = {
                        onChange(opt.name)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

@Composable
private fun Header(f: Game, onPictureClick: () -> Unit) {
    Row {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(width = 132.dp, height = 168.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                    .clickable(onClickLabel = "Change picture", onClick = onPictureClick)
            ) {
                GamePicture(f, Modifier.fillMaxSize().padding(8.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                ) {
                    Icon(
                        Icons.Default.Edit, null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(6.dp).size(16.dp),
                    )
                }
            }
            TextButton(onClick = onPictureClick) { Text("Change picture") }
        }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                f.name.ifBlank { "Unnamed game" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
            )
            f.franchise?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            f.versionLabel()?.let {
                Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
            val meta = listOfNotNull(f.publisher, f.releaseDate?.take(4)).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(f.status)
                Spacer(Modifier.width(6.dp))
                Text(f.status.label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboard: KeyboardType = KeyboardType.Text,
    supporting: String? = null,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = modifier,
        supportingText = if (supporting != null) ({ Text(supporting) }) else null,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboard,
            capitalization = if (keyboard == KeyboardType.Text) KeyboardCapitalization.Words else KeyboardCapitalization.None,
        ),
    )
}
