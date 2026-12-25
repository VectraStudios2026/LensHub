package com.lenshub.glasses.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.lenshub.glasses.ui.theme.LocalApplePalette

@Composable
fun HubPttScreen(vm: LensHubViewModel) {
    val p = LocalApplePalette.current
    val glasses by vm.glasses.collectAsState()
    val devices by vm.devices.collectAsState()
    val selectedId by vm.selectedDeviceId.collectAsState()
    val activePttId by vm.activePttDeviceId.collectAsState()
    val hubUrl by vm.hubServer.hubUrl.collectAsState()
    val hubRunning by vm.hubServer.isRunning.collectAsState()
    val micLevel by vm.audioEngine.micLevel.collectAsState()
    val btRouted by vm.audioEngine.bluetoothMicRouted.collectAsState()
    val audioOutputName by vm.audioEngine.activeAudioOutputName.collectAsState()
    val btAudioConnected by vm.audioEngine.isBluetoothAudioConnected.collectAsState()
    val settings by vm.settings.collectAsState()
    val haptics = LocalHapticFeedback.current

    var showAddDialog by remember { mutableStateOf(false) }

    val selectedDevice = devices.find { it.id == selectedId } ?: devices.firstOrNull()
    val activePttDevice = devices.find { it.id == activePttId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas)
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Apple-style Large Page Title
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "Audio Hub",
                            color = p.label,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.6).sp
                        )
                        Text(
                            "Listen to all devices • Push-to-Talk to one",
                            color = p.secondaryLabel,
                            fontSize = 13.sp
                        )
                    }
                    Surface(
                        onClick = { showAddDialog = true },
                        color = p.card,
                        shape = CircleShape,
                        border = BorderStroke(0.5.dp, p.separator)
                    ) {
                        Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Add, contentDescription = "Add Device", tint = p.blue, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // AirPods-style Hero Device Card
            item {
                Surface(
                    color = p.card,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(0.5.dp, p.separator),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(p.blue.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Headphones, contentDescription = null, tint = p.blue, modifier = Modifier.size(24.dp))
                                }
                                Spacer(Modifier.width(14.dp))
                                Column {
                                    Text(
                                        text = glasses.deviceName,
                                        color = p.label,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 18.sp,
                                        letterSpacing = (-0.3).sp
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (btAudioConnected) p.green else p.orange)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Audio: $audioOutputName",
                                            color = if (btAudioConnected) p.green else p.secondaryLabel,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                            Surface(
                                color = p.green.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    "${glasses.batteryPercent}%",
                                    color = p.green,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = p.separator)
                        Spacer(Modifier.height(14.dp))

                        // AirPlay / Wi-Fi Bridge URL + Test Sound Pill
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    Icons.Default.WifiTethering,
                                    contentDescription = null,
                                    tint = if (hubRunning) p.blue else p.tertiaryLabel,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text("Join from any browser on Wi-Fi", color = p.secondaryLabel, fontSize = 11.sp)
                                    Text(
                                        hubUrl,
                                        color = p.label,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                            Surface(
                                onClick = { vm.testGlassesAudio() },
                                color = p.blue.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text(
                                    if (btRouted) "BT Mic" else "Test Sound",
                                    color = p.blue,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Section Header
            item {
                Text(
                    "CONNECTED CHANNELS (${devices.count { !it.isMuted }}/${devices.size} LISTENING)",
                    color = p.secondaryLabel,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            // Apple-style Device Channel Cards
            items(devices, key = { it.id }) { device ->
                AppleDeviceChannelCard(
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

        // Dynamic Island-inspired Master Push-to-Talk Dock
        val isTalking = activePttDevice != null
        val pttColor by animateColorAsState(
            targetValue = if (isTalking) p.red else p.blue,
            label = "applePttColor"
        )

        Surface(
            color = p.card,
            border = BorderStroke(0.5.dp, if (isTalking) p.red else p.separator),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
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
                            tint = if (isTalking) p.red else p.secondaryLabel,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isTalking) {
                                "Talking only to ${activePttDevice?.name}"
                            } else {
                                "Mic Muted • Target: ${selectedDevice?.name ?: "None"}"
                            },
                            color = if (isTalking) p.red else p.secondaryLabel,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp
                        )
                    }
                    if (settings.volumeDownAsPtt) {
                        Text("Vol- PTT", color = p.blue, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { micLevel.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = if (isTalking) p.red else p.green,
                    trackColor = p.pillBg
                )
                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(pttColor)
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
                        Icon(Icons.Default.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isTalking) {
                                "Transmitting to ${activePttDevice?.name}"
                            } else {
                                "Hold to Talk • ${selectedDevice?.name ?: "Select Device"}"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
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
private fun AppleDeviceChannelCard(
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
    val p = LocalApplePalette.current
    val borderColor = when {
        isPttTransmitting -> p.red
        isSelected -> p.blue
        else -> p.separator
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() },
        color = p.card,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(if (isSelected || isPttTransmitting) 1.5.dp else 0.5.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isPttTransmitting) p.red.copy(alpha = 0.14f) else p.pillBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = categoryIcon(device.category),
                            contentDescription = null,
                            tint = if (isPttTransmitting) p.red else if (isSelected) p.blue else p.label,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(device.name, color = p.label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            "${device.category.label} • ${if (device.isMuted) "Muted" else "Listening"}",
                            color = if (device.isMuted) p.tertiaryLabel else p.green,
                            fontSize = 12.sp
                        )
                    }
                }

                // Individual Per-Device Capsule Hold-to-Talk Button
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isPttTransmitting) p.red else p.blue.copy(alpha = 0.12f))
                        .pointerInput(device.id) {
                            detectTapGestures(
                                onPress = {
                                    onPttStart()
                                    tryAwaitRelease()
                                    onPttEnd()
                                }
                            )
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Mic,
                            contentDescription = "Hold to talk",
                            tint = if (isPttTransmitting) Color.White else p.blue,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isPttTransmitting) "Live" else "Hold",
                            color = if (isPttTransmitting) Color.White else p.blue,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleMute, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (device.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Mute",
                        tint = if (device.isMuted) p.red else p.secondaryLabel,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Slider(
                    value = if (device.isMuted) 0f else device.volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = p.blue,
                        activeTrackColor = if (device.isMuted) p.tertiaryLabel else p.blue,
                        inactiveTrackColor = p.pillBg
                    )
                )
                Text(
                    "${(device.volume * 100).toInt()}%",
                    color = p.secondaryLabel,
                    fontSize = 12.sp,
                    modifier = Modifier.width(36.dp)
                )
                if (onRemove != null) {
                    IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove", tint = p.tertiaryLabel, modifier = Modifier.size(17.dp))
                    }
                }
            }

            LinearProgressIndicator(
                progress = { device.audioLevel.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = if (device.isMuted) p.separator else p.green,
                trackColor = p.pillBg
            )
        }
    }
}

@Composable
private fun AddDeviceDialog(
    onDismiss: () -> Unit,
    onAdd: (String, DeviceCategory) -> Unit
) {
    val p = LocalApplePalette.current
    var name by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(DeviceCategory.PC_LAPTOP) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        title = { Text("Add Audio Channel", color = p.label, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Open the Hub URL in a browser on any PC, phone, tablet, or radio for live Wi-Fi audio, or add a local slot below.",
                    color = p.secondaryLabel,
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Device Name") },
                    placeholder = { Text("e.g., Studio Mac, Work Phone") },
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
                colors = ButtonDefaults.buttonColors(containerColor = p.blue)
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = p.secondaryLabel) } }
    )
}

private fun categoryIcon(category: DeviceCategory): ImageVector = when (category) {
    DeviceCategory.PC_LAPTOP -> Icons.Default.Computer
    DeviceCategory.PHONE_TABLET -> Icons.Default.PhoneAndroid
    DeviceCategory.AI_GLASSES -> Icons.Default.RemoveRedEye
    DeviceCategory.RADIO_BT -> Icons.Default.Radio
}
