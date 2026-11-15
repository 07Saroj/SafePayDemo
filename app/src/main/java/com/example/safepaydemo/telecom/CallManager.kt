package com.example.safepaydemo.telecom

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
import com.example.safepaydemo.helper.ContactHelper
import com.example.safepaydemo.ui.incall.InCallActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

object CallManager {

    private const val TAG = "CallManager"

    @Volatile
    var activeCall: Call? = null
        private set

    private var inCallServiceRef: WeakReference<InCallService>? = null

    private var isSimulatedCall = false
    private var demoRingtone: Ringtone? = null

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

    fun startSimulatedIncomingCall(
        context: Context,
        callerName: String = "Unknown Caller",
        phoneNumber: String = "+91 80562 14389",
    ) {
        isSimulatedCall = true
        _callerName.value = callerName
        _phoneNumber.value = phoneNumber
        _isSavedContact.value = false
        _isCallGuardArmed.value = true
        _callState.value = Call.STATE_RINGING

        try {
            val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            demoRingtone = RingtoneManager.getRingtone(context.applicationContext, ringtoneUri)
            demoRingtone?.play()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to play demo ringtone", e)
        }

        val intent = Intent(context, InCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        context.startActivity(intent)
    }

    fun setService(service: InCallService?) {
        inCallServiceRef = service?.let { WeakReference(it) }
    }

    @Suppress("DEPRECATION")
    fun setCall(call: Call, context: Context) {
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

        // Unknown / unsaved callers automatically arm Call Guard by default
        _isCallGuardArmed.value = !callerInfo.isSavedContact
    }

    fun answerCall(armGuard: Boolean) {
        if (isSimulatedCall) {
            demoRingtone?.stop()
            demoRingtone = null
            _isCallGuardArmed.value = armGuard || (!isSavedContact.value)
            _callState.value = Call.STATE_ACTIVE
            return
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
        _callState.value = Call.STATE_DISCONNECTED
        isSimulatedCall = false
    }

    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("MissingPermission")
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
    }
}
