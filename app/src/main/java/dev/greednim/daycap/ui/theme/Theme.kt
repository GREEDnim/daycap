package dev.greednim.daycap.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import dev.greednim.daycap.R

/**
 * Single source of truth for brand colors lives in `res/values/colors.xml`
 * so Compose screens and the XML overlay/BlockActivity share the same palette.
 */
@Composable
fun DaycapTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = colorResource(R.color.daycap_dark_accent),
            onPrimary = colorResource(R.color.daycap_dark_on_accent),
            background = colorResource(R.color.daycap_dark_background),
            onBackground = colorResource(R.color.daycap_dark_ink),
            surface = colorResource(R.color.daycap_dark_surface),
            onSurface = colorResource(R.color.daycap_dark_ink),
            surfaceVariant = colorResource(R.color.daycap_dark_surface_variant),
            onSurfaceVariant = colorResource(R.color.daycap_dark_muted),
            outline = colorResource(R.color.daycap_dark_outline),
            error = colorResource(R.color.daycap_dark_coral),
            onError = colorResource(R.color.daycap_dark_on_accent),
        )
    } else {
        lightColorScheme(
            primary = colorResource(R.color.daycap_accent),
            onPrimary = colorResource(R.color.daycap_on_accent),
            background = colorResource(R.color.daycap_background),
            onBackground = colorResource(R.color.daycap_ink),
            surface = colorResource(R.color.daycap_surface),
            onSurface = colorResource(R.color.daycap_ink),
            surfaceVariant = colorResource(R.color.daycap_surface_variant),
            onSurfaceVariant = colorResource(R.color.daycap_muted),
            outline = colorResource(R.color.daycap_outline),
            error = colorResource(R.color.daycap_coral),
            onError = Color.White,
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = DaycapTypography,
        content = content,
    )
}
