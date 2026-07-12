package com.example.xshield.childagent

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.*

class LocationEngine(
    private val context: Context,
    private val callback: LocationEngineCallback
) {

    interface LocationEngineCallback {
        fun onLocationValidated(location: Location, isMock: Boolean)
        fun onStatusChanged(gpsEnabled: Boolean, networkEnabled: Boolean)
        fun onError(message: String)
    }

    private var fusedLocationClient: FusedLocationProviderClient? = null
    private var locationCallback: LocationCallback? = null
    private var legacyListener: android.location.LocationListener? = null
    private var lastValidatedLocation: Location? = null

    // Accuracy & Filtering Configs
    private val DESIRED_ACCURACY_METERS = 1000.0f
    private val MAX_LOCATION_AGE_MS = 15 * 60 * 1000L // 15 minutes max age
    private val UPDATE_INTERVAL_MS = 5000L   // 5 seconds
    private val FASTEST_INTERVAL_MS = 2000L  // 2 seconds

    init {
        monitorSystemProviders()
    }

    fun startTracking() {
        if (!hasLocationPermissions()) {
            callback.onError("Missing Location Permissions")
            return
        }

        if (isGooglePlayServicesAvailable()) {
            startFusedLocationUpdates()
        } else {
            startLegacyLocationUpdates()
        }
    }

    fun stopTracking() {
        try {
            fusedLocationClient?.let { client ->
                locationCallback?.let { cb ->
                    client.removeLocationUpdates(cb)
                }
            }
            legacyListener?.let { listener ->
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                lm.removeUpdates(listener)
            }
        } catch (e: Exception) {
            callback.onError("Stop tracking failed: ${e.message}")
        }
    }

    private fun startFusedLocationUpdates() {
        try {
            fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)

            val locationRequest = LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY,
                UPDATE_INTERVAL_MS
            )
                .setMinUpdateIntervalMillis(FASTEST_INTERVAL_MS)
                .setMinUpdateDistanceMeters(0f) // continuous update
                .setMaxUpdateAgeMillis(0L)      // force fresh GPS checks, bypass play-services cache
                .build()

            locationCallback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    for (location in result.locations) {
                        processIncomingLocation(location)
                    }
                }
            }

            fusedLocationClient?.requestLocationUpdates(
                locationRequest,
                locationCallback!!,
                Looper.getMainLooper()
            )

            // Immediately query the last known location as a starting baseline
            fusedLocationClient?.lastLocation?.addOnSuccessListener { loc ->
                if (loc != null) {
                    processIncomingLocation(loc)
                }
            }
        } catch (e: SecurityException) {
            callback.onError("SecurityException in FusedLocation: ${e.message}")
            startLegacyLocationUpdates()
        } catch (e: Exception) {
            callback.onError("Failed to start FusedLocation: ${e.message}")
            startLegacyLocationUpdates()
        }
    }

    private fun startLegacyLocationUpdates() {
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            legacyListener = android.location.LocationListener { location ->
                processIncomingLocation(location)
            }

            val providers = lm.allProviders
            if (providers.contains(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    UPDATE_INTERVAL_MS,
                    0f,
                    legacyListener!!,
                    Looper.getMainLooper()
                )
            }
            if (providers.contains(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    UPDATE_INTERVAL_MS,
                    0f,
                    legacyListener!!,
                    Looper.getMainLooper()
                )
            }
        } catch (e: SecurityException) {
            callback.onError("Legacy location failed (permissions): ${e.message}")
        } catch (e: Exception) {
            callback.onError("Legacy location failed: ${e.message}")
        }
    }

    private fun processIncomingLocation(location: Location) {
        val isMock = checkIsMockLocation(location)

        // 1. Accuracy Check
        if (location.accuracy > DESIRED_ACCURACY_METERS) {
            return // reject inaccurate coordinates
        }

        // 2. Freshness Check
        val age = getRealLocationAgeMs(location)
        if (age > MAX_LOCATION_AGE_MS) {
            return // reject old coordinates
        }

        // 3. Consistency check: accept if it's the first location, newer, or has better accuracy
        val lastLoc = lastValidatedLocation
        if (lastLoc != null) {
            val timeDiffSec = (location.time - lastLoc.time) / 1000.0
            if (timeDiffSec <= 0 && location.accuracy >= lastLoc.accuracy) {
                return // reject older or less accurate locations
            }
        }

        lastValidatedLocation = location
        callback.onLocationValidated(location, isMock)
    }

    private fun checkIsMockLocation(location: Location): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            @Suppress("DEPRECATION")
            location.isFromMockProvider
        }
    }

    private fun getRealLocationAgeMs(location: Location): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
            val elapsedRealtimeAge = SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos
            elapsedRealtimeAge / 1_000_000L
        } else {
            System.currentTimeMillis() - location.time
        }
    }

    fun monitorSystemProviders() {
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val gpsEnabled = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
            val networkEnabled = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            callback.onStatusChanged(gpsEnabled, networkEnabled)
        } catch (e: Exception) {
            callback.onStatusChanged(gpsEnabled = false, networkEnabled = false)
        }
    }

    private fun isGooglePlayServicesAvailable(): Boolean {
        val apiAvailability = GoogleApiAvailability.getInstance()
        val resultCode = apiAvailability.isGooglePlayServicesAvailable(context)
        return resultCode == ConnectionResult.SUCCESS
    }

    private fun hasLocationPermissions(): Boolean {
        val fineLocation = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseLocation = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fineLocation && coarseLocation
    }
}
