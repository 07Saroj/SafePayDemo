package com.example.safepaydemo.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.safepaydemo.R
import com.example.safepaydemo.audio.SpeakerphoneManager
import com.example.safepaydemo.data.local.SafePayDatabase
import com.example.safepaydemo.data.local.ScamLogEntity
import com.example.safepaydemo.model.FraudClassifier
import com.example.safepaydemo.model.RiskLevel
import com.example.safepaydemo.model.ScamKeywordMatcher
import com.example.safepaydemo.speech.SpeechEvent
import com.example.safepaydemo.stt.WhisperSpeechCaptureManager
import com.example.safepaydemo.ui.FloatingAlertOverlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SafePayOverlayService : Service() {
    private lateinit var speakerphoneManager: SpeakerphoneManager
    private var overlay: FloatingAlertOverlay? = null
    private var speechManager: WhisperSpeechCaptureManager? = null
    private var classifier: FraudClassifier? = null
    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    private val inferenceRequests = Channel<String>(Channel.CONFLATED)
    private var segments = mutableListOf<String>()
    private var currentPartial = ""

    private var currentPhoneNumber = ""
    private var currentContactName = ""
    private var currentIsSavedContact = false
    private var maxRiskProbability = 0f
    private var maxRiskLevel = RiskLevel.SAFE
    private val accumulatedMatchedKeywords = mutableSetOf<String>()

    override fun onCreate() {
        super.onCreate()
        speakerphoneManager = SpeakerphoneManager(this)
        speechManager = WhisperSpeechCaptureManager(application)

        serviceScope.launch(Dispatchers.IO) {
            try {
                classifier = FraudClassifier.load(applicationContext)
                Log.i(TAG, "FraudClassifier loaded successfully in SafePayOverlayService")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load FraudClassifier in overlay service", e)
            }
        }

        serviceScope.launch(Dispatchers.Default) {
            runInferenceLoop()
        }

        serviceScope.launch {
            speechManager?.events?.collect { event ->
                onSpeechEvent(event)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_OVERLAY -> {
                val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER) ?: ""
                val isSavedContact = intent.getBooleanExtra(EXTRA_IS_SAVED_CONTACT, false)
                val contactName = intent.getStringExtra(EXTRA_CONTACT_NAME) ?: ""

                currentPhoneNumber = phoneNumber
                currentContactName = contactName
                currentIsSavedContact = isSavedContact
                maxRiskProbability = 0f
                maxRiskLevel = RiskLevel.SAFE
                accumulatedMatchedKeywords.clear()
                segments.clear()
                currentPartial = ""

                createNotificationChannel()
                val notification = buildNotification(phoneNumber, contactName, isSavedContact)

                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "startForeground failed", e)
                }

                speakerphoneManager.onCallConnected(isSavedContact)

                if (Settings.canDrawOverlays(this)) {
                    if (overlay == null) {
                        overlay = FloatingAlertOverlay(
                            context = this,
                            speakerphoneManager = speakerphoneManager,
                            onDismissRequest = ::stopOverlayService,
                        )
                    }
                    overlay?.show(
                        phoneNumber = phoneNumber,
                        isSavedContact = isSavedContact,
                        contactName = contactName,
                    )
                } else {
                    Log.w(TAG, "SYSTEM_ALERT_WINDOW permission missing; overlay view not attached.")
                }

                speechManager?.start()
            }

            ACTION_STOP_OVERLAY -> {
                stopOverlayService()
            }
        }
        return START_NOT_STICKY
    }

    private fun onSpeechEvent(event: SpeechEvent) {
        when (event) {
            is SpeechEvent.Partial -> {
                currentPartial = event.text
                overlay?.updateTranscript(contextWindow(segments, currentPartial))
                requestClassification()
            }
            is SpeechEvent.Final -> {
                segments.add(event.text)
                currentPartial = ""
                overlay?.updateTranscript(contextWindow(segments, currentPartial))
                requestClassification()
            }
            is SpeechEvent.Failure -> {
                Log.w(TAG, "Speech capture error: ${event.message}")
            }
        }
    }

    private fun requestClassification() {
        val text = contextWindow(segments, currentPartial)
        if (text.isNotBlank()) {
            inferenceRequests.trySend(text)
        }
    }

    private fun contextWindow(segments: List<String>, partial: String): String {
        val words = ArrayList<String>()
        for (segment in segments) words += segment.split(WHITESPACE)
        words += partial.split(WHITESPACE)
        return words.filter { it.isNotEmpty() }.takeLast(MAX_CONTEXT_WORDS).joinToString(" ")
    }

    private suspend fun runInferenceLoop() {
        for (text in inferenceRequests) {
            val keywordResult = ScamKeywordMatcher.evaluate(text)
            val modelProbability = try {
                classifier?.predict(text) ?: 0f
            } catch (e: Exception) {
                Log.e(TAG, "Inference failed for text: \"$text\"", e)
                0f
            }
            val fusedProbability = maxOf(modelProbability, keywordResult.hotlistRiskScore)
            val level = RiskLevel.fromProbability(fusedProbability)

            if (fusedProbability > maxRiskProbability) {
                maxRiskProbability = fusedProbability
                maxRiskLevel = level
            }
            accumulatedMatchedKeywords.addAll(keywordResult.matchedKeywords)

            withContext(Dispatchers.Main) {
                overlay?.updateRisk(
                    probability = fusedProbability,
                    level = level,
                    matchedKeywords = keywordResult.matchedKeywords,
                )
            }
        }
    }

    private fun stopOverlayService() {
        saveCallLogToDatabase()
        speechManager?.stop(flush = false)
        speakerphoneManager.restoreNormalAudio()
        overlay?.dismiss()
        overlay = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun saveCallLogToDatabase() {
        val fullTranscript = (segments + currentPartial).filter { it.isNotBlank() }.joinToString(" ")
        if ((fullTranscript.isBlank()) && (maxRiskProbability == 0f)) return

        val log = ScamLogEntity(
            phoneNumber = currentPhoneNumber,
            callerName = currentContactName.ifBlank { currentPhoneNumber.ifBlank { "Unknown Caller" } },
            isSavedContact = currentIsSavedContact,
            timestamp = System.currentTimeMillis(),
            maxRiskProbability = maxRiskProbability,
            maxRiskLevel = maxRiskLevel.name,
            matchedKeywords = accumulatedMatchedKeywords.joinToString(", "),
            fullTranscript = fullTranscript,
        )

        CoroutineScope(Dispatchers.IO).launch {
            try {
                SafePayDatabase.getInstance(applicationContext).scamLogDao().insertScamLog(log)
                Log.i(TAG, "Persisted call scam log to database")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to persist call scam log", e)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceJob.cancel()
        speechManager?.release()
        speechManager = null
        classifier?.close()
        classifier = null
        speakerphoneManager.restoreNormalAudio()
        overlay?.dismiss()
        overlay = null
        super.onDestroy()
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
        private const val TAG = "SafePayOverlayService"
        const val ACTION_START_OVERLAY = "com.example.safepaydemo.action.START_OVERLAY"
        const val ACTION_STOP_OVERLAY = "com.example.safepaydemo.action.STOP_OVERLAY"
        const val EXTRA_PHONE_NUMBER = "extra_phone_number"
        const val EXTRA_IS_SAVED_CONTACT = "extra_is_saved_contact"
        const val EXTRA_CONTACT_NAME = "extra_contact_name"
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "safepay_call_guard_channel"
        private const val MAX_CONTEXT_WORDS = 80
        private val WHITESPACE = Regex("\\s+")
    }
}
