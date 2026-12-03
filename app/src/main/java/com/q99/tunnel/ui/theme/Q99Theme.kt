package com.q99.tunnel.ui.theme

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient as AndroidLinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.Shader
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import com.q99.tunnel.models.AppThemePreset
import com.q99.tunnel.models.ThemeTexture
import kotlin.math.roundToInt

@Immutable
data class Q99Colors(
    val preset: AppThemePreset,
    val isDark: Boolean,
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val texture: ThemeTexture,
    val textureHighlight: Color,
    val textureShadow: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val menuSurface: Color,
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

fun paletteFor(preset: AppThemePreset): Q99Colors = when (preset) {
    AppThemePreset.ClassicLight -> Q99Colors(
        preset = preset,
        isDark = false,
        bgTop = Color(0xFFF3F6FB),
        bgMid = Color(0xFFF3F6FB),
        bgBottom = Color(0xFFE9EFF8),
        texture = ThemeTexture.None,
        textureHighlight = Color.Transparent,
        textureShadow = Color.Transparent,
        surface = Color(0xFFFFFFFF),
        surfaceAlt = Color(0xFFF8FAFC),
        menuSurface = Color(0xFFFFFFFF),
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

    AppThemePreset.ClassicDark -> Q99Colors(
        preset = preset,
        isDark = true,
        bgTop = Color(0xFF0B1120),
        bgMid = Color(0xFF0B1120),
        bgBottom = Color(0xFF10192E),
        texture = ThemeTexture.None,
        textureHighlight = Color.Transparent,
        textureShadow = Color.Transparent,
        surface = Color(0xFF131C31),
        surfaceAlt = Color(0xFF1A2540),
        menuSurface = Color(0xFF131C31),
        border = Color(0xFF273552),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFF94A3B8),
        accent = Color(0xFF38BDF8),
        accentHover = Color(0xFF0EA5E9),
        accentSoft = Color(0xFF172E4D),
        connectedProgress = Color(0xFF38BDF8),
        connectedButtonBg = Color(0xFF38BDF8),
        connectedButtonFg = Color(0xFF0B1120),
        connectedButtonSubFg = Color(0xFF0F172A),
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

    AppThemePreset.AuroraField -> Q99Colors(
        preset = preset,
        isDark = true,
        bgTop = Color(0xFF1A2B45),
        bgMid = Color(0xFF1D4334),
        bgBottom = Color(0xFF060E08),
        texture = ThemeTexture.LedMatrix,
        textureHighlight = Color(0x228BC79F),
        textureShadow = Color(0x28000000),
        surface = Color(0xCC0D1B14),
        surfaceAlt = Color(0xCC152A20),
        menuSurface = Color(0xFA102119),
        border = Color(0x558BC79F),
        textPrimary = Color(0xFFF2FBF5),
        textSecondary = Color(0xFF9EC7B0),
        accent = Color(0xFF5EEAD4),
        accentHover = Color(0xFF2DD4BF),
        accentSoft = Color(0x335EEAD4),
        connectedProgress = Color(0xFF8BC79F),
        connectedButtonBg = Color(0xFF6EE7B7),
        connectedButtonFg = Color(0xFF05180F),
        connectedButtonSubFg = Color(0xFF0B2B1C),
        reconnecting = Color(0xFF93C5FD),
        reconnectingSoft = Color(0x331E3A8A),
        success = Color(0xFF4ADE80),
        successSoft = Color(0x3314532D),
        warning = Color(0xFFFCD34D),
        warningSoft = Color(0x33451A03),
        danger = Color(0xFFF87171),
        dangerSoft = Color(0x38450A0A),
        track = Color(0x448BC79F)
    )

    AppThemePreset.KelpForest -> Q99Colors(
        preset = preset,
        isDark = true,
        bgTop = Color(0xFF0D1D17),
        bgMid = Color(0xFF183A31),
        bgBottom = Color(0xFF38452C),
        texture = ThemeTexture.FlutedGlass,
        textureHighlight = Color(0x1EE3D7A4),
        textureShadow = Color(0x36040A07),
        surface = Color(0xCF0F211B),
        surfaceAlt = Color(0xCF183128),
        menuSurface = Color(0xFA122720),
        border = Color(0x4DA5A36E),
        textPrimary = Color(0xFFF6F5EB),
        textSecondary = Color(0xFFB8C4AF),
        accent = Color(0xFFD9C97E),
        accentHover = Color(0xFFE3D7A4),
        accentSoft = Color(0x30D9C97E),
        connectedProgress = Color(0xFFE3D7A4),
        connectedButtonBg = Color(0xFFE3D7A4),
        connectedButtonFg = Color(0xFF0D1D17),
        connectedButtonSubFg = Color(0xFF1B332A),
        reconnecting = Color(0xFFA7F3D0),
        reconnectingSoft = Color(0x33064E3B),
        success = Color(0xFF6EE7B7),
        successSoft = Color(0x33064E3B),
        warning = Color(0xFFFBBF24),
        warningSoft = Color(0x33451A03),
        danger = Color(0xFFFCA5A5),
        dangerSoft = Color(0x38450A0A),
        track = Color(0x44A5A36E)
    )

    AppThemePreset.SageHorizon -> Q99Colors(
        preset = preset,
        isDark = true,
        bgTop = Color(0xFF0E1A31),
        bgMid = Color(0xFF233E61),
        bgBottom = Color(0xFF25453C),
        texture = ThemeTexture.HexDots,
        textureHighlight = Color(0x209DB6D8),
        textureShadow = Color(0x28050A14),
        surface = Color(0xCF112039),
        surfaceAlt = Color(0xCF1A2F4F),
        menuSurface = Color(0xFA13233E),
        border = Color(0x527C9FC4),
        textPrimary = Color(0xFFF3F7FC),
        textSecondary = Color(0xFFA8C0DA),
        accent = Color(0xFF7CC4FA),
        accentHover = Color(0xFF38BDF8),
        accentSoft = Color(0x337CC4FA),
        connectedProgress = Color(0xFF93C5FD),
        connectedButtonBg = Color(0xFF93C5FD),
        connectedButtonFg = Color(0xFF0C182E),
        connectedButtonSubFg = Color(0xFF172D52),
        reconnecting = Color(0xFFC4B5FD),
        reconnectingSoft = Color(0x333B0764),
        success = Color(0xFF6EE7B7),
        successSoft = Color(0x33064E3B),
        warning = Color(0xFFFCD34D),
        warningSoft = Color(0x33451A03),
        danger = Color(0xFFF87171),
        dangerSoft = Color(0x38450A0A),
        track = Color(0x447C9FC4)
    )

    AppThemePreset.MossLight -> Q99Colors(
        preset = preset,
        isDark = false,
        bgTop = Color(0xFFE7EBE0),
        bgMid = Color(0xFFC7D3BC),
        bgBottom = Color(0xFFA2B696),
        texture = ThemeTexture.Engraving,
        textureHighlight = Color(0x30FFFFFF),
        textureShadow = Color(0x1E1A2A1C),
        surface = Color(0xDCF7F9F4),
        surfaceAlt = Color(0xDCEEF2E8),
        menuSurface = Color(0xFAF7F9F4),
        border = Color(0x998EA384),
        textPrimary = Color(0xFF132016),
        textSecondary = Color(0xFF475C4A),
        accent = Color(0xFF3D6B42),
        accentHover = Color(0xFF2D5331),
        accentSoft = Color(0x283D6B42),
        connectedProgress = Color(0xFF3D6B42),
        connectedButtonBg = Color(0xFF2D5331),
        connectedButtonFg = Color(0xFFF7F9F4),
        connectedButtonSubFg = Color(0xFFDCE7D6),
        reconnecting = Color(0xFF7C3AED),
        reconnectingSoft = Color(0x267C3AED),
        success = Color(0xFF15803D),
        successSoft = Color(0x2415803D),
        warning = Color(0xFFB45309),
        warningSoft = Color(0x24B45309),
        danger = Color(0xFFB91C1C),
        dangerSoft = Color(0x22B91C1C),
        track = Color(0x665D795D)
    )

    AppThemePreset.YuzuGrove -> Q99Colors(
        preset = preset,
        isDark = false,
        bgTop = Color(0xFFF6F2D9),
        bgMid = Color(0xFFE8DFAA),
        bgBottom = Color(0xFFCDC882),
        texture = ThemeTexture.TriangleDots,
        textureHighlight = Color(0x38FFFFFF),
        textureShadow = Color(0x1E4B5220),
        surface = Color(0xE0FCFBF2),
        surfaceAlt = Color(0xE0F4F1DF),
        menuSurface = Color(0xFAFCFBF2),
        border = Color(0x99B6AE6B),
        textPrimary = Color(0xFF212610),
        textSecondary = Color(0xFF5B6236),
        accent = Color(0xFF6B7F23),
        accentHover = Color(0xFF556718),
        accentSoft = Color(0x286B7F23),
        connectedProgress = Color(0xFF6B7F23),
        connectedButtonBg = Color(0xFF596B1B),
        connectedButtonFg = Color(0xFFFCFBF2),
        connectedButtonSubFg = Color(0xFFE9EBC8),
        reconnecting = Color(0xFF7C3AED),
        reconnectingSoft = Color(0x247C3AED),
        success = Color(0xFF15803D),
        successSoft = Color(0x2215803D),
        warning = Color(0xFFB45309),
        warningSoft = Color(0x24B45309),
        danger = Color(0xFFB91C1C),
        dangerSoft = Color(0x22B91C1C),
        track = Color(0x668D9348)
    )

    AppThemePreset.MidnightOcean -> Q99Colors(
        preset = preset,
        isDark = true,
        bgTop = Color(0xFF060E1C),
        bgMid = Color(0xFF0D2444),
        bgBottom = Color(0xFF10385C),
        texture = ThemeTexture.Engraving,
        textureHighlight = Color(0x1C38BDF8),
        textureShadow = Color(0x2802060D),
        surface = Color(0xD20B172B),
        surfaceAlt = Color(0xD2132440),
        menuSurface = Color(0xFA0E1D34),
        border = Color(0x4D38BDF8),
        textPrimary = Color(0xFFF0F9FF),
        textSecondary = Color(0xFF93C5FD),
        accent = Color(0xFF38BDF8),
        accentHover = Color(0xFF0EA5E9),
        accentSoft = Color(0x2E38BDF8),
        connectedProgress = Color(0xFF38BDF8),
        connectedButtonBg = Color(0xFF38BDF8),
        connectedButtonFg = Color(0xFF061121),
        connectedButtonSubFg = Color(0xFF0C2342),
        reconnecting = Color(0xFFC084FC),
        reconnectingSoft = Color(0x334C1D95),
        success = Color(0xFF34D399),
        successSoft = Color(0x33064E3B),
        warning = Color(0xFFFBBF24),
        warningSoft = Color(0x33451A03),
        danger = Color(0xFFF87171),
        dangerSoft = Color(0x38450A0A),
        track = Color(0x4438BDF8)
    )

    AppThemePreset.CrimsonDusk -> Q99Colors(
        preset = preset,
        isDark = true,
        bgTop = Color(0xFF170811),
        bgMid = Color(0xFF3C1028),
        bgBottom = Color(0xFF4F172F),
        texture = ThemeTexture.FlutedGlass,
        textureHighlight = Color(0x1CFB7185),
        textureShadow = Color(0x380A0307),
        surface = Color(0xD21F0B17),
        surfaceAlt = Color(0xD22E1223),
        menuSurface = Color(0xFA240E1B),
        border = Color(0x4DFB7185),
        textPrimary = Color(0xFFFFF1F5),
        textSecondary = Color(0xFFFDA4AF),
        accent = Color(0xFFFB7185),
        accentHover = Color(0xFFF43F5E),
        accentSoft = Color(0x30FB7185),
        connectedProgress = Color(0xFFFB7185),
        connectedButtonBg = Color(0xFFFB7185),
        connectedButtonFg = Color(0xFF280612),
        connectedButtonSubFg = Color(0xFF450B20),
        reconnecting = Color(0xFFD8B4FE),
        reconnectingSoft = Color(0x334C1D95),
        success = Color(0xFF34D399),
        successSoft = Color(0x33064E3B),
        warning = Color(0xFFFBBF24),
        warningSoft = Color(0x33451A03),
        danger = Color(0xFFFCA5A5),
        dangerSoft = Color(0x38450A0A),
        track = Color(0x44FB7185)
    )
}

val LocalQ99Colors = staticCompositionLocalOf { paletteFor(AppThemePreset.ClassicLight) }

object Q99Theme {
    val colors: Q99Colors
        @Composable get() = LocalQ99Colors.current
}

@Composable
fun Q99AppTheme(
    preset: AppThemePreset,
    content: @Composable () -> Unit
) {
    val target = paletteFor(preset)
    val animSpec = tween<Color>(durationMillis = 320)

    val bgTop by animateColorAsState(target.bgTop, animSpec, label = "bgTop")
    val bgMid by animateColorAsState(target.bgMid, animSpec, label = "bgMid")
    val bgBottom by animateColorAsState(target.bgBottom, animSpec, label = "bgBottom")
    val surface by animateColorAsState(target.surface, animSpec, label = "surface")
    val surfaceAlt by animateColorAsState(target.surfaceAlt, animSpec, label = "surfaceAlt")
    val border by animateColorAsState(target.border, animSpec, label = "border")
    val textPrimary by animateColorAsState(target.textPrimary, animSpec, label = "textPrimary")
    val textSecondary by animateColorAsState(target.textSecondary, animSpec, label = "textSecondary")
    val accent by animateColorAsState(target.accent, animSpec, label = "accent")
    val accentSoft by animateColorAsState(target.accentSoft, animSpec, label = "accentSoft")
    val connectedBtnBg by animateColorAsState(target.connectedButtonBg, animSpec, label = "connectedBtnBg")
    val connectedProgress by animateColorAsState(target.connectedProgress, animSpec, label = "connectedProgress")

    val animatedPalette = target.copy(
        bgTop = bgTop,
        bgMid = bgMid,
        bgBottom = bgBottom,
        surface = surface,
        surfaceAlt = surfaceAlt,
        border = border,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        accent = accent,
        accentSoft = accentSoft,
        connectedButtonBg = connectedBtnBg,
        connectedProgress = connectedProgress
    )

    val m3Scheme = if (target.isDark) {
        darkColorScheme(
            primary = animatedPalette.accent,
            background = animatedPalette.bgTop,
            surface = animatedPalette.menuSurface,
            onBackground = animatedPalette.textPrimary,
            onSurface = animatedPalette.textPrimary
        )
    } else {
        lightColorScheme(
            primary = animatedPalette.accent,
            background = animatedPalette.bgTop,
            surface = animatedPalette.menuSurface,
            onBackground = animatedPalette.textPrimary,
            onSurface = animatedPalette.textPrimary
        )
    }

    CompositionLocalProvider(LocalQ99Colors provides animatedPalette) {
        MaterialTheme(
            colorScheme = m3Scheme,
            content = content
        )
    }
}

@Composable
fun TexturedThemeBackground(
    modifier: Modifier = Modifier,
    colors: Q99Colors = Q99Theme.colors,
    animateTextureSwitch: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val gradientBrush = Brush.verticalGradient(
        listOf(colors.bgTop, colors.bgMid, colors.bgBottom)
    )

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(brush = gradientBrush)
        }

        if (animateTextureSwitch) {
            Crossfade(
                targetState = colors.preset,
                animationSpec = tween(durationMillis = 320),
                label = "textureCrossfade"
            ) { activePreset ->
                val p = paletteFor(activePreset)
                TextureLayer(
                    texture = p.texture,
                    highlight = p.textureHighlight,
                    shadow = p.textureShadow
                )
            }
        } else {
            TextureLayer(
                texture = colors.texture,
                highlight = colors.textureHighlight,
                shadow = colors.textureShadow
            )
        }

        content()
    }
}

@Composable
private fun TextureLayer(
    texture: ThemeTexture,
    highlight: Color,
    shadow: Color
) {
    if (texture == ThemeTexture.None) return

    val density = LocalDensity.current.density
    val paint = remember(texture, density, highlight, shadow) {
        buildTexturePaint(texture, density, highlight.toArgb(), shadow.toArgb())
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
        }
    }
}

private fun buildTexturePaint(
    texture: ThemeTexture,
    density: Float,
    highlightArgb: Int,
    shadowArgb: Int
): AndroidPaint {
    val tile: Bitmap = when (texture) {
        ThemeTexture.LedMatrix -> {
            val s = (12f * density).roundToInt().coerceAtLeast(10)
            Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888).apply {
                val c = AndroidCanvas(this)
                val p = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
                p.color = shadowArgb
                c.drawCircle(s * 0.52f, s * 0.52f, s * 0.28f, p)
                p.color = highlightArgb
                c.drawCircle(s * 0.48f, s * 0.48f, s * 0.27f, p)
            }
        }

        ThemeTexture.HexDots -> {
            val w = (14f * density).roundToInt().coerceAtLeast(12)
            val h = (24f * density).roundToInt().coerceAtLeast(20)
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                val c = AndroidCanvas(this)
                val p = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
                val r = w * 0.20f
                p.color = shadowArgb
                c.drawCircle(w * 0.26f, h * 0.26f, r, p)
                c.drawCircle(w * 0.76f, h * 0.76f, r, p)
                p.color = highlightArgb
                c.drawCircle(w * 0.24f, h * 0.24f, r, p)
                c.drawCircle(w * 0.74f, h * 0.74f, r, p)
            }
        }

        ThemeTexture.TriangleDots -> {
            val s = (18f * density).roundToInt().coerceAtLeast(14)
            Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888).apply {
                val c = AndroidCanvas(this)
                val p = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
                fun drawTri(cx: Float, cy: Float, radius: Float, color: Int) {
                    p.color = color
                    val path = AndroidPath().apply {
                        moveTo(cx, cy - radius)
                        lineTo(cx + radius * 0.88f, cy + radius * 0.65f)
                        lineTo(cx - radius * 0.88f, cy + radius * 0.65f)
                        close()
                    }
                    c.drawPath(path, p)
                }
                val r = s * 0.20f
                drawTri(s * 0.26f, s * 0.28f, r, shadowArgb)
                drawTri(s * 0.25f, s * 0.26f, r, highlightArgb)
                drawTri(s * 0.76f, s * 0.78f, r, shadowArgb)
                drawTri(s * 0.75f, s * 0.76f, r, highlightArgb)
            }
        }

        ThemeTexture.FlutedGlass -> {
            val w = (14f * density).roundToInt().coerceAtLeast(10)
            Bitmap.createBitmap(w, 4, Bitmap.Config.ARGB_8888).apply {
                val c = AndroidCanvas(this)
                val p = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
                p.shader = AndroidLinearGradient(
                    0f, 0f, w.toFloat(), 0f,
                    intArrayOf(highlightArgb, android.graphics.Color.TRANSPARENT, shadowArgb),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
                c.drawRect(0f, 0f, w.toFloat(), 4f, p)
            }
        }

        ThemeTexture.Engraving -> {
            val s = (10f * density).roundToInt().coerceAtLeast(8)
            Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888).apply {
                val c = AndroidCanvas(this)
                val p = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    strokeWidth = (1.1f * density).coerceAtLeast(1f)
                    style = AndroidPaint.Style.STROKE
                }
                val sf = s.toFloat()
                p.color = shadowArgb
                c.drawLine(-sf, sf, sf, -sf, p)
                c.drawLine(0f, sf, sf, 0f, p)
                c.drawLine(0f, 2f * sf, 2f * sf, 0f, p)

                p.color = highlightArgb
                val shift = 1f * density
                c.drawLine(-sf + shift, sf + shift, sf + shift, -sf + shift, p)
                c.drawLine(shift, sf + shift, sf + shift, shift, p)
                c.drawLine(shift, 2f * sf + shift, 2f * sf + shift, shift, p)
            }
        }

        ThemeTexture.None -> Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }

    return AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
}
