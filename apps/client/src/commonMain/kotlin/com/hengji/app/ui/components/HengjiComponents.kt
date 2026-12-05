package com.hengji.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hengji.app.generated.resources.Res
import com.hengji.app.generated.resources.app_name
import com.hengji.app.generated.resources.app_tagline
import com.hengji.app.generated.resources.ic_hengji_mark
import com.hengji.app.theme.HengjiSpacing
import com.hengji.app.theme.HengjiTokens
import com.hengji.app.theme.categoryAccentColor
import com.hengji.app.theme.tabular
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun BrandBlock(
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(Res.drawable.ic_hengji_mark),
            contentDescription = if (compact) stringResource(Res.string.app_name) else null,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        if (!compact) {
            Spacer(Modifier.width(HengjiSpacing.sm))
            Column {
                Text(
                    text = stringResource(Res.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(Res.string.app_tagline),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun ScreenHeader(
    eyebrow: String,
    title: String,
    supporting: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (maxWidth / fontScale < 620.dp) {
            Column {
                ScreenHeaderCopy(eyebrow, title, supporting)
                if (action != null) {
                    Spacer(Modifier.height(HengjiSpacing.sm))
                    Box(Modifier.align(Alignment.End)) {
                        action()
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScreenHeaderCopy(
                    eyebrow = eyebrow,
                    title = title,
                    supporting = supporting,
                    modifier = Modifier.weight(1f),
                )
                if (action != null) {
                    Spacer(Modifier.width(HengjiSpacing.md))
                    action()
                }
            }
        }
    }
}

@Composable
private fun ScreenHeaderCopy(
    eyebrow: String,
    title: String,
    supporting: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = eyebrow,
            style = MaterialTheme.typography.labelLarge,
            color = HengjiTokens.colors.jade,
        )
        Spacer(Modifier.height(HengjiSpacing.xxs))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(HengjiSpacing.xxs))
        Text(
            text = supporting,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun LocalOnlyBadge(modifier: Modifier = Modifier) {
    val tokens = HengjiTokens.colors
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        color = tokens.incomeTint,
        contentColor = tokens.incomeInk,
        shape = CircleShape,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = tokens.incomeInk,
            )
            Spacer(Modifier.width(6.dp))
            Text("仅保存在本机", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Semantic icon + soft tonal squircle badge for all 9 lifestyle categories. */
@Composable
fun CategoryAvatar(
    category: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    accentOverride: Color? = null,
) {
    val tokens = HengjiTokens.colors
    val tint = accentOverride ?: categoryAccentColor(category, tokens.isDark)
    val bgAlpha = if (tokens.isDark) 0.20f else 0.12f
    val squircle = RoundedCornerShape((size.value * 0.30f).dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(squircle)
            .background(tint.copy(alpha = bgAlpha)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = categoryIcon(category),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size((size.value * 0.48f).dp),
        )
    }
}

private fun categoryIcon(category: String): ImageVector = when (category) {
    "餐饮" -> Icons.Outlined.Restaurant
    "交通" -> Icons.Outlined.DirectionsCar
    "居家" -> Icons.Outlined.Home
    "数码" -> Icons.Outlined.PhoneAndroid
    "服饰" -> Icons.Outlined.Checkroom
    "医疗" -> Icons.Outlined.MedicalServices
    "娱乐" -> Icons.Outlined.Movie
    "学习" -> Icons.AutoMirrored.Outlined.MenuBook
    else -> Icons.Outlined.Category
}

/** Apple HIG / Material 3 inset list separator respecting leading category badge alignment. */
@Composable
fun HengjiListDivider(
    insetStart: Dp = 50.dp,
    modifier: Modifier = Modifier,
) {
    HorizontalDivider(
        modifier = modifier.padding(start = insetStart),
        thickness = 0.75.dp,
        color = HengjiTokens.colors.hairline.copy(alpha = 0.85f),
    )
}

/** Flagship Hero card with subtle diagonal top-left studio glow and clean depth elevation. */
@Composable
fun HengjiHeroCard(
    modifier: Modifier = Modifier,
    accentStripeColor: Color = HengjiTokens.colors.jade,
    content: @Composable () -> Unit,
) {
    val tokens = HengjiTokens.colors
    Surface(
        modifier = modifier,
        color = tokens.cardSurface,
        shape = MaterialTheme.shapes.extraLarge,
        border = BorderStroke(
            width = 0.75.dp,
            color = tokens.hairline.copy(alpha = if (tokens.isDark) 1f else 0.7f),
        ),
        shadowElevation = if (tokens.isDark) 0.dp else 2.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            accentStripeColor.copy(alpha = if (tokens.isDark) 0.14f else 0.06f),
                            Color.Transparent,
                        ),
                    ),
                )
                .padding(HengjiSpacing.lg),
        ) {
            content()
        }
    }
}

/** Borderless tonal surface well following M3 surface-container layering without nested wireframes. */
@Composable
fun HengjiInsetPanel(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(HengjiSpacing.sm),
    content: @Composable () -> Unit,
) {
    val tokens = HengjiTokens.colors
    Surface(
        modifier = modifier,
        color = tokens.elevatedSurface,
        shape = MaterialTheme.shapes.medium,
    ) {
        Box(Modifier.padding(contentPadding)) {
            content()
        }
    }
}

@Composable
fun MetricCard(
    label: String,
    value: String,
    supporting: String,
    modifier: Modifier = Modifier,
    accent: Color = HengjiTokens.colors.jade,
) {
    val tokens = HengjiTokens.colors
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        color = tokens.cardSurface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(0.75.dp, tokens.hairline.copy(alpha = if (tokens.isDark) 1f else 0.7f)),
        shadowElevation = if (tokens.isDark) 0.dp else 1.dp,
    ) {
        Column(Modifier.padding(HengjiSpacing.md)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.xs),
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(HengjiSpacing.xs))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.tabular(),
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(HengjiSpacing.xxs))
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun CategoryProgress(
    name: String,
    amount: String,
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = HengjiTokens.colors.jade,
    reduceMotion: Boolean = false,
) {
    val tokens = HengjiTokens.colors
    val targetFraction = fraction.coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 360, easing = FastOutSlowInEasing),
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
    ) {
        CategoryAvatar(category = name, size = 34.dp, accentOverride = color)
        Column(Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = amount,
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { if (reduceMotion) targetFraction else animatedFraction },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                color = color,
                trackColor = tokens.insetWell,
                strokeCap = StrokeCap.Round,
                drawStopIndicator = {},
            )
        }
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val tokens = HengjiTokens.colors
    Surface(
        modifier = modifier,
        color = tokens.cardSurface,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(0.75.dp, tokens.hairline.copy(alpha = if (tokens.isDark) 1f else 0.7f)),
        shadowElevation = if (tokens.isDark) 0.dp else 1.dp,
    ) {
        Box(Modifier.padding(HengjiSpacing.lg)) {
            content()
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = HengjiTokens.colors.elevatedSurface,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * Floating translucent dock container following Apple HIG & M3 Expressive navigation bar styling.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(28.dp),
    contentPadding: PaddingValues = PaddingValues(HengjiSpacing.xs),
    content: @Composable () -> Unit,
) {
    val tokens = HengjiTokens.colors
    val edge = Brush.linearGradient(
        colors = listOf(
            tokens.glassBorder,
            tokens.hairline.copy(alpha = 0.6f),
            tokens.glassBorder.copy(alpha = 0.7f),
        ),
    )
    Box(
        modifier = modifier
            .shadow(16.dp, shape, clip = false, ambientColor = tokens.glassShadow, spotColor = tokens.glassShadow)
            .border(0.75.dp, edge, shape)
            .background(tokens.glassSurface, shape)
            .clip(shape)
            .padding(contentPadding),
    ) {
        content()
    }
}
