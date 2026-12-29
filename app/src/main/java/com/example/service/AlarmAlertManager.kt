package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

object AlarmAlertManager {
    const val ALARM_CHANNEL_ID = "konvoi_alarm_high_priority"
    private const val ALARM_NOTIFICATION_ID = 9001

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var sirenJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                ALARM_CHANNEL_ID,
                context.getString(R.string.notif_channel_alarm),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Peringatan keras saat anggota konvoi mengirim SOS atau tertinggal."
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500, 200, 800)
                setSound(soundUri, attrs)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun triggerEmergencyAlert(
        context: Context,
        senderName: String,
        reasonTitle: String,
        note: String,
        isTest: Boolean = false
    ) {
        ensureNotificationChannel(context)
        postHighPriorityNotification(context, senderName, reasonTitle, note, isTest)
        startSirenLoop(context, maxDurationMs = if (isTest) 4500L else 20000L)
    }

    private fun postHighPriorityNotification(
        context: Context,
        senderName: String,
        reasonTitle: String,
        note: String,
        isTest: Boolean
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (isTest) "Uji Sirine Konvoi" else "🚨 ALARM DARURAT: $reasonTitle"
        val body = buildString {
            append(senderName)
            if (note.isNotBlank()) {
                append(" — ")
                append(note)
            }
        }
        val notification = NotificationCompat.Builder(context, ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .build()
        try {
            manager.notify(ALARM_NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            Log.w("AlarmAlert", "POST_NOTIFICATIONS denied: ${e.message}")
        }
    }

    fun startSirenLoop(context: Context, maxDurationMs: Long = 20000L) {
        stopSiren(context)
        val appContext = context.applicationContext
        sirenJob = scope.launch {
            val start = System.currentTimeMillis()
            val generator = try {
                ToneGenerator(AudioManager.STREAM_ALARM, 100)
            } catch (e: Exception) {
                Log.w("AlarmAlert", "ToneGenerator unavailable: ${e.message}")
                null
            }
            toneGenerator = generator
            try {
                while (isActive && System.currentTimeMillis() - start < maxDurationMs) {
                    generator?.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 450)
                    vibratePulse(appContext)
                    delay(750L)
                }
            } finally {
                try {
                    generator?.stopTone()
                    generator?.release()
                } catch (_: Exception) { }
                if (toneGenerator === generator) toneGenerator = null
            }
        }
    }

    fun stopSiren(context: Context) {
        sirenJob?.cancel()
        sirenJob = null
        try {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        } catch (_: Exception) { }
        toneGenerator = null
        try {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.cancel(ALARM_NOTIFICATION_ID)
        } catch (_: Exception) { }
    }

    private fun vibratePulse(context: Context) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(380L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(380L)
            }
        } catch (_: Exception) { }
    }
}
