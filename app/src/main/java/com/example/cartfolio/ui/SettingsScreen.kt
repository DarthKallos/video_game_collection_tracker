package com.example.cartfolio.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.cartfolio.BuildConfig
import com.example.cartfolio.data.GameCsv
import com.example.cartfolio.data.GameStatus
import com.example.cartfolio.update.UpdateViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: LibraryViewModel, updateVm: UpdateViewModel, onBack: () -> Unit) {
    val columns by vm.shelfColumns.collectAsState()
    val titleCase by vm.titleCase.collectAsState()
    val cutOut by vm.cutOut.collectAsState()
    val allGames by vm.allGames.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var exportList by remember { mutableStateOf<GameStatus?>(null) }
    var confirmTitleCase by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var sliderValue by remember(columns) { mutableIntStateOf(columns) }

    fun listName(status: GameStatus?) = status?.label ?: "All games"

    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = vm.writeCsv(uri, exportList)
                Toast.makeText(
                    context,
                    if (ok) "Saved ${listName(exportList)}" else "Couldn't save the file",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val openCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = vm.importCsv(uri)
                Toast.makeText(
                    context,
                    when {
                        result == null -> "That file isn't a game list. Choose a CSV saved from Cartfolio."
                        result.skipped == 0 -> "Added ${gameCount(result.added)}"
                        else -> "Added ${gameCount(result.added)}. ${result.skipped} already here."
                    },
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            // ---- Display -------------------------------------------------------
            Section("Display") {
                Text("Games per shelf", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "How many stand side by side in Shelf view: $sliderValue",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = sliderValue.toFloat(),
                    onValueChange = { sliderValue = it.roundToInt() },
                    onValueChangeFinished = { vm.setShelfColumns(sliderValue) },
                    valueRange = 2f..5f,
                    steps = 2,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    (2..5).forEach { Text("$it", style = MaterialTheme.typography.labelSmall) }
                }
                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "Remove white backgrounds",
                    detail = "Cuts boxes and consoles out of plain white shop pictures so they stand on the shelf. Covers aren't changed.",
                    checked = cutOut,
                    onChange = vm::setCutOut,
                )
            }

            // ---- Adding games ----------------------------------------------------
            Section("Names") {
                SwitchRow(
                    title = "Use Title Case for names",
                    detail = "“the legend of zelda” becomes “The Legend of Zelda” when a game is saved.",
                    checked = titleCase,
                    onChange = vm::setTitleCase,
                )
                if (titleCase && !allGames.isNullOrEmpty()) {
                    OutlinedButton(onClick = { confirmTitleCase = true }) {
                        Text("Apply to games already on my shelf")
                    }
                }
            }

            // ---- Export ----------------------------------------------------------
            Section("Export and backup") {
                Text(
                    "Save a list as a spreadsheet file, or share it as text (handy for sending your For Trade list). A saved file of all your games is also a backup, except for photos you took yourself.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val games = allGames.orEmpty()
                    FilterChip(
                        selected = exportList == null,
                        onClick = { exportList = null },
                        label = { Text("All (${games.size})") },
                    )
                    GameStatus.entries.forEach { s ->
                        FilterChip(
                            selected = exportList == s,
                            onClick = { exportList = s },
                            label = { Text("${s.label} (${games.count { it.status == s }})") },
                            leadingIcon = { StatusDot(s) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        saveCsv.launch("Cartfolio - ${listName(exportList)}.csv")
                    }) {
                        Icon(Icons.Default.Save, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save CSV")
                    }
                    OutlinedButton(onClick = {
                        scope.launch {
                            val list = vm.gamesForExport(exportList)
                            if (list.isEmpty()) {
                                Toast.makeText(context, "That list is empty", Toast.LENGTH_SHORT).show()
                                return@launch
                            }
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "My games: ${listName(exportList)}")
                                putExtra(Intent.EXTRA_TEXT, GameCsv.text(list, listName(exportList)))
                            }
                            context.startActivity(Intent.createChooser(send, "Share list"))
                        }
                    }) {
                        Icon(Icons.Default.Share, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share as text")
                    }
                }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = { openCsv.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")) }) {
                    Icon(Icons.Default.FileOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import a saved CSV")
                }
            }

            // ---- About -----------------------------------------------------------
            Section("About") {
                Text("Cartfolio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (BuildConfig.GITHUB_REPO.isNotBlank()) OutlinedButton(
                        enabled = !checking,
                        onClick = {
                            scope.launch {
                                checking = true
                                val found = updateVm.checkNow()
                                checking = false
                                if (!found) {
                                    Toast.makeText(context, "No newer version found", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    ) {
                        if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.SystemUpdate, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Check for updates")
                    }
                    if (BuildConfig.GITHUB_REPO.isNotBlank()) {
                        TextButton(onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.GITHUB_REPO}"))
                                )
                            }
                        }) {
                            Icon(Icons.Default.Code, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Source")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "The built-in game list comes from the libretro database (CC BY-SA 4.0), which gathers No-Intro, Redump, " +
                        "GameTDB and PSX Data Center. Covers are loaded from the libretro-thumbnails project and belong to " +
                        "their publishers. Other details come from UPCitemdb and web pages you share. Boxes and barcodes are " +
                        "read on your phone with Google ML Kit. Your collection is stored only on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmTitleCase) {
        AlertDialog(
            onDismissRequest = { confirmTitleCase = false },
            title = { Text("Change existing names?") },
            text = { Text("Every name on your shelf will be converted to Title Case. This can't be undone automatically.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmTitleCase = false
                    scope.launch {
                        val n = vm.applyTitleCaseToAll()
                        Toast.makeText(
                            context,
                            if (n == 0) "All names were already in Title Case" else "Updated $n name${if (n == 1) "" else "s"}",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }) { Text("Convert") }
            },
            dismissButton = { TextButton(onClick = { confirmTitleCase = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(12.dp))
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    Column(content = content)
    Spacer(Modifier.height(12.dp))
    HorizontalDivider()
}

@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
