package dev.greednim.daycap.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import dev.greednim.daycap.R

/**
 * Signal Dot design tokens. Single source of truth for colors lives in
 * `res/values/colors.xml` so Compose screens and the XML overlay/BlockActivity
 * share the same palette.
 */
@Immutable
data class DaycapExtendedColors(
    val dotOn: Color,
    val dotOff: Color,
    val signal: Color,
    val signalSoft: Color,
    val hairline: Color,
    val heroTop: Color,
    val heroBottom: Color,
)

val LocalDaycapColors = staticCompositionLocalOf {
    DaycapExtendedColors(
        dotOn = Color.Unspecified,
        dotOff = Color.Unspecified,
        signal = Color.Unspecified,
        signalSoft = Color.Unspecified,
        hairline = Color.Unspecified,
        heroTop = Color.Unspecified,
        heroBottom = Color.Unspecified,
    )
}

object DaycapTheme {
    val extended: DaycapExtendedColors
        @Composable get() = LocalDaycapColors.current
}

/** Refined rectilinear shapes: 14dp cards, 10dp controls, 6dp small marks. */
val DaycapShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

/** 4dp base spacing scale. */
object Space {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp
}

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
    val dotOff = colorResource(R.color.daycap_dot_off)
    val signalSoft = colorResource(R.color.daycap_signal_soft)
    val heroTop = colorResource(R.color.daycap_hero_top)
    val heroBottom = colorResource(R.color.daycap_hero_bottom)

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
    val darkDotOff = colorResource(R.color.daycap_dark_dot_off)
    val darkSignalSoft = colorResource(R.color.daycap_dark_signal_soft)
    val darkHeroTop = colorResource(R.color.daycap_dark_hero_top)
    val darkHeroBottom = colorResource(R.color.daycap_dark_hero_bottom)

    val extended = if (darkTheme) {
        DaycapExtendedColors(
            dotOn = darkInk,
            dotOff = darkDotOff,
            signal = darkCoral,
            signalSoft = darkSignalSoft,
            hairline = darkOutline,
            heroTop = darkHeroTop,
            heroBottom = darkHeroBottom,
        )
    } else {
        DaycapExtendedColors(
            dotOn = ink,
            dotOff = dotOff,
            signal = coral,
            signalSoft = signalSoft,
            hairline = outline,
            heroTop = heroTop,
            heroBottom = heroBottom,
        )
    }

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = darkAccent,
            onPrimary = darkOnAccent,
            primaryContainer = darkAccentSoft,
            onPrimaryContainer = darkOnAccentSoft,
            secondary = darkInk,
            onSecondary = darkBackground,
            secondaryContainer = darkSurfaceVariant,
            onSecondaryContainer = darkInk,
            tertiary = darkMuted,
            onTertiary = darkBackground,
            tertiaryContainer = darkSurfaceVariant,
            onTertiaryContainer = darkInk,
            background = darkBackground,
            onBackground = darkInk,
            surface = darkSurface,
            onSurface = darkInk,
            surfaceVariant = darkSurfaceVariant,
            onSurfaceVariant = darkMuted,
            surfaceContainerLowest = darkBackground,
            surfaceContainerLow = darkBackground,
            surfaceContainer = darkSurface,
            surfaceContainerHigh = darkSurface,
            surfaceContainerHighest = darkSurfaceVariant,
            outline = darkOutline,
            outlineVariant = darkOutline.copy(alpha = 0.5f),
            error = darkCoral,
            onError = darkBackground,
            errorContainer = darkSignalSoft,
            onErrorContainer = darkCoral,
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentSoft,
            onPrimaryContainer = onAccentSoft,
            secondary = ink,
            onSecondary = background,
            secondaryContainer = surfaceVariant,
            onSecondaryContainer = ink,
            tertiary = muted,
            onTertiary = background,
            tertiaryContainer = surfaceVariant,
            onTertiaryContainer = ink,
            background = background,
            onBackground = ink,
            surface = surface,
            onSurface = ink,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = muted,
            surfaceContainerLowest = background,
            surfaceContainerLow = background,
            surfaceContainer = surface,
            surfaceContainerHigh = surface,
            surfaceContainerHighest = surfaceVariant,
            outline = outline,
            outlineVariant = outline.copy(alpha = 0.6f),
            error = coral,
            onError = Color.White,
            errorContainer = signalSoft,
            onErrorContainer = coral,
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalDaycapColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DaycapTypography,
            shapes = DaycapShapes,
            content = content,
        )
    }
}
