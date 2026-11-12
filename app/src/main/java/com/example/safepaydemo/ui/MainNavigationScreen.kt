package com.example.safepaydemo.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.safepaydemo.ui.calllog.CallLogScreen
import com.example.safepaydemo.ui.dialer.DialerScreen
import com.example.safepaydemo.ui.protection.ProtectionScreen
import com.example.safepaydemo.ui.vault.ScamVaultScreen
import com.example.safepaydemo.viewmodel.SafePayViewModel

enum class NavigationTab(
    val title: String,
    val icon: ImageVector,
) {
    DIALER("Dialer", Icons.Default.Call),
    CALL_LOGS("Call History", Icons.Default.History),
    SCAM_VAULT("Scam Vault", Icons.Default.Shield),
    PROTECTION("Protection", Icons.Default.Security),
}

@Composable
fun MainNavigationScreen(
    viewModel: SafePayViewModel,
    viewModelUiState: SafePayViewModel.UiState,
    onMicClick: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var isInMicSandbox by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color(0xFF0F172A),
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF1E293B),
                contentColor = Color.White,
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
                        label = { Text(tab.title) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFF10B981),
                            selectedTextColor = Color(0xFF10B981),
                            unselectedIconColor = Color.Gray,
                            unselectedTextColor = Color.Gray,
                            indicatorColor = Color(0xFF334155),
                        ),
                    )
                }

                NavigationBarItem(
                    selected = isInMicSandbox,
                    onClick = { isInMicSandbox = true },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Mic Sandbox",
                        )
                    },
                    label = { Text("Sandbox") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF10B981),
                        selectedTextColor = Color(0xFF10B981),
                        unselectedIconColor = Color.Gray,
                        unselectedTextColor = Color.Gray,
                        indicatorColor = Color(0xFF334155),
                    ),
                )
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
                )
            } else {
                when (selectedTab) {
                    0 -> DialerScreen(
                        onNavigateToProtection = { selectedTab = 3 },
                    )
                    1 -> CallLogScreen()
                    2 -> ScamVaultScreen()
                    3 -> ProtectionScreen(
                        onOpenLiveMicSandbox = { isInMicSandbox = true },
                    )
                }
            }
        }
    }
}
