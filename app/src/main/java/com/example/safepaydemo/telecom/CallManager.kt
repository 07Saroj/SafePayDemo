package com.example.safepaydemo.telecom

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.safepaydemo.helper.ContactHelper
import com.example.safepaydemo.model.RiskLevel
import com.example.safepaydemo.service.SafePayOverlayService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

data class PostCallAlertContext(
    val callerName: String,
    val phoneNumber: String,
    val riskLevel: RiskLevel,
    val riskProbability: Float,
    val matchedKeywords: List<String>,
    val endedAtMs: Long,
)

object CallManager {

    private const val TAG = "CallManager"

    @Volatile
    var activeCall: Call? = null
        private set

    private var inCallServiceRef: WeakReference<InCallService>? = null

    @Volatile
    var isSimulatedCall = false
        private set

    private var demoRingtone: Ringtone? = null
    private var appContext: Context? = null

    private val _callState = MutableStateFlow(Call.STATE_DISCONNECTED)
    val callState: StateFlow<Int> = _callState.asStateFlow()

    private val _isCallGuardArmed = MutableStateFlow(true)
    val isCallGuardArmed: StateFlow<Boolean> = _isCallGuardArmed.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(false)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _phoneNumber = MutableStateFlow("")
    val phoneNumber: StateFlow<String> = _phoneNumber.asStateFlow()

    private val _callerName = MutableStateFlow("")
    val callerName: StateFlow<String> = _callerName.asStateFlow()

    private val _isSavedContact = MutableStateFlow(false)
    val isSavedContact: StateFlow<Boolean> = _isSavedContact.asStateFlow()

    private val _postCallAlert = MutableStateFlow<PostCallAlertContext?>(null)
    val postCallAlert: StateFlow<PostCallAlertContext?> = _postCallAlert.asStateFlow()

    @Volatile
    private var peakRiskProbability = 0f

    @Volatile
    private var peakRiskLevel = RiskLevel.SAFE

    private val peakMatchedKeywords = mutableSetOf<String>()

    // Shared live risk state driven by SafePayOverlayService as single pipeline owner
    val liveRiskProbability = MutableStateFlow(0f)
    val liveRiskLevel = MutableStateFlow(RiskLevel.SAFE)
    val liveMatchedKeywords = MutableStateFlow<List<String>>(emptyList())
    val liveTranscript = MutableStateFlow("")

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            Log.d(TAG, "Call state changed: $state")
            _callState.value = state
            when (state) {
                Call.STATE_ACTIVE -> {
                    silenceSystemRinger()
                    inCallServiceRef?.get()?.let { service ->
                        SafePayInCallService.cancelNotification(service)
                    }
                    if (_isCallGuardArmed.value) {
                        setSpeakerphone(true)
                    }
                }
                Call.STATE_DISCONNECTED -> {
                    silenceSystemRinger()
                    clearCall()
                }
            }
        }
    }

    fun clearPostCallAlert() {
        _postCallAlert.value = null
    }

    fun startSimulatedIncomingCall(
        context: Context,
        delaySeconds: Int = 5,
        callerName: String = "Unknown Caller",
        phoneNumber: String = "+91 80562 14389",
    ) {
        appContext = context.applicationContext

        val intent = Intent(context, SafePayOverlayService::class.java).apply {
            action = SafePayOverlayService.ACTION_SCHEDULE_SIMULATED_CALL
            putExtra(SafePayOverlayService.EXTRA_DELAY_SECONDS, delaySeconds)
            putExtra(SafePayOverlayService.EXTRA_CALLER_NAME, callerName)
            putExtra(SafePayOverlayService.EXTRA_PHONE_NUMBER, phoneNumber)
        }
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule simulated call", e)
        }
    }

    fun triggerSimulatedRinging(context: Context, name: String, number: String) {
        appContext = context.applicationContext
        isSimulatedCall = true
        _callerName.value = name
        _phoneNumber.value = number
        _isSavedContact.value = false
        _isCallGuardArmed.value = true
        _callState.value = Call.STATE_RINGING
        resetLiveRisk()

        try {
            val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            demoRingtone = RingtoneManager.getRingtone(context.applicationContext, ringtoneUri)
            demoRingtone?.play()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to play demo ringtone", e)
        }
    }

    fun updateLiveRisk(probability: Float, level: RiskLevel, matchedKeywords: List<String>, transcript: String) {
        if (_callState.value == Call.STATE_DISCONNECTED) return

        liveRiskProbability.value = probability
        liveRiskLevel.value = level
        liveMatchedKeywords.value = matchedKeywords
        liveTranscript.value = transcript

        if (probability >= peakRiskProbability) {
            peakRiskProbability = probability
            peakRiskLevel = level
        }
        peakMatchedKeywords.addAll(matchedKeywords)
    }

    private fun archivePostCallAlertIfRisky() {
        if (peakRiskLevel == RiskLevel.WARNING || peakRiskLevel == RiskLevel.ALERT) {
            val caller = _callerName.value.ifBlank { _phoneNumber.value.ifBlank { "Unknown Caller" } }
            _postCallAlert.value = PostCallAlertContext(
                callerName = caller,
                phoneNumber = _phoneNumber.value,
                riskLevel = peakRiskLevel,
                riskProbability = peakRiskProbability,
                matchedKeywords = peakMatchedKeywords.toList(),
                endedAtMs = System.currentTimeMillis(),
            )
        }
    }

    fun resetLiveRisk() {
        liveRiskProbability.value = 0f
        liveRiskLevel.value = RiskLevel.SAFE
        liveMatchedKeywords.value = emptyList()
        liveTranscript.value = ""
        peakRiskProbability = 0f
        peakRiskLevel = RiskLevel.SAFE
        peakMatchedKeywords.clear()
    }

    fun setService(service: InCallService?) {
        inCallServiceRef = service?.let { WeakReference(it) }
    }

    @Suppress("DEPRECATION")
    fun setCall(call: Call, context: Context) {
        appContext = context.applicationContext

        if (isSimulatedCall) {
            demoRingtone?.stop()
            demoRingtone = null
            isSimulatedCall = false
        }

        if ((activeCall != null) && (activeCall != call)) {
            activeCall?.unregisterCallback(callCallback)
        }

        activeCall = call
        call.registerCallback(callCallback)
        _callState.value = call.state

        val number = call.details?.handle?.schemeSpecificPart ?: ""
        _phoneNumber.value = number

        val callerInfo = ContactHelper.getCallerInfo(context, number)
        _callerName.value = callerInfo.contactName ?: number.ifBlank { "Unknown Caller" }
        _isSavedContact.value = callerInfo.isSavedContact

        _isCallGuardArmed.value = !callerInfo.isSavedContact
        resetLiveRisk()
    }

    fun answerCall(armGuard: Boolean) {
        if (isSimulatedCall) {
            demoRingtone?.stop()
            demoRingtone = null
            appContext?.let { ctx ->
                SafePayInCallService.cancelNotification(ctx)
            }
            val armed = armGuard || (!isSavedContact.value)
            _isCallGuardArmed.value = armed
            _callState.value = Call.STATE_ACTIVE

            appContext?.let { ctx ->
                val serviceIntent = Intent(ctx, SafePayOverlayService::class.java).apply {
                    action = SafePayOverlayService.ACTION_START_OVERLAY
                    putExtra(SafePayOverlayService.EXTRA_PHONE_NUMBER, phoneNumber.value)
                    putExtra(SafePayOverlayService.EXTRA_CONTACT_NAME, callerName.value)
                    putExtra(SafePayOverlayService.EXTRA_IS_SAVED_CONTACT, false)
                }
                try {
                    ContextCompat.startForegroundService(ctx, serviceIntent)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to start overlay service for simulated call", e)
                }
            }
            return
        }

        (inCallServiceRef?.get() ?: appContext)?.let { ctx ->
            SafePayInCallService.cancelNotification(ctx)
        }

        val call = activeCall ?: return
        _isCallGuardArmed.value = armGuard || (!isSavedContact.value)
        silenceSystemRinger()
        try {
            call.answer(VideoProfile.STATE_AUDIO_ONLY)
        } catch (e: Exception) {
            Log.e(TAG, "Error answering call", e)
        }
    }

    fun rejectCall() {
        if (isSimulatedCall) {
            stopSimulatedCall()
            return
        }

        val call = activeCall ?: return
        silenceSystemRinger()
        try {
            call.reject(false, null)
        } catch (e: Exception) {
            Log.e(TAG, "Error rejecting call", e)
        }
    }

    fun hangUp() {
        if (isSimulatedCall) {
            stopSimulatedCall()
            return
        }

        val call = activeCall ?: return
        silenceSystemRinger()
        try {
            call.disconnect()
        } catch (e: Exception) {
            Log.e(TAG, "Error disconnecting call", e)
        }
    }

    private fun stopSimulatedCall() {
        demoRingtone?.stop()
        demoRingtone = null

        appContext?.let { ctx ->
            runCatching {
                ctx.stopService(Intent(ctx, SafePayOverlayService::class.java))
            }
        }

        _callState.value = Call.STATE_DISCONNECTED
        isSimulatedCall = false
        archivePostCallAlertIfRisky()
        resetLiveRisk()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun silenceSystemRinger() {
        val service = inCallServiceRef?.get() ?: return
        try {
            val telecomManager = service.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            telecomManager?.silenceRinger()
        } catch (e: Exception) {
            Log.w(TAG, "silenceRinger fallback", e)
        }
        try {
            val audioManager = service.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager?.mode == AudioManager.MODE_RINGTONE) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            }
        } catch (e: Exception) {
            Log.w(TAG, "AudioManager mode reset failed", e)
        }
    }

    fun toggleMute() {
        val service = inCallServiceRef?.get() ?: return
        val newMute = !_isMuted.value
        try {
            service.setMuted(newMute)
            _isMuted.value = newMute
        } catch (e: Exception) {
            Log.e(TAG, "Error setting mute", e)
        }
    }

    fun toggleSpeaker() {
        val newSpeaker = !_isSpeakerOn.value
        setSpeakerphone(newSpeaker)
    }

    @Suppress("DEPRECATION")
    fun setSpeakerphone(enable: Boolean) {
        val service = inCallServiceRef?.get() ?: return
        try {
            val route = if (enable) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE
            service.setAudioRoute(route)
            _isSpeakerOn.value = enable
        } catch (e: Exception) {
            Log.e(TAG, "Error setting audio route", e)
        }
    }

    fun playDtmfTone(digit: Char) {
        val call = activeCall ?: return
        try {
            call.playDtmfTone(digit)
        } catch (e: Exception) {
            Log.e(TAG, "Error playing DTMF tone", e)
        }
    }

    fun stopDtmfTone() {
        val call = activeCall ?: return
        try {
            call.stopDtmfTone()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping DTMF tone", e)
        }
    }

    fun onAudioStateChanged(audioState: CallAudioState) {
        _isMuted.value = audioState.isMuted
        _isSpeakerOn.value = audioState.route == CallAudioState.ROUTE_SPEAKER
    }

    fun clearCall() {
        activeCall?.unregisterCallback(callCallback)
        activeCall = null
        inCallServiceRef = null
        _callState.value = Call.STATE_DISCONNECTED
        archivePostCallAlertIfRisky()
        resetLiveRisk()
    }
}
