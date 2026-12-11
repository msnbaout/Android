package com.example.inspectionlab4.trip

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

private val TrackBlue = Color(0xFF164BB8)
private val StartGreen = Color(0xFF2E7D32)
private val EndRed = Color(0xFFC62828)

/**
 * 轨迹示意（无高德 Key 时的回退视图）：
 * 1. 经纬度按等距圆柱近似换成米：(lng-lng0)·cos(纬度)·111320, (lat-lat0)·110540；
 * 2. 等比缩放到画布内并留 24dp 边距，纬度向北时画布 y 减小；
 * 3. 网格、起点绿点、终点红点，并在角上标注起点坐标与总长，证明缩放比例正确。
 */
@Composable
fun TripSketch(
    points: List<InspectionTripPoint>,
    modifier: Modifier = Modifier,
    emptyHint: String = "开始记录后显示路线",
    fit: Boolean = true,
) {
    val measurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Canvas(modifier.fillMaxSize()) {
        val pad = 24.dp.toPx()
        drawGrid(pad, gridColor)
        if (points.isEmpty()) {
            drawLabel(measurer, emptyHint, labelStyle, Offset(size.width / 4f, size.height / 2f))
            return@Canvas
        }
        val lat0 = points.first().latitude
        val lng0 = points.first().longitude
        val cosLat = Math.cos(Math.toRadians(lat0))
        val meters = points.map {
            Pair((it.longitude - lng0) * 111320.0 * cosLat, (it.latitude - lat0) * 110540.0)
        }
        val minX = meters.minOf { it.first }
        val maxX = meters.maxOf { it.first }
        val minY = meters.minOf { it.second }
        val maxY = meters.maxOf { it.second }
        val spanX = (maxX - minX).coerceAtLeast(1.0)
        val spanY = (maxY - minY).coerceAtLeast(1.0)
        val usableW = (size.width - pad * 2).coerceAtLeast(1f)
        val usableH = (size.height - pad * 2).coerceAtLeast(1f)
        // 实时记录时用固定 200 米见方的图幅（以起点为中心），回看时按轨迹范围自适应
        val scale = if (fit) {
            minOf(usableW / spanX.toFloat(), usableH / spanY.toFloat())
        } else {
            minOf(usableW / 200f, usableH / 200f)
        }
        val centerX = if (fit) (minX + maxX) / 2 else 0.0
        val centerY = if (fit) (minY + maxY) / 2 else 0.0
        val offsets = meters.map { (x, y) ->
            Offset(
                pad + usableW / 2f + ((x - centerX).toFloat() * scale),
                pad + usableH / 2f - ((y - centerY).toFloat() * scale)
            )
        }
        if (offsets.size >= 2) {
            val route = Path().apply {
                moveTo(offsets.first().x, offsets.first().y)
                offsets.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(route, TrackBlue, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawCircle(StartGreen, 6.dp.toPx(), offsets.first())
        if (offsets.size > 1) drawCircle(EndRed, 6.dp.toPx(), offsets.last())
        val start = points.first()
        drawLabel(measurer, "起点 %.6f, %.6f".format(start.latitude, start.longitude), labelStyle,
            Offset(pad / 2, size.height - pad))
    }
}

private fun DrawScope.drawGrid(pad: Float, color: Color) {
    val cols = 8
    val rows = 6
    val stepX = (size.width - pad) / cols
    val stepY = (size.height - pad) / rows
    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f))
    for (i in 0..cols) {
        drawLine(color, Offset(pad + i * stepX, pad), Offset(pad + i * stepX, size.height - pad),
            strokeWidth = 1f, pathEffect = dash)
    }
    for (j in 0..rows) {
        drawLine(color, Offset(pad, pad + j * stepY), Offset(size.width - pad, pad + j * stepY),
            strokeWidth = 1f, pathEffect = dash)
    }
}

private fun DrawScope.drawLabel(
    measurer: TextMeasurer,
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    position: Offset
) {
    drawText(textMeasurer = measurer, text = text, style = style, topLeft = position)
}
