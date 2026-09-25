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
import com.example.safepaydemo.ui.SafePayScreen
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

        // Ask for the microphone as soon as the app opens (only on a fresh launch, so rotating
        // the phone does not re-prompt).
        if (savedInstanceState == null && !hasMicPermission()) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        setContent {
            SafePayDemoTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                SafePayScreen(
                    state = state,
                    onMicClick = ::onMicClick,
                    onReset = viewModel::reset,
                    onOpenSettings = ::openAppSettings,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The user may have granted the permission from system Settings while we were away.
        if (hasMicPermission()) viewModel.onPermissionResult(true)
    }

    override fun onStop() {
        super.onStop()
        // Release the mic when the app leaves the foreground (but not on rotation).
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
