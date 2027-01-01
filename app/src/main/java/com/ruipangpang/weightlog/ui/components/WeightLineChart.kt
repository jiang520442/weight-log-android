package com.ruipangpang.weightlog.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruipangpang.weightlog.domain.shortDate
import com.ruipangpang.weightlog.ui.theme.AppColors
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/**
 * 体重折线图：对应桌面端 Chart.js 的配置（线色 #185fa5、面积填充 7% 透明、无图例、
 * 纵轴最多 5 个刻度、横轴最多 8 个刻度自动跳、数据点超过 20 个时不画圆点、y 轴上下留白对齐 0.5）。
 * 自己用 Canvas 画，不引第三方图表库。
 */
@Composable
fun WeightLineChart(
    labels: List<String>,
    values: List<Double>,
    modifier: Modifier = Modifier,
) {
    val tickColor = AppColors.TextMuted.toArgb()
    val gridColor = AppColors.Grid
    val lineColor = AppColors.Primary
    val fillTop = AppColors.Primary.copy(alpha = 0.22f)
    val fillBottom = AppColors.Primary.copy(alpha = 0.01f)

    Canvas(modifier = modifier) {
        val paint = Paint().apply {
            isAntiAlias = true
            color = tickColor
            textSize = 10.sp.toPx()
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val leftPad = 40.dp.toPx()
        val rightPad = 8.dp.toPx()
        val topPad = 8.dp.toPx()
        val bottomPad = 22.dp.toPx()
        val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val gridStroke = 1.dp.toPx()

        if (values.isEmpty()) {
            for (i in 0 until 5) {
                val y = topPad + plotH * i / 4f
                drawLine(gridColor, Offset(leftPad, y), Offset(leftPad + plotW, y), strokeWidth = gridStroke)
            }
            return@Canvas
        }

        val rawMin = values.min()
        val rawMax = values.max()
        val pad = max(0.5, (rawMax - rawMin) * 0.25)
        val yMin = floor((rawMin - pad) * 2) / 2
        val yMax = ceil((rawMax + pad) * 2) / 2
        val range = (yMax - yMin).let { if (it > 0) it else 1.0 }

        // 纵轴 5 个刻度 + 横网格线
        val yTickCount = 5
        for (i in 0 until yTickCount) {
            val value = yMax - (yMax - yMin) * i / (yTickCount - 1)
            val y = topPad + plotH * i / (yTickCount - 1)
            drawLine(gridColor, Offset(leftPad, y), Offset(leftPad + plotW, y), strokeWidth = gridStroke)
            val text = trimNumber(value)
            val textWidth = paint.measureText(text)
            val baseline = y + paint.textSize * 0.35f
            drawContext.canvas.nativeCanvas.drawText(
                text,
                leftPad - 6.dp.toPx() - textWidth,
                baseline,
                paint,
            )
        }

        val n = values.size
        val stepX = if (n > 1) plotW / (n - 1) else 0f
        fun xAt(i: Int): Float = if (n > 1) leftPad + stepX * i else leftPad + plotW / 2f
        fun yAt(i: Int): Float = topPad + ((yMax - values[i]) / range * plotH).toFloat()

        // 横轴最多 8 个日期标签，自动跳
        val maxLabels = 8
        val labelStep = max(1, ceil(n / maxLabels.toDouble()).toInt())
        val indices = if (n <= maxLabels) (0 until n).toList() else (0 until n step labelStep).toList()
        val xBaseline = topPad + plotH + 4.dp.toPx() + paint.textSize
        for (i in indices) {
            val label = shortDate(labels.getOrElse(i) { "" })
            if (label.isEmpty()) continue
            val textWidth = paint.measureText(label)
            val x = (xAt(i) - textWidth / 2f).coerceIn(0f, size.width - textWidth)
            drawContext.canvas.nativeCanvas.drawText(label, x, xBaseline, paint)
        }

        // 折线 + 面积
        if (n >= 2) {
            val linePath = Path()
            val areaPath = Path()
            val tension = 0.25f
            linePath.moveTo(xAt(0), yAt(0))
            areaPath.moveTo(xAt(0), topPad + plotH)
            areaPath.lineTo(xAt(0), yAt(0))
            for (i in 1 until n) {
                val x0 = xAt(i - 1)
                val y0 = yAt(i - 1)
                val x1 = xAt(i)
                val y1 = yAt(i)
                val cx1 = x0 + (x1 - x0) * tension
                val cx2 = x1 - (x1 - x0) * tension
                linePath.cubicTo(cx1, y0, cx2, y1, x1, y1)
                areaPath.cubicTo(cx1, y0, cx2, y1, x1, y1)
            }
            areaPath.lineTo(xAt(n - 1), topPad + plotH)
            areaPath.close()
            drawPath(
                path = areaPath,
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    colors = listOf(fillTop, fillBottom),
                    startY = topPad,
                    endY = topPad + plotH,
                ),
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        // 数据点：超过 20 个就不画圆点，和桌面端一致；最后一个点带白心高亮
        if (n <= 20) {
            for (i in 0 until n) {
                drawCircle(color = lineColor, radius = 2.5.dp.toPx(), center = Offset(xAt(i), yAt(i)))
            }
        }
        drawCircle(color = androidx.compose.ui.graphics.Color.White, radius = 4.5.dp.toPx(), center = Offset(xAt(n - 1), yAt(n - 1)))
        drawCircle(color = lineColor, radius = 4.5.dp.toPx(), center = Offset(xAt(n - 1), yAt(n - 1)), style = Stroke(width = 2.dp.toPx()))
    }
}

private fun trimNumber(value: Double): String {
    val bd = BigDecimal(value.toString()).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros()
    return bd.toPlainString()
}
