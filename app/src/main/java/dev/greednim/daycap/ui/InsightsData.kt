package dev.greednim.daycap.ui

import dev.greednim.daycap.domain.model.DailyLimitSnapshot
import dev.greednim.daycap.domain.model.Rule
import java.time.LocalDate

/** History snapshot backing Today's streak and the Insights screens. */
data class InsightsData(
    val today: LocalDate,
    val usageByDay: Map<LocalDate, Map<String, Long>>,
    val snapshots: List<DailyLimitSnapshot>,
    val rules: List<Rule>,
    val appLabels: Map<String, String>,
    val usageAccessGranted: Boolean,
    val refreshedAtMs: Long,
)
