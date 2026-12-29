package dev.greednim.daycap.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.components.DaycapHeader
import dev.greednim.daycap.ui.components.DaycapPrimaryButton
import dev.greednim.daycap.ui.components.RuleCard
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space

@Composable
fun LimitsScreen(
    viewModel: AppViewModel,
    onAddApp: () -> Unit,
    onOpenRule: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val rulesLoaded by viewModel.rulesLoaded.collectAsStateWithLifecycle()
    val usage by viewModel.todayUsage.collectAsStateWithLifecycle()
    val passesToday by viewModel.todayPasses.collectAsStateWithLifecycle()
    val protection by viewModel.protection.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.refreshToday() }

    val usageMap = usage?.usageByPackage.orEmpty()
    val sortedRules = remember(rules) {
        rules.sortedWith(
            compareByDescending<Rule> { it.enabled }
                .thenBy { it.appName.lowercase() },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .then(
                if (LocalConfiguration.current.screenWidthDp >= 600) {
                    Modifier.navigationBarsPadding()
                } else {
                    Modifier
                },
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        DaycapHeader(status = protection)
        Spacer(Modifier.height(Space.xl))
        Text(
            text = "Limits",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Daily limits and quiet hours for each app. Tap a rule to edit it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(Space.xl))

        if (!rulesLoaded) {
            Text(
                text = "Loading limits…",
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (sortedRules.isEmpty()) {
            Text(
                text = "No app limits yet",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(Space.xs))
            Text(
                text = "Pick an app and set a daily limit, quiet hours, or both. " +
                    "Daycap blocks it as soon as a limit is reached.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.lg))
            DaycapPrimaryButton(text = "Choose an app", onClick = onAddApp)
        } else {
            sortedRules.forEach { rule ->
                RuleCard(
                    rule = rule,
                    usageMs = usageMap[rule.packageName] ?: 0L,
                    pass = passesToday.firstOrNull { it.packageName == rule.packageName },
                    onClick = { onOpenRule(rule.packageName) },
                )
            }
            Spacer(Modifier.height(Space.lg))
            DaycapPrimaryButton(text = "Add app", onClick = onAddApp)
            Spacer(Modifier.height(Space.md))
            Text(
                text = "Paused rules stay here until you turn them back on or delete them.",
                style = DaycapType.MonoCaption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(Space.xl))
    }
}
