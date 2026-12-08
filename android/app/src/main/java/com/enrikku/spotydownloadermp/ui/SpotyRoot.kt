package com.enrikku.spotydownloadermp.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.enrikku.spotydownloadermp.ui.downloads.DownloadsScreen
import com.enrikku.spotydownloadermp.ui.navigation.DownloadsRoute
import com.enrikku.spotydownloadermp.ui.navigation.SearchRoute
import com.enrikku.spotydownloadermp.ui.navigation.SettingsRoute
import com.enrikku.spotydownloadermp.ui.navigation.TabRequests
import com.enrikku.spotydownloadermp.ui.navigation.TopLevelDestination
import com.enrikku.spotydownloadermp.ui.search.SearchScreen
import com.enrikku.spotydownloadermp.ui.settings.SettingsScreen

@Composable
fun SpotyRoot(tabRequests: TabRequests) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    // Cambios de pestaña pedidos desde fuera: compartir, notificaciones, "Descargar"
    val requestedTab by tabRequests.requested.collectAsStateWithLifecycle()
    LaunchedEffect(requestedTab) {
        requestedTab?.let {
            navController.navigateToTab(it)
            tabRequests.consume()
        }
    }

    Scaffold(
        // Cada pantalla tiene su propia barra superior y gestiona sus márgenes
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = currentDestination?.hierarchy?.any { it.hasRoute(destination.route::class) } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navController.navigateToTab(destination) },
                        icon = {
                            Icon(
                                painterResource(if (selected) destination.selectedIcon else destination.icon),
                                contentDescription = null,
                            )
                        },
                        label = { Text(destination.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = SearchRoute,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable<SearchRoute> {
                SearchScreen(
                    onOpenSettings = { navController.navigateToTab(TopLevelDestination.Settings) },
                )
            }
            composable<DownloadsRoute> { DownloadsScreen() }
            composable<SettingsRoute> { SettingsScreen() }
        }
    }
}

private fun NavController.navigateToTab(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
