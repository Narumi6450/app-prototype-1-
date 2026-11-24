package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AqiCategory
import com.example.model.Pm25TrendPoint
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.StratosphereBorder
import com.example.ui.theme.StratosphereSurface
import com.example.ui.theme.StratosphereSurfaceHigh
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

data class Pm25TrendStats(
  val min: Double,
  val avg: Double,
  val max: Double,
)

fun computePm25TrendStats(points: List<Pm25TrendPoint>): Pm25TrendStats? {
  if (points.isEmpty()) return null
  var minVal = Double.MAX_VALUE
  var maxVal = Double.MIN_VALUE
  var sum = 0.0
  for (point in points) {
    if (point.pm25 < minVal) minVal = point.pm25
    if (point.pm25 > maxVal) maxVal = point.pm25
    sum += point.pm25
  }
  return Pm25TrendStats(
    min = minVal,
    avg = sum / points.size,
    max = maxVal,
  )
}

@Composable
fun Pm25TrendChart(
  points: List<Pm25TrendPoint>,
  isLoading: Boolean,
  modifier: Modifier = Modifier,
) {
  val stats = remember(points) { computePm25TrendStats(points) }
  var selectedIndex by remember(points) { mutableIntStateOf(points.lastIndex) }
  val activeIndex = selectedIndex.coerceIn(-1, points.lastIndex)
  val inspectedPoint = points.getOrNull(activeIndex)

  val lineColor =
    remember(inspectedPoint, stats) {
      val refPm = inspectedPoint?.pm25 ?: stats?.max ?: 12.0
      Color(AqiCategory.fromPm25(refPm).colorArgb)
    }

  Surface(
    modifier = modifier.fillMaxWidth().testTag("pm25_trend_chart_card"),
    shape = RoundedCornerShape(22.dp),
    color = StratosphereSurface,
    border = BorderStroke(1.dp, StratosphereBorder),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header + interactive inspected reading
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.ShowChart,
            contentDescription = null,
            tint = CyanPulse,
            modifier = Modifier.size(18.dp),
          )
          Column {
            Text(
              text = "แนวโน้ม PM2.5 ย้อนหลัง 24 ชม.",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "Open-Meteo Air Quality History (GMT+7)",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        if (inspectedPoint != null) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = StratosphereSurfaceHigh,
            border = BorderStroke(1.dp, lineColor.copy(alpha = 0.5f)),
          ) {
            Text(
              text =
                "${inspectedPoint.timeLabel} • ${
                  String.format(Locale.US, "%.1f", inspectedPoint.pm25)
                } µg",
              style = MaterialTheme.typography.labelMedium,
              color = lineColor,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }
        }
      }

      // Custom Canvas Chart Area
      if (points.isEmpty()) {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(140.dp)
              .testTag("pm25_trend_empty_state"),
          contentAlignment = Alignment.Center,
        ) {
          if (isLoading) {
            CircularProgressIndicator(
              modifier = Modifier.size(24.dp),
              strokeWidth = 2.5.dp,
              color = CyanPulse,
            )
          } else {
            Text(
              text = "ยังไม่มีข้อมูลย้อนหลัง 24 ชม. (กด Refresh เพื่อดึงข้อมูลจาก Open-Meteo)",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        val chartMax = remember(stats) { max(40.0, ((stats?.max ?: 40.0) * 1.18)) }
        val midLabel = (chartMax / 2.0).roundToInt()
        val topLabel = chartMax.roundToInt()

        Row(
          modifier = Modifier.fillMaxWidth().height(156.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Y-Axis labels
          Column(
            modifier = Modifier.height(140.dp).padding(end = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
          ) {
            Text(
              text = "$topLabel",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "$midLabel",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "0",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          // Interactive Trend Line Canvas
          Canvas(
            modifier =
              Modifier.weight(1f)
                .height(148.dp)
                .testTag("pm25_trend_canvas")
                .pointerInput(points) {
                  detectTapGestures { offset ->
                    selectedIndex = nearestPointIndex(offset.x, size.width.toFloat(), points.size)
                  }
                }
                .pointerInput(points) {
                  detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    selectedIndex =
                      nearestPointIndex(change.position.x, size.width.toFloat(), points.size)
                  }
                }
          ) {
            val horizontalPad = 8.dp.toPx()
            val topPad = 10.dp.toPx()
            val bottomPad = 12.dp.toPx()
            val plotWidth = (size.width - horizontalPad * 2f).coerceAtLeast(1f)
            val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

            // Dashed horizontal grid lines (0%, 50%, 100%)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            for (fraction in listOf(0f, 0.5f, 1f)) {
              val y = topPad + plotHeight * fraction
              drawLine(
                color = StratosphereBorder,
                start = Offset(horizontalPad, y),
                end = Offset(horizontalPad + plotWidth, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect,
              )
            }

            // WHO / Thailand 37.5 µg/m³ unhealthy reference threshold line if within scale
            val thresholdPm = 37.5
            if (thresholdPm < chartMax) {
              val thresholdY =
                topPad + plotHeight * (1f - (thresholdPm / chartMax).toFloat().coerceIn(0f, 1f))
              drawLine(
                color = Color(0xFFFB923C).copy(alpha = 0.45f),
                start = Offset(horizontalPad, thresholdY),
                end = Offset(horizontalPad + plotWidth, thresholdY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect,
              )
            }

            // Compute coordinates for each hourly point
            val coords =
              points.mapIndexed { idx, pt ->
                val xFraction =
                  if (points.size == 1) 0.5f
                  else idx.toFloat() / (points.size - 1).toFloat()
                val yFraction = (pt.pm25 / chartMax).toFloat().coerceIn(0f, 1f)
                Offset(
                  x = horizontalPad + plotWidth * xFraction,
                  y = topPad + plotHeight * (1f - yFraction),
                )
              }

            if (coords.size >= 2) {
              val linePath =
                Path().apply {
                  moveTo(coords.first().x, coords.first().y)
                  for (i in 0 until coords.lastIndex) {
                    val p0 = coords[i]
                    val p1 = coords[i + 1]
                    val controlX = (p0.x + p1.x) / 2f
                    cubicTo(controlX, p0.y, controlX, p1.y, p1.x, p1.y)
                  }
                }

              val fillPath =
                Path().apply {
                  addPath(linePath)
                  lineTo(coords.last().x, topPad + plotHeight)
                  lineTo(coords.first().x, topPad + plotHeight)
                  close()
                }

              drawPath(
                path = fillPath,
                brush =
                  Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.34f), Color.Transparent),
                    startY = topPad,
                    endY = topPad + plotHeight,
                  ),
              )

              drawPath(
                path = linePath,
                color = lineColor,
                style =
                  Stroke(
                    width = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                  ),
              )
            }

            // Subtle dots along the trend + highlighted active point
            coords.forEachIndexed { idx, pt ->
              val isSelected = idx == activeIndex
              if (isSelected) {
                drawLine(
                  color = lineColor.copy(alpha = 0.4f),
                  start = Offset(pt.x, topPad),
                  end = Offset(pt.x, topPad + plotHeight),
                  strokeWidth = 1.dp.toPx(),
                )
                drawCircle(
                  color = lineColor.copy(alpha = 0.28f),
                  radius = 9.dp.toPx(),
                  center = pt,
                )
                drawCircle(
                  color = lineColor,
                  radius = 4.5.dp.toPx(),
                  center = pt,
                )
                drawCircle(
                  color = Color.White,
                  radius = 2.dp.toPx(),
                  center = pt,
                )
              } else {
                drawCircle(
                  color = lineColor.copy(alpha = 0.7f),
                  radius = 2.dp.toPx(),
                  center = pt,
                )
              }
            }
          }
        }

        // X-Axis time labels (Start / Mid / Latest)
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 28.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = points.first().timeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (points.size >= 3) {
            Text(
              text = points[points.size / 2].timeLabel,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Text(
            text = points.last().timeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = CyanPulse,
          )
        }

        // Summary Stats (Min / Avg / Peak)
        if (stats != null) {
          Spacer(modifier = Modifier.height(2.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            TrendStatBadge(
              modifier = Modifier.weight(1f),
              label = "Min 24h",
              value = "${String.format(Locale.US, "%.1f", stats.min)} µg",
            )
            TrendStatBadge(
              modifier = Modifier.weight(1f),
              label = "Avg 24h",
              value = "${String.format(Locale.US, "%.1f", stats.avg)} µg",
            )
            TrendStatBadge(
              modifier = Modifier.weight(1f),
              label = "Peak 24h",
              value = "${String.format(Locale.US, "%.1f", stats.max)} µg",
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TrendStatBadge(
  modifier: Modifier = Modifier,
  label: String,
  value: String,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = StratosphereSurfaceHigh,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = value,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

private fun nearestPointIndex(touchX: Float, canvasWidth: Float, count: Int): Int {
  if (count <= 1 || canvasWidth <= 0f) return 0
  val clamped = (touchX / canvasWidth).coerceIn(0f, 1f)
  return (clamped * (count - 1)).roundToInt().coerceIn(0, count - 1)
}
