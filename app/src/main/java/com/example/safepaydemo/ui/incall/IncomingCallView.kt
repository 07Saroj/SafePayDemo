package com.example.safepaydemo.ui.incall

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.safepaydemo.ui.theme.CallPillBorder
import com.example.safepaydemo.ui.theme.CallPillSurface
import com.example.safepaydemo.ui.theme.SignalAmber
import com.example.safepaydemo.ui.theme.SignalCyan
import com.example.safepaydemo.ui.theme.SignalGreen
import com.example.safepaydemo.ui.theme.SignalRed
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Cardinal axis the drag has locked to. Left is never allowed. */
enum class DragAxis { NONE, VERTICAL, HORIZONTAL_RIGHT }

private enum class TrackDirection { UP, DOWN, RIGHT }

private val ObsidianTop = Color(0xFF0B0D10)
private val ObsidianBottom = Color(0xFF13161B)
private val TextPrimary = Color(0xFFF1F3F4)
private val TextSecondary = Color(0xFF9AA0A6)
private val BadgeSavedFill = Color(0xFF1E2228)
private val BadgeSavedBorder = Color(0xFF2E343D)
private val BadgeUnknownFill = Color(0xFF3A2510)
private val SecondaryButtonFill = Color(0xFF1B1E22)
private val SecondaryButtonBorder = Color(0xFF2C3138)

private val MaxTravel = 110.dp
private val Deadzone = 14.dp
private val PuckSize = 74.dp
private val TrackReach = 124.dp
private val DotStart = 54.dp
private val DotSpacing = 20.dp
private val LabelGap = 32.dp
private const val ActivationFraction = 0.75f

private val SnapBackSpec = spring<Float>(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessMedium,
)

/** Removes the deadzone from a raw drag total so the puck starts moving from zero after locking. */
private fun applyDeadzone(value: Float, deadzone: Float): Float = when {
    value > deadzone -> value - deadzone
    value < -deadzone -> value + deadzone
    else -> 0f
}

@Composable
fun IncomingCallView(
    callerName: String,
    phoneNumber: String,
    isSavedContact: Boolean,
    onAnswer: (armGuard: Boolean) -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val maxTravelPx = with(density) { MaxTravel.toPx() }
    val deadzonePx = with(density) { Deadzone.toPx() }

    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    var axis by remember { mutableStateOf(DragAxis.NONE) }

    val currentOnAnswer by rememberUpdatedState(onAnswer)
    val currentOnReject by rememberUpdatedState(onReject)

    val activeUp by remember { derivedStateOf { axis == DragAxis.VERTICAL && offsetY.value <= 0f } }
    val activeDown by remember { derivedStateOf { axis == DragAxis.VERTICAL && offsetY.value > 0f } }
    val activeRight by remember { derivedStateOf { axis == DragAxis.HORIZONTAL_RIGHT } }

    val upAlpha by animateFloatAsState(
        targetValue = if (axis != DragAxis.NONE && !activeUp) 0.2f else 1f,
        label = "upTrackAlpha",
    )
    val downAlpha by animateFloatAsState(
        targetValue = if (axis != DragAxis.NONE && !activeDown) 0.2f else 1f,
        label = "downTrackAlpha",
    )
    val rightAlpha by animateFloatAsState(
        targetValue = if (axis != DragAxis.NONE && !activeRight) 0.2f else 1f,
        label = "rightTrackAlpha",
    )

    val infinite = rememberInfiniteTransition(label = "incomingPulse")
    val dotPhase = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "dotPhase",
    )
    val rippleProgress = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ripple",
    )

    fun springBack() {
        axis = DragAxis.NONE
        scope.launch { offsetX.animateTo(0f, SnapBackSpec) }
        scope.launch { offsetY.animateTo(0f, SnapBackSpec) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ObsidianTop, ObsidianBottom)))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Caller header
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 40.dp),
        ) {
            Text(
                text = callerName,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 34.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.4).sp,
                ),
                color = TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = phoneNumber.ifBlank { "Incoming call" },
                style = TextStyle(
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(14.dp))

            val badgeTint = if (!isSavedContact) SignalAmber else TextSecondary
            Surface(
                shape = CircleShape,
                color = if (!isSavedContact) BadgeUnknownFill else BadgeSavedFill,
                border = BorderStroke(
                    1.dp,
                    if (!isSavedContact) SignalAmber.copy(alpha = 0.35f) else BadgeSavedBorder,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = badgeTint,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (!isSavedContact) "Unknown caller · Auto Call Guard" else "Saved contact",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = badgeTint,
                    )
                }
            }
        }

        // Axis-locked 3-way control
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(260.dp),
            ) {
                val base = (PuckSize / 2).toPx()
                val span = 64.dp.toPx()
                repeat(3) { i ->
                    val p = (rippleProgress.value + i / 3f) % 1f
                    drawCircle(
                        color = Color.White.copy(alpha = 0.16f * (1f - p)),
                        radius = base + span * p,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            }

            TrackDots(TrackDirection.UP, dotPhase, SignalRed, upAlpha)
            TrackDots(TrackDirection.DOWN, dotPhase, SignalGreen, downAlpha)
            TrackDots(TrackDirection.RIGHT, dotPhase, SignalCyan, rightAlpha)

            TrackDestination(
                direction = TrackDirection.UP,
                icon = Icons.Rounded.CallEnd,
                tint = SignalRed,
                label = "Decline",
                trackAlpha = upAlpha,
                isActive = activeUp,
            )
            TrackDestination(
                direction = TrackDirection.DOWN,
                icon = Icons.Rounded.Call,
                tint = SignalGreen,
                label = "Answer",
                trackAlpha = downAlpha,
                isActive = activeDown,
            )
            TrackDestination(
                direction = TrackDirection.RIGHT,
                icon = Icons.Rounded.VerifiedUser,
                tint = SignalCyan,
                label = "Call Guard",
                trackAlpha = rightAlpha,
                isActive = activeRight,
            )

            // Center puck
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                    .size(PuckSize)
                    .clip(CircleShape)
                    .background(Color.White)
                    .pointerInput(maxTravelPx, deadzonePx) {
                        var totalDx = 0f
                        var totalDy = 0f
                        var lastX = 0f
                        var lastY = 0f
                        var hapticFired = false
                        val limit = maxTravelPx + deadzonePx
                        val threshold = maxTravelPx * ActivationFraction

                        fun resetTracking() {
                            totalDx = 0f
                            totalDy = 0f
                            lastX = 0f
                            lastY = 0f
                            hapticFired = false
                        }

                        detectDragGestures(
                            onDragStart = {
                                resetTracking()
                                axis = DragAxis.NONE
                            },
                            onDragEnd = {
                                val endX = lastX
                                val endY = lastY
                                resetTracking()
                                when {
                                    endY <= -threshold -> currentOnReject()
                                    endY >= threshold -> currentOnAnswer(false)
                                    endX >= threshold -> currentOnAnswer(true)
                                }
                                springBack()
                            },
                            onDragCancel = {
                                resetTracking()
                                springBack()
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            totalDx = (totalDx + dragAmount.x).coerceIn(-limit, limit)
                            totalDy = (totalDy + dragAmount.y).coerceIn(-limit, limit)

                            if (axis == DragAxis.NONE &&
                                maxOf(abs(totalDx), abs(totalDy)) >= deadzonePx
                            ) {
                                if (abs(totalDy) >= abs(totalDx)) {
                                    axis = DragAxis.VERTICAL
                                } else if (totalDx > 0f) {
                                    axis = DragAxis.HORIZONTAL_RIGHT
                                }
                            }

                            var x = 0f
                            var y = 0f
                            when (axis) {
                                DragAxis.VERTICAL -> {
                                    y = applyDeadzone(totalDy, deadzonePx).coerceIn(-maxTravelPx, maxTravelPx)
                                }
                                DragAxis.HORIZONTAL_RIGHT -> {
                                    x = applyDeadzone(totalDx, deadzonePx).coerceIn(0f, maxTravelPx)
                                }
                                DragAxis.NONE -> Unit
                            }
                            lastX = x
                            lastY = y

                            val progress = maxOf(abs(y), x) / maxTravelPx
                            if (progress >= ActivationFraction) {
                                if (!hapticFired) {
                                    hapticFired = true
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            } else {
                                hapticFired = false
                            }

                            scope.launch {
                                offsetX.snapTo(x)
                                offsetY.snapTo(y)
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Drag handle",
                    tint = ObsidianTop,
                    modifier = Modifier.size(32.dp),
                )
            }
        }

        // Bottom secondary actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            SecondaryAction(icon = Icons.Rounded.NotificationsNone, label = "Remind")
            SecondaryAction(icon = Icons.Rounded.ChatBubbleOutline, label = "Message")
        }
    }
}

@Composable
private fun BoxScope.TrackDots(
    direction: TrackDirection,
    phase: State<Float>,
    color: Color,
    trackAlpha: Float,
) {
    val p = phase.value
    repeat(3) { i ->
        val pulse = (1f - abs(p - i)).coerceIn(0f, 1f)
        val distance = DotStart + DotSpacing * i
        val dx = if (direction == TrackDirection.RIGHT) distance else 0.dp
        val dy = when (direction) {
            TrackDirection.UP -> -distance
            TrackDirection.DOWN -> distance
            TrackDirection.RIGHT -> 0.dp
        }
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(x = dx, y = dy)
                .size(6.dp)
                .graphicsLayer {
                    scaleX = 1f + 0.35f * pulse
                    scaleY = 1f + 0.35f * pulse
                }
                .clip(CircleShape)
                .background(color.copy(alpha = trackAlpha * (0.25f + 0.75f * pulse))),
        )
    }
}

@Composable
private fun BoxScope.TrackDestination(
    direction: TrackDirection,
    icon: ImageVector,
    tint: Color,
    label: String,
    trackAlpha: Float,
    isActive: Boolean,
) {
    val scale by animateFloatAsState(
        targetValue = if (isActive) 1.15f else 1f,
        label = "destinationScale",
    )
    val iconDx = if (direction == TrackDirection.RIGHT) TrackReach else 0.dp
    val iconDy = when (direction) {
        TrackDirection.UP -> -TrackReach
        TrackDirection.DOWN -> TrackReach
        TrackDirection.RIGHT -> 0.dp
    }
    val labelDy = when (direction) {
        TrackDirection.UP -> iconDy - LabelGap
        TrackDirection.DOWN -> iconDy + LabelGap
        TrackDirection.RIGHT -> iconDy + LabelGap
    }

    Box(
        modifier = Modifier
            .align(Alignment.Center)
            .offset(x = iconDx, y = iconDy)
            .size(40.dp)
            .graphicsLayer {
                alpha = trackAlpha
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
    }

    Text(
        text = label,
        modifier = Modifier
            .align(Alignment.Center)
            .offset(x = iconDx, y = labelDy)
            .graphicsLayer { alpha = trackAlpha },
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        color = tint,
    )
}

@Composable
private fun SecondaryAction(
    icon: ImageVector,
    label: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = {},
            modifier = Modifier
                .size(54.dp)
                .background(SecondaryButtonFill, CircleShape)
                .border(1.dp, SecondaryButtonBorder, CircleShape),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = TextPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, fontSize = 12.sp, color = TextSecondary)
    }
}