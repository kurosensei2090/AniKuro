package com.anikuro.app.ui.theme

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.anikuro.app.data.model.AppThemeMode
import com.anikuro.app.data.model.AppThemeStyle

private fun buildDarkScheme(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    background: Color = Color(0xFF141318),
    surface: Color = Color(0xFF1A1920),
    surfaceContainerLow: Color = Color(0xFF1E1D25),
    surfaceContainer: Color = Color(0xFF25242E),
    surfaceContainerHigh: Color = Color(0xFF2E2D38),
    onPrimary: Color = Color(0xFF111111)
): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = onPrimary,
    primaryContainer = primary.copy(alpha = 0.24f),
    onPrimaryContainer = primary,
    secondary = secondary,
    onSecondary = onPrimary,
    secondaryContainer = secondary.copy(alpha = 0.24f),
    onSecondaryContainer = secondary,
    tertiary = tertiary,
    background = background,
    onBackground = Color(0xFFECEAEF),
    surface = surface,
    onSurface = Color(0xFFECEAEF),
    surfaceVariant = surfaceContainer,
    onSurfaceVariant = Color(0xFFABA9B4),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = surfaceContainerLow,
    surfaceContainer = surfaceContainer,
    surfaceContainerHigh = surfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF383744),
    outline = Color(0xFF525060),
    outlineVariant = Color(0xFF2D2C36)
)

private fun buildLightScheme(
    primary: Color,
    secondary: Color,
    tertiary: Color,
    background: Color = Color(0xFFFDFBFF),
    surface: Color = Color(0xFFFFFFFF),
    surfaceContainerLow: Color = Color(0xFFF4F3FA),
    surfaceContainer: Color = Color(0xFFECEBF5),
    surfaceContainerHigh: Color = Color(0xFFE2E1EE)
): ColorScheme = lightColorScheme(
    primary = primary,
    onPrimary = Color.White,
    primaryContainer = primary.copy(alpha = 0.16f),
    onPrimaryContainer = primary,
    secondary = secondary,
    onSecondary = Color.White,
    secondaryContainer = secondary.copy(alpha = 0.16f),
    onSecondaryContainer = secondary,
    tertiary = tertiary,
    background = background,
    onBackground = Color(0xFF1A1A22),
    surface = surface,
    onSurface = Color(0xFF1A1A22),
    surfaceVariant = surfaceContainer,
    onSurfaceVariant = Color(0xFF5A5968),
    surfaceContainerLow = surfaceContainerLow,
    surfaceContainer = surfaceContainer,
    surfaceContainerHigh = surfaceContainerHigh,
    outline = Color(0xFF9E9DAE),
    outlineVariant = Color(0xFFE0DFEC)
)

fun resolveColorScheme(
    style: AppThemeStyle,
    isDark: Boolean,
    pureBlack: Boolean,
    context: Context
): ColorScheme {
    val base = when (style) {
        AppThemeStyle.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (isDark) buildDarkScheme(Color(0xFFC0C1FF), Color(0xFFEFB8C8), Color(0xFF93C5FD))
                else buildLightScheme(Color(0xFF565992), Color(0xFF8C4A60), Color(0xFF2563EB))
            }
        }
        AppThemeStyle.DEFAULT -> if (isDark) {
            buildDarkScheme(Color(0xFF9ECAFF), Color(0xFF7DD87D), Color(0xFF7DD3FC))
        } else {
            buildLightScheme(Color(0xFF2563EB), Color(0xFF16A34A), Color(0xFF0284C7))
        }
        AppThemeStyle.CLOUDFLARE -> if (isDark) {
            buildDarkScheme(Color(0xFFF38020), Color(0xFFFB923C), Color(0xFFFDBA74), background = Color(0xFF151517))
        } else {
            buildLightScheme(Color(0xFFD96B0F), Color(0xFFEA580C), Color(0xFFF97316))
        }
        AppThemeStyle.COTTON_CANDY -> if (isDark) {
            buildDarkScheme(Color(0xFFF9A8D4), Color(0xFF7DD3FC), Color(0xFFFBCFE8), background = Color(0xFF1A1519))
        } else {
            buildLightScheme(Color(0xFFDB2777), Color(0xFF0284C7), Color(0xFFF472B6))
        }
        AppThemeStyle.DOOM -> if (isDark) {
            buildDarkScheme(Color(0xFFFF1E1E), Color(0xFFA1A1AA), Color(0xFFEF4444), background = Color(0xFF141414), onPrimary = Color.White)
        } else {
            buildLightScheme(Color(0xFFDC2626), Color(0xFF52525B), Color(0xFFB91C1C))
        }
        AppThemeStyle.GREEN_APPLE -> if (isDark) {
            buildDarkScheme(Color(0xFF6EE787), Color(0xFFFCA5A5), Color(0xFF4ADE80), background = Color(0xFF101912), surfaceContainerLow = Color(0xFF172219), surfaceContainer = Color(0xFF1E2B21))
        } else {
            buildLightScheme(Color(0xFF16A34A), Color(0xFFEF4444), Color(0xFF22C55E), background = Color(0xFFF5FBF6))
        }
        AppThemeStyle.LAVENDER -> if (isDark) {
            buildDarkScheme(Color(0xFFA78BFA), Color(0xFFC4B5FD), Color(0xFFE879F9), background = Color(0xFF100E24), surfaceContainerLow = Color(0xFF171432), surfaceContainer = Color(0xFF211E42))
        } else {
            buildLightScheme(Color(0xFF7C3AED), Color(0xFF8B5CF6), Color(0xFFC026D3), background = Color(0xFFF9F7FF))
        }
        AppThemeStyle.MATRIX -> if (isDark) {
            buildDarkScheme(Color(0xFF00FF41), Color(0xFFE5E7EB), Color(0xFF22C55E), background = Color(0xFF0E110E))
        } else {
            buildLightScheme(Color(0xFF15803D), Color(0xFF374151), Color(0xFF16A34A))
        }
        AppThemeStyle.MIDNIGHT_DUSK -> if (isDark) {
            buildDarkScheme(Color(0xFFF43F5E), Color(0xFF65A30D), Color(0xFFFB7185), background = Color(0xFF161318), surfaceContainerLow = Color(0xFF1F1921), onPrimary = Color.White)
        } else {
            buildLightScheme(Color(0xFFE11D48), Color(0xFF4D7C0F), Color(0xFFF43F5E))
        }
        AppThemeStyle.MOCHA -> if (isDark) {
            buildDarkScheme(Color(0xFFFACC15), Color(0xFF86EFAC), Color(0xFFFDE047), background = Color(0xFF181611), surfaceContainerLow = Color(0xFF211E17))
        } else {
            buildLightScheme(Color(0xFFCA8A04), Color(0xFF16A34A), Color(0xFFEAB308), background = Color(0xFFFEFDF7))
        }
        AppThemeStyle.SAPPHIRE -> if (isDark) {
            buildDarkScheme(Color(0xFF0EA5E9), Color(0xFF1E293B), Color(0xFF38BDF8), background = Color(0xFF13151A), onPrimary = Color.White)
        } else {
            buildLightScheme(Color(0xFF0284C7), Color(0xFF334155), Color(0xFF0EA5E9))
        }
        AppThemeStyle.NORD -> if (isDark) {
            buildDarkScheme(Color(0xFF88C0D0), Color(0xFF5E81AC), Color(0xFF81A1C1), background = Color(0xFF2E3440), surface = Color(0xFF3B4252), surfaceContainerLow = Color(0xFF353B49), surfaceContainer = Color(0xFF434C5E), surfaceContainerHigh = Color(0xFF4C566A))
        } else {
            buildLightScheme(Color(0xFF5E81AC), Color(0xFF81A1C1), Color(0xFF88C0D0), background = Color(0xFFECEFF4), surfaceContainerLow = Color(0xFFE5E9F0))
        }
        AppThemeStyle.STRAWBERRY_DAIQUIRI -> if (isDark) {
            buildDarkScheme(Color(0xFFFF8A9B), Color(0xFFFDE68A), Color(0xFFFB7185), background = Color(0xFF1D1314), surfaceContainerLow = Color(0xFF271A1C), surfaceContainer = Color(0xFF342326))
        } else {
            buildLightScheme(Color(0xFFE11D48), Color(0xFFD97706), Color(0xFFF43F5E), background = Color(0xFFFFF5F6))
        }
        AppThemeStyle.TAKO -> if (isDark) {
            buildDarkScheme(Color(0xFFF5B060), Color(0xFF6D5D8A), Color(0xFFFBBF24), background = Color(0xFF1A1822), surfaceContainerLow = Color(0xFF23202E), surfaceContainer = Color(0xFF2D293B))
        } else {
            buildLightScheme(Color(0xFFD97706), Color(0xFF6D28D9), Color(0xFFF59E0B), background = Color(0xFFFAF8FF))
        }
        AppThemeStyle.TEAL_TURQUOISE -> if (isDark) {
            buildDarkScheme(Color(0xFF2DD4BF), Color(0xFFDC2626), Color(0xFF14B8A6), background = Color(0xFF111918), surfaceContainerLow = Color(0xFF172321), surfaceContainer = Color(0xFF1E2D2B))
        } else {
            buildLightScheme(Color(0xFF0D9488), Color(0xFFDC2626), Color(0xFF14B8A6), background = Color(0xFFF2FBF9))
        }
        AppThemeStyle.TIDAL_WAVE -> if (isDark) {
            buildDarkScheme(Color(0xFF38BDF8), Color(0xFF6EE7B7), Color(0xFF0EA5E9), background = Color(0xFF071B2E), surface = Color(0xFF0B233B), surfaceContainerLow = Color(0xFF0D2842), surfaceContainer = Color(0xFF133352), surfaceContainerHigh = Color(0xFF1B4064))
        } else {
            buildLightScheme(Color(0xFF0284C7), Color(0xFF059669), Color(0xFF0EA5E9), background = Color(0xFFF0F9FF))
        }
        AppThemeStyle.YIN_YANG -> if (isDark) {
            buildDarkScheme(Color(0xFFFFFFFF), Color(0xFFD4D4D8), Color(0xFFA1A1AA), background = Color(0xFF141414), onPrimary = Color.Black)
        } else {
            buildLightScheme(Color(0xFF111111), Color(0xFF52525B), Color(0xFF71717A))
        }
        AppThemeStyle.YOTSUBA -> if (isDark) {
            buildDarkScheme(Color(0xFFFDBA90), Color(0xFFD6C07B), Color(0xFFFB923C), background = Color(0xFF1D1815), surfaceContainerLow = Color(0xFF26201C), surfaceContainer = Color(0xFF312924))
        } else {
            buildLightScheme(Color(0xFFEA580C), Color(0xFFCA8A04), Color(0xFFF97316), background = Color(0xFFFFF8F4))
        }
        AppThemeStyle.MONOCHROME -> if (isDark) {
            buildDarkScheme(Color(0xFFFFFFFF), Color(0xFF9CA3AF), Color(0xFFD1D5DB), background = Color(0xFF000000), surface = Color(0xFF0A0A0A), surfaceContainerLow = Color(0xFF121212), surfaceContainer = Color(0xFF1C1C1C), onPrimary = Color.Black)
        } else {
            buildLightScheme(Color(0xFF000000), Color(0xFF4B5563), Color(0xFF6B7280), background = Color(0xFFFFFFFF))
        }
    }

    return if (isDark && pureBlack) {
        base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0B0B0D),
            surfaceContainer = Color(0xFF141418),
            surfaceContainerHigh = Color(0xFF1E1E24)
        )
    } else {
        base
    }
}

val AniKuroTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp
    )
)

val AniKuroShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AniKuroTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    themeStyle: AppThemeStyle = AppThemeStyle.DYNAMIC,
    pureBlackDarkMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }

    val context = LocalContext.current
    val colorScheme = resolveColorScheme(
        style = themeStyle,
        isDark = useDark,
        pureBlack = pureBlackDarkMode,
        context = context
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !useDark
            insetsController.isAppearanceLightNavigationBars = !useDark
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AniKuroTypography,
        shapes = AniKuroShapes,
        content = content
    )
}
