package com.q99.tunnel.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.q99.tunnel.models.AppColorTheme
import com.q99.tunnel.models.DarkAppColorTheme

@Immutable
data class Q99Colors(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentHover: Color,
    val accentSoft: Color,
    val connectedProgress: Color,
    val connectedButtonBg: Color,
    val connectedButtonFg: Color,
    val connectedButtonSubFg: Color,
    val reconnecting: Color,
    val reconnectingSoft: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val track: Color
)

private val DefaultColors = Q99Colors(
    isDark = false,
    bg = Color(0xFFF3F6FB),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFF8FAFC),
    border = Color(0xFFE2E8F0),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF64748B),
    accent = Color(0xFF2563EB),
    accentHover = Color(0xFF1D4ED8),
    accentSoft = Color(0xFFEFF6FF),
    connectedProgress = Color(0xFF38BDF8),
    connectedButtonBg = Color(0xFF38BDF8),
    connectedButtonFg = Color(0xFFFFFFFF),
    connectedButtonSubFg = Color(0xFFF8FAFC),
    reconnecting = Color(0xFF9333EA),
    reconnectingSoft = Color(0xFFF3E8FF),
    success = Color(0xFF059669),
    successSoft = Color(0xFFECFDF5),
    warning = Color(0xFFD97706),
    warningSoft = Color(0xFFFFFBEB),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0xFFFEF2F2),
    track = Color(0xFFE2E8F0)
)

val LocalQ99Colors = staticCompositionLocalOf { DefaultColors }

object Q99Theme {
    val colors: Q99Colors
        @Composable get() = LocalQ99Colors.current
}

@Composable
fun Q99AppTheme(
    isDark: Boolean,
    lightTheme: AppColorTheme,
    darkTheme: DarkAppColorTheme,
    content: @Composable () -> Unit
) {
    val palette = buildPalette(isDark, lightTheme, darkTheme)
    val m3Scheme = if (isDark) {
        darkColorScheme(
            primary = palette.accent,
            background = palette.bg,
            surface = palette.surface,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            background = palette.bg,
            surface = palette.surface,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary
        )
    }

    CompositionLocalProvider(LocalQ99Colors provides palette) {
        MaterialTheme(
            colorScheme = m3Scheme,
            content = content
        )
    }
}

private fun buildPalette(
    dark: Boolean,
    lightTheme: AppColorTheme,
    darkTheme: DarkAppColorTheme
): Q99Colors {
    return if (!dark) {
        val (accent, hover, soft, connected) = when (lightTheme) {
            AppColorTheme.Emerald -> listOf(Color(0xFF059669), Color(0xFF047857), Color(0xFFECFDF5), Color(0xFF10B981))
            AppColorTheme.Violet -> listOf(Color(0xFF7C3AED), Color(0xFF6D28D9), Color(0xFFF5F3FF), Color(0xFF8B5CF6))
            AppColorTheme.Amber -> listOf(Color(0xFFD97706), Color(0xFFB45309), Color(0xFFFFFBEB), Color(0xFFF59E0B))
            AppColorTheme.Crimson -> listOf(Color(0xFFE11D48), Color(0xFFBE123C), Color(0xFFFFF1F2), Color(0xFFF43F5E))
            AppColorTheme.OceanBlue -> listOf(Color(0xFF2563EB), Color(0xFF1D4ED8), Color(0xFFEFF6FF), Color(0xFF38BDF8))
        }
        Q99Colors(
            isDark = false,
            bg = Color(0xFFF3F6FB),
            surface = Color(0xFFFFFFFF),
            surfaceAlt = Color(0xFFF8FAFC),
            border = Color(0xFFE2E8F0),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF64748B),
            accent = accent,
            accentHover = hover,
            accentSoft = soft,
            connectedProgress = connected,
            connectedButtonBg = connected,
            connectedButtonFg = Color.White,
            connectedButtonSubFg = Color(0xFFF8FAFC),
            reconnecting = Color(0xFF9333EA),
            reconnectingSoft = Color(0xFFF3E8FF),
            success = Color(0xFF059669),
            successSoft = Color(0xFFECFDF5),
            warning = Color(0xFFD97706),
            warningSoft = Color(0xFFFFFBEB),
            danger = Color(0xFFDC2626),
            dangerSoft = Color(0xFFFEF2F2),
            track = Color(0xFFE2E8F0)
        )
    } else {
        val (accent, hover, soft, connected, btnFg, btnSubFg) = when (darkTheme) {
            DarkAppColorTheme.ElectricCyan -> listOf(Color(0xFF38BDF8), Color(0xFF0EA5E9), Color(0xFF172E4D), Color(0xFF38BDF8), Color(0xFF0B1120), Color(0xFF0F172A))
            DarkAppColorTheme.NeonMint -> listOf(Color(0xFF34D399), Color(0xFF10B981), Color(0xFF0D2E29), Color(0xFF34D399), Color(0xFF052E16), Color(0xFF064E3B))
            DarkAppColorTheme.SoftViolet -> listOf(Color(0xFFA78BFA), Color(0xFF8B5CF6), Color(0xFF231942), Color(0xFFA78BFA), Color(0xFF1E103C), Color(0xFF2E1065))
            DarkAppColorTheme.WarmGold -> listOf(Color(0xFFFBBF24), Color(0xFFF59E0B), Color(0xFF2D210B), Color(0xFFFBBF24), Color(0xFF291603), Color(0xFF451A03))
            DarkAppColorTheme.CoralRose -> listOf(Color(0xFFFB7185), Color(0xFFF43F5E), Color(0xFF34131E), Color(0xFFFB7185), Color(0xFF2D0712), Color(0xFF4C0519))
            DarkAppColorTheme.PureWhite -> listOf(Color(0xFF38BDF8), Color(0xFF0EA5E9), Color(0xFF172E4D), Color(0xFFFFFFFF), Color(0xFF0B1120), Color(0xFF334155))
        }
        Q99Colors(
            isDark = true,
            bg = Color(0xFF0B1120),
            surface = Color(0xFF131C31),
            surfaceAlt = Color(0xFF1A2540),
            border = Color(0xFF273552),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFF94A3B8),
            accent = accent,
            accentHover = hover,
            accentSoft = soft,
            connectedProgress = connected,
            connectedButtonBg = connected,
            connectedButtonFg = btnFg,
            connectedButtonSubFg = btnSubFg,
            reconnecting = Color(0xFFC084FC),
            reconnectingSoft = Color(0xFF2E1065),
            success = Color(0xFF34D399),
            successSoft = Color(0xFF0D2E29),
            warning = Color(0xFFFBBF24),
            warningSoft = Color(0xFF2D210B),
            danger = Color(0xFFF87171),
            dangerSoft = Color(0xFF32151C),
            track = Color(0xFF1E293B)
        )
    }
}
