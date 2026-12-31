package com.streamline.cinema.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.ui.platform.LocalContext
import android.os.Build
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Colour tokens. Contrast is measured against [Ink] (the app background) with
 * the WCAG 2.1 relative-luminance formula; every text token clears its floor.
 *
 *  TextPrimary   18.2:1  body copy
 *  TextSecondary 13.7:1  supporting copy
 *  TextMuted      7.3:1  metadata, captions
 *  TextFaint      3.7:1  secondary-only: timestamps, hints, disabled context
 *  Focus ring    15.4:1  warm ring drawn by FocusTokens
 *
 * TextFaint is the one token that must never carry the only copy of a label or
 * an action. It exists for context beside a brighter sibling.
 */
/**
 * Shared type scale — nine steps, one voice. Every screen pulls its hierarchy
 * from here so the wordmark, hero, rails, settings rows and player OSD cannot
 * drift apart per component:
 *
 *  1 46 HeroTitle       display / full-bleed hero
 *  2 34 DetailTitle     detail hero
 *  3 26 PageTitle       page heading
 *  4 19 SectionTitle    rail and section heading
 *  5 14 CardTitle       card and control label
 *  6 13 Body            reading copy
 *  7 12 BodySmall       dense secondary copy
 *  8 11 Pill / Kicker   pills, ratings, uppercase kickers
 *  9 10 Overline        uppercase field/section labels
 *
 * The wordmark lockup is a logotype, not a tenth scale step.
 */
object CinemaType {
    val Wordmark = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 2.4.sp
    )
    val WordmarkSub = TextStyle(
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 4.sp
    )
    val Kicker = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 2.2.sp
    )
    val HeroTitle = TextStyle(
        fontSize = 46.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.6).sp,
        lineHeight = 48.sp
    )
    val HeroSynopsis = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 21.sp,
        letterSpacing = 0.1.sp
    )
    val SectionTitle = TextStyle(
        fontSize = 19.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.3.sp
    )
    val SectionSubtitle = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.2.sp
    )
    val CardTitle = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp
    )
    val Meta = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.6.sp
    )
    val Caption = TextStyle(
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp
    )

    /** One page heading for every tab, so no screen drifts a few points off. */
    val PageTitle = TextStyle(
        fontSize = 26.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.2.sp,
        lineHeight = 31.sp
    )

    /** Detail and preview hero title. Two lines max, ellipsised. */
    val DetailTitle = TextStyle(
        fontSize = 34.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.3).sp,
        lineHeight = 38.sp
    )

    val Body = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 19.sp,
        letterSpacing = 0.1.sp
    )

    val BodySmall = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 17.sp,
        letterSpacing = 0.1.sp
    )

    /** Uppercase field/section label, shared by Settings, forms and rails. */
    val Overline = TextStyle(
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.4.sp
    )

    /**
     * Every compact pill (info, rating, status) uses this voice. The tight
     * line height is deliberate: an unspecified one inherits bodyLarge's 24 sp
     * box, which inflates a capsule until it reads as a circle.
     */
    val Pill = TextStyle(
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
        lineHeight = 14.sp
    )

    val Button = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.5.sp
    )

    val ButtonCompact = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.5.sp
    )
}

/** Spacing, radii, strokes and component sizes, in one place. */
object CinemaTokens {
    val SpaceXs = 4.dp
    val SpaceSm = 8.dp
    val SpaceMd = 12.dp
    val SpaceLg = 16.dp
    val SpaceXl = 24.dp
    val SpaceXxl = 32.dp
    val Gutter = 48.dp

    val RadiusCard = 14.dp
    val RadiusControl = 12.dp
    val RadiusRow = 10.dp
    val RadiusPill = 999.dp

    val StrokeHairline = 1.dp
    val StrokeRing = 2.dp

    val SizeButton = 46.dp
    val SizeButtonCompact = 36.dp
    val SizeIcon = 44.dp
    val SizeIconLarge = 52.dp
    val SizeTransport = 66.dp
    val SizeTab = 40.dp
    val SizeRow = 48.dp
}

object CinemaDimens {
    /** Height of the floating top bar; screen content starts below it. */
    val TopBarHeight = 58.dp
    /** Scrim fade under the top bar, so scrolled content dissolves into the bar. */
    val TopBarScrim = 34.dp
    /** Corner language: one radius for media, one for controls, one for rows, one for pills. */
    val CardRadius = CinemaTokens.RadiusCard
    val ControlRadius = CinemaTokens.RadiusControl
    val RowRadius = CinemaTokens.RadiusRow
    val PillRadius = CinemaTokens.RadiusPill
    val ScreenGutter = 48.dp
}

/**
 * Material 3 role mapping for the Cinema palette (step 1 of the migration).
 * Screens still use Cinema.* directly; this mapping is the single source of
 * truth for the scheme and is consumed once screens move to MaterialTheme.
 *
 *  primary / onPrimary            Color(0xFFF4B942) / Color(0xFF07080D)
 *  primaryContainer               Color(0xFFB98B2C)
 *  onPrimaryContainer             Color(0xFFF2F4F8)
 *  secondary / onSecondary        Color(0xFFE94560) / white
 *  secondaryContainer             Color(0xFF222736)
 *  onSecondaryContainer           Color(0xFFF2F4F8)
 *  tertiary / onTertiary          Color(0xFF01B4E4) / Color(0xFF07080D)
 *  tertiaryContainer              Color(0xFF181C27)
 *  onTertiaryContainer            Color(0xFFF2F4F8)
 *  background / onBackground      Color(0xFF07080D) / Color(0xFFF2F4F8)
 *  surface / onSurface            Color(0xFF11141C) / Color(0xFFF2F4F8)
 *  surfaceVariant / onSurfaceVariant  Color(0xFF181C27) / Color(0xFFCFD6E4)
 *  surfaceContainer*              Color(0xFF07080D)..Color(0xFF222736) (by elevation)
 *  outline / outlineVariant       Color(0xFF2A3040) / Color(0xFF222736)
 *  error / onError                Color(0xFFE5484D) / white
 *  errorContainer / onErrorContainer  Color(0xFF181C27) / Color(0xFFF2F4F8)
 *  inverse*                       Color(0xFFF2F4F8) / Color(0xFF07080D) / Color(0xFFB98B2C)
 *  scrim                          Color(0xFF07080D)
 */
@Composable
fun CinemaTheme(accentColor: String = "", content: @Composable () -> Unit) {
    val context = LocalContext.current
    val userAccent = runCatching { android.graphics.Color.parseColor(accentColor) }.getOrNull()
    val colorScheme = if (userAccent != null) {
        darkColorScheme(
            primary = Color(userAccent),
            onPrimary = Color(0xFF07080D),
            primaryContainer = Color(
                red = Color(userAccent).red * 0.7f,
                green = Color(userAccent).green * 0.7f,
                blue = Color(userAccent).blue * 0.7f
            ),
            onPrimaryContainer = Color(0xFFF2F4F8),
            secondary = Color(0xFFE94560),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFF222736),
            onSecondaryContainer = Color(0xFFF2F4F8),
            tertiary = Color(0xFF01B4E4),
            onTertiary = Color(0xFF07080D),
            tertiaryContainer = Color(0xFF181C27),
            onTertiaryContainer = Color(0xFFF2F4F8),
            background = Color(0xFF07080D),
            onBackground = Color(0xFFF2F4F8),
            surface = Color(0xFF11141C),
            onSurface = Color(0xFFF2F4F8),
            surfaceVariant = Color(0xFF181C27),
            onSurfaceVariant = Color(0xFFCFD6E4),
            surfaceTint = Color(userAccent),
            surfaceBright = Color(0xFF222736),
            surfaceContainerLowest = Color(0xFF07080D),
            surfaceContainerLow = Color(0xFF0C0E15),
            surfaceContainer = Color(0xFF11141C),
            surfaceContainerHigh = Color(0xFF181C27),
            surfaceContainerHighest = Color(0xFF222736),
            surfaceDim = Color(0xFF07080D),
            outline = Color(0xFF2A3040),
            outlineVariant = Color(0xFF222736),
            error = Color(0xFFE5484D),
            onError = Color.White,
            errorContainer = Color(0xFF181C27),
            onErrorContainer = Color(0xFFF2F4F8),
            inverseSurface = Color(0xFFF2F4F8),
            inverseOnSurface = Color(0xFF07080D),
            inversePrimary = Color(
                red = Color(userAccent).red * 0.7f,
                green = Color(userAccent).green * 0.7f,
                blue = Color(userAccent).blue * 0.7f
            ),
            scrim = Color(0xFF07080D)
        )
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else {
        darkColorScheme(
            primary = Color(0xFFF4B942),
            onPrimary = Color(0xFF07080D),
            primaryContainer = Color(0xFFB98B2C),
            onPrimaryContainer = Color(0xFFF2F4F8),
            secondary = Color(0xFFE94560),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFF222736),
            onSecondaryContainer = Color(0xFFF2F4F8),
            tertiary = Color(0xFF01B4E4),
            onTertiary = Color(0xFF07080D),
            tertiaryContainer = Color(0xFF181C27),
            onTertiaryContainer = Color(0xFFF2F4F8),
            background = Color(0xFF07080D),
            onBackground = Color(0xFFF2F4F8),
            surface = Color(0xFF11141C),
            onSurface = Color(0xFFF2F4F8),
            surfaceVariant = Color(0xFF181C27),
            onSurfaceVariant = Color(0xFFCFD6E4),
            surfaceTint = Color(0xFFF4B942),
            surfaceBright = Color(0xFF222736),
            surfaceContainerLowest = Color(0xFF07080D),
            surfaceContainerLow = Color(0xFF0C0E15),
            surfaceContainer = Color(0xFF11141C),
            surfaceContainerHigh = Color(0xFF181C27),
            surfaceContainerHighest = Color(0xFF222736),
            surfaceDim = Color(0xFF07080D),
            outline = Color(0xFF2A3040),
            outlineVariant = Color(0xFF222736),
            error = Color(0xFFE5484D),
            onError = Color.White,
            errorContainer = Color(0xFF181C27),
            onErrorContainer = Color(0xFFF2F4F8),
            inverseSurface = Color(0xFFF2F4F8),
            inverseOnSurface = Color(0xFF07080D),
            inversePrimary = Color(0xFFB98B2C),
            scrim = Color(0xFF07080D)
        )
    }
    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
