package dev.greednim.daycap.enforcement

import android.content.Context
import dev.greednim.daycap.R
import dev.greednim.daycap.domain.model.BlockDecision
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** Display content shared by the accessibility overlay and strict BlockActivity. */
data class BlockContent(
    val packageName: String,
    val appName: String,
    val label: String,
    val reason: String,
    val usage: String,
    val showPass: Boolean,
)

object BlockContentFactory {
    fun create(
        context: Context,
        decision: BlockDecision,
        strict: Boolean,
        passAvailable: Boolean,
    ): BlockContent {
        val label = context.getString(if (strict) R.string.strict_label else R.string.block_label)
        return when (decision) {
            is BlockDecision.BlockLimit -> BlockContent(
                packageName = decision.packageName,
                appName = decision.appName,
                label = label,
                reason = context.getString(R.string.block_reason_limit, decision.limitMinutes),
                usage = if (!strict && !passAvailable) {
                    context.getString(R.string.block_usage_limit_pass_used)
                } else {
                    context.getString(R.string.block_usage_limit)
                },
                showPass = !strict && passAvailable,
            )

            is BlockDecision.BlockSchedule -> {
                val endTime = decision.endsAtEpochMs?.let { endMs ->
                    val time = Instant.ofEpochMilli(endMs).atZone(ZoneId.systemDefault()).toLocalTime()
                    String.format(Locale.US, "%02d:%02d", time.hour, time.minute)
                }
                BlockContent(
                    packageName = decision.packageName,
                    appName = decision.appName,
                    label = label,
                    reason = context.getString(R.string.block_reason_schedule),
                    usage = if (endTime != null) {
                        context.getString(R.string.block_usage_schedule_until, endTime)
                    } else {
                        context.getString(R.string.block_usage_schedule)
                    },
                    showPass = false,
                )
            }

            BlockDecision.Allow -> error("Allow has no block content")
        }
    }
}
