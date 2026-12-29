package dev.greednim.daycap.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.greednim.daycap.R
import dev.greednim.daycap.ui.theme.IbmPlexMono
import kotlinx.coroutines.delay

/**
 * Cold-start brand reveal: the 24-cell day matrix builds the Matrix Lock and
 * its keyhole ignites red, then the DAYCAP wordmark settles. Sits above the
 * app while it loads and fades away; Reduce Motion skips straight to the
 * final frame.
 */
@Composable
fun SplashReveal(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val background = colorResource(R.color.daycap_dark_background)
    val ink = colorResource(R.color.daycap_dark_ink)
    val signal = colorResource(R.color.daycap_dark_coral)
    val context = LocalContext.current
    val reducedMotion = remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val overlayAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        if (!reducedMotion) {
            progress.animateTo(1f, tween(durationMillis = 780, easing = LinearEasing))
        }
        delay(if (reducedMotion) 140 else 90)
        overlayAlpha.animateTo(0f, tween(durationMillis = 180))
        onFinished()
    }

    val p = progress.value
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(background)
            .semantics { contentDescription = "Daycap" },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(modifier = Modifier.size(176.dp)) {
                val unit = size.minDimension / 108f
                scale(unit, unit, pivot = Offset.Zero) {
                    // Shackle
                    val shackleAlpha = interval(p, 0f, 0.16f)
                    val shackle = Path().apply {
                        moveTo(36.36f, 55.20f)
                        lineTo(36.36f, 48.80f)
                        arcTo(Rect(36.36f, 31.16f, 71.64f, 66.44f), 180f, 180f, false)
                        lineTo(71.64f, 55.20f)
                    }
                    drawPath(
                        path = shackle,
                        color = ink,
                        alpha = shackleAlpha,
                        style = Stroke(width = 6.08f, cap = StrokeCap.Butt, join = StrokeJoin.Miter),
                    )

                    // 6 × 4 = 24 body cells, filled row by row.
                    val cell = 5.28f
                    val step = 6.64f
                    val keyholeAlpha = interval(p, 0.54f, 0.74f)
                    for (row in 0 until 4) {
                        for (col in 0 until 6) {
                            val isKeyhole = col in 2..3 && row in 1..2
                            val index = row * 6 + col
                            val cellAlpha = if (isKeyhole) {
                                keyholeAlpha
                            } else {
                                val start = 0.08f + index * 0.018f
                                interval(p, start, start + 0.12f)
                            }
                            if (cellAlpha <= 0f) continue
                            drawRoundRect(
                                color = if (isKeyhole) signal else ink,
                                topLeft = Offset(34.76f + col * step, 54.4f + row * step),
                                size = Size(cell, cell),
                                cornerRadius = CornerRadius(1.2f, 1.2f),
                                alpha = cellAlpha,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(26.dp))
            Text(
                text = "DAYCAP",
                modifier = Modifier
                    .padding(start = 8.dp)
                    .graphicsLayer { alpha = interval(p, 0.68f, 0.88f) },
                color = ink,
                fontFamily = IbmPlexMono,
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp,
                letterSpacing = 8.sp,
            )
        }
    }
}

private fun interval(value: Float, start: Float, end: Float): Float {
    if (end <= start) return if (value >= end) 1f else 0f
    return ((value - start) / (end - start)).coerceIn(0f, 1f)
}
