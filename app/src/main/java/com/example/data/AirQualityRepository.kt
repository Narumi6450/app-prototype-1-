package com.example.data

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.os.SystemClock
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.remote.OpenMeteoAirQualityApi
import com.example.data.remote.OpenMeteoAirQualityResponse
import com.example.data.remote.OpenMeteoGeocodingApi
import com.example.data.remote.OpenMeteoHourlyAirDto
import com.example.data.remote.OpenMeteoHourlyWeatherDto
import com.example.data.remote.OpenMeteoUrlBuilder
import com.example.data.remote.OpenMeteoWeatherApi
import com.example.data.remote.OpenMeteoWeatherResponse
import com.example.data.remote.WmoWeatherMapper
import com.example.model.AirQualitySnapshot
import com.example.model.ForecastSlot
import com.example.model.LocationPin
import com.example.model.NotificationDisplayMode
import com.example.model.NotificationTemplateStyle
import com.example.model.Pm25TrendPoint
import com.example.model.PollingInterval
import com.example.model.ThailandRegion
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import org.json.JSONObject
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

private val Context.airPulseDataStore by preferencesDataStore(name = "airpulse_settings")

class AirQualityRepository(private val context: Context) {
  private object PrefKeys {
    val PINNED_ID = stringPreferencesKey("pinned_id")
    val PINNED_LAT = doublePreferencesKey("pinned_lat")
    val PINNED_LON = doublePreferencesKey("pinned_lon")
    val PINNED_LABEL = stringPreferencesKey("pinned_label")
    val PINNED_IS_GPS = booleanPreferencesKey("pinned_is_gps")
    val POLLING_INTERVAL = stringPreferencesKey("polling_interval")
    val DISPLAY_MODE = stringPreferencesKey("display_mode")
    val NOTIFICATION_STYLE = stringPreferencesKey("notification_style")
    val WEATHER_SERVER_URL = stringPreferencesKey("weather_server_url")
    val AIR_QUALITY_SERVER_URL = stringPreferencesKey("air_quality_server_url")
  }

  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

  private val okHttpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(7, TimeUnit.SECONDS)
      .readTimeout(7, TimeUnit.SECONDS)
      .writeTimeout(7, TimeUnit.SECONDS)
      .build()

  private val openMeteoWeatherPublicApi: OpenMeteoWeatherApi =
    Retrofit.Builder()
      .baseUrl("https://api.open-meteo.com/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(OpenMeteoWeatherApi::class.java)

  private val openMeteoWeatherCustomerApi: OpenMeteoWeatherApi =
    Retrofit.Builder()
      .baseUrl("https://customer-api.open-meteo.com/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(OpenMeteoWeatherApi::class.java)

  private val openMeteoAirQualityPublicApi: OpenMeteoAirQualityApi =
    Retrofit.Builder()
      .baseUrl("https://air-quality-api.open-meteo.com/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(OpenMeteoAirQualityApi::class.java)

  private val openMeteoAirQualityCustomerApi: OpenMeteoAirQualityApi =
    Retrofit.Builder()
      .baseUrl("https://customer-air-quality-api.open-meteo.com/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(OpenMeteoAirQualityApi::class.java)

  private val openMeteoGeocodingApi: OpenMeteoGeocodingApi =
    Retrofit.Builder()
      .baseUrl("https://geocoding-api.open-meteo.com/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(OpenMeteoGeocodingApi::class.java)

  fun isWeatherKeyConfigured(): Boolean {
    val key = BuildConfig.OPEN_METEO_WEATHER_API_KEY.trim()
    return key.isNotBlank() &&
      !key.startsWith("YOUR_", ignoreCase = true) &&
      !key.equals("null", ignoreCase = true) &&
      !key.equals("none", ignoreCase = true) &&
      !key.contains("placeholder", ignoreCase = true)
  }

  fun isAirQualityKeyConfigured(): Boolean {
    val key = BuildConfig.OPEN_METEO_AIR_QUALITY_API_KEY.trim()
    return key.isNotBlank() &&
      !key.startsWith("YOUR_", ignoreCase = true) &&
      !key.equals("null", ignoreCase = true) &&
      !key.equals("none", ignoreCase = true) &&
      !key.contains("placeholder", ignoreCase = true)
  }

  suspend fun loadPreferences(): PersistedSettings {
    val prefs = context.airPulseDataStore.data.first()
    val savedLat = prefs[PrefKeys.PINNED_LAT]
    val savedLon = prefs[PrefKeys.PINNED_LON]
    val rawLabel = prefs[PrefKeys.PINNED_LABEL] ?: ThailandRegion.DEFAULT_GPS_PIN.label
    val rawId = prefs[PrefKeys.PINNED_ID] ?: ThailandRegion.DEFAULT_GPS_PIN.id
    val savedIsGps = prefs[PrefKeys.PINNED_IS_GPS]
    val resolvedPin =
      if (savedLat != null && savedLon != null && ThailandRegion.isWithinThailand(savedLat, savedLon)) {
        LocationPin(
          id = rawId,
          label = rawLabel,
          latitude = savedLat,
          longitude = savedLon,
          isGps = savedIsGps ?: (rawId == ThailandRegion.DEFAULT_GPS_PIN.id),
        )
      } else {
        ThailandRegion.DEFAULT_GPS_PIN
      }
    val interval =
      prefs[PrefKeys.POLLING_INTERVAL]?.let { name ->
        PollingInterval.entries.firstOrNull { it.name == name }
      } ?: PollingInterval.REALTIME_15S
    val mode =
      prefs[PrefKeys.DISPLAY_MODE]?.let { name ->
        NotificationDisplayMode.entries.firstOrNull { it.name == name }
      } ?: NotificationDisplayMode.AIR_QUALITY
    val style =
      prefs[PrefKeys.NOTIFICATION_STYLE]?.let { name ->
        NotificationTemplateStyle.entries.firstOrNull { it.name == name }
      } ?: NotificationTemplateStyle.METRIC_STYLE
    val weatherServerUrl =
      prefs[PrefKeys.WEATHER_SERVER_URL]?.takeIf { it.isNotBlank() }
        ?: OpenMeteoUrlBuilder.DEFAULT_WEATHER_SERVER_URL
    val airQualityServerUrl =
      prefs[PrefKeys.AIR_QUALITY_SERVER_URL]?.takeIf { it.isNotBlank() }
        ?: OpenMeteoUrlBuilder.DEFAULT_AIR_QUALITY_SERVER_URL
    return PersistedSettings(
      customPin = resolvedPin,
      pollingInterval = interval,
      displayMode = mode,
      notificationStyle = style,
      weatherServerUrl = weatherServerUrl,
      airQualityServerUrl = airQualityServerUrl,
    )
  }

  suspend fun saveCustomPin(pin: LocationPin) {
    if (!ThailandRegion.isWithinThailand(pin.latitude, pin.longitude)) return
    context.airPulseDataStore.edit { prefs ->
      prefs[PrefKeys.PINNED_ID] = pin.id
      prefs[PrefKeys.PINNED_LAT] = pin.latitude
      prefs[PrefKeys.PINNED_LON] = pin.longitude
      prefs[PrefKeys.PINNED_LABEL] = pin.label
      prefs[PrefKeys.PINNED_IS_GPS] = pin.isGps
    }
  }

  suspend fun savePollingInterval(interval: PollingInterval) {
    context.airPulseDataStore.edit { prefs ->
      prefs[PrefKeys.POLLING_INTERVAL] = interval.name
    }
  }

  suspend fun saveDisplayMode(mode: NotificationDisplayMode) {
    context.airPulseDataStore.edit { prefs ->
      prefs[PrefKeys.DISPLAY_MODE] = mode.name
    }
  }

  suspend fun saveNotificationStyle(style: NotificationTemplateStyle) {
    context.airPulseDataStore.edit { prefs ->
      prefs[PrefKeys.NOTIFICATION_STYLE] = style.name
    }
  }

  suspend fun saveServerUrls(weatherServerUrl: String, airQualityServerUrl: String) {
    context.airPulseDataStore.edit { prefs ->
      prefs[PrefKeys.WEATHER_SERVER_URL] = weatherServerUrl
      prefs[PrefKeys.AIR_QUALITY_SERVER_URL] = airQualityServerUrl
    }
  }

  suspend fun geocodeAddress(query: String): Result<LocationPin> =
    withContext(Dispatchers.IO) {
      val trimmedQuery = query.trim()
      if (trimmedQuery.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("กรุณาระบุชื่อสถานที่ในประเทศไทย"))
      }
      runCatching {
        val omResult =
          runCatching {
            openMeteoGeocodingApi.searchLocations(name = trimmedQuery)
              .results
              .firstOrNull { ThailandRegion.isWithinThailand(it.latitude, it.longitude) }
          }.getOrNull()

        if (omResult != null) {
          val label =
            if (!omResult.admin1.isNullOrBlank() && omResult.admin1 != omResult.name) {
              "${omResult.name}, ${omResult.admin1}"
            } else {
              omResult.name.ifBlank { trimmedQuery }
            }
          return@runCatching LocationPin(
            id = "custom_pin",
            label = label,
            latitude = omResult.latitude,
            longitude = omResult.longitude,
            isGps = false,
          )
        }

        val androidMatch = forwardGeocodeAndroid(trimmedQuery)
        if (androidMatch != null &&
          ThailandRegion.isWithinThailand(androidMatch.latitude, androidMatch.longitude)
        ) {
          val label =
            extractAndroidAddressName(androidMatch)
              ?: androidMatch.featureName?.takeIf { it.isNotBlank() }
              ?: trimmedQuery
          return@runCatching LocationPin(
            id = "custom_pin",
            label = label,
            latitude = androidMatch.latitude,
            longitude = androidMatch.longitude,
            isGps = false,
          )
        }

        throw IllegalStateException("ไม่พบสถานที่ \"$trimmedQuery\" ในประเทศไทย")
      }
    }

  suspend fun fetchLiveTelemetry(
    pin: LocationPin,
    weatherServerUrl: String = OpenMeteoUrlBuilder.DEFAULT_WEATHER_SERVER_URL,
    airQualityServerUrl: String = OpenMeteoUrlBuilder.DEFAULT_AIR_QUALITY_SERVER_URL,
  ): Result<AirQualitySnapshot> =
    withContext(Dispatchers.IO) {
      if (!ThailandRegion.isWithinThailand(pin.latitude, pin.longitude)) {
        return@withContext Result.failure(
          IllegalStateException("แสดงข้อมูลเฉพาะพื้นที่ในประเทศไทยเท่านั้น")
        )
      }
      val startMs = SystemClock.elapsedRealtime()
      runCatching {
        coroutineScope {
          val weatherKey =
            BuildConfig.OPEN_METEO_WEATHER_API_KEY.trim().takeIf { isWeatherKeyConfigured() }
          val airQualityKey =
            BuildConfig.OPEN_METEO_AIR_QUALITY_API_KEY.trim().takeIf { isAirQualityKeyConfigured() }

          val weatherDeferred = async {
            fetchWeatherWithFallback(
              serverUrl = weatherServerUrl,
              pin = pin,
              weatherKey = weatherKey,
            )
          }

          val airQualityDeferred = async {
            fetchAirQualityWithFallback(
              serverUrl = airQualityServerUrl,
              pin = pin,
              airQualityKey = airQualityKey,
            )
          }

          val addressDeferred = async {
            if (pin.isGps) {
              reverseGeocodeAndroid(pin.latitude, pin.longitude)
            } else {
              null
            }
          }

          val weather = weatherDeferred.await()
          val airQuality = airQualityDeferred.await()
          val androidAddress = addressDeferred.await()

          val currentWeather = weather.current
          val weatherLabel =
            WmoWeatherMapper.mapCode(
              code = currentWeather?.weatherCode ?: 0,
              isDay = currentWeather?.isDay ?: 1,
            )

          val currentAir = airQuality.current
          val resolvedPm25 = currentAir?.pm25 ?: 0.0
          val omPm10 = currentAir?.pm10 ?: 0.0
          val omUsAqi = currentAir?.usAqi ?: 0

          val resolvedName =
            androidAddress?.let { extractAndroidAddressName(it) }
              ?: pin.label
          val resolvedDetail =
            androidAddress?.getAddressLine(0)
              ?: String.format(Locale.US, "%.4f, %.4f", pin.latitude, pin.longitude)

          val forecastSlots =
            extractUpcomingForecastSlots(
              hourly = weather.hourly,
              currentIso = currentWeather?.time,
            )

          val trendPoints24h =
            extract24HourPm25Trend(
              hourly = airQuality.hourly,
              currentIso = currentAir?.time,
            )

          val latencyMs = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
          val normalizedWeatherUrl =
            OpenMeteoUrlBuilder.normalizeServerInput(
              weatherServerUrl,
              OpenMeteoUrlBuilder.DEFAULT_WEATHER_SERVER_URL,
            )
          val serverHost =
            runCatching { java.net.URI(normalizedWeatherUrl).host }.getOrNull()
              ?.takeIf { it.isNotBlank() }
              ?: "open-meteo"
          val source = "Open-Meteo ($serverHost)"

          AirQualitySnapshot(
            locationName = resolvedName,
            areaDetail = resolvedDetail,
            latitude = pin.latitude,
            longitude = pin.longitude,
            pm25 = resolvedPm25,
            pm10 = omPm10,
            usAqi = omUsAqi,
            tempCelsius = currentWeather?.temperature2m ?: 0.0,
            feelsLikeCelsius = currentWeather?.apparentTemperature ?: 0.0,
            humidity = currentWeather?.relativeHumidity2m ?: 0,
            windSpeedMs = currentWeather?.windSpeed10m ?: 0.0,
            weatherCondition = weatherLabel.conditionMain,
            weatherDescription = weatherLabel.thaiDescription,
            weatherEmoji = weatherLabel.emoji,
            forecastSlots = forecastSlots,
            pm25Trend24h = trendPoints24h,
            latencyMs = latencyMs,
            updatedAtMillis = System.currentTimeMillis(),
            dataSource = source,
          )
        }
      }
    }

  private suspend fun fetchWeatherWithFallback(
    serverUrl: String,
    pin: LocationPin,
    weatherKey: String?,
  ): OpenMeteoWeatherResponse {
    val primaryUrl =
      OpenMeteoUrlBuilder.buildWeatherRequestUrl(
        serverUrl = serverUrl,
        latitude = pin.latitude,
        longitude = pin.longitude,
        apiKey = weatherKey,
        minimal = false,
      )
    try {
      return openMeteoWeatherPublicApi.getWeatherForecastByUrl(primaryUrl)
    } catch (firstError: HttpException) {
      if (firstError.code() !in setOf(400, 401, 403, 404)) {
        throw parseOpenMeteoHttpError("Weather API", firstError)
      }
      var lastError: HttpException = firstError

      if (!weatherKey.isNullOrBlank()) {
        val publicUrl =
          OpenMeteoUrlBuilder.buildWeatherRequestUrl(
            serverUrl = serverUrl,
            latitude = pin.latitude,
            longitude = pin.longitude,
            apiKey = null,
            minimal = false,
          )
        try {
          return openMeteoWeatherPublicApi.getWeatherForecastByUrl(publicUrl)
        } catch (publicError: HttpException) {
          lastError = publicError
          if (publicError.code() !in setOf(400, 404)) {
            throw parseOpenMeteoHttpError("Weather API", publicError)
          }
        }
      }

      val minimalUrl =
        OpenMeteoUrlBuilder.buildWeatherRequestUrl(
          serverUrl = serverUrl,
          latitude = pin.latitude,
          longitude = pin.longitude,
          apiKey = null,
          minimal = true,
        )
      try {
        return openMeteoWeatherPublicApi.getWeatherForecastByUrl(minimalUrl)
      } catch (minimalError: HttpException) {
        lastError = minimalError
        if (minimalError.code() !in setOf(400, 404)) {
          throw parseOpenMeteoHttpError("Weather API", minimalError)
        }
      }

      val normalized =
        OpenMeteoUrlBuilder.normalizeServerInput(
          serverUrl,
          OpenMeteoUrlBuilder.DEFAULT_WEATHER_SERVER_URL,
        )
      if (!normalized.equals(OpenMeteoUrlBuilder.DEFAULT_WEATHER_SERVER_URL, ignoreCase = true)) {
        val defaultUrl =
          OpenMeteoUrlBuilder.buildWeatherRequestUrl(
            serverUrl = OpenMeteoUrlBuilder.DEFAULT_WEATHER_SERVER_URL,
            latitude = pin.latitude,
            longitude = pin.longitude,
            apiKey = null,
            minimal = false,
          )
        try {
          return openMeteoWeatherPublicApi.getWeatherForecastByUrl(defaultUrl)
        } catch (defaultError: HttpException) {
          lastError = defaultError
        }
      }
      throw parseOpenMeteoHttpError("Weather API", lastError)
    }
  }

  private suspend fun fetchAirQualityWithFallback(
    serverUrl: String,
    pin: LocationPin,
    airQualityKey: String?,
  ): OpenMeteoAirQualityResponse {
    val primaryUrl =
      OpenMeteoUrlBuilder.buildAirQualityRequestUrl(
        serverUrl = serverUrl,
        latitude = pin.latitude,
        longitude = pin.longitude,
        apiKey = airQualityKey,
        minimal = false,
      )
    try {
      return openMeteoAirQualityPublicApi.getAirQualityByUrl(primaryUrl)
    } catch (firstError: HttpException) {
      if (firstError.code() !in setOf(400, 401, 403, 404)) {
        throw parseOpenMeteoHttpError("Air Quality API", firstError)
      }
      var lastError: HttpException = firstError

      if (!airQualityKey.isNullOrBlank()) {
        val publicUrl =
          OpenMeteoUrlBuilder.buildAirQualityRequestUrl(
            serverUrl = serverUrl,
            latitude = pin.latitude,
            longitude = pin.longitude,
            apiKey = null,
            minimal = false,
          )
        try {
          return openMeteoAirQualityPublicApi.getAirQualityByUrl(publicUrl)
        } catch (publicError: HttpException) {
          lastError = publicError
          if (publicError.code() !in setOf(400, 404)) {
            throw parseOpenMeteoHttpError("Air Quality API", publicError)
          }
        }
      }

      val minimalUrl =
        OpenMeteoUrlBuilder.buildAirQualityRequestUrl(
          serverUrl = serverUrl,
          latitude = pin.latitude,
          longitude = pin.longitude,
          apiKey = null,
          minimal = true,
        )
      try {
        return openMeteoAirQualityPublicApi.getAirQualityByUrl(minimalUrl)
      } catch (minimalError: HttpException) {
        lastError = minimalError
        if (minimalError.code() !in setOf(400, 404)) {
          throw parseOpenMeteoHttpError("Air Quality API", minimalError)
        }
      }

      val normalized =
        OpenMeteoUrlBuilder.normalizeServerInput(
          serverUrl,
          OpenMeteoUrlBuilder.DEFAULT_AIR_QUALITY_SERVER_URL,
        )
      if (!normalized.equals(OpenMeteoUrlBuilder.DEFAULT_AIR_QUALITY_SERVER_URL, ignoreCase = true)) {
        val defaultUrl =
          OpenMeteoUrlBuilder.buildAirQualityRequestUrl(
            serverUrl = OpenMeteoUrlBuilder.DEFAULT_AIR_QUALITY_SERVER_URL,
            latitude = pin.latitude,
            longitude = pin.longitude,
            apiKey = null,
            minimal = false,
          )
        try {
          return openMeteoAirQualityPublicApi.getAirQualityByUrl(defaultUrl)
        } catch (defaultError: HttpException) {
          lastError = defaultError
        }
      }
      throw parseOpenMeteoHttpError("Air Quality API", lastError)
    }
  }

  private fun parseOpenMeteoHttpError(
    endpointLabel: String,
    exception: HttpException,
  ): IllegalStateException {
    val rawBody = runCatching { exception.response()?.errorBody()?.string() }.getOrNull()
    val reason =
      if (!rawBody.isNullOrBlank()) {
        runCatching { JSONObject(rawBody).optString("reason").takeIf { it.isNotBlank() } }
          .getOrNull()
      } else {
        null
      }
    val detail = reason ?: exception.message() ?: "Bad Request"
    return IllegalStateException("$endpointLabel HTTP ${exception.code()}: $detail", exception)
  }

  private fun extractUpcomingForecastSlots(
    hourly: OpenMeteoHourlyWeatherDto?,
    currentIso: String?,
  ): List<ForecastSlot> {
    if (hourly == null || hourly.time.isEmpty()) return emptyList()
    val currentHourPrefix = currentIso?.take(13) // "YYYY-MM-DDTHH"
    val startIdx =
      if (currentHourPrefix != null) {
        val found = hourly.time.indexOfFirst { it.startsWith(currentHourPrefix) }
        if (found >= 0) found else 0
      } else {
        0
      }

    // Sample +3h, +6h, +9h ahead
    val offsets = listOf(3, 6, 9)
    return offsets.mapNotNull { offset ->
      val idx = startIdx + offset
      if (idx !in hourly.time.indices) return@mapNotNull null
      val iso = hourly.time[idx]
      val timeLabel = iso.substringAfter("T", iso).take(5)
      val temp = hourly.temperature2m.getOrNull(idx) ?: return@mapNotNull null
      val pop = (hourly.precipitationProbability.getOrNull(idx) ?: 0).coerceIn(0, 100)
      val code = hourly.weatherCode.getOrNull(idx) ?: 0
      val slotIsDay = hourly.isDay.getOrNull(idx) ?: 1
      val mapped = WmoWeatherMapper.mapCode(code = code, isDay = slotIsDay)
      ForecastSlot(
        timeLabel = timeLabel,
        tempCelsius = temp,
        condition = mapped.thaiDescription,
        popPercent = pop,
        emoji = mapped.emoji,
      )
    }
  }

  private fun extract24HourPm25Trend(
    hourly: OpenMeteoHourlyAirDto?,
    currentIso: String?,
  ): List<Pm25TrendPoint> {
    if (hourly == null || hourly.time.isEmpty()) return emptyList()
    val isoParser =
      SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("GMT+7")
      }
    val currentHourPrefix = currentIso?.take(13)
    val endIdx =
      if (currentHourPrefix != null) {
        val found = hourly.time.indexOfLast { it.startsWith(currentHourPrefix) }
        if (found >= 0) found else hourly.time.lastIndex
      } else {
        hourly.time.lastIndex
      }

    val startIdx = (endIdx - 23).coerceAtLeast(0)
    val result = mutableListOf<Pm25TrendPoint>()
    for (i in startIdx..endIdx) {
      val iso = hourly.time.getOrNull(i) ?: continue
      val pm25Val = hourly.pm25.getOrNull(i) ?: continue
      val tsMillis = runCatching { isoParser.parse(iso)?.time }.getOrNull() ?: (i * 3_600_000L)
      val label = iso.substringAfter("T", iso).take(5)
      result.add(
        Pm25TrendPoint(
          timestampMillis = tsMillis,
          timeLabel = label,
          pm25 = pm25Val.coerceAtLeast(0.0),
        )
      )
    }
    return result
  }

  private suspend fun reverseGeocodeAndroid(latitude: Double, longitude: Double): Address? =
    withTimeoutOrNull(2_000L) {
      runCatching {
        if (!Geocoder.isPresent()) return@runCatching null
        val thaiLocale = Locale.Builder().setLanguage("th").setRegion("TH").build()
        val geocoder = Geocoder(context, thaiLocale)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          suspendCancellableCoroutine { cont ->
            geocoder.getFromLocation(
              latitude,
              longitude,
              1,
              object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) {
                  if (cont.isActive) cont.resumeWith(Result.success(addresses.firstOrNull()))
                }

                override fun onError(errorMessage: String?) {
                  if (cont.isActive) cont.resumeWith(Result.success(null))
                }
              },
            )
          }
        } else {
          @Suppress("DEPRECATION")
          geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
        }
      }.getOrNull()
    }

  private fun extractAndroidAddressName(address: Address): String? {
    val sub = address.subLocality?.takeIf { it.isNotBlank() }
      ?: address.locality?.takeIf { it.isNotBlank() }
    val admin = address.adminArea?.takeIf { it.isNotBlank() }
    return when {
      sub != null && admin != null && sub != admin -> "$sub, $admin"
      sub != null -> sub
      admin != null -> admin
      else -> null
    }
  }

  private suspend fun forwardGeocodeAndroid(query: String): Address? =
    withTimeoutOrNull(2_500L) {
      runCatching {
        if (!Geocoder.isPresent()) return@runCatching null
        val thaiLocale = Locale.Builder().setLanguage("th").setRegion("TH").build()
        val geocoder = Geocoder(context, thaiLocale)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          suspendCancellableCoroutine { cont ->
            geocoder.getFromLocationName(
              query,
              5,
              object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) {
                  val match =
                    addresses.firstOrNull {
                      ThailandRegion.isWithinThailand(it.latitude, it.longitude)
                    }
                  if (cont.isActive) cont.resumeWith(Result.success(match))
                }

                override fun onError(errorMessage: String?) {
                  if (cont.isActive) cont.resumeWith(Result.success(null))
                }
              },
            )
          }
        } else {
          @Suppress("DEPRECATION")
          geocoder.getFromLocationName(query, 5)?.firstOrNull {
            ThailandRegion.isWithinThailand(it.latitude, it.longitude)
          }
        }
      }.getOrNull()
    }
}

data class PersistedSettings(
  val customPin: LocationPin,
  val pollingInterval: PollingInterval,
  val displayMode: NotificationDisplayMode,
  val notificationStyle: NotificationTemplateStyle,
  val weatherServerUrl: String,
  val airQualityServerUrl: String,
)
