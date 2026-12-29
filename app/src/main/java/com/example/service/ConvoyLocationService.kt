package com.example.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.KonvoiRepository
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ConvoyLocationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedClient: FusedLocationProviderClient
    private lateinit var repository: KonvoiRepository

    private var groupId: String = ""
    private var displayName: String = "Rider"
    private var phone: String = ""
    private var vehicleLabel: String = ""
    private var lastPushTimeMs: Long = 0L

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            handleNewLocation(loc)
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        repository = KonvoiRepository(applicationContext)
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                markOfflineAndStop()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                groupId = intent?.getStringExtra(EXTRA_GROUP_ID).orEmpty()
                displayName = intent?.getStringExtra(EXTRA_DISPLAY_NAME).orEmpty().ifBlank { "Rider" }
                phone = intent?.getStringExtra(EXTRA_PHONE).orEmpty()
                vehicleLabel = intent?.getStringExtra(EXTRA_VEHICLE).orEmpty()
                if (groupId.isBlank()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val notification = buildNotification("Membagikan lokasi ke grup $groupId...")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                startLocationUpdates()
            }
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000L)
            .setMinUpdateIntervalMillis(3000L)
            .setMinUpdateDistanceMeters(5f)
            .build()
        try {
            fusedClient.removeLocationUpdates(locationCallback)
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            Log.e(TAG, "Location permission missing", e)
            stopSelf()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start location updates", e)
        }
    }

    private fun handleNewLocation(loc: Location) {
        val now = System.currentTimeMillis()
        if (now - lastPushTimeMs < 3500L) return
        lastPushTimeMs = now
        val speedKmh = (loc.speed * 3.6).coerceIn(0.0, 350.0)
        val heading = if (loc.hasBearing()) loc.bearing.toDouble() else 0.0
        val battery = readBatteryPercent()

        serviceScope.launch {
            repository.updateMyLocation(
                groupId = groupId,
                displayName = displayName,
                phone = phone,
                vehicleLabel = vehicleLabel,
                lat = loc.latitude,
                lng = loc.longitude,
                speedKmh = speedKmh,
                heading = heading,
                batteryPercent = battery,
                online = true
            )
        }
    }

    private fun markOfflineAndStop() {
        try {
            fusedClient.removeLocationUpdates(locationCallback)
        } catch (_: Exception) { }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun readBatteryPercent(): Int {
        return try {
            val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
        } catch (_: Exception) {
            100
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_tracking),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notifikasi persisten selama pelacakan konvoi aktif."
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Konvoi Aktif • $groupId")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        try {
            fusedClient.removeLocationUpdates(locationCallback)
        } catch (_: Exception) { }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "ConvoyLocService"
        private const val CHANNEL_ID = "konvoi_tracking_fg"
        private const val NOTIFICATION_ID = 8001

        const val ACTION_START = "com.example.action.START_TRACKING"
        const val ACTION_STOP = "com.example.action.STOP_TRACKING"
        const val EXTRA_GROUP_ID = "group_id"
        const val EXTRA_DISPLAY_NAME = "display_name"
        const val EXTRA_PHONE = "phone"
        const val EXTRA_VEHICLE = "vehicle"

        fun start(
            context: Context,
            groupId: String,
            displayName: String,
            phone: String,
            vehicleLabel: String
        ) {
            val intent = Intent(context, ConvoyLocationService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_GROUP_ID, groupId)
                putExtra(EXTRA_DISPLAY_NAME, displayName)
                putExtra(EXTRA_PHONE, phone)
                putExtra(EXTRA_VEHICLE, vehicleLabel)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ConvoyLocationService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
