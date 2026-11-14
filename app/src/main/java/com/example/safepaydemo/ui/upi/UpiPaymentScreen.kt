package com.example.safepaydemo.ui.upi

import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    val scrollState = rememberScrollState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedContact by remember { mutableStateOf<UpiRecentContact?>(null) }
    var showPaymentSheet by remember { mutableStateOf(false) }

    val recentContacts = remember {
        listOf(
            UpiRecentContact("Dipali", "dipali.s@okicici", Color(0xFFE11D48)),
            UpiRecentContact("Mom", "mom.home@ybl", Color(0xFFD97706)),
            UpiRecentContact("Sahil Khan", "sahil.k@paytm", Color(0xFF2563EB)),
            UpiRecentContact("Rohit Singh", "rohit.singh@okaxis", Color(0xFF059669)),
            UpiRecentContact("Swiggy", "swiggy.orders@icici", Color(0xFFEA580C)),
        )
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .padding(16.dp)
            .verticalScroll(scrollState),
    ) {
        // Top Search Bar & My UPI ID Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search name, number, or UPI ID", fontSize = 12.sp, color = Color.Gray) },
                leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null, tint = Color.Gray) },
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF1E293B),
                    unfocusedContainerColor = Color(0xFF1E293B),
                    focusedBorderColor = Color(0xFF10B981),
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                ),
                modifier = Modifier.weight(1f),
                singleLine = true,
            )

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF1E293B),
            ) {
                Text(
                    text = "safepay.user@okicici",
                    fontSize = 10.sp,
                    color = Color(0xFF10B981),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // UPI Money Transfer Hero Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Money Transfers",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    UpiHeroButton(
                        label = "Scan any QR",
                        icon = Icons.Default.QrCodeScanner,
                        color = Color(0xFF10B981),
                        onClick = {
                            selectedContact = UpiRecentContact("Merchant QR Pay", "qr.merchant@okicici", Color(0xFF10B981))
                            showPaymentSheet = true
                        },
                    )
                    UpiHeroButton(
                        label = "Pay Anyone",
                        icon = Icons.AutoMirrored.Filled.Send,
                        color = Color(0xFF3B82F6),
                        onClick = {
                            selectedContact = UpiRecentContact("Enter Recipient", "7968495948@ybl", Color(0xFF3B82F6))
                            showPaymentSheet = true
                        },
                    )
                    UpiHeroButton(
                        label = "Bank & Self A/C",
                        icon = Icons.Default.AccountBalance,
                        color = Color(0xFF8B5CF6),
                        onClick = {},
                    )
                    UpiHeroButton(
                        label = "Balance",
                        icon = Icons.Default.AccountBalanceWallet,
                        color = Color(0xFFF59E0B),
                        onClick = {},
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Recent Payments Row
        Text(
            text = "RECENT PAYMENTS",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF10B981),
        )
        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(recentContacts) { contact ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable {
                        selectedContact = contact
                        showPaymentSheet = true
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
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = contact.name,
                        fontSize = 11.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Recharge & Bills Section
        Text(
            text = "RECHARGE & BILL PAYMENTS",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF10B981),
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            BillServiceItem(label = "Mobile Recharge", icon = Icons.Default.Smartphone)
            BillServiceItem(label = "Credit Card", icon = Icons.Default.CreditCard)
            BillServiceItem(label = "Electricity", icon = Icons.Default.ElectricBolt)
            BillServiceItem(label = "FASTag", icon = Icons.Default.Tag)
        }
    }

    // Payment Sheet
    if (showPaymentSheet && selectedContact != null) {
        ModalBottomSheet(
            onDismissRequest = { showPaymentSheet = false },
            sheetState = sheetState,
            containerColor = Color(0xFF1E293B),
            contentColor = Color.White,
        ) {
            PaymentSheetContent(
                contact = selectedContact!!,
                onProceedToPay = { amount ->
                    showPaymentSheet = false
                    // TODO: Hook SafePay active-call fraud risk blocker here
                    Toast.makeText(context, "Simulated payment of ₹$amount to ${selectedContact?.name} processed", Toast.LENGTH_LONG).show()
                },
            )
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
                .background(color.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = label, tint = color, modifier = Modifier.size(26.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun BillServiceItem(label: String, icon: ImageVector) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            modifier = Modifier.size(48.dp),
            shape = CircleShape,
            color = Color(0xFF334155),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(imageVector = icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = label, fontSize = 10.sp, color = Color.LightGray)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaymentSheetContent(
    contact: UpiRecentContact,
    onProceedToPay: (String) -> Unit,
) {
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
            Text(text = contact.name.take(1), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(text = contact.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = contact.upiId, fontSize = 12.sp, color = Color.Gray)
            Spacer(modifier = Modifier.width(4.dp))
            Icon(imageVector = Icons.Default.CheckCircle, contentDescription = "Verified", tint = Color(0xFF10B981), modifier = Modifier.size(14.dp))
            Text(text = "UPI Verified", fontSize = 10.sp, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it.filter { char -> char.isDigit() } },
            prefix = { Text("₹ ", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color(0xFF0F172A),
                unfocusedContainerColor = Color(0xFF0F172A),
                focusedBorderColor = Color(0xFF10B981),
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
            ),
            modifier = Modifier.fillMaxWidth(0.7f),
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(16.dp))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            quickAmounts.forEach { amt ->
                SuggestionChip(
                    onClick = { amountText = amt },
                    label = { Text("₹$amt", fontSize = 12.sp, color = Color.White) },
                    colors = SuggestionChipDefaults.suggestionChipColors(containerColor = Color(0xFF334155)),
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                // TODO: Hook SafePay active-call fraud risk blocker here
                onProceedToPay(amountText)
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Text("Proceed To Pay ₹${amountText.ifBlank { "0" }}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}
