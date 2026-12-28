package dev.greednim.daycap.enforcement

import android.content.Context
import dev.greednim.daycap.R
import dev.greednim.daycap.domain.model.BlockDecision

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
                usage = context.getString(
                    R.string.block_usage_limit,
                    (decision.usageMs / 60_000L).toInt(),
                    decision.limitMinutes,
                ),
                showPass = !strict && passAvailable,
            )

            is BlockDecision.BlockSchedule -> BlockContent(
                packageName = decision.packageName,
                appName = decision.appName,
                label = label,
                reason = context.getString(R.string.block_reason_schedule),
                usage = context.getString(R.string.block_usage_schedule),
                showPass = false,
            )

            BlockDecision.Allow -> error("Allow has no block content")
        }
    }
}
