package com.hengji.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hengji.app.model.MonthlyCashflowPoint
import com.hengji.app.model.formatMoney
import com.hengji.app.theme.HengjiSpacing
import com.hengji.app.theme.HengjiTokens
import com.hengji.app.theme.tabular
import com.hengji.domain.ExactMath
import com.hengji.domain.MoneyRounding

/** Immutable visualization slice normalized in the domain/presentation boundary before drawing. */
data class ChartSegment(
    val label: String,
    val amountMinor: Long,
    val formattedAmount: String,
    val sharePercent: Long,
    val fraction: Float,
    val color: Color,
)

/** Pure Compose Canvas donut chart displaying category composition around a center total readout. */
@Composable
fun CategoryDonutChart(
    segments: List<ChartSegment>,
    totalLabel: String,
    totalSubLabel: String,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val tokens = HengjiTokens.colors
    val gapAngle = if (segments.size > 1) 3f else 0f
    var revealed by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(reduceMotion) {
        if (!revealed) revealed = true
    }
    val revealProgress by animateFloatAsState(
        targetValue = if (reduceMotion || revealed) 1f else 0.05f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 480, easing = FastOutSlowInEasing),
    )
    val sweepMultiplier = if (reduceMotion) 1f else revealProgress

    Box(
        modifier = modifier
            .size(168.dp)
            .semantics { contentDescription = "$totalSubLabel $totalLabel" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 18.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = tokens.insetWell,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx),
            )
            if (segments.isNotEmpty()) {
                var currentStart = -90f
                val totalGap = gapAngle * segments.size
                val availableSweep = (360f - totalGap).coerceAtLeast(180f)
                segments.forEach { segment ->
                    val targetSweep = (segment.fraction.coerceIn(0f, 1f) * availableSweep).coerceAtLeast(2f)
                    val animatedSweep = (targetSweep * sweepMultiplier).coerceAtLeast(1f)
                    drawArc(
                        color = segment.color,
                        startAngle = currentStart,
                        sweepAngle = animatedSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                    )
                    currentStart += targetSweep + gapAngle
                }
            }
            drawCircle(
                color = tokens.hairline.copy(alpha = 0.55f),
                radius = (size.minDimension / 2f - strokePx - 4.dp.toPx()).coerceAtLeast(8f),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = totalSubLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = totalLabel,
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Budget consumption bar with an animated fill, elapsed-month pace marker dot, and clear caption. */
@Composable
fun BudgetPaceGauge(
    usedFraction: Float,
    monthElapsedFraction: Float?,
    isOverBudget: Boolean,
    isWarning: Boolean,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val tokens = HengjiTokens.colors
    val fillColor = when {
        isOverBudget -> tokens.expenseInk
        isWarning -> tokens.warningInk
        else -> tokens.jade
    }
    val animatedFill by animateFloatAsState(
        targetValue = usedFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 420, easing = FastOutSlowInEasing),
    )
    val effectiveFill = if (reduceMotion) usedFraction.coerceIn(0f, 1f) else animatedFill
    val markerLineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp),
        ) {
            val barHeight = 8.dp.toPx()
            val barTop = (size.height - barHeight) / 2f
            val corner = CornerRadius(barHeight / 2f, barHeight / 2f)
            drawRoundRect(
                color = tokens.insetWell,
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barHeight),
                cornerRadius = corner,
            )
            if (effectiveFill > 0f) {
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(0f, barTop),
                    size = Size((size.width * effectiveFill).coerceAtLeast(barHeight), barHeight),
                    cornerRadius = corner,
                )
            }
            if (monthElapsedFraction != null) {
                val elapsedX = size.width * monthElapsedFraction.coerceIn(0.02f, 0.98f)
                drawLine(
                    color = markerLineColor,
                    start = Offset(elapsedX, 1.dp.toPx()),
                    end = Offset(elapsedX, size.height - 1.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = fillColor,
                    radius = 3.dp.toPx(),
                    center = Offset(elapsedX, size.height / 2f),
                )
            }
        }
        if (monthElapsedFraction != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = "竖线为本月时间进度",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Pure Compose Canvas paired-bar trend chart comparing six months of income vs net spend. */
@Composable
fun SixMonthCashflowChart(
    points: List<MonthlyCashflowPoint>,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) return
    val tokens = HengjiTokens.colors
    val peakMinor = points.maxOf { point -> maxOf(point.spendMinor, point.incomeMinor, 1L) }
    var revealed by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(reduceMotion) {
        if (!revealed) revealed = true
    }
    val growth by animateFloatAsState(
        targetValue = if (reduceMotion || revealed) 1f else 0.05f,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 440, easing = FastOutSlowInEasing),
    )
    val growthScale = if (reduceMotion) 1f else growth

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "峰值 ${formatMoney(peakMinor)}",
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(108.dp),
        ) {
            val count = points.size.coerceAtLeast(1)
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.24f).coerceIn(6.dp.toPx(), 16.dp.toPx())
            val pairGap = 3.dp.toPx()
            val topPad = 4.dp.toPx()
            val baselineY = size.height - 2.dp.toPx()
            val drawableHeight = (baselineY - topPad).coerceAtLeast(12f)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))

            drawLine(
                color = tokens.hairline.copy(alpha = 0.7f),
                start = Offset(0f, topPad),
                end = Offset(size.width, topPad),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect,
            )
            drawLine(
                color = tokens.hairline.copy(alpha = 0.7f),
                start = Offset(0f, topPad + drawableHeight / 2f),
                end = Offset(size.width, topPad + drawableHeight / 2f),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect,
            )
            drawLine(
                color = tokens.hairline,
                start = Offset(0f, baselineY),
                end = Offset(size.width, baselineY),
                strokeWidth = 1.dp.toPx(),
            )

            points.forEachIndexed { index, point ->
                val centerX = slotWidth * index + slotWidth / 2f
                val spendRatio = normalizedBarFraction(point.spendMinor, peakMinor) * growthScale
                val incomeRatio = normalizedBarFraction(point.incomeMinor, peakMinor) * growthScale

                val spendHeight = drawableHeight * spendRatio
                if (spendHeight > 0f) {
                    drawRoundRect(
                        color = tokens.expenseInk,
                        topLeft = Offset(centerX - pairGap / 2f - barWidth, baselineY - spendHeight),
                        size = Size(barWidth, spendHeight),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                }

                val incomeHeight = drawableHeight * incomeRatio
                if (incomeHeight > 0f) {
                    drawRoundRect(
                        color = tokens.incomeInk,
                        topLeft = Offset(centerX + pairGap / 2f, baselineY - incomeHeight),
                        size = Size(barWidth, incomeHeight),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                }
            }
        }
        Spacer(Modifier.height(HengjiSpacing.xxs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            points.forEach { point ->
                Text(
                    text = shortMonthLabel(point.monthLabel),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun normalizedBarFraction(valueMinor: Long, peakMinor: Long): Float {
    if (valueMinor <= 0L || peakMinor <= 0L) return 0f
    return ExactMath.multiplyDivideRounded(
        value = valueMinor,
        multiplier = 1_000L,
        divisor = peakMinor,
        rounding = MoneyRounding.HALF_AWAY_FROM_ZERO,
    ).coerceIn(40L, 1_000L) / 1000f
}

private fun shortMonthLabel(label: String): String {
    val parts = label.split("年")
    return parts.lastOrNull()?.trim()?.ifBlank { label } ?: label
}
