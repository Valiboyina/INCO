package com.example.inco

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class GeofenceBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val pendingResult = goAsync()
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(userId)
            .collection("trusted_locations")
            .get()
            .addOnSuccessListener { snapshot ->
                val locations = snapshot.documents.mapNotNull { document ->
                    val latitude = document.getDouble("latitude") ?: return@mapNotNull null
                    val longitude = document.getDouble("longitude") ?: return@mapNotNull null
                    val radius = document.getDouble("radiusMeters") ?: return@mapNotNull null
                    TrustedLocation(
                        id = document.id,
                        name = document.getString("name").orEmpty(),
                        latitude = latitude,
                        longitude = longitude,
                        radiusMeters = radius.toFloat()
                    )
                }
                val task = TrustedGeofenceManager.register(context, locations) { error ->
                    Log.e("INCO-Geofence", "Could not restore trusted locations", error)
                }
                if (task == null) pendingResult.finish()
                else task.addOnCompleteListener { pendingResult.finish() }
            }
            .addOnFailureListener { error ->
                Log.e("INCO-Geofence", "Could not load trusted locations after reboot", error)
            }
    }
}
