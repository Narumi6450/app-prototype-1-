package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AirQualityRepository
import com.example.data.LocationTracker
import com.example.data.remote.OpenMeteoUrlBuilder
import com.example.model.LocationPin
import com.example.model.NotificationTemplateStyle
import com.example.model.PollingInterval
import com.example.model.ServiceTelemetryState
import com.example.model.ThailandRegion
import com.example.service.AirQualityMediaService
import com.example.service.AirQualityStateHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext = application.applicationContext
  private val repository = AirQualityRepository(appContext)
  private val locationTracker = LocationTracker(appContext)

  val telemetryState: StateFlow<ServiceTelemetryState> = AirQualityStateHolder.state

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _isSearching = MutableStateFlow(false)
  val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

  private val _searchFeedback = MutableStateFlow<String?>(null)
  val searchFeedback: StateFlow<String?> = _searchFeedback.asStateFlow()

  init {
    AirQualityStateHolder.setKeyStatus(
      weatherConfigured = repository.isWeatherKeyConfigured(),
      airQualityConfigured = repository.isAirQualityKeyConfigured(),
    )

    viewModelScope.launch {
      val settings = repository.loadPreferences()
      val (mergedPins, activeIndex) = ThailandRegion.mergePinsWithSelection(settings.customPin)
      AirQualityStateHolder.setPins(mergedPins, activeIndex = activeIndex)
      AirQualityStateHolder.setPollingInterval(settings.pollingInterval)
      AirQualityStateHolder.setDisplayMode(settings.displayMode)
      AirQualityStateHolder.setNotificationStyle(settings.notificationStyle)
      AirQualityStateHolder.setServerUrls(
        weatherUrl = settings.weatherServerUrl,
        airQualityUrl = settings.airQualityServerUrl,
      )

      // Perform an initial foreground-safe fetch if keys are ready so preview card has data
      if (!AirQualityStateHolder.state.value.isServiceRunning &&
        AirQualityStateHolder.state.value.snapshot == null
      ) {
        fetchPreviewOnce()
      }
    }
  }

  fun onSearchQueryChanged(value: String) {
    _searchQuery.value = value
    _searchFeedback.value = null
  }

  fun startForegroundService() {
    AirQualityMediaService.dispatchAction(
      context = appContext,
      action = AirQualityMediaService.ACTION_START,
      startForeground = true,
    )
  }

  fun stopForegroundService() {
    AirQualityMediaService.dispatchAction(
      context = appContext,
      action = AirQualityMediaService.ACTION_STOP,
      startForeground = false,
    )
  }

  fun refreshNow() {
    if (telemetryState.value.isServiceRunning) {
      AirQualityMediaService.dispatchAction(
        context = appContext,
        action = AirQualityMediaService.ACTION_REFRESH,
      )
    } else {
      viewModelScope.launch { fetchPreviewOnce() }
    }
  }

  fun toggleDisplayMode() {
    if (telemetryState.value.isServiceRunning) {
      AirQualityMediaService.dispatchAction(
        context = appContext,
        action = AirQualityMediaService.ACTION_TOGGLE_MODE,
      )
    } else {
      val nextMode =
        if (telemetryState.value.displayMode == com.example.model.NotificationDisplayMode.AIR_QUALITY) {
          com.example.model.NotificationDisplayMode.FORECAST
        } else {
          com.example.model.NotificationDisplayMode.AIR_QUALITY
        }
      AirQualityStateHolder.setDisplayMode(nextMode)
      viewModelScope.launch { repository.saveDisplayMode(nextMode) }
    }
  }

  fun cycleLocationPin() {
    if (telemetryState.value.isServiceRunning) {
      AirQualityMediaService.dispatchAction(
        context = appContext,
        action = AirQualityMediaService.ACTION_NEXT_PIN,
      )
    } else {
      val state = telemetryState.value
      val nextIndex = (state.activePinIndex + 1) % state.pins.size.coerceAtLeast(1)
      AirQualityStateHolder.setPins(state.pins, activeIndex = nextIndex)
      viewModelScope.launch { fetchPreviewOnce() }
    }
  }

  fun togglePause() {
    if (telemetryState.value.isServiceRunning) {
      AirQualityMediaService.dispatchAction(
        context = appContext,
        action = AirQualityMediaService.ACTION_TOGGLE_PAUSE,
      )
    } else {
      startForegroundService()
    }
  }

  fun selectPollingInterval(interval: PollingInterval) {
    AirQualityStateHolder.setPollingInterval(interval)
    if (telemetryState.value.isServiceRunning) {
      AirQualityMediaService.updateInterval(appContext, interval)
    } else {
      viewModelScope.launch { repository.savePollingInterval(interval) }
    }
  }

  fun selectNotificationStyle(style: NotificationTemplateStyle) {
    AirQualityStateHolder.setNotificationStyle(style)
    if (telemetryState.value.isServiceRunning) {
      AirQualityMediaService.updateNotificationStyle(appContext, style)
    } else {
      viewModelScope.launch { repository.saveNotificationStyle(style) }
    }
  }

  fun selectPresetPin(pin: LocationPin) {
    if (pin.isGps) {
      useCurrentGps()
      return
    }
    if (!ThailandRegion.isWithinThailand(pin.latitude, pin.longitude)) {
      _searchFeedback.value = "แสดงข้อมูลเฉพาะพื้นที่ในประเทศไทยเท่านั้น"
      return
    }
    _searchFeedback.value = null
    if (telemetryState.value.isServiceRunning) {
      AirQualityMediaService.updateCustomPin(
        context = appContext,
        latitude = pin.latitude,
        longitude = pin.longitude,
        label = pin.label,
        pinId = pin.id,
      )
    } else {
      val (mergedPins, activeIdx) = ThailandRegion.mergePinsWithSelection(pin)
      AirQualityStateHolder.setPins(mergedPins, activeIndex = activeIdx)
      viewModelScope.launch {
        repository.saveCustomPin(pin)
        fetchPreviewOnce()
      }
    }
  }

  fun useCurrentGps() {
    viewModelScope.launch {
      val coords = locationTracker.getCurrentCoordinates()
      if (coords == null) {
        _searchFeedback.value = "ไม่พบสัญญาณ GPS ล่าสุด — ใช้พิกัดเริ่มต้นในประเทศไทย"
        val (mergedPins, activeIdx) =
          ThailandRegion.mergePinsWithSelection(ThailandRegion.DEFAULT_GPS_PIN)
        AirQualityStateHolder.setPins(mergedPins, activeIndex = activeIdx)
        if (!telemetryState.value.isServiceRunning) {
          fetchPreviewOnce()
        }
        return@launch
      }
      if (!ThailandRegion.isWithinThailand(coords.latitude, coords.longitude)) {
        _searchFeedback.value =
          "พิกัด GPS ปัจจุบันอยู่นอกประเทศไทย — แสดงข้อมูลในประเทศไทย (กรุงเทพมหานคร)"
        val fallbackPin = ThailandRegion.DEFAULT_BANGKOK_PIN
        val (mergedPins, activeIdx) = ThailandRegion.mergePinsWithSelection(fallbackPin)
        AirQualityStateHolder.setPins(mergedPins, activeIndex = activeIdx)
        if (!telemetryState.value.isServiceRunning) {
          fetchPreviewOnce()
        } else {
          AirQualityMediaService.updateCustomPin(
            context = appContext,
            latitude = fallbackPin.latitude,
            longitude = fallbackPin.longitude,
            label = fallbackPin.label,
            pinId = fallbackPin.id,
          )
        }
        return@launch
      }
      _searchFeedback.value = "อัปเดตตามพิกัดปัจจุบันในประเทศไทยแล้ว"
      val gpsPin =
        LocationPin(
          id = ThailandRegion.DEFAULT_GPS_PIN.id,
          label = ThailandRegion.DEFAULT_GPS_PIN.label,
          latitude = coords.latitude,
          longitude = coords.longitude,
          isGps = true,
        )
      val (mergedPins, activeIdx) = ThailandRegion.mergePinsWithSelection(gpsPin)
      AirQualityStateHolder.setPins(mergedPins, activeIndex = activeIdx)
      repository.saveCustomPin(gpsPin)
      if (telemetryState.value.isServiceRunning) {
        AirQualityMediaService.dispatchAction(
          context = appContext,
          action = AirQualityMediaService.ACTION_USE_GPS,
        )
      } else {
        fetchPreviewOnce()
      }
    }
  }

  fun setCustomPin(latitude: Double, longitude: Double, label: String) {
    if (!ThailandRegion.isWithinThailand(latitude, longitude)) {
      _searchFeedback.value = "เลือกพิกัดได้เฉพาะภายในประเทศไทยเท่านั้น"
      return
    }
    val cleanLabel = label.ifBlank { "ปักหมุดในประเทศไทย" }
    if (telemetryState.value.isServiceRunning) {
      AirQualityMediaService.updateCustomPin(appContext, latitude, longitude, cleanLabel)
    } else {
      val newPin =
        LocationPin(
          id = "custom_pin",
          label = cleanLabel,
          latitude = latitude,
          longitude = longitude,
          isGps = false,
        )
      val (mergedPins, activeIdx) = ThailandRegion.mergePinsWithSelection(newPin)
      AirQualityStateHolder.setPins(mergedPins, activeIndex = activeIdx)
      viewModelScope.launch {
        repository.saveCustomPin(newPin)
        fetchPreviewOnce()
      }
    }
  }

  fun searchAndPinAddress() {
    val query = _searchQuery.value.trim()
    if (query.isBlank()) return

    viewModelScope.launch {
      _isSearching.value = true
      _searchFeedback.value = null
      repository
        .geocodeAddress(query)
        .onSuccess { pin ->
          _isSearching.value = false
          _searchFeedback.value = "ปักหมุด ${pin.label} แล้ว"
          setCustomPin(pin.latitude, pin.longitude, pin.label)
        }
        .onFailure { err ->
          _isSearching.value = false
          _searchFeedback.value = err.localizedMessage ?: "ค้นหาสถานที่ในไทยไม่สำเร็จ"
        }
    }
  }

  fun updateOpenMeteoServerUrls(weatherUrl: String, airQualityUrl: String) {
    val normalizedWeather =
      OpenMeteoUrlBuilder.normalizeServerInput(
        weatherUrl,
        OpenMeteoUrlBuilder.DEFAULT_WEATHER_SERVER_URL,
      )
    val normalizedAir =
      OpenMeteoUrlBuilder.normalizeServerInput(
        airQualityUrl,
        OpenMeteoUrlBuilder.DEFAULT_AIR_QUALITY_SERVER_URL,
      )
    AirQualityStateHolder.setServerUrls(normalizedWeather, normalizedAir)
    if (telemetryState.value.isServiceRunning) {
      AirQualityMediaService.updateServerUrls(appContext, normalizedWeather, normalizedAir)
    } else {
      viewModelScope.launch {
        repository.saveServerUrls(normalizedWeather, normalizedAir)
        fetchPreviewOnce()
      }
    }
  }

  fun resetOpenMeteoServerUrls() {
    updateOpenMeteoServerUrls(
      weatherUrl = OpenMeteoUrlBuilder.DEFAULT_WEATHER_SERVER_URL,
      airQualityUrl = OpenMeteoUrlBuilder.DEFAULT_AIR_QUALITY_SERVER_URL,
    )
  }

  private suspend fun fetchPreviewOnce() {
    AirQualityStateHolder.setLoading(true)
    var pin = telemetryState.value.activePin
    if (pin.isGps && locationTracker.hasLocationPermission()) {
      val coords = locationTracker.getCurrentCoordinates()
      if (coords != null && ThailandRegion.isWithinThailand(coords.latitude, coords.longitude)) {
        pin =
          pin.copy(
            id = ThailandRegion.DEFAULT_GPS_PIN.id,
            label = ThailandRegion.DEFAULT_GPS_PIN.label,
            latitude = coords.latitude,
            longitude = coords.longitude,
            isGps = true,
          )
        val (mergedPins, activeIdx) = ThailandRegion.mergePinsWithSelection(pin)
        AirQualityStateHolder.setPins(mergedPins, activeIndex = activeIdx)
      }
    }
    if (!ThailandRegion.isWithinThailand(pin.latitude, pin.longitude)) {
      pin = ThailandRegion.DEFAULT_BANGKOK_PIN
      val (mergedPins, activeIdx) = ThailandRegion.mergePinsWithSelection(pin)
      AirQualityStateHolder.setPins(mergedPins, activeIndex = activeIdx)
    }
    val currentState = telemetryState.value
    repository
      .fetchLiveTelemetry(
        pin = pin,
        weatherServerUrl = currentState.weatherServerUrl,
        airQualityServerUrl = currentState.airQualityServerUrl,
      )
      .onSuccess { AirQualityStateHolder.setSnapshot(it) }
      .onFailure {
        AirQualityStateHolder.setError(
          it.localizedMessage ?: "ไม่สามารถเชื่อมต่อ Open-Meteo API Server"
        )
      }
  }
}
