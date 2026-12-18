package org.routelab.manual.geo

import android.annotation.SuppressLint
import android.content.Context
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** 呼叫端須先確認已有定位權限。 */
@SuppressLint("MissingPermission")
class FusedLocationSource(context: Context) {
    private val client = LocationServices.getFusedLocationProviderClient(context.applicationContext)

    suspend fun last(): LatLng? = client.lastLocation.awaitLatLng(null)

    suspend fun current(): LatLng? {
        val cts = CancellationTokenSource()
        return client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).awaitLatLng(cts)
    }

    private suspend fun Task<android.location.Location?>.awaitLatLng(cts: CancellationTokenSource?): LatLng? =
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { cts?.cancel() }
            addOnSuccessListener { loc -> if (cont.isActive) cont.resume(loc?.let { LatLng(it.latitude, it.longitude) }) }
            addOnFailureListener { if (cont.isActive) cont.resume(null) }
            addOnCanceledListener { if (cont.isActive) cont.resume(null) }
        }
}
