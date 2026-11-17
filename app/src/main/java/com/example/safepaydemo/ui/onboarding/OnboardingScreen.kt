package com.example.safepaydemo.ui.onboarding

import android.Manifest
import android.app.AppOpsManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.safepaydemo.helper.ProtectedAppInfo
import com.example.safepaydemo.helper.ProtectedAppsRepository

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scrollState = rememberScrollState()
    val cs = MaterialTheme.colorScheme

    var currentStep by remember { mutableIntStateOf(0) }

    val telecomManager = remember { context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager }
    var isDefaultDialer by remember { mutableStateOf(telecomManager.defaultDialerPackage == context.packageName) }

    var micGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var phoneStateGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED)
    }
    var contactsGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            },
        )
    }

    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var usageGranted by remember { mutableStateOf(isUsageAccessGranted(context)) }

    var availableApps by remember { mutableStateOf(ProtectedAppsRepository.getAvailableTargetApps(context)) }
    var enabledPackages by remember { mutableStateOf(ProtectedAppsRepository.getEnabledPackages(context)) }

    val isStep1Complete = isDefaultDialer && micGranted && phoneStateGranted && contactsGranted
    val isStep2Complete = overlayGranted && usageGranted

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isDefaultDialer = telecomManager.defaultDialerPackage == context.packageName
                micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                phoneStateGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
                contactsGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
                overlayGranted = Settings.canDrawOverlays(context)
                usageGranted = isUsageAccessGranted(context)
                availableApps = ProtectedAppsRepository.getAvailableTargetApps(context)
                enabledPackages = ProtectedAppsRepository.getEnabledPackages(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val multiplePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        micGranted = results[Manifest.permission.RECORD_AUDIO] ?: micGranted
        phoneStateGranted = results[Manifest.permission.READ_PHONE_STATE] ?: phoneStateGranted
        contactsGranted = results[Manifest.permission.READ_CONTACTS] ?: contactsGranted
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifGranted = results[Manifest.permission.POST_NOTIFICATIONS] ?: notifGranted
        }
    }

    val dialerRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        isDefaultDialer = telecomManager.defaultDialerPackage == context.packageName
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(cs.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp),
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = cs.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "SafePay Setup",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = cs.onBackground,
                    )
                    Text(
                        text = "Real-Time AI Call Protection",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = cs.surfaceContainer,
            ) {
                Text(
                    text = "Step ${currentStep + 1} of 3",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = cs.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 3-Segment Animated Progress Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (stepIdx in 0..2) {
                val isActive = stepIdx <= currentStep
                val barColor by animateColorAsState(
                    targetValue = if (isActive) cs.primary else cs.surfaceContainer,
                    label = "barColor",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(barColor),
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Step Content Scroll Container
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState),
        ) {
            when (currentStep) {
                0 -> Step1Content(
                    isDefaultDialer = isDefaultDialer,
                    isCorePermissionsGranted = micGranted && phoneStateGranted && contactsGranted,
                    onRequestDialerRole = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as RoleManager
                            if (roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                                val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
                                dialerRoleLauncher.launch(intent)
                            }
                        } else {
                            @Suppress("DEPRECATION")
                            val intent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                                @Suppress("DEPRECATION")
                                putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
                            }
                            dialerRoleLauncher.launch(intent)
                        }
                    },
                    onRequestCorePermissions = {
                        val permissions = mutableListOf(
                            Manifest.permission.RECORD_AUDIO,
                            Manifest.permission.READ_PHONE_STATE,
                            Manifest.permission.CALL_PHONE,
                            Manifest.permission.READ_CALL_LOG,
                            Manifest.permission.READ_CONTACTS,
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        multiplePermissionsLauncher.launch(permissions.toTypedArray())
                    },
                )

                1 -> Step2Content(
                    overlayGranted = overlayGranted,
                    usageGranted = usageGranted,
                    onRequestOverlay = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}"),
                        )
                        context.startActivity(intent)
                    },
                    onRequestUsageAccess = {
                        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                        try {
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    },
                )

                2 -> Step3Content(
                    context = context,
                    availableApps = availableApps,
                    enabledPackages = enabledPackages,
                    onTogglePackage = { pkg, enabled ->
                        ProtectedAppsRepository.setPackageEnabled(context, pkg, enabled)
                        enabledPackages = ProtectedAppsRepository.getEnabledPackages(context)
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Bottom Navigation Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (currentStep > 0) {
                OutlinedButton(
                    onClick = { currentStep-- },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Back", fontWeight = FontWeight.SemiBold)
                }
            } else {
                TextButton(onClick = onComplete) {
                    Text(
                        text = "Skip for now",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                    )
                }
            }

            val isCurrentStepReady = when (currentStep) {
                0 -> isStep1Complete
                1 -> isStep2Complete
                else -> true
            }

            Button(
                onClick = {
                    if (currentStep < 2) {
                        currentStep++
                    } else {
                        onComplete()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isCurrentStepReady) cs.primary else cs.surfaceContainer,
                    contentColor = if (isCurrentStepReady) cs.onPrimary else cs.onSurface,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .padding(start = 8.dp),
            ) {
                if (currentStep < 2) {
                    Text(
                        text = if (isCurrentStepReady) "Continue" else "Next Step",
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.RocketLaunch,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Launch SafePay",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun Step1Content(
    isDefaultDialer: Boolean,
    isCorePermissionsGranted: Boolean,
    onRequestDialerRole: () -> Unit,
    onRequestCorePermissions: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme

    Text(
        text = "Core Call Protection",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = cs.onBackground,
    )
    Text(
        text = "SafePay screens incoming calls in real-time, displays call risk HUDs, and performs speech analysis strictly locally on your device.",
        style = MaterialTheme.typography.bodySmall,
        color = cs.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(16.dp))

    // Action 1: Default Dialer
    OnboardingActionCard(
        title = "Set SafePay as Default Phone App",
        subtitle = "Enables full-screen incoming call UI, T9 dialpad, and in-call HUD",
        icon = Icons.Rounded.PhoneInTalk,
        isGranted = isDefaultDialer,
        buttonText = "Set Default Dialer",
        onAction = onRequestDialerRole,
    )

    Spacer(modifier = Modifier.height(12.dp))

    // Action 2: Core Permissions
    OnboardingActionCard(
        title = "Grant Call, Mic & Contacts Access",
        subtitle = "Captures caller speech for Whisper STT & checks contacts to avoid alerting on saved numbers",
        icon = Icons.Rounded.Security,
        isGranted = isCorePermissionsGranted,
        buttonText = "Grant Permissions",
        onAction = onRequestCorePermissions,
    )
}

@Composable
private fun Step2Content(
    overlayGranted: Boolean,
    usageGranted: Boolean,
    onRequestOverlay: () -> Unit,
    onRequestUsageAccess: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme

    Text(
        text = "Heads-Up & UPI Protection",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = cs.onBackground,
    )
    Text(
        text = "SafePay surfaces heads-up scam warnings over third-party apps and detects when protected UPI apps open during a suspicious call.",
        style = MaterialTheme.typography.bodySmall,
        color = cs.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(16.dp))

    // Action 1: Overlay Permission
    OnboardingActionCard(
        title = "Display Over Other Apps",
        subtitle = "Required to render top heads-up scam warning banners over any app",
        icon = Icons.Rounded.Layers,
        isGranted = overlayGranted,
        buttonText = "Allow Display Over Apps",
        onAction = onRequestOverlay,
    )

    Spacer(modifier = Modifier.height(12.dp))

    // Action 2: Usage Access
    OnboardingActionCard(
        title = "Allow Usage Access (UPI Guard)",
        subtitle = "Detects when you open GPay, PhonePe, Paytm, BHIM, or YouTube during a call",
        icon = Icons.Rounded.Shield,
        isGranted = usageGranted,
        buttonText = "Allow Usage Access",
        onAction = onRequestUsageAccess,
    )
}

@Composable
private fun Step3Content(
    context: Context,
    availableApps: List<ProtectedAppInfo>,
    enabledPackages: Set<String>,
    onTogglePackage: (String, Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme

    Text(
        text = "Protected Payment Apps",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = cs.onBackground,
    )
    Text(
        text = "SafePay automatically monitors these installed UPI payment apps during calls out-of-the-box.",
        style = MaterialTheme.typography.bodySmall,
        color = cs.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (availableApps.isEmpty()) {
                Text(
                    text = "No UPI apps detected on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
            } else {
                availableApps.forEachIndexed { index, app ->
                    if (index > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    val isChecked = enabledPackages.contains(app.packageName)
                    val appIcon = remember(app.packageName) {
                        runCatching { context.packageManager.getApplicationIcon(app.packageName) }.getOrNull()
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (appIcon != null) {
                                Image(
                                    bitmap = appIcon.toBitmap().asImageBitmap(),
                                    contentDescription = app.appName,
                                    modifier = Modifier.size(32.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = cs.onSurface,
                                    )
                                    if (app.isDemoApp) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = cs.primary.copy(alpha = 0.2f),
                                        ) {
                                            Text(
                                                text = "DEMO",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = cs.primary,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    fontSize = 10.sp,
                                )
                            }
                        }

                        Switch(
                            checked = isChecked,
                            onCheckedChange = { enabled ->
                                onTogglePackage(app.packageName, enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = cs.surface,
                                checkedTrackColor = cs.primary,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isGranted: Boolean,
    buttonText: String,
    onAction: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isGranted) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (isGranted) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = cs.primary.copy(alpha = 0.16f),
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "GRANTED",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.primary,
                        )
                    }
                }
            } else {
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp),
                ) {
                    Text(
                        text = buttonText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun isUsageAccessGranted(context: Context): Boolean = runCatching {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
    val mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
    mode == AppOpsManager.MODE_ALLOWED
}.getOrDefault(false)
