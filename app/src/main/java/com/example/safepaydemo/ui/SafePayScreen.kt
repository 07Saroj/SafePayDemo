package com.example.safepaydemo.ui

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.IconButton
import com.example.safepaydemo.R
import com.example.safepaydemo.model.RiskLevel
import com.example.safepaydemo.speech.SpeechEvent
import com.example.safepaydemo.ui.theme.TranscriptTextStyle
import com.example.safepaydemo.viewmodel.SafePayViewModel
import kotlin.math.roundToInt

/**
 * The single screen: verdict banner, live fraud probability, live transcript, and controls.
 * Stateless: everything comes from [state] and leaves through the callbacks.
 */
@Composable
fun SafePayScreen(
    state: SafePayViewModel.UiState,
    onMicClick: () -> Unit,
    onReset: () -> Unit,
    onOpenSettings: () -> Unit,
    onBackClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // The amber banner needs dark status-bar icons; green and red need light ones.
    StatusBarIcons(darkIcons = state.riskLevel == RiskLevel.WARNING)

    val statusText = stringResource(
        when {
            state.isModelLoading -> R.string.status_loading_model
            state.isListening -> R.string.status_listening
            state.segments.isNotEmpty() || state.partial.isNotBlank() -> R.string.status_paused
            else -> R.string.status_idle
        },
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (onBackClick != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    text = "Live Mic Sandbox",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        RiskBanner(level = state.riskLevel, statusText = statusText)

        ProbabilityMeter(
            probability = state.riskProbability,
            level = state.riskLevel,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )

        PerformanceMetricsBox(
            sttLatencyMs = state.sttLatencyMs,
            inferenceLatencyMs = state.inferenceLatencyMs,
            totalLatencyMs = state.totalLatencyMs,
            matchedKeywords = state.matchedKeywords,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )

        state.modelError?.let { message ->
            ErrorNotice(message = message)
        }
        state.speechError?.let { failure ->
            val needsSettings = failure.reason == SpeechEvent.Failure.Reason.PERMISSION_DENIED
            ErrorNotice(
                message = failure.message,
                actionLabel = if (needsSettings) stringResource(R.string.action_open_settings) else null,
                onAction = if (needsSettings) onOpenSettings else null,
            )
        }

        TranscriptPane(
            segments = state.segments,
            partial = state.partial,
            isListening = state.isListening,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )

        Controls(
            isListening = state.isListening,
            onMicClick = onMicClick,
            onReset = onReset,
        )
    }
}

@Composable
private fun StatusBarIcons(darkIcons: Boolean) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = darkIcons
        }
    }
}

/** Big percentage plus a simple progress bar with ticks at the 30% and 70% tier boundaries. */
@Composable
private fun ProbabilityMeter(
    probability: Float,
    level: RiskLevel,
    modifier: Modifier = Modifier,
) {
    val clamped = probability.coerceIn(0f, 1f)
    val animatedRaw by animateFloatAsState(targetValue = clamped, label = "probability")
    val animated = animatedRaw.coerceIn(0f, 1f) // fillMaxWidth(fraction) throws outside 0..1
    val barColor by animateColorAsState(
        targetValue = colorResource(level.containerColorRes),
        label = "barColor",
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val tickColor = MaterialTheme.colorScheme.background

    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = stringResource(R.string.percent_format, (clamped * 100f).roundToInt()),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.probability_label),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 7.dp),
            )
        }

        Spacer(Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(trackColor)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(animated, 0f..1f) },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animated)
                    .background(barColor),
            )
            Canvas(Modifier.matchParentSize()) {
                val tickWidth = 2.dp.toPx()
                for (threshold in listOf(RiskLevel.WARNING_THRESHOLD, RiskLevel.ALERT_THRESHOLD)) {
                    val x = size.width * threshold
                    drawLine(
                        color = tickColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = tickWidth,
                    )
                }
            }
        }
    }
}

/** Scrolling transcript, newest text at the bottom. The in-progress utterance is shown dimmed. */
@Composable
private fun TranscriptPane(
    segments: List<String>,
    partial: String,
    isListening: Boolean,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()

    // Follow the newest text: maxValue changes after layout whenever the content grows.
    LaunchedEffect(scroll.maxValue) {
        scroll.animateScrollTo(scroll.maxValue)
    }

    Box(modifier) {
        if (segments.isEmpty() && partial.isBlank()) {
            Text(
                text = stringResource(
                    if (isListening) R.string.transcript_waiting else R.string.transcript_empty,
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                segments.forEach { segment ->
                    Text(
                        text = segment,
                        style = TranscriptTextStyle,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                if (partial.isNotBlank()) {
                    Text(
                        text = partial,
                        style = TranscriptTextStyle,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Controls(
    isListening: Boolean,
    onMicClick: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        OutlinedButton(
            onClick = onReset,
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            Text(stringResource(R.string.action_reset))
        }
        MicButton(
            isListening = isListening,
            onClick = onMicClick,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
private fun MicButton(
    isListening: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(
        if (isListening) R.string.action_stop_listening else R.string.action_start_listening,
    )

    Box(modifier.size(88.dp), contentAlignment = Alignment.Center) {
        // The ring only exists while listening, so its animation costs nothing otherwise.
        if (isListening) {
            PulseRing(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(88.dp))
        }
        FilledIconButton(
            onClick = onClick,
            modifier = Modifier.size(88.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Icon(
                painter = painterResource(if (isListening) R.drawable.ic_stop else R.drawable.ic_mic),
                contentDescription = label,
                modifier = Modifier.size(38.dp),
            )
        }
    }
}

@Composable
private fun PulseRing(color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "listeningPulse")
    val ringScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ringScale",
    )
    val ringAlpha by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ringAlpha",
    )
    Box(
        modifier
            .graphicsLayer {
                scaleX = ringScale
                scaleY = ringScale
                alpha = ringAlpha
            }
            .background(color, CircleShape),
    )
}

/** Inline, non-dismissible error message. Optionally carries one action button. */
@Composable
private fun ErrorNotice(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(text = message, style = MaterialTheme.typography.bodyMedium)
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun PerformanceMetricsBox(
    sttLatencyMs: Long,
    inferenceLatencyMs: Long,
    totalLatencyMs: Long,
    matchedKeywords: List<String>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                text = "REAL-TIME PERFORMANCE METRICS",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MetricItem(
                    label = "STT Latency",
                    value = if (sttLatencyMs > 0) "$sttLatencyMs ms" else "--",
                )
                MetricItem(
                    label = "ONNX Model",
                    value = if (inferenceLatencyMs > 0) "$inferenceLatencyMs ms" else "--",
                )
                MetricItem(
                    label = "Total Latency",
                    value = if (totalLatencyMs > 0) "$totalLatencyMs ms" else "--",
                )
            }

            if (matchedKeywords.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Triggers:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    matchedKeywords.forEach { keyword ->
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                        ) {
                            Text(
                                text = keyword,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricItem(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
