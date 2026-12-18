package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AirQualityRepository
import com.example.data.LocationTracker
import com.example.model.AppTimeZone
import com.example.model.AqiCategory
import com.example.model.LocationPin
import com.example.model.NotificationDisplayMode
import com.example.model.NotificationTemplateStyle
import com.example.model.PollingInterval
import com.example.model.ServiceTelemetryState
import com.example.model.ThailandRegion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.roundToInt

class AirQualityMediaService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private lateinit var repository: AirQualityRepository
  private lateinit var locationTracker: LocationTracker
  private lateinit var notificationManager: NotificationManager
  private lateinit var mediaSession: MediaSessionCompat

  private val refreshSignals = Channel<Unit>(Channel.CONFLATED)
  private var pollingJob: Job? = null

  override fun onCreate() {
    super.onCreate()
    repository = AirQualityRepository(applicationContext)
    locationTracker = LocationTracker(applicationContext)
    notificationManager = getSystemService(NotificationManager::class.java)

    ensureNotificationChannel()
    initMediaSession()

    AirQualityStateHolder.setKeyStatus(
      weatherConfigured = repository.isWeatherKeyConfigured(),
      airQualityConfigured = repository.isAirQualityKeyConfigured(),
    )

    serviceScope.launch {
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
      publishNotification()
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val action = intent?.action ?: ACTION_START
    when (action) {
      ACTION_START -> {
        AirQualityStateHolder.setServiceRunning(true)
        AirQualityStateHolder.setPaused(false)
        promoteToForeground()
        startPollingLoop()
        refreshSignals.trySend(Unit)
      }
      ACTION_REFRESH -> {
        if (!AirQualityStateHolder.state.value.isServiceRunning) {
          AirQualityStateHolder.setServiceRunning(true)
          promoteToForeground()
          startPollingLoop()
        }
        AirQualityStateHolder.setPaused(false)
        refreshSignals.trySend(Unit)
      }
      ACTION_TOGGLE_MODE -> {
        val currentMode = AirQualityStateHolder.state.value.displayMode
        val nextMode =
          if (currentMode == NotificationDisplayMode.AIR_QUALITY) {
            NotificationDisplayMode.FORECAST
          } else {
            NotificationDisplayMode.AIR_QUALITY
          }
        AirQualityStateHolder.setDisplayMode(nextMode)
        serviceScope.launch { repository.saveDisplayMode(nextMode) }
        publishNotification()
      }
      ACTION_NEXT_PIN -> {
        val state = AirQualityStateHolder.state.value
        val nextIndex = (state.activePinIndex + 1) % state.pins.size.coerceAtLeast(1)
        AirQualityStateHolder.setPins(state.pins, activeIndex = nextIndex)
        AirQualityStateHolder.setPaused(false)
        publishNotification()
        refreshSignals.trySend(Unit)
      }
      ACTION_TOGGLE_PAUSE -> {
        val nextPaused = !AirQualityStateHolder.state.value.isPaused
        AirQualityStateHolder.setPaused(nextPaused)
        publishNotification()
        if (!nextPaused) {
          refreshSignals.trySend(Unit)
        }
      }
      ACTION_SET_CUSTOM_PIN -> {
        val lat = intent?.getDoubleExtra(EXTRA_LAT, Double.NaN) ?: Double.NaN
        val lon = intent?.getDoubleExtra(EXTRA_LON, Double.NaN) ?: Double.NaN
        val label = intent?.getStringExtra(EXTRA_LABEL) ?: ThailandRegion.DEFAULT_BANGKOK_PIN.label
        val pinId = intent?.getStringExtra(EXTRA_PIN_ID) ?: "custom_pin"
        if (ThailandRegion.isWithinThailand(lat, lon)) {
          val newPin =
            LocationPin(
              id = pinId,
              label = label,
              latitude = lat,
              longitude = lon,
              isGps = pinId == ThailandRegion.DEFAULT_GPS_PIN.id,
            )
          val (mergedPins, activeIdx) = ThailandRegion.mergePinsWithSelection(newPin)
          AirQualityStateHolder.setPins(mergedPins, activeIndex = activeIdx)
          AirQualityStateHolder.setPaused(false)
          serviceScope.launch { repository.saveCustomPin(newPin) }
          if (!AirQualityStateHolder.state.value.isServiceRunning) {
            AirQualityStateHolder.setServiceRunning(true)
            promoteToForeground()
            startPollingLoop()
          }
          refreshSignals.trySend(Unit)
        } else {
          AirQualityStateHolder.setError("แสดงข้อมูลเฉพาะพื้นที่ในประเทศไทยเท่านั้น")
          publishNotification()
        }
      }
      ACTION_USE_GPS -> {
        serviceScope.launch {
          val coords = locationTracker.getCurrentCoordinates()
          if (coords != null && ThailandRegion.isWithinThailand(coords.latitude, coords.longitude)) {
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
            AirQualityStateHolder.setPaused(false)
            repository.saveCustomPin(gpsPin)
            if (AirQualityStateHolder.state.value.isServiceRunning) {
              promoteToForeground()
              refreshSignals.trySend(Unit)
            }
          } else {
            val (mergedPins, activeIdx) =
              ThailandRegion.mergePinsWithSelection(ThailandRegion.DEFAULT_BANGKOK_PIN)
            AirQualityStateHolder.setPins(mergedPins, activeIndex = activeIdx)
            if (AirQualityStateHolder.state.value.isServiceRunning) {
              promoteToForeground()
              refreshSignals.trySend(Unit)
            }
          }
        }
      }
      ACTION_SET_INTERVAL -> {
        val intervalName = intent?.getStringExtra(EXTRA_INTERVAL)
        val interval =
          PollingInterval.entries.firstOrNull { it.name == intervalName }
            ?: PollingInterval.REALTIME_15S
        AirQualityStateHolder.setPollingInterval(interval)
        serviceScope.launch { repository.savePollingInterval(interval) }
        refreshSignals.trySend(Unit)
      }
      ACTION_SET_NOTIFICATION_STYLE -> {
        val styleName = intent?.getStringExtra(EXTRA_NOTIFICATION_STYLE)
        val style =
          NotificationTemplateStyle.entries.firstOrNull { it.name == styleName }
            ?: NotificationTemplateStyle.METRIC_STYLE
        AirQualityStateHolder.setNotificationStyle(style)
        serviceScope.launch { repository.saveNotificationStyle(style) }
        publishNotification()
      }
      ACTION_SET_SERVER_URLS -> {
        val weatherUrl = intent?.getStringExtra(EXTRA_WEATHER_SERVER_URL)
        val airQualityUrl = intent?.getStringExtra(EXTRA_AIR_QUALITY_SERVER_URL)
        if (!weatherUrl.isNullOrBlank() && !airQualityUrl.isNullOrBlank()) {
          AirQualityStateHolder.setServerUrls(weatherUrl, airQualityUrl)
          serviceScope.launch { repository.saveServerUrls(weatherUrl, airQualityUrl) }
          refreshSignals.trySend(Unit)
        }
      }
      ACTION_STOP -> {
        stopMonitoringService()
        return START_NOT_STICKY
      }
    }

    return START_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    pollingJob?.cancel()
    AirQualityStateHolder.setServiceRunning(false)
    mediaSession.isActive = false
    mediaSession.release()
    serviceScope.cancel()
    super.onDestroy()
  }

  private fun initMediaSession() {
    mediaSession =
      MediaSessionCompat(this, "AirPulseMediaSession").apply {
        setCallback(
          object : MediaSessionCompat.Callback() {
            override fun onCustomAction(action: String?, extras: Bundle?) {
              if (action == ACTION_REFRESH) {
                refreshSignals.trySend(Unit)
              }
            }
          }
        )
        isActive = true
      }
  }

  private fun promoteToForeground() {
    val notification = buildMediaNotification(AirQualityStateHolder.state.value)
    val serviceType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        if (locationTracker.hasLocationPermission()) {
          ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
          ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        }
      } else {
        0
      }

    ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
  }

  private fun startPollingLoop() {
    if (pollingJob?.isActive == true) return
    pollingJob =
      serviceScope.launch {
        while (true) {
          val state = AirQualityStateHolder.state.value
          if (!state.isPaused) {
            fetchAndUpdate()
          }
          val waitMs = AirQualityStateHolder.state.value.pollingInterval.millis
          withTimeoutOrNull(waitMs) { refreshSignals.receive() }
        }
      }
  }

  private suspend fun fetchAndUpdate() {
    AirQualityStateHolder.setLoading(true)
    publishNotification()

    val currentState = AirQualityStateHolder.state.value
    var activePin = currentState.activePin

    if (activePin.isGps && locationTracker.hasLocationPermission()) {
      val coords = locationTracker.getCurrentCoordinates()
      if (coords != null && ThailandRegion.isWithinThailand(coords.latitude, coords.longitude)) {
        val updatedGpsPin =
          activePin.copy(
            id = ThailandRegion.DEFAULT_GPS_PIN.id,
            label = ThailandRegion.DEFAULT_GPS_PIN.label,
            latitude = coords.latitude,
            longitude = coords.longitude,
            isGps = true,
          )
        val (mergedPins, activeIdx) = ThailandRegion.mergePinsWithSelection(updatedGpsPin)
        AirQualityStateHolder.setPins(mergedPins, activeIndex = activeIdx)
        activePin = updatedGpsPin
      }
    }

    if (!ThailandRegion.isWithinThailand(activePin.latitude, activePin.longitude)) {
      activePin = ThailandRegion.DEFAULT_BANGKOK_PIN
      val (mergedPins, activeIdx) = ThailandRegion.mergePinsWithSelection(activePin)
      AirQualityStateHolder.setPins(mergedPins, activeIndex = activeIdx)
    }

    val result =
      repository.fetchLiveTelemetry(
        pin = activePin,
        weatherServerUrl = currentState.weatherServerUrl,
        airQualityServerUrl = currentState.airQualityServerUrl,
      )
    result
      .onSuccess { snapshot ->
        AirQualityStateHolder.setSnapshot(snapshot)
      }
      .onFailure { throwable ->
        AirQualityStateHolder.setError(
          throwable.localizedMessage ?: "ไม่สามารถดึงข้อมูลอากาศและ PM2.5 ได้"
        )
      }
    publishNotification()
  }

  private fun stopMonitoringService() {
    pollingJob?.cancel()
    AirQualityStateHolder.setServiceRunning(false)
    AirQualityStateHolder.setLoading(false)
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun publishNotification() {
    val state = AirQualityStateHolder.state.value
    mediaSession.isActive = false
    if (state.isServiceRunning) {
      notificationManager.notify(NOTIFICATION_ID, buildMediaNotification(state))
    }
  }

  private fun updateMediaSessionMetadataAndState(state: ServiceTelemetryState) {
    val snapshot = state.snapshot

    val title =
      when {
        snapshot == null -> "AirPulse • กำลังเชื่อมต่อข้อมูล..."
        state.displayMode == NotificationDisplayMode.FORECAST ->
          "${snapshot.weatherEmoji} ${snapshot.weatherDescription} ${snapshot.tempCelsius.roundToInt()}°C • PM2.5 ${snapshot.pm25.roundToInt()} µg/m³"
        else ->
          "${snapshot.weatherEmoji} ${snapshot.weatherDescription} ${snapshot.tempCelsius.roundToInt()}°C • PM2.5 ${String.format(Locale.US, "%.0f", snapshot.pm25)} µg/m³"
      }

    val subtitle =
      when {
        snapshot == null -> state.errorMessage ?: state.activePin.label
        state.displayMode == NotificationDisplayMode.FORECAST -> {
          val slotsText =
            snapshot.forecastSlots.joinToString(" | ") {
              "${it.emoji} ${it.timeLabel} ${it.tempCelsius.roundToInt()}°C"
            }
          "${snapshot.locationName} • ${slotsText.ifBlank { snapshot.category.thaiLabel }}"
        }
        else ->
          "${snapshot.locationName} • ${snapshot.category.thaiLabel} • ความชื้น ${snapshot.humidity}%"
      }

    // Omit METADATA_KEY_ALBUM_ART so Android Media Notification has no background artwork image
    val metadata =
      MediaMetadataCompat.Builder()
        .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
        .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, subtitle)
        .putString(
          MediaMetadataCompat.METADATA_KEY_ALBUM,
          snapshot?.dataSource ?: "Open-Meteo",
        )
        .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, -1L)
        .build()

    mediaSession.setMetadata(metadata)

    // Keep actions = 0L and STATE_NONE so Android never renders music playback buttons
    val playbackState =
      PlaybackStateCompat.Builder()
        .setActions(0L)
        .setState(
          PlaybackStateCompat.STATE_NONE,
          PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN,
          0f,
        )
        .build()

    mediaSession.setPlaybackState(playbackState)
  }

  private fun buildMediaNotification(state: ServiceTelemetryState): Notification {
    val snapshot = state.snapshot
    val weatherEmoji = snapshot?.weatherEmoji ?: "⛅"
    val smallEmojiIcon =
      IconCompat.createWithBitmap(
        NotificationArtworkRenderer.renderWeatherEmojiSmallIcon(emoji = weatherEmoji)
      )
    val largeIcon =
      NotificationArtworkRenderer.renderWeatherEmojiLargeIcon(
        emoji = weatherEmoji,
        isPaused = state.isPaused,
      )

    val timeLabel =
      snapshot?.let {
        AppTimeZone.formatGmt7(it.updatedAtMillis, "HH:mm:ss")
      }

    val contentTitle =
      when {
        snapshot == null && state.errorMessage != null -> "AirPulse • ตรวจสอบการตั้งค่า"
        snapshot == null -> "AirPulse • กำลังอัปเดตค่าฝุ่น & อากาศ..."
        state.displayMode == NotificationDisplayMode.FORECAST ->
          "${snapshot.weatherEmoji} ${snapshot.weatherDescription} ${snapshot.tempCelsius.roundToInt()}°C • PM2.5 ${snapshot.pm25.roundToInt()} µg/m³"
        else ->
          "${snapshot.weatherEmoji} ${snapshot.weatherDescription} ${snapshot.tempCelsius.roundToInt()}°C • PM2.5 ${String.format(Locale.US, "%.0f", snapshot.pm25)} µg/m³"
      }

    val contentText =
      when {
        snapshot == null -> state.errorMessage ?: state.activePin.label
        state.displayMode == NotificationDisplayMode.FORECAST -> {
          val slots =
            snapshot.forecastSlots.joinToString("  •  ") { slot ->
              "${slot.emoji} ${slot.timeLabel} ${slot.tempCelsius.roundToInt()}°C (${slot.popPercent}%)"
            }
          slots.ifBlank { "${snapshot.locationName} • ความชื้น ${snapshot.humidity}%" }
        }
        else ->
          "${snapshot.locationName} • ${snapshot.category.thaiLabel} • ความชื้น ${snapshot.humidity}%"
      }

    val subText =
      when {
        state.isPaused -> "Paused • ${state.activePin.label}"
        snapshot != null ->
          "${state.displayMode.label} • ${snapshot.latencyMs}ms • $timeLabel GMT+7"
        else -> "${state.pollingInterval.label} • GMT+7"
      }

    val openAppIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val metricHeaderSubText =
      when {
        state.isPaused -> "หยุดอัปเดตชั่วคราว • ${state.activePin.label}"
        snapshot != null ->
          "${snapshot.weatherEmoji} ${snapshot.weatherDescription} • ${snapshot.locationName} • $timeLabel (GMT+7)"
        else -> "${state.activePin.label} • GMT+7 • กำลังดึงข้อมูลพยากรณ์อากาศ..."
      }

    return when (state.notificationStyle) {
      NotificationTemplateStyle.METRIC_STYLE -> {
        // Set ONLY customContentView (omit customBigContentView) so Android shows all metrics and cannot collapse it
        val fullMetricViews = buildMetricFullRemoteViews(state = state)
        NotificationCompat.Builder(this, CHANNEL_ID)
          .setSmallIcon(smallEmojiIcon)
          .setContentTitle(contentTitle)
          .setContentText(contentText)
          .setSubText(metricHeaderSubText)
          .setLargeIcon(largeIcon)
          .setContentIntent(openAppIntent)
          .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
          .setCategory(NotificationCompat.CATEGORY_STATUS)
          .setOngoing(!state.isPaused)
          .setOnlyAlertOnce(true)
          .setSilent(true)
          .setShowWhen(false)
          .setCustomContentView(fullMetricViews)
          .setStyle(NotificationCompat.DecoratedCustomViewStyle())
          .build()
      }
      NotificationTemplateStyle.FIGMA_CARD -> {
        val collapsedViews =
          buildFigmaCollapsedRemoteViews(
            state = state,
            timeLabel = timeLabel,
            largeIcon = largeIcon,
          )
        val expandedViews =
          buildFigmaExpandedRemoteViews(
            state = state,
            timeLabel = timeLabel,
            largeIcon = largeIcon,
          )
        NotificationCompat.Builder(this, CHANNEL_ID)
          .setSmallIcon(smallEmojiIcon)
          .setContentTitle(contentTitle)
          .setContentText(contentText)
          .setSubText(subText)
          .setLargeIcon(largeIcon)
          .setContentIntent(openAppIntent)
          .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
          .setCategory(NotificationCompat.CATEGORY_STATUS)
          .setOngoing(!state.isPaused)
          .setOnlyAlertOnce(true)
          .setSilent(true)
          .setShowWhen(false)
          .setCustomContentView(collapsedViews)
          .setCustomBigContentView(expandedViews)
          .setStyle(NotificationCompat.DecoratedCustomViewStyle())
          .build()
      }
      NotificationTemplateStyle.MEDIA_STYLE -> {
        val mediaHeaderSubText =
          when {
            state.isPaused -> "หยุดอัปเดตชั่วคราว • ${state.activePin.label}"
            snapshot != null -> "${snapshot.locationName} • $timeLabel GMT+7"
            else -> "${state.activePin.label} • GMT+7"
          }
        // Set ONLY customContentView (omit customBigContentView) so Android always shows the full view and cannot collapse it
        val fullMediaViews =
          buildMediaStyleFullRemoteViews(
            state = state,
            largeIcon = largeIcon,
          )
        NotificationCompat.Builder(this, CHANNEL_ID)
          .setSmallIcon(smallEmojiIcon)
          .setContentTitle(contentTitle)
          .setContentText(contentText)
          .setSubText(mediaHeaderSubText)
          .setContentIntent(openAppIntent)
          .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
          .setCategory(NotificationCompat.CATEGORY_STATUS)
          .setOngoing(!state.isPaused)
          .setOnlyAlertOnce(true)
          .setSilent(true)
          .setShowWhen(false)
          .setCustomContentView(fullMediaViews)
          .setStyle(NotificationCompat.DecoratedCustomViewStyle())
          .build()
      }
    }
  }

  private fun buildMetricFullRemoteViews(
    state: ServiceTelemetryState,
  ): RemoteViews {
    val snapshot = state.snapshot
    val metrics = ServiceTelemetryState.buildWeatherMetrics(snapshot, state.displayMode)
    val category = snapshot?.category ?: AqiCategory.SENSITIVE

    val footerText =
      when {
        snapshot == null -> state.errorMessage ?: "แตะเพื่อเปิดดูรายละเอียดพยากรณ์อากาศในแอป"
        state.displayMode == NotificationDisplayMode.FORECAST ->
          "${category.thaiLabel} • ${category.advice}"
        snapshot.forecastSlots.isNotEmpty() -> {
          val upcoming =
            snapshot.forecastSlots.joinToString("  •  ") { slot ->
              "${slot.emoji} ${slot.timeLabel} ${slot.tempCelsius.roundToInt()}°C (${slot.popPercent}%)"
            }
          "พยากรณ์: $upcoming"
        }
        else ->
          "${category.thaiLabel} • ลม ${String.format(Locale.US, "%.1f", snapshot.windSpeedMs)} m/s • ความชื้น ${snapshot.humidity}%"
      }

    val m1 = metrics.getOrNull(0)
    val m2 = metrics.getOrNull(1)

    return RemoteViews(packageName, R.layout.notification_metric_expanded).apply {
      setTextViewText(R.id.metric_1_label, m1?.expandedLabel() ?: "อุณหภูมิ (°C)")
      setTextViewText(R.id.metric_1_value, m1?.value ?: "--")

      setTextViewText(R.id.metric_2_label, m2?.expandedLabel() ?: "PM2.5 (µg/m³)")
      setTextViewText(R.id.metric_2_value, m2?.value ?: "--")
      val metric2Color =
        if (snapshot != null && state.displayMode == NotificationDisplayMode.AIR_QUALITY) {
          category.colorArgb
        } else {
          0xFF38BDF8.toInt()
        }
      setTextColor(R.id.metric_2_value, metric2Color)

      setTextViewText(R.id.metric_expanded_forecast_footer, footerText)
    }
  }

  private fun buildMediaStyleFullRemoteViews(
    state: ServiceTelemetryState,
    largeIcon: android.graphics.Bitmap,
  ): RemoteViews {
    val snapshot = state.snapshot
    val category = snapshot?.category ?: AqiCategory.SENSITIVE
    val tempStr = if (snapshot != null) "${snapshot.tempCelsius.roundToInt()}°C" else "--°C"
    val conditionStr =
      if (snapshot != null) {
        "${snapshot.weatherDescription.ifBlank { snapshot.weatherCondition }} • ชื้น ${snapshot.humidity}%"
      } else {
        state.errorMessage ?: "กำลังเชื่อมต่อ Open-Meteo..."
      }
    val pm25Str =
      if (snapshot != null) {
        "PM2.5 ${snapshot.pm25.roundToInt()} µg/m³ • ${category.thaiLabel}"
      } else {
        "PM2.5 -- µg/m³"
      }
    val footerStr =
      when {
        snapshot == null -> "แตะเพื่อเปิดดูรายละเอียดในแอป"
        state.displayMode == NotificationDisplayMode.FORECAST && snapshot.forecastSlots.isNotEmpty() -> {
          snapshot.forecastSlots.joinToString(" • ") { slot ->
            "${slot.emoji} ${slot.timeLabel} ${slot.tempCelsius.roundToInt()}°C (${slot.popPercent}%)"
          }
        }
        else -> category.advice
      }

    return RemoteViews(packageName, R.layout.notification_media_style_expanded).apply {
      setTextViewText(R.id.media_expanded_temp, tempStr)
      setTextViewText(R.id.media_expanded_condition, conditionStr)
      setTextViewText(R.id.media_expanded_pm25, pm25Str)
      setTextColor(
        R.id.media_expanded_pm25,
        if (snapshot != null) category.colorArgb else 0xFF38BDF8.toInt(),
      )
      setImageViewBitmap(R.id.media_expanded_weather_icon, largeIcon)
      setTextViewText(R.id.media_expanded_footer, footerStr)
    }
  }

  private fun buildFigmaCollapsedRemoteViews(
    state: ServiceTelemetryState,
    timeLabel: String?,
    largeIcon: android.graphics.Bitmap,
  ): RemoteViews {
    val snapshot = state.snapshot
    val category = snapshot?.category ?: AqiCategory.SENSITIVE

    return RemoteViews(packageName, R.layout.notification_figma_collapsed).apply {
      setImageViewBitmap(R.id.collapsed_weather_icon, largeIcon)
      val titleStr =
        if (snapshot != null) "${snapshot.locationName} • ${snapshot.tempCelsius.roundToInt()}°C"
        else state.activePin.label
      val subStr =
        when {
          state.isPaused -> "หยุดอัปเดตชั่วคราว"
          snapshot != null ->
            "${snapshot.weatherEmoji} ${snapshot.weatherDescription.ifBlank { snapshot.weatherCondition }} • ${timeLabel ?: "ตอนนี้"}"
          else -> state.errorMessage ?: "กำลังอัปเดต..."
        }
      setTextViewText(R.id.collapsed_title, titleStr)
      setTextViewText(R.id.collapsed_subtitle, subStr)

      val pmLabel =
        if (snapshot != null) "PM2.5 ${snapshot.pm25.roundToInt()} µg/m³"
        else "PM2.5 --"
      setTextViewText(R.id.collapsed_pm25_text, pmLabel)
      setTextColor(R.id.collapsed_pm25_text, category.pillTextArgb)
      setInt(R.id.collapsed_pm25_pill, "setBackgroundResource", pillDrawableFor(category))
    }
  }

  private fun buildFigmaExpandedRemoteViews(
    state: ServiceTelemetryState,
    timeLabel: String?,
    largeIcon: android.graphics.Bitmap,
  ): RemoteViews {
    val snapshot = state.snapshot
    val category = snapshot?.category ?: AqiCategory.SENSITIVE

    return RemoteViews(packageName, R.layout.notification_figma_expanded).apply {
      setTextViewText(R.id.expanded_location, snapshot?.locationName ?: state.activePin.label)
      setTextViewText(
        R.id.expanded_time_badge,
        when {
          state.isPaused -> "หยุดชั่วคราว"
          timeLabel != null -> "$timeLabel GMT+7"
          else -> "ซิงค์..."
        },
      )

      setTextViewText(
        R.id.expanded_temp,
        if (snapshot != null) "${snapshot.tempCelsius.roundToInt()}°C" else "--°C",
      )
      setTextViewText(
        R.id.expanded_weather_desc,
        if (snapshot != null) {
          "${snapshot.weatherEmoji} ${snapshot.weatherDescription.ifBlank { snapshot.weatherCondition }} • ความชื้น ${snapshot.humidity}%"
        } else {
          state.errorMessage ?: "⏳ กำลังเชื่อมต่อข้อมูลอากาศ..."
        },
      )
      setImageViewBitmap(R.id.expanded_weather_illustration, largeIcon)

      setInt(R.id.expanded_pm25_box, "setBackgroundResource", pillDrawableFor(category))
      setTextColor(R.id.expanded_box_label, category.pillTextArgb)
      setTextColor(R.id.expanded_aqi_status, category.pillTextArgb)
      setTextColor(R.id.expanded_pm25_value, category.pillTextArgb)
      setTextColor(R.id.expanded_pm25_unit, category.pillTextArgb)

      if (state.displayMode == NotificationDisplayMode.FORECAST && snapshot != null &&
        snapshot.forecastSlots.isNotEmpty()
      ) {
        val nextSlot = snapshot.forecastSlots.first()
        setTextViewText(R.id.expanded_box_label, "พยากรณ์ ${nextSlot.timeLabel}")
        setTextViewText(
          R.id.expanded_aqi_status,
          "● ฝน ${nextSlot.popPercent}% • PM2.5 ${snapshot.pm25.roundToInt()}",
        )
        setTextViewText(R.id.expanded_pm25_value, "${nextSlot.tempCelsius.roundToInt()}°C")
        setTextViewText(R.id.expanded_pm25_unit, "${nextSlot.emoji} ${nextSlot.condition}")
      } else {
        setTextViewText(R.id.expanded_box_label, "PM2.5")
        setTextViewText(R.id.expanded_aqi_status, "● ${category.thaiLabel}")
        setTextViewText(
          R.id.expanded_pm25_value,
          if (snapshot != null) "${snapshot.pm25.roundToInt()}" else "--",
        )
        setTextViewText(R.id.expanded_pm25_unit, "µg/m³")
      }

      setTextViewText(
        R.id.expanded_advice,
        snapshot?.category?.advice ?: "แตะเพื่อเปิดดูรายละเอียดในแอป",
      )
    }
  }

  private fun pillDrawableFor(category: AqiCategory): Int =
    when (category) {
      AqiCategory.GOOD -> R.drawable.bg_pm25_pill_good
      AqiCategory.MODERATE -> R.drawable.bg_pm25_pill_moderate
      AqiCategory.SENSITIVE -> R.drawable.bg_pm25_pill_sensitive
      AqiCategory.UNHEALTHY -> R.drawable.bg_pm25_pill_unhealthy
      AqiCategory.VERY_UNHEALTHY -> R.drawable.bg_pm25_pill_very_unhealthy
      AqiCategory.HAZARDOUS -> R.drawable.bg_pm25_pill_hazardous
    }

  private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
    val intent = Intent(this, AirQualityMediaService::class.java).apply { this.action = action }
    return PendingIntent.getService(
      this,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun ensureNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
          CHANNEL_ID,
          getString(R.string.notification_channel_name),
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = getString(R.string.notification_channel_description)
          lockscreenVisibility = Notification.VISIBILITY_PUBLIC
          setShowBadge(false)
        }
      notificationManager.createNotificationChannel(channel)
    }
  }

  companion object {
    const val CHANNEL_ID = "airpulse_media_telemetry_channel"
    const val NOTIFICATION_ID = 2505

    const val ACTION_START = "com.example.airpulse.ACTION_START"
    const val ACTION_REFRESH = "com.example.airpulse.ACTION_REFRESH"
    const val ACTION_TOGGLE_MODE = "com.example.airpulse.ACTION_TOGGLE_MODE"
    const val ACTION_NEXT_PIN = "com.example.airpulse.ACTION_NEXT_PIN"
    const val ACTION_TOGGLE_PAUSE = "com.example.airpulse.ACTION_TOGGLE_PAUSE"
    const val ACTION_SET_CUSTOM_PIN = "com.example.airpulse.ACTION_SET_CUSTOM_PIN"
    const val ACTION_USE_GPS = "com.example.airpulse.ACTION_USE_GPS"
    const val ACTION_SET_INTERVAL = "com.example.airpulse.ACTION_SET_INTERVAL"
    const val ACTION_SET_NOTIFICATION_STYLE = "com.example.airpulse.ACTION_SET_NOTIFICATION_STYLE"
    const val ACTION_SET_SERVER_URLS = "com.example.airpulse.ACTION_SET_SERVER_URLS"
    const val ACTION_STOP = "com.example.airpulse.ACTION_STOP"

    const val EXTRA_PIN_ID = "extra_pin_id"
    const val EXTRA_LAT = "extra_lat"
    const val EXTRA_LON = "extra_lon"
    const val EXTRA_LABEL = "extra_label"
    const val EXTRA_INTERVAL = "extra_interval"
    const val EXTRA_NOTIFICATION_STYLE = "extra_notification_style"
    const val EXTRA_WEATHER_SERVER_URL = "extra_weather_server_url"
    const val EXTRA_AIR_QUALITY_SERVER_URL = "extra_air_quality_server_url"

    fun dispatchAction(context: Context, action: String, startForeground: Boolean = false) {
      val intent = Intent(context, AirQualityMediaService::class.java).apply { this.action = action }
      if (startForeground) {
        ContextCompat.startForegroundService(context, intent)
      } else {
        context.startService(intent)
      }
    }

    fun updateCustomPin(
      context: Context,
      latitude: Double,
      longitude: Double,
      label: String,
      pinId: String = "custom_pin",
    ) {
      val intent =
        Intent(context, AirQualityMediaService::class.java).apply {
          action = ACTION_SET_CUSTOM_PIN
          putExtra(EXTRA_PIN_ID, pinId)
          putExtra(EXTRA_LAT, latitude)
          putExtra(EXTRA_LON, longitude)
          putExtra(EXTRA_LABEL, label)
        }
      if (AirQualityStateHolder.state.value.isServiceRunning) {
        context.startService(intent)
      } else {
        ContextCompat.startForegroundService(context, intent)
      }
    }

    fun updateInterval(context: Context, interval: PollingInterval) {
      val intent =
        Intent(context, AirQualityMediaService::class.java).apply {
          action = ACTION_SET_INTERVAL
          putExtra(EXTRA_INTERVAL, interval.name)
        }
      context.startService(intent)
    }

    fun updateNotificationStyle(context: Context, style: NotificationTemplateStyle) {
      val intent =
        Intent(context, AirQualityMediaService::class.java).apply {
          action = ACTION_SET_NOTIFICATION_STYLE
          putExtra(EXTRA_NOTIFICATION_STYLE, style.name)
        }
      context.startService(intent)
    }

    fun updateServerUrls(
      context: Context,
      weatherServerUrl: String,
      airQualityServerUrl: String,
    ) {
      val intent =
        Intent(context, AirQualityMediaService::class.java).apply {
          action = ACTION_SET_SERVER_URLS
          putExtra(EXTRA_WEATHER_SERVER_URL, weatherServerUrl)
          putExtra(EXTRA_AIR_QUALITY_SERVER_URL, airQualityServerUrl)
        }
      context.startService(intent)
    }
  }
}
