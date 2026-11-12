package com.example.safepaydemo.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.safepaydemo.R
import com.example.safepaydemo.audio.SpeakerphoneManager

class SafePayOverlayService : Service() {

    private lateinit var speakerphoneManager: SpeakerphoneManager

    override fun onCreate() {
        super.onCreate()
        speakerphoneManager = SpeakerphoneManager(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_OVERLAY -> {
                val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER)
                val isSavedContact = intent.getBooleanExtra(EXTRA_IS_SAVED_CONTACT, false)
                val contactName = intent.getStringExtra(EXTRA_CONTACT_NAME)

                createNotificationChannel()
                val notification = buildNotification(phoneNumber, contactName, isSavedContact)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }

                speakerphoneManager.onCallConnected(isSavedContact)
            }

            ACTION_STOP_OVERLAY -> {
                stopOverlayService()
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        speakerphoneManager.restoreNormalAudio()
        super.onDestroy()
    }

    private fun stopOverlayService() {
        speakerphoneManager.restoreNormalAudio()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        val name = getString(R.string.notification_channel_name)
        val importance = NotificationManager.IMPORTANCE_LOW
        val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
            description = "Notification channel for SafePay active call guard"
        }
        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }

    private fun buildNotification(
        phoneNumber: String?,
        contactName: String?,
        isSavedContact: Boolean,
    ): Notification {
        val callerDisplayText = when {
            !contactName.isNullOrEmpty() -> contactName
            !phoneNumber.isNullOrEmpty() -> phoneNumber
            else -> "Active Call"
        }
        val subText = if (isSavedContact) "Saved Contact" else "Unknown Caller - Auto Speaker active"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText("$callerDisplayText • $subText")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val ACTION_START_OVERLAY = "com.example.safepaydemo.action.START_OVERLAY"
        const val ACTION_STOP_OVERLAY = "com.example.safepaydemo.action.STOP_OVERLAY"

        const val EXTRA_PHONE_NUMBER = "extra_phone_number"
        const val EXTRA_IS_SAVED_CONTACT = "extra_is_saved_contact"
        const val EXTRA_CONTACT_NAME = "extra_contact_name"

        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "safepay_call_guard_channel"
    }
}
