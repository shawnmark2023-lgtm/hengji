package com.hengji.app.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val HengjiGreen = Color(0xFF155EEF)
val HengjiGreenLight = Color(0xFF529BFF)
val HengjiApricot = Color(0xFFC86A08)
val HengjiInk = Color(0xFF0F172A)
val HengjiPaper = Color(0xFFF4F6FA)
val HengjiCream = Color(0xFFFFFFFF)
val HengjiSuccess = Color(0xFF068558)
val HengjiWarning = Color(0xFFC86A08)
val HengjiGlassHighlight = Color(0xEBFFFFFF)
val HengjiGlassShadow = Color(0x160F172A)

/**
 * Curated semantic accent palette across all 9 life categories for Apple HIG / Material 3
 * color harmony across donut charts, category avatars, and progress bars.
 */
fun categoryAccentColor(category: String, isDark: Boolean): Color = when (category) {
    "餐饮" -> if (isDark) Color(0xFFFB7185) else Color(0xFFE11D48)
    "交通" -> if (isDark) Color(0xFF60A5FA) else Color(0xFF155EEF)
    "居家" -> if (isDark) Color(0xFF2DD4BF) else Color(0xFF0D9488)
    "数码" -> if (isDark) Color(0xFF818CF8) else Color(0xFF4F46E5)
    "服饰" -> if (isDark) Color(0xFFC084FC) else Color(0xFF9333EA)
    "医疗" -> if (isDark) Color(0xFFF87171) else Color(0xFFDC2626)
    "娱乐" -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    "学习" -> if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
    else -> if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
}

/** Extended semantic palette implementing Crystal Slate & Sapphire-Emerald in Light & OLED Dark modes. */
@Immutable
data class HengjiExtendedColors(
    val canvas: Color,
    val sidebarSurface: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val insetWell: Color,
    val jade: Color,
    val jadeTint: Color,
    val onJadeTint: Color,
    val incomeInk: Color,
    val incomeTint: Color,
    val expenseInk: Color,
    val expenseTint: Color,
    val warningInk: Color,
    val warningTint: Color,
    val assetInk: Color,
    val assetTint: Color,
    val hairline: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val glassShadow: Color,
    val isDark: Boolean,
)

private val LightHengjiExtendedColors = HengjiExtendedColors(
    canvas = Color(0xFFF4F6FA),
    sidebarSurface = Color(0xFFEEF2F8),
    cardSurface = Color(0xFFFFFFFF),
    elevatedSurface = Color(0xFFEDF1F7),
    insetWell = Color(0xFFE2E8F0),
    jade = Color(0xFF155EEF),
    jadeTint = Color(0xFFEBF2FF),
    onJadeTint = Color(0xFF093285),
    incomeInk = Color(0xFF068558),
    incomeTint = Color(0xFFE6F6EF),
    expenseInk = Color(0xFFD92D20),
    expenseTint = Color(0xFFFEECEB),
    warningInk = Color(0xFFC86A08),
    warningTint = Color(0xFFFEF3E2),
    assetInk = Color(0xFF4F46E5),
    assetTint = Color(0xFFEEF0FF),
    hairline = Color(0xFFE3E8F0),
    glassSurface = Color(0xEBFFFFFF),
    glassBorder = Color(0xFFDCE3EE),
    glassShadow = Color(0x160F172A),
    isDark = false,
)

private val DarkHengjiExtendedColors = HengjiExtendedColors(
    canvas = Color(0xFF090D16),
    sidebarSurface = Color(0xFF0D1320),
    cardSurface = Color(0xFF111827),
    elevatedSurface = Color(0xFF192234),
    insetWell = Color(0xFF222E45),
    jade = Color(0xFF529BFF),
    jadeTint = Color(0xFF15294B),
    onJadeTint = Color(0xFFD6E6FF),
    incomeInk = Color(0xFF34D399),
    incomeTint = Color(0xFF103329),
    expenseInk = Color(0xFFFB7185),
    expenseTint = Color(0xFF3B1822),
    warningInk = Color(0xFFFBBF24),
    warningTint = Color(0xFF36280E),
    assetInk = Color(0xFF818CF8),
    assetTint = Color(0xFF1E2248),
    hairline = Color(0xFF222F46),
    glassSurface = Color(0xEB131B2C),
    glassBorder = Color(0xFF2A3954),
    glassShadow = Color(0x59000000),
    isDark = true,
)

val LocalHengjiColors = staticCompositionLocalOf { LightHengjiExtendedColors }

/** Convenience accessor for Hengji semantic tokens inside composables. */
object HengjiTokens {
    val colors: HengjiExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalHengjiColors.current
}

/** Applies tabular numerals (`tnum`) so currency columns align cleanly across updates. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

private val HengjiLightColors = lightColorScheme(
    primary = Color(0xFF155EEF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEBF2FF),
    onPrimaryContainer = Color(0xFF093285),
    secondary = Color(0xFF475569),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDF1F7),
    onSecondaryContainer = Color(0xFF1E293B),
    tertiary = Color(0xFF4F46E5),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEEF0FF),
    onTertiaryContainer = Color(0xFF1E1B4B),
    background = Color(0xFFF4F6FA),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEDF1F7),
    onSurfaceVariant = Color(0xFF526075),
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFE3E8F0),
    error = Color(0xFFD92D20),
    onError = Color.White,
    errorContainer = Color(0xFFFEECEB),
    onErrorContainer = Color(0xFF7A120B),
)

private val HengjiDarkColors = darkColorScheme(
    primary = Color(0xFF529BFF),
    onPrimary = Color(0xFF061E47),
    primaryContainer = Color(0xFF15294B),
    onPrimaryContainer = Color(0xFFD6E6FF),
    secondary = Color(0xFF94A3B8),
    onSecondary = Color(0xFF0F172A),
    secondaryContainer = Color(0xFF192234),
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFF818CF8),
    onTertiary = Color(0xFF14124A),
    tertiaryContainer = Color(0xFF1E2248),
    onTertiaryContainer = Color(0xFFE0E7FF),
    background = Color(0xFF090D16),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF111827),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF192234),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFF222F46),
    error = Color(0xFFFB7185),
    onError = Color(0xFF4C0519),
    errorContainer = Color(0xFF3B1822),
    onErrorContainer = Color(0xFFFFD6DD),
)

object HengjiSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
}

val HengjiShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val HengjiTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    ),
)

@Composable
fun HengjiTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    val extendedColors = if (darkTheme) DarkHengjiExtendedColors else LightHengjiExtendedColors
    CompositionLocalProvider(LocalHengjiColors provides extendedColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) HengjiDarkColors else HengjiLightColors,
            typography = HengjiTypography,
            shapes = HengjiShapes,
            content = content,
        )
    }
}
