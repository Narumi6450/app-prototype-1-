package com.example

import com.example.data.remote.WmoWeatherMapper
import com.example.model.AqiCategory
import com.example.model.Pm25TrendPoint
import com.example.ui.components.computePm25TrendStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun aqiCategory_mapsPm25ThresholdsAccurately() {
    assertEquals(AqiCategory.GOOD, AqiCategory.fromPm25(12.0))
    assertEquals(AqiCategory.MODERATE, AqiCategory.fromPm25(20.0))
    assertEquals(AqiCategory.SENSITIVE, AqiCategory.fromPm25(32.0))
    assertEquals(AqiCategory.UNHEALTHY, AqiCategory.fromPm25(55.0))
    assertEquals(AqiCategory.VERY_UNHEALTHY, AqiCategory.fromPm25(110.0))
    assertEquals(AqiCategory.HAZARDOUS, AqiCategory.fromPm25(210.0))
  }

  @Test
  fun computePm25TrendStats_calculatesMinAvgMax() {
    assertNull(computePm25TrendStats(emptyList()))

    val points =
      listOf(
        Pm25TrendPoint(1_000L, "08:00", 12.0),
        Pm25TrendPoint(2_000L, "09:00", 24.0),
        Pm25TrendPoint(3_000L, "10:00", 36.0),
      )
    val stats = computePm25TrendStats(points)
    assertNotNull(stats)
    assertEquals(12.0, stats!!.min, 0.001)
    assertEquals(24.0, stats.avg, 0.001)
    assertEquals(36.0, stats.max, 0.001)
  }

  @Test
  fun wmoWeatherMapper_mapsExpectedConditionsAndEmojis() {
    val clear = WmoWeatherMapper.mapCode(0)
    assertEquals("Clear", clear.conditionMain)
    assertEquals("☀️", clear.emoji)

    val partlyCloudy = WmoWeatherMapper.mapCode(2)
    assertEquals("Clouds", partlyCloudy.conditionMain)
    assertEquals("⛅", partlyCloudy.emoji)

    val mist = WmoWeatherMapper.mapCode(45)
    assertEquals("Mist", mist.conditionMain)
    assertEquals("🌫️", mist.emoji)

    val drizzle = WmoWeatherMapper.mapCode(53)
    assertEquals("Drizzle", drizzle.conditionMain)
    assertEquals("🌦️", drizzle.emoji)

    val rain = WmoWeatherMapper.mapCode(61)
    assertEquals("Rain", rain.conditionMain)
    assertEquals("ฝนตก", rain.thaiDescription)
    assertEquals("🌧️", rain.emoji)

    val thunder = WmoWeatherMapper.mapCode(95)
    assertEquals("Thunderstorm", thunder.conditionMain)
    assertEquals("⛈️", thunder.emoji)

    val clearNight = WmoWeatherMapper.mapCode(0, isDay = 0)
    assertEquals("Clear", clearNight.conditionMain)
    assertEquals("🌙", clearNight.emoji)
  }

  @Test
  fun serviceTelemetryState_defaultsToMetricStyleAndBuildsWeatherMetrics() {
    val defaultState = com.example.model.ServiceTelemetryState()
    assertEquals(
      com.example.model.NotificationTemplateStyle.METRIC_STYLE,
      defaultState.notificationStyle,
    )

    val snapshot =
      com.example.model.AirQualitySnapshot(
        locationName = "Chiang Mai",
        areaDetail = "Chiang Mai, Thailand",
        latitude = 18.7883,
        longitude = 98.9853,
        pm25 = 28.4,
        pm10 = 40.0,
        usAqi = 85,
        tempCelsius = 29.6,
        feelsLikeCelsius = 32.0,
        humidity = 78,
        windSpeedMs = 2.5,
        weatherCondition = "Rain",
        weatherDescription = "ฝนตก",
        weatherEmoji = "🌧️",
        forecastSlots =
          listOf(
            com.example.model.ForecastSlot("15:00", 30.0, "ฝนปรอย", 65, "🌦️"),
            com.example.model.ForecastSlot("18:00", 27.0, "ฝนตก", 80, "🌧️"),
            com.example.model.ForecastSlot("21:00", 25.0, "มีเมฆมาก", 30, "☁️"),
          ),
        latencyMs = 120L,
        updatedAtMillis = 1_000L,
        dataSource = "Open-Meteo",
      )

    val liveMetrics =
      com.example.model.ServiceTelemetryState.buildWeatherMetrics(
        snapshot = snapshot,
        displayMode = com.example.model.NotificationDisplayMode.AIR_QUALITY,
      )
    assertEquals(2, liveMetrics.size)
    assertEquals("อุณหภูมิ (°C)", liveMetrics[0].expandedLabel())
    assertEquals("30°", liveMetrics[0].value)
    assertEquals("PM2.5 (µg/m³)", liveMetrics[1].expandedLabel())
    assertEquals("28", liveMetrics[1].value)

    val forecastMetrics =
      com.example.model.ServiceTelemetryState.buildWeatherMetrics(
        snapshot = snapshot,
        displayMode = com.example.model.NotificationDisplayMode.FORECAST,
      )
    assertEquals(2, forecastMetrics.size)
    assertEquals("🌦️ 15:00 (ฝน 65%)", forecastMetrics[0].expandedLabel())
    assertEquals("30°", forecastMetrics[0].value)
    assertEquals("🌧️ 18:00 (ฝน 80%)", forecastMetrics[1].expandedLabel())
    assertEquals("27°", forecastMetrics[1].value)
  }

  @Test
  fun openMeteoUrlBuilder_supportsDefaultAndCustomServerUrls() {
    val defaultWeather =
      com.example.data.remote.OpenMeteoUrlBuilder.buildWeatherRequestUrl(
        serverUrl = com.example.data.remote.OpenMeteoUrlBuilder.DEFAULT_WEATHER_SERVER_URL,
        latitude = 13.7563,
        longitude = 100.5018,
        apiKey = null,
      )
    assertEquals(true, defaultWeather.startsWith("https://api.open-meteo.com/v1/forecast?"))
    assertEquals(true, defaultWeather.contains("latitude=13.7563"))
    assertEquals(true, defaultWeather.contains("weather_code"))

    val customAir =
      com.example.data.remote.OpenMeteoUrlBuilder.buildAirQualityRequestUrl(
        serverUrl = "https://my-open-meteo.example.com",
        latitude = 18.7883,
        longitude = 98.9853,
        apiKey = null,
      )
    assertEquals(true, customAir.startsWith("https://my-open-meteo.example.com/v1/air-quality?"))
    assertEquals(true, customAir.contains("pm2_5"))
  }

  @Test
  fun openMeteoUrlBuilder_handlesMinimalFallbackAndPublicHostStripping() {
    val minimalWeather =
      com.example.data.remote.OpenMeteoUrlBuilder.buildWeatherRequestUrl(
        serverUrl = "https://customer-api.open-meteo.com/v1/?apikey=bad_key",
        latitude = 18.7883,
        longitude = 98.9853,
        apiKey = null,
        minimal = true,
      )
    assertEquals(true, minimalWeather.startsWith("https://api.open-meteo.com/v1/forecast?"))
    assertEquals(false, minimalWeather.contains("apikey="))
    assertEquals(false, minimalWeather.contains("is_day"))
    assertEquals(false, minimalWeather.contains("%2C"))
    assertEquals(true, minimalWeather.contains("temperature_2m,relative_humidity_2m"))

    val minimalAir =
      com.example.data.remote.OpenMeteoUrlBuilder.buildAirQualityRequestUrl(
        serverUrl = "https://customer-air-quality-api.open-meteo.com/v1/air-quality?apikey=bad_key&past_days=1",
        latitude = 18.7883,
        longitude = 98.9853,
        apiKey = null,
        minimal = true,
      )
    assertEquals(true, minimalAir.startsWith("https://air-quality-api.open-meteo.com/v1/air-quality?"))
    assertEquals(false, minimalAir.contains("apikey="))
    assertEquals(false, minimalAir.contains("past_days="))
    assertEquals(false, minimalAir.contains("european_aqi"))
    assertEquals(true, minimalAir.contains("pm2_5,pm10,us_aqi"))
    assertEquals(true, minimalWeather.contains("timezone=Asia%2FBangkok") || minimalWeather.contains("timezone=Asia/Bangkok"))
    assertEquals(true, minimalAir.contains("timezone=Asia%2FBangkok") || minimalAir.contains("timezone=Asia/Bangkok"))
  }

  @Test
  fun thailandRegion_allowsAllThailandAndLiveGpsPins() {
    assertEquals(6, com.example.model.ThailandRegion.PRESET_PINS.size)
    assertEquals(true, com.example.model.ThailandRegion.PRESET_PINS.first().isGps)
    com.example.model.ThailandRegion.PRESET_PINS.forEach { pin ->
      assertEquals(
        true,
        com.example.model.ThailandRegion.isWithinThailand(pin.latitude, pin.longitude),
      )
    }
    // North (Chiang Rai), South (Betong), East (Ubon), West (Kanchanaburi) must all be allowed
    assertEquals(true, com.example.model.ThailandRegion.isWithinThailand(19.9105, 99.8406))
    assertEquals(true, com.example.model.ThailandRegion.isWithinThailand(5.7743, 101.0725))
    assertEquals(true, com.example.model.ThailandRegion.isWithinThailand(15.2287, 104.8564))
    assertEquals(true, com.example.model.ThailandRegion.isWithinThailand(14.0228, 99.5328))

    // Foreign coordinates (Tokyo, Mountain View, Singapore) must be rejected
    assertEquals(false, com.example.model.ThailandRegion.isWithinThailand(35.6762, 139.6503))
    assertEquals(false, com.example.model.ThailandRegion.isWithinThailand(37.4220, -122.084))
    assertEquals(false, com.example.model.ThailandRegion.isWithinThailand(1.3521, 103.8198))

    // Merging a live GPS pin inside Thailand selects index 0 with the live coordinates
    val liveChiangMaiGps =
      com.example.model.LocationPin(
        id = "gps_thailand",
        label = "พิกัดปัจจุบัน (GPS)",
        latitude = 18.7883,
        longitude = 98.9853,
        isGps = true,
      )
    val (pins, activeIdx) = com.example.model.ThailandRegion.mergePinsWithSelection(liveChiangMaiGps)
    assertEquals(0, activeIdx)
    assertEquals(18.7883, pins[0].latitude, 0.0001)
    assertEquals(true, pins[0].isGps)
  }

  @Test
  fun appTimeZone_formatsEpochInGmtPlus7() {
    // 1970-01-01T00:00:00Z is 07:00:00 in GMT+7
    assertEquals("07:00:00", com.example.model.AppTimeZone.formatGmt7(0L, "HH:mm:ss"))
  }
}
