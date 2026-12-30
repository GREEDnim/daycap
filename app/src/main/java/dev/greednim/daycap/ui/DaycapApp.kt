package dev.greednim.daycap.ui

import androidx.annotation.StringRes
import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import dev.greednim.daycap.MainActivity
import dev.greednim.daycap.domain.TimeMath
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
import dev.greednim.daycap.ui.theme.Space
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect

private object Routes {
    const val TODAY = "today"
    const val LIMITS = "limits"
    const val INSIGHTS = "insights"
    const val SETTINGS = "settings"
    const val PICKER = "picker"
    const val RULE_PATTERN = "rule/{packageName}"
    const val INSIGHT_PATTERN = "insight/{packageName}?range={range}"

    fun rule(packageName: String): String = "rule/$packageName"

    fun insight(packageName: String, rangeDays: Int): String = "insight/$packageName?range=$rangeDays"
}

private enum class TopLevelDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    TODAY(Routes.TODAY, R.string.today, Icons.Filled.Home),
    LIMITS(Routes.LIMITS, R.string.limits, Icons.AutoMirrored.Filled.List),
    INSIGHTS(Routes.INSIGHTS, R.string.insights, Icons.Filled.DateRange),
    SETTINGS(Routes.SETTINGS, R.string.settings, Icons.Filled.Settings),
}

private val TOP_LEVEL_ROUTES = TopLevelDestination.entries.map { it.route }.toSet()

@Composable
fun DaycapApp(viewModel: AppViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val current = settings

    // Refresh across midnight while the app stays open (one exact delay, no polling).
    LaunchedEffect(viewModel) {
        while (true) {
            val now = System.currentTimeMillis()
            val nextMidnight = TimeMath.nextMidnightEpochMs(now, ZoneId.systemDefault())
            delay((nextMidnight - now).coerceAtLeast(1_000L) + 500L)
            viewModel.onResume()
        }
    }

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
    val snackbarHostState = remember { SnackbarHostState() }
    val shortcutAction by viewModel.shortcutAction.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }
    LaunchedEffect(shortcutAction) {
        if (shortcutAction == MainActivity.ACTION_ADD_RULE) {
            navController.navigate(Routes.PICKER)
            viewModel.clearShortcutAction()
        }
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val topLevelRoutes = TopLevelDestination.entries.map { it.route }.toSet()
    val showBottomBar = currentRoute == null || currentRoute in topLevelRoutes

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val expanded = maxWidth >= 600.dp
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar && !expanded) {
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
                                        stringResource(destination.labelRes).uppercase(),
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
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (expanded) {
                SignalNavRail(
                    currentRoute = currentRoute,
                    onSelect = { navController.navigateTopLevel(it) },
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(DaycapTheme.extended.hairline),
                )
            }
            NavHost(
            navController = navController,
            startDestination = Routes.TODAY,
            enterTransition = {
                val topLevelSwitch = initialState.destination.route in TOP_LEVEL_ROUTES &&
                    targetState.destination.route in TOP_LEVEL_ROUTES
                if (topLevelSwitch) {
                    EnterTransition.None
                } else {
                    fadeIn(tween(200)) + slideInHorizontally(tween(220)) { width -> width / 14 }
                }
            },
            exitTransition = {
                val topLevelSwitch = initialState.destination.route in TOP_LEVEL_ROUTES &&
                    targetState.destination.route in TOP_LEVEL_ROUTES
                if (topLevelSwitch) ExitTransition.None else fadeOut(tween(120))
            },
            popEnterTransition = {
                val topLevelSwitch = initialState.destination.route in TOP_LEVEL_ROUTES &&
                    targetState.destination.route in TOP_LEVEL_ROUTES
                if (topLevelSwitch) EnterTransition.None else fadeIn(tween(200))
            },
            popExitTransition = {
                val topLevelSwitch = initialState.destination.route in TOP_LEVEL_ROUTES &&
                    targetState.destination.route in TOP_LEVEL_ROUTES
                if (topLevelSwitch) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(140)) + slideOutHorizontally(tween(160)) { width -> width / 14 }
                }
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            composable(Routes.TODAY) {
                TodayScreen(
                    viewModel = viewModel,
                    onAddLimit = { navController.navigate(Routes.PICKER) },
                    onOpenLimits = { navController.navigateTopLevel(TopLevelDestination.LIMITS) },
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
                    onOpenApp = { packageName, rangeDays ->
                        navController.navigate(Routes.insight(packageName, rangeDays))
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
                val popRuleIfTop = {
                    if (navController.currentBackStackEntry?.destination?.route == Routes.RULE_PATTERN) {
                        navController.popBackStack()
                    }
                }
                RuleEditorScreen(
                    viewModel = viewModel,
                    packageName = packageName,
                    onBack = popRuleIfTop,
                    onDone = popRuleIfTop,
                )
            }
            composable(
                route = Routes.INSIGHT_PATTERN,
                arguments = listOf(
                    navArgument("packageName") { type = NavType.StringType },
                    navArgument("range") {
                        type = NavType.IntType
                        defaultValue = 7
                    },
                ),
            ) { entry ->
                val packageName = entry.arguments?.getString("packageName").orEmpty()
                val rangeDays = entry.arguments?.getInt("range") ?: 7
                AppInsightsScreen(
                    viewModel = viewModel,
                    packageName = packageName,
                    initialRangeDays = rangeDays,
                    onBack = { navController.popBackStack() },
                    onEditRule = { navController.navigate(Routes.rule(packageName)) },
                )
            }
        }
        }
    }
    }
}

@Composable
private fun SignalNavRail(
    currentRoute: String?,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .width(88.dp)
            .padding(vertical = Space.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        TopLevelDestination.entries.forEach { destination ->
            val selected = currentRoute == destination.route
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable { onSelect(destination) }
                    .semantics {
                        role = Role.Tab
                        this.selected = selected
                    }
                    .padding(vertical = Space.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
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
                Spacer(Modifier.height(Space.xs))
                Text(
                    text = stringResource(destination.labelRes).uppercase(),
                    style = DaycapType.MonoCaption,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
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
