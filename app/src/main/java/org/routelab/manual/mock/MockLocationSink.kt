package org.routelab.manual.mock

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import org.routelab.manual.walk.AltitudeFix
import org.routelab.manual.walk.AltitudeNoise
import org.routelab.manual.walk.WalkSample
import kotlin.random.Random

class MockLocationSink(
    private val context: Context,
    private val baseAltitude: () -> Double,
) : LocationSink {

    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    private var fused: FusedLocationProviderClient? = null
    private val altitudeNoise = AltitudeNoise(Random.Default)
    private var lastPushElapsedMs: Long? = null

    override fun start() {
        for (name in providers) {
            try {
                manager.removeTestProvider(name)
            } catch (_: Exception) {
            }
            addProvider(name)
            manager.setTestProviderEnabled(name, true)
        }
        if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS) {
            val client = LocationServices.getFusedLocationProviderClient(context)
            fused = client
            try {
                client.setMockMode(true).addOnFailureListener { Log.w(TAG, "fused setMockMode(true) failed", it) }
            } catch (e: Exception) {
                Log.w(TAG, "fused setMockMode(true) failed", e)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun addProvider(name: String) {
        if (Build.VERSION.SDK_INT >= 31) {
            val props = ProviderProperties.Builder()
                .setHasAltitudeSupport(true)
                .setHasSpeedSupport(true)
                .setHasBearingSupport(true)
                .setPowerUsage(ProviderProperties.POWER_USAGE_LOW)
                .setAccuracy(ProviderProperties.ACCURACY_FINE)
                .build()
            manager.addTestProvider(name, props)
        } else {
            manager.addTestProvider(
                name, false, false, false, false, true, true, true,
                android.location.Criteria.POWER_LOW, android.location.Criteria.ACCURACY_FINE,
            )
        }
    }

    override fun push(sample: WalkSample) {
        val now = SystemClock.elapsedRealtime()
        val dt = lastPushElapsedMs?.let { (now - it) / 1000.0 } ?: 0.0
        lastPushElapsedMs = now
        val fix = altitudeNoise.next(baseAltitude(), dt, sample.accuracy)
        for (name in providers) {
            manager.setTestProviderLocation(name, buildLocation(name, sample, fix))
        }
        fused?.let { client ->
            try {
                client.setMockLocation(buildLocation(LocationManager.GPS_PROVIDER, sample, fix))
                    .addOnFailureListener { Log.w(TAG, "fused setMockLocation failed", it) }
            } catch (e: Exception) {
                Log.w(TAG, "fused setMockLocation failed", e)
            }
        }
    }

    override fun stop() {
        for (name in providers) {
            try {
                manager.removeTestProvider(name)
            } catch (_: Exception) {
            }
        }
        fused?.let { client ->
            try {
                client.setMockMode(false).addOnFailureListener { Log.w(TAG, "fused setMockMode(false) failed", it) }
            } catch (e: Exception) {
                Log.w(TAG, "fused setMockMode(false) failed", e)
            }
        }
        fused = null
        lastPushElapsedMs = null
    }

    private fun buildLocation(provider: String, s: WalkSample, fix: AltitudeFix): Location =
        Location(provider).apply {
            latitude = s.latLng.lat
            longitude = s.latLng.lon
            bearing = s.bearing.toFloat()
            speed = s.speed.toFloat()
            accuracy = s.accuracy
            altitude = fix.altitude
            verticalAccuracyMeters = fix.verticalAccuracy
            time = System.currentTimeMillis()
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        }

    private companion object {
        const val TAG = "MockLocationSink"
    }
}
