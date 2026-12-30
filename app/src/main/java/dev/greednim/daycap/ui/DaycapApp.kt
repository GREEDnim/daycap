package dev.greednim.daycap.ui

import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.Surface
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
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
import dev.greednim.daycap.ui.components.DaycapIcons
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
    TODAY(Routes.TODAY, R.string.today, DaycapIcons.Today),
    LIMITS(Routes.LIMITS, R.string.limits, DaycapIcons.Limits),
    INSIGHTS(Routes.INSIGHTS, R.string.insights, DaycapIcons.Insights),
    SETTINGS(Routes.SETTINGS, R.string.settings, DaycapIcons.Settings),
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
                SignalNavBar(
                    currentRoute = currentRoute,
                    onSelect = { navController.navigateTopLevel(it) },
                )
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
                    fadeIn(tween(180)) + slideInHorizontally(tween(200)) { width -> width / 14 }
                }
            },
            exitTransition = {
                val topLevelSwitch = initialState.destination.route in TOP_LEVEL_ROUTES &&
                    targetState.destination.route in TOP_LEVEL_ROUTES
                if (topLevelSwitch) ExitTransition.None else fadeOut(tween(110))
            },
            popEnterTransition = {
                val topLevelSwitch = initialState.destination.route in TOP_LEVEL_ROUTES &&
                    targetState.destination.route in TOP_LEVEL_ROUTES
                if (topLevelSwitch) EnterTransition.None else fadeIn(tween(180))
            },
            popExitTransition = {
                val topLevelSwitch = initialState.destination.route in TOP_LEVEL_ROUTES &&
                    targetState.destination.route in TOP_LEVEL_ROUTES
                if (topLevelSwitch) {
                    ExitTransition.None
                } else {
                    fadeOut(tween(130)) + slideOutHorizontally(tween(150)) { width -> width / 14 }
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
private fun SignalNavBar(
    currentRoute: String?,
    onSelect: (TopLevelDestination) -> Unit,
) {
    val destinations = TopLevelDestination.entries
    val selectedIndex = destinations.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    val dockShape = RoundedCornerShape(30.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .shadow(10.dp, dockShape, clip = false),
            shape = dockShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, DaycapTheme.extended.hairline),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
            ) {
                val slotWidth = maxWidth / destinations.size
                val pillWidth = (slotWidth - 4.dp).coerceAtLeast(0.dp)
                val targetX = slotWidth * selectedIndex + 2.dp
                // One shared pill glides between fixed slots; nothing resizes.
                val pillX by animateDpAsState(
                    targetValue = targetX,
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 540f),
                    label = "dockPillX",
                )
                Box(
                    modifier = Modifier
                        .offset(x = pillX)
                        .width(pillWidth)
                        .height(48.dp)
                        .align(Alignment.CenterStart)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.primary),
                )
                Row(modifier = Modifier.fillMaxSize()) {
                    destinations.forEachIndexed { index, destination ->
                        DockTab(
                            destination = destination,
                            selected = index == selectedIndex,
                            onClick = { onSelect(destination) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DockTab(
    destination: TopLevelDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(220),
        label = "dockTabContent",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
        label = "dockTabPress",
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics {
                role = Role.Tab
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Icon(
                imageVector = destination.icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(destination.labelRes),
                style = DaycapType.SectionTitle.copy(fontSize = 11.5.sp),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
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
            .padding(vertical = Space.md, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        TopLevelDestination.entries.forEach { destination ->
            NavDestinationItem(
                destination = destination,
                selected = currentRoute == destination.route,
                onClick = { onSelect(destination) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun NavDestinationItem(
    destination: TopLevelDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val background by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
        animationSpec = tween(220),
        label = "railBackground",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(220),
        label = "railContent",
    )
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 28.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(background),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = destination.icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.height(Space.xs))
        Text(
            text = stringResource(destination.labelRes).uppercase(),
            style = DaycapType.MonoCaption,
            color = contentColor,
            maxLines = 1,
        )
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
