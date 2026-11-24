package com.example.data.remote

import com.squareup.moshi.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import retrofit2.http.GET
import retrofit2.http.Query
import retrofit2.http.Url

interface OpenMeteoWeatherApi {
  @GET("v1/forecast")
  suspend fun getWeatherForecast(
    @Query("latitude") latitude: Double,
    @Query("longitude") longitude: Double,
    @Query("current")
    current: String = "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m",
    @Query("hourly")
    hourly: String = "temperature_2m,precipitation_probability,weather_code,is_day",
    @Query("forecast_days") forecastDays: Int = 2,
    @Query("wind_speed_unit") windSpeedUnit: String = "ms",
    @Query("timezone") timezone: String = OpenMeteoUrlBuilder.BANGKOK_TIMEZONE,
    @Query("apikey") apiKey: String? = null,
  ): OpenMeteoWeatherResponse

  @GET
  suspend fun getWeatherForecastByUrl(@Url url: String): OpenMeteoWeatherResponse
}

interface OpenMeteoAirQualityApi {
  @GET("v1/air-quality")
  suspend fun getAirQuality(
    @Query("latitude") latitude: Double,
    @Query("longitude") longitude: Double,
    @Query("current") current: String = "pm2_5,pm10,us_aqi,european_aqi",
    @Query("hourly") hourly: String = "pm2_5",
    @Query("past_days") pastDays: Int = 1,
    @Query("forecast_days") forecastDays: Int = 1,
    @Query("timezone") timezone: String = OpenMeteoUrlBuilder.BANGKOK_TIMEZONE,
    @Query("apikey") apiKey: String? = null,
  ): OpenMeteoAirQualityResponse

  @GET
  suspend fun getAirQualityByUrl(@Url url: String): OpenMeteoAirQualityResponse
}

interface OpenMeteoGeocodingApi {
  @GET("v1/search")
  suspend fun searchLocations(
    @Query("name") name: String,
    @Query("count") count: Int = 5,
    @Query("language") language: String = "th",
    @Query("countryCode") countryCode: String = "TH",
    @Query("format") format: String = "json",
  ): OpenMeteoGeocodingResponse
}

data class OpenMeteoGeocodingResponse(
  val results: List<OpenMeteoGeocodingResult> = emptyList(),
)

data class OpenMeteoGeocodingResult(
  val name: String = "",
  val latitude: Double = 0.0,
  val longitude: Double = 0.0,
  val admin1: String? = null,
  val admin2: String? = null,
  @Json(name = "country_code") val countryCode: String? = null,
)

data class OpenMeteoWeatherResponse(
  val latitude: Double = 0.0,
  val longitude: Double = 0.0,
  @Json(name = "utc_offset_seconds") val utcOffsetSeconds: Int = 0,
  val current: OpenMeteoCurrentWeatherDto? = null,
  val hourly: OpenMeteoHourlyWeatherDto? = null,
)

data class OpenMeteoCurrentWeatherDto(
  val time: String = "",
  @Json(name = "temperature_2m") val temperature2m: Double = 0.0,
  @Json(name = "relative_humidity_2m") val relativeHumidity2m: Int = 0,
  @Json(name = "apparent_temperature") val apparentTemperature: Double = 0.0,
  @Json(name = "is_day") val isDay: Int = 1,
  @Json(name = "weather_code") val weatherCode: Int = 0,
  @Json(name = "wind_speed_10m") val windSpeed10m: Double = 0.0,
)

data class OpenMeteoHourlyWeatherDto(
  val time: List<String> = emptyList(),
  @Json(name = "temperature_2m") val temperature2m: List<Double?> = emptyList(),
  @Json(name = "precipitation_probability") val precipitationProbability: List<Int?> = emptyList(),
  @Json(name = "weather_code") val weatherCode: List<Int?> = emptyList(),
  @Json(name = "is_day") val isDay: List<Int?> = emptyList(),
)

data class OpenMeteoAirQualityResponse(
  val latitude: Double = 0.0,
  val longitude: Double = 0.0,
  @Json(name = "utc_offset_seconds") val utcOffsetSeconds: Int = 0,
  val current: OpenMeteoCurrentAirDto? = null,
  val hourly: OpenMeteoHourlyAirDto? = null,
)

data class OpenMeteoCurrentAirDto(
  val time: String = "",
  @Json(name = "pm2_5") val pm25: Double? = null,
  val pm10: Double? = null,
  @Json(name = "us_aqi") val usAqi: Int? = null,
  @Json(name = "european_aqi") val europeanAqi: Int? = null,
)

data class OpenMeteoHourlyAirDto(
  val time: List<String> = emptyList(),
  @Json(name = "pm2_5") val pm25: List<Double?> = emptyList(),
)

object WmoWeatherMapper {
  data class WeatherLabel(
    val conditionMain: String,
    val thaiDescription: String,
    val emoji: String,
  )

  fun mapCode(code: Int, isDay: Int = 1): WeatherLabel =
    when (code) {
      0 ->
        if (isDay == 0) WeatherLabel("Clear", "ท้องฟ้าแจ่มใส (กลางคืน)", "🌙")
        else WeatherLabel("Clear", "ท้องฟ้าแจ่มใส", "☀️")
      1 ->
        if (isDay == 0) WeatherLabel("Clear", "โปร่งใส มีเมฆเล็กน้อย", "🌙")
        else WeatherLabel("Clear", "แดดจ้า มีเมฆเล็กน้อย", "🌤️")
      2 ->
        if (isDay == 0) WeatherLabel("Clouds", "มีเมฆบางส่วน", "☁️")
        else WeatherLabel("Clouds", "มีเมฆบางส่วน", "⛅")
      3 -> WeatherLabel("Clouds", "มีเมฆมาก", "☁️")
      45, 48 -> WeatherLabel("Mist", "มีหมอก", "🌫️")
      51, 53, 55, 56, 57 -> WeatherLabel("Drizzle", "ฝนปรอย", "🌦️")
      61, 63, 66, 80, 81 -> WeatherLabel("Rain", "ฝนตก", "🌧️")
      65, 67, 82 -> WeatherLabel("Rain", "ฝนตกหนัก", "🌧️")
      71, 73, 75, 77, 85, 86 -> WeatherLabel("Snow", "หิมะตก", "❄️")
      95, 96, 99 -> WeatherLabel("Thunderstorm", "พายุฝนฟ้าคะนอง", "⛈️")
      else -> WeatherLabel("Clouds", "มีเมฆ", "☁️")
    }

  fun emojiForCondition(conditionMain: String, description: String = ""): String {
    val combined = "$conditionMain $description".lowercase()
    return when {
      combined.contains("thunder") || combined.contains("พายุ") -> "⛈️"
      combined.contains("drizzle") || combined.contains("ปรอย") -> "🌦️"
      combined.contains("rain") || combined.contains("ฝน") -> "🌧️"
      combined.contains("snow") || combined.contains("หิมะ") -> "❄️"
      combined.contains("mist") || combined.contains("fog") || combined.contains("haze") || combined.contains("หมอก") -> "🌫️"
      combined.contains("clear") || combined.contains("แจ่มใส") -> "☀️"
      combined.contains("บางส่วน") -> "⛅"
      combined.contains("cloud") || combined.contains("เมฆ") -> "☁️"
      else -> "🌤️"
    }
  }
}

object OpenMeteoUrlBuilder {
  const val DEFAULT_WEATHER_SERVER_URL = "https://api.open-meteo.com/v1/forecast"
  const val DEFAULT_AIR_QUALITY_SERVER_URL = "https://air-quality-api.open-meteo.com/v1/air-quality"
  const val BANGKOK_TIMEZONE = "Asia/Bangkok"

  fun normalizeServerInput(raw: String, fallback: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return fallback
    return if (trimmed.startsWith("http://", ignoreCase = true) ||
      trimmed.startsWith("https://", ignoreCase = true)
    ) {
      trimmed
    } else {
      "https://$trimmed"
    }
  }

  fun buildWeatherRequestUrl(
    serverUrl: String,
    latitude: Double,
    longitude: Double,
    apiKey: String? = null,
    minimal: Boolean = false,
  ): String {
    val normalized = normalizeServerInput(serverUrl, DEFAULT_WEATHER_SERVER_URL)
    val parsed =
      normalized.toHttpUrlOrNull()
        ?: throw IllegalArgumentException("URL ของ Open-Meteo Weather Server ไม่ถูกต้อง")

    val builder = parsed.newBuilder()
    if (!apiKey.isNullOrBlank() && parsed.host.equals("api.open-meteo.com", ignoreCase = true)) {
      builder.host("customer-api.open-meteo.com")
    } else if (apiKey.isNullOrBlank() &&
      parsed.host.equals("customer-api.open-meteo.com", ignoreCase = true)
    ) {
      builder.host("api.open-meteo.com")
    }
    if (parsed.encodedPath.isBlank() ||
      parsed.encodedPath == "/" ||
      parsed.encodedPath.equals("/v1", ignoreCase = true) ||
      parsed.encodedPath.equals("/v1/", ignoreCase = true)
    ) {
      builder.encodedPath("/v1/forecast")
    }
    builder.setQueryParameter("latitude", latitude.coerceIn(-90.0, 90.0).toString())
    builder.setQueryParameter("longitude", longitude.coerceIn(-180.0, 180.0).toString())

    if (minimal || parsed.queryParameter("current").isNullOrBlank()) {
      val currentFields =
        if (minimal) "temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m"
        else "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m"
      builder.removeAllQueryParameters("current")
      builder.addEncodedQueryParameter("current", currentFields)
    }
    if (minimal || parsed.queryParameter("hourly").isNullOrBlank()) {
      val hourlyFields =
        if (minimal) "temperature_2m,precipitation_probability,weather_code"
        else "temperature_2m,precipitation_probability,weather_code,is_day"
      builder.removeAllQueryParameters("hourly")
      builder.addEncodedQueryParameter("hourly", hourlyFields)
    }
    if (minimal || parsed.queryParameter("forecast_days").isNullOrBlank()) {
      builder.setQueryParameter("forecast_days", "2")
    }
    if (minimal || parsed.queryParameter("wind_speed_unit").isNullOrBlank()) {
      builder.setQueryParameter("wind_speed_unit", "ms")
    }
    builder.setQueryParameter("timezone", BANGKOK_TIMEZONE)
    if (apiKey.isNullOrBlank()) {
      builder.removeAllQueryParameters("apikey")
    } else if (parsed.queryParameter("apikey").isNullOrBlank()) {
      builder.setQueryParameter("apikey", apiKey.trim())
    }
    return builder.build().toString()
  }

  fun buildAirQualityRequestUrl(
    serverUrl: String,
    latitude: Double,
    longitude: Double,
    apiKey: String? = null,
    minimal: Boolean = false,
  ): String {
    val normalized = normalizeServerInput(serverUrl, DEFAULT_AIR_QUALITY_SERVER_URL)
    val parsed =
      normalized.toHttpUrlOrNull()
        ?: throw IllegalArgumentException("URL ของ Open-Meteo Air Quality Server ไม่ถูกต้อง")

    val builder = parsed.newBuilder()
    if (!apiKey.isNullOrBlank() &&
      parsed.host.equals("air-quality-api.open-meteo.com", ignoreCase = true)
    ) {
      builder.host("customer-air-quality-api.open-meteo.com")
    } else if (apiKey.isNullOrBlank() &&
      parsed.host.equals("customer-air-quality-api.open-meteo.com", ignoreCase = true)
    ) {
      builder.host("air-quality-api.open-meteo.com")
    }
    if (parsed.encodedPath.isBlank() ||
      parsed.encodedPath == "/" ||
      parsed.encodedPath.equals("/v1", ignoreCase = true) ||
      parsed.encodedPath.equals("/v1/", ignoreCase = true)
    ) {
      builder.encodedPath("/v1/air-quality")
    }
    builder.setQueryParameter("latitude", latitude.coerceIn(-90.0, 90.0).toString())
    builder.setQueryParameter("longitude", longitude.coerceIn(-180.0, 180.0).toString())

    if (minimal || parsed.queryParameter("current").isNullOrBlank()) {
      val currentFields = if (minimal) "pm2_5,pm10,us_aqi" else "pm2_5,pm10,us_aqi,european_aqi"
      builder.removeAllQueryParameters("current")
      builder.addEncodedQueryParameter("current", currentFields)
    }
    if (minimal || parsed.queryParameter("hourly").isNullOrBlank()) {
      builder.removeAllQueryParameters("hourly")
      builder.addEncodedQueryParameter("hourly", "pm2_5")
    }
    if (!minimal) {
      if (parsed.queryParameter("past_days").isNullOrBlank()) {
        builder.setQueryParameter("past_days", "1")
      }
      if (parsed.queryParameter("forecast_days").isNullOrBlank()) {
        builder.setQueryParameter("forecast_days", "1")
      }
    } else {
      builder.removeAllQueryParameters("past_days")
      builder.removeAllQueryParameters("forecast_days")
    }
    builder.setQueryParameter("timezone", BANGKOK_TIMEZONE)
    if (apiKey.isNullOrBlank()) {
      builder.removeAllQueryParameters("apikey")
    } else if (parsed.queryParameter("apikey").isNullOrBlank()) {
      builder.setQueryParameter("apikey", apiKey.trim())
    }
    return builder.build().toString()
  }
}
