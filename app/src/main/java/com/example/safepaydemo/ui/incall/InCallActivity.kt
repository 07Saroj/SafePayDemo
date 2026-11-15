package com.example.safepaydemo.ui.incall
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.telecom.Call
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.safepaydemo.model.RiskLevel
import com.example.safepaydemo.telecom.CallManager
import com.example.safepaydemo.ui.theme.SafePayDemoTheme

class InCallActivity : ComponentActivity() {

    private val viewModel: InCallViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val prefs = getSharedPreferences("safepay_demo_prefs", MODE_PRIVATE)
        val showDemoTranscript = prefs.getBoolean("show_live_transcript_demo", false)
        viewModel.setShowTranscriptDemo(showDemoTranscript)

        setContent {
            SafePayDemoTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()

                var lastVibratedLevel by remember {
                    mutableStateOf(RiskLevel.SAFE)
                }

                LaunchedEffect(state.riskLevel) {
                    if ((state.riskLevel == RiskLevel.ALERT) && (lastVibratedLevel != RiskLevel.ALERT)) {
                        lastVibratedLevel = RiskLevel.ALERT
                        vibrateAlert()
                    }
                }

                LaunchedEffect(state.callState) {
                    if (state.callState == Call.STATE_DISCONNECTED) {
                        finish()
                    }
                }

                if (state.callState == Call.STATE_RINGING) {
                    IncomingCallView(
                        callerName = state.callerName,
                        phoneNumber = state.phoneNumber,
                        isSavedContact = state.isSavedContact,
                        onAnswer = { armGuard ->
                            CallManager.answerCall(armGuard)
                        },
                        onReject = {
                            CallManager.rejectCall()
                        },
                    )
                } else {
                    ActiveCallView(
                        callerName = state.callerName,
                        phoneNumber = state.phoneNumber,
                        callState = state.callState,
                        isCallGuardArmed = state.isCallGuardArmed,
                        isMuted = state.isMuted,
                        isSpeakerOn = state.isSpeakerOn,
                        callDurationSeconds = state.callDurationSeconds,
                        riskProbability = state.riskProbability,
                        riskLevel = state.riskLevel,
                        matchedKeywords = state.matchedKeywords,
                        transcript = state.transcript,
                        showTranscriptDemo = state.showTranscriptDemo,
                        onHangUp = {
                            CallManager.hangUp()
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    @Suppress("DEPRECATION")
    private fun vibrateAlert() {
        try {
            val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                getSystemService(VIBRATOR_SERVICE) as Vibrator
            }
            if (vibrator.hasVibrator()) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(500L, VibrationEffect.DEFAULT_AMPLITUDE),
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
