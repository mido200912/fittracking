package com.kinetic.app.v3.core.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kinetic.app.v3.core.theme.KineticTokens
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

@Composable
fun ChronographFuelDial(
    consumedKcal: Int,
    targetKcal: Int,
    modifier: Modifier = Modifier,
    size: Dp = 216.dp,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val safeTarget = max(1, targetKcal)
    val rawRatio = consumedKcal.toFloat() / safeTarget.toFloat()
    val clampedRatio = rawRatio.coerceIn(0f, 1f)
    val isOver = consumedKcal > safeTarget

    val animatedProgress by animateFloatAsState(
        targetValue = clampedRatio,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "fuelDialProgress",
    )

    val arcColor = if (isOver) colors.danger else colors.accent
    val remaining = safeTarget - consumedKcal

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 16.dp.toPx()
            val inset = strokePx / 2f + 12.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2f, this.size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val startAngle = 150f
            val sweepTotal = 240f

            // Precision calibration ticks along outer perimeter
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val outerR = this.size.minDimension / 2f - 2.dp.toPx()
            val tickCount = 24
            for (i in 0..tickCount) {
                val deg = startAngle + (sweepTotal / tickCount) * i
                val rad = deg * (PI / 180.0)
                val isMajor = i % 6 == 0
                val innerR = outerR - if (isMajor) 7.dp.toPx() else 4.dp.toPx()
                drawLine(
                    color = if (isMajor) colors.inkMuted.copy(alpha = 0.55f) else colors.hairline,
                    start = Offset(
                        center.x + (innerR * cos(rad)).toFloat(),
                        center.y + (innerR * sin(rad)).toFloat(),
                    ),
                    end = Offset(
                        center.x + (outerR * cos(rad)).toFloat(),
                        center.y + (outerR * sin(rad)).toFloat(),
                    ),
                    strokeWidth = if (isMajor) 1.6.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Track arc
            drawArc(
                color = colors.dialTrack,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            // Active glowing progress arc
            if (animatedProgress > 0.005f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(arcColor.copy(alpha = 0.72f), arcColor, arcColor),
                        center = center,
                    ),
                    startAngle = startAngle,
                    sweepAngle = sweepTotal * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (isOver) strings.overTargetBy else strings.remainingToday,
                style = MaterialTheme.typography.labelMedium,
                color = if (isOver) colors.danger else colors.inkMuted,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = abs(remaining).toString(),
                style = MaterialTheme.typography.displayLarge,
                color = colors.ink,
            )
            Text(
                text = strings.unitKcal,
                style = MaterialTheme.typography.labelMedium,
                color = colors.accent,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "$consumedKcal / $safeTarget",
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
            )
        }
    }
}

@Composable
fun RestCountdownRing(
    remainingSeconds: Int,
    totalSeconds: Int,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
) {
    val colors = KineticTokens.colors
    val ratio = if (totalSeconds > 0) (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f) else 0f
    val animRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = tween(durationMillis = 300),
        label = "restRing",
    )

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 8.dp.toPx()
            val inset = stroke / 2f + 2.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            drawArc(
                color = colors.dialTrack,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = colors.accent,
                startAngle = -90f,
                sweepAngle = 360f * animRatio,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        val mm = remainingSeconds / 60
        val ss = remainingSeconds % 60
        Text(
            text = String.format("%02d:%02d", mm, ss),
            style = MaterialTheme.typography.titleLarge,
            color = colors.ink,
        )
    }
}

data class WeightChartPoint(val label: String, val weightKg: Float)

@Composable
fun WeightTrendChart(
    points: List<WeightChartPoint>,
    modifier: Modifier = Modifier,
) {
    val colors = KineticTokens.colors
    if (points.isEmpty()) return

    val minVal = points.minOf { it.weightKg } - 0.8f
    val maxVal = points.maxOf { it.weightKg } + 0.8f
    val span = max(1f, maxVal - minVal)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            val w = size.width
            val h = size.height

            // Subtle horizontal guide lines
            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(
                    color = colors.hairline,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            val coords = points.mapIndexed { idx, p ->
                val x = if (points.size == 1) w / 2f else (idx.toFloat() / (points.size - 1)) * w
                val y = h - ((p.weightKg - minVal) / span) * h
                Offset(x, y)
            }

            if (coords.size >= 2) {
                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 0 until coords.lastIndex) {
                        val p0 = coords[i]
                        val p1 = coords[i + 1]
                        val cx = (p0.x + p1.x) / 2f
                        cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                    }
                }
                val areaPath = Path().apply {
                    addPath(linePath)
                    lineTo(coords.last().x, h)
                    lineTo(coords.first().x, h)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(colors.accent.copy(alpha = 0.28f), Color.Transparent),
                    ),
                )
                drawPath(
                    path = linePath,
                    color = colors.accent,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            coords.forEach { pt ->
                drawCircle(color = colors.card, radius = 5.5.dp.toPx(), center = pt)
                drawCircle(color = colors.accent, radius = 3.5.dp.toPx(), center = pt)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val displayed = if (points.size <= 5) points else listOf(
                points.first(),
                points[points.size / 2],
                points.last(),
            )
            displayed.forEach { pt ->
                Text(
                    text = "${pt.label} · ${String.format("%.1f", pt.weightKg)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted,
                )
            }
        }
    }
}

data class DailyCaloriesBar(val dayLabel: String, val calories: Int)

@Composable
fun WeeklyCaloriesBarChart(
    bars: List<DailyCaloriesBar>,
    targetKcal: Int,
    modifier: Modifier = Modifier,
) {
    val colors = KineticTokens.colors
    if (bars.isEmpty()) return
    val maxVal = max(max(targetKcal, 1200), bars.maxOf { it.calories })

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(155.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
            val w = size.width
            val h = size.height
            val targetY = h - (targetKcal.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f) * h

            drawLine(
                color = colors.inkMuted.copy(alpha = 0.55f),
                start = Offset(0f, targetY),
                end = Offset(w, targetY),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )

            val slotWidth = w / bars.size
            val barWidth = (slotWidth * 0.48f).coerceAtMost(28.dp.toPx())
            val radius = CornerRadius(10.dp.toPx(), 10.dp.toPx())

            bars.forEachIndexed { i, bar ->
                val ratio = (bar.calories.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val barH = max(6.dp.toPx(), ratio * h)
                val x = i * slotWidth + (slotWidth - barWidth) / 2f
                val y = h - barH

                drawRoundRect(
                    color = colors.dialTrack,
                    topLeft = Offset(x, 0f),
                    size = Size(barWidth, h),
                    cornerRadius = radius,
                )
                if (bar.calories > 0) {
                    val fill = if (bar.calories > targetKcal * 1.12f) colors.warning else colors.accent
                    drawRoundRect(
                        color = fill,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barH),
                        cornerRadius = radius,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            bars.forEach { bar ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = bar.dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkMuted,
                    )
                    Text(
                        text = if (bar.calories > 0) bar.calories.toString() else "-",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.inkSecondary,
                    )
                }
            }
        }
    }
}
