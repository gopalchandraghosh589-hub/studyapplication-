package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

data class DayStudyPoint(
    val label: String,
    val minutes: Int
)

data class SubjectShare(
    val subject: String,
    val totalMinutes: Int,
    val color: Color
)

@Composable
fun WeeklyStudyBarChart(
    points: List<DayStudyPoint>,
    dailyGoalMinutes: Int,
    modifier: Modifier = Modifier
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(points) { revealed = true }
    val animProgress by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 650),
        label = "barChart"
    )

    val maxMinutes = remember(points, dailyGoalMinutes) {
        maxOf(points.maxOfOrNull { it.minutes } ?: 0, dailyGoalMinutes, 30)
    }

    val barColor = MaterialTheme.colorScheme.primary
    val goalColor = MaterialTheme.colorScheme.tertiary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val gridColor = MaterialTheme.colorScheme.outline

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val topPad = 14.dp.toPx()
                val bottomPad = 6.dp.toPx()
                val chartH = (size.height - topPad - bottomPad).coerceAtLeast(20f)

                // Horizontal baseline
                drawLine(
                    color = gridColor,
                    start = Offset(0f, topPad + chartH),
                    end = Offset(size.width, topPad + chartH),
                    strokeWidth = 1.dp.toPx()
                )

                // Goal dashed line
                val goalRatio = (dailyGoalMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f)
                val goalY = topPad + chartH * (1f - goalRatio)
                drawLine(
                    color = goalColor.copy(alpha = 0.85f),
                    start = Offset(0f, goalY),
                    end = Offset(size.width, goalY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                )

                val count = points.size.coerceAtLeast(1)
                val slotW = size.width / count
                val barW = (slotW * 0.46f).coerceIn(14.dp.toPx(), 34.dp.toPx())

                points.forEachIndexed { idx, pt ->
                    val left = idx * slotW + (slotW - barW) / 2f
                    // Track
                    drawRoundRect(
                        color = trackColor.copy(alpha = 0.55f),
                        topLeft = Offset(left, topPad),
                        size = Size(barW, chartH),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )
                    // Active bar
                    val ratio = (pt.minutes.toFloat() / maxMinutes.toFloat()).coerceIn(0f, 1f) * animProgress
                    val barH = (chartH * ratio).coerceAtLeast(if (pt.minutes > 0) 4.dp.toPx() else 0f)
                    if (barH > 0f) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    if (pt.minutes >= dailyGoalMinutes) barColor else barColor.copy(alpha = 0.88f),
                                    barColor.copy(alpha = 0.65f)
                                )
                            ),
                            topLeft = Offset(left, topPad + chartH - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                        )
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { pt ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${pt.minutes}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (pt.minutes >= dailyGoalMinutes) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = pt.label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun QuizAccuracyLineChart(
    scores: List<Pair<String, Int>>,
    modifier: Modifier = Modifier
) {
    if (scores.isEmpty()) {
        Text(
            text = "Complete your first quiz to plot your accuracy trend.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(vertical = 12.dp)
        )
        return
    }

    val lineColor = MaterialTheme.colorScheme.secondary
    val outlineColor = MaterialTheme.colorScheme.outline
    val surfaceColor = MaterialTheme.colorScheme.surface

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
        ) {
            val leftPad = 14.dp.toPx()
            val rightPad = 14.dp.toPx()
            val topPad = 16.dp.toPx()
            val bottomPad = 14.dp.toPx()
            val w = (size.width - leftPad - rightPad).coerceAtLeast(40f)
            val h = (size.height - topPad - bottomPad).coerceAtLeast(40f)

            // Reference lines at 0%, 50%, 100%
            listOf(0f, 0.5f, 1f).forEach { frac ->
                val y = topPad + h * (1f - frac)
                drawLine(
                    color = outlineColor.copy(alpha = 0.6f),
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + w, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
            }

            val pts = scores.mapIndexed { idx, (_, pct) ->
                val x = if (scores.size == 1) {
                    leftPad + w / 2f
                } else {
                    leftPad + w * (idx.toFloat() / (scores.size - 1).toFloat())
                }
                val y = topPad + h * (1f - pct.coerceIn(0, 100) / 100f)
                Offset(x, y)
            }

            if (pts.size >= 2) {
                val areaPath = Path().apply {
                    moveTo(pts.first().x, topPad + h)
                    pts.forEach { lineTo(it.x, it.y) }
                    lineTo(pts.last().x, topPad + h)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f))
                    )
                )

                val linePath = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) {
                        val prev = pts[i - 1]
                        val cur = pts[i]
                        val cx = (prev.x + cur.x) / 2f
                        cubicTo(cx, prev.y, cx, cur.y, cur.x, cur.y)
                    }
                }
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            pts.forEach { pt ->
                drawCircle(color = surfaceColor, radius = 6.dp.toPx(), center = pt)
                drawCircle(color = lineColor, radius = 4.5.dp.toPx(), center = pt)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            scores.forEach { (label, pct) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall,
                        color = lineColor
                    )
                    Text(
                        text = label.take(8),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun SubjectMasteryDonutChart(
    shares: List<SubjectShare>,
    modifier: Modifier = Modifier
) {
    if (shares.isEmpty()) {
        Text(
            text = "Study sessions across subjects will appear here.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(vertical = 12.dp)
        )
        return
    }

    val total = shares.sumOf { it.totalMinutes }.coerceAtLeast(1)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Box(
            modifier = Modifier.size(124.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 18.dp.toPx()
                var startAngle = -90f
                shares.forEach { share ->
                    val sweep = (share.totalMinutes.toFloat() / total.toFloat()) * 360f
                    drawArc(
                        color = share.color,
                        startAngle = startAngle,
                        sweepAngle = (sweep - 3f).coerceAtLeast(2f),
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round),
                        topLeft = Offset(strokeW / 2f, strokeW / 2f),
                        size = Size(size.width - strokeW, size.height - strokeW)
                    )
                    startAngle += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${total}m",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Logged",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            shares.take(5).forEach { share ->
                val pct = ((share.totalMinutes.toFloat() / total.toFloat()) * 100f).toInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(share.color)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = share.subject,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
