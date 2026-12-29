package com.example.inco

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.tasks.Task

data class TrustedLocation(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float
)

object TrustedGeofenceManager {
    private const val REQUEST_CODE = 7213

    fun register(
        context: Context,
        locations: List<TrustedLocation>,
        onFailure: (Exception) -> Unit = {}
    ): Task<Void>? {
        if (locations.isEmpty()) return null

        val geofences = locations.map { location ->
            Geofence.Builder()
                .setRequestId(location.id)
                .setCircularRegion(
                    location.latitude,
                    location.longitude,
                    location.radiusMeters
                )
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_EXIT)
                .build()
        }
        val request = GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofences(geofences)
            .build()

        try {
            return LocationServices.getGeofencingClient(context)
                .addGeofences(request, pendingIntent(context))
                .addOnFailureListener(onFailure)
        } catch (error: SecurityException) {
            onFailure(error)
            return null
        }
    }

    fun remove(context: Context, locationId: String, onFailure: (Exception) -> Unit = {}) {
        try {
            LocationServices.getGeofencingClient(context)
                .removeGeofences(listOf(locationId))
                .addOnFailureListener(onFailure)
        } catch (error: SecurityException) {
            onFailure(error)
        }
    }

    fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, TrustedGeofenceReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    fun removeAll(context: Context) {
        LocationServices.getGeofencingClient(context).removeGeofences(pendingIntent(context))
    }
}
