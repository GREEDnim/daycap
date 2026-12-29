package dev.greednim.daycap.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.greednim.daycap.domain.model.Rule
import dev.greednim.daycap.platform.InstalledApp
import dev.greednim.daycap.ui.AppViewModel
import dev.greednim.daycap.ui.DaycapFormat
import dev.greednim.daycap.ui.components.AppIcon
import dev.greednim.daycap.ui.components.DaycapTopBar
import dev.greednim.daycap.ui.components.StatusPill
import dev.greednim.daycap.ui.components.StatusTone
import dev.greednim.daycap.ui.theme.DaycapTheme
import dev.greednim.daycap.ui.theme.DaycapType
import dev.greednim.daycap.ui.theme.Space

@Composable
fun AppPickerScreen(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onAppSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val apps by viewModel.installedApps.collectAsStateWithLifecycle()
    val appsFailed by viewModel.installedAppsFailed.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) { viewModel.loadInstalledApps() }

    val rulesByPackage = remember(rules) { rules.associateBy { it.packageName } }
    val filtered = remember(apps, query) {
        val list = apps.orEmpty()
        val needle = query.trim()
        if (needle.isEmpty()) {
            list
        } else {
            list.filter {
                it.label.contains(needle, ignoreCase = true) ||
                    it.packageName.contains(needle, ignoreCase = true)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp),
    ) {
        DaycapTopBar(onBack = onBack)
        Text(
            text = "Choose an app",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            text = "Apps Daycap can block. Daycap, Settings, launchers, dialers, and System UI are left out.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.lg))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search apps", style = DaycapType.MonoLabel) },
            singleLine = true,
            leadingIcon = {
                Icon(imageVector = Icons.Filled.Search, contentDescription = null)
            },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            } else {
                null
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(Space.md))

        when {
            apps == null && appsFailed -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Couldn't load apps.",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(Space.xs))
                        Text(
                            text = "Something went wrong while reading installed apps.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(Space.sm))
                        TextButton(onClick = { viewModel.loadInstalledApps(force = true) }) {
                            Text("TRY AGAIN", style = DaycapType.MonoLabel)
                        }
                    }
                }
            }

            apps == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(Space.md))
                        Text(
                            text = "LOADING APPS",
                            style = DaycapType.MonoCaption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            filtered.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (query.isBlank()) {
                            "No apps found."
                        } else {
                            "No apps match “${query.trim()}”."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 20.dp),
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        PickerRow(
                            app = app,
                            rule = rulesByPackage[app.packageName],
                            onClick = { onAppSelected(app.packageName) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(
    app: InstalledApp,
    rule: Rule?,
    onClick: () -> Unit,
) {
    val summary = when {
        rule == null -> null
        !rule.enabled -> "Paused"
        rule.dailyLimitMinutes > 0 -> DaycapFormat.formatLimit(rule.dailyLimitMinutes)
        rule.schedules.any { it.enabled } -> "Quiet hours"
        else -> "Rule set"
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = DaycapTheme.extended.hairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (rule == null) "Set up rule" else "Edit rule",
                    onClick = onClick,
                )
                .padding(vertical = Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(packageName = app.packageName, size = 40.dp)
            Text(
                text = app.label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = Space.md),
            )
            if (summary != null) {
                StatusPill(summary, StatusTone.NEUTRAL)
            }
        }
    }
}
