package com.example.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.model.AirQualitySnapshot
import com.example.model.AqiCategory
import com.example.model.NotificationDisplayMode
import kotlin.math.roundToInt

object NotificationArtworkRenderer {
  fun renderWeatherEmojiLargeIcon(
    emoji: String,
    isPaused: Boolean = false,
    sizePx: Int = 192,
  ): Bitmap {
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val displayEmoji = emoji.ifBlank { "⛅" }

    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sizePx * 0.68f
        textAlign = Paint.Align.CENTER
        alpha = if (isPaused) 160 else 255
      }
    val fm = paint.fontMetrics
    val centerX = sizePx / 2f
    val baselineY = (sizePx / 2f) - ((fm.ascent + fm.descent) / 2f)
    canvas.drawText(displayEmoji, centerX, baselineY, paint)
    return bitmap
  }

  fun renderWeatherEmojiSmallIcon(
    emoji: String,
    sizePx: Int = 96,
  ): Bitmap {
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val displayEmoji = emoji.ifBlank { "⛅" }

    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sizePx * 0.78f
        textAlign = Paint.Align.CENTER
      }
    val fm = paint.fontMetrics
    val centerX = sizePx / 2f
    val baselineY = (sizePx / 2f) - ((fm.ascent + fm.descent) / 2f)
    canvas.drawText(displayEmoji, centerX, baselineY, paint)
    return bitmap
  }

  fun renderArtwork(
    snapshot: AirQualitySnapshot?,
    mode: NotificationDisplayMode,
    isPaused: Boolean,
  ): Bitmap =
    renderWeatherEmojiLargeIcon(
      emoji = snapshot?.weatherEmoji ?: "⛅",
      isPaused = isPaused,
    )
}
