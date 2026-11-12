package com.example.safepaydemo.ui.incall

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun IncomingCallView(
    callerName: String,
    phoneNumber: String,
    isSavedContact: Boolean,
    onAnswer: (armGuard: Boolean) -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top Caller Info
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 40.dp),
        ) {
            Text(
                text = callerName,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = phoneNumber.ifBlank { "Incoming Call" },
                style = MaterialTheme.typography.titleMedium,
                color = Color.LightGray,
            )
            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (!isSavedContact) Color(0xFFB45309) else Color(0xFF1E293B),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (!isSavedContact) "Unknown Caller • Auto Call Guard" else "Saved Contact",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }

        // Center 3-Way Drag Gesture Control
        Box(
            modifier = Modifier
                .size(280.dp)
                .background(Color(0xFF1E293B), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            // Up Indicator (Reject)
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = "Reject",
                    tint = Color(0xFFEF4444),
                )
                Text("Decline", fontSize = 10.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
            }

            // Down Indicator (Answer Normal)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Answer", fontSize = 10.sp, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                Icon(
                    imageVector = Icons.Default.ArrowDownward,
                    contentDescription = "Answer",
                    tint = Color(0xFF10B981),
                )
            }

            // Right Indicator (Answer with Call Guard)
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text("Answer with", fontSize = 9.sp, color = Color(0xFF3B82F6))
                    Text("Call Guard", fontSize = 11.sp, color = Color(0xFF3B82F6), fontWeight = FontWeight.Bold)
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Answer Guard",
                    tint = Color(0xFF3B82F6),
                )
            }

            // Central Draggable Handle
            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = {
                                when {
                                    offsetY < -120f -> onReject()
                                    offsetY > 120f -> onAnswer(false)
                                    offsetX > 120f -> onAnswer(true)
                                }
                                offsetX = 0f
                                offsetY = 0f
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            offsetX += dragAmount.x
                            offsetY += dragAmount.y
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Call,
                    contentDescription = "Drag Handle",
                    tint = Color(0xFF0F172A),
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        // Bottom Actions (Remind / SMS)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = {},
                    modifier = Modifier
                        .size(56.dp)
                        .background(Color(0xFF1E293B), CircleShape),
                ) {
                    Icon(imageVector = Icons.Default.Notifications, contentDescription = "Remind", tint = Color.White)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text("Remind", fontSize = 12.sp, color = Color.Gray)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = {},
                    modifier = Modifier
                        .size(56.dp)
                        .background(Color(0xFF1E293B), CircleShape),
                ) {
                    Icon(imageVector = Icons.Default.Sms, contentDescription = "SMS", tint = Color.White)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text("SMS", fontSize = 12.sp, color = Color.Gray)
            }
        }
    }
}
