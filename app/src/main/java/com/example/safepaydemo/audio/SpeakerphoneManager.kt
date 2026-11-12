package com.example.safepaydemo.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

class SpeakerphoneManager(context: Context) {

    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /**
     * Called when a phone call connects (EXTRA_STATE_OFFHOOK).
     * Enforces conditional routing: auto-enables loudspeaker ONLY if caller is unknown/unsaved (!isSavedContact).
     * For saved contacts, speakerphone routing remains manual so normal calls are undisturbed.
     */
    fun onCallConnected(isSavedContact: Boolean) {
        if (!isSavedContact) {
            enableSpeakerphone()
        }
    }

    /**
     * Toggles speakerphone manually, overriding automated rules if requested by the user/UI.
     */
    fun setManualSpeakerphone(enabled: Boolean) {
        if (enabled) {
            enableSpeakerphone()
        } else {
            restoreNormalAudio()
        }
    }

    /**
     * Programmatically turns on the loudspeaker across Android versions.
     */
    fun enableSpeakerphone() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = audioManager.availableCommunicationDevices
                val speakerDevice = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                speakerDevice?.let { audioManager.setCommunicationDevice(it) }
            } else {
                @Suppress("DEPRECATION")
                audioManager.mode = AudioManager.MODE_IN_CALL
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = true
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Restores normal audio routing when a call ends or manual toggle is turned off.
     */
    fun restoreNormalAudio() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
                @Suppress("DEPRECATION")
                audioManager.mode = AudioManager.MODE_NORMAL
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
