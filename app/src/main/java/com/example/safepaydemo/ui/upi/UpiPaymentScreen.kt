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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tag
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
    val cs = MaterialTheme.colorScheme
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
            .background(cs.background)
            .padding(16.dp)
            .verticalScroll(scrollState),
    ) {
        // Top search bar & My UPI ID pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search name, number, or UPI ID", fontSize = 12.sp, color = cs.onSurfaceVariant) },
                leadingIcon = { Icon(imageVector = Icons.Rounded.Search, contentDescription = null, tint = cs.onSurfaceVariant) },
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
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Money Transfers",
                    style = MaterialTheme.typography.titleMedium,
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
                            selectedContact = UpiRecentContact("Merchant QR Pay", "qr.merchant@okicici", Color(0xFF5BB974))
                            showPaymentSheet = true
                        },
                    )
                    UpiHeroButton(
                        label = "Pay Anyone",
                        icon = Icons.AutoMirrored.Rounded.Send,
                        color = Color(0xFF3B82F6),
                        onClick = {
                            selectedContact = UpiRecentContact("Enter Recipient", "7968495948@ybl", Color(0xFF3B82F6))
                            showPaymentSheet = true
                        },
                    )
                    UpiHeroButton(
                        label = "Bank & Self A/C",
                        icon = Icons.Rounded.AccountBalance,
                        color = Color(0xFF8B5CF6),
                        onClick = {},
                    )
                    UpiHeroButton(
                        label = "Balance",
                        icon = Icons.Rounded.AccountBalanceWallet,
                        color = Color(0xFFF59E0B),
                        onClick = {},
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Recent payments row
        Text(
            text = "RECENT PAYMENTS",
            style = MaterialTheme.typography.labelSmall,
            color = cs.primary,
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
            color = cs.primary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            BillServiceItem(label = "Mobile Recharge", icon = Icons.Rounded.Smartphone)
            BillServiceItem(label = "Credit Card", icon = Icons.Rounded.CreditCard)
            BillServiceItem(label = "Electricity", icon = Icons.Rounded.ElectricBolt)
            BillServiceItem(label = "FASTag", icon = Icons.Rounded.Tag)
        }
    }

    // Payment sheet
    if (showPaymentSheet && selectedContact != null) {
        ModalBottomSheet(
            onDismissRequest = { showPaymentSheet = false },
            sheetState = sheetState,
            containerColor = cs.surfaceContainer,
            contentColor = cs.onSurface,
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
        Text(text = label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun BillServiceItem(label: String, icon: ImageVector) {
    val cs = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = cs.background,
                unfocusedContainerColor = cs.background,
                focusedBorderColor = cs.primary,
                unfocusedBorderColor = Color.Transparent,
                focusedTextColor = cs.onSurface,
                unfocusedTextColor = cs.onSurface,
            ),
            modifier = Modifier.fillMaxWidth(0.7f),
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(16.dp))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            quickAmounts.forEach { amt ->
                SuggestionChip(
                    onClick = { amountText = amt },
                    label = { Text("₹$amt", fontSize = 12.sp, color = cs.onSurface) },
                    colors = SuggestionChipDefaults.suggestionChipColors(containerColor = cs.surfaceVariant),
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                // TODO: Hook SafePay active-call fraud risk blocker here
                onProceedToPay(amountText)
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = cs.primary,
                contentColor = cs.onPrimary,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Text("Proceed To Pay ₹${amountText.ifBlank { "0" }}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = cs.onPrimary)
        }
    }
}