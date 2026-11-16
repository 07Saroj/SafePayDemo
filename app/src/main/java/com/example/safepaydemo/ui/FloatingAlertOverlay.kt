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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.safepaydemo.ui.theme.PercentageTextStyle
import com.example.safepaydemo.ui.theme.SafePayDemoTheme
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
    val isBannerMinimized: Boolean = false,
    val showTranscript: Boolean = false,
    val isForegroundPaymentApp: Boolean = false,
)

class FloatingAlertOverlay(
    private val context: Context,
    @Suppress("UNUSED_PARAMETER") speakerphoneManager: SpeakerphoneManager,
    private val onMinimizeBannerRequest: () -> Unit,
    private val onEndCallRequest: () -> Unit,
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
    private var hasShownHighAlertBanner = false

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
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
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
                // The overlay window lives outside any Activity, so it needs its own theme wrapper.
                SafePayDemoTheme(darkTheme = true) {
                    FloatingOverlayContent(
                        state = overlayState,
                        onMinimizeBanner = {
                            setBannerMinimized(true)
                            onMinimizeBannerRequest()
                        },
                        onEndCall = onEndCallRequest,
                    )
                }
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

    fun setBannerMinimized(minimized: Boolean) {
        _state.update { it.copy(isBannerMinimized = minimized) }
        overlayView?.visibility = if (minimized || _state.value.riskLevel == RiskLevel.SAFE) View.GONE else View.VISIBLE
    }

    fun setShowTranscript(show: Boolean) {
        _state.update { it.copy(showTranscript = show) }
    }

    fun setForegroundPaymentApp(isPaymentApp: Boolean) {
        _state.update { it.copy(isForegroundPaymentApp = isPaymentApp) }
        if (isPaymentApp && _state.value.riskLevel != RiskLevel.SAFE) {
            setBannerMinimized(false)
        }
    }

    fun updateRisk(probability: Float, level: RiskLevel, matchedKeywords: List<String>) {
        val previousLevel = _state.value.riskLevel
        var shouldUnminimize = false

        if (level == RiskLevel.ALERT && !hasShownHighAlertBanner) {
            hasShownHighAlertBanner = true
            shouldUnminimize = true
        }

        _state.update {
            it.copy(
                riskProbability = probability,
                riskLevel = level,
                matchedKeywords = matchedKeywords,
                isBannerMinimized = if (shouldUnminimize) false else it.isBannerMinimized,
            )
        }

        overlayView?.visibility = if (level == RiskLevel.SAFE || _state.value.isBannerMinimized) View.GONE else View.VISIBLE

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingOverlayContent(
    state: OverlayState,
    onMinimizeBanner: () -> Unit,
    onEndCall: () -> Unit,
) {
    if (state.riskLevel == RiskLevel.SAFE || state.isBannerMinimized) return

    val safeColor = MaterialTheme.colorScheme.surfaceContainer
    val containerColor by animateColorAsState(
        targetValue = when (state.riskLevel) {
            RiskLevel.SAFE -> safeColor
            RiskLevel.WARNING -> Color(0xFFB45309)
            RiskLevel.ALERT -> Color(0xFFB91C1C)
        },
        label = "containerColor",
    )

    val percentage = (state.riskProbability * 100).toInt()
    val titleText = if (state.riskLevel == RiskLevel.ALERT) "FRAUD ALERT · $percentage%" else "MEDIUM RISK · $percentage%"

    Surface(
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .padding(8.dp),
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        shadowElevation = 10.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    // Subtle translucent risk badge
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.18f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (state.riskLevel == RiskLevel.ALERT) Icons.Rounded.Warning else Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = titleText,
                                style = PercentageTextStyle,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (state.isForegroundPaymentApp) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.White.copy(alpha = 0.25f),
                        ) {
                            Text(
                                text = "Payment App Guard Active",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Prominent End Call button with explicit contentPadding
                    Button(
                        onClick = onEndCall,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7F1D1D)),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Icon(imageVector = Icons.Rounded.CallEnd, contentDescription = "End Call", tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("End Call", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Explicit circular Box for the minimize (X) button
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                            .clickable { onMinimizeBanner() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Minimize Banner",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            if (state.matchedKeywords.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    state.matchedKeywords.forEach { keyword ->
                        SuggestionChip(
                            onClick = {},
                            label = { Text(keyword, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.Black) },
                            colors = SuggestionChipDefaults.suggestionChipColors(containerColor = Color(0xFFFDE047)),
                        )
                    }
                }
            }

            if (state.showTranscript && state.transcript.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = state.transcript,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.95f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}