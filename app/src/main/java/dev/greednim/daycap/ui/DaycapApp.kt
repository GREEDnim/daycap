package dev.greednim.daycap.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.greednim.daycap.ui.screens.AppInsightsScreen
import dev.greednim.daycap.ui.screens.AppPickerScreen
import dev.greednim.daycap.ui.screens.InsightsScreen
import dev.greednim.daycap.ui.screens.LimitsScreen
import dev.greednim.daycap.ui.screens.OnboardingScreen
import dev.greednim.daycap.ui.screens.RuleEditorScreen
import dev.greednim.daycap.ui.screens.SettingsScreen
import dev.greednim.daycap.ui.screens.TodayScreen
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType

private object Routes {
    const val TODAY = "today"
    const val LIMITS = "limits"
    const val INSIGHTS = "insights"
    const val SETTINGS = "settings"
    const val PICKER = "picker"
    const val RULE_PATTERN = "rule/{packageName}"
    const val INSIGHT_PATTERN = "insight/{packageName}"

    fun rule(packageName: String): String = "rule/$packageName"

    fun insight(packageName: String): String = "insight/$packageName"
}

private enum class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    TODAY(Routes.TODAY, "Today", Icons.Filled.Home),
    LIMITS(Routes.LIMITS, "Limits", Icons.AutoMirrored.Filled.List),
    INSIGHTS(Routes.INSIGHTS, "Insights", Icons.Filled.DateRange),
    SETTINGS(Routes.SETTINGS, "Settings", Icons.Filled.Settings),
}

@Composable
fun DaycapApp(viewModel: AppViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val current = settings

    when {
        current == null -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        !current.onboardingComplete -> {
            OnboardingScreen(
                viewModel = viewModel,
                onDone = { viewModel.completeOnboarding() },
            )
        }

        else -> {
            MainShell(viewModel)
        }
    }
}

@Composable
private fun MainShell(viewModel: AppViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val topLevelRoutes = TopLevelDestination.entries.map { it.route }.toSet()
    val showBottomBar = currentRoute == null || currentRoute in topLevelRoutes

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                ) {
                    TopLevelDestination.entries.forEach { destination ->
                        val selected = currentRoute == destination.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navController.navigateTopLevel(destination) },
                            icon = {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = destination.icon,
                                        contentDescription = null,
                                        tint = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            },
                            label = {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        destination.label.uppercase(),
                                        style = DaycapType.MonoCaption,
                                        maxLines = 1,
                                    )
                                    if (selected) {
                                        Spacer(Modifier.height(3.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(width = 16.dp, height = 2.dp)
                                                .background(DaycapTheme.extended.dotOn),
                                        )
                                    }
                                }
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.Unspecified,
                                unselectedIconColor = Color.Unspecified,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = Color.Transparent,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.TODAY,
            enterTransition = {
                fadeIn(tween(200)) + slideInHorizontally(tween(220)) { width -> width / 14 }
            },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(200)) },
            popExitTransition = {
                fadeOut(tween(140)) + slideOutHorizontally(tween(160)) { width -> width / 14 }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(Routes.TODAY) {
                TodayScreen(
                    viewModel = viewModel,
                    onAddLimit = { navController.navigate(Routes.PICKER) },
                    onOpenRule = { packageName ->
                        navController.navigate(Routes.rule(packageName))
                    },
                )
            }
            composable(Routes.LIMITS) {
                LimitsScreen(
                    viewModel = viewModel,
                    onAddApp = { navController.navigate(Routes.PICKER) },
                    onOpenRule = { packageName ->
                        navController.navigate(Routes.rule(packageName))
                    },
                )
            }
            composable(Routes.INSIGHTS) {
                InsightsScreen(
                    viewModel = viewModel,
                    onOpenApp = { packageName ->
                        navController.navigate(Routes.insight(packageName))
                    },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(viewModel = viewModel)
            }
            composable(Routes.PICKER) {
                AppPickerScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onAppSelected = { packageName ->
                        navController.navigate(Routes.rule(packageName)) {
                            popUpTo(Routes.PICKER) { inclusive = true }
                        }
                    },
                )
            }
            composable(
                route = Routes.RULE_PATTERN,
                arguments = listOf(navArgument("packageName") { type = NavType.StringType }),
            ) { entry ->
                val packageName = entry.arguments?.getString("packageName").orEmpty()
                RuleEditorScreen(
                    viewModel = viewModel,
                    packageName = packageName,
                    onBack = { navController.popBackStack() },
                    onDone = { navController.popBackStack() },
                )
            }
            composable(
                route = Routes.INSIGHT_PATTERN,
                arguments = listOf(navArgument("packageName") { type = NavType.StringType }),
            ) { entry ->
                val packageName = entry.arguments?.getString("packageName").orEmpty()
                AppInsightsScreen(
                    viewModel = viewModel,
                    packageName = packageName,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

private fun NavHostController.navigateTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
