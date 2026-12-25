package com.lenshub.glasses.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lenshub.glasses.model.AiProvider
import com.lenshub.glasses.model.MediaItem
import com.lenshub.glasses.model.MediaType
import com.lenshub.glasses.ui.LensHubViewModel
import com.lenshub.glasses.ui.theme.LocalApplePalette
import com.lenshub.glasses.widget.LensHubWidgetProvider
import java.io.File
import java.util.Locale

@Composable
fun AiAssistantScreen(vm: LensHubViewModel) {
    val p = LocalApplePalette.current
    val messages by vm.chatMessages.collectAsState()
    val thinking by vm.isAiThinking.collectAsState()
    val settings by vm.settings.collectAsState()
    var input by remember { mutableStateOf("") }
    var speakReplies by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas)
    ) {
        // Apple-style Header
        Surface(color = p.card, border = BorderStroke(0.5.dp, p.separator)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Intelligence", color = p.label, fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = (-0.5).sp)
                    Text(
                        "${settings.aiProvider.label} • ${if (settings.apiKey.isBlank()) "Demo Fallback" else settings.modelName}",
                        color = if (settings.apiKey.isBlank()) p.orange else p.green,
                        fontSize = 12.sp
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Speak", color = p.secondaryLabel, fontSize = 12.sp)
                    Spacer(Modifier.width(6.dp))
                    Switch(checked = speakReplies, onCheckedChange = { speakReplies = it })
                }
            }
        }

        // Quick prompt pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "What am I looking at?",
                "Translate: Where is the exit?",
                "Summarize my last recording",
                "Check M08T battery"
            ).forEach { quick ->
                Surface(
                    onClick = { vm.sendAiPrompt(quick, speakReply = speakReplies) },
                    color = p.card,
                    border = BorderStroke(0.5.dp, p.separator),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(quick, color = p.label, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
        }

        // iMessage-style Chat Transcript
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        color = if (msg.isUser) p.blue else p.card,
                        border = if (msg.isUser) null else BorderStroke(0.5.dp, p.separator),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth(0.84f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            if (msg.attachmentLabel != null) {
                                Text(
                                    msg.attachmentLabel,
                                    color = if (msg.isUser) Color.White.copy(alpha = 0.85f) else p.blue,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                            Text(msg.text, color = if (msg.isUser) Color.White else p.label, fontSize = 15.sp, lineHeight = 20.sp)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                msg.timestamp,
                                color = if (msg.isUser) Color.White.copy(alpha = 0.72f) else p.tertiaryLabel,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
            if (thinking) {
                item {
                    Text("Thinking...", color = p.blue, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // iMessage Input Bar
        Surface(color = p.card, border = BorderStroke(0.5.dp, p.separator)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Ask Hey Lens...") },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        vm.sendAiPrompt(input, speakReply = speakReplies)
                        input = ""
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(p.blue)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
fun AlbumScreen(vm: LensHubViewModel) {
    val p = LocalApplePalette.current
    val items by vm.album.collectAsState()
    val glasses by vm.glasses.collectAsState()
    val playback by vm.mediaPlayer.playback.collectAsState()

    var filter by remember { mutableStateOf("All") }
    var viewingItem by remember { mutableStateOf<MediaItem?>(null) }
    val filters = listOf("All", "Photos", "Videos", "Audio", "Favorites")

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importLocalFile(uri)
        }
    }

    val filtered = items.filter { item ->
        when (filter) {
            "Photos" -> item.type == MediaType.PICTURE
            "Videos" -> item.type == MediaType.VIDEO
            "Audio" -> item.type == MediaType.RECORDING
            "Favorites" -> item.isCollected
            else -> true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas)
    ) {
        // Header + Import + Sync
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Library", color = p.label, fontWeight = FontWeight.Bold, fontSize = 30.sp, letterSpacing = (-0.6).sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = { importLauncher.launch(arrayOf("image/*", "video/*", "audio/*")) },
                    color = p.card,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(0.5.dp, p.separator)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = p.blue, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Import", color = p.blue, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
                Surface(
                    onClick = { vm.triggerWifiDirectSync() },
                    color = p.card,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(0.5.dp, p.separator)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Wifi, contentDescription = null, tint = p.green, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (glasses.wifiSyncActive) "Syncing" else "Sync", color = p.label, fontWeight = FontWeight.Medium, fontSize = 12.sp)
                    }
                }
            }
        }

        // Apple Segmented Filter Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filters.forEach { f ->
                val selected = filter == f
                Surface(
                    onClick = { filter = f },
                    color = if (selected) p.label else p.pillBg,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        f,
                        color = if (selected) p.card else p.label,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No items in $filter yet. Tap Import or capture with your glasses.", color = p.secondaryLabel, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered, key = { it.id }) { media ->
                    val isThisAudioActive = playback.activeItemId == media.id
                    val thumbBmp = remember(media.filePath) {
                        if (media.type != MediaType.RECORDING && !media.filePath.isNullOrBlank() && File(media.filePath).exists()) {
                            try {
                                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                                BitmapFactory.decodeFile(media.filePath, opts)
                            } catch (_: Exception) {
                                null
                            }
                        } else null
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (media.type == MediaType.RECORDING) {
                                    vm.mediaPlayer.togglePlayAudio(media.id, media.filePath)
                                } else {
                                    viewingItem = media
                                }
                            },
                        color = p.card,
                        border = BorderStroke(if (isThisAudioActive) 1.5.dp else 0.5.dp, if (isThisAudioActive) p.blue else p.separator),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Real Thumbnail or Audio Play Circle
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (media.type == MediaType.RECORDING) p.blue.copy(alpha = 0.14f) else p.pillBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (thumbBmp != null) {
                                        Image(
                                            bitmap = thumbBmp.asImageBitmap(),
                                            contentDescription = media.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (media.type == MediaType.VIDEO) {
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.55f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = "Play video", tint = Color.White, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    } else {
                                        Icon(
                                            imageVector = when (media.type) {
                                                MediaType.PICTURE -> Icons.Default.Image
                                                MediaType.VIDEO -> Icons.Default.Videocam
                                                MediaType.RECORDING -> if (isThisAudioActive && playback.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow
                                            },
                                            contentDescription = null,
                                            tint = p.blue,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }

                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(media.title, color = p.label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    Text(
                                        buildString {
                                            append(media.type.label)
                                            if (media.durationLabel != null) append(" • ${media.durationLabel}")
                                            append(" • ${media.timestampLabel}")
                                        },
                                        color = p.secondaryLabel,
                                        fontSize = 12.sp
                                    )
                                    if (media.aiCaption != null) {
                                        Text(media.aiCaption, color = p.blue, fontSize = 11.sp)
                                    }
                                }

                                if (media.type == MediaType.PICTURE && !media.comicStyled) {
                                    IconButton(onClick = { vm.applyComicBookStyle(media.id) }) {
                                        Icon(Icons.Default.AutoFixHigh, contentDescription = "Comic Light", tint = p.orange, modifier = Modifier.size(20.dp))
                                    }
                                }
                                IconButton(onClick = { vm.toggleCollectMedia(media.id) }) {
                                    Icon(
                                        if (media.isCollected) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = "Favorite",
                                        tint = if (media.isCollected) p.orange else p.tertiaryLabel,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(onClick = { vm.deleteMedia(media.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = p.tertiaryLabel, modifier = Modifier.size(20.dp))
                                }
                            }

                            // Inline Apple Voice Memos Audio Player Scrubber when listening to an Audio Recording
                            if (media.type == MediaType.RECORDING && isThisAudioActive) {
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(thickness = 0.5.dp, color = p.separator)
                                Spacer(Modifier.height(8.dp))
                                if (playback.error != null) {
                                    Text(playback.error ?: "", color = p.red, fontSize = 12.sp)
                                } else {
                                    val dur = playback.durationMs.coerceAtLeast(1)
                                    val pos = playback.positionMs.coerceIn(0, dur)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(formatMs(pos), color = p.secondaryLabel, fontSize = 11.sp)
                                        Slider(
                                            value = pos.toFloat() / dur.toFloat(),
                                            onValueChange = { frac -> vm.mediaPlayer.seekTo((frac * dur).toInt()) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 8.dp),
                                            colors = SliderDefaults.colors(
                                                thumbColor = p.blue,
                                                activeTrackColor = p.blue,
                                                inactiveTrackColor = p.pillBg
                                            )
                                        )
                                        Text(formatMs(dur), color = p.secondaryLabel, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Fullscreen In-App Photo / Video Viewer Modal
    viewingItem?.let { item ->
        MediaViewerDialog(
            item = item,
            onApplyComic = {
                vm.applyComicBookStyle(item.id)
                viewingItem = null
            },
            onDismiss = { viewingItem = null }
        )
    }
}

@Composable
private fun MediaViewerDialog(
    item: MediaItem,
    onApplyComic: () -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalApplePalette.current
    val isRealVideoFile = item.type == MediaType.VIDEO &&
        !item.filePath.isNullOrBlank() &&
        (item.filePath.endsWith(".mp4", ignoreCase = true) || item.filePath.endsWith(".mov", ignoreCase = true)) &&
        File(item.filePath).exists()

    val fullBitmap: Bitmap? = remember(item.filePath) {
        if (!isRealVideoFile && !item.filePath.isNullOrBlank() && File(item.filePath).exists()) {
            try { BitmapFactory.decodeFile(item.filePath) } catch (_: Exception) { null }
        } else null
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (isRealVideoFile) {
                var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
                DisposableEffect(Unit) {
                    onDispose { videoViewRef?.stopPlayback() }
                }
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val mc = MediaController(ctx)
                            mc.setAnchorView(this)
                            setMediaController(mc)
                            setVideoPath(item.filePath)
                            setOnPreparedListener { start() }
                            videoViewRef = this
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                )
            } else if (fullBitmap != null) {
                Image(
                    bitmap = fullBitmap.asImageBitmap(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 4f)
                                offset = if (scale > 1f) offset + pan else Offset.Zero
                            }
                        }
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(item.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }

            // Apple Photos-style Top Overlay Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(
                        if (item.type == MediaType.VIDEO && !isRealVideoFile) {
                            "${item.timestampLabel} • Preview frame (import MP4 or sync via Wi-Fi for full playback)"
                        } else {
                            "${item.timestampLabel} • Pinch to zoom"
                        },
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close viewer", tint = Color.White)
                }
            }

            // Bottom Action Bar (Comic Book Light for Photos)
            if (item.type == MediaType.PICTURE && !item.comicStyled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(16.dp)
                        .align(Alignment.BottomCenter),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Button(
                        onClick = onApplyComic,
                        colors = ButtonDefaults.buttonColors(containerColor = p.blue),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Apply Comic Book Light")
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: LensHubViewModel) {
    val p = LocalApplePalette.current
    val context = LocalContext.current
    val current by vm.settings.collectAsState()

    var darkMode by remember(current) { mutableStateOf(current.darkAppearance) }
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
        modifier = Modifier
            .fillMaxSize()
            .background(p.canvas),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Settings", color = p.label, fontWeight = FontWeight.Bold, fontSize = 30.sp, letterSpacing = (-0.6).sp)
        }

        // Appearance & Home Screen Widget Card
        item {
            Surface(
                color = p.card,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(0.5.dp, p.separator),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("APPEARANCE & HOME WIDGET", color = p.secondaryLabel, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.5.sp)
                    SettingToggle("Dark Mode (Apple OLED Dark)", darkMode) { checked ->
                        darkMode = checked
                        vm.updateSettings(current.copy(darkAppearance = checked))
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = p.separator)
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                val mgr = AppWidgetManager.getInstance(context)
                                val providerComp = ComponentName(context, LensHubWidgetProvider::class.java)
                                if (mgr.isRequestPinAppWidgetSupported) {
                                    mgr.requestPinAppWidget(providerComp, null, null)
                                    vm.showBanner("Pinning LensHub Quick Access Widget to your home screen...")
                                } else {
                                    vm.showBanner("Long-press your Home Screen -> Widgets -> LensHub")
                                }
                            } else {
                                vm.showBanner("Long-press your Home Screen -> Widgets -> LensHub")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = p.blue),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Add Quick Access Widget to Home Screen", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // AI Provider Card (BYO Key)
        item {
            Surface(
                color = p.card,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(0.5.dp, p.separator),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("AI PROVIDER (BRING YOUR OWN KEY)", color = p.secondaryLabel, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.5.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AiProvider.entries.forEach { item ->
                            FilterChip(
                                selected = provider == item,
                                onClick = {
                                    provider = item
                                    modelName = item.defaultModel
                                },
                                label = { Text(item.label.split(" ").last(), fontSize = 12.sp) }
                            )
                        }
                    }
                    if (provider != AiProvider.OFFLINE) {
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("${provider.label} API Key") },
                            placeholder = { Text("Blank = Offline Demo Fallback") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = modelName,
                            onValueChange = { modelName = it },
                            label = { Text("Model") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Multi-Device Audio & PTT Card
        item {
            Surface(
                color = p.card,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(0.5.dp, p.separator),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("AUDIO & PUSH-TO-TALK", color = p.secondaryLabel, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.5.sp)
                    SettingToggle("Route Glasses Bluetooth Mic (SCO)", btSco) { btSco = it }
                    SettingToggle("Haptic Feedback on Push-to-Talk", pttHaptic) { pttHaptic = it }
                    SettingToggle("Hold Volume-Down Key for PTT", volDownPtt) { volDownPtt = it }
                    OutlinedTextField(
                        value = hubPort,
                        onValueChange = { hubPort = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Local Hub Port") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // BLE Protocol Mapper
        item {
            Surface(
                color = p.card,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(0.5.dp, p.separator),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("M08T BLE PROTOCOL MAPPER", color = p.secondaryLabel, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.5.sp)
                    OutlinedTextField(value = svcUuid, onValueChange = { svcUuid = it }, label = { Text("Service UUID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = charUuid, onValueChange = { charUuid = it }, label = { Text("Write Characteristic UUID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = photoHex, onValueChange = { photoHex = it }, label = { Text("Shutter Hex Command") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        item {
            Button(
                onClick = {
                    vm.updateSettings(
                        current.copy(
                            darkAppearance = darkMode,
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
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = p.blue)
            ) {
                Text("Save Settings", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun SettingToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalApplePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = p.label, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun formatMs(ms: Int): String {
    val totalSec = ms / 1000
    val m = totalSec / 60
    val s = totalSec % 60
    return String.format(Locale.US, "%d:%02d", m, s)
}
