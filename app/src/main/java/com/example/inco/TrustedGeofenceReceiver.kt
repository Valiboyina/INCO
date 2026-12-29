package com.example.inco

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions

class TrustedGeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError() || event.geofenceTransition != Geofence.GEOFENCE_TRANSITION_EXIT) return

        val user = FirebaseAuth.getInstance().currentUser ?: return
        val locationIds = event.triggeringGeofences
            ?.map { it.requestId }
            ?.distinct()
            .orEmpty()
        if (locationIds.isEmpty()) return

        val pendingResult = goAsync()
        val functions = FirebaseFunctions.getInstance("us-central1")
        val remaining = java.util.concurrent.atomic.AtomicInteger(locationIds.size)
        locationIds.forEach { locationId ->
            functions.getHttpsCallable("sendTrustedLocationAlert")
                .call(mapOf("locationId" to locationId))
                .addOnFailureListener { error ->
                    Log.e("INCO-Geofence", "Trusted-location alert failed for ${user.uid}", error)
                }
                .addOnCompleteListener {
                    if (remaining.decrementAndGet() == 0) pendingResult.finish()
                }
        }
    }
}
