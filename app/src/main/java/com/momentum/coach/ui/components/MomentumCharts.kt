package com.momentum.coach.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.momentum.coach.domain.model.RecoveryStatus
import com.momentum.coach.domain.model.WeightUnit
import com.momentum.coach.domain.usecase.DailyBarPoint
import com.momentum.coach.domain.usecase.MilestoneCalculator
import com.momentum.coach.domain.usecase.WeightChartPoint
import com.momentum.coach.ui.theme.MomentumAmber
import com.momentum.coach.ui.theme.MomentumBorder
import com.momentum.coach.ui.theme.MomentumCoral
import com.momentum.coach.ui.theme.MomentumMauve
import com.momentum.coach.ui.theme.MomentumMauveSoft
import com.momentum.coach.ui.theme.MomentumTurquoise

/**
 * Signature executive-dark OLED card with subtle 1dp indigo-slate border from the Momentum Design System.
 */
@Composable
fun MomentumCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, MomentumBorder.copy(alpha = 0.85f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/**
 * Glowing circular recovery ring in Momentum's Turquoise -> Mauve gradient palette.
 */
@Composable
fun RecoveryScoreRing(
    score: Int,
    status: RecoveryStatus,
    modifier: Modifier = Modifier,
    size: Dp = 108.dp,
) {
    val clamped = score.coerceIn(0, 100)
    val sweepAngle = (clamped / 100f) * 360f
    val (startColor, endColor) = when (status) {
        RecoveryStatus.OPTIMAL -> MomentumTurquoise to MomentumMauve
        RecoveryStatus.MODERATE -> MomentumAmber to MomentumMauveSoft
        RecoveryStatus.LOW -> MomentumCoral to MomentumAmber
    }

    Box(
        modifier = modifier
            .size(size)
            .semantics(mergeDescendants = true) {
                contentDescription = "Score de récupération $clamped sur 100, état ${status.label}"
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 10.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)

            drawArc(
                color = MomentumBorder,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(startColor, endColor, startColor),
                ),
                startAngle = -90f,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$clamped",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "/100",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Smooth OLED area-line chart displaying 7-day rolling weight trend in Turquoise -> Mauve,
 * raw scale points, and a dashed reference line toward the next 2027 milestone.
 */
@Composable
fun WeightTrendChart(
    points: List<WeightChartPoint>,
    milestoneWeightLbs: Double?,
    unit: WeightUnit,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) return

    val values = points.map { it.rolling7DayLbs }
    val rawValues = points.map { it.rawWeightLbs }
    val minData = minOf(values.min(), rawValues.min())
    val maxData = maxOf(values.max(), rawValues.max())

    val milestoneInsideValue = milestoneWeightLbs?.takeIf { target ->
        target >= (minData - 15.0) && target <= (maxData + 5.0)
    }

    val yMin = minOf(minData, milestoneInsideValue ?: minData) - 1.5
    val yMax = maxData + 1.5
    val ySpan = (yMax - yMin).coerceAtLeast(3.0)

    val chartSummary = buildString {
        append("Courbe de poids du ${points.first().shortLabel} au ${points.last().shortLabel}, ")
        append("dernière moyenne 7 jours ${MilestoneCalculator.formatWeight(points.last().rolling7DayLbs, unit)}")
        milestoneWeightLbs?.let {
            append(", prochain palier ${MilestoneCalculator.formatWeightInt(it, unit)}")
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = chartSummary
            },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp),
        ) {
            val w = size.width
            val h = size.height
            val padTop = 12.dp.toPx()
            val padBottom = 14.dp.toPx()
            val plotHeight = (h - padTop - padBottom).coerceAtLeast(1f)

            fun yFor(weight: Double): Float {
                val norm = ((weight - yMin) / ySpan).toFloat().coerceIn(0f, 1f)
                return padTop + plotHeight * (1f - norm)
            }

            for (i in 0..2) {
                val gy = padTop + plotHeight * (i / 2f)
                drawLine(
                    color = MomentumBorder.copy(alpha = 0.45f),
                    start = Offset(0f, gy),
                    end = Offset(w, gy),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            if (milestoneWeightLbs != null) {
                val targetY = if (milestoneInsideValue != null) yFor(milestoneInsideValue) else (h - padBottom)
                drawLine(
                    color = MomentumMauveSoft.copy(alpha = 0.72f),
                    start = Offset(0f, targetY),
                    end = Offset(w, targetY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
                )
            }

            val count = points.size
            val coords = points.mapIndexed { idx, pt ->
                val x = if (count == 1) w / 2f else (idx.toFloat() / (count - 1).toFloat()) * w
                Offset(x, yFor(pt.rolling7DayLbs))
            }

            if (coords.size >= 2) {
                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 0 until coords.lastIndex) {
                        val p0 = coords[i]
                        val p1 = coords[i + 1]
                        val midX = (p0.x + p1.x) / 2f
                        cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(coords.last().x, h - padBottom)
                    lineTo(coords.first().x, h - padBottom)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            MomentumTurquoise.copy(alpha = 0.34f),
                            MomentumMauve.copy(alpha = 0.12f),
                            Color.Transparent,
                        ),
                        startY = padTop,
                        endY = h - padBottom,
                    ),
                )

                drawPath(
                    path = linePath,
                    brush = Brush.horizontalGradient(listOf(MomentumTurquoise, MomentumMauve)),
                    style = Stroke(
                        width = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )
            }

            points.forEachIndexed { idx, pt ->
                val x = coords[idx].x
                val rawY = yFor(pt.rawWeightLbs)
                drawCircle(
                    color = MomentumMauveSoft.copy(alpha = 0.48f),
                    radius = 2.5.dp.toPx(),
                    center = Offset(x, rawY),
                )
            }

            if (coords.size <= 14) {
                coords.forEachIndexed { idx, pt ->
                    val nodeColor = if (idx == coords.lastIndex) MomentumMauveSoft else MomentumTurquoise
                    drawCircle(color = nodeColor, radius = 4.dp.toPx(), center = pt)
                }
            } else {
                drawCircle(color = MomentumTurquoise, radius = 4.5.dp.toPx(), center = coords.first())
                drawCircle(color = MomentumMauveSoft, radius = 5.5.dp.toPx(), center = coords.last())
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = points.first().shortLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            milestoneWeightLbs?.let { target ->
                Text(
                    text = "Prochain palier : ${MilestoneCalculator.formatWeightInt(target, unit)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MomentumMauveSoft,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = points.last().shortLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Clean rounded-bar histogram in Turquoise -> Mauve for daily steps, calories burned, or sleep hours.
 */
@Composable
fun DailyMetricBarChart(
    bars: List<DailyBarPoint>,
    targetValue: Float?,
    barStartColor: Color = MomentumTurquoise,
    barEndColor: Color = MomentumMauve,
    modifier: Modifier = Modifier,
) {
    if (bars.isEmpty()) return

    val maxBar = bars.maxOfOrNull { it.value } ?: 0f
    val yMax = maxOf(maxBar, targetValue ?: 0f, 1f) * 1.12f

    val lastValue = bars.last().value
    val barChartSummary = "Histogramme quotidien du ${bars.first().shortLabel} à aujourd'hui, dernière valeur ${"%.1f".format(lastValue)}"

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = barChartSummary
            },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp),
        ) {
            val w = size.width
            val h = size.height
            val slotW = w / bars.size.coerceAtLeast(1)
            val barW = (slotW * 0.56f).coerceIn(6.dp.toPx(), 22.dp.toPx())

            if (targetValue != null && targetValue > 0f) {
                val ty = h * (1f - (targetValue / yMax).coerceIn(0f, 1f))
                drawLine(
                    color = barEndColor.copy(alpha = 0.6f),
                    start = Offset(0f, ty),
                    end = Offset(w, ty),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                )
            }

            bars.forEachIndexed { idx, point ->
                val centerX = slotW * idx + slotW / 2f
                val left = centerX - barW / 2f
                val barHeight = if (point.value <= 0f) {
                    3.dp.toPx()
                } else {
                    (h * (point.value / yMax).coerceIn(0.04f, 1f))
                }
                val top = h - barHeight
                val isGoalHit = targetValue != null && point.value >= targetValue

                drawRoundRect(
                    brush = if (point.value <= 0f) {
                        Brush.verticalGradient(listOf(MomentumBorder, MomentumBorder))
                    } else if (isGoalHit) {
                        Brush.verticalGradient(listOf(barStartColor, barEndColor))
                    } else {
                        Brush.verticalGradient(
                            listOf(barStartColor.copy(alpha = 0.65f), barEndColor.copy(alpha = 0.35f)),
                        )
                    },
                    topLeft = Offset(left, top),
                    size = Size(barW, barHeight),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = bars.first().shortLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (bars.size >= 5) {
                Text(
                    text = bars[bars.size / 2].shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "Auj.",
                style = MaterialTheme.typography.labelSmall,
                color = MomentumTurquoise,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
