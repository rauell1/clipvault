package com.clipvault.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.clipvault.app.MainActivity
import com.clipvault.app.ui.navigation.ClipVaultNavigation
import com.clipvault.app.ui.screens.DownloadScreen
import com.clipvault.app.ui.screens.HistoryScreen
import com.clipvault.app.ui.screens.SettingsScreen
import com.clipvault.app.viewmodel.DownloadViewModel
import com.clipvault.app.viewmodel.HistoryViewModel
import com.clipvault.app.viewmodel.SettingsViewModel
import kotlinx.coroutines.flow.StateFlow

/**
 * Composes the whole app: one ViewModel per tab, shared navigation state, and
 * the bridge that feeds share-intent text into the download screen.
 *
 * The start tab and shared text are read exactly once per composition, so a
 * configuration change (rotation) never yanks the user back to another tab.
 */
@Composable
fun ClipVaultRoot(
    sharedText: StateFlow<String?>,
    startTab: StateFlow<String?>,
    onSharedTextConsumed: () -> Unit,
    onStartTabConsumed: () -> Unit = {},
) {
    val downloadViewModel: DownloadViewModel = viewModel()
    val historyViewModel: HistoryViewModel = viewModel()
    val settingsViewModel: SettingsViewModel = viewModel()

    val shared by sharedText.collectAsStateWithLifecycle()
    val tab by startTab.collectAsStateWithLifecycle()

    LaunchedEffect(shared) {
        val incoming = shared ?: return@LaunchedEffect
        downloadViewModel.pasteFromClipboard(incoming)
        onSharedTextConsumed()
    }

    ClipVaultNavigation(
        requestedRoute = tab,
        onRequestedRouteConsumed = onStartTabConsumed,
        downloadContent = { DownloadScreen(viewModel = downloadViewModel) },
        historyContent = { HistoryScreen(viewModel = historyViewModel) },
        settingsContent = { SettingsScreen(viewModel = settingsViewModel) },
    )
}
