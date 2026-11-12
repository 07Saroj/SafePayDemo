package com.example.safepaydemo.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.safepaydemo.helper.ContactHelper
import com.example.safepaydemo.service.SafePayOverlayService

class CallStateReceiver : BroadcastReceiver() {

    companion object {
        private var cachedIncomingNumber: String? = null
    }

    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

        // Only update cached incoming number if incomingNumber is non-null and non-blank.
        // Android 9+ fires PHONE_STATE twice on RINGING (once with null), so this prevents overwriting.
        if (!incomingNumber.isNullOrBlank()) {
            cachedIncomingNumber = incomingNumber
        }

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                val numberToQuery = if (!incomingNumber.isNullOrBlank()) incomingNumber else cachedIncomingNumber
                if (!numberToQuery.isNullOrBlank()) {
                    cachedIncomingNumber = numberToQuery
                }
            }

            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                val activeNumber = if (!incomingNumber.isNullOrBlank()) incomingNumber else cachedIncomingNumber
                val callerInfo = ContactHelper.getCallerInfo(context, activeNumber)

                val serviceIntent = Intent(context, SafePayOverlayService::class.java).apply {
                    action = SafePayOverlayService.ACTION_START_OVERLAY
                    putExtra(SafePayOverlayService.EXTRA_PHONE_NUMBER, callerInfo.number ?: "")
                    putExtra(SafePayOverlayService.EXTRA_IS_SAVED_CONTACT, callerInfo.isSavedContact)
                    putExtra(SafePayOverlayService.EXTRA_CONTACT_NAME, callerInfo.contactName ?: "")
                }
                try {
                    ContextCompat.startForegroundService(context, serviceIntent)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            TelephonyManager.EXTRA_STATE_IDLE -> {
                cachedIncomingNumber = null
                val serviceIntent = Intent(context, SafePayOverlayService::class.java).apply {
                    action = SafePayOverlayService.ACTION_STOP_OVERLAY
                }
                try {
                    context.startService(serviceIntent)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }
}
