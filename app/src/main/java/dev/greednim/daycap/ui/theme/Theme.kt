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
    val accent = colorResource(R.color.daycap_accent)
    val onAccent = colorResource(R.color.daycap_on_accent)
    val accentSoft = colorResource(R.color.daycap_accent_soft)
    val onAccentSoft = colorResource(R.color.daycap_on_accent_soft)
    val background = colorResource(R.color.daycap_background)
    val surface = colorResource(R.color.daycap_surface)
    val surfaceVariant = colorResource(R.color.daycap_surface_variant)
    val ink = colorResource(R.color.daycap_ink)
    val muted = colorResource(R.color.daycap_muted)
    val outline = colorResource(R.color.daycap_outline)
    val coral = colorResource(R.color.daycap_coral)

    val darkAccent = colorResource(R.color.daycap_dark_accent)
    val darkOnAccent = colorResource(R.color.daycap_dark_on_accent)
    val darkAccentSoft = colorResource(R.color.daycap_dark_accent_soft)
    val darkOnAccentSoft = colorResource(R.color.daycap_dark_on_accent_soft)
    val darkBackground = colorResource(R.color.daycap_dark_background)
    val darkSurface = colorResource(R.color.daycap_dark_surface)
    val darkSurfaceVariant = colorResource(R.color.daycap_dark_surface_variant)
    val darkInk = colorResource(R.color.daycap_dark_ink)
    val darkMuted = colorResource(R.color.daycap_dark_muted)
    val darkOutline = colorResource(R.color.daycap_dark_outline)
    val darkCoral = colorResource(R.color.daycap_dark_coral)

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = darkAccent,
            onPrimary = darkOnAccent,
            primaryContainer = darkAccentSoft,
            onPrimaryContainer = darkOnAccentSoft,
            secondary = darkAccent,
            onSecondary = darkOnAccent,
            secondaryContainer = darkAccentSoft,
            onSecondaryContainer = darkOnAccentSoft,
            tertiary = darkAccent,
            onTertiary = darkOnAccent,
            tertiaryContainer = darkAccentSoft,
            onTertiaryContainer = darkOnAccentSoft,
            background = darkBackground,
            onBackground = darkInk,
            surface = darkSurface,
            onSurface = darkInk,
            surfaceVariant = darkSurfaceVariant,
            onSurfaceVariant = darkMuted,
            surfaceContainerLowest = darkBackground,
            surfaceContainerLow = darkSurface,
            surfaceContainer = darkSurface,
            surfaceContainerHigh = darkSurface,
            surfaceContainerHighest = darkSurfaceVariant,
            outline = darkOutline,
            error = darkCoral,
            onError = darkOnAccent,
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentSoft,
            onPrimaryContainer = onAccentSoft,
            secondary = accent,
            onSecondary = onAccent,
            secondaryContainer = accentSoft,
            onSecondaryContainer = onAccentSoft,
            tertiary = accent,
            onTertiary = onAccent,
            tertiaryContainer = accentSoft,
            onTertiaryContainer = onAccentSoft,
            background = background,
            onBackground = ink,
            surface = surface,
            onSurface = ink,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = muted,
            surfaceContainerLowest = surface,
            surfaceContainerLow = surface,
            surfaceContainer = surface,
            surfaceContainerHigh = surface,
            surfaceContainerHighest = surfaceVariant,
            outline = outline,
            error = coral,
            onError = Color.White,
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = DaycapTypography,
        content = content,
    )
}
