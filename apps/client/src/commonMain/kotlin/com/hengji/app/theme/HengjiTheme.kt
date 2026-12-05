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

val HengjiGreen = Color(0xFF15614E)
val HengjiGreenLight = Color(0xFF4CC4A0)
val HengjiApricot = Color(0xFFC67D1A)
val HengjiInk = Color(0xFF171C1A)
val HengjiPaper = Color(0xFFF8F6F1)
val HengjiCream = Color(0xFFFFFFFF)
val HengjiSuccess = Color(0xFF15614E)
val HengjiWarning = Color(0xFFB86B0F)
val HengjiGlassHighlight = Color(0xEBFFFFFF)
val HengjiGlassShadow = Color(0x1E15201C)

/** Extended semantic palette supporting Warm Editorial Fintech Minimalism in Light & Dark modes. */
@Immutable
data class HengjiExtendedColors(
    val canvas: Color,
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
    canvas = Color(0xFFF8F6F1),
    cardSurface = Color(0xFFFFFFFF),
    elevatedSurface = Color(0xFFF3EFE6),
    insetWell = Color(0xFFECE7DC),
    jade = Color(0xFF15614E),
    jadeTint = Color(0xFFE4F2EC),
    onJadeTint = Color(0xFF0A3A2E),
    incomeInk = Color(0xFF15614E),
    incomeTint = Color(0xFFE4F2EC),
    expenseInk = Color(0xFFC84B31),
    expenseTint = Color(0xFFFCECE8),
    warningInk = Color(0xFFB86B0F),
    warningTint = Color(0xFFFBF2E1),
    assetInk = Color(0xFF2F6690),
    assetTint = Color(0xFFE8F0F7),
    hairline = Color(0xFFE3DDD1),
    glassSurface = Color(0xF2FFFFFF),
    glassBorder = Color(0xFFDAD3C5),
    glassShadow = Color(0x1815201C),
    isDark = false,
)

private val DarkHengjiExtendedColors = HengjiExtendedColors(
    canvas = Color(0xFF101413),
    cardSurface = Color(0xFF171C1A),
    elevatedSurface = Color(0xFF1F2623),
    insetWell = Color(0xFF252D29),
    jade = Color(0xFF4CC4A0),
    jadeTint = Color(0xFF17382E),
    onJadeTint = Color(0xFFC9F2E4),
    incomeInk = Color(0xFF57D1A8),
    incomeTint = Color(0xFF17382E),
    expenseInk = Color(0xFFF08A72),
    expenseTint = Color(0xFF3B211B),
    warningInk = Color(0xFFF1B75C),
    warningTint = Color(0xFF392B15),
    assetInk = Color(0xFF7DB8E8),
    assetTint = Color(0xFF1B2D3D),
    hairline = Color(0xFF2A332F),
    glassSurface = Color(0xEE1A201E),
    glassBorder = Color(0xFF313C37),
    glassShadow = Color(0x40000000),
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

/** Applies tabular numerals (`tnum`) so currency columns align cleanly across changes. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

private val HengjiLightColors = lightColorScheme(
    primary = Color(0xFF15614E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4F2EC),
    onPrimaryContainer = Color(0xFF0A3A2E),
    secondary = Color(0xFF4C5F59),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECE7DC),
    onSecondaryContainer = Color(0xFF23302B),
    tertiary = Color(0xFF2F6690),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE8F0F7),
    onTertiaryContainer = Color(0xFF163248),
    background = Color(0xFFF8F6F1),
    onBackground = Color(0xFF171C1A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171C1A),
    surfaceVariant = Color(0xFFF3EFE6),
    onSurfaceVariant = Color(0xFF5B635E),
    outline = Color(0xFF8C928C),
    outlineVariant = Color(0xFFE3DDD1),
    error = Color(0xFFC84B31),
    onError = Color.White,
    errorContainer = Color(0xFFFCECE8),
    onErrorContainer = Color(0xFF6B1E0E),
)

private val HengjiDarkColors = darkColorScheme(
    primary = Color(0xFF4CC4A0),
    onPrimary = Color(0xFF033327),
    primaryContainer = Color(0xFF17382E),
    onPrimaryContainer = Color(0xFFC9F2E4),
    secondary = Color(0xFFAEC0B9),
    onSecondary = Color(0xFF1E2D28),
    secondaryContainer = Color(0xFF252D29),
    onSecondaryContainer = Color(0xFFD6E3DD),
    tertiary = Color(0xFF7DB8E8),
    onTertiary = Color(0xFF102A40),
    tertiaryContainer = Color(0xFF1B2D3D),
    onTertiaryContainer = Color(0xFFCDE5FA),
    background = Color(0xFF101413),
    onBackground = Color(0xFFE6ECE8),
    surface = Color(0xFF171C1A),
    onSurface = Color(0xFFE6ECE8),
    surfaceVariant = Color(0xFF1F2623),
    onSurfaceVariant = Color(0xFFB1BBB5),
    outline = Color(0xFF7D8782),
    outlineVariant = Color(0xFF2A332F),
    error = Color(0xFFF08A72),
    onError = Color(0xFF4D1508),
    errorContainer = Color(0xFF3B211B),
    onErrorContainer = Color(0xFFFCD9D0),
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
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val HengjiTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 27.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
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
        lineHeight = 23.sp,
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
