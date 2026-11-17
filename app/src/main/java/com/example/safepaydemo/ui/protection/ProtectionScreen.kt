package com.example.safepaydemo.ui.protection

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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PhoneCallback
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Refresh
//import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.safepaydemo.service.SafePayOverlayService
import com.example.safepaydemo.telecom.CallManager

@Composable
fun ProtectionScreen(
    onOpenLiveMicSandbox: () -> Unit,
    onLaunchOnboarding: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scrollState = rememberScrollState()
    val prefs = remember { context.getSharedPreferences("safepay_demo_prefs", Context.MODE_PRIVATE) }
    val cs = MaterialTheme.colorScheme

    val telecomManager = remember { context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager }
    var isDefaultDialer by remember { mutableStateOf(telecomManager.defaultDialerPackage == context.packageName) }
    var showLiveTranscriptDemo by remember {
        mutableStateOf(prefs.getBoolean("show_live_transcript_demo", false))
    }

    var availableApps by remember { mutableStateOf(ProtectedAppsRepository.getAvailableTargetApps(context)) }
    var enabledPackages by remember { mutableStateOf(ProtectedAppsRepository.getEnabledPackages(context)) }

    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var micGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var phoneStateGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED)
    }
    var contactsGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    var usageGranted by remember { mutableStateOf(isUsageAccessGranted(context)) }
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            },
        )
    }

    var isCallGuardArmed by remember { mutableStateOf(overlayGranted && micGranted && phoneStateGranted) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isDefaultDialer = telecomManager.defaultDialerPackage == context.packageName
                overlayGranted = Settings.canDrawOverlays(context)
                micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                phoneStateGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
                contactsGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
                usageGranted = isUsageAccessGranted(context)
                availableApps = ProtectedAppsRepository.getAvailableTargetApps(context)
                enabledPackages = ProtectedAppsRepository.getEnabledPackages(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                }
                isCallGuardArmed = overlayGranted && micGranted && phoneStateGranted
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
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
            .padding(16.dp)
            .verticalScroll(scrollState),
    ) {
        Text(
            text = "SafePay Settings",
            style = MaterialTheme.typography.headlineMedium,
            color = cs.onBackground,
        )
        Text(
            text = "Manage call protection, default dialer role, and demo controls.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Default Phone App Role Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.PhoneInTalk,
                        contentDescription = null,
                        tint = if (isDefaultDialer) cs.primary else cs.secondary,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Set as Default Phone App",
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface,
                        )
                        Text(
                            text = if (isDefaultDialer) "ACTIVE: Default Phone App" else "Enables in-call UI & incoming call screen",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isDefaultDialer) cs.primary else cs.onSurfaceVariant,
                        )
                    }
                }

                if (!isDefaultDialer) {
                    Button(
                        onClick = {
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
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.primary,
                            contentColor = cs.onPrimary,
                        ),
                        shape = RoundedCornerShape(50),
                    ) {
                        Text("SET DEFAULT", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Call Guard Switch
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = if (isCallGuardArmed) cs.primary else cs.error,
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Background Call Guard",
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurface,
                        )
                        Text(
                            text = if (isCallGuardArmed) "ACTIVE: Monitoring calls in background" else "ARM CALL GUARD",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isCallGuardArmed) cs.primary else cs.onSurfaceVariant,
                        )
                    }
                }

                Switch(
                    checked = isCallGuardArmed,
                    onCheckedChange = { checked ->
                        isCallGuardArmed = checked
                        if (checked) {
                            startOverlayService(context, "Demo Call", "Unknown Caller", false)
                        } else {
                            stopOverlayService(context)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = cs.surface,
                        checkedTrackColor = cs.primary,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Live Transcript Demo Toggle Switch
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Show Live Transcription During Calls (Demo)",
                        style = MaterialTheme.typography.titleMedium,
                        color = cs.onSurface,
                    )
                    Text(
                        text = "Controls transcript visibility in Call HUD, Heads-Up Banner & Scam Vault",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }

                Switch(
                    checked = showLiveTranscriptDemo,
                    onCheckedChange = { checked ->
                        showLiveTranscriptDemo = checked
                        prefs.edit().putBoolean("show_live_transcript_demo", checked).apply()
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = cs.surface,
                        checkedTrackColor = cs.primary,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "SYSTEM PERMISSIONS CHECKLIST",
            style = MaterialTheme.typography.labelSmall,
            color = cs.primary,
        )

        Spacer(modifier = Modifier.height(8.dp))

        // 1. Overlay
        PermissionCard(
            title = "Display Over Other Apps",
            subtitle = "Required to render the in-call floating risk pill",
            isGranted = overlayGranted,
            onGrantClick = {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                )
                context.startActivity(intent)
            },
        )

        // 2. Microphone
        PermissionCard(
            title = "Microphone & Speech",
            subtitle = "Captures caller audio for on-device Whisper STT",
            isGranted = micGranted,
            onGrantClick = {
                permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            },
        )

        // 3. Phone State & Call Logs
        PermissionCard(
            title = "Read Phone State & Call Logs",
            subtitle = "Detects incoming calls and shows call history risk badges",
            isGranted = phoneStateGranted,
            onGrantClick = {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.READ_PHONE_STATE,
                        Manifest.permission.READ_CALL_LOG,
                        Manifest.permission.CALL_PHONE,
                    ),
                )
            },
        )

        // 4. Contacts
        PermissionCard(
            title = "Contacts Lookup",
            subtitle = "Automatic speakerphone toggles only on unsaved/unknown callers",
            isGranted = contactsGranted,
            onGrantClick = {
                permissionLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS))
            },
        )

        // 5. Payment App Detection (Usage Access)
        PermissionCard(
            title = "Payment App Detection (Usage Access)",
            subtitle = "Required to surface risk warnings when opening GPay, PhonePe, Paytm or YouTube",
            isGranted = usageGranted,
            onGrantClick = {
                val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                try {
                    context.startActivity(intent)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            },
        )

        // 6. Notifications
        PermissionCard(
            title = "Call Guard Notifications",
            subtitle = "Displays active foreground call protection status notification",
            isGranted = notifGranted,
            onGrantClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                }
            },
        )

        Spacer(modifier = Modifier.height(24.dp))

        val activeCount = availableApps.count { enabledPackages.contains(it.packageName) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "PROTECTED UPI & PAYMENT APPS",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = cs.primary.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = "$activeCount ACTIVE",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }

            IconButton(
                onClick = {
                    availableApps = ProtectedAppsRepository.getAvailableTargetApps(context)
                    enabledPackages = ProtectedAppsRepository.getEnabledPackages(context)
                },
                modifier = Modifier.size(24.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh UPI apps",
                    tint = cs.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        ProtectedAppsSection(
            context = context,
            availableApps = availableApps,
            enabledPackages = enabledPackages,
            onTogglePackage = { pkg, enabled ->
                ProtectedAppsRepository.setPackageEnabled(context, pkg, enabled)
                enabledPackages = ProtectedAppsRepository.getEnabledPackages(context)
            },
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "DEMO & TESTING SHORTCUTS",
            style = MaterialTheme.typography.labelSmall,
            color = cs.primary,
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Launch Setup Wizard
//        OutlinedButton(
//            onClick = onLaunchOnboarding,
//            shape = RoundedCornerShape(12.dp),
//            modifier = Modifier
        // Launch Setup Wizard
        OutlinedButton(
            onClick = onLaunchOnboarding,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
        ) {
            Icon(imageVector = Icons.Rounded.RocketLaunch, contentDescription = null, tint = cs.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Launch Setup Wizard", fontWeight = FontWeight.SemiBold, color = cs.primary)
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Simulate Incoming Scam Call
        Button(
            onClick = {
                if (micGranted) {
                    CallManager.startSimulatedIncomingCall(context, delaySeconds = 5)
                    android.widget.Toast.makeText(
                        context,
                        "Incoming scam call in 5s — switch to Home or any app now!",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                } else {
                    permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                }
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = cs.primary,
                contentColor = cs.onPrimary,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
        ) {
            Icon(imageVector = Icons.AutoMirrored.Rounded.PhoneCallback, contentDescription = null, tint = cs.onPrimary)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Simulate Incoming Scam Call", fontWeight = FontWeight.SemiBold, color = cs.onPrimary)
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Open Live Mic Sandbox
        OutlinedButton(
            onClick = onOpenLiveMicSandbox,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
        ) {
            Icon(imageVector = Icons.Rounded.Mic, contentDescription = null, tint = cs.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Open Live Mic Sandbox", fontWeight = FontWeight.SemiBold, color = cs.primary)
        }
    }
}

@Composable
private fun ProtectedAppsSection(
    context: Context,
    availableApps: List<ProtectedAppInfo>,
    enabledPackages: Set<String>,
    onTogglePackage: (String, Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Heads-up scam alerts automatically pop up if you open any enabled app during a suspicious call.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )

            if (availableApps.isEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "No UPI apps detected on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
            } else {
                Spacer(modifier = Modifier.height(12.dp))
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
private fun PermissionCard(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    onGrantClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = cs.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (isGranted) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = cs.primary.copy(alpha = 0.16f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "GRANTED",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary,
                        )
                    }
                }
            } else {
                Button(
                    onClick = onGrantClick,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB45309)),
                    shape = RoundedCornerShape(50),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("GRANT", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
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

private fun startOverlayService(
    context: Context,
    number: String,
    contactName: String,
    isSaved: Boolean,
) {
    try {
        val intent = Intent(context, SafePayOverlayService::class.java).apply {
            action = SafePayOverlayService.ACTION_START_OVERLAY
            putExtra(SafePayOverlayService.EXTRA_PHONE_NUMBER, number)
            putExtra(SafePayOverlayService.EXTRA_CONTACT_NAME, contactName)
            putExtra(SafePayOverlayService.EXTRA_IS_SAVED_CONTACT, isSaved)
        }
        ContextCompat.startForegroundService(context, intent)
    } catch (e: Exception) {
        e.printStackTrace()
    }
}

private fun stopOverlayService(context: Context) {
    try {
        val intent = Intent(context, SafePayOverlayService::class.java).apply {
            action = SafePayOverlayService.ACTION_STOP_OVERLAY
        }
        context.startService(intent)
    } catch (e: Exception) {
        e.printStackTrace()
    }
}
