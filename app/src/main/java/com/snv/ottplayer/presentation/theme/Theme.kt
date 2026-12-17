


package com.snv.ottplayer.presentation.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * SNV-TV+ Unified Design System
 * True OLED cinema black canvas (#000000), crisp elevated obsidian cards (#111318 / #1A1E26),
 * pure white active pills (#FFFFFF), warm studio logo plates (#F6F6F3),
 * emerald live indicators (#7FC8A0 / #00FF88), and gold favourites (#E5B85C).
 */
object SnvColors {
    // Core App Backgrounds (Obsidian -> Midnight Slate Cinema Canvas)
    val AppBg = Color(0xFF08090C)
    val AppBgDeep = Color(0xFF06070A)
    val AppBgTop = Color(0xFF101218)
    val NavBg = Color(0xD90B0D14)
    val SurfaceStudio = Color(0xCC12151E)
    val SurfaceSunk = Color(0xFF0B0D13)
    val SurfaceCard1 = Color(0xC811141E)
    val SurfaceCard2 = Color(0xE01A1F2D)
    val SurfaceGlassPlayer = Color(0xB30D0F16)
    val SurfaceSheet = Color(0xD80F1219)
    val GlassSidebar = Color(0xD60C0F17)
    val GlassPill = Color(0x18FFFFFF)
    val GlassPillActive = Color(0xFFFFFFFF)

    // Compatibility aliases mapped to unified palette
    val Background = AppBg
    val Surface = SurfaceStudio
    val SurfaceElevated = SurfaceCard2
    val SurfaceCardFooter = SurfaceSunk
    val SurfaceGlass = SurfaceGlassPlayer

    // Hairlines & Specular Glass Borders
    val Divider = Color(0x14FFFFFF)      // white/8%
    val BorderSoft = Color(0x14FFFFFF)   // white/8%
    val BorderSubtle = BorderSoft
    val BorderStrong = Color(0x2EFFFFFF) // white/18%
    val SpecularEdge = Color(0x28FFFFFF)
    val FocusRing = Color(0xF2FFFFFF)    // crisp luminous focus halo

    // Primary / Active / Gradient Accents
    val ActivePillBg = Color(0xFFFFFFFF)
    val ActivePillText = Color(0xFF08090C)
    val NavPillActiveText = Color(0xFF08090C)
    val AccentCyan = Color(0xFF38BDF8)
    val AccentIndigo = Color(0xFF818CF8)
    val OkGreen = Color(0xFF34D399)
    val PlayingGreen = Color(0xFF10B981)
    val WarnAmber = Color(0xFFF59E0B)
    val FavGold = Color(0xFFFBBF24)

    // Backwards-compatible semantic names
    val Amber = FavGold
    val AmberDeep = WarnAmber
    val AmberContainer = Color(0x26FBBF24)
    val OnAmberContainer = Color(0xFFF8FAFC)
    val SuccessGreen = OkGreen
    val LiveRed = Color(0xFFF43F5E)
    val LiveRedContainer = Color(0x2BF43F5E)

    val LiveAccentBrush = Brush.horizontalGradient(
        colors = listOf(Color(0xFF10B981), Color(0xFF38BDF8)),
    )
    val FocusGlowBrush = Brush.linearGradient(
        colors = listOf(Color(0xFFFFFFFF), Color(0xCC38BDF8)),
    )

    // Text Hierarchy
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xB8F8FAFC) // 72%
    val TextMuted = Color(0x7AF8FAFC)     // 48%

    // Channel Logo Backing Plates
    val LogoPlateLight = Color(0xFFF4F6FA)
    val LogoPlateDark = Color(0xFF171B26)
    val LogoBoxWhite = LogoPlateLight
}

@Immutable
data class SnvExtendedColors(
    val surfaceElevated: Color = SnvColors.SurfaceElevated,
    val surfaceCardFooter: Color = SnvColors.SurfaceCardFooter,
    val surfaceGlass: Color = SnvColors.SurfaceGlass,
    val borderSubtle: Color = SnvColors.BorderSubtle,
    val focusRing: Color = SnvColors.FocusRing,
    val logoBoxWhite: Color = SnvColors.LogoBoxWhite,
    val liveBadgeBg: Color = SnvColors.LiveRedContainer,
    val liveBadgeText: Color = SnvColors.LiveRed,
    val successGreen: Color = SnvColors.SuccessGreen,
    val heroScrim: Brush = Brush.verticalGradient(
        colors = listOf(
            Color.Transparent,
            Color(0xB3000000),
            SnvColors.AppBgDeep,
        ),
    ),
    val playerHudScrim: Brush = Brush.verticalGradient(
        colors = listOf(
            Color(0x99000000),
            Color.Transparent,
            Color(0xCC000000),
        ),
    ),
)

val LocalSnvColors = staticCompositionLocalOf { SnvExtendedColors() }

private val SnvDarkColors = darkColorScheme(
    primary = SnvColors.ActivePillBg,
    onPrimary = SnvColors.ActivePillText,
    primaryContainer = Color(0x1AFFFFFF),
    onPrimaryContainer = SnvColors.TextPrimary,
    secondary = SnvColors.OkGreen,
    onSecondary = Color(0xFF06110B),
    background = SnvColors.AppBg,
    onBackground = SnvColors.TextPrimary,
    surface = SnvColors.SurfaceStudio,
    onSurface = SnvColors.TextPrimary,
    surfaceVariant = SnvColors.SurfaceCard2,
    onSurfaceVariant = SnvColors.TextSecondary,
    outline = SnvColors.Divider,
    outlineVariant = SnvColors.BorderSoft,
    error = SnvColors.LiveRed,
)

private val SnvTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        lineHeight = 13.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        fontFeatureSettings = "tnum",
    ),
)

/**
 * Deep obsidian-to-midnight-slate cinema canvas with subtle ambient glow
 * so glassmorphic cards, logos, and live video pop without flat muddy gray haze.
 */
fun Modifier.snvAmbientBackground(): Modifier = this
    .background(
        Brush.verticalGradient(
            colors = listOf(
                SnvColors.AppBgTop,
                SnvColors.AppBg,
                SnvColors.AppBgDeep,
            ),
        ),
    )
    .drawBehind {
        if (size.width <= 0f || size.height <= 0f) return@drawBehind
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x2438BDF8), Color.Transparent),
                center = Offset(size.width * 0.14f, size.height * 0.04f),
                radius = size.maxDimension * 0.52f,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x1E818CF8), Color.Transparent),
                center = Offset(size.width * 0.88f, size.height * 0.12f),
                radius = size.maxDimension * 0.48f,
            ),
        )
    }

fun Modifier.snvGlassSurface(
    shape: Shape = RoundedCornerShape(18.dp),
    focused: Boolean = false,
    active: Boolean = false,
): Modifier = this
    .clip(shape)
    .background(
        when {
            active -> Color(0x2410B981)
            focused -> SnvColors.SurfaceCard2
            else -> SnvColors.SurfaceCard1
        },
    )
    .drawBehind {
        if (focused || active) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (active) Color(0x2234D399) else Color(0x1C38BDF8),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.25f),
                    radius = size.maxDimension * 0.72f,
                ),
            )
        }
    }
    .border(
        width = if (focused || active) 1.5.dp else 1.dp,
        brush = when {
            focused -> SnvColors.FocusGlowBrush
            active -> Brush.linearGradient(listOf(Color(0xAA34D399), Color(0x6638BDF8)))
            else -> Brush.linearGradient(listOf(SnvColors.SpecularEdge, SnvColors.BorderSoft))
        },
        shape = shape,
    )

@Composable
fun SnvOttTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSnvColors provides SnvExtendedColors()) {
        MaterialTheme(
            colorScheme = SnvDarkColors,
            typography = SnvTypography,
            content = content,
        )
    }
}