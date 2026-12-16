package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.model.VisualEdge
import com.example.data.model.VisualNode
import kotlin.math.roundToInt

private data class PositionedNode(
    val node: VisualNode,
    val centerX: Float,
    val centerY: Float,
    val widthPx: Float,
    val heightPx: Float
)

@Composable
fun ConceptVisualDiagram(
    nodes: List<VisualNode>,
    edges: List<VisualEdge>,
    modifier: Modifier = Modifier
) {
    if (nodes.isEmpty()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            shape = RoundedCornerShape(20.dp),
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("No visual map nodes yet for this concept.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        return
    }

    var selectedNodeId by remember(nodes) { mutableStateOf(nodes.firstOrNull()?.id) }
    val selectedNode = nodes.firstOrNull { it.id == selectedNodeId } ?: nodes.first()

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val outlineColor = MaterialTheme.colorScheme.outline
    val surfaceColor = MaterialTheme.colorScheme.surface

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountTree,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Interactive Concept Map",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Tap any node",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        val tiers = remember(nodes) {
            listOf(0L, 1L, 2L).map { tier ->
                tier to nodes.filter { it.tier.coerceIn(0L, 2L) == tier }
            }.filter { it.second.isNotEmpty() }
        }

        val diagramHeightDp = when (tiers.size) {
            1 -> 150.dp
            2 -> 250.dp
            else -> 360.dp
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(diagramHeightDp)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .border(1.dp, outlineColor, RoundedCornerShape(22.dp))
        ) {
            val density = LocalDensity.current
            val canvasWidthPx = with(density) { maxWidth.toPx() }
            val canvasHeightPx = with(density) { maxHeight.toPx() }

            val positionedNodes = remember(nodes, canvasWidthPx, canvasHeightPx) {
                val result = mutableListOf<PositionedNode>()
                val tierCount = tiers.size.coerceAtLeast(1)
                val verticalPadding = canvasHeightPx * 0.16f
                val usableHeight = (canvasHeightPx - verticalPadding * 2f).coerceAtLeast(100f)

                tiers.forEachIndexed { tierIdx, (_, tierNodes) ->
                    val y = if (tierCount == 1) {
                        canvasHeightPx / 2f
                    } else {
                        verticalPadding + (usableHeight * tierIdx / (tierCount - 1).toFloat())
                    }
                    val countInTier = tierNodes.size
                    val horizontalPad = canvasWidthPx * 0.06f
                    val usableWidth = (canvasWidthPx - horizontalPad * 2f).coerceAtLeast(120f)
                    val nodeW = (usableWidth / countInTier.coerceAtLeast(1) - 16f)
                        .coerceIn(with(density) { 86.dp.toPx() }, with(density) { 150.dp.toPx() })
                    val nodeH = with(density) { 54.dp.toPx() }

                    tierNodes.forEachIndexed { idx, node ->
                        val x = horizontalPad + usableWidth * ((idx + 0.5f) / countInTier.toFloat())
                        result.add(
                            PositionedNode(
                                node = node,
                                centerX = x,
                                centerY = y,
                                widthPx = nodeW,
                                heightPx = nodeH
                            )
                        )
                    }
                }
                result
            }

            val posById = remember(positionedNodes) {
                positionedNodes.associateBy { it.node.id }
            }

            // Draw bezier connection edges & subtle grid dots
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dotSpacing = 28.dp.toPx()
                var gx = dotSpacing
                while (gx < size.width) {
                    var gy = dotSpacing
                    while (gy < size.height) {
                        drawCircle(
                            color = outlineColor.copy(alpha = 0.35f),
                            radius = 1.5.dp.toPx(),
                            center = Offset(gx, gy)
                        )
                        gy += dotSpacing
                    }
                    gx += dotSpacing
                }

                edges.forEach { edge ->
                    val from = posById[edge.fromId]
                    val to = posById[edge.toId]
                    if (from != null && to != null && from != to) {
                        val isHighlighted = edge.fromId == selectedNodeId || edge.toId == selectedNodeId
                        val lineColor = if (isHighlighted) primaryColor else outlineColor.copy(alpha = 0.85f)
                        val strokeWidth = if (isHighlighted) 3.dp.toPx() else 1.8.dp.toPx()

                        val start = Offset(from.centerX, from.centerY)
                        val end = Offset(to.centerX, to.centerY)
                        val midY = (start.y + end.y) / 2f

                        val path = Path().apply {
                            moveTo(start.x, start.y)
                            cubicTo(
                                start.x, midY,
                                end.x, midY,
                                end.x, end.y
                            )
                        }
                        drawPath(
                            path = path,
                            color = lineColor,
                            style = Stroke(
                                width = strokeWidth,
                                cap = StrokeCap.Round,
                                pathEffect = if (isHighlighted) null else PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                            )
                        )
                        drawCircle(
                            color = lineColor,
                            radius = if (isHighlighted) 4.5.dp.toPx() else 3.dp.toPx(),
                            center = Offset(end.x, end.y - (to.heightPx / 2f).coerceAtMost(24f))
                        )
                    }
                }
            }

            // Render interactive node cards
            positionedNodes.forEach { p ->
                val isSelected = p.node.id == selectedNodeId
                val tierAccent = when (p.node.tier) {
                    0L -> primaryColor
                    1L -> secondaryColor
                    else -> tertiaryColor
                }
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) tierAccent else surfaceColor,
                    label = "nodeBg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                    label = "nodeFg"
                )
                val borderColor = if (isSelected) tierAccent else tierAccent.copy(alpha = 0.45f)
                val widthDp = with(density) { p.widthPx.toDp() }
                val heightDp = with(density) { p.heightPx.toDp() }

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (p.centerX - p.widthPx / 2f).roundToInt(),
                                y = (p.centerY - p.heightPx / 2f).roundToInt()
                            )
                        }
                        .size(width = widthDp, height = heightDp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(bgColor)
                        .border(if (isSelected) 2.dp else 1.2.dp, borderColor, RoundedCornerShape(14.dp))
                        .clickable { selectedNodeId = p.node.id }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = p.node.role.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) Color.White.copy(alpha = 0.85f) else tierAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = p.node.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = contentColor,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Selected Node Detail Card + Connected Relations
        AnimatedVisibility(visible = true) {
            val nodeAccent = when (selectedNode.tier) {
                0L -> primaryColor
                1L -> secondaryColor
                else -> tertiaryColor
            }
            val connectedEdges = edges.filter { it.fromId == selectedNode.id || it.toId == selectedNode.id }
            val nodeLookup = nodes.associateBy { it.id }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, nodeAccent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = nodeAccent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = selectedNode.role,
                                style = MaterialTheme.typography.labelSmall,
                                color = nodeAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = selectedNode.label,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    if (selectedNode.detail.isNotBlank()) {
                        Text(
                            text = selectedNode.detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (connectedEdges.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            connectedEdges.take(4).forEach { edge ->
                                val fromLabel = nodeLookup[edge.fromId]?.label ?: edge.fromId
                                val toLabel = nodeLookup[edge.toId]?.label ?: edge.toId
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(nodeAccent)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "$fromLabel  →  ${edge.relation}  →  $toLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
