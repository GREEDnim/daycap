package dev.greednim.daycap.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Thin-stroke geometric icons drawn to match the Signal Dot language
 * (dots, rules, bars, sliders) instead of the filled Material defaults.
 */
object DaycapIcons {
    private val ink = SolidColor(Color.Black)

    val Today: ImageVector by lazy {
        ImageVector.Builder(
            name = "DaycapToday",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = ink) {
                dot(7.2f, 7.2f, 2.7f)
                dot(16.8f, 7.2f, 2.7f)
                dot(7.2f, 16.8f, 2.7f)
                dot(16.8f, 16.8f, 2.7f)
            }
        }.build()
    }

    val Limits: ImageVector by lazy {
        ImageVector.Builder(
            name = "DaycapLimits",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(stroke = ink, strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 7f)
                lineTo(20f, 7f)
                moveTo(4f, 12f)
                lineTo(14f, 12f)
                moveTo(4f, 17f)
                lineTo(17f, 17f)
            }
        }.build()
    }

    val Insights: ImageVector by lazy {
        ImageVector.Builder(
            name = "DaycapInsights",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(stroke = ink, strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(7f, 19f)
                lineTo(7f, 11f)
                moveTo(12f, 19f)
                lineTo(12f, 5f)
                moveTo(17f, 19f)
                lineTo(17f, 14f)
            }
        }.build()
    }

    val Settings: ImageVector by lazy {
        ImageVector.Builder(
            name = "DaycapSettings",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(stroke = ink, strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 7f)
                lineTo(20f, 7f)
                moveTo(4f, 17f)
                lineTo(20f, 17f)
            }
            path(fill = ink) {
                dot(9f, 7f, 2.5f)
                dot(15f, 17f, 2.5f)
            }
        }.build()
    }

    private fun PathBuilder.dot(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcToRelative(r, r, 0f, true, true, -2f * r, 0f)
        arcToRelative(r, r, 0f, true, true, 2f * r, 0f)
        close()
    }
}
