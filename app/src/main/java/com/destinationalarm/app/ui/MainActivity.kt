package com.destinationalarm.app.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import com.destinationalarm.app.BuildConfig
import com.destinationalarm.app.R
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.destinationalarm.app.service.TrackingService
import com.destinationalarm.app.ui.alarm.AlarmActivity
import com.destinationalarm.app.ui.components.PermissionChecklist
import com.destinationalarm.app.ui.components.PermissionHelper
import com.destinationalarm.app.ui.screens.HomeScreen
import com.destinationalarm.app.ui.screens.SavedStopsScreen
import com.destinationalarm.app.ui.theme.AmberAccent
import com.destinationalarm.app.ui.theme.DestinationAlarmTheme
import com.destinationalarm.app.ui.theme.ElectricCyan
import com.destinationalarm.app.ui.theme.OledBlack
import com.destinationalarm.app.ui.theme.OledBorder
import com.destinationalarm.app.ui.theme.OledSurface
import com.destinationalarm.app.ui.theme.TextPrimary
import com.destinationalarm.app.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            DestinationAlarmTheme {
                var showSplash by remember { mutableStateOf(true) }
                val trackingStatus by viewModel.trackingStatus.collectAsStateWithLifecycle()

                LaunchedEffect(Unit) {
                    delay(1150L)
                    showSplash = false
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    DestinationAlarmRoot(viewModel = viewModel)

                    AnimatedVisibility(
                        visible = showSplash && !trackingStatus.isAlarmActive,
                        exit = fadeOut(animationSpec = tween(350))
                    ) {
                        LogoSplashOverlay()
                    }
                }
            }
        }
    }
}

@Composable
private fun LogoSplashOverlay() {
    val scale = remember { Animatable(0.84f) }
    LaunchedEffect(Unit) {
        scale.animateTo(
            targetValue = 1.0f,
            animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.scale(scale.value)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                contentDescription = "Destination Alarm Logo",
                modifier = Modifier.size(132.dp)
            )
            Text(
                text = "Destination Alarm",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Sleep easy • Never miss your stop",
                style = MaterialTheme.typography.bodyMedium,
                color = ElectricCyan
            )
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp),
            shape = RoundedCornerShape(20.dp),
            color = OledSurface,
            border = BorderStroke(1.dp, OledBorder)
        ) {
            Text(
                text = "v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun DestinationAlarmRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val savedStops by viewModel.savedStops.collectAsStateWithLifecycle()
    val trackingStatus by viewModel.trackingStatus.collectAsStateWithLifecycle()

    var permissions by remember { mutableStateOf(PermissionHelper.inspect(context)) }
    var showBackgroundLocationRationale by remember { mutableStateOf(false) }
    var showBatteryOptimizationDialog by remember { mutableStateOf(false) }
    var promptedBackgroundThisSession by remember { mutableStateOf(false) }
    var promptedBatteryThisSession by remember { mutableStateOf(false) }
    var pendingStartAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    // If alarm is currently ringing and user opens app, jump straight to AlarmActivity
    LaunchedEffect(trackingStatus.isAlarmActive) {
        if (trackingStatus.isAlarmActive) {
            val intent = Intent(context, AlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(AlarmActivity.EXTRA_DESTINATION_NAME, trackingStatus.target?.name ?: "Destination")
                putExtra(AlarmActivity.EXTRA_ALARM_MESSAGE, trackingStatus.alarmMessage ?: "Wake up! Approaching stop.")
                putExtra(AlarmActivity.EXTRA_ALARM_REASON, trackingStatus.alarmReason?.name ?: "")
            }
            context.startActivity(intent)
        }
    }

    val bgLocationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissions = PermissionHelper.inspect(context)
        if (!permissions.batteryOptimizationIgnored && !promptedBatteryThisSession) {
            promptedBatteryThisSession = true
            showBatteryOptimizationDialog = true
        } else {
            pendingStartAction?.invoke()
            pendingStartAction = null
        }
    }

    val basePermissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissions = PermissionHelper.inspect(context)
        if (permissions.anyLocationGranted) {
            viewModel.refreshCurrentLocation()
            if (!permissions.backgroundLocationGranted &&
                !promptedBackgroundThisSession &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            ) {
                promptedBackgroundThisSession = true
                showBackgroundLocationRationale = true
            } else if (!permissions.batteryOptimizationIgnored &&
                !promptedBatteryThisSession &&
                pendingStartAction != null
            ) {
                promptedBatteryThisSession = true
                showBatteryOptimizationDialog = true
            } else {
                pendingStartAction?.invoke()
                pendingStartAction = null
            }
        } else {
            pendingStartAction = null
        }
    }

    fun launchCorePermissionFlow(forcePrompt: Boolean = false) {
        val toRequest = buildList {
            if (!permissions.fineLocationGranted) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (!permissions.notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (toRequest.isNotEmpty()) {
            basePermissionsLauncher.launch(toRequest.toTypedArray())
        } else if (!permissions.backgroundLocationGranted &&
            (forcePrompt || !promptedBackgroundThisSession) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        ) {
            promptedBackgroundThisSession = true
            showBackgroundLocationRationale = true
        } else if (!permissions.batteryOptimizationIgnored && (forcePrompt || !promptedBatteryThisSession)) {
            promptedBatteryThisSession = true
            showBatteryOptimizationDialog = true
        }
    }

    fun openBatteryOptimizationSettings() {
        runCatching {
            context.startActivity(PermissionHelper.requestIgnoreBatteryOptimizationsIntent(context))
        }.onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
    }

    fun handleStartTrackingWithChecks(startBlock: () -> Unit) {
        permissions = PermissionHelper.inspect(context)
        if (!permissions.anyLocationGranted) {
            pendingStartAction = startBlock
            launchCorePermissionFlow(forcePrompt = true)
            return
        }
        if (!permissions.backgroundLocationGranted &&
            !promptedBackgroundThisSession &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        ) {
            pendingStartAction = startBlock
            promptedBackgroundThisSession = true
            showBackgroundLocationRationale = true
            return
        }
        if (!permissions.batteryOptimizationIgnored && !promptedBatteryThisSession) {
            pendingStartAction = startBlock
            promptedBatteryThisSession = true
            showBatteryOptimizationDialog = true
            return
        }
        startBlock()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissions = PermissionHelper.inspect(context)
                if (permissions.anyLocationGranted) {
                    viewModel.refreshCurrentLocation()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        permissions = PermissionHelper.inspect(context)
        if (permissions.anyLocationGranted) {
            viewModel.refreshCurrentLocation()
        } else {
            launchCorePermissionFlow()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        containerColor = OledBlack,
        bottomBar = {
            NavigationBar(
                containerColor = OledSurface,
                contentColor = TextPrimary
            ) {
                NavigationBarItem(
                    selected = uiState.activeTab == HomeTab.MAP,
                    onClick = { viewModel.selectTab(HomeTab.MAP) },
                    icon = { Icon(Icons.Default.Map, contentDescription = "Map") },
                    label = { Text("Map & Alarm") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = ElectricCyan,
                        selectedTextColor = ElectricCyan,
                        indicatorColor = ElectricCyan.copy(alpha = 0.14f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
                NavigationBarItem(
                    selected = uiState.activeTab == HomeTab.SAVED_STOPS,
                    onClick = { viewModel.selectTab(HomeTab.SAVED_STOPS) },
                    icon = { Icon(Icons.Default.Bookmarks, contentDescription = "Saved Stops") },
                    label = { Text("Saved Stops (${savedStops.size})") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = AmberAccent,
                        selectedTextColor = AmberAccent,
                        indicatorColor = AmberAccent.copy(alpha = 0.14f),
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary
                    )
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (uiState.activeTab) {
                HomeTab.MAP -> HomeScreen(
                    uiState = uiState,
                    trackingStatus = trackingStatus,
                    permissions = permissions,
                    onSearchQueryChange = viewModel::onSearchQueryChanged,
                    onSearchSubmit = viewModel::submitSearchNow,
                    onClearSearch = viewModel::clearSearch,
                    onSelectSearchResult = viewModel::onSearchResultSelected,
                    onCameraCenterChanged = viewModel::onCameraCenterChanged,
                    onConfirmCenterPin = viewModel::confirmCenterPin,
                    onChangePinLocation = viewModel::startRepickingLocation,
                    onRecenterMyLocation = {
                        permissions = PermissionHelper.inspect(context)
                        if (permissions.anyLocationGranted) {
                            viewModel.refreshCurrentLocation(recenterMap = true)
                        } else {
                            launchCorePermissionFlow(forcePrompt = true)
                        }
                    },
                    onToggleDarkMap = viewModel::toggleDarkMapFilter,
                    onRadiusChange = viewModel::updateRadiusKm,
                    onEarphoneToggle = viewModel::toggleEarphoneOnly,
                    onEtaToggle = viewModel::toggleEtaTrigger,
                    onEtaMinutesChange = viewModel::updateEtaMinutes,
                    onToggleFavorite = viewModel::toggleFavoriteSelectedTarget,
                    onRenameSelectedTarget = viewModel::openRenameSelectedTarget,
                    onStartTrackingClick = {
                        handleStartTrackingWithChecks { viewModel.startTracking(context) }
                    },
                    onStopTrackingClick = { viewModel.stopTracking(context) },
                    onRequestPermissionsClick = { launchCorePermissionFlow(forcePrompt = true) },
                    onRequestBatteryOptClick = { showBatteryOptimizationDialog = true }
                )

                HomeTab.SAVED_STOPS -> SavedStopsScreen(
                    stops = savedStops,
                    onSelectStop = { stop -> viewModel.onSavedStopSelected(stop) },
                    onQuickTrackStop = { stop ->
                        handleStartTrackingWithChecks {
                            viewModel.onSavedStopSelected(stop, autoStartContext = context)
                        }
                    },
                    onToggleFavorite = viewModel::toggleFavoriteStop,
                    onRenameStop = viewModel::openRenameSavedStop,
                    onDeleteStop = viewModel::deleteSavedStop
                )
            }
        }
    }

    if (showBackgroundLocationRationale && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        AlertDialog(
            onDismissRequest = { showBackgroundLocationRationale = false },
            containerColor = OledSurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Allow Background Location") },
            text = {
                Text(
                    "To wake you up when your bus or train approaches while your screen is locked " +
                        "in your pocket, please select \"Allow all the time\" on the next screen."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBackgroundLocationRationale = false
                        bgLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color.Black)
                ) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showBackgroundLocationRationale = false
                    pendingStartAction?.invoke()
                    pendingStartAction = null
                }) {
                    Text("Not now", color = TextSecondary)
                }
            }
        )
    }

    if (showBatteryOptimizationDialog) {
        AlertDialog(
            onDismissRequest = {
                showBatteryOptimizationDialog = false
                pendingStartAction?.invoke()
                pendingStartAction = null
            },
            containerColor = OledSurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Prevent Overnight Sleep Kills") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Android OEMs (Xiaomi, Samsung, OnePlus, Realme, Vivo) aggressively kill background " +
                            "GPS services during overnight travel. Exempt Destination Alarm from battery optimization " +
                            "so your wake-up alarm never misses a stop."
                    )
                    if (!permissions.fullScreenIntentAllowed) {
                        Text(
                            "Note: Also allow Full-Screen Alarms in Android 14+ settings if prompted so the alarm wakes over the lock screen.",
                            color = AmberAccent,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!permissions.fullScreenIntentAllowed) {
                        TextButton(onClick = {
                            runCatching { context.startActivity(PermissionHelper.manageFullScreenIntent(context)) }
                        }) {
                            Text("Lockscreen Alarm", color = AmberAccent)
                        }
                    }
                    Button(
                        onClick = {
                            showBatteryOptimizationDialog = false
                            openBatteryOptimizationSettings()
                            pendingStartAction?.invoke()
                            pendingStartAction = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = Color.Black)
                    ) {
                        Text("Allow Unrestricted")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showBatteryOptimizationDialog = false
                    pendingStartAction?.invoke()
                    pendingStartAction = null
                }) {
                    Text("Skip & Start", color = TextSecondary)
                }
            }
        )
    }

    uiState.nameDialog?.let { dialogState ->
        StopNameDialog(
            dialogState = dialogState,
            onDismiss = viewModel::dismissStopNameDialog,
            onConfirm = viewModel::confirmStopName
        )
    }
}

@Composable
private fun StopNameDialog(
    dialogState: StopNameDialogState,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(dialogState) { mutableStateOf(dialogState.initialName) }
    val isNew = dialogState is StopNameDialogState.ConfirmNewLocation

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OledSurface,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Text(if (isNew) "Name This Stop" else "Rename Stop")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isNew) {
                        "Give this stop a recognizable name (e.g., Home, Rayachoty Bus Stand, College)."
                    } else {
                        "Enter a new name for this saved stop."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Enter stop name", color = TextSecondary) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onConfirm(text) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = OledBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = ElectricCyan
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = Color.Black
                )
            ) {
                Text(
                    text = if (isNew) "Save / Confirm" else "Save",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
