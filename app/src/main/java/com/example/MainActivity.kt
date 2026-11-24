package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainScreen
import com.example.ui.MainViewModel
import com.example.ui.theme.AirPulseTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      AirPulseTheme {
        val context = LocalContext.current
        val viewModel: MainViewModel = viewModel()
        val telemetryState by viewModel.telemetryState.collectAsStateWithLifecycle()
        val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
        val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
        val searchFeedback by viewModel.searchFeedback.collectAsStateWithLifecycle()

        var hasNotificationPermission by remember {
          mutableStateOf(checkNotificationPermission(context))
        }
        var hasLocationPermission by remember {
          mutableStateOf(checkLocationPermission(context))
        }

        val permissionLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions()
          ) { results ->
            hasNotificationPermission = checkNotificationPermission(context)
            hasLocationPermission = checkLocationPermission(context)
            if (results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
              results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            ) {
              viewModel.useCurrentGps()
            }
          }

        val requestNeededPermissions = {
          val permissions =
            buildList {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !hasNotificationPermission
              ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
              }
              if (!hasLocationPermission) {
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                add(Manifest.permission.ACCESS_FINE_LOCATION)
              }
            }
          if (permissions.isNotEmpty()) {
            permissionLauncher.launch(permissions.toTypedArray())
          }
        }

        LaunchedEffect(Unit) {
          requestNeededPermissions()
        }

        MainScreen(
          state = telemetryState,
          searchQuery = searchQuery,
          isSearching = isSearching,
          searchFeedback = searchFeedback,
          hasNotificationPermission = hasNotificationPermission,
          hasLocationPermission = hasLocationPermission,
          onRequestPermissions = requestNeededPermissions,
          onStartService = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
              requestNeededPermissions()
            } else {
              viewModel.startForegroundService()
            }
          },
          onStopService = viewModel::stopForegroundService,
          onRefreshNow = viewModel::refreshNow,
          onToggleMode = viewModel::toggleDisplayMode,
          onCyclePin = viewModel::cycleLocationPin,
          onTogglePause = viewModel::togglePause,
          onSelectInterval = viewModel::selectPollingInterval,
          onSelectNotificationStyle = viewModel::selectNotificationStyle,
          onUseGps = {
            if (!hasLocationPermission) {
              requestNeededPermissions()
            } else {
              viewModel.useCurrentGps()
            }
          },
          onSearchQueryChanged = viewModel::onSearchQueryChanged,
          onSubmitSearch = viewModel::searchAndPinAddress,
          onSelectPin = viewModel::selectPresetPin,
          onUpdateServerUrls = viewModel::updateOpenMeteoServerUrls,
          onResetServerUrls = viewModel::resetOpenMeteoServerUrls,
        )
      }
    }
  }

  private fun checkNotificationPermission(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  private fun checkLocationPermission(context: android.content.Context): Boolean {
    val fine =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val coarse =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }
}
