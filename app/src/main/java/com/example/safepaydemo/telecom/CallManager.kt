package com.example.safepaydemo.telecom

import android.content.Context
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.util.Log
import com.example.safepaydemo.helper.ContactHelper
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
            if (state == Call.STATE_DISCONNECTED) {
                clearCall()
            }
        }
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
        val call = activeCall ?: return
        _isCallGuardArmed.value = armGuard || (!isSavedContact.value)
        try {
            call.answer(VideoProfile.STATE_AUDIO_ONLY)
            if (_isCallGuardArmed.value) {
                setSpeakerphone(true)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error answering call", e)
        }
    }

    fun rejectCall() {
        val call = activeCall ?: return
        try {
            call.reject(false, null)
        } catch (e: Exception) {
            Log.e(TAG, "Error rejecting call", e)
        }
    }

    fun hangUp() {
        val call = activeCall ?: return
        try {
            call.disconnect()
        } catch (e: Exception) {
            Log.e(TAG, "Error disconnecting call", e)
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
