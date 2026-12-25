package com.lenshub.glasses.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.HelpOutline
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
fun GlassesHomeScreen(
    vm: LensHubViewModel,
    onNavigateToAi: () -> Unit,
    onNavigateToAlbum: () -> Unit
) {
    val glasses by vm.glasses.collectAsState()
    val touchpad by vm.touchpadConfig.collectAsState()
    val album by vm.album.collectAsState()
    val translations by vm.translations.collectAsState()
    val roomMessages by vm.hubServer.roomMessages.collectAsState()
    val activeRoomId by vm.activeRoomId.collectAsState()

    var activeModal by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // M08T Device Header + BLE Scanner trigger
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
                        Column {
                            Text(glasses.deviceName, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                            Text(
                                "${if (glasses.isDemoMode) "Demo Mode" else "BLE Connected"} • Battery ${glasses.batteryPercent}% • ${glasses.storageUsedMb}/${glasses.storageTotalMb} MB",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        OutlinedButton(
                            onClick = { activeModal = "ble" },
                            border = BorderStroke(1.dp, InfoBlue)
                        ) {
                            Icon(Icons.Default.BluetoothSearching, contentDescription = null, tint = InfoBlue, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("BLE Scan", color = InfoBlue, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { vm.triggerWifiDirectSync() },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Icon(Icons.Default.Wifi, contentDescription = null, tint = LiveGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (glasses.wifiSyncActive) "Syncing..." else "Wi-Fi Direct Sync", color = TextPrimary, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onNavigateToAlbum,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Text("Album (${album.size})", color = TextPrimary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Quick Features (matching & upgrading original app layout)
        item {
            Text("Quick Features", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Tall Smart Image Recognition card
                QuickTile(
                    title = "Smart image\nrecognition",
                    icon = Icons.Default.ImageSearch,
                    bg = AccentOrange,
                    modifier = Modifier
                        .weight(1f)
                        .height(126.dp),
                    onClick = {
                        vm.triggerSmartImageRecognition()
                        onNavigateToAi()
                    }
                )
                Column(
                    modifier = Modifier.weight(1.7f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickTile(
                            title = "Take photo",
                            icon = Icons.Default.CameraAlt,
                            bg = SurfaceElevated,
                            borderColor = AccentOrange.copy(alpha = 0.5f),
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp),
                            onClick = { vm.takePhoto() }
                        )
                        QuickTile(
                            title = if (glasses.isRecordingVideo) "Stop (${glasses.recordingSeconds}s)" else "Record video",
                            icon = if (glasses.isRecordingVideo) Icons.Default.Stop else Icons.Default.Videocam,
                            bg = if (glasses.isRecordingVideo) PttRed else SurfaceElevated,
                            borderColor = if (glasses.isRecordingVideo) PttRed else AccentOrange.copy(alpha = 0.5f),
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp),
                            onClick = { vm.toggleVideoRecording() }
                        )
                    }
                    QuickTile(
                        title = if (glasses.isRecordingAudio) "Stop Glasses Mic Recording (${glasses.recordingSeconds}s)" else "Recording (Glasses Mic -> WAV)",
                        icon = if (glasses.isRecordingAudio) Icons.Default.Stop else Icons.Default.Mic,
                        bg = if (glasses.isRecordingAudio) PttRed else AccentOrange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp),
                        onClick = { vm.toggleAudioRecording() }
                    )
                }
            }
        }

        // Functional Settings (all 7 features from user's screenshots)
        item {
            Spacer(Modifier.height(4.dp))
            Text("Functional Settings & Tools", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }

        item {
            FeatureRow(
                icon = Icons.Default.RecordVoiceOver,
                title = "Voice Assistant",
                subtitle = "\"${glasses.wakePhrase}\" • ${if (glasses.wakeWordEnabled) "Wake word ON" else "Paused"}",
                onClick = { activeModal = "voice" }
            )
        }
        item {
            FeatureRow(
                icon = Icons.Default.Translate,
                title = "AI Translation",
                subtitle = "139+ languages instant two-way speech translation",
                onClick = { activeModal = "translation" }
            )
        }
        item {
            FeatureRow(
                icon = Icons.Default.TouchApp,
                title = "Touchpad Gestures",
                subtitle = "Long-press: ${touchpad.longPress}",
                onClick = { activeModal = "touchpad" }
            )
        }
        item {
            FeatureRow(
                icon = Icons.Default.AutoFixHigh,
                title = "Comic Book Light",
                subtitle = "Transform real-life glasses photos into comic book style",
                onClick = { activeModal = "comic" }
            )
        }
        item {
            FeatureRow(
                icon = Icons.Default.Forum,
                title = "Chat Room",
                subtitle = "Room $activeRoomId • Group voice & text across connected devices",
                onClick = { activeModal = "chatroom" }
            )
        }
        item {
            FeatureRow(
                icon = Icons.Default.MovieFilter,
                title = "One-Tap Video",
                subtitle = "Combine Album clips into an instant highlight reel",
                onClick = { activeModal = "onetap" }
            )
        }
        item {
            FeatureRow(
                icon = Icons.Default.HelpOutline,
                title = "Learn to Take Photos & Record Videos",
                subtitle = "M08T button controls, LED status, and Wi-Fi Direct guide",
                onClick = { activeModal = "guide" }
            )
        }
    }

    // Feature Modals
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
        "guide" -> GuideDialog(onDismiss = { activeModal = null })
    }
}

@Composable
private fun QuickTile(
    title: String,
    icon: ImageVector,
    bg: Color,
    borderColor: Color = Color.Transparent,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable { onClick() },
        color = bg,
        border = if (borderColor != Color.Transparent) BorderStroke(1.dp, borderColor) else null,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(4.dp))
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 14.sp)
        }
    }
}

@Composable
private fun FeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AccentOrangeSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = AccentOrange, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(subtitle, color = TextSecondary, fontSize = 12.sp)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextSecondary)
        }
    }
}

@Composable
private fun BleScannerDialog(vm: LensHubViewModel, onDismiss: () -> Unit) {
    val scanning by vm.bleManager.isScanning.collectAsState()
    val results by vm.bleManager.scanResults.collectAsState()
    val logs by vm.bleManager.connectionLog.collectAsState()
    val services by vm.bleManager.discoveredServices.collectAsState()

    AlertDialog(
        onDismissRequest = {
            vm.bleManager.stopScan()
            onDismiss()
        },
        containerColor = SurfaceDark,
        title = { Text("M08T BLE Scanner & GATT", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { if (scanning) vm.bleManager.stopScan() else vm.bleManager.startScan() },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                    ) {
                        Text(if (scanning) "Stop Scan" else "Scan BLE")
                    }
                    OutlinedButton(onClick = { vm.bleManager.disconnect() }) {
                        Text("Disconnect")
                    }
                }
                if (results.isEmpty()) {
                    Text("Tap Scan BLE to find nearby M08T_F2B7 / AI Glasses.", color = TextSecondary, fontSize = 12.sp)
                } else {
                    LazyColumn(modifier = Modifier.height(140.dp)) {
                        items(results) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.bleManager.connect(item.address) }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(item.name, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(item.address, color = TextSecondary, fontSize = 11.sp)
                                }
                                Text("${item.rssi} dBm", color = LiveGreen, fontSize = 12.sp)
                            }
                        }
                    }
                }
                if (services.isNotEmpty()) {
                    Text("Discovered GATT Services (${services.size}):", color = InfoBlue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(services.take(3).joinToString("\n"), color = TextSecondary, fontSize = 10.sp)
                }
                Text("Log: ${logs.firstOrNull() ?: ""}", color = TextSecondary, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.bleManager.stopScan()
                onDismiss()
            }) { Text("Done") }
        }
    )
}

@Composable
private fun VoiceAssistantDialog(vm: LensHubViewModel, onDismiss: () -> Unit) {
    val glasses by vm.glasses.collectAsState()
    var phrase by remember { mutableStateOf(glasses.wakePhrase) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Voice Assistant (\"Hey Lens\")", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Hands-Free Wake Word", color = TextPrimary)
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
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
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
    var inputText by remember { mutableStateOf("Hello, what's your name?") }
    var targetLang by remember { mutableStateOf("Spanish") }
    val langs = listOf("Spanish", "French", "Japanese", "German", "Chinese (Mandarin)", "Korean")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("AI Real-Time Translation", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("Speak or type phrase (English)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    langs.take(3).forEach { lang ->
                        OutlinedButton(
                            onClick = { targetLang = lang },
                            border = BorderStroke(1.dp, if (targetLang == lang) AccentOrange else BorderSubtle),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) { Text(lang, fontSize = 11.sp, color = if (targetLang == lang) AccentOrange else TextSecondary) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    langs.drop(3).forEach { lang ->
                        OutlinedButton(
                            onClick = { targetLang = lang },
                            border = BorderStroke(1.dp, if (targetLang == lang) AccentOrange else BorderSubtle),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) { Text(lang.take(8), fontSize = 11.sp, color = if (targetLang == lang) AccentOrange else TextSecondary) }
                    }
                }
                Button(
                    onClick = { vm.translateSpeech(inputText, "English", targetLang, speakOut = true) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                ) { Text("Translate & Speak to Glasses") }

                entries.take(2).forEach { e ->
                    Surface(color = SurfaceElevated, shape = RoundedCornerShape(10.dp)) {
                        Column(modifier = Modifier.padding(10.dp).fillMaxWidth()) {
                            Text("${e.sourceLang} -> ${e.targetLang}", color = AccentOrange, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(e.sourceText, color = TextSecondary, fontSize = 12.sp)
                            Text(e.translatedText, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun TouchpadDialog(vm: LensHubViewModel, onDismiss: () -> Unit) {
    val cfg by vm.touchpadConfig.collectAsState()
    var longPress by remember { mutableStateOf(cfg.longPress) }
    val options = listOf("Push-to-Talk (Selected Device)", "Wake Voice Assistant", "Toggle Video Recording", "Mute All Devices")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Touchpad Gestures", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Single Tap: ${cfg.singleTap}", color = TextSecondary, fontSize = 12.sp)
                Text("Double Tap: ${cfg.doubleTap}", color = TextSecondary, fontSize = 12.sp)
                Text("Swipe Forward/Back: Volume Up / Down", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Text("Long-Press Action:", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                options.forEach { opt ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { longPress = opt },
                        color = if (longPress == opt) AccentOrangeSoft else SurfaceElevated,
                        border = BorderStroke(1.dp, if (longPress == opt) AccentOrange else BorderSubtle),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(opt, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.padding(10.dp))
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
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Comic Book Light Studio", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Select a glasses photo to stylize with posterized colors & ink outlines:", color = TextSecondary, fontSize = 12.sp)
                photos.take(4).forEach { p ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onApply(p.id) },
                        color = SurfaceElevated,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(p.title, color = TextPrimary, fontSize = 13.sp)
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = AccentOrange, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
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
    var editRoom by remember { mutableStateOf(roomId) }
    var msg by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("Group Chat Room", color = TextPrimary) },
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
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                    ) { Text("Join") }
                }
                Surface(color = SurfaceElevated, shape = RoundedCornerShape(10.dp)) {
                    Column(modifier = Modifier.padding(10.dp).fillMaxWidth()) {
                        if (messages.isEmpty()) {
                            Text("Connected devices in Room $roomId can voice-bridge & chat here.", color = TextSecondary, fontSize = 12.sp)
                        } else {
                            messages.takeLast(5).forEach {
                                Text(it, color = TextPrimary, fontSize = 12.sp)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = msg,
                        onValueChange = { msg = it },
                        placeholder = { Text("Broadcast to room...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        onSend(msg)
                        msg = ""
                    }) { Text("Send") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun OneTapVideoDialog(
    mediaCount: Int,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val styles = listOf("Travel Vlog", "Action POV", "Cinematic Night", "Comic Highlights")
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("One-Tap Video Creator", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Auto-compile $mediaCount items from your Album with transitions & pacing:", color = TextSecondary, fontSize = 12.sp)
                styles.forEach { style ->
                    OutlinedButton(
                        onClick = { onCreate(style) },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.6f))
                    ) {
                        Text("Create \"$style\" Reel", color = TextPrimary)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun GuideDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("M08T Quick Operations Guide", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("• Single Press Shutter Button: Take 8MP photo", color = TextPrimary, fontSize = 13.sp)
                Text("• Press & Hold 2s: Start / Stop 1080p EIS video", color = TextPrimary, fontSize = 13.sp)
                Text("• Say \"Hey Lens\": Wake AI Voice Assistant or Translator", color = TextPrimary, fontSize = 13.sp)
                Text("• Multi-Device PTT: Keep glasses paired to this phone, open the Hub URL on your PC/tablet/other phones, listen to all simultaneously, and hold PTT on any device card (or Volume Down) to talk ONLY to that device.", color = LiveGreen, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got It") } }
    )
}
