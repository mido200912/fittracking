package com.kinetic.app.v3.core.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.kinetic.app.R
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.i18n.AppStrings
import com.kinetic.app.v3.core.i18n.LocalStrings
import com.kinetic.app.v3.core.i18n.stringsFor

enum class ThemeMode(val key: String) {
    SYSTEM("SYSTEM"),
    LIGHT("LIGHT"),
    DARK("DARK");

    companion object {
        fun fromKey(raw: String?): ThemeMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class ThemePreset(
    val key: String,
    val accentLight: Color,
    val accentDark: Color,
    val softLight: Color,
    val softDark: Color,
    val secondaryLight: Color,
    val secondaryDark: Color,
) {
    EMBER(
        key = "EMBER",
        accentLight = Color(0xFFEA580C),
        accentDark = Color(0xFFFF6B2B),
        softLight = Color(0xFFFFEDE5),
        softDark = Color(0xFF2E1A11),
        secondaryLight = Color(0xFF0F766E),
        secondaryDark = Color(0xFF2DD4BF),
    ),
    COBALT(
        key = "COBALT",
        accentLight = Color(0xFF2563EB),
        accentDark = Color(0xFF3B82F6),
        softLight = Color(0xFFDBEAFE),
        softDark = Color(0xFF14213D),
        secondaryLight = Color(0xFF0891B2),
        secondaryDark = Color(0xFF22D3EE),
    ),
    EMERALD(
        key = "EMERALD",
        accentLight = Color(0xFF059669),
        accentDark = Color(0xFF10B981),
        softLight = Color(0xFFD1FAE5),
        softDark = Color(0xFF0F2922),
        secondaryLight = Color(0xFF0284C7),
        secondaryDark = Color(0xFF38BDF8),
    ),
    VIOLET(
        key = "VIOLET",
        accentLight = Color(0xFF7C3AED),
        accentDark = Color(0xFF8B5CF6),
        softLight = Color(0xFFEDE9FE),
        softDark = Color(0xFF211738),
        secondaryLight = Color(0xFFDB2777),
        secondaryDark = Color(0xFFF472B6),
    ),
    ROSE(
        key = "ROSE",
        accentLight = Color(0xFFE11D48),
        accentDark = Color(0xFFFB7185),
        softLight = Color(0xFFFFE4E6),
        softDark = Color(0xFF33141D),
        secondaryLight = Color(0xFF7C3AED),
        secondaryDark = Color(0xFFA78BFA),
    ),
    GOLD(
        key = "GOLD",
        accentLight = Color(0xFFD97706),
        accentDark = Color(0xFFF59E0B),
        softLight = Color(0xFFFEF3C7),
        softDark = Color(0xFF2E220D),
        secondaryLight = Color(0xFF059669),
        secondaryDark = Color(0xFF34D399),
    );

    companion object {
        fun fromKey(raw: String?): ThemePreset =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: EMBER
    }
}

@Immutable
data class KineticExtendedColors(
    val isDark: Boolean,
    val canvas: Color,
    val card: Color,
    val cardElevated: Color,
    val hairline: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val protein: Color,
    val carbs: Color,
    val fat: Color,
    val water: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val dialTrack: Color,
)

val LocalKineticColors = staticCompositionLocalOf {
    buildExtendedColors(isDark = false, preset = ThemePreset.EMBER)
}

fun buildExtendedColors(isDark: Boolean, preset: ThemePreset): KineticExtendedColors {
    return if (isDark) {
        KineticExtendedColors(
            isDark = true,
            canvas = Color(0xFF0B0E14),
            card = Color(0xFF131822),
            cardElevated = Color(0xFF1B2230),
            hairline = Color(0xFF242E42),
            ink = Color(0xFFF8FAFC),
            inkSecondary = Color(0xFFCBD5E1),
            inkMuted = Color(0xFF94A3B8),
            accent = preset.accentDark,
            accentSoft = preset.softDark,
            onAccent = if (preset == ThemePreset.GOLD) Color(0xFF14110B) else Color(0xFFFFFFFF),
            protein = Color(0xFF2DD4BF),
            carbs = Color(0xFFFBBF24),
            fat = Color(0xFFF472B6),
            water = Color(0xFF38BDF8),
            success = Color(0xFF22C55E),
            warning = Color(0xFFF59E0B),
            danger = Color(0xFFEF4444),
            dialTrack = Color(0xFF1F2937),
        )
    } else {
        KineticExtendedColors(
            isDark = false,
            canvas = Color(0xFFF7F8FA),
            card = Color(0xFFFFFFFF),
            cardElevated = Color(0xFFF1F5F9),
            hairline = Color(0xFFE5E7EB),
            ink = Color(0xFF0F172A),
            inkSecondary = Color(0xFF334155),
            inkMuted = Color(0xFF64748B),
            accent = preset.accentLight,
            accentSoft = preset.softLight,
            onAccent = Color(0xFFFFFFFF),
            protein = Color(0xFF0D9488),
            carbs = Color(0xFFD97706),
            fat = Color(0xFFDB2777),
            water = Color(0xFF0284C7),
            success = Color(0xFF16A34A),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626),
            dialTrack = Color(0xFFE2E8F0),
        )
    }
}

private val PlusJakartaSans = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold),
    Font(R.font.jakarta_extrabold, FontWeight.ExtraBold),
)

private val CairoFamily = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold),
    Font(R.font.cairo_extrabold, FontWeight.ExtraBold),
)

private fun buildTypography(language: AppLanguage): Typography {
    val family = if (language == AppLanguage.AR) CairoFamily else PlusJakartaSans
    return Typography(
        displayLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 36.sp,
            lineHeight = 42.sp,
            letterSpacing = (-0.5).sp,
            fontFeatureSettings = "tnum",
        ),
        headlineLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 26.sp,
            lineHeight = 32.sp,
            letterSpacing = (-0.3).sp,
            fontFeatureSettings = "tnum",
        ),
        headlineMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            lineHeight = 28.sp,
            fontFeatureSettings = "tnum",
        ),
        titleLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            fontFeatureSettings = "tnum",
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            fontFeatureSettings = "tnum",
        ),
        bodyLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 22.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
        ),
        bodySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontFeatureSettings = "tnum",
        ),
        labelMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontFeatureSettings = "tnum",
        ),
    )
}

private val KineticShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun KineticTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    themePreset: ThemePreset = ThemePreset.EMBER,
    language: AppLanguage = AppLanguage.EN,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val target = buildExtendedColors(isDark = isDark, preset = themePreset)
    val animSpec = tween<Color>(durationMillis = 220)

    val canvas by animateColorAsState(target.canvas, animSpec, label = "canvas")
    val card by animateColorAsState(target.card, animSpec, label = "card")
    val cardElevated by animateColorAsState(target.cardElevated, animSpec, label = "cardElevated")
    val hairline by animateColorAsState(target.hairline, animSpec, label = "hairline")
    val ink by animateColorAsState(target.ink, animSpec, label = "ink")
    val inkSecondary by animateColorAsState(target.inkSecondary, animSpec, label = "inkSecondary")
    val inkMuted by animateColorAsState(target.inkMuted, animSpec, label = "inkMuted")
    val accent by animateColorAsState(target.accent, animSpec, label = "accent")
    val accentSoft by animateColorAsState(target.accentSoft, animSpec, label = "accentSoft")

    val animatedExtended = target.copy(
        canvas = canvas,
        card = card,
        cardElevated = cardElevated,
        hairline = hairline,
        ink = ink,
        inkSecondary = inkSecondary,
        inkMuted = inkMuted,
        accent = accent,
        accentSoft = accentSoft,
    )

    val colorScheme: ColorScheme = if (isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = target.onAccent,
            primaryContainer = accentSoft,
            onPrimaryContainer = accent,
            secondary = themePreset.secondaryDark,
            onSecondary = Color(0xFF061614),
            background = canvas,
            onBackground = ink,
            surface = card,
            onSurface = ink,
            surfaceVariant = cardElevated,
            onSurfaceVariant = inkMuted,
            outline = hairline,
            error = target.danger,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = target.onAccent,
            primaryContainer = accentSoft,
            onPrimaryContainer = accent,
            secondary = themePreset.secondaryLight,
            onSecondary = Color.White,
            background = canvas,
            onBackground = ink,
            surface = card,
            onSurface = ink,
            surfaceVariant = cardElevated,
            onSurfaceVariant = inkMuted,
            outline = hairline,
            error = target.danger,
            onError = Color.White,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    val layoutDirection = if (language == AppLanguage.AR) LayoutDirection.Rtl else LayoutDirection.Ltr
    val strings: AppStrings = stringsFor(language)

    CompositionLocalProvider(
        LocalKineticColors provides animatedExtended,
        LocalStrings provides strings,
        LocalLayoutDirection provides layoutDirection,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildTypography(language),
            shapes = KineticShapes,
            content = content,
        )
    }
}

object KineticTokens {
    val colors: KineticExtendedColors
        @Composable get() = LocalKineticColors.current

    val strings: AppStrings
        @Composable get() = LocalStrings.current
}
