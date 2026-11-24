package com.example.service

import com.example.model.AirQualitySnapshot
import com.example.model.LocationPin
import com.example.model.NotificationDisplayMode
import com.example.model.NotificationTemplateStyle
import com.example.model.PollingInterval
import com.example.model.ServiceTelemetryState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object AirQualityStateHolder {
  private val _state = MutableStateFlow(ServiceTelemetryState())
  val state: StateFlow<ServiceTelemetryState> = _state.asStateFlow()

  fun update(transform: (ServiceTelemetryState) -> ServiceTelemetryState) {
    _state.update(transform)
  }

  fun setKeyStatus(
    weatherConfigured: Boolean,
    airQualityConfigured: Boolean,
  ) {
    _state.update {
      it.copy(
        weatherKeyConfigured = weatherConfigured,
        airQualityKeyConfigured = airQualityConfigured,
      )
    }
  }

  fun setServiceRunning(running: Boolean) {
    _state.update { it.copy(isServiceRunning = running) }
  }

  fun setPaused(paused: Boolean) {
    _state.update { it.copy(isPaused = paused) }
  }

  fun setLoading(loading: Boolean) {
    _state.update { it.copy(isLoading = loading) }
  }

  fun setDisplayMode(mode: NotificationDisplayMode) {
    _state.update { it.copy(displayMode = mode) }
  }

  fun setNotificationStyle(style: NotificationTemplateStyle) {
    _state.update { it.copy(notificationStyle = style) }
  }

  fun setPollingInterval(interval: PollingInterval) {
    _state.update { it.copy(pollingInterval = interval) }
  }

  fun setPins(pins: List<LocationPin>, activeIndex: Int? = null) {
    _state.update { current ->
      val safeIndex =
        (activeIndex ?: current.activePinIndex).coerceIn(0, (pins.size - 1).coerceAtLeast(0))
      current.copy(pins = pins, activePinIndex = safeIndex)
    }
  }

  fun setServerUrls(weatherUrl: String, airQualityUrl: String) {
    _state.update {
      it.copy(
        weatherServerUrl = weatherUrl,
        airQualityServerUrl = airQualityUrl,
      )
    }
  }

  fun setSnapshot(snapshot: AirQualitySnapshot) {
    _state.update { it.copy(snapshot = snapshot, errorMessage = null, isLoading = false) }
  }

  fun setError(message: String) {
    _state.update { it.copy(errorMessage = message, isLoading = false) }
  }
}
