package com.example.safepaydemo.ui.upi

import android.telecom.Call
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.safepaydemo.model.RiskLevel
import com.example.safepaydemo.telecom.CallManager
import com.example.safepaydemo.telecom.PostCallAlertContext
import kotlinx.coroutines.delay
import java.util.Locale

data class UpiRecentContact(
    val name: String,
    val upiId: String,
    val avatarBg: Color,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpiPaymentScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scrollState = rememberScrollState()

    // Live CallManager state observation
    val callState by CallManager.callState.collectAsStateWithLifecycle()
    val liveRiskLevel by CallManager.liveRiskLevel.collectAsStateWithLifecycle()
    val liveRiskProbability by CallManager.liveRiskProbability.collectAsStateWithLifecycle()
    val liveMatchedKeywords by CallManager.liveMatchedKeywords.collectAsStateWithLifecycle()
    val activeCallerName by CallManager.callerName.collectAsStateWithLifecycle()
    val activePhoneNumber by CallManager.phoneNumber.collectAsStateWithLifecycle()
    val isSavedContact by CallManager.isSavedContact.collectAsStateWithLifecycle()
    val postCallAlert by CallManager.postCallAlert.collectAsStateWithLifecycle()

    val isCallActive = callState == Call.STATE_ACTIVE ||
            callState == Call.STATE_DIALING ||
            callState == Call.STATE_RINGING

    val shouldInterceptPayment = isCallActive && (
            liveRiskLevel == RiskLevel.WARNING ||
                    liveRiskLevel == RiskLevel.ALERT ||
                    !isSavedContact
            )

    var searchQuery by remember { mutableStateOf("") }
    var selectedContact by remember { mutableStateOf<UpiRecentContact?>(null) }
    var showPaymentSheet by remember { mutableStateOf(false) }
    var pendingBlockedAmount by remember { mutableStateOf<String?>(null) }
    var showCooldownDialog by remember { mutableStateOf(false) }

    var remainingCooldownSeconds by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val cooldownDurationMs = 120_000L

    LaunchedEffect(postCallAlert) {
        val alert = postCallAlert
        if (alert != null) {
            while (true) {
                val elapsedMs = System.currentTimeMillis() - alert.endedAtMs
                if (elapsedMs >= cooldownDurationMs) {
                    CallManager.clearPostCallAlert()
                    remainingCooldownSeconds = 0
                    showCooldownDialog = false
                    break
                } else {
                    val remainingMs = cooldownDurationMs - elapsedMs
                    remainingCooldownSeconds = ((remainingMs / 1000L).toInt() + 1).coerceAtLeast(0)
                }
                delay(1000L)
            }
        } else {
            remainingCooldownSeconds = 0
            showCooldownDialog = false
        }
    }

    // Reset pending call-risk dialog immediately when the call ends
    LaunchedEffect(isCallActive) {
        if (!isCallActive) {
            pendingBlockedAmount = null
        }
    }

    val recentContacts = remember {
        listOf(
            UpiRecentContact("Dipali", "dipali.s@okicici", Color(0xFFE11D48)),
            UpiRecentContact("Mom", "mom.home@ybl", Color(0xFFD97706)),
            UpiRecentContact("Sahil Khan", "sahil.k@paytm", Color(0xFF2563EB)),
            UpiRecentContact("Rohit Singh", "rohit.singh@okaxis", Color(0xFF059669)),
            UpiRecentContact("Swiggy", "swiggy.orders@icici", Color(0xFFEA580C)),
        )
    }

    val filteredContacts = remember(searchQuery, recentContacts) {
        if (searchQuery.isBlank()) {
            recentContacts
        } else {
            recentContacts.filter {
                it.name.contains(searchQuery, ignoreCase = true) ||
                        it.upiId.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun openPaymentFor(recipient: UpiRecentContact) {
        selectedContact = recipient
        showPaymentSheet = true
    }

    fun executeSimulatedPayment(amount: String) {
        val cleanAmount = amount.ifBlank { "0" }
        showPaymentSheet = false
        pendingBlockedAmount = null
        showCooldownDialog = false
        Toast.makeText(
            context,
            "Simulated payment of ₹$cleanAmount to ${selectedContact?.name ?: "Recipient"} processed",
            Toast.LENGTH_LONG,
        ).show()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
            .padding(16.dp)
            .verticalScroll(scrollState),
    ) {
        // Active Call Status Strip — shown ONLY while a call is active
        if (isCallActive) {
            ActiveCallUpiStatusStrip(
                riskLevel = liveRiskLevel,
                riskProbability = liveRiskProbability,
                callerName = activeCallerName.ifBlank { activePhoneNumber.ifBlank { "Unknown Caller" } },
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Top search bar & My UPI ID pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Search name, number, or UPI ID",
                        fontSize = 12.sp,
                        color = cs.onSurfaceVariant,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                    )
                },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = cs.surfaceContainer,
                    unfocusedContainerColor = cs.surfaceContainer,
                    focusedBorderColor = cs.primary,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = cs.onSurface,
                    unfocusedTextColor = cs.onSurface,
                ),
                modifier = Modifier.weight(1f),
                singleLine = true,
            )

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = cs.surfaceContainer,
                border = BorderStroke(1.dp, cs.outlineVariant),
            ) {
                Text(
                    text = "safepay.user@okicici",
                    fontSize = 10.sp,
                    color = cs.primary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // UPI money transfer hero card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer),
            border = BorderStroke(1.dp, cs.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Money Transfers",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    UpiHeroButton(
                        label = "Scan any QR",
                        icon = Icons.Rounded.QrCodeScanner,
                        color = cs.primary,
                        onClick = {
                            openPaymentFor(
                                UpiRecentContact("Merchant QR Pay", "qr.merchant@okicici", Color(0xFF5BB974)),
                            )
                        },
                    )
                    UpiHeroButton(
                        label = "Pay Anyone",
                        icon = Icons.AutoMirrored.Rounded.Send,
                        color = Color(0xFF3B82F6),
                        onClick = {
                            openPaymentFor(
                                UpiRecentContact("Recipient Transfer", "7968495948@ybl", Color(0xFF3B82F6)),
                            )
                        },
                    )
                    UpiHeroButton(
                        label = "Bank & Self A/C",
                        icon = Icons.Rounded.AccountBalance,
                        color = Color(0xFF8B5CF6),
                        onClick = {
                            openPaymentFor(
                                UpiRecentContact("Self Bank Transfer", "self.sbi@oksbi", Color(0xFF8B5CF6)),
                            )
                        },
                    )
                    UpiHeroButton(
                        label = "Balance",
                        icon = Icons.Rounded.AccountBalanceWallet,
                        color = Color(0xFFF59E0B),
                        onClick = {
                            Toast.makeText(context, "Available Balance: ₹24,850.00", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Recent payments row
        Text(
            text = "RECENT PAYMENTS",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = cs.primary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(filteredContacts) { contact ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable {
                        openPaymentFor(contact)
                    },
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(contact.avatarBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = contact.name.take(1),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = contact.name,
                        fontSize = 11.sp,
                        color = cs.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Recharge & bills section
        Text(
            text = "RECHARGE & BILL PAYMENTS",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = cs.primary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            BillServiceItem(
                label = "Mobile Recharge",
                icon = Icons.Rounded.Smartphone,
                onClick = {
                    openPaymentFor(UpiRecentContact("Prepaid Recharge", "jio.prepaid@icici", Color(0xFF2563EB)))
                },
            )
            BillServiceItem(
                label = "Credit Card",
                icon = Icons.Rounded.CreditCard,
                onClick = {
                    openPaymentFor(UpiRecentContact("Credit Card Bill", "cc.billpay@hdfcbank", Color(0xFF7C3AED)))
                },
            )
            BillServiceItem(
                label = "Electricity",
                icon = Icons.Rounded.ElectricBolt,
                onClick = {
                    openPaymentFor(UpiRecentContact("Electricity Utility", "electricity.board@sbi", Color(0xFFD97706)))
                },
            )
            BillServiceItem(
                label = "FASTag",
                icon = Icons.Rounded.Tag,
                onClick = {
                    openPaymentFor(UpiRecentContact("NHAI FASTag", "fastag.recharge@icici", Color(0xFF059669)))
                },
            )
        }
    }

    // Payment bottom sheet
    if (showPaymentSheet && selectedContact != null) {
        ModalBottomSheet(
            onDismissRequest = { showPaymentSheet = false },
            sheetState = sheetState,
            containerColor = cs.surfaceContainer,
            contentColor = cs.onSurface,
        ) {
            PaymentSheetContent(
                contact = selectedContact!!,
                isCallGuardRisky = shouldInterceptPayment || (postCallAlert != null && remainingCooldownSeconds > 0),
                onProceedToPay = { amount ->
                    if (shouldInterceptPayment) {
                        pendingBlockedAmount = amount.ifBlank { "100" }
                    } else if (postCallAlert != null && remainingCooldownSeconds > 0) {
                        pendingBlockedAmount = amount.ifBlank { "100" }
                        showCooldownDialog = true
                    } else {
                        executeSimulatedPayment(amount)
                    }
                },
            )
        }
    }

    // Centered Rectangular Alert Dialog when attempting payment during a risky/unknown active call
    if (pendingBlockedAmount != null && selectedContact != null && !showCooldownDialog) {
        PaymentFraudAlertDialog(
            contact = selectedContact!!,
            amount = pendingBlockedAmount!!,
            riskLevel = liveRiskLevel,
            riskProbability = liveRiskProbability,
            callerName = activeCallerName.ifBlank { activePhoneNumber.ifBlank { "Unknown Caller" } },
            phoneNumber = activePhoneNumber,
            matchedKeywords = liveMatchedKeywords,
            onEndCallAndCancel = {
                CallManager.hangUp()
                pendingBlockedAmount = null
                showPaymentSheet = false
                Toast.makeText(context, "Call ended and UPI payment cancelled", Toast.LENGTH_SHORT).show()
            },
            onCancelPayment = {
                pendingBlockedAmount = null
                showPaymentSheet = false
            },
            onPayAnyway = {
                executeSimulatedPayment(pendingBlockedAmount!!)
            },
        )
    }

    // Post-Call Cooling-Off Dialog
    if (showCooldownDialog && pendingBlockedAmount != null && selectedContact != null && postCallAlert != null) {
        PostCallCooldownAlertDialog(
            alert = postCallAlert!!,
            remainingSeconds = remainingCooldownSeconds,
            contact = selectedContact!!,
            amount = pendingBlockedAmount!!,
            onCancelPayment = {
                showCooldownDialog = false
                pendingBlockedAmount = null
                showPaymentSheet = false
            },
            onPayAnyway = {
                showCooldownDialog = false
                CallManager.clearPostCallAlert()
                executeSimulatedPayment(pendingBlockedAmount!!)
            },
        )
    }
}

private fun formatMmSs(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}

@Composable
private fun ActiveCallUpiStatusStrip(
    riskLevel: RiskLevel,
    riskProbability: Float,
    callerName: String,
) {
    val percentage = (riskProbability * 100).toInt()

    val (containerBg, statusIcon, statusTitle) = when (riskLevel) {
        RiskLevel.ALERT -> Triple(
            Color(0xFFB91C1C),
            Icons.Rounded.GppBad,
            "High Scam Risk ($percentage%) · Payments Guarded",
        )
        RiskLevel.WARNING -> Triple(
            Color(0xFFB45309),
            Icons.Rounded.Shield,
            "Suspicious Call ($percentage%) · Verify Before Paying",
        )
        RiskLevel.SAFE -> Triple(
            Color(0xFF065F46),
            Icons.Rounded.Shield,
            "Call Guard Active · Connected with $callerName",
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = containerBg,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = statusIcon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = statusTitle,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaymentFraudAlertDialog(
    contact: UpiRecentContact,
    amount: String,
    riskLevel: RiskLevel,
    riskProbability: Float,
    callerName: String,
    phoneNumber: String,
    matchedKeywords: List<String>,
    onEndCallAndCancel: () -> Unit,
    onCancelPayment: () -> Unit,
    onPayAnyway: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val isHighRisk = riskLevel == RiskLevel.ALERT
    val accentColor = if (isHighRisk) Color(0xFFEF4444) else Color(0xFFF59E0B)
    val percentage = (riskProbability * 100).toInt()

    val headline = when (riskLevel) {
        RiskLevel.ALERT -> "PAYMENT BLOCKED · SCAM RISK"
        RiskLevel.WARNING -> "CAUTION · SUSPICIOUS CALL"
        RiskLevel.SAFE -> "ACTIVE UNKNOWN CALL"
    }

    val advisoryText = when (riskLevel) {
        RiskLevel.ALERT -> "SafePay detected strong scam indicators during your call with $callerName. Never transfer money or approve collect requests while on a suspicious call."
        RiskLevel.WARNING -> "Potential social-engineering cues were detected during your call with $callerName. Verify the recipient independently before authorizing this transfer."
        RiskLevel.SAFE -> "You are currently on a call with an unsaved caller ($callerName). Scammers often pressure victims to send UPI payments while staying on the line."
    }

    Dialog(
        onDismissRequest = onCancelPayment,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer),
            border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.7f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isHighRisk) Icons.Rounded.GppBad else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headline,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            letterSpacing = 0.3.sp,
                        )
                        Text(
                            text = if (percentage > 0) "Live Call Risk Score: $percentage%" else "Active Call Protection",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = cs.onSurfaceVariant,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = advisoryText,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = cs.onSurface.copy(alpha = 0.92f),
                )

                if (matchedKeywords.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        matchedKeywords.take(4).forEach { keyword ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = accentColor.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                            ) {
                                Text(
                                    text = keyword,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = accentColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = cs.background,
                    border = BorderStroke(1.dp, cs.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PAYING TO",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onSurfaceVariant,
                                )
                                Text(
                                    text = contact.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onSurface,
                                )
                                Text(
                                    text = contact.upiId,
                                    fontSize = 11.sp,
                                    color = cs.onSurfaceVariant,
                                )
                            }

                            Text(
                                text = "₹$amount",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }

                        if (phoneNumber.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = cs.outlineVariant)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Active Caller: $callerName ($phoneNumber)",
                                fontSize = 11.sp,
                                color = cs.onSurfaceVariant,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = onEndCallAndCancel,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFDC2626),
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "End Call & Cancel Payment",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onCancelPayment,
                    border = BorderStroke(1.dp, cs.outline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                ) {
                    Text(
                        text = "Cancel Payment",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = cs.onSurface,
                    )
                }

                TextButton(
                    onClick = onPayAnyway,
                    contentPadding = PaddingValues(top = 6.dp, bottom = 0.dp),
                ) {
                    Text(
                        text = "I trust this recipient · Pay ₹$amount anyway",
                        fontSize = 11.sp,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostCallCooldownAlertDialog(
    alert: PostCallAlertContext,
    remainingSeconds: Int,
    contact: UpiRecentContact,
    amount: String,
    onCancelPayment: () -> Unit,
    onPayAnyway: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val isHighRisk = alert.riskLevel == RiskLevel.ALERT
    val accentColor = if (isHighRisk) Color(0xFFEF4444) else Color(0xFFF59E0B)
    val percentage = (alert.riskProbability * 100).toInt()

    Dialog(
        onDismissRequest = onCancelPayment,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 16.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer),
            border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.7f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "COOLING-OFF PERIOD · WAIT BEFORE PAYING",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            letterSpacing = 0.3.sp,
                        )
                        Text(
                            text = "Flagged Call Ended · Peak Risk $percentage%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = cs.onSurfaceVariant,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Live Countdown Pill
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Recommended Wait: ${formatMmSs(remainingSeconds)}",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Scammers frequently instruct victims to disconnect the call right before completing a UPI transfer.",
                            fontSize = 11.sp,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (alert.matchedKeywords.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        alert.matchedKeywords.take(4).forEach { keyword ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = accentColor.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                            ) {
                                Text(
                                    text = keyword,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = accentColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = cs.background,
                    border = BorderStroke(1.dp, cs.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PAYING TO",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onSurfaceVariant,
                                )
                                Text(
                                    text = contact.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onSurface,
                                )
                                Text(
                                    text = contact.upiId,
                                    fontSize = 11.sp,
                                    color = cs.onSurfaceVariant,
                                )
                            }

                            Text(
                                text = "₹$amount",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }

                        if (alert.phoneNumber.isNotBlank() || alert.callerName.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = cs.outlineVariant)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Recent Flagged Call: ${alert.callerName} (${alert.phoneNumber})",
                                fontSize = 11.sp,
                                color = cs.onSurfaceVariant,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = onCancelPayment,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text(
                        text = "Wait & Cancel Payment",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                TextButton(
                    onClick = onPayAnyway,
                    contentPadding = PaddingValues(top = 6.dp, bottom = 0.dp),
                ) {
                    Text(
                        text = "I verified independently · Pay ₹$amount anyway",
                        fontSize = 11.sp,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun UpiHeroButton(
    label: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() },
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = color, modifier = Modifier.size(25.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun BillServiceItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() },
    ) {
        Surface(
            modifier = Modifier.size(48.dp),
            shape = CircleShape,
            color = cs.surfaceVariant,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(imageVector = icon, contentDescription = label, tint = cs.onSurface, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = label, fontSize = 10.sp, color = cs.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaymentSheetContent(
    contact: UpiRecentContact,
    isCallGuardRisky: Boolean,
    onProceedToPay: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var amountText by remember { mutableStateOf("100") }
    val quickAmounts = listOf("100", "200", "500", "1000", "2000")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(contact.avatarBg),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = contact.name.take(1), fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(text = contact.name, style = MaterialTheme.typography.titleLarge, color = cs.onSurface)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = contact.upiId, fontSize = 12.sp, color = cs.onSurfaceVariant)
            Spacer(modifier = Modifier.width(4.dp))
            Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = "Verified", tint = cs.primary, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(2.dp))
            Text(text = "UPI Verified", fontSize = 10.sp, color = cs.primary, fontWeight = FontWeight.Medium)
        }

        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter { char -> char.isDigit() } },
            prefix = { Text("₹ ", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface) },
            textStyle = TextStyle(
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = cs.background,
                unfocusedContainerColor = cs.background,
                focusedBorderColor = cs.primary,
                unfocusedBorderColor = cs.outlineVariant,
                focusedTextColor = cs.onSurface,
                unfocusedTextColor = cs.onSurface,
            ),
            modifier = Modifier.fillMaxWidth(0.72f),
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(16.dp))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            quickAmounts.forEach { amt ->
                SuggestionChip(
                    onClick = { amountText = amt },
                    label = {
                        Text(
                            text = "₹$amt",
                            fontSize = 12.sp,
                            color = cs.onSurface,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    },
                    colors = SuggestionChipDefaults.suggestionChipColors(containerColor = cs.surfaceVariant),
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = { onProceedToPay(amountText) },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isCallGuardRisky) Color(0xFFF59E0B) else cs.primary,
                contentColor = if (isCallGuardRisky) Color(0xFF1A1102) else cs.onPrimary,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Text(
                text = "Proceed To Pay ₹${amountText.ifBlank { "0" }}",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
    }
}
