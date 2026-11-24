package com.example.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

object WeatherArtworkRenderer {
  fun renderWeatherBitmap(
    conditionMain: String,
    sizePx: Int = 180,
    description: String = "",
  ): Bitmap {
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val s = sizePx.toFloat()

    val lower = "$conditionMain $description".lowercase()
    val isOvercast = lower.contains("มีเมฆมาก")
    val showRain = lower.contains("rain") || lower.contains("drizzle") || lower.contains("ฝน")
    val showThunder = lower.contains("thunder") || lower.contains("พายุ")
    val showSnow = lower.contains("snow") || lower.contains("หิมะ")
    val showMist =
      lower.contains("mist") || lower.contains("haze") || lower.contains("fog") || lower.contains("smoke") || lower.contains("หมอก")
    val showCloud = !lower.contains("clear") || lower.contains("เล็กน้อย")
    val showSun =
      lower.contains("clear") ||
        (lower.contains("cloud") && !isOvercast && !showRain && !showThunder && !showSnow && !showMist) ||
        lower.contains("drizzle") ||
        lower.contains("ปรอย")

    // Golden sun + pill rays
    if (showSun) {
      val sunCx = if (showCloud) s * 0.43f else s * 0.5f
      val sunCy = if (showCloud) s * 0.34f else s * 0.5f
      val sunRadius = if (showCloud) s * 0.16f else s * 0.21f
      val rayInner = sunRadius + s * 0.055f
      val rayOuter = rayInner + s * 0.075f

      val sunPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFFFBBF24.toInt()
          style = Paint.Style.FILL
        }
      val rayPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFFF59E0B.toInt()
          style = Paint.Style.STROKE
          strokeWidth = s * 0.036f
          strokeCap = Paint.Cap.ROUND
        }

      val rayCount = if (showCloud) 8 else 10
      for (i in 0 until rayCount) {
        val angleRad = Math.toRadians((i * (360.0 / rayCount)) - 90.0)
        val x1 = sunCx + (rayInner * cos(angleRad)).toFloat()
        val y1 = sunCy + (rayInner * sin(angleRad)).toFloat()
        val x2 = sunCx + (rayOuter * cos(angleRad)).toFloat()
        val y2 = sunCy + (rayOuter * sin(angleRad)).toFloat()
        canvas.drawLine(x1, y1, x2, y2, rayPaint)
      }

      canvas.drawCircle(sunCx, sunCy, sunRadius, sunPaint)
    }

    // Soft pastel sky-blue / slate cloud
    if (showCloud) {
      val cloudColor =
        when {
          showThunder -> 0xFF93C5FD.toInt()
          showRain -> 0xFF9CD3F5.toInt()
          isOvercast -> 0xFFCBD5E1.toInt()
          else -> 0xFFBFE2F5.toInt()
        }
      val cloudPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = cloudColor
          style = Paint.Style.FILL
        }

      val baseBottom = if (showRain || showThunder || showMist || showSnow) s * 0.68f else s * 0.78f
      val cloudLeft = s * 0.18f
      val cloudRight = s * 0.86f
      val pillHeight = s * 0.25f

      val baseRect = RectF(cloudLeft, baseBottom - pillHeight, cloudRight, baseBottom)
      canvas.drawRoundRect(baseRect, pillHeight / 2f, pillHeight / 2f, cloudPaint)

      canvas.drawCircle(s * 0.36f, baseBottom - pillHeight * 0.78f, s * 0.145f, cloudPaint)
      canvas.drawCircle(s * 0.56f, baseBottom - pillHeight * 1.02f, s * 0.195f, cloudPaint)
      canvas.drawCircle(s * 0.72f, baseBottom - pillHeight * 0.66f, s * 0.125f, cloudPaint)
    }

    // Raindrops
    if (showRain) {
      val rainPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFF0284C7.toInt()
          strokeWidth = s * 0.044f
          strokeCap = Paint.Cap.ROUND
        }
      for (xFrac in listOf(0.35f, 0.52f, 0.69f)) {
        val x = s * xFrac
        canvas.drawLine(x, s * 0.74f, x - s * 0.045f, s * 0.87f, rainPaint)
      }
    }

    // Snowflakes
    if (showSnow) {
      val snowPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFF7DD3FC.toInt()
          style = Paint.Style.FILL
        }
      for (xFrac in listOf(0.35f, 0.52f, 0.69f)) {
        canvas.drawCircle(s * xFrac, s * 0.81f, s * 0.038f, snowPaint)
      }
    }

    // Lightning bolt
    if (showThunder) {
      val boltPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFFF59E0B.toInt()
          style = Paint.Style.FILL
        }
      val bolt =
        Path().apply {
          moveTo(s * 0.54f, s * 0.65f)
          lineTo(s * 0.44f, s * 0.80f)
          lineTo(s * 0.53f, s * 0.80f)
          lineTo(s * 0.48f, s * 0.94f)
          lineTo(s * 0.63f, s * 0.76f)
          lineTo(s * 0.54f, s * 0.76f)
          close()
        }
      canvas.drawPath(bolt, boltPaint)
    }

    // Mist lines
    if (showMist && !showRain && !showThunder && !showSnow) {
      val mistPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = 0xFF94A3B8.toInt()
          strokeWidth = s * 0.036f
          strokeCap = Paint.Cap.ROUND
        }
      canvas.drawLine(s * 0.26f, s * 0.77f, s * 0.76f, s * 0.77f, mistPaint)
      canvas.drawLine(s * 0.34f, s * 0.86f, s * 0.68f, s * 0.86f, mistPaint)
    }

    return bitmap
  }
}
