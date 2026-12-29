package com.example.cartfolio.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.cartfolio.data.versionLabel
import com.example.cartfolio.lookup.LookupResult
import com.example.cartfolio.data.GameStatus
import com.example.cartfolio.lookup.GameCandidate
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.vector.ImageVector
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.launch
import java.io.File

/** Something sent to the app from another app's Share menu. */
sealed interface SharedItem {
    data class Text(val text: String) : SharedItem
    data class Picture(val uri: Uri) : SharedItem
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    scanVm: ScanViewModel,
    libraryVm: LibraryViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    shared: SharedItem? = null,
    onSharedUsed: () -> Unit = {},
) {
    // Something sent from another app's Share menu
    LaunchedEffect(shared) {
        if (shared != null) {
            onSharedUsed()
            when (shared) {
                is SharedItem.Text -> scanVm.onShared(shared.text)
                is SharedItem.Picture -> scanVm.onImagePicked(shared.uri)
            }
        }
    }
    val state by scanVm.state.collectAsState()
    val query by scanVm.query.collectAsState()
    val draft by scanVm.draft.collectAsState()
    val suggestions by libraryVm.suggestions.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        scanVm.onPhotoTaken(ok)
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scanVm.onImagePicked(uri)
    }

    val openCamera = {
        try {
            takePicture.launch(scanVm.preparePhoto())
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No camera app found", Toast.LENGTH_SHORT).show()
        }
    }
    val scanBarcode = {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_UPC_A, Barcode.FORMAT_EAN_8)
            .enableAutoZoom()
            .build()
        GmsBarcodeScanning.getClient(context, options)
            .startScan()
            .addOnSuccessListener { code -> code.rawValue?.let { scanVm.onBarcodeScanned(it) } }
            .addOnFailureListener {
                Toast.makeText(
                    context,
                    "The barcode scanner isn't ready yet. Check your connection and try again in a moment.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        Unit
    }
    val openGallery = {
        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    // Review page: the game is only added when the user taps Save.
    draft?.let { game ->
        GameEditor(
            initial = game,
            isNew = true,
            suggestions = suggestions,
            onSave = { edited ->
                if (!saving) {
                    saving = true
                    scope.launch {
                        libraryVm.insertNew(edited)
                        scanVm.markSaved()
                        onSaved()
                    }
                }
            },
            onClose = { scanVm.closeDraft() },
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add a game") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val s = state) {
                ScanState.Idle -> IdleContent(scanBarcode, openCamera, openGallery, query, scanVm::search)
                is ScanState.Working -> Working(s.message)
                is ScanState.Results -> ResultsContent(
                    state = s,
                    photoPath = scanVm.photoPath,
                    query = query,
                    onQueryChange = { scanVm.query.value = it },
                    onSearch = { scanVm.search(query) },
                    onPick = { scanVm.openDraft(it, libraryVm.titleCase.value) },
                    onAddSelected = { picked, status ->
                        if (!saving) {
                            saving = true
                            scope.launch {
                                libraryVm.insertAllNew(picked.map { it.toGame().copy(status = status) })
                                Toast.makeText(context, "Added ${gameCount(picked.size)}", Toast.LENGTH_SHORT).show()
                                onSaved()
                            }
                        }
                    },
                    onBarcode = scanBarcode,
                    onRetake = openCamera,
                    onManual = { scanVm.openDraft(null) },
                    onMore = scanVm::loadMore,
                    onStop = scanVm::stopLoading,
                )
            }
        }
    }
}

@Composable
private fun IdleContent(
    onBarcode: () -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    query: String,
    onSearch: (String) -> Unit,
) {
    var text by remember { mutableStateOf(query) }
    Column(
        Modifier
            .fillMaxSize()
            .imePadding() // keep everything above the keyboard
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text("Search by name or product code, or paste a link", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        SearchField(text, { text = it }, { onSearch(text) })

        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HorizontalDivider(Modifier.weight(1f))
            Text(
                "  or scan it  ",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(Modifier.weight(1f))
        }
        Spacer(Modifier.height(20.dp))

        Button(onClick = onBarcode, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Icon(Icons.Default.QrCodeScanner, null)
            Spacer(Modifier.width(8.dp))
            Text("Scan barcode")
        }
        Text(
            "The quickest way when you have the box.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 12.dp),
        )
        FilledTonalButton(onClick = onCamera, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Icon(Icons.Default.CameraAlt, null)
            Spacer(Modifier.width(8.dp))
            Text("Photograph the box or cartridge")
        }
        Text(
            "Reads the title on the label to search, and keeps your photo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 12.dp),
        )
        OutlinedButton(onClick = onGallery, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Icon(Icons.Default.PhotoLibrary, null)
            Spacer(Modifier.width(8.dp))
            Text("Choose a photo from gallery")
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "Can't find a game? Open its page in your browser and share it to Cartfolio.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, onSearch: () -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("e.g. Zelda N64") },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        trailingIcon = {
            IconButton(onClick = onSearch) { Icon(Icons.Default.Search, "Search") }
        },
    )
}

@Composable
private fun Working(message: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(message, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ResultsContent(
    state: ScanState.Results,
    photoPath: String?,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPick: (GameCandidate) -> Unit,
    onAddSelected: (List<GameCandidate>, GameStatus) -> Unit,
    onBarcode: () -> Unit,
    onRetake: () -> Unit,
    onManual: () -> Unit,
    onMore: (all: Boolean) -> Unit,
    onStop: () -> Unit,
) {
    // Positions of the ticked results. A new search starts with nothing ticked.
    var ticked by rememberSaveable(state.searchId) { mutableStateOf(listOf<Int>()) }
    BackHandler(enabled = ticked.isNotEmpty()) { ticked = emptyList() }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (photoPath != null) {
                AsyncImage(
                    model = File(photoPath),
                    contentDescription = "Your photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 68.dp, height = 90.dp).clip(RoundedCornerShape(4.dp)),
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (state.barcode != null) "Barcode ${state.barcode}" else "Searched for:",
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.height(4.dp))
                SearchField(query, onQueryChange, onSearch)
            }
        }

        state.message?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (state.candidates.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (state.candidates.size == 1) "Tap the game to review and save it"
                    else "Tap one to review it, or tick several to add together",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                )
                if (state.candidates.size > 1) {
                    val all = ticked.size == state.candidates.size
                    TextButton(onClick = { ticked = if (all) emptyList() else state.candidates.indices.toList() }) {
                        Text(if (all) "Clear all" else "Select all")
                    }
                }
            }
        }

        val context = LocalContext.current
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(state.candidates) { i, c ->
                CandidateCard(
                    c,
                    ticked = i in ticked,
                    onTick = if (state.candidates.size > 1) ({ on -> ticked = if (on) ticked + i else ticked - i }) else null,
                    onClick = { onPick(c) },
                )
            }
            state.more?.let { more ->
                item(key = "more") { MoreResults(more, state.candidates.size, onMore, onStop) }
            }
            if (query.isNotBlank() && !query.startsWith("http")) {
                item {
                    TextButton(onClick = {
                        val url = "https://www.google.com/search?q=" + Uri.encode("$query video game")
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    }) {
                        Icon(Icons.Default.TravelExplore, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Not here? Look on the web, then share the page to Cartfolio")
                    }
                }
            }
        }

        if (ticked.isNotEmpty()) {
            AddSelectedBar(ticked.size, onClear = { ticked = emptyList() }) { status ->
                onAddSelected(ticked.sorted().map { state.candidates[it] }, status)
            }
            return@Column
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SmallAction(Icons.Default.QrCodeScanner, "Barcode", onBarcode, Modifier.weight(1f))
            SmallAction(Icons.Default.CameraAlt, "Photo", onRetake, Modifier.weight(1f))
            SmallAction(Icons.Default.Edit, "Manual", onManual, Modifier.weight(1f))
        }
    }
}

/** Under the results when the database has more of them. */
@Composable
private fun MoreResults(more: More, shown: Int, onMore: (all: Boolean) -> Unit, onStop: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (more.loading != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    "$shown so far. ${more.loading}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onStop) { Text("Stop") }
            }
            return@Column
        }
        more.problem?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(bottom = 8.dp))
        }
        if (more.next == LookupResult.ASK_SHOPS) {
            FilledTonalButton(onClick = { onMore(false) }, modifier = Modifier.fillMaxWidth()) { Text("Search online too") }
            Text(
                "Not in the list above? The online database has newer games, consoles and controllers. " +
                    "It allows 20 free name searches a day.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { onMore(false) }, modifier = Modifier.weight(1f)) { Text("Show more") }
            OutlinedButton(onClick = { onMore(true) }, modifier = Modifier.weight(1f)) { Text("Load all") }
        }
        Text(
            "Results come up to 10 at a time, and each batch uses one of your 20 free name searches a day. " +
                "Loaded results are remembered.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun CandidateCard(
    c: GameCandidate,
    ticked: Boolean,
    onTick: ((Boolean) -> Unit)?,
    onClick: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Review", onClick = onClick),
        colors = if (ticked) CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer) else CardDefaults.cardColors(),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            PictureOrPlaceholder(c.images.firstOrNull(), c.name, c.platform, Modifier.size(width = 72.dp, height = 84.dp), compact = true,
                header = WhiteHeader.of(c.platform, c.type))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.name, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                versionLabel(c.platform, c.region, c.edition, c.type.takeIf { it != "Game" })?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    listOfNotNull(c.releaseDate?.take(4), c.publisher, c.source).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onTick != null) {
                Checkbox(
                    checked = ticked,
                    onCheckedChange = onTick,
                    modifier = Modifier.semantics { contentDescription = "Select ${c.name}" },
                )
            }
        }
    }
}

/** Shown while results are ticked. Adding asks which status to give them all. */
@Composable
private fun AddSelectedBar(count: Int, onClear: () -> Unit, onAdd: (GameStatus) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = onClear) { Text("Clear") }
        Box(Modifier.weight(1f)) {
            Button(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Add ${gameCount(count)} as…")
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                GameStatus.entries.forEach { status ->
                    DropdownMenuItem(
                        text = { Text(status.label) },
                        leadingIcon = { StatusDot(status, 10) },
                        onClick = { menu = false; onAdd(status) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, maxLines = 1)
    }
}
