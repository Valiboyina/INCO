package com.example.inco

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class ShakeLocationService : Service(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private var lastShakeAt = 0L

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            createNotification("Shake your phone to capture its location."),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                0
            }
        )
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val sensor = accelerometer
        if (sensor == null) {
            notifyStatus("This device has no accelerometer; shake detection is unavailable.")
            stopSelf()
            return
        }
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
            .putBoolean(PROTECTION_ENABLED, true)
            .apply()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (FirebaseAuth.getInstance().currentUser == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onSensorChanged(event: SensorEvent) {
        val magnitude = kotlin.math.sqrt(
            event.values[0] * event.values[0] +
                event.values[1] * event.values[1] +
                event.values[2] * event.values[2]
        )
        val accelerationFromGravity = kotlin.math.abs(magnitude - SensorManager.GRAVITY_EARTH)
        val now = System.currentTimeMillis()
        if (accelerationFromGravity > SHAKE_THRESHOLD && now - lastShakeAt > SHAKE_COOLDOWN_MS) {
            lastShakeAt = now
            captureLocation()
        }
    }

    private fun captureLocation() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: run {
            stopSelf()
            return
        }
        updateNotification("Shake detected; getting a location fix…")
        val tokenSource = CancellationTokenSource()
        LocationServices.getFusedLocationProviderClient(this)
            .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token)
            .addOnSuccessListener { location ->
                if (location == null) {
                    updateNotification("No recent GPS fix. Try again outdoors.")
                    return@addOnSuccessListener
                }
                FirebaseFirestore.getInstance().collection("location_captures")
                    .add(
                        mapOf(
                            "uid" to uid,
                            "latitude" to location.latitude,
                            "longitude" to location.longitude,
                            "accuracyMeters" to location.accuracy,
                            "capturedAt" to Timestamp.now()
                        )
                    )
                    .addOnSuccessListener {
                        updateNotification("Shake location saved. Shake again to capture another.")
                    }
                    .addOnFailureListener { error ->
                        updateNotification("Location could not be saved: ${error.localizedMessage ?: "network error"}")
                    }
            }
            .addOnFailureListener { error ->
                updateNotification("Location unavailable: ${error.localizedMessage ?: "unknown error"}")
            }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onDestroy() {
        if (::sensorManager.isInitialized) sensorManager.unregisterListener(this)
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
            .putBoolean(PROTECTION_ENABLED, false)
            .apply()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun updateNotification(message: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, createNotification(message))
    }

    private fun notifyStatus(message: String) = updateNotification(message)

    private fun createNotification(message: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("INCO theft protection")
            .setContentText(message)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Theft protection",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        const val ACTION_STOP = "com.example.inco.action.STOP_SHAKE_PROTECTION"
        const val PREFERENCES = "gps_protection"
        const val PROTECTION_ENABLED = "enabled"
        private const val CHANNEL_ID = "inco_theft_protection"
        private const val NOTIFICATION_ID = 8401
        private const val SHAKE_THRESHOLD = 4.5f
        private const val SHAKE_COOLDOWN_MS = 8_000L

        fun start(context: Context) {
            val intent = Intent(context, ShakeLocationService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ShakeLocationService::class.java))
        }
    }
}
