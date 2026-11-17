package com.example.safepaydemo.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Debug
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.example.safepaydemo.R
import com.example.safepaydemo.audio.SpeakerphoneManager
import com.example.safepaydemo.data.local.SafePayDatabase
import com.example.safepaydemo.data.local.ScamLogEntity
import com.example.safepaydemo.helper.ProtectedAppsRepository
import com.example.safepaydemo.model.FraudClassifier
import com.example.safepaydemo.model.RiskLevel
import com.example.safepaydemo.model.ScamKeywordMatcher
import com.example.safepaydemo.speech.SpeechEvent
import com.example.safepaydemo.stt.WhisperSpeechCaptureManager
import com.example.safepaydemo.telecom.CallManager
import com.example.safepaydemo.ui.FloatingAlertOverlay
import com.example.safepaydemo.ui.incall.InCallActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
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
    private var smoothedProbability = 0f
    private var consecutiveRiskyWindows = 0
    private val accumulatedMatchedKeywords = mutableSetOf<String>()

    @Volatile
    private var isMonitoringActive = false

    @Volatile
    private var isLogSavedForCurrentCall = false

    @Volatile
    private var monitoringStartElapsedMs = 0L

    @Volatile
    private var firstAlertLoggedForCurrentCall = false

    private var autoRecedeJob: Job? = null
    private var simulationScheduleJob: Job? = null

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

        // Lightweight watcher for payment apps or YouTube in foreground during risky calls
        serviceScope.launch {
            while (true) {
                delay(1500)
                if (isMonitoringActive && (maxRiskLevel == RiskLevel.WARNING || maxRiskLevel == RiskLevel.ALERT)) {
                    val isPaymentAppInForeground = withContext(Dispatchers.IO) {
                        checkForegroundPaymentApp()
                    }
                    withContext(Dispatchers.Main) {
                        overlay?.setForegroundPaymentApp(isPaymentAppInForeground)
                        if (isPaymentAppInForeground) {
                            scheduleAutoRecedeTimer()
                        }
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RESTORE_BANNER -> {
                overlay?.setBannerMinimized(false)
                scheduleAutoRecedeTimer()
                updateNotificationContent(currentPhoneNumber, currentContactName, currentIsSavedContact)
            }

            ACTION_SCHEDULE_SIMULATED_CALL -> {
                val delaySec = intent.getIntExtra(EXTRA_DELAY_SECONDS, 5)
                val callerName = intent.getStringExtra(EXTRA_CALLER_NAME) ?: "Unknown Caller"
                val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER) ?: "+91 80562 14389"

                createNotificationChannel()
                val notification = buildNotification(phoneNumber, callerName, false)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "startForeground for simulation failed", e)
                }

                simulationScheduleJob?.cancel()
                simulationScheduleJob = serviceScope.launch {
                    delay(delaySec * 1000L)
                    CallManager.triggerSimulatedRinging(applicationContext, callerName, phoneNumber)
                    postHeadsUpSimulatedCallNotification(callerName, phoneNumber)
                }
            }

            ACTION_ANSWER_SIMULATED_CALL -> {
                cancelSimulatedCallNotification()
                CallManager.answerCall(true)
                val callIntent = Intent(this, InCallActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP,
                    )
                }
                runCatching { startActivity(callIntent) }
            }

            ACTION_REJECT_SIMULATED_CALL -> {
                cancelSimulatedCallNotification()
                CallManager.rejectCall()
            }

            ACTION_START_OVERLAY -> {
                cancelSimulatedCallNotification()
                val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER) ?: ""
                val isSavedContact = intent.getBooleanExtra(EXTRA_IS_SAVED_CONTACT, false)
                val contactName = intent.getStringExtra(EXTRA_CONTACT_NAME) ?: ""

                val prefs = getSharedPreferences("safepay_demo_prefs", MODE_PRIVATE)
                val showDemoTranscript = prefs.getBoolean("show_live_transcript_demo", false)

                if (isMonitoringActive && currentPhoneNumber == phoneNumber && phoneNumber.isNotBlank()) {
                    Log.d(TAG, "Overlay monitoring already active for $phoneNumber; ensuring UI attached.")
                    createNotificationChannel()
                    updateNotificationContent(phoneNumber, contactName, isSavedContact)
                    if (Settings.canDrawOverlays(this)) {
                        overlay?.show(phoneNumber, isSavedContact, contactName)
                    }
                    return START_NOT_STICKY
                }

                isMonitoringActive = true
                isLogSavedForCurrentCall = false
                monitoringStartElapsedMs = SystemClock.elapsedRealtime()
                firstAlertLoggedForCurrentCall = false
                currentPhoneNumber = phoneNumber
                currentContactName = contactName
                currentIsSavedContact = isSavedContact
                maxRiskProbability = 0f
                maxRiskLevel = RiskLevel.SAFE
                smoothedProbability = 0f
                consecutiveRiskyWindows = 0
                lastClassifiedText = ""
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

                if (CallManager.isSimulatedCall || CallManager.activeCall == null) {
                    speakerphoneManager.onCallConnected(isSavedContact)
                }

                if (Settings.canDrawOverlays(this)) {
                    if (overlay == null) {
                        overlay = FloatingAlertOverlay(
                            context = this,
                            speakerphoneManager = speakerphoneManager,
                            onMinimizeBannerRequest = {
                                minimizeBannerToNotificationTray()
                            },
                            onEndCallRequest = {
                                autoRecedeJob?.cancel()
                                CallManager.hangUp()
                                stopOverlayService()
                            },
                        )
                    }
                    overlay?.setShowTranscript(showDemoTranscript)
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

    private fun scheduleAutoRecedeTimer() {
        autoRecedeJob?.cancel()
        autoRecedeJob = serviceScope.launch {
            delay(6000L)
            minimizeBannerToNotificationTray()
        }
    }

    private fun minimizeBannerToNotificationTray() {
        autoRecedeJob?.cancel()
        overlay?.setBannerMinimized(true)
        updateNotificationContent(currentPhoneNumber, "Risk Alert Minimized • Tap to view alert", currentIsSavedContact)
    }

    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("MissingPermission")
    private fun checkForegroundPaymentApp(): Boolean = runCatching {
        val usm = getSystemService(USAGE_STATS_SERVICE) as? UsageStatsManager ?: return false
        val time = System.currentTimeMillis()
        val events = usm.queryEvents(time - 120_000L, time) ?: return false
        val event = UsageEvents.Event()
        var latestPackage = ""

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                val pkg = event.packageName ?: ""
                if (pkg.isNotBlank() && pkg != packageName) {
                    latestPackage = pkg
                }
            }
        }
        val enabledTargets = ProtectedAppsRepository.getEnabledPackages(applicationContext)
        val isPaymentApp = latestPackage in enabledTargets
        if (isPaymentApp) {
            Log.i(TAG, "UsageEvents detected protected payment/demo app in foreground: $latestPackage")
        }
        isPaymentApp
    }.getOrDefault(false)

    private fun postHeadsUpSimulatedCallNotification(callerName: String, phoneNumber: String) {
        createSimulatedCallNotificationChannel()

        val callerPerson = Person.Builder()
            .setName(callerName)
            .setImportant(true)
            .build()

        val declineIntent = Intent(this, SafePayOverlayService::class.java).apply {
            action = ACTION_REJECT_SIMULATED_CALL
        }
        val declinePendingIntent = PendingIntent.getService(
            this, 2003, declineIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val answerIntent = Intent(this, SafePayOverlayService::class.java).apply {
            action = ACTION_ANSWER_SIMULATED_CALL
        }
        val answerPendingIntent = PendingIntent.getService(
            this, 2004, answerIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val inCallIntent = Intent(this, InCallActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this, 2002, inCallIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(this, SIMULATED_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(callerName)
            .setContentText("Incoming SafePay Call ($phoneNumber)")
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(callerPerson, declinePendingIntent, answerPendingIntent))
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(SIMULATED_NOTIFICATION_ID, notification)

        runCatching { startActivity(inCallIntent) }
    }

    private fun cancelSimulatedCallNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(SIMULATED_NOTIFICATION_ID)
    }

    private fun createSimulatedCallNotificationChannel() {
        val channel = NotificationChannel(
            SIMULATED_CHANNEL_ID,
            "Simulated Incoming Calls",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Heads-up notification channel for SafePay simulated incoming call alerts"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    private fun onSpeechEvent(event: SpeechEvent) {
        if (!isMonitoringActive) return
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
    private var lastClassifiedText = ""
    private suspend fun runInferenceLoop() {
        for (text in inferenceRequests) {
            if (!isMonitoringActive) continue

            val wordCount = text.split(WHITESPACE).count { it.isNotEmpty() }
            if (wordCount < MIN_WORDS_FOR_MODEL || text == lastClassifiedText) {
                continue
            }
            lastClassifiedText = text
            val keywordResult = ScamKeywordMatcher.evaluate(text)
            val modelProbability = try {
                classifier?.predict(text) ?: 0f
            } catch (e: Exception) {
                Log.e(TAG, "Inference failed for text: \"$text\"", e)
                0f
            }

            // Pure BERT model evaluation with EMA temporal smoothing to reject single-window OOD spikes
            smoothedProbability = if (smoothedProbability == 0f) {
                modelProbability
            } else {
                0.65f * modelProbability + 0.35f * smoothedProbability
            }

            val rawLevel = RiskLevel.fromProbability(smoothedProbability)
            if (rawLevel == RiskLevel.WARNING || rawLevel == RiskLevel.ALERT) {
                consecutiveRiskyWindows++
            } else {
                consecutiveRiskyWindows = 0
            }

            // Require at least 2 consecutive risky windows from the BERT model before escalating
            val effectiveLevel = if (consecutiveRiskyWindows >= 2) rawLevel else RiskLevel.SAFE
            val effectiveProbability = if (effectiveLevel == RiskLevel.SAFE) {
                minOf(smoothedProbability, RiskLevel.WARNING_THRESHOLD - 0.01f)
            } else {
                smoothedProbability
            }

            val previousLevel = maxRiskLevel
            if (effectiveProbability > maxRiskProbability) {
                maxRiskProbability = effectiveProbability
                maxRiskLevel = effectiveLevel
            }
            accumulatedMatchedKeywords.addAll(keywordResult.matchedKeywords)

            withContext(Dispatchers.Main) {
                if (!isMonitoringActive) return@withContext
                overlay?.updateRisk(
                    probability = effectiveProbability,
                    level = effectiveLevel,
                    matchedKeywords = keywordResult.matchedKeywords,
                )
                CallManager.updateLiveRisk(
                    probability = effectiveProbability,
                    level = effectiveLevel,
                    matchedKeywords = keywordResult.matchedKeywords.toList(),
                    transcript = text,
                )
                if ((effectiveLevel == RiskLevel.WARNING || effectiveLevel == RiskLevel.ALERT) && !firstAlertLoggedForCurrentCall) {
                    firstAlertLoggedForCurrentCall = true
                    val e2eMs = SystemClock.elapsedRealtime() - monitoringStartElapsedMs
                    val pssMb = Debug.getPss() / 1024.0
                    Log.i(
                        "SafePayBench",
                        String.format(
                            java.util.Locale.US,
                            "E2E_ALERT | level=%s | prob=%.4f | time_since_call_start_ms=%d | app_pss_mb=%.1f | keywords=%s",
                            effectiveLevel.name,
                            effectiveProbability,
                            e2eMs,
                            pssMb,
                            keywordResult.matchedKeywords.joinToString(";"),
                        ),
                    )
                }
                if ((effectiveLevel == RiskLevel.WARNING || effectiveLevel == RiskLevel.ALERT) && (previousLevel == RiskLevel.SAFE)) {
                    scheduleAutoRecedeTimer()
                }
            }
        }
    }

    private fun stopOverlayService() {
        isMonitoringActive = false
        autoRecedeJob?.cancel()
        simulationScheduleJob?.cancel()
        cancelSimulatedCallNotification()
        saveCallLogToDatabase()
        speechManager?.stop(flush = false)
        speakerphoneManager.restoreNormalAudio()
        overlay?.dismiss()
        overlay = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun saveCallLogToDatabase() {
        if (isLogSavedForCurrentCall) return
        isLogSavedForCurrentCall = true

        val fullTranscript = (segments + currentPartial).filter { it.isNotBlank() }.joinToString(" ")
        // Save call log for both WARNING and ALERT levels (or if transcript is recorded)
        if (fullTranscript.isBlank() && maxRiskLevel == RiskLevel.SAFE) return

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
                Log.i(TAG, "Persisted call scam log to database: level=${log.maxRiskLevel}")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to persist call scam log", e)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isMonitoringActive = false
        autoRecedeJob?.cancel()
        simulationScheduleJob?.cancel()
        cancelSimulatedCallNotification()
        saveCallLogToDatabase()
        serviceJob.cancel()

        val speechToRelease = speechManager
        speechManager = null

        val classifierToClose = classifier
        classifier = null

        speakerphoneManager.restoreNormalAudio()
        overlay?.dismiss()
        overlay = null

        CoroutineScope(Dispatchers.IO).launch {
            runCatching { speechToRelease?.release() }
            runCatching { classifierToClose?.close() }
        }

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

    private fun updateNotificationContent(number: String, title: String, isSaved: Boolean) {
        val notification = buildNotification(number, title, isSaved)
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, notification)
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

        val restoreIntent = Intent(this, SafePayOverlayService::class.java).apply {
            action = ACTION_RESTORE_BANNER
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val restorePendingIntent = PendingIntent.getService(this, 1005, restoreIntent, pendingFlags)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText("$callerDisplayText • $subText")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(restorePendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val TAG = "SafePayOverlayService"
        const val ACTION_START_OVERLAY = "com.example.safepaydemo.action.START_OVERLAY"
        const val ACTION_STOP_OVERLAY = "com.example.safepaydemo.action.STOP_OVERLAY"
        const val ACTION_SCHEDULE_SIMULATED_CALL = "com.example.safepaydemo.action.SCHEDULE_SIMULATED_CALL"
        const val ACTION_ANSWER_SIMULATED_CALL = "com.example.safepaydemo.action.ANSWER_SIMULATED_CALL"
        const val ACTION_REJECT_SIMULATED_CALL = "com.example.safepaydemo.action.REJECT_SIMULATED_CALL"
        const val ACTION_RESTORE_BANNER = "com.example.safepaydemo.action.RESTORE_BANNER"

        const val EXTRA_PHONE_NUMBER = "extra_phone_number"
        const val EXTRA_IS_SAVED_CONTACT = "extra_is_saved_contact"
        const val EXTRA_CONTACT_NAME = "extra_contact_name"
        const val EXTRA_DELAY_SECONDS = "extra_delay_seconds"
        const val EXTRA_CALLER_NAME = "extra_caller_name"

        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "safepay_call_guard_channel"
        private const val SIMULATED_CHANNEL_ID = "safepay_simulated_calls_v1"
        private const val SIMULATED_NOTIFICATION_ID = 2002
        private const val MAX_CONTEXT_WORDS = 80
        private const val MIN_WORDS_FOR_MODEL = 12
        private val WHITESPACE = Regex("\\s+")
    }
}