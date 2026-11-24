package com.example.model

import androidx.annotation.ColorInt

enum class NotificationDisplayMode(val label: String, val thaiLabel: String) {
  AIR_QUALITY("Live PM2.5", "ค่าฝุ่น PM2.5"),
  FORECAST("Forecast", "พยากรณ์อากาศ"),
}

enum class NotificationTemplateStyle(val label: String) {
  METRIC_STYLE("Two Metric AOD"),
  MEDIA_STYLE("MediaStyle"),
  FIGMA_CARD("Compact"),
}

enum class PollingInterval(val millis: Long, val label: String) {
  REALTIME_15S(15_000L, "15s"),
  BALANCED_1M(60_000L, "1m"),
  ECO_5M(300_000L, "5m"),
}

data class LocationPin(
  val id: String,
  val label: String,
  val latitude: Double,
  val longitude: Double,
  val isGps: Boolean = false,
)

data class ForecastSlot(
  val timeLabel: String,
  val tempCelsius: Double,
  val condition: String,
  val popPercent: Int,
  val emoji: String = "⛅",
)

data class Pm25TrendPoint(
  val timestampMillis: Long,
  val timeLabel: String,
  val pm25: Double,
)

enum class AqiCategory(
  val shortLabel: String,
  val thaiLabel: String,
  val advice: String,
  @param:ColorInt val colorArgb: Int,
  @param:ColorInt val pillBgArgb: Int,
  @param:ColorInt val pillTextArgb: Int,
  @param:ColorInt val dotColorArgb: Int,
) {
  GOOD(
    shortLabel = "GOOD",
    thaiLabel = "อากาศดีมาก",
    advice = "ทำกิจกรรมกลางแจ้งได้ตามปกติ",
    colorArgb = 0xFF34D399.toInt(),
    pillBgArgb = 0xFFDCFCE7.toInt(),
    pillTextArgb = 0xFF166534.toInt(),
    dotColorArgb = 0xFF16A34A.toInt(),
  ),
  MODERATE(
    shortLabel = "MOD",
    thaiLabel = "ปานกลาง",
    advice = "กลุ่มเสี่ยงควรลดกิจกรรมกลางแจ้งหนัก",
    colorArgb = 0xFFFBBF24.toInt(),
    pillBgArgb = 0xFFFEF3C7.toInt(),
    pillTextArgb = 0xFF92400E.toInt(),
    dotColorArgb = 0xFFD97706.toInt(),
  ),
  SENSITIVE(
    shortLabel = "USG",
    thaiLabel = "เริ่มมีผลต่อสุขภาพ",
    advice = "สวมหน้ากากเมื่อออกนอกอาคาร",
    colorArgb = 0xFFFB923C.toInt(),
    pillBgArgb = 0xFFFFEDD5.toInt(),
    pillTextArgb = 0xFF8A3C12.toInt(),
    dotColorArgb = 0xFFD95F02.toInt(),
  ),
  UNHEALTHY(
    shortLabel = "HIGH",
    thaiLabel = "มีผลต่อสุขภาพ",
    advice = "งดออกกำลังกายกลางแจ้งและสวมหน้ากาก N95",
    colorArgb = 0xFFF43F5E.toInt(),
    pillBgArgb = 0xFFFFE4E6.toInt(),
    pillTextArgb = 0xFF9F1239.toInt(),
    dotColorArgb = 0xFFE11D48.toInt(),
  ),
  VERY_UNHEALTHY(
    shortLabel = "V.HIGH",
    thaiLabel = "มีผลกระทบสูง",
    advice = "หลีกเลี่ยงการออกนอกอาคาร ปิดหน้าต่างมิดชิด",
    colorArgb = 0xFFC084FC.toInt(),
    pillBgArgb = 0xFFF3E8FF.toInt(),
    pillTextArgb = 0xFF6B21A8.toInt(),
    dotColorArgb = 0xFF9333EA.toInt(),
  ),
  HAZARDOUS(
    shortLabel = "HAZARD",
    thaiLabel = "อันตราย",
    advice = "อยู่ในอาคารที่มีเครื่องฟอกอากาศเท่านั้น",
    colorArgb = 0xFFE11D48.toInt(),
    pillBgArgb = 0xFFFCE7F3.toInt(),
    pillTextArgb = 0xFF831843.toInt(),
    dotColorArgb = 0xFFBE123C.toInt(),
  );

  companion object {
    fun fromPm25(pm25: Double): AqiCategory =
      when {
        pm25 <= 15.0 -> GOOD
        pm25 <= 25.0 -> MODERATE
        pm25 <= 37.5 -> SENSITIVE
        pm25 <= 75.0 -> UNHEALTHY
        pm25 <= 150.0 -> VERY_UNHEALTHY
        else -> HAZARDOUS
      }
  }
}

data class AirQualitySnapshot(
  val locationName: String,
  val areaDetail: String,
  val latitude: Double,
  val longitude: Double,
  val pm25: Double,
  val pm10: Double,
  val usAqi: Int,
  val tempCelsius: Double,
  val feelsLikeCelsius: Double,
  val humidity: Int,
  val windSpeedMs: Double,
  val weatherCondition: String,
  val weatherDescription: String,
  val weatherEmoji: String = "⛅",
  val forecastSlots: List<ForecastSlot>,
  val pm25Trend24h: List<Pm25TrendPoint> = emptyList(),
  val latencyMs: Long,
  val updatedAtMillis: Long,
  val dataSource: String,
) {
  val category: AqiCategory
    get() = AqiCategory.fromPm25(pm25)
}

data class NotificationMetricItem(
  val label: String,
  val value: String,
  val unit: String = "",
) {
  fun expandedLabel(): String = if (unit.isNotBlank()) "$label ($unit)" else label

  fun collapsedSummary(): String = "$label $value"
}

data class ServiceTelemetryState(
  val isServiceRunning: Boolean = false,
  val isPaused: Boolean = false,
  val isLoading: Boolean = false,
  val displayMode: NotificationDisplayMode = NotificationDisplayMode.AIR_QUALITY,
  val notificationStyle: NotificationTemplateStyle = NotificationTemplateStyle.METRIC_STYLE,
  val pollingInterval: PollingInterval = PollingInterval.REALTIME_15S,
  val activePinIndex: Int = 0,
  val pins: List<LocationPin> = defaultPins(),
  val snapshot: AirQualitySnapshot? = null,
  val errorMessage: String? = null,
  val weatherKeyConfigured: Boolean = false,
  val airQualityKeyConfigured: Boolean = false,
  val weatherServerUrl: String = "https://api.open-meteo.com/v1/forecast",
  val airQualityServerUrl: String = "https://air-quality-api.open-meteo.com/v1/air-quality",
) {
  val activePin: LocationPin
    get() = pins.getOrElse(activePinIndex) { pins.first() }

  companion object {
    fun buildWeatherMetrics(
      snapshot: AirQualitySnapshot?,
      displayMode: NotificationDisplayMode,
    ): List<NotificationMetricItem> {
      if (snapshot == null) {
        return listOf(
          NotificationMetricItem("อุณหภูมิ", "--", "°C"),
          NotificationMetricItem("PM2.5", "--", "µg/m³"),
        )
      }
      if (displayMode == NotificationDisplayMode.FORECAST && snapshot.forecastSlots.size >= 2) {
        return snapshot.forecastSlots.take(2).map { slot ->
          NotificationMetricItem(
            label = "${slot.emoji} ${slot.timeLabel}",
            value = "${kotlin.math.round(slot.tempCelsius).toInt()}°",
            unit = "ฝน ${slot.popPercent}%",
          )
        }
      }
      return listOf(
        NotificationMetricItem("อุณหภูมิ", "${kotlin.math.round(snapshot.tempCelsius).toInt()}°", "°C"),
        NotificationMetricItem("PM2.5", "${kotlin.math.round(snapshot.pm25).toInt()}", "µg/m³"),
      )
    }

    fun defaultPins(): List<LocationPin> = ThailandRegion.PRESET_PINS
  }
}

object AppTimeZone {
  private val gmt7TimeZone: java.util.TimeZone = java.util.TimeZone.getTimeZone("GMT+7")

  fun formatGmt7(epochMillis: Long, pattern: String = "HH:mm:ss"): String {
    val formatter =
      java.text.SimpleDateFormat(pattern, java.util.Locale.US).apply {
        timeZone = gmt7TimeZone
      }
    return formatter.format(java.util.Date(epochMillis))
  }
}

object ThailandRegion {
  // Coverage box for Thailand (from Betong ~5.61°N to Mae Sai ~20.46°N, Mae Hong Son ~97.34°E to Ubon ~105.63°E)
  const val MIN_LAT = 5.55
  const val MAX_LAT = 20.50
  const val MIN_LON = 97.30
  const val MAX_LON = 105.65

  val DEFAULT_BANGKOK_PIN =
    LocationPin(
      id = "bangkok",
      label = "กรุงเทพมหานคร",
      latitude = 13.7563,
      longitude = 100.5018,
      isGps = false,
    )

  val DEFAULT_GPS_PIN =
    LocationPin(
      id = "gps_thailand",
      label = "พิกัดปัจจุบัน (GPS)",
      latitude = 13.7563,
      longitude = 100.5018,
      isGps = true,
    )

  val PRESET_PINS: List<LocationPin> =
    listOf(
      DEFAULT_GPS_PIN,
      DEFAULT_BANGKOK_PIN,
      LocationPin(
        id = "chiang_mai",
        label = "เชียงใหม่",
        latitude = 18.7883,
        longitude = 98.9853,
        isGps = false,
      ),
      LocationPin(
        id = "khon_kaen",
        label = "ขอนแก่น",
        latitude = 16.4322,
        longitude = 102.8236,
        isGps = false,
      ),
      LocationPin(
        id = "chonburi",
        label = "ชลบุรี",
        latitude = 13.3611,
        longitude = 100.9847,
        isGps = false,
      ),
      LocationPin(
        id = "phuket",
        label = "ภูเก็ต",
        latitude = 7.8804,
        longitude = 98.3923,
        isGps = false,
      ),
    )

  fun isWithinThailand(latitude: Double, longitude: Double): Boolean {
    if (latitude.isNaN() || longitude.isNaN()) return false
    return latitude in MIN_LAT..MAX_LAT && longitude in MIN_LON..MAX_LON
  }

  fun mergePinsWithSelection(selectedPin: LocationPin?): Pair<List<LocationPin>, Int> {
    if (selectedPin == null || !isWithinThailand(selectedPin.latitude, selectedPin.longitude)) {
      return PRESET_PINS to 0
    }
    if (selectedPin.isGps || selectedPin.id == DEFAULT_GPS_PIN.id) {
      val updated =
        PRESET_PINS.mapIndexed { idx, pin ->
          if (idx == 0) selectedPin.copy(id = DEFAULT_GPS_PIN.id, isGps = true) else pin
        }
      return updated to 0
    }
    val presetIdx =
      PRESET_PINS.indexOfFirst { idxPin ->
        !idxPin.isGps &&
          (idxPin.id == selectedPin.id ||
            (kotlin.math.abs(idxPin.latitude - selectedPin.latitude) < 0.001 &&
              kotlin.math.abs(idxPin.longitude - selectedPin.longitude) < 0.001))
      }
    if (presetIdx >= 0) {
      return PRESET_PINS to presetIdx
    }
    val updated = PRESET_PINS + selectedPin
    return updated to updated.lastIndex
  }
}
