package com.destinationalarm.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DirectionsTransit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.destinationalarm.app.data.model.PlaceSearchResult
import com.destinationalarm.app.data.model.TrackingStatus
import com.destinationalarm.app.ui.MainUiState
import com.destinationalarm.app.ui.components.OsmdroidMapView
import com.destinationalarm.app.ui.components.PermissionChecklist
import com.destinationalarm.app.ui.theme.AlertRed
import com.destinationalarm.app.ui.theme.AmberAccent
import com.destinationalarm.app.ui.theme.ElectricCyan
import com.destinationalarm.app.ui.theme.EmeraldGreen
import com.destinationalarm.app.ui.theme.OledBlack
import com.destinationalarm.app.ui.theme.OledBorder
import com.destinationalarm.app.ui.theme.OledSurface
import com.destinationalarm.app.ui.theme.OledSurfaceElevated
import com.destinationalarm.app.ui.theme.TextPrimary
import com.destinationalarm.app.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun HomeScreen(
    uiState: MainUiState,
    trackingStatus: TrackingStatus,
    permissions: PermissionChecklist,
    onSearchQueryChange: (String) -> Unit,
    onSearchSubmit: () -> Unit,
    onClearSearch: () -> Unit,
    onSelectSearchResult: (PlaceSearchResult) -> Unit,
    onCameraCenterChanged: (Double, Double, Boolean) -> Unit,
    onConfirmCenterPin: () -> Unit,
    onChangePinLocation: () -> Unit,
    onRecenterMyLocation: () -> Unit,
    onToggleDarkMap: () -> Unit,
    onRadiusChange: (Float) -> Unit,
    onEarphoneToggle: (Boolean) -> Unit,
    onEtaToggle: (Boolean) -> Unit,
    onEtaMinutesChange: (Int) -> Unit,
    onToggleFavorite: () -> Unit,
    onRenameSelectedTarget: () -> Unit,
    onStartTrackingClick: () -> Unit,
    onStopTrackingClick: () -> Unit,
    onRequestPermissionsClick: () -> Unit,
    onRequestBatteryOptClick: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var showEtaInfoDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        // Upper Map + Floating Search Bar
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            OsmdroidMapView(
                modifier = Modifier.fillMaxSize(),
                centerPoint = uiState.mapCenterPoint,
                centerNonce = uiState.mapCenterNonce,
                selectedTarget = uiState.selectedTarget,
                radiusKm = uiState.radiusKm,
                userLocation = uiState.currentUserLocation,
                darkMapFilter = uiState.darkMapFilter,
                isPickingLocation = uiState.isPickingLocation,
                isTracking = trackingStatus.isTracking,
                onCameraCenterChanged = onCameraCenterChanged
            )

            // Animated Center Pin when picking destination on map
            if (uiState.isPickingLocation && !trackingStatus.isTracking) {
                val pinOffsetY by animateDpAsState(
                    targetValue = if (uiState.isMapDragging) (-32).dp else (-21).dp,
                    animationSpec = spring(),
                    label = "center_pin_lift"
                )
                Box(
                    modifier = Modifier.align(Alignment.Center),
                    contentAlignment = Alignment.Center
                ) {
                    // Ground target dot
                    Box(
                        modifier = Modifier
                            .size(if (uiState.isMapDragging) 8.dp else 11.dp)
                            .clip(CircleShape)
                            .background(ElectricCyan.copy(alpha = 0.9f))
                    )
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = "Drop pin center",
                        tint = AmberAccent,
                        modifier = Modifier
                            .offset(y = pinOffsetY)
                            .size(48.dp)
                    )
                }
            }

            // Floating Top Search Bar (Photon API)
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = OledSurface.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, OledBorder),
                    shadowElevation = 8.dp
                ) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                "Search station, bus stand, or city…",
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = "Search", tint = ElectricCyan)
                        },
                        trailingIcon = {
                            when {
                                uiState.isSearching -> CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = ElectricCyan
                                )
                                uiState.searchQuery.isNotEmpty() -> IconButton(onClick = {
                                    onClearSearch()
                                    focusManager.clearFocus()
                                }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = TextSecondary)
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            onSearchSubmit()
                            focusManager.clearFocus()
                        }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = ElectricCyan
                        )
                    )
                }

                // Search Dropdown Results (dark frosted-glass autocomplete list)
                AnimatedVisibility(
                    visible = uiState.searchResults.isNotEmpty() || uiState.searchError != null
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xEB0E1014),
                        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                        shadowElevation = 12.dp
                    ) {
                        if (uiState.searchError != null) {
                            Text(
                                text = uiState.searchError,
                                color = AmberAccent,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.heightIn(max = 230.dp)
                            ) {
                                items(uiState.searchResults) { place ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                focusManager.clearFocus()
                                                onSelectSearchResult(place)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DirectionsTransit,
                                            contentDescription = null,
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = place.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = place.subtitle,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    HorizontalDivider(color = OledBorder, thickness = 0.5.dp)
                                }
                            }
                        }
                    }
                }
            }

            // Map Action Buttons (Bottom Right)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = OledSurface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, OledBorder)
                ) {
                    IconButton(onClick = onToggleDarkMap) {
                        Icon(
                            imageVector = if (uiState.darkMapFilter) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Toggle map theme",
                            tint = AmberAccent
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = OledSurface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, OledBorder)
                ) {
                    IconButton(onClick = onRecenterMyLocation) {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = "My Location",
                            tint = ElectricCyan
                        )
                    }
                }
            }
        }

        // Bottom Pure-Black OLED Control Panel
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = OledBlack,
            border = BorderStroke(1.dp, OledBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Permission / OEM Battery Prompt Strip if missing
                if (!permissions.allCoreTrackingGranted || !permissions.backgroundLocationGranted) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF1F1500),
                        border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRequestPermissionsClick() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = AmberAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Grant Location (All the time) & Notification permissions for reliable sleep tracking.",
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberAccent,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Fix",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                } else if (!permissions.batteryOptimizationIgnored) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = OledSurfaceElevated,
                        border = BorderStroke(1.dp, OledBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRequestBatteryOptClick() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.BatteryAlert,
                                contentDescription = null,
                                tint = AmberAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Disable battery optimization so OEM kills don't stop your alarm.",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Allow",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ElectricCyan
                            )
                        }
                    }
                }

                // Bottom Card: Step 1 (Pick Destination) vs Step 2 (Alarm Controls) vs Live Tracking
                val target = uiState.selectedTarget
                if (uiState.isPickingLocation && !trackingStatus.isTracking) {
                    Text(
                        text = "MOVE MAP TO SET DROP LOCATION",
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberAccent,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(AmberAccent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.isResolvingPinAddress) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = AmberAccent
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = AmberAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val pinPlace = uiState.livePinPlace
                            Text(
                                text = when {
                                    uiState.isMapDragging -> "Finding location…"
                                    uiState.isResolvingPinAddress -> "Fetching address…"
                                    pinPlace != null -> pinPlace.name
                                    else -> "Dropped Pin"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    pinPlace != null && !uiState.isMapDragging -> pinPlace.subtitle
                                    else -> String.format(
                                        Locale.US,
                                        "%.4f, %.4f",
                                        uiState.cameraCenter.first,
                                        uiState.cameraCenter.second
                                    )
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        onClick = onConfirmCenterPin,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberAccent,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Confirm Destination", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (target != null) AmberAccent.copy(alpha = 0.16f) else OledSurfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = if (target != null) AmberAccent else TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = target?.name ?: "No destination selected",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = target?.subtitle ?: "Search or move map pin",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (target != null) {
                            if (!trackingStatus.isTracking) {
                                TextButton(onClick = onChangePinLocation) {
                                    Text("Change", color = ElectricCyan, fontWeight = FontWeight.SemiBold)
                                }
                                IconButton(onClick = onRenameSelectedTarget) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Rename location",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            IconButton(onClick = onToggleFavorite) {
                                Icon(
                                    imageVector = if (uiState.isCurrentTargetFavorited) {
                                        Icons.Filled.Star
                                    } else {
                                        Icons.Outlined.StarOutline
                                    },
                                    contentDescription = "Save favorite",
                                    tint = if (uiState.isCurrentTargetFavorited) AmberAccent else TextSecondary
                                )
                            }
                        }
                    }
                }

                if (trackingStatus.isTracking) {
                    // Live Telemetry Card while Foreground Service is running
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = OledSurfaceElevated,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val distKm = trackingStatus.distanceMeters?.let { it / 1000f }
                                Text(
                                    text = if (distKm != null) {
                                        String.format(Locale.US, "%.2f km away", distKm)
                                    } else {
                                        "Acquiring GPS…"
                                    },
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = ElectricCyan
                                )
                                Text(
                                    text = trackingStatus.pollingTier.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldGreen
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val speedKmh = trackingStatus.speedMps * 3.6f
                                val etaText = trackingStatus.etaMinutes?.let { "ETA ~$it min" } ?: "ETA --"
                                Text(
                                    text = String.format(Locale.US, "%.0f km/h • %s", speedKmh, etaText),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                                Text(
                                    text = "Battery ${trackingStatus.batteryPercent}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (trackingStatus.batteryPercent < 15) AlertRed else TextSecondary
                                )
                            }
                        }
                    }

                    Button(
                        onClick = onStopTrackingClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AlertRed,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Stop Tracking", fontWeight = FontWeight.Bold)
                    }
                } else if (!uiState.isPickingLocation) {
                    // Radius Slider (1 km to 15 km)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Wake-Up Radius",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f km", uiState.radiusKm),
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricCyan
                            )
                        }
                        Slider(
                            value = uiState.radiusKm,
                            onValueChange = onRadiusChange,
                            valueRange = 1f..15f,
                            steps = 27, // 0.5 km steps
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricCyan,
                                activeTrackColor = ElectricCyan,
                                inactiveTrackColor = OledBorder
                            )
                        )
                    }

                    // Toggles Row: Earphone-Only & ETA-Based Trigger
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ToggleChipCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.Headphones,
                            title = "Earphone Only",
                            subtitle = if (trackingStatus.earphoneConnected) "Headset detected" else "No headset",
                            checked = uiState.earphoneOnly,
                            onCheckedChange = onEarphoneToggle
                        )
                        ToggleChipCard(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Default.Schedule,
                            title = "ETA Trigger",
                            subtitle = if (uiState.etaTriggerEnabled) "${uiState.etaTriggerMinutes} min before" else "Off",
                            checked = uiState.etaTriggerEnabled,
                            onCheckedChange = onEtaToggle,
                            onInfoClick = { showEtaInfoDialog = true }
                        )
                    }

                    AnimatedVisibility(visible = uiState.etaTriggerEnabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ETA Lead: ${uiState.etaTriggerMinutes}m",
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberAccent,
                                modifier = Modifier.width(92.dp)
                            )
                            Slider(
                                value = uiState.etaTriggerMinutes.toFloat(),
                                onValueChange = { onEtaMinutesChange(it.toInt()) },
                                valueRange = 3f..30f,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = AmberAccent,
                                    activeTrackColor = AmberAccent,
                                    inactiveTrackColor = OledBorder
                                )
                            )
                        }
                    }

                    // Start Tracking Button
                    Button(
                        onClick = onStartTrackingClick,
                        enabled = target != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = Color.Black,
                            disabledContainerColor = OledSurfaceElevated,
                            disabledContentColor = TextSecondary
                        )
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (target != null) "Start Tracking" else "Select a Destination First",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
    if (showEtaInfoDialog) {
        AlertDialog(
            onDismissRequest = { showEtaInfoDialog = false },
            containerColor = OledSurface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("What is ETA Trigger?") },
            text = {
                Text(
                    "Instead of waking you up at a fixed distance, ETA Trigger wakes you up a set " +
                        "number of minutes before you reach your stop. It automatically adjusts " +
                        "whether your bus or train is moving fast or stuck in traffic."
                )
            },
            confirmButton = {
                Button(
                    onClick = { showEtaInfoDialog = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = Color.Black
                    )
                ) {
                    Text("Got it", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun ToggleChipCard(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onInfoClick: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.clickable { onCheckedChange(!checked) },
        shape = RoundedCornerShape(12.dp),
        color = OledSurfaceElevated,
        border = BorderStroke(1.dp, if (checked) ElectricCyan.copy(alpha = 0.65f) else OledBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) ElectricCyan else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (onInfoClick != null) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = "About ETA Trigger",
                            tint = ElectricCyan,
                            modifier = Modifier
                                .size(15.dp)
                                .clickable { onInfoClick() }
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black,
                    checkedTrackColor = ElectricCyan,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = OledBlack
                )
            )
        }
    }
}
