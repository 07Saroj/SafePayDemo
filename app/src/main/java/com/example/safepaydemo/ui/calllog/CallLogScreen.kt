package com.example.safepaydemo.ui.calllog

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.safepaydemo.data.local.SafePayDatabase
import com.example.safepaydemo.data.local.ScamLogEntity
import com.example.safepaydemo.ui.theme.PercentageTextStyle
import com.example.safepaydemo.ui.theme.SignalGreen
import com.example.safepaydemo.ui.theme.SignalRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CallHistoryItem(
    val name: String,
    val number: String,
    val type: Int,
    val date: Long,
    val duration: Long,
)

@Composable
fun CallLogScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var callLogs by remember { mutableStateOf<List<CallHistoryItem>>(emptyList()) }

    val dbLogs by remember {
        SafePayDatabase.getInstance(context).scamLogDao().getAllLogs()
    }.collectAsState(initial = emptyList())

    val hasCallLogPermission = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_CALL_LOG,
    ) == PackageManager.PERMISSION_GRANTED

    LaunchedEffect(hasCallLogPermission) {
        if (hasCallLogPermission) {
            callLogs = fetchNativeCallLogs(context)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
            .padding(16.dp),
    ) {
        Text(
            text = "Call History",
            style = MaterialTheme.typography.headlineMedium,
            color = cs.onBackground,
        )

        Spacer(modifier = Modifier.size(12.dp))

        if (!hasCallLogPermission) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Grant 'Read Call Logs' permission in Protection tab to view call history.",
                    color = cs.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else if (callLogs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No call logs found.",
                    color = cs.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(callLogs) { item ->
                    val matchedDbLog = dbLogs.firstOrNull {
                        it.phoneNumber.isNotBlank() && item.number.endsWith(it.phoneNumber.takeLast(8))
                    }
                    CallLogCard(item = item, scamLog = matchedDbLog)
                }
            }
        }
    }
}

@Composable
private fun CallLogCard(
    item: CallHistoryItem,
    scamLog: ScamLogEntity?,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val formattedTime = remember(item.date) {
        SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault()).format(Date(item.date))
    }
    val shape = RoundedCornerShape(16.dp)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(shape)
            .clickable {
                try {
                    val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${item.number}")).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(intent)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            },
        shape = shape,
        color = cs.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(cs.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = cs.onSurface,
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name.ifBlank { item.number },
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val (typeIcon, typeColor) = when (item.type) {
                        CallLog.Calls.INCOMING_TYPE -> Icons.AutoMirrored.Rounded.CallReceived to SignalGreen
                        CallLog.Calls.OUTGOING_TYPE -> Icons.AutoMirrored.Rounded.CallMade to Color(0xFF3B82F6)
                        else -> Icons.AutoMirrored.Rounded.CallMissed to SignalRed
                    }
                    Icon(
                        imageVector = typeIcon,
                        contentDescription = null,
                        tint = typeColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }

            if (scamLog != null) {
                val percentage = (scamLog.maxRiskProbability * 100).toInt()
                val (badgeBg, badgeText, badgeIcon) = when (scamLog.maxRiskLevel) {
                    "ALERT" -> Triple(Color(0xFFB91C1C), "$percentage% FRAUD", Icons.Rounded.Warning)
                    "WARNING" -> Triple(Color(0xFFB45309), "$percentage% Warning", Icons.Rounded.Warning)
                    else -> Triple(Color(0xFF065F46), "Safe", Icons.Rounded.Security)
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = badgeText,
                            style = PercentageTextStyle.copy(fontSize = 10.sp, lineHeight = 14.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

private suspend fun fetchNativeCallLogs(context: Context): List<CallHistoryItem> = withContext(Dispatchers.IO) {
    val logs = mutableListOf<CallHistoryItem>()
    val uri = CallLog.Calls.CONTENT_URI
    val projection = arrayOf(
        CallLog.Calls.CACHED_NAME,
        CallLog.Calls.NUMBER,
        CallLog.Calls.TYPE,
        CallLog.Calls.DATE,
        CallLog.Calls.DURATION,
    )

    try {
        context.contentResolver.query(uri, projection, null, null, "${CallLog.Calls.DATE} DESC")?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
            val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
            val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
            val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
            val durIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)

            while (cursor.moveToNext() && logs.size < 50) {
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "" else ""
                val num = if (numIdx >= 0) cursor.getString(numIdx) ?: "Unknown" else "Unknown"
                val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else CallLog.Calls.INCOMING_TYPE
                val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                val dur = if (durIdx >= 0) cursor.getLong(durIdx) else 0L

                logs.add(CallHistoryItem(name, num, type, date, dur))
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
    logs
}