@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.priceraahi.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.Flow

private data class Tab(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)
private val tabs = listOf(
    Tab("home", "Home", Icons.Filled.Home), Tab("track", "Track", Icons.Filled.Timeline), Tab("compare", "Compare", Icons.Filled.SwapHoriz),
    Tab("alerts", "Alerts", Icons.Filled.Notifications), Tab("profile", "Profile", Icons.Filled.Person),
)

/** Increments every time the screen resumes, so permission states re-read after visiting Settings. */
@Composable
fun rememberResumeTick(): Int {
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}

@Composable
fun AppRoot(vm: MainViewModel, openProductRequests: Flow<Long>) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(Unit) { vm.openProduct.collect { nav.navigate("product/$it") } }
    LaunchedEffect(Unit) { openProductRequests.collect { nav.navigate("product/$it") } }
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route

    Box(Modifier.fillMaxSize().background(PR.screen)) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar(containerColor = PR.BackgroundDeep.copy(alpha = 0.92f)) {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = current == t.route,
                            onClick = { nav.goTab(t.route) },
                            icon = {
                                val unread = alerts.count { !it.read }
                                if (t.route == "alerts" && unread > 0) BadgedBox(badge = { Badge { Text("$unread") } }) { Icon(t.icon, t.label) }
                                else Icon(t.icon, t.label)
                            },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Color.White, selectedTextColor = PR.Cyan,
                                indicatorColor = PR.Primary.copy(alpha = 0.55f), unselectedIconColor = PR.TextFaint, unselectedTextColor = PR.TextFaint),
                        )
                    }
                }
            },
        ) { inner ->
            NavHost(nav, startDestination = "home", modifier = Modifier.padding(inner)) {
                composable("home") { HomeScreen(vm, onOpen = { nav.navigate("product/$it") }, onTab = { nav.goTab(it) }) }
                composable("track") { TrackScreen(vm, onOpen = { nav.navigate("product/$it") }) }
                composable("compare") { CompareScreen(vm) }
                composable("alerts") { AlertsScreen(vm, onOpen = { nav.navigate("product/$it") }) }
                composable("profile") { ProfileScreen(vm) }
                composable("product/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                    ProductDetailScreen(vm, e.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() }, onCompare = { nav.goTab("compare") })
                }
            }
        }
    }
}

private fun NavHostController.goTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
