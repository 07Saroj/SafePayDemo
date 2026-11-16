package com.example.safepaydemo.ui.incall

import android.telecom.Call
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.safepaydemo.model.RiskLevel
import com.example.safepaydemo.telecom.CallManager
import com.example.safepaydemo.ui.theme.PercentageTextStyle
import com.example.safepaydemo.ui.theme.SignalRed
import com.example.safepaydemo.ui.theme.TimerTextStyle
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActiveCallView(
    callerName: String,
    phoneNumber: String,
    callState: Int,
    isCallGuardArmed: Boolean,
    isMuted: Boolean,
    isSpeakerOn: Boolean,
    callDurationSeconds: Long,
    riskProbability: Float,
    riskLevel: RiskLevel,
    matchedKeywords: List<String>,
    transcript: String,
    showTranscriptDemo: Boolean,
    onHangUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDtmfSheet by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme

    val formattedDuration = remember(callDurationSeconds) {
        val mins = callDurationSeconds / 60
        val secs = callDurationSeconds % 60
        String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top header
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 40.dp),
        ) {
            Text(
                text = callerName,
                style = MaterialTheme.typography.headlineLarge,
                color = cs.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (callState == Call.STATE_ACTIVE) "$phoneNumber · $formattedDuration" else "$phoneNumber · Dialing...",
                style = TimerTextStyle,
                color = cs.onSurfaceVariant,
            )
        }

        // Embedded HUD banner (middle section)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (callState != Call.STATE_ACTIVE && isCallGuardArmed) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFB45309),
                    modifier = Modifier.fillMaxWidth(0.9f),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(imageVector = Icons.Rounded.Security, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "SafePay Call Guard Armed (Loudspeaker On Answer)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else if (callState == Call.STATE_ACTIVE && isCallGuardArmed) {
                val percentage = (riskProbability * 100).toInt()
                val (bannerBg, bannerText, bannerIcon) = when (riskLevel) {
                    RiskLevel.ALERT -> Triple(Color(0xFFB91C1C), "RED ALERT · $percentage% fraud risk", Icons.Rounded.Warning)
                    RiskLevel.WARNING -> Triple(Color(0xFFB45309), "WARNING · $percentage% fraud risk", Icons.Rounded.Warning)
                    else -> Triple(Color(0xFF065F46), "SafePay Guard active · Safe", Icons.Rounded.Security)
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = bannerBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = bannerIcon, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = bannerText,
                                style = PercentageTextStyle.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                color = Color.White,
                            )
                        }

                        if (matchedKeywords.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                matchedKeywords.forEach { keyword ->
                                    SuggestionChip(
                                        onClick = {},
                                        label = { Text(keyword, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White) },
                                        colors = SuggestionChipDefaults.suggestionChipColors(containerColor = Color(0xFF7F1D1D)),
                                    )
                                }
                            }
                        }

                        if (showTranscriptDemo && transcript.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Live speech-to-text (demo)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                            )
                            Text(
                                text = transcript,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // 3x2 circular control grid
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ControlGridButton(
                    label = "Mute",
                    icon = Icons.Rounded.MicOff,
                    isActive = isMuted,
                    onClick = { CallManager.toggleMute() },
                )
                ControlGridButton(
                    label = "Keypad",
                    icon = Icons.Rounded.Dialpad,
                    isActive = showDtmfSheet,
                    onClick = { showDtmfSheet = !showDtmfSheet },
                )
                ControlGridButton(
                    label = "Speaker",
                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                    isActive = isSpeakerOn,
                    onClick = { CallManager.toggleSpeaker() },
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                ControlGridButton(
                    label = "Hold",
                    icon = Icons.Rounded.Pause,
                    isActive = false,
                    onClick = {},
                )
                ControlGridButton(
                    label = "Add call",
                    icon = Icons.Rounded.Call,
                    isActive = false,
                    onClick = {},
                )
                ControlGridButton(
                    label = "Record",
                    icon = Icons.Rounded.RadioButtonChecked,
                    isActive = false,
                    onClick = {},
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            // End call button
            Button(
                onClick = onHangUp,
                colors = ButtonDefaults.buttonColors(containerColor = SignalRed),
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth(0.85f)
                    .height(60.dp),
            ) {
                Icon(imageVector = Icons.Rounded.CallEnd, contentDescription = "End Call", tint = Color.White, modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text("End Call", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
        }
    }
}

@Composable
private fun ControlGridButton(
    label: String,
    icon: ImageVector,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(64.dp)
                .background(if (isActive) cs.primary else cs.surfaceContainer, CircleShape)
                .border(1.dp, if (isActive) Color.Transparent else cs.outlineVariant, CircleShape),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) cs.onPrimary else cs.onSurface,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, fontSize = 12.sp, color = cs.onSurfaceVariant)
    }
}