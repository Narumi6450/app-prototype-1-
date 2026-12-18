package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.remote.OpenMeteoUrlBuilder
import com.example.model.AppTimeZone
import com.example.model.AqiCategory
import com.example.model.LocationPin
import com.example.model.NotificationDisplayMode
import com.example.model.NotificationTemplateStyle
import com.example.model.PollingInterval
import com.example.model.ServiceTelemetryState
import com.example.model.ThailandRegion
import com.example.ui.components.Pm25TrendChart
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldAir
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.StratosphereBg
import com.example.ui.theme.StratosphereBorder
import com.example.ui.theme.StratosphereSurface
import com.example.ui.theme.StratosphereSurfaceHigh
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun MainScreen(
  state: ServiceTelemetryState,
  searchQuery: String,
  isSearching: Boolean,
  searchFeedback: String?,
  hasNotificationPermission: Boolean,
  hasLocationPermission: Boolean,
  onRequestPermissions: () -> Unit,
  onStartService: () -> Unit,
  onStopService: () -> Unit,
  onRefreshNow: () -> Unit,
  onToggleMode: () -> Unit,
  onCyclePin: () -> Unit,
  onTogglePause: () -> Unit,
  onSelectInterval: (PollingInterval) -> Unit,
  onSelectNotificationStyle: (NotificationTemplateStyle) -> Unit,
  onUseGps: () -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onSubmitSearch: () -> Unit,
  onSelectPin: (LocationPin) -> Unit,
  onUpdateServerUrls: (String, String) -> Unit,
  onResetServerUrls: () -> Unit,
) {
  val focusManager = LocalFocusManager.current

  Scaffold(
    containerColor = StratosphereBg,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(Color(0xFF0A192F), StratosphereBg, Color(0xFF050B14))
            )
          )
          .padding(innerPadding)
    ) {
      Column(
        modifier =
          Modifier.align(Alignment.TopCenter)
            .widthIn(max = 600.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Minimalist Header
        HeaderBar(isServiceRunning = state.isServiceRunning, isPaused = state.isPaused)

        // Open-Meteo Free Tier notice if commercial keys are not set (only subtle informational strip)
        if (!state.weatherKeyConfigured || !state.airQualityKeyConfigured) {
          MissingKeysNotice(
            weatherKeyMissing = !state.weatherKeyConfigured,
            airQualityKeyMissing = !state.airQualityKeyConfigured,
          )
        }

        AnimatedVisibility(visible = !hasNotificationPermission || !hasLocationPermission) {
          PermissionStrip(
            hasNotification = hasNotificationPermission,
            hasLocation = hasLocationPermission,
            onRequestPermissions = onRequestPermissions,
          )
        }

        // Open-Meteo Telemetry Boxes: Weather Icon + Temperature Box + PM2.5 Dust Box
        OpenMeteoTelemetryBoxes(state = state)

        // Live Media Notification Mirror Card
        MediaNotificationMirrorCard(
          state = state,
          onRefreshNow = onRefreshNow,
          onToggleMode = onToggleMode,
        )

        // 24-Hour PM2.5 Trend Line (Open-Meteo Air Quality History)
        Pm25TrendChart(
          points = state.snapshot?.pm25Trend24h.orEmpty(),
          isLoading = state.isLoading,
        )

        // Open-Meteo API URL Server Configuration
        OpenMeteoServerCard(
          state = state,
          onSaveServerUrls = { weatherUrl, airQualityUrl ->
            focusManager.clearFocus()
            onUpdateServerUrls(weatherUrl, airQualityUrl)
          },
          onResetServerUrls = {
            focusManager.clearFocus()
            onResetServerUrls()
          },
        )

        // Foreground Service & Low-Latency Cadence Control
        ForegroundServiceControlCard(
          state = state,
          onStartService = onStartService,
          onStopService = onStopService,
          onSelectInterval = onSelectInterval,
          onSelectNotificationStyle = onSelectNotificationStyle,
        )

        // Location & Pin Selector (Thailand + Live GPS)
        LocationControlsCard(
          state = state,
          searchQuery = searchQuery,
          isSearching = isSearching,
          searchFeedback = searchFeedback,
          onSelectPin = onSelectPin,
          onUseGps = onUseGps,
          onSearchQueryChanged = onSearchQueryChanged,
          onSubmitSearch = {
            focusManager.clearFocus()
            onSubmitSearch()
          },
        )
      }
    }
  }
}

@Composable
private fun HeaderBar(isServiceRunning: Boolean, isPaused: Boolean) {
  val statusColor by
    animateColorAsState(
      targetValue =
        when {
          !isServiceRunning -> MaterialTheme.colorScheme.onSurfaceVariant
          isPaused -> Color(0xFFFBBF24)
          else -> EmeraldAir
        },
      label = "serviceStatusColor",
    )

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Image(
        painter = painterResource(id = R.drawable.ic_airpulse_logo),
        contentDescription = "AirPulse logo",
        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)),
        contentScale = ContentScale.Crop,
      )
      Column {
        Text(
          text = "AirPulse",
          style = MaterialTheme.typography.headlineMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "ประเทศไทย • ตามพิกัดปัจจุบัน (GMT+7)",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Surface(
      shape = RoundedCornerShape(50),
      color = StratosphereSurfaceHigh,
      border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor))
        Text(
          text =
            when {
              !isServiceRunning -> "STANDBY"
              isPaused -> "PAUSED"
              else -> "LIVE FGS"
            },
          style = MaterialTheme.typography.labelSmall,
          color = statusColor,
        )
      }
    }
  }
}

@Composable
private fun MissingKeysNotice(
  weatherKeyMissing: Boolean,
  airQualityKeyMissing: Boolean,
) {
  val openMeteoKeys =
    buildList {
      if (weatherKeyMissing) add("OPEN_METEO_WEATHER_API_KEY (สภาพอากาศ)")
      if (airQualityKeyMissing) add("OPEN_METEO_AIR_QUALITY_API_KEY (ค่าฝุ่น PM2.5)")
    }
  val message =
    "Open-Meteo กำลังใช้ Free Tier (หากใช้ Commercial Key ให้เพิ่ม ${openMeteoKeys.joinToString(" & ")} ใน Secrets)"

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = StratosphereSurfaceHigh,
    border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.35f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Dns,
        contentDescription = null,
        tint = CyanPulse,
      )
      Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun PermissionStrip(
  hasNotification: Boolean,
  hasLocation: Boolean,
  onRequestPermissions: () -> Unit,
) {
  val missingText =
    buildList {
      if (!hasNotification) add("การแจ้งเตือน (Notification)")
      if (!hasLocation) add("ตำแหน่ง (GPS)")
    }.joinToString(" และ ")

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = StratosphereSurfaceHigh,
    border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.4f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.NotificationsActive,
          contentDescription = null,
          tint = CyanPulse,
        )
        Text(
          text = "อนุญาต$missingText เพื่อแสดง Media Notification",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Spacer(modifier = Modifier.width(8.dp))
      FilledTonalButton(
        onClick = onRequestPermissions,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("grant_permissions_button"),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
      ) {
        Text("อนุญาต")
      }
    }
  }
}

@Composable
private fun MediaNotificationMirrorCard(
  state: ServiceTelemetryState,
  onRefreshNow: () -> Unit,
  onToggleMode: () -> Unit,
) {
  val snapshot = state.snapshot
  val category = snapshot?.category ?: AqiCategory.SENSITIVE
  val pillBg = Color(category.pillBgArgb)
  val pillText = Color(category.pillTextArgb)
  val dotColor = Color(category.dotColorArgb)

  val weatherCondition = snapshot?.weatherCondition ?: "Clouds"
  val weatherDescription = snapshot?.weatherDescription ?: ""
  val weatherEmoji = snapshot?.weatherEmoji ?: "⛅"

  val isAodMetricStyle = state.notificationStyle == NotificationTemplateStyle.METRIC_STYLE
  val isMediaStyle = state.notificationStyle == NotificationTemplateStyle.MEDIA_STYLE
  val cardContainerColor = if (isAodMetricStyle) Color(0xFF090D12) else StratosphereSurface
  val cardBorderColor = if (isAodMetricStyle) Color(0xFF232E3E) else StratosphereBorder

  // Clean Notification preview (no background image, weather emoji as largeIcon, zero playback buttons)
  Surface(
    modifier = Modifier.fillMaxWidth().testTag("figma_notification_card"),
    shape = RoundedCornerShape(24.dp),
    color = cardContainerColor,
    border = BorderStroke(1.dp, cardBorderColor),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Top Header Row: Weather Emoji Icon + App + Location + Freshness
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = weatherEmoji,
            fontSize = 18.sp,
            modifier = Modifier.testTag("notif_header_weather_emoji"),
          )
          Text(
            text = "AirPulse • ${snapshot?.locationName ?: state.activePin.label}",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = if (isAodMetricStyle) Color(0xFFE2E8F0) else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        if (state.isLoading) {
          CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            strokeWidth = 2.dp,
            color = CyanPulse,
          )
        } else {
          Text(
            text =
              when {
                state.isPaused -> "หยุดชั่วคราว"
                snapshot != null -> "${AppTimeZone.formatGmt7(snapshot.updatedAtMillis, "HH:mm")} GMT+7"
                isAodMetricStyle -> "AOD • GMT+7"
                else -> "${state.pollingInterval.label} • GMT+7"
              },
            style = MaterialTheme.typography.bodySmall,
            color = if (isAodMetricStyle) Color(0xFF64748B) else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (isAodMetricStyle) {
        val metrics =
          ServiceTelemetryState.buildWeatherMetrics(
            snapshot = snapshot,
            displayMode = state.displayMode,
          )
        val forecastFooter =
          when {
            snapshot == null -> "พร้อมดึงข้อมูลพยากรณ์อากาศ 3–9 ชม. และ PM2.5"
            state.displayMode == NotificationDisplayMode.FORECAST ->
              "${category.thaiLabel} • ${category.advice}"
            snapshot.forecastSlots.isNotEmpty() -> {
              val upcoming =
                snapshot.forecastSlots.joinToString(" • ") { slot ->
                  "${slot.emoji} ${slot.timeLabel} ${slot.tempCelsius.roundToInt()}°C (${slot.popPercent}%)"
                }
              "พยากรณ์: $upcoming"
            }
            else -> "ลม ${String.format(Locale.US, "%.1f", snapshot.windSpeedMs)} m/s • ความชื้น ${snapshot.humidity}%"
          }

        // Two Metric AOD Header + Weather Emoji LargeIcon
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text =
                if (snapshot != null) "$weatherEmoji ${weatherDescription.ifBlank { weatherCondition }}"
                else "⛅ กำลังเตรียมพยากรณ์อากาศ",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = Color(0xFFF8FAFC),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                if (snapshot != null) {
                  "Two Metric AOD • ${category.thaiLabel}"
                } else {
                  state.errorMessage ?: "Two Metric AOD Weather Forecast"
                },
              style = MaterialTheme.typography.bodySmall,
              color = Color(0xFF94A3B8),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(modifier = Modifier.width(10.dp))
          Box(
            modifier = Modifier.size(76.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(text = weatherEmoji, fontSize = 56.sp)
          }
        }

        // 2 Equal-Width AOD Metric Tiles (Android Two Metric AOD layout)
        Row(
          modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max).testTag("metric_style_tiles_row"),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          metrics.forEachIndexed { index, metric ->
            val valueColor =
              when {
                index == 1 && snapshot != null &&
                  state.displayMode == NotificationDisplayMode.AIR_QUALITY ->
                  Color(category.colorArgb)
                index == 1 && state.displayMode == NotificationDisplayMode.FORECAST ->
                  Color(0xFF38BDF8)
                else -> Color(0xFFF8FAFC)
              }
            Surface(
              modifier = Modifier.weight(1f).fillMaxHeight(),
              shape = RoundedCornerShape(16.dp),
              color = Color(0xFF0F141B),
              border = BorderStroke(1.dp, Color(0xFF334155)),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = metric.expandedLabel(),
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  color = Color(0xFFCBD5E1),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = metric.value,
                  fontFamily = SpaceGroteskFamily,
                  fontWeight = FontWeight.Bold,
                  fontSize = 34.sp,
                  lineHeight = 38.sp,
                  color = valueColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }

        // Forecast Timeline Footer
        Text(
          text = forecastFooter,
          style = MaterialTheme.typography.bodyMedium,
          color = Color(0xFFCBD5E1),
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      } else if (isMediaStyle) {
        // Clean MediaStyle Preview: no background artwork image + large prominent weather icon
        Row(
          modifier = Modifier.fillMaxWidth().testTag("media_style_preview_row"),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = if (snapshot != null) "${snapshot.tempCelsius.roundToInt()}°C" else "--°C",
              fontFamily = SpaceGroteskFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 42.sp,
              lineHeight = 46.sp,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text =
                if (snapshot != null) {
                  "${weatherDescription.ifBlank { weatherCondition }} • ความชื้น ${snapshot.humidity}%"
                } else {
                  state.errorMessage ?: "พร้อมอัปเดตสภาพอากาศและ PM2.5"
                },
              style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                if (snapshot != null) {
                  "PM2.5 ${snapshot.pm25.roundToInt()} µg/m³ • ${category.thaiLabel}"
                } else {
                  "PM2.5 -- µg/m³"
                },
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = if (snapshot != null) Color(category.colorArgb) else CyanPulse,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Spacer(modifier = Modifier.width(12.dp))

          // Large transparent-background weather icon (no background image or card fill)
          Box(
            modifier = Modifier.size(92.dp).testTag("media_style_large_icon"),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = weatherEmoji,
              fontSize = 74.sp,
            )
          }
        }
      } else {
        // Middle Hero Row: Temp (°C) + Weather Condition | Weather Emoji LargeIcon (transparent background)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = if (snapshot != null) "${snapshot.tempCelsius.roundToInt()}°C" else "--°C",
              fontFamily = SpaceGroteskFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 38.sp,
              lineHeight = 42.sp,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text =
                if (snapshot != null) {
                  "$weatherEmoji ${weatherDescription.ifBlank { weatherCondition }} • ความชื้น ${snapshot.humidity}%"
                } else {
                  state.errorMessage ?: "⛅ พร้อมอัปเดตสภาพอากาศและ PM2.5"
                },
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Spacer(modifier = Modifier.width(12.dp))

          // LargeIcon Emoji Preview (transparent background, no card fill)
          Box(
            modifier = Modifier.size(76.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = weatherEmoji,
              fontSize = 56.sp,
            )
          }
        }

        // PM2.5 / Forecast Tinted Highlight Box
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(16.dp),
          color = pillBg,
        ) {
        if (state.displayMode == NotificationDisplayMode.FORECAST &&
          snapshot != null &&
          snapshot.forecastSlots.isNotEmpty()
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "พยากรณ์อากาศ 3–9 ชม.",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = pillText,
              )
              Text(
                text = "PM2.5 ${snapshot.pm25.roundToInt()} µg/m³",
                style = MaterialTheme.typography.labelSmall,
                color = pillText,
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              snapshot.forecastSlots.forEach { slot ->
                Surface(
                  modifier = Modifier.weight(1f),
                  shape = RoundedCornerShape(10.dp),
                  color = Color.White.copy(alpha = 0.55f),
                ) {
                  Column(
                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Text(
                      text = "${slot.emoji} ${slot.timeLabel}",
                      style = MaterialTheme.typography.labelSmall,
                      color = pillText.copy(alpha = 0.85f),
                    )
                    Text(
                      text = "${slot.tempCelsius.roundToInt()}°C",
                      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                      color = pillText,
                    )
                    Text(
                      text = "ฝน ${slot.popPercent}%",
                      style = MaterialTheme.typography.labelSmall,
                      color = pillText,
                    )
                  }
                }
              }
            }
          }
        } else {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "PM2.5",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = pillText,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                Text(
                  text = category.thaiLabel,
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  color = pillText,
                )
              }
            }

            Row(
              verticalAlignment = Alignment.Bottom,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Text(
                text = if (snapshot != null) "${snapshot.pm25.roundToInt()}" else "--",
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                lineHeight = 30.sp,
                color = pillText,
              )
              Text(
                text = "µg/m³",
                style = MaterialTheme.typography.bodySmall,
                color = pillText.copy(alpha = 0.85f),
                modifier = Modifier.padding(bottom = 3.dp),
              )
            }
          }
        }
        }
      }

      // Bottom Advice + Non-playback Display Mode / Refresh pill
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = snapshot?.category?.advice ?: "สวมหน้ากากเมื่อออกนอกอาคาร",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = StratosphereSurfaceHigh,
            modifier =
              Modifier.clip(RoundedCornerShape(10.dp))
                .clickable { onToggleMode() }
                .testTag("notif_mode_chip"),
          ) {
            Text(
              text =
                if (state.displayMode == NotificationDisplayMode.AIR_QUALITY) "พยากรณ์"
                else "PM2.5",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = CyanPulse,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            )
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = StratosphereSurfaceHigh,
            modifier =
              Modifier.clip(RoundedCornerShape(10.dp))
                .clickable { onRefreshNow() }
                .testTag("notif_refresh_chip"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = "Refresh telemetry",
              tint = CyanPulse,
              modifier = Modifier.padding(5.dp).size(15.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun MetricChip(
  modifier: Modifier = Modifier,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  value: String,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = StratosphereSurfaceHigh,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = CyanPulse,
        modifier = Modifier.size(16.dp),
      )
      Column {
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
}

@Composable
private fun ForegroundServiceControlCard(
  state: ServiceTelemetryState,
  onStartService: () -> Unit,
  onStopService: () -> Unit,
  onSelectInterval: (PollingInterval) -> Unit,
  onSelectNotificationStyle: (NotificationTemplateStyle) -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = StratosphereSurface,
    border = BorderStroke(1.dp, StratosphereBorder),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "Foreground Service",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "รักษาสถานะอัปเดต Real-Time บน Media Notification",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Button(
        onClick = { if (state.isServiceRunning) onStopService() else onStartService() },
        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("toggle_service_button"),
        shape = RoundedCornerShape(16.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor =
              if (state.isServiceRunning) MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
              else CyanPulse,
            contentColor =
              if (state.isServiceRunning) MaterialTheme.colorScheme.error
              else StratosphereBg,
          ),
      ) {
        Icon(
          imageVector =
            if (state.isServiceRunning) Icons.Rounded.Stop
            else Icons.Rounded.NotificationsActive,
          contentDescription = null,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            if (state.isServiceRunning) "หยุด Foreground Service"
            else "เริ่ม Media Notification Service",
          style = MaterialTheme.typography.titleMedium,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "ความถี่อัปเดต:",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          PollingInterval.entries.forEach { interval ->
            val selected = state.pollingInterval == interval
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (selected) CyanPulse.copy(alpha = 0.2f) else StratosphereSurfaceHigh,
              border =
                BorderStroke(
                  1.dp,
                  if (selected) CyanPulse else StratosphereBorder,
                ),
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { onSelectInterval(interval) }
                  .testTag("interval_${interval.label}"),
            ) {
              Text(
                text = interval.label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) CyanPulse else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              )
            }
          }
        }
      }

      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "สไตล์แจ้งเตือน:",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          NotificationTemplateStyle.entries.forEach { style ->
            val selected = state.notificationStyle == style
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (selected) CyanPulse.copy(alpha = 0.2f) else StratosphereSurfaceHigh,
              border =
                BorderStroke(
                  1.dp,
                  if (selected) CyanPulse else StratosphereBorder,
                ),
              modifier =
                Modifier.weight(1f)
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { onSelectNotificationStyle(style) }
                  .testTag("notif_style_${style.name}"),
            ) {
              Box(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = style.label,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (selected) CyanPulse else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LocationControlsCard(
  state: ServiceTelemetryState,
  searchQuery: String,
  isSearching: Boolean,
  searchFeedback: String?,
  onSelectPin: (LocationPin) -> Unit,
  onUseGps: () -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onSubmitSearch: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = StratosphereSurface,
    border = BorderStroke(1.dp, StratosphereBorder),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.LocationOn,
            contentDescription = null,
            tint = CyanPulse,
          )
          Column {
            Text(
              text = state.activePin.label,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                String.format(
                  Locale.US,
                  "%.4f° N, %.4f° E • GMT+7",
                  state.activePin.latitude,
                  state.activePin.longitude,
                ),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(50),
          color = CyanPulse.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.4f)),
        ) {
          Text(
            text = if (state.activePin.isGps) "GPS ปัจจุบัน (ไทย)" else "ในประเทศไทย",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = CyanPulse,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }

      // Quick-select chips for Current GPS + major Thailand regions
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ThailandRegion.PRESET_PINS.chunked(3).forEach { rowPins ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            rowPins.forEach { pin ->
              val selected =
                if (pin.isGps) state.activePin.isGps
                else !state.activePin.isGps && (state.activePin.id == pin.id || state.activePin.label == pin.label)
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selected) CyanPulse.copy(alpha = 0.2f) else StratosphereSurfaceHigh,
                border =
                  BorderStroke(
                    1.dp,
                    if (selected) CyanPulse else StratosphereBorder,
                  ),
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelectPin(pin) }
                    .testTag("thailand_pin_${pin.id}"),
              ) {
                Box(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = pin.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) CyanPulse else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      }

      OutlinedButton(
        onClick = onUseGps,
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("use_gps_button"),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, StratosphereBorder),
      ) {
        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("อัปเดตตามพิกัดปัจจุบัน (GPS)")
      }

      OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchQueryChanged,
        modifier = Modifier.fillMaxWidth().testTag("location_search_input"),
        placeholder = { Text("ค้นหาตำบล อำเภอ หรือจังหวัดในประเทศไทย") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CyanPulse,
            unfocusedBorderColor = StratosphereBorder,
            focusedContainerColor = StratosphereSurfaceHigh,
            unfocusedContainerColor = StratosphereSurfaceHigh,
          ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
        trailingIcon = {
          FilledTonalIconButton(
            onClick = onSubmitSearch,
            enabled = !isSearching && searchQuery.isNotBlank(),
            modifier = Modifier.testTag("search_submit_button"),
          ) {
            if (isSearching) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Rounded.Search, contentDescription = "Search place")
            }
          }
        },
      )

      if (!searchFeedback.isNullOrBlank()) {
        Text(
          text = searchFeedback,
          style = MaterialTheme.typography.bodyMedium,
          color = CyanPulse,
        )
      }
    }
  }
}

@Composable
private fun OpenMeteoTelemetryBoxes(state: ServiceTelemetryState) {
  val snapshot = state.snapshot
  val category = snapshot?.category ?: AqiCategory.SENSITIVE
  val weatherEmoji = snapshot?.weatherEmoji ?: "⛅"
  val weatherDesc = snapshot?.weatherDescription?.ifBlank { snapshot.weatherCondition } ?: "กำลังเชื่อมต่อ Open-Meteo..."
  val tempText = snapshot?.let { "${it.tempCelsius.roundToInt()}°C" } ?: "--°C"
  val feelsText =
    snapshot?.let { "รู้สึกเหมือน ${it.feelsLikeCelsius.roundToInt()}°C • ชื้น ${it.humidity}%" }
      ?: "รับค่าอุณหภูมิจาก Open-Meteo"
  val pm25Text = snapshot?.let { String.format(Locale.US, "%.1f", it.pm25) } ?: "--"

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Weather Icon & Open-Meteo API Source Header Box
    Surface(
      modifier = Modifier.fillMaxWidth().testTag("weather_icon_box"),
      shape = RoundedCornerShape(22.dp),
      color = StratosphereSurface,
      border = BorderStroke(1.dp, StratosphereBorder),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Box(
          modifier = Modifier.size(76.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = weatherEmoji,
            fontSize = 54.sp,
            modifier = Modifier.testTag("open_meteo_weather_icon"),
          )
        }
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = weatherDesc,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              if (snapshot != null) {
                "${snapshot.locationName} • ${AppTimeZone.formatGmt7(snapshot.updatedAtMillis, "HH:mm:ss")} GMT+7"
              } else {
                state.errorMessage ?: "${state.activePin.label} • GMT+7 • Open-Meteo API"
              },
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFCBD5E1),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    // Two Equal-Width Telemetry Boxes: กล่องแสดงอุณหภูมิ & กล่องแสดงค่าฝุ่น PM2.5
    Row(
      modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // กล่องแสดงอุณหภูมิ (Temperature Box)
      Surface(
        modifier = Modifier.weight(1f).fillMaxHeight().testTag("temperature_box"),
        shape = RoundedCornerShape(22.dp),
        color = StratosphereSurface,
        border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.35f)),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Thermostat,
              contentDescription = "Temperature",
              tint = CyanPulse,
              modifier = Modifier.size(22.dp),
            )
            Text(
              text = "อุณหภูมิ",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              color = Color(0xFFCBD5E1),
            )
          }
          Text(
            text = tempText,
            fontFamily = SpaceGroteskFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 42.sp,
            lineHeight = 46.sp,
            color = Color(0xFFF8FAFC),
            maxLines = 1,
          )
          Text(
            text = feelsText,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFCBD5E1),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      // กล่องแสดงค่าฝุ่น (PM2.5 Dust Box)
      Surface(
        modifier = Modifier.weight(1f).fillMaxHeight().testTag("pm25_dust_box"),
        shape = RoundedCornerShape(22.dp),
        color = StratosphereSurface,
        border = BorderStroke(1.dp, Color(category.colorArgb).copy(alpha = 0.55f)),
      ) {
        Column(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Air,
              contentDescription = "PM2.5 Dust",
              tint = Color(category.colorArgb),
              modifier = Modifier.size(22.dp),
            )
            Text(
              text = "ค่าฝุ่น PM2.5",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              color = Color(0xFFCBD5E1),
            )
          }
          Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Text(
              text = pm25Text,
              fontFamily = SpaceGroteskFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 42.sp,
              lineHeight = 46.sp,
              color = Color(category.colorArgb),
              maxLines = 1,
            )
            Text(
              text = "µg/m³",
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
              color = Color(0xFFCBD5E1),
              modifier = Modifier.padding(bottom = 5.dp),
            )
          }
          val pm25FooterText =
            when {
              snapshot == null -> "รับค่าฝุ่นจาก Open-Meteo"
              snapshot.usAqi > 0 -> "${snapshot.category.thaiLabel} • US AQI ${snapshot.usAqi}"
              else -> snapshot.category.thaiLabel
            }
          Text(
            text = pm25FooterText,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = Color(category.colorArgb),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun OpenMeteoServerCard(
  state: ServiceTelemetryState,
  onSaveServerUrls: (String, String) -> Unit,
  onResetServerUrls: () -> Unit,
) {
  var weatherUrlInput by remember(state.weatherServerUrl) { mutableStateOf(state.weatherServerUrl) }
  var airUrlInput by remember(state.airQualityServerUrl) { mutableStateOf(state.airQualityServerUrl) }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = StratosphereSurface,
    border = BorderStroke(1.dp, StratosphereBorder),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Dns,
          contentDescription = null,
          tint = CyanPulse,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Open-Meteo API Server",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "กำหนด URL Server สำหรับรับอุณหภูมิ ไอคอนสภาพอากาศ และค่าฝุ่น PM2.5",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      OutlinedTextField(
        value = weatherUrlInput,
        onValueChange = { weatherUrlInput = it },
        modifier = Modifier.fillMaxWidth().testTag("weather_server_url_input"),
        label = { Text("Weather API URL (อุณหภูมิ & สภาพอากาศ)") },
        placeholder = { Text(OpenMeteoUrlBuilder.DEFAULT_WEATHER_SERVER_URL) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CyanPulse,
            unfocusedBorderColor = StratosphereBorder,
            focusedContainerColor = StratosphereSurfaceHigh,
            unfocusedContainerColor = StratosphereSurfaceHigh,
          ),
      )

      OutlinedTextField(
        value = airUrlInput,
        onValueChange = { airUrlInput = it },
        modifier = Modifier.fillMaxWidth().testTag("air_quality_server_url_input"),
        label = { Text("Air Quality API URL (ค่าฝุ่น PM2.5)") },
        placeholder = { Text(OpenMeteoUrlBuilder.DEFAULT_AIR_QUALITY_SERVER_URL) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CyanPulse,
            unfocusedBorderColor = StratosphereBorder,
            focusedContainerColor = StratosphereSurfaceHigh,
            unfocusedContainerColor = StratosphereSurfaceHigh,
          ),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onResetServerUrls,
          modifier = Modifier.weight(1f).height(48.dp).testTag("reset_server_urls_button"),
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, StratosphereBorder),
        ) {
          Text("ค่าเริ่มต้น")
        }

        Button(
          onClick = { onSaveServerUrls(weatherUrlInput, airUrlInput) },
          modifier = Modifier.weight(1.4f).height(48.dp).testTag("save_server_urls_button"),
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = CyanPulse,
              contentColor = StratosphereBg,
            ),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("เชื่อมต่อ & อัปเดต")
        }
      }
    }
  }
}
