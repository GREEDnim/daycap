package dev.greednim.daycap.domain

/**
 * Display-side filter for tracked usage. Raw usage is still persisted and
 * enforced for every package; system surfaces that Daycap cannot block
 * (launcher, System UI, Settings, dialer, installers, Daycap itself) are
 * left out of user-facing totals and breakdowns.
 */
object UsageFilter {
    fun visibleUsage(
        usageByPackage: Map<String, Long>,
        excludedPackages: Set<String>,
    ): Map<String, Long> = usageByPackage.filter { (packageName, usageMs) ->
        usageMs > 0L && packageName !in excludedPackages
    }
}
