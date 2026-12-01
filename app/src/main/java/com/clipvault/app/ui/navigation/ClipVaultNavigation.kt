package com.clipvault.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.clipvault.app.ui.theme.ClipVaultColors

/** The three top-level destinations. */
enum class ClipVaultDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    DOWNLOAD("download", "Download", Icons.Rounded.Download),
    HISTORY("history", "History", Icons.Outlined.History),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings),
}

@Composable
fun ClipVaultNavigation(
    requestedRoute: String? = null,
    onRequestedRouteConsumed: () -> Unit = {},
    downloadContent: @Composable () -> Unit,
    historyContent: @Composable () -> Unit,
    settingsContent: @Composable () -> Unit,
) {
    val navController = rememberNavController()
    val tabs = remember { ClipVaultDestination.entries.toList() }

    LaunchedEffect(requestedRoute) {
        val target = requestedRoute ?: return@LaunchedEffect
        if (navController.currentDestination?.route != target) {
            navController.navigate(target) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
        onRequestedRouteConsumed()
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        containerColor = ClipVaultColors.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Box(
                modifier = Modifier
                    .background(ClipVaultColors.Background)
                    .navigationBarsPadding(),
            ) {
                NavigationBar(
                    containerColor = ClipVaultColors.Background,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(0.dp))
                        .background(ClipVaultColors.Background),
                ) {
                    tabs.forEach { destination ->
                        val selected = backStackEntry?.destination?.hierarchy?.any {
                            it.route == destination.route
                        } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (currentRoute != destination.route) {
                                    navController.navigate(destination.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = destination.label,
                                )
                            },
                            label = {
                                Text(
                                    text = destination.label,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ClipVaultColors.Primary,
                                selectedTextColor = ClipVaultColors.Primary,
                                unselectedIconColor = ClipVaultColors.TextTertiary,
                                unselectedTextColor = ClipVaultColors.TextTertiary,
                                indicatorColor = ClipVaultColors.PrimarySoft,
                            ),
                        )
                    }
                }
                HorizontalDivider(
                    color = ClipVaultColors.OutlineFaint,
                    thickness = 1.dp,
                )
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ClipVaultColors.Background)
                .padding(bottom = padding.calculateBottomPadding()),
        ) {
            NavHost(
                navController = navController,
                startDestination = ClipVaultDestination.DOWNLOAD.route,
            ) {
                composable(ClipVaultDestination.DOWNLOAD.route) { downloadContent() }
                composable(ClipVaultDestination.HISTORY.route) { historyContent() }
                composable(ClipVaultDestination.SETTINGS.route) { settingsContent() }
            }
        }
    }
}
