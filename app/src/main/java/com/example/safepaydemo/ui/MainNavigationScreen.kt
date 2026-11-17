package com.example.safepaydemo.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import com.example.safepaydemo.ui.calllog.CallLogScreen
import com.example.safepaydemo.ui.dialer.DialerScreen
import com.example.safepaydemo.ui.protection.ProtectionScreen
import com.example.safepaydemo.ui.upi.UpiPaymentScreen
import com.example.safepaydemo.ui.vault.ScamVaultScreen
import com.example.safepaydemo.viewmodel.SafePayViewModel

enum class NavigationTab(
    val title: String,
    val icon: ImageVector,
) {
    DIALER("Dialer", Icons.Rounded.Call),
    CALL_LOGS("Call History", Icons.Rounded.History),
    UPI_PAY("UPI Pay", Icons.Rounded.QrCodeScanner),
    SCAM_VAULT("Scam Vault", Icons.Rounded.Shield),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

@Composable
fun MainNavigationScreen(
    viewModel: SafePayViewModel,
    viewModelUiState: SafePayViewModel.UiState,
    onMicClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onResetOnboarding: () -> Unit = {},
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var isInMicSandbox by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme

    Scaffold(
        containerColor = cs.background,
        bottomBar = {
            NavigationBar(
                containerColor = cs.surface,
                contentColor = cs.onSurface,
            ) {
                NavigationTab.entries.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = (!isInMicSandbox) && (selectedTab == index),
                        onClick = {
                            isInMicSandbox = false
                            selectedTab = index
                        },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.title,
                            )
                        },
                        label = {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = cs.onSecondaryContainer,
                            selectedTextColor = cs.onSurface,
                            unselectedIconColor = cs.onSurfaceVariant,
                            unselectedTextColor = cs.onSurfaceVariant,
                            indicatorColor = cs.secondaryContainer,
                        ),
                    )
                }
            }
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            if (isInMicSandbox) {
                SafePayScreen(
                    state = viewModelUiState,
                    onMicClick = onMicClick,
                    onReset = viewModel::reset,
                    onOpenSettings = onOpenSettings,
                    onBackClick = { isInMicSandbox = false },
                )
            } else {
                when (selectedTab) {
                    0 -> DialerScreen(
                        onNavigateToProtection = { selectedTab = 4 },
                    )
                    1 -> CallLogScreen()
                    2 -> UpiPaymentScreen()
                    3 -> ScamVaultScreen()
                    4 -> ProtectionScreen(
                        onOpenLiveMicSandbox = { isInMicSandbox = true },
                        onLaunchOnboarding = onResetOnboarding,
                    )
                }
            }
        }
    }
}
