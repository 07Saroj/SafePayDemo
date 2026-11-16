package com.example.safepaydemo.telecom

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.safepaydemo.R
import com.example.safepaydemo.helper.ContactHelper
import com.example.safepaydemo.service.SafePayOverlayService
import com.example.safepaydemo.ui.incall.InCallActivity

class SafePayInCallService : InCallService() {

    @Suppress("DEPRECATION")
    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        Log.i(TAG, "onCallAdded: ${call.details}")
        CallManager.setService(this)
        CallManager.setCall(call, applicationContext)

        if (call.state == Call.STATE_RINGING) {
            postIncomingCallNotification(call)
        }

        val intent = Intent(this, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        runCatching {
            startActivity(intent)
        }.onFailure { e ->
            Log.e(TAG, "Failed to start InCallActivity directly from onCallAdded", e)
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        Log.i(TAG, "onCallRemoved")
        cancelIncomingCallNotification()
        CallManager.clearCall()
        runCatching {
            stopService(Intent(this, SafePayOverlayService::class.java))
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        @Suppress("DEPRECATION")
        super.onCallAudioStateChanged(audioState)
        CallManager.onAudioStateChanged(audioState)
    }

    override fun onDestroy() {
        cancelIncomingCallNotification()
        CallManager.setService(null)
        super.onDestroy()
    }

    fun cancelIncomingCallNotification() {
        cancelNotification(this)
    }

    private fun postIncomingCallNotification(call: Call) {
        val number = call.details?.handle?.schemeSpecificPart ?: ""
        val callerInfo = ContactHelper.getCallerInfo(this, number)
        val displayName = callerInfo.contactName ?: number.ifBlank { "Incoming Call" }

        createNotificationChannel()

        val intent = Intent(this, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val fullScreenPendingIntent = PendingIntent.getActivity(this, 0, intent, pendingFlags)

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(displayName)
            .setContentText("Incoming SafePay Call")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()

        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Incoming Calls",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Channel for SafePay full-screen incoming call alerts"
            setSound(null, null)
            enableVibration(false)
        }
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "SafePayInCallService"
        private const val CHANNEL_ID = "safepay_incoming_calls_silent_v2"
        private const val NOTIFICATION_ID = 2002

        fun cancelNotification(context: Context) {
            val nm = context.getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFICATION_ID)
        }
    }
}
