package com.lenshub.glasses.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lenshub.glasses.model.ConnectedDevice
import com.lenshub.glasses.model.DeviceCategory
import com.lenshub.glasses.ui.LensHubViewModel
import com.lenshub.glasses.ui.theme.AccentOrange
import com.lenshub.glasses.ui.theme.AccentOrangeSoft
import com.lenshub.glasses.ui.theme.BorderSubtle
import com.lenshub.glasses.ui.theme.InfoBlue
import com.lenshub.glasses.ui.theme.LiveGreen
import com.lenshub.glasses.ui.theme.PttRed
import com.lenshub.glasses.ui.theme.SurfaceDark
import com.lenshub.glasses.ui.theme.SurfaceElevated
import com.lenshub.glasses.ui.theme.TextPrimary
import com.lenshub.glasses.ui.theme.TextSecondary

@Composable
fun HubPttScreen(vm: LensHubViewModel) {
    val glasses by vm.glasses.collectAsState()
    val devices by vm.devices.collectAsState()
    val selectedId by vm.selectedDeviceId.collectAsState()
    val activePttId by vm.activePttDeviceId.collectAsState()
    val hubUrl by vm.hubServer.hubUrl.collectAsState()
    val hubRunning by vm.hubServer.isRunning.collectAsState()
    val micLevel by vm.audioEngine.micLevel.collectAsState()
    val btRouted by vm.audioEngine.bluetoothMicRouted.collectAsState()
    val settings by vm.settings.collectAsState()
    val haptics = LocalHapticFeedback.current

    var showAddDialog by remember { mutableStateOf(false) }

    val selectedDevice = devices.find { it.id == selectedId } ?: devices.firstOrNull()
    val activePttDevice = devices.find { it.id == activePttId }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Glasses & Multi-Device Hub Banner
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    border = BorderStroke(1.dp, BorderSubtle),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(AccentOrangeSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Headphones, contentDescription = null, tint = AccentOrange)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = glasses.deviceName,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(if (glasses.isConnected) LiveGreen else AccentOrange)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (glasses.isDemoMode) "Hub Active • Demo Glasses" else "Connected via BLE",
                                            color = TextSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                            Surface(
                                color = SurfaceElevated,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.BatteryChargingFull,
                                        contentDescription = null,
                                        tint = LiveGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("${glasses.batteryPercent}%", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        // Hub URL bar for PCs, laptops, phones, radios to join over Wi-Fi
                        Surface(
                            color = SurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (hubRunning) LiveGreen.copy(alpha = 0.4f) else BorderSubtle)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        Icons.Default.WifiTethering,
                                        contentDescription = null,
                                        tint = if (hubRunning) LiveGreen else TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            "Join from PC / Phone / Tablet / Radio Browser:",
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = hubUrl,
                                            color = TextPrimary,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                                Surface(
                                    color = if (btRouted) InfoBlue.copy(alpha = 0.2f) else SurfaceDark,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (btRouted) "BT SCO" else "HUB LIVE",
                                        color = if (btRouted) InfoBlue else LiveGreen,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Audio Routing Summary Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "LISTEN-ALL MIXER (${devices.count { !it.isMuted }}/${devices.size} Active)",
                            color = TextSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            "You hear all unmuted devices. Hold PTT on any card to talk ONLY to it.",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    OutlinedButton(
                        onClick = { showAddDialog = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        border = BorderStroke(1.dp, AccentOrange)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = AccentOrange)
                        Spacer(Modifier.width(4.dp))
                        Text("Add", color = AccentOrange, fontSize = 12.sp)
                    }
                }
            }

            // Connected Device Cards
            items(devices, key = { it.id }) { device ->
                DeviceChannelCard(
                    device = device,
                    isSelected = device.id == selectedDevice?.id,
                    isPttTransmitting = device.id == activePttId,
                    onSelect = { vm.selectDevice(device.id) },
                    onVolumeChange = { vm.setDeviceVolume(device.id, it) },
                    onToggleMute = { vm.toggleDeviceMute(device.id) },
                    onRemove = if (device.isSimulated) ({ vm.removeLocalDevice(device.id) }) else null,
                    onPttStart = {
                        if (settings.pttHapticFeedback) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        vm.beginPushToTalk(device.id)
                    },
                    onPttEnd = { vm.endPushToTalk() }
                )
            }
        }

        // Bottom Master Push-to-Talk Bar (for selected device)
        val isTalking = activePttDevice != null
        val pttBg by animateColorAsState(
            targetValue = if (isTalking) PttRed else AccentOrange,
            label = "pttBg"
        )

        Surface(
            color = SurfaceDark,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, if (isTalking) PttRed else BorderSubtle)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (isTalking) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = null,
                            tint = if (isTalking) PttRed else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isTalking) {
                                "MIC LIVE -> ${activePttDevice?.name} ONLY"
                            } else {
                                "MIC GATED (MUTED) • Target: ${selectedDevice?.name ?: "None"}"
                            },
                            color = if (isTalking) PttRed else TextSecondary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                    if (settings.volumeDownAsPtt) {
                        Text("Vol- PTT", color = InfoBlue, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }

                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { micLevel.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (isTalking) PttRed else LiveGreen,
                    trackColor = SurfaceElevated
                )
                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(pttBg)
                        .pointerInput(selectedDevice?.id) {
                            detectTapGestures(
                                onPress = {
                                    val targetId = selectedDevice?.id ?: return@detectTapGestures
                                    if (settings.pttHapticFeedback) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    vm.beginPushToTalk(targetId)
                                    tryAwaitRelease()
                                    vm.endPushToTalk()
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isTalking) {
                                "TRANSMITTING TO ${activePttDevice?.name?.uppercase()}..."
                            } else {
                                "HOLD TO PUSH MIC -> ${selectedDevice?.name?.uppercase() ?: "SELECT DEVICE"}"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddDeviceDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { name, cat ->
                vm.addManualDevice(name, cat)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun DeviceChannelCard(
    device: ConnectedDevice,
    isSelected: Boolean,
    isPttTransmitting: Boolean,
    onSelect: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onRemove: (() -> Unit)?,
    onPttStart: () -> Unit,
    onPttEnd: () -> Unit
) {
    val borderColor = when {
        isPttTransmitting -> PttRed
        isSelected -> AccentOrange
        else -> BorderSubtle
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() },
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(if (isSelected || isPttTransmitting) 1.5.dp else 1.dp, borderColor),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isPttTransmitting) PttRed.copy(alpha = 0.2f) else SurfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = categoryIcon(device.category),
                            contentDescription = null,
                            tint = if (isPttTransmitting) PttRed else if (isSelected) AccentOrange else TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(device.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${device.category.label} • ${device.ipAddress}",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                            if (!device.isMuted) {
                                Spacer(Modifier.width(6.dp))
                                Text("• LISTENING", color = LiveGreen, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Individual Per-Device HOLD-TO-TALK Button
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isPttTransmitting) PttRed else SurfaceElevated)
                        .border(
                            1.dp,
                            if (isPttTransmitting) PttRed else AccentOrange.copy(alpha = 0.6f),
                            RoundedCornerShape(10.dp)
                        )
                        .pointerInput(device.id) {
                            detectTapGestures(
                                onPress = {
                                    onPttStart()
                                    tryAwaitRelease()
                                    onPttEnd()
                                }
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Mic,
                            contentDescription = "Hold to talk to ${device.name}",
                            tint = if (isPttTransmitting) Color.White else AccentOrange,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isPttTransmitting) "LIVE" else "HOLD PTT",
                            color = if (isPttTransmitting) Color.White else AccentOrange,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Live incoming audio meter + per-device volume + mute
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleMute, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (device.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = "Mute device",
                        tint = if (device.isMuted) PttRed else LiveGreen,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Slider(
                    value = if (device.isMuted) 0f else device.volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = AccentOrange,
                        activeTrackColor = if (device.isMuted) TextSecondary else LiveGreen,
                        inactiveTrackColor = SurfaceElevated
                    )
                )
                Text(
                    "${(device.volume * 100).toInt()}%",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.width(34.dp)
                )
                if (onRemove != null) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Live incoming audio level bar
            LinearProgressIndicator(
                progress = { device.audioLevel.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (device.isMuted) BorderSubtle else LiveGreen,
                trackColor = SurfaceElevated
            )
        }
    }
}

@Composable
private fun AddDeviceDialog(
    onDismiss: () -> Unit,
    onAdd: (String, DeviceCategory) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(DeviceCategory.PC_LAPTOP) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Add Connected Device Slot", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "For live Wi-Fi audio, open the Hub URL on the other device's browser. You can also add a local/demo channel here:",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Device Name") },
                    placeholder = { Text("e.g., Gaming PC, Radio Ch 2") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DeviceCategory.entries.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat.label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name, selectedCategory) },
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
            ) {
                Text("Add Device")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun categoryIcon(category: DeviceCategory): ImageVector = when (category) {
    DeviceCategory.PC_LAPTOP -> Icons.Default.Computer
    DeviceCategory.PHONE_TABLET -> Icons.Default.PhoneAndroid
    DeviceCategory.AI_GLASSES -> Icons.Default.RemoveRedEye
    DeviceCategory.RADIO_BT -> Icons.Default.Radio
}
