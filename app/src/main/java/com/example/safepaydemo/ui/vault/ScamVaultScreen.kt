package com.example.safepaydemo.ui.vault

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.safepaydemo.data.local.SafePayDatabase
import com.example.safepaydemo.data.local.ScamLogEntity
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScamVaultScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("safepay_demo_prefs", Context.MODE_PRIVATE) }
    val showLiveTranscriptDemo = remember { prefs.getBoolean("show_live_transcript_demo", false) }

    val scamLogs by remember {
        SafePayDatabase.getInstance(context).scamLogDao().getScamVaultLogs()
    }.collectAsState(initial = emptyList())

    var selectedLog by remember { mutableStateOf<ScamLogEntity?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .padding(16.dp),
    ) {
        Text(
            text = "Scam Vault",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Text(
            text = "Flagged & suspicious call transcripts persisted locally.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.Gray,
        )

        Spacer(modifier = Modifier.size(12.dp))

        if (scamLogs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = Color(0xFF10B981),
                        modifier = Modifier.size(64.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No Scam Calls Detected Yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = "Calls flagged as suspicious will appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray,
                    )
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(scamLogs) { log ->
                    ScamLogCard(
                        log = log,
                        showTranscript = showLiveTranscriptDemo,
                        onClick = { selectedLog = log },
                    )
                }
            }
        }
    }

    selectedLog?.let { log ->
        ModalBottomSheet(
            onDismissRequest = { selectedLog = null },
            sheetState = sheetState,
            containerColor = Color(0xFF1E293B),
            contentColor = Color.White,
        ) {
            ScamDetailContent(
                log = log,
                showTranscript = showLiveTranscriptDemo,
                onDelete = {
                    scope.launch {
                        SafePayDatabase.getInstance(context).scamLogDao().deleteLogById(log.id)
                        selectedLog = null
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScamLogCard(
    log: ScamLogEntity,
    showTranscript: Boolean,
    onClick: () -> Unit,
) {
    val formattedDate = remember(log.timestamp) {
        SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.getDefault()).format(Date(log.timestamp))
    }
    val keywords = remember(log.matchedKeywords) {
        log.matchedKeywords.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF1E293B),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = log.callerName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (log.maxRiskLevel == "ALERT") Color(0xFFB91C1C) else Color(0xFFB45309),
                ) {
                    Text(
                        text = "${(log.maxRiskProbability * 100).toInt()}% FRAUD",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (keywords.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    keywords.forEach { keyword ->
                        SuggestionChip(
                            onClick = {},
                            label = { Text(keyword, fontSize = 11.sp, color = Color.White) },
                            colors = SuggestionChipDefaults.suggestionChipColors(containerColor = Color(0xFF7F1D1D)),
                        )
                    }
                }
            }

            if (showTranscript && log.fullTranscript.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = log.fullTranscript,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.LightGray,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ScamDetailContent(
    log: ScamLogEntity,
    showTranscript: Boolean,
    onDelete: () -> Unit,
) {
    val scrollState = rememberScrollState()
    val formattedDate = remember(log.timestamp) {
        SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.getDefault()).format(Date(log.timestamp))
    }
    val keywords = remember(log.matchedKeywords) {
        log.matchedKeywords.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
            .verticalScroll(scrollState),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = log.callerName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray,
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (log.maxRiskLevel == "ALERT") Color(0xFFB91C1C) else Color(0xFFB45309),
            ) {
                Text(
                    text = "${(log.maxRiskProbability * 100).toInt()}% RISK",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Full Call Transcript",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF10B981),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF0F172A),
        ) {
            Text(
                text = if (showTranscript) {
                    highlightTranscriptKeywords(log.fullTranscript, keywords)
                } else {
                    buildAnnotatedString { append("Transcript hidden (Enable Demo mode in Settings to view)") }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier.padding(16.dp),
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = onDelete,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                tint = Color.White,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Delete Call Log", fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

private fun highlightTranscriptKeywords(transcript: String, keywords: List<String>) = buildAnnotatedString {
    if (keywords.isEmpty() || transcript.isBlank()) {
        append(transcript)
        return@buildAnnotatedString
    }

    var lastIndex = 0
    val lowerTranscript = transcript.lowercase(Locale.getDefault())

    keywords.forEach { keyword ->
        val lowerKey = keyword.lowercase(Locale.getDefault())
        var idx = lowerTranscript.indexOf(lowerKey, lastIndex)
        while (idx >= 0) {
            if (idx > lastIndex) {
                append(transcript.substring(lastIndex, idx))
            }
            withStyle(style = SpanStyle(color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)) {
                append(transcript.substring(idx, idx + keyword.length))
            }
            lastIndex = idx + keyword.length
            idx = lowerTranscript.indexOf(lowerKey, lastIndex)
        }
    }

    if (lastIndex < transcript.length) {
        append(transcript.substring(lastIndex))
    }
}
