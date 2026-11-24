package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class Coordinates(val latitude: Double, val longitude: Double)

class LocationTracker(private val context: Context) {
  private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)

  fun hasLocationPermission(): Boolean {
    val fine =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val coarse =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  @SuppressLint("MissingPermission")
  suspend fun getCurrentCoordinates(): Coordinates? {
    if (!hasLocationPermission()) return null

    val hasFine =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    val priority =
      if (hasFine) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY

    val fresh =
      withTimeoutOrNull(4_500L) {
        suspendCancellableCoroutine<Coordinates?> { continuation ->
          val tokenSource = CancellationTokenSource()
          continuation.invokeOnCancellation { tokenSource.cancel() }
          fusedLocationClient
            .getCurrentLocation(priority, tokenSource.token)
            .addOnSuccessListener { location ->
              if (continuation.isActive) {
                continuation.resume(
                  location?.let { Coordinates(it.latitude, it.longitude) }
                )
              }
            }
            .addOnFailureListener {
              if (continuation.isActive) continuation.resume(null)
            }
        }
      }

    if (fresh != null) return fresh

    return withTimeoutOrNull(2_000L) {
      suspendCancellableCoroutine<Coordinates?> { continuation ->
        fusedLocationClient.lastLocation
          .addOnSuccessListener { location ->
            if (continuation.isActive) {
              continuation.resume(location?.let { Coordinates(it.latitude, it.longitude) })
            }
          }
          .addOnFailureListener {
            if (continuation.isActive) continuation.resume(null)
          }
      }
    }
  }
}
