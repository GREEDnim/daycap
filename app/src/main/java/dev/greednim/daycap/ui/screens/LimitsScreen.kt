package dev.greednim.daycap.ui.screens

import dev.greednim.daycap.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

    LazyColumn(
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
            ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    ) {
        item(key = "header") {
            DaycapHeader(status = protection)
            Spacer(Modifier.height(Space.md))
            Text(
                text = stringResource(R.string.limits),
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(Space.xs))
            Text(
                text = stringResource(R.string.daily_limits_and_quiet_hours_for),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Space.lg))
        }

        if (!rulesLoaded) {
            item(key = "loading") {
                Text(
                    text = stringResource(R.string.loading_limits),
                    style = DaycapType.MonoCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (sortedRules.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.no_app_limits_yet),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(Space.xs))
                Text(
                    text = stringResource(R.string.pick_an_app_and_set_a) +
                        stringResource(R.string.daycap_blocks_it_as_soon_as),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Space.md))
                DaycapPrimaryButton(text = stringResource(R.string.choose_an_app), onClick = onAddApp)
            }
        } else {
            items(
                items = sortedRules,
                key = { it.packageName },
                contentType = { "rule" },
            ) { rule ->
                RuleCard(
                    rule = rule,
                    usageMs = usageMap[rule.packageName] ?: 0L,
                    pass = passesToday.firstOrNull { it.packageName == rule.packageName },
                    onClick = { onOpenRule(rule.packageName) },
                    modifier = Modifier
                        .padding(bottom = Space.sm)
                        .animateItem(),
                )
            }
            item(key = "add") {
                Spacer(Modifier.height(Space.xs))
                DaycapPrimaryButton(text = stringResource(R.string.add_app), onClick = onAddApp)
                Spacer(Modifier.height(Space.md))
                Text(
                    text = stringResource(R.string.paused_rules_stay_here_until_you),
                    style = DaycapType.MonoCaption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item(key = "footer") {
            Spacer(Modifier.height(Space.xl))
        }
    }
}
