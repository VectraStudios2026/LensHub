package com.lenshub.glasses.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lenshub.glasses.model.MediaType
import com.lenshub.glasses.ui.LensHubViewModel
import com.lenshub.glasses.ui.theme.LocalApplePalette

@Composable
fun GlassesHomeScreen(
    vm: LensHubViewModel,
    onNavigateToAi: () -> Unit,
    onNavigateToAlbum: () -> Unit
) {
    val p = LocalApplePalette.current
    val glasses by vm.glasses.collectAsState()
    val touchpad by vm.touchpadConfig.collectAsState()
    val album by vm.album.collectAsState()
    val translations by vm.translations.collectAsState()
    val roomMessages by vm.hubServer.roomMessages.collectAsState()
    val activeRoomId by vm.activeRoomId.collectAsState()

    var activeModal by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Apple Large Title
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        glasses.deviceName,
                        color = p.label,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp
                    )
                    Text(
                        "${glasses.batteryPercent}% Battery • ${glasses.storageUsedMb}/${glasses.storageTotalMb} MB",
                        color = p.secondaryLabel,
                        fontSize = 13.sp
                    )
                }
                Surface(
                    onClick = { activeModal = "ble" },
                    color = p.blue.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Filled.BluetoothSearching, contentDescription = null, tint = p.blue, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pair BLE", color = p.blue, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
            }
        }

        // Apple Control Center 2x2 Quick Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    AppleControlTile(
                        title = "Visual AI",
                        subtitle = "Smart recognition",
                        icon = Icons.Default.ImageSearch,
                        tint = p.indigo,
                        active = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            vm.triggerSmartImageRecognition()
                            onNavigateToAi()
                        }
                    )
                    AppleControlTile(
                        title = "Take Photo",
                        subtitle = "8MP POV capture",
                        icon = Icons.Default.CameraAlt,
                        tint = p.blue,
                        active = false,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.takePhoto() }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    AppleControlTile(
                        title = if (glasses.isRecordingVideo) "Stop Video" else "Record Video",
                        subtitle = if (glasses.isRecordingVideo) "${glasses.recordingSeconds}s live" else "1080p EIS",
                        icon = if (glasses.isRecordingVideo) Icons.Default.Stop else Icons.Default.Videocam,
                        tint = p.red,
                        active = glasses.isRecordingVideo,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.toggleVideoRecording() }
                    )
                    AppleControlTile(
                        title = if (glasses.isRecordingAudio) "Stop Audio" else "Voice Memo",
                        subtitle = if (glasses.isRecordingAudio) "${glasses.recordingSeconds}s WAV" else "Glasses Mic",
                        icon = if (glasses.isRecordingAudio) Icons.Default.Stop else Icons.Default.Mic,
                        tint = p.orange,
                        active = glasses.isRecordingAudio,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.toggleAudioRecording() }
                    )
                }
                // Wi-Fi Direct Sync & Album Bar
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { activeModal = "wifi" },
                        color = p.card,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(0.5.dp, p.separator),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Wifi, contentDescription = null, tint = p.green, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (glasses.wifiSyncActive) "Syncing..." else "Wi-Fi Sync", color = p.label, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        }
                    }
                    Surface(
                        onClick = onNavigateToAlbum,
                        color = p.card,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(0.5.dp, p.separator),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text("Open Album (${album.size})", color = p.blue, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Apple Inset Grouped List of All Functional Settings
        item {
            Text(
                "GLASSES FEATURES",
                color = p.secondaryLabel,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                letterSpacing = 0.5.sp,
                modifier = Modifier.padding(start = 6.dp)
            )
            Spacer(Modifier.height(8.dp))
            Surface(
                color = p.card,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(0.5.dp, p.separator),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    AppleGroupedRow(
                        icon = Icons.Default.RecordVoiceOver,
                        badgeColor = p.blue,
                        title = "Voice Assistant",
                        subtitle = "\"${glasses.wakePhrase}\" • ${if (glasses.wakeWordEnabled) "Active" else "Off"}",
                        onClick = { activeModal = "voice" }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 64.dp), thickness = 0.5.dp, color = p.separator)
                    AppleGroupedRow(
                        icon = Icons.Default.Translate,
                        badgeColor = p.green,
                        title = "AI Translation",
                        subtitle = "139+ languages two-way live speech",
                        onClick = { activeModal = "translation" }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 64.dp), thickness = 0.5.dp, color = p.separator)
                    AppleGroupedRow(
                        icon = Icons.Default.TouchApp,
                        badgeColor = p.indigo,
                        title = "Touchpad Gestures",
                        subtitle = "Long-press: ${touchpad.longPress}",
                        onClick = { activeModal = "touchpad" }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 64.dp), thickness = 0.5.dp, color = p.separator)
                    AppleGroupedRow(
                        icon = Icons.Default.AutoFixHigh,
                        badgeColor = p.orange,
                        title = "Comic Book Light",
                        subtitle = "Stylize glasses photos into comic art",
                        onClick = { activeModal = "comic" }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 64.dp), thickness = 0.5.dp, color = p.separator)
                    AppleGroupedRow(
                        icon = Icons.Default.Forum,
                        badgeColor = p.blue,
                        title = "Chat Room",
                        subtitle = "Room $activeRoomId • Group voice & chat",
                        onClick = { activeModal = "chatroom" }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 64.dp), thickness = 0.5.dp, color = p.separator)
                    AppleGroupedRow(
                        icon = Icons.Default.MovieFilter,
                        badgeColor = p.red,
                        title = "One-Tap Video",
                        subtitle = "Auto-generate highlight reels from Album",
                        onClick = { activeModal = "onetap" }
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 64.dp), thickness = 0.5.dp, color = p.separator)
                    AppleGroupedRow(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        badgeColor = p.secondaryLabel,
                        title = "Photo & Video Guide",
                        subtitle = "M08T button gestures & tips",
                        onClick = { activeModal = "guide" }
                    )
                }
            }
        }
    }

    when (activeModal) {
        "ble" -> BleScannerDialog(vm = vm, onDismiss = { activeModal = null })
        "voice" -> VoiceAssistantDialog(vm = vm, onDismiss = { activeModal = null })
        "translation" -> TranslationDialog(vm = vm, entries = translations, onDismiss = { activeModal = null })
        "touchpad" -> TouchpadDialog(vm = vm, onDismiss = { activeModal = null })
        "comic" -> ComicBookDialog(
            photos = album.filter { it.type == MediaType.PICTURE },
            onApply = { id ->
                vm.applyComicBookStyle(id)
                activeModal = null
            },
            onDismiss = { activeModal = null }
        )
        "chatroom" -> ChatRoomDialog(
            roomId = activeRoomId,
            messages = roomMessages,
            onSetRoom = { vm.setRoomId(it) },
            onSend = { vm.sendRoomChat(it) },
            onDismiss = { activeModal = null }
        )
        "onetap" -> OneTapVideoDialog(
            mediaCount = album.size,
            onCreate = { style ->
                vm.createOneTapVideo(album.take(3).map { it.id }, style)
                activeModal = null
            },
            onDismiss = { activeModal = null }
        )
        "wifi" -> WifiSyncDialog(
            vm = vm,
            onOpenLibrary = {
                activeModal = null
                onNavigateToAlbum()
            },
            onDismiss = { activeModal = null }
        )
        "guide" -> GuideDialog(onDismiss = { activeModal = null })
    }
}

@Composable
private fun AppleControlTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val p = LocalApplePalette.current
    Surface(
        onClick = onClick,
        color = if (active) tint else p.card,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(0.5.dp, if (active) tint else p.separator),
        modifier = modifier.height(92.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) Color.White.copy(alpha = 0.22f) else tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = if (active) Color.White else tint, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(title, color = if (active) Color.White else p.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(subtitle, color = if (active) Color.White.copy(alpha = 0.85f) else p.secondaryLabel, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun AppleGroupedRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val p = LocalApplePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(badgeColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = p.label, fontWeight = FontWeight.Medium, fontSize = 15.sp)
            Text(subtitle, color = p.secondaryLabel, fontSize = 12.sp)
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = p.tertiaryLabel, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun BleScannerDialog(vm: LensHubViewModel, onDismiss: () -> Unit) {
    val p = LocalApplePalette.current
    val scanning by vm.bleManager.isScanning.collectAsState()
    val results by vm.bleManager.scanResults.collectAsState()
    val logs by vm.bleManager.connectionLog.collectAsState()
    val services by vm.bleManager.discoveredServices.collectAsState()

    AlertDialog(
        onDismissRequest = {
            vm.bleManager.stopScan()
            onDismiss()
        },
        containerColor = p.card,
        title = { Text("M08T Bluetooth LE", color = p.label, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { vm.bleManager.autoConnectPairedGlasses() },
                        colors = ButtonDefaults.buttonColors(containerColor = p.green)
                    ) { Text("Auto-Link") }
                    Button(
                        onClick = { if (scanning) vm.bleManager.stopScan() else vm.bleManager.startScan() },
                        colors = ButtonDefaults.buttonColors(containerColor = p.blue)
                    ) { Text(if (scanning) "Stop" else "Scan") }
                    OutlinedButton(onClick = { vm.bleManager.disconnect() }) { Text("Off") }
                }
                if (results.isEmpty()) {
                    Text("Tap Scan to discover nearby M08T_F2B7 glasses.", color = p.secondaryLabel, fontSize = 13.sp)
                } else {
                    LazyColumn(modifier = Modifier.height(140.dp)) {
                        items(results) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.bleManager.connect(item.address) }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(item.name, color = p.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text(item.address, color = p.secondaryLabel, fontSize = 11.sp)
                                }
                                Text("${item.rssi} dBm", color = p.green, fontSize = 12.sp)
                            }
                        }
                    }
                }
                if (services.isNotEmpty()) {
                    Text("GATT Services (${services.size}):", color = p.blue, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(services.take(3).joinToString("\n"), color = p.secondaryLabel, fontSize = 10.sp)
                }
                Text(logs.firstOrNull() ?: "", color = p.tertiaryLabel, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.bleManager.stopScan()
                onDismiss()
            }) { Text("Done", color = p.blue) }
        }
    )
}

@Composable
private fun VoiceAssistantDialog(vm: LensHubViewModel, onDismiss: () -> Unit) {
    val p = LocalApplePalette.current
    val glasses by vm.glasses.collectAsState()
    var phrase by remember { mutableStateOf(glasses.wakePhrase) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        title = { Text("Voice Assistant", color = p.label, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Listen for Wake Word", color = p.label)
                    Switch(checked = glasses.wakeWordEnabled, onCheckedChange = { vm.toggleWakeWord(it) })
                }
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it },
                    label = { Text("Wake Phrase") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    vm.updateWakePhrase(phrase)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = p.blue)
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun TranslationDialog(
    vm: LensHubViewModel,
    entries: List<com.lenshub.glasses.model.TranslationEntry>,
    onDismiss: () -> Unit
) {
    val p = LocalApplePalette.current
    var inputText by remember { mutableStateOf("Hello, what's your name?") }
    var targetLang by remember { mutableStateOf("Spanish") }
    val langs = listOf("Spanish", "French", "Japanese", "German", "Chinese (Mandarin)", "Korean")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        title = { Text("AI Translation", color = p.label, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("Phrase (English)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    langs.take(3).forEach { lang ->
                        Surface(
                            onClick = { targetLang = lang },
                            color = if (targetLang == lang) p.blue else p.pillBg,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                lang,
                                color = if (targetLang == lang) Color.White else p.label,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    langs.drop(3).forEach { lang ->
                        Surface(
                            onClick = { targetLang = lang },
                            color = if (targetLang == lang) p.blue else p.pillBg,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                lang.take(8),
                                color = if (targetLang == lang) Color.White else p.label,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Button(
                    onClick = { vm.translateSpeech(inputText, "English", targetLang, speakOut = true) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = p.blue)
                ) { Text("Translate & Speak") }

                entries.take(2).forEach { e ->
                    Surface(color = p.pillBg, shape = RoundedCornerShape(12.dp)) {
                        Column(modifier = Modifier.padding(10.dp).fillMaxWidth()) {
                            Text("${e.sourceLang} -> ${e.targetLang}", color = p.blue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(e.sourceText, color = p.secondaryLabel, fontSize = 12.sp)
                            Text(e.translatedText, color = p.label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = p.blue) } }
    )
}

@Composable
private fun TouchpadDialog(vm: LensHubViewModel, onDismiss: () -> Unit) {
    val p = LocalApplePalette.current
    val cfg by vm.touchpadConfig.collectAsState()
    var longPress by remember { mutableStateOf(cfg.longPress) }
    val options = listOf("Push-to-Talk (Selected Device)", "Wake Voice Assistant", "Toggle Video Recording", "Mute All Devices")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        title = { Text("Touchpad Gestures", color = p.label, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Single Tap: ${cfg.singleTap}", color = p.secondaryLabel, fontSize = 12.sp)
                Text("Double Tap: ${cfg.doubleTap}", color = p.secondaryLabel, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Text("Long-Press Action", color = p.label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                options.forEach { opt ->
                    Surface(
                        onClick = { longPress = opt },
                        color = if (longPress == opt) p.blue.copy(alpha = 0.14f) else p.pillBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            opt,
                            color = if (longPress == opt) p.blue else p.label,
                            fontWeight = if (longPress == opt) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    vm.updateTouchpadConfig(cfg.copy(longPress = longPress))
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = p.blue)
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ComicBookDialog(
    photos: List<com.lenshub.glasses.model.MediaItem>,
    onApply: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalApplePalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        title = { Text("Comic Book Light", color = p.label, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Choose a photo to stylize with real on-device ink outlines & comic colors:", color = p.secondaryLabel, fontSize = 13.sp)
                photos.take(4).forEach { item ->
                    Surface(
                        onClick = { onApply(item.id) },
                        color = p.pillBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(item.title, color = p.label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = p.orange, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = p.blue) } }
    )
}

@Composable
private fun ChatRoomDialog(
    roomId: String,
    messages: List<String>,
    onSetRoom: (String) -> Unit,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalApplePalette.current
    var editRoom by remember { mutableStateOf(roomId) }
    var msg by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        title = { Text("Chat Room", color = p.label, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = editRoom,
                        onValueChange = { editRoom = it },
                        label = { Text("Room ID") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onSetRoom(editRoom) },
                        colors = ButtonDefaults.buttonColors(containerColor = p.blue)
                    ) { Text("Join") }
                }
                Surface(color = p.pillBg, shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(10.dp).fillMaxWidth()) {
                        if (messages.isEmpty()) {
                            Text("Devices in Room $roomId can voice-bridge & chat here.", color = p.secondaryLabel, fontSize = 12.sp)
                        } else {
                            messages.takeLast(5).forEach { Text(it, color = p.label, fontSize = 12.sp) }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = msg,
                        onValueChange = { msg = it },
                        placeholder = { Text("Message room...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onSend(msg)
                            msg = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = p.blue)
                    ) { Text("Send") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = p.blue) } }
    )
}

@Composable
private fun OneTapVideoDialog(
    mediaCount: Int,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalApplePalette.current
    val styles = listOf("Travel Vlog", "Action POV", "Cinematic Night", "Comic Highlights")
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        title = { Text("One-Tap Video", color = p.label, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Compile $mediaCount items from your Album into a highlight reel:", color = p.secondaryLabel, fontSize = 13.sp)
                styles.forEach { style ->
                    Surface(
                        onClick = { onCreate(style) },
                        color = p.pillBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(style, color = p.blue, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = p.blue) } }
    )
}

@Composable
private fun GuideDialog(onDismiss: () -> Unit) {
    val p = LocalApplePalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        title = { Text("M08T Quick Guide", color = p.label, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("• Single Press Shutter: Capture 8MP photo", color = p.label, fontSize = 13.sp)
                Text("• Hold 2s: Start / Stop 1080p EIS video", color = p.label, fontSize = 13.sp)
                Text("• Say \"Hey Lens\": Wake Voice Assistant", color = p.label, fontSize = 13.sp)
                Text("• Home Screen Widget: Add the LensHub widget from your phone's widget picker (or Settings -> Add Widget) for instant preview & capture.", color = p.blue, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = p.blue) } }
    )
}

@Composable
private fun WifiSyncDialog(
    vm: LensHubViewModel,
    onOpenLibrary: () -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalApplePalette.current
    val context = LocalContext.current
    val glasses by vm.glasses.collectAsState()
    val discoveredIp by vm.bleManager.discoveredWifiIp.collectAsState()
    var customIp by remember(discoveredIp) { mutableStateOf(discoveredIp ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.card,
        title = { Text("Sync Wi-Fi to M08T Glasses", color = p.label, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Pull 8MP photos & 1080p videos straight from your glasses over Wi-Fi to view and play in LensHub:",
                    color = p.secondaryLabel,
                    fontSize = 13.sp
                )
                Button(
                    onClick = {
                        val cfg = vm.settings.value.bleProtocol
                        vm.bleManager.sendHexCommand(cfg, cfg.wifiSyncHex, "Wake M08T Wi-Fi")
                        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            Intent(Settings.Panel.ACTION_WIFI)
                        } else {
                            Intent(Settings.ACTION_WIFI_SETTINGS)
                        }
                        try {
                            context.startActivity(intent)
                        } catch (_: Exception) {
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = p.blue)
                ) {
                    Text("1. Open Phone Wi-Fi & Join M08T Hotspot")
                }

                OutlinedTextField(
                    value = customIp,
                    onValueChange = { customIp = it },
                    label = { Text("Glasses IP (blank = auto-detect)") },
                    placeholder = { Text("192.168.49.1 or 192.168.1.1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = { vm.triggerWifiDirectSync(customIp.ifBlank { null }) },
                    enabled = !glasses.wifiSyncActive,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = p.green)
                ) {
                    Text(if (glasses.wifiSyncActive) "Downloading from Glasses..." else "2. Download Videos & Photos Now")
                }

                Text(
                    "Tip: LensHub automatically scans 192.168.49.1, 192.168.1.1, 192.168.43.1, and your phone's M08T/Prism folders.",
                    color = p.tertiaryLabel,
                    fontSize = 11.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenLibrary) { Text("Open Library", color = p.blue, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = p.secondaryLabel) }
        }
    )
}
