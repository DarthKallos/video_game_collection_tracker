package com.example.cartfolio

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.cartfolio.ui.GameDetailScreen
import com.example.cartfolio.ui.LibraryScreen
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.cartfolio.ui.LibraryViewModel
import com.example.cartfolio.ui.LocalCutOut
import com.example.cartfolio.ui.SettingsScreen
import com.example.cartfolio.ui.SharedItem
import com.example.cartfolio.ui.ScanScreen
import com.example.cartfolio.ui.ScanViewModel
import com.example.cartfolio.ui.theme.CartfolioTheme
import com.example.cartfolio.update.UpdatePrompt
import com.example.cartfolio.update.UpdateViewModel
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    /** Set when another app shares a page or picture to this one, until the Add screen picks it up. */
    private val shared = MutableStateFlow<SharedItem?>(null)

    private fun readShared(intent: Intent) {
        // Reopening from the recent apps list repeats the old intent
        if (intent.action != Intent.ACTION_SEND || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val picture = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        val text = listOfNotNull(intent.getStringExtra(Intent.EXTRA_SUBJECT), intent.getStringExtra(Intent.EXTRA_TEXT))
            .distinct().joinToString("\n").trim()
        shared.value = when {
            intent.type?.startsWith("image/") == true && picture != null -> SharedItem.Picture(picture)
            text.isNotEmpty() -> SharedItem.Text(text)
            else -> null
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readShared(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) readShared(intent)
        setContent {
            CartfolioTheme {
                val nav = rememberNavController()
                // One library view model shared by every screen
                val libraryVm: LibraryViewModel = viewModel()
                // Checks GitHub for a newer release each time the app opens
                val updateVm: UpdateViewModel = viewModel()
                UpdatePrompt(updateVm)
                val sharedItem by shared.collectAsState()
                LaunchedEffect(sharedItem) { if (sharedItem != null) nav.navigate("scan") }
                val cutOut by libraryVm.cutOut.collectAsState()

                CompositionLocalProvider(LocalCutOut provides cutOut) {
                NavHost(navController = nav, startDestination = "library") {
                    composable("library") {
                        LibraryScreen(
                            vm = libraryVm,
                            onAddGame = { nav.navigate("scan") },
                            onOpenGame = { id -> nav.navigate("game/$id") },
                            onSettings = { nav.navigate("settings") },
                        )
                    }
                    composable("settings") {
                        SettingsScreen(
                            vm = libraryVm,
                            updateVm = updateVm,
                            onBack = { nav.popBackStack() },
                        )
                    }
                    composable("scan") {
                        val scanVm: ScanViewModel = viewModel()
                        ScanScreen(
                            scanVm = scanVm,
                            libraryVm = libraryVm,
                            onBack = { nav.popBackStack() },
                            onSaved = { nav.popBackStack("library", inclusive = false) },
                            shared = sharedItem,
                            onSharedUsed = { shared.value = null },
                        )
                    }
                    composable(
                        "game/{id}",
                        arguments = listOf(navArgument("id") { type = NavType.LongType }),
                    ) { entry ->
                        GameDetailScreen(
                            vm = libraryVm,
                            gameId = entry.arguments?.getLong("id") ?: 0L,
                            onBack = { nav.popBackStack() },
                        )
                    }
                }
                }
            }
        }
    }
}
