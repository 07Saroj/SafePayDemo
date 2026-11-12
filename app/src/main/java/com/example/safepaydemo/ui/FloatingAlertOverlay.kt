package com.example.safepaydemo.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.safepaydemo.audio.SpeakerphoneManager
import com.example.safepaydemo.model.RiskLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class OverlayState(
    val callerName: String = "",
    val phoneNumber: String = "",
    val isSavedContact: Boolean = false,
    val isSpeakerphoneOn: Boolean = false,
    val riskProbability: Float = 0f,
    val riskLevel: RiskLevel = RiskLevel.SAFE,
    val matchedKeywords: List<String> = emptyList(),
    val transcript: String = "",
    val isDismissed: Boolean = false,
)

class FloatingAlertOverlay(
    private val context: Context,
    private val speakerphoneManager: SpeakerphoneManager,
    private val onDismissRequest: () -> Unit,
) : LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: View? = null

    private val _state = MutableStateFlow(OverlayState())
    val state: StateFlow<OverlayState> = _state.asStateFlow()

    private var lastVibratedRiskLevel: RiskLevel = RiskLevel.SAFE

    init {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show(phoneNumber: String, isSavedContact: Boolean, contactName: String) {
        if (overlayView != null) return

        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)

        _state.update {
            it.copy(
                phoneNumber = phoneNumber,
                isSavedContact = isSavedContact,
                callerName = contactName.ifBlank { phoneNumber.ifBlank { "Unknown Caller" } },
                isSpeakerphoneOn = !isSavedContact,
            )
        }

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 100
        }

        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(this@FloatingAlertOverlay)
            setViewTreeSavedStateRegistryOwner(this@FloatingAlertOverlay)

            setContent {
                val overlayState by state.collectAsState()
                FloatingOverlayContent(
                    state = overlayState,
                    onToggleSpeakerphone = { enabled ->
                        speakerphoneManager.setManualSpeakerphone(enabled)
                        _state.update { current -> current.copy(isSpeakerphoneOn = enabled) }
                    },
                    onDismiss = {
                        _state.update { current -> current.copy(isDismissed = true) }
                        onDismissRequest()
                    },
                    onDrag = { dx, dy ->
                        layoutParams.x += dx.toInt()
                        layoutParams.y += dy.toInt()
                        try {
                            windowManager.updateViewLayout(this, layoutParams)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    },
                )
            }
        }

        overlayView = composeView
        try {
            windowManager.addView(composeView, layoutParams)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun updateRisk(probability: Float, level: RiskLevel, matchedKeywords: List<String>) {
        val previousLevel = _state.value.riskLevel
        _state.update {
            it.copy(
                riskProbability = probability,
                riskLevel = level,
                matchedKeywords = matchedKeywords,
            )
        }

        if (level == RiskLevel.ALERT && previousLevel != RiskLevel.ALERT && lastVibratedRiskLevel != RiskLevel.ALERT) {
            lastVibratedRiskLevel = RiskLevel.ALERT
            vibrateOnce()
        }
    }

    fun updateTranscript(text: String) {
        _state.update { it.copy(transcript = text) }
    }

    fun dismiss() {
        if (overlayView != null) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            try {
                windowManager.removeView(overlayView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            overlayView = null
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrateOnce() {
        try {
            val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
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

@Composable
fun FloatingOverlayContent(
    state: OverlayState,
    onToggleSpeakerphone: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onDrag: (Float, Float) -> Unit,
) {
    if (state.isDismissed) return

    val containerColor by animateColorAsState(
        targetValue = when (state.riskLevel) {
            RiskLevel.SAFE -> Color(0xFF1E293B)
            RiskLevel.WARNING -> Color(0xFFB45309)
            RiskLevel.ALERT -> Color(0xFFB91C1C)
        },
        label = "containerColor",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .padding(8.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            },
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            when (state.riskLevel) {
                RiskLevel.SAFE -> SafeMonitoringCard(state, onToggleSpeakerphone)
                RiskLevel.WARNING -> WarningRiskCard(state, onToggleSpeakerphone)
                RiskLevel.ALERT -> RedAlertCard(state, onToggleSpeakerphone, onDismiss)
            }
        }
    }
}

@Composable
private fun SafeMonitoringCard(
    state: OverlayState,
    onToggleSpeakerphone: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = "Safe",
                tint = Color(0xFF10B981),
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = state.callerName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = state.transcript.ifBlank { "SafePay Call Guard Active" },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.LightGray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        IconButton(onClick = { onToggleSpeakerphone(!state.isSpeakerphoneOn) }) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = "Speakerphone",
                tint = if (state.isSpeakerphoneOn) Color(0xFF10B981) else Color.Gray,
            )
        }
    }
}

@Composable
private fun WarningRiskCard(
    state: OverlayState,
    onToggleSpeakerphone: (Boolean) -> Unit,
) {
    val percentage = (state.riskProbability * 100).toInt()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Warning",
                    tint = Color(0xFFFBBF24),
                    modifier = Modifier.size(26.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "⚠️ Medium Risk ($percentage%)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }

            IconButton(onClick = { onToggleSpeakerphone(!state.isSpeakerphoneOn) }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Speaker",
                    tint = if (state.isSpeakerphoneOn) Color.White else Color.LightGray,
                )
            }
        }

        if (state.matchedKeywords.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                state.matchedKeywords.forEach { keyword ->
                    SuggestionChip(
                        onClick = {},
                        label = { Text(keyword, fontSize = 11.sp, color = Color.Black) },
                        colors = SuggestionChipDefaults.suggestionChipColors(containerColor = Color(0xFFFDE047)),
                    )
                }
            }
        }

        if (state.transcript.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = state.transcript,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.9f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RedAlertCard(
    state: OverlayState,
    @Suppress("UNUSED_PARAMETER") onToggleSpeakerphone: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val percentage = (state.riskProbability * 100).toInt()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "🛑 FRAUD ALERT ($percentage%): Do not share OTP / PIN",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )

            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss",
                    tint = Color.White,
                )
            }
        }

        if (state.matchedKeywords.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                state.matchedKeywords.forEach { keyword ->
                    SuggestionChip(
                        onClick = {},
                        label = { Text(keyword, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White) },
                        colors = SuggestionChipDefaults.suggestionChipColors(containerColor = Color(0xFF991B1B)),
                    )
                }
            }
        }

        if (state.transcript.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = state.transcript,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
