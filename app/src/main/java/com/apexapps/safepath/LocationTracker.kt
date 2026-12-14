package com.apexapps.safepath

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource

data class WalkPosition(
    val latitude: Double,
    val longitude: Double,
    val precisePermission: Boolean,
    val accuracyMeters: Float?,
)

class LocationTracker(context: Context) {
    private val applicationContext = context.applicationContext
    private val client = LocationServices.getFusedLocationProviderClient(applicationContext)
    private var pendingRequest: CancellationTokenSource? = null

    fun hasLocationPermission(): Boolean =
        hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION) || hasPrecisePermission()

    private fun hasPrecisePermission(): Boolean =
        hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(applicationContext, permission) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun requestPosition(onResult: (WalkPosition?) -> Unit) {
        cancel()
        if (!hasLocationPermission()) {
            onResult(null)
            return
        }

        val cancellation = CancellationTokenSource()
        pendingRequest = cancellation
        val priority = if (hasPrecisePermission()) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        val request = CurrentLocationRequest.Builder()
            .setPriority(priority)
            .setGranularity(Granularity.GRANULARITY_PERMISSION_LEVEL)
            .setMaxUpdateAgeMillis(0)
            .setDurationMillis(15_000)
            .build()

        try {
            client.getCurrentLocation(request, cancellation.token)
                .addOnCompleteListener { task ->
                    if (pendingRequest !== cancellation) return@addOnCompleteListener
                    pendingRequest = null

                    val fix = if (task.isSuccessful && hasLocationPermission()) {
                        task.result
                    } else {
                        null
                    }

                    onResult(fix?.let { location ->
                        WalkPosition(
                            latitude = location.latitude,
                            longitude = location.longitude,
                            precisePermission = hasPrecisePermission(),
                            accuracyMeters = location.accuracy.takeIf { location.hasAccuracy() },
                        )
                    })
                }
        } catch (_: SecurityException) {
            pendingRequest = null
            onResult(null)
        }
    }

    fun cancel() {
        val request = pendingRequest
        pendingRequest = null
        request?.cancel()
    }
}
