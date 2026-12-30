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

    val Key: ImageVector by lazy {
        strokeIcon("DaycapKey") {
            dot(8f, 12f, 3.2f)
            moveTo(11.2f, 12f)
            lineTo(20f, 12f)
            moveTo(17f, 12f)
            lineTo(17f, 15f)
            moveTo(14f, 12f)
            lineTo(14f, 14f)
        }
    }

    val Display: ImageVector by lazy {
        strokeIcon("DaycapDisplay") {
            moveTo(5f, 5f)
            lineTo(15f, 5f)
            lineTo(15f, 15f)
            lineTo(5f, 15f)
            close()
            moveTo(9f, 19f)
            lineTo(19f, 19f)
            lineTo(19f, 9f)
        }
    }

    val Bell: ImageVector by lazy {
        strokeIcon("DaycapBell") {
            moveTo(6f, 16f)
            lineTo(6f, 11f)
            arcToRelative(6f, 6f, 0f, false, true, 12f, 0f)
            lineTo(18f, 16f)
            lineTo(19.5f, 18f)
            lineTo(4.5f, 18f)
            close()
            moveTo(10f, 21f)
            lineTo(14f, 21f)
        }
    }

    val Bolt: ImageVector by lazy {
        strokeIcon("DaycapBolt") {
            moveTo(13f, 3f)
            lineTo(5f, 13f)
            lineTo(11f, 13f)
            lineTo(10f, 21f)
            lineTo(18f, 11f)
            lineTo(12f, 11f)
            close()
        }
    }

    val Lock: ImageVector by lazy {
        strokeIcon("DaycapLock") {
            moveTo(5f, 10f)
            lineTo(19f, 10f)
            lineTo(19f, 20f)
            lineTo(5f, 20f)
            close()
            moveTo(8f, 10f)
            lineTo(8f, 7f)
            arcToRelative(4f, 4f, 0f, false, true, 8f, 0f)
            lineTo(16f, 10f)
        }
    }

    val Pulse: ImageVector by lazy {
        strokeIcon("DaycapPulse") {
            moveTo(3f, 12f)
            lineTo(7f, 12f)
            lineTo(9.5f, 6f)
            lineTo(13.5f, 18f)
            lineTo(16f, 12f)
            lineTo(21f, 12f)
        }
    }

    val Auto: ImageVector by lazy {
        ImageVector.Builder("DaycapAuto", 24.dp, 24.dp, 24f, 24f).apply {
            path(stroke = ink, strokeLineWidth = 1.7f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                dot(12f, 12f, 7.5f)
            }
            path(fill = ink) {
                moveTo(12f, 4.5f)
                arcToRelative(7.5f, 7.5f, 0f, false, true, 0f, 15f)
                close()
            }
        }.build()
    }

    val Sun: ImageVector by lazy {
        strokeIcon("DaycapSun") {
            dot(12f, 12f, 3.6f)
            moveTo(12f, 3f); lineTo(12f, 5.2f)
            moveTo(12f, 18.8f); lineTo(12f, 21f)
            moveTo(3f, 12f); lineTo(5.2f, 12f)
            moveTo(18.8f, 12f); lineTo(21f, 12f)
            moveTo(5.6f, 5.6f); lineTo(7.2f, 7.2f)
            moveTo(16.8f, 16.8f); lineTo(18.4f, 18.4f)
            moveTo(18.4f, 5.6f); lineTo(16.8f, 7.2f)
            moveTo(7.2f, 16.8f); lineTo(5.6f, 18.4f)
        }
    }

    val Moon: ImageVector by lazy {
        strokeIcon("DaycapMoon") {
            moveTo(20f, 14.5f)
            arcToRelative(8.5f, 8.5f, 0f, false, true, -10.5f, -10.5f)
            arcToRelative(8.5f, 8.5f, 0f, true, false, 10.5f, 10.5f)
            close()
        }
    }

    private fun strokeIcon(
        name: String,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            stroke = ink,
            strokeLineWidth = 1.7f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }.build()

    private fun PathBuilder.dot(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcToRelative(r, r, 0f, true, true, -2f * r, 0f)
        arcToRelative(r, r, 0f, true, true, 2f * r, 0f)
        close()
    }
}
