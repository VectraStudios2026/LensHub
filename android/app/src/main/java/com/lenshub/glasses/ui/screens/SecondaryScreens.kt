package com.lenshub.glasses.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lenshub.glasses.model.AiProvider
import com.lenshub.glasses.model.MediaType
import com.lenshub.glasses.ui.LensHubViewModel
import com.lenshub.glasses.ui.theme.AccentOrange
import com.lenshub.glasses.ui.theme.AccentOrangeSoft
import com.lenshub.glasses.ui.theme.BorderSubtle
import com.lenshub.glasses.ui.theme.InfoBlue
import com.lenshub.glasses.ui.theme.LiveGreen
import com.lenshub.glasses.ui.theme.SurfaceDark
import com.lenshub.glasses.ui.theme.SurfaceElevated
import com.lenshub.glasses.ui.theme.TextPrimary
import com.lenshub.glasses.ui.theme.TextSecondary

@Composable
fun AiAssistantScreen(vm: LensHubViewModel) {
    val messages by vm.chatMessages.collectAsState()
    val thinking by vm.isAiThinking.collectAsState()
    val settings by vm.settings.collectAsState()
    var input by remember { mutableStateOf("") }
    var speakReplies by remember { mutableStateOf(true) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header with active model badge
        Surface(color = SurfaceDark, border = BorderStroke(1.dp, BorderSubtle)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("AI Assistant", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(
                        "${settings.aiProvider.label} • ${if (settings.apiKey.isBlank()) "Offline Demo Fallback" else settings.modelName}",
                        color = if (settings.apiKey.isBlank()) AccentOrange else LiveGreen,
                        fontSize = 12.sp
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Speak", color = TextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.width(6.dp))
                    Switch(checked = speakReplies, onCheckedChange = { speakReplies = it })
                }
            }
        }

        // Quick prompt chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "What am I looking at?",
                "Translate: Where is the exit?",
                "Summarize my last recording",
                "Check M08T battery"
            ).forEach { quick ->
                Surface(
                    modifier = Modifier.clickable { vm.sendAiPrompt(quick, speakReply = speakReplies) },
                    color = SurfaceElevated,
                    border = BorderStroke(1.dp, BorderSubtle),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(quick, color = TextPrimary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                }
            }
        }

        // Chat transcript
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        color = if (msg.isUser) AccentOrange else SurfaceDark,
                        border = if (msg.isUser) null else BorderStroke(1.dp, BorderSubtle),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(0.86f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            if (msg.attachmentLabel != null) {
                                Text(
                                    "[${msg.attachmentLabel}]",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                            Text(msg.text, color = if (msg.isUser) Color.White else TextPrimary, fontSize = 14.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                msg.timestamp,
                                color = if (msg.isUser) Color.White.copy(alpha = 0.7f) else TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
            if (thinking) {
                item {
                    Text("Thinking...", color = AccentOrange, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Input bar
        Surface(color = SurfaceDark, border = BorderStroke(1.dp, BorderSubtle)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Ask Hey Lens anything...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        vm.sendAiPrompt(input, speakReply = speakReplies)
                        input = ""
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentOrange)
                ) {
                    Icon(Icons.Default.Send, contentDescription = "Send", tint = Color.White)
                }
            }
        }
    }
}

@Composable
fun AlbumScreen(vm: LensHubViewModel) {
    val items by vm.album.collectAsState()
    val glasses by vm.glasses.collectAsState()
    var filter by remember { mutableStateOf("All") }
    val filters = listOf("All", "Picture", "Video", "Recording", "Collect")

    val filtered = items.filter { item ->
        when (filter) {
            "Picture" -> item.type == MediaType.PICTURE
            "Video" -> item.type == MediaType.VIDEO
            "Recording" -> item.type == MediaType.RECORDING
            "Collect" -> item.isCollected
            else -> true
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Photo Album", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            OutlinedButton(
                onClick = { vm.triggerWifiDirectSync() },
                border = BorderStroke(1.dp, LiveGreen)
            ) {
                Icon(Icons.Default.Wifi, contentDescription = null, tint = LiveGreen, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (glasses.wifiSyncActive) "Syncing..." else "Sync M08T", color = LiveGreen, fontSize = 12.sp)
            }
        }

        // Filter pills matching original app (All, Picture, Video, Recording, Collect)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filters.forEach { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    label = { Text(f) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No items in $filter yet", color = TextSecondary)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { media ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                        border = BorderStroke(1.dp, BorderSubtle),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (media.comicStyled) AccentOrangeSoft else SurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (media.type) {
                                        MediaType.PICTURE -> Icons.Default.Image
                                        MediaType.VIDEO -> Icons.Default.Videocam
                                        MediaType.RECORDING -> Icons.Default.GraphicEq
                                    },
                                    contentDescription = null,
                                    tint = if (media.comicStyled) AccentOrange else InfoBlue
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(media.title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    buildString {
                                        append(media.type.label)
                                        if (media.durationLabel != null) append(" • ${media.durationLabel}")
                                        append(" • ${media.timestampLabel}")
                                    },
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                                if (media.aiCaption != null) {
                                    Text(media.aiCaption, color = LiveGreen, fontSize = 11.sp)
                                }
                            }
                            if (media.type == MediaType.PICTURE && !media.comicStyled) {
                                IconButton(onClick = { vm.applyComicBookStyle(media.id) }) {
                                    Icon(Icons.Default.AutoFixHigh, contentDescription = "Comic Book Light", tint = AccentOrange)
                                }
                            }
                            IconButton(onClick = { vm.toggleCollectMedia(media.id) }) {
                                Icon(
                                    if (media.isCollected) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Collect",
                                    tint = if (media.isCollected) AccentOrange else TextSecondary
                                )
                            }
                            IconButton(onClick = { vm.deleteMedia(media.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: LensHubViewModel) {
    val current by vm.settings.collectAsState()
    var provider by remember(current) { mutableStateOf(current.aiProvider) }
    var apiKey by remember(current) { mutableStateOf(current.apiKey) }
    var modelName by remember(current) { mutableStateOf(current.modelName) }
    var hubPort by remember(current) { mutableStateOf(current.hubPort.toString()) }
    var btSco by remember(current) { mutableStateOf(current.bluetoothScoRouting) }
    var pttHaptic by remember(current) { mutableStateOf(current.pttHapticFeedback) }
    var volDownPtt by remember(current) { mutableStateOf(current.volumeDownAsPtt) }
    var svcUuid by remember(current) { mutableStateOf(current.bleProtocol.commandServiceUuid) }
    var charUuid by remember(current) { mutableStateOf(current.bleProtocol.commandCharUuid) }
    var photoHex by remember(current) { mutableStateOf(current.bleProtocol.takePhotoHex) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Me & System Settings", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }

        // AI Provider Card (BYO API Key)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = AccentOrange)
                        Spacer(Modifier.width(8.dp))
                        Text("AI Provider (Bring Your Own Key)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AiProvider.entries.forEach { p ->
                            FilterChip(
                                selected = provider == p,
                                onClick = {
                                    provider = p
                                    modelName = p.defaultModel
                                },
                                label = { Text(p.label.split(" ").last(), fontSize = 12.sp) }
                            )
                        }
                    }
                    if (provider != AiProvider.OFFLINE) {
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("${provider.label} API Key") },
                            placeholder = { Text("Leave blank for offline demo fallback") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = modelName,
                            onValueChange = { modelName = it },
                            label = { Text("Model Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Multi-Device Audio & PTT Settings
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Multi-Device Audio & PTT", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    SettingToggle("Route Glasses Bluetooth Mic (SCO)", btSco) { btSco = it }
                    SettingToggle("Haptic Feedback on Push-to-Talk", pttHaptic) { pttHaptic = it }
                    SettingToggle("Hold Volume-Down Key for PTT", volDownPtt) { volDownPtt = it }
                    OutlinedTextField(
                        value = hubPort,
                        onValueChange = { hubPort = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Local Hub Server Port") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // BLE Protocol Mapper for M08T
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("M08T BLE Protocol Mapper (Advanced)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Inspect your glasses' GATT services in BLE Scan and customize UUIDs / hex frames here if your firmware revision differs.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = svcUuid,
                        onValueChange = { svcUuid = it },
                        label = { Text("Command Service UUID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = charUuid,
                        onValueChange = { charUuid = it },
                        label = { Text("Write Characteristic UUID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = photoHex,
                        onValueChange = { photoHex = it },
                        label = { Text("Take Photo Hex Command") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            Button(
                onClick = {
                    vm.updateSettings(
                        current.copy(
                            aiProvider = provider,
                            apiKey = apiKey,
                            modelName = modelName,
                            hubPort = hubPort.toIntOrNull()?.coerceIn(1024, 65535) ?: 8765,
                            bluetoothScoRouting = btSco,
                            pttHapticFeedback = pttHaptic,
                            volumeDownAsPtt = volDownPtt,
                            bleProtocol = current.bleProtocol.copy(
                                commandServiceUuid = svcUuid,
                                commandCharUuid = charUuid,
                                takePhotoHex = photoHex
                            )
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
            ) {
                Text("Save Settings", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SettingToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
