package com.wajahatkarim.pockethog.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.wajahatkarim.pockethog.data.PostHogRepository
import com.wajahatkarim.pockethog.ui.replay.ReplayScreen
import com.wajahatkarim.pockethog.ui.screens.ActivityScreen
import com.wajahatkarim.pockethog.ui.screens.DashboardScreen
import com.wajahatkarim.pockethog.ui.screens.ErrorDetailScreen
import com.wajahatkarim.pockethog.ui.screens.ErrorsScreen
import com.wajahatkarim.pockethog.ui.screens.EventScreen
import com.wajahatkarim.pockethog.ui.screens.FlagsScreen
import com.wajahatkarim.pockethog.ui.screens.HomeScreen
import com.wajahatkarim.pockethog.ui.screens.InsightScreen
import com.wajahatkarim.pockethog.ui.screens.InsightsScreen
import com.wajahatkarim.pockethog.ui.screens.LicensesScreen
import com.wajahatkarim.pockethog.ui.screens.MoreScreen
import com.wajahatkarim.pockethog.ui.screens.PersonScreen
import com.wajahatkarim.pockethog.ui.screens.PersonsScreen
import com.wajahatkarim.pockethog.ui.screens.ProjectsScreen
import com.wajahatkarim.pockethog.ui.screens.ReplaysScreen
import com.wajahatkarim.pockethog.ui.screens.WebAnalyticsScreen
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

sealed interface Route {
    @Serializable data object Home : Route
    @Serializable data object Insights : Route
    @Serializable data object Replays : Route
    @Serializable data object Activity : Route
    @Serializable data object More : Route

    @Serializable data class Dashboard(val id: Long, val name: String) : Route
    @Serializable data class Insight(val id: Long, val name: String, val dashboardId: Long? = null) : Route
    @Serializable data class Replay(val id: String) : Route
    @Serializable data class Event(val uuid: String, val name: String, val at: String, val person: String) : Route
    @Serializable data class Person(val id: String, val name: String) : Route
    @Serializable data class ErrorDetail(val id: String, val name: String, val description: String, val dateFrom: String) : Route
    @Serializable data object Errors : Route
    @Serializable data object Persons : Route
    @Serializable data object Flags : Route
    @Serializable data object WebAnalytics : Route
    @Serializable data object Projects : Route
    @Serializable data object Licenses : Route
}

val LocalRepository = staticCompositionLocalOf<PostHogRepository> { error("No PostHog session") }

private class Tab(val route: Route, val type: KClass<out Route>, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs = listOf(
    Tab(Route.Home, Route.Home::class, "Home", Icons.Outlined.Home, Icons.Rounded.Home),
    Tab(Route.Insights, Route.Insights::class, "Insights", Icons.Outlined.BarChart, Icons.Rounded.BarChart),
    Tab(Route.Replays, Route.Replays::class, "Replays", Icons.Outlined.SmartDisplay, Icons.Rounded.SmartDisplay),
    Tab(Route.Activity, Route.Activity::class, "Activity", Icons.Outlined.Sensors, Icons.Rounded.Sensors),
    Tab(Route.More, Route.More::class, "More", Icons.Outlined.GridView, Icons.Rounded.GridView),
)

private fun NavHostController.openTab(route: Route) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun MainNavigation(repository: PostHogRepository) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val activeTab = tabs.find { tab -> entry?.destination?.hasRoute(tab.type) == true }
    val open: (Route) -> Unit = { nav.navigate(it) { launchSingleTop = true } }
    val back: () -> Unit = { nav.popBackStack() }

    CompositionLocalProvider(LocalRepository provides repository) {
        Column {
            Box(Modifier.weight(1f).then(if (activeTab != null) Modifier.consumeWindowInsets(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)) else Modifier)) {
                NavHost(nav, Route.Home, enterTransition = { fadeIn(tween(120)) }, exitTransition = { fadeOut(tween(60)) }) {
                    composable<Route.Home> { HomeScreen(open) { nav.openTab(it) } }
                    composable<Route.Insights> { InsightsScreen(open) }
                    composable<Route.Replays> { ReplaysScreen(open) }
                    composable<Route.Activity> { ActivityScreen(open) }
                    composable<Route.More> { MoreScreen(open) }
                    composable<Route.Dashboard> { DashboardScreen(it.toRoute(), open, back) }
                    composable<Route.Insight> { InsightScreen(it.toRoute(), back) }
                    composable<Route.Replay> { ReplayScreen(it.toRoute<Route.Replay>().id, back) }
                    composable<Route.Event> { EventScreen(it.toRoute(), open, back) }
                    composable<Route.Person> { PersonScreen(it.toRoute(), open, back) }
                    composable<Route.Errors> { ErrorsScreen(open, back) }
                    composable<Route.ErrorDetail> { ErrorDetailScreen(it.toRoute(), open, back) }
                    composable<Route.Persons> { PersonsScreen(open, back) }
                    composable<Route.Flags> { FlagsScreen(back) }
                    composable<Route.WebAnalytics> { WebAnalyticsScreen(back) }
                    composable<Route.Projects> { ProjectsScreen(back) }
                    composable<Route.Licenses> { LicensesScreen(back) }
                }
            }
            if (activeTab != null) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    tabs.forEach { tab ->
                        val selected = tab == activeTab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { nav.openTab(tab.route) },
                            icon = { Icon(if (selected) tab.selectedIcon else tab.icon, null) },
                            label = { Text(tab.label, maxLines = 1) },
                        )
                    }
                }
            }
        }
    }
}
