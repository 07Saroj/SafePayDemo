package com.example.safepaydemo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.safepaydemo.ui.MainNavigationScreen
import com.example.safepaydemo.ui.theme.SafePayDemoTheme
import com.example.safepaydemo.viewmodel.SafePayViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: SafePayViewModel by viewModels()

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            viewModel.onPermissionResult(granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null && !hasMicPermission()) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        setContent {
            SafePayDemoTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                MainNavigationScreen(
                    viewModel = viewModel,
                    viewModelUiState = state,
                    onMicClick = ::onMicClick,
                    onOpenSettings = ::openAppSettings,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (hasMicPermission()) viewModel.onPermissionResult(true)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) viewModel.stopListening()
    }

    private fun onMicClick() {
        if (hasMicPermission()) {
            viewModel.toggleListening()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun hasMicPermission(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun openAppSettings() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            },
        )
    }
}
