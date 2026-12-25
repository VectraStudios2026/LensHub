package com.lenshub.glasses.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lenshub.glasses.ai.AiService
import com.lenshub.glasses.audio.AudioHubEngine
import com.lenshub.glasses.audio.AudioMixer
import com.lenshub.glasses.ble.GlassesBleManager
import com.lenshub.glasses.hub.MultiDeviceHubServer
import com.lenshub.glasses.media.ComicFilter
import com.lenshub.glasses.media.GlassesSyncManager
import com.lenshub.glasses.media.MediaPlaybackManager
import com.lenshub.glasses.model.AiProvider
import com.lenshub.glasses.model.AppSettings
import com.lenshub.glasses.model.BleProtocolConfig
import com.lenshub.glasses.model.ChatMessage
import com.lenshub.glasses.model.ConnectedDevice
import com.lenshub.glasses.model.DeviceCategory
import com.lenshub.glasses.model.GlassesState
import com.lenshub.glasses.model.MediaItem
import com.lenshub.glasses.model.MediaType
import com.lenshub.glasses.model.TouchpadConfig
import com.lenshub.glasses.model.TranslationEntry
import com.lenshub.glasses.widget.LensHubWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

class LensHubViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val prefs = application.getSharedPreferences("lenshub_prefs", Context.MODE_PRIVATE)
    private val aiService = AiService()

    val mixer = AudioMixer()
    val hubServer = MultiDeviceHubServer(application, mixer)
    val audioEngine = AudioHubEngine(application, mixer, hubServer)
    val bleManager = GlassesBleManager(application)
    val mediaPlayer = MediaPlaybackManager(application)
    private val syncManager = GlassesSyncManager(application)

    private var tts: TextToSpeech? = null
    private var recordingTimerJob: Job? = null

    private val _glasses = MutableStateFlow(GlassesState(isConnected = true, isDemoMode = true))
    val glasses: StateFlow<GlassesState> = _glasses.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _localDevices = MutableStateFlow(
        listOf(
            ConnectedDevice(
                id = "sim-pc",
                name = "MacBook Pro (Calls & Media)",
                category = DeviceCategory.PC_LAPTOP,
                ipAddress = "Ready",
                volume = 0.85f,
                isSimulated = true
            ),
            ConnectedDevice(
                id = "sim-phone",
                name = "Work Phone (Line 2)",
                category = DeviceCategory.PHONE_TABLET,
                ipAddress = "Ready",
                volume = 0.80f,
                isSimulated = true
            ),
            ConnectedDevice(
                id = "sim-radio",
                name = "Two-Way Radio Bridge",
                category = DeviceCategory.RADIO_BT,
                ipAddress = "Ready",
                volume = 0.90f,
                isSimulated = true
            )
        )
    )

    private val _deviceOverrides = MutableStateFlow<Map<String, Pair<Float, Boolean>>>(emptyMap())
    private val _deviceAudioLevels = MutableStateFlow<Map<String, Float>>(emptyMap())

    val devices: StateFlow<List<ConnectedDevice>> = combine(
        hubServer.remoteDevices,
        _localDevices,
        _deviceOverrides,
        _deviceAudioLevels
    ) { remote, local, overrides, levels ->
        (remote + local).map { dev ->
            val ov = overrides[dev.id]
            val vol = ov?.first ?: dev.volume
            val muted = ov?.second ?: dev.isMuted
            val lvl = if (muted) 0f else (levels[dev.id] ?: mixer.getDeviceLevel(dev.id))
            dev.copy(
                volume = vol,
                isMuted = muted,
                audioLevel = lvl,
                isReceivingAudio = lvl > 0.08f
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, _localDevices.value)

    private val _selectedDeviceId = MutableStateFlow<String?>("sim-pc")
    val selectedDeviceId: StateFlow<String?> = _selectedDeviceId.asStateFlow()

    private val _activePttDeviceId = MutableStateFlow<String?>(null)
    val activePttDeviceId: StateFlow<String?> = _activePttDeviceId.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _touchpadConfig = MutableStateFlow(TouchpadConfig())
    val touchpadConfig: StateFlow<TouchpadConfig> = _touchpadConfig.asStateFlow()

    private val _album = MutableStateFlow<List<MediaItem>>(emptyList())
    val album: StateFlow<List<MediaItem>> = _album.asStateFlow()

    private val _chatMessages = MutableStateFlow(
        listOf(
            ChatMessage(
                isUser = false,
                text = "Welcome to LensHub. Say \"Hey Lens\" or ask anything about what your M08T glasses see, translate speech, or summarize recordings.",
                timestamp = nowTime()
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isAiThinking = MutableStateFlow(false)
    val isAiThinking: StateFlow<Boolean> = _isAiThinking.asStateFlow()

    private val _translations = MutableStateFlow(
        listOf(
            TranslationEntry(
                sourceLang = "English",
                targetLang = "Spanish",
                sourceText = "Hello, what's your name?",
                translatedText = "Hola, ¿cómo te llamas?",
                timestamp = nowTime()
            )
        )
    )
    val translations: StateFlow<List<TranslationEntry>> = _translations.asStateFlow()

    private val _activeRoomId = MutableStateFlow("LENS-402")
    val activeRoomId: StateFlow<String> = _activeRoomId.asStateFlow()

    init {
        // Generate real local viewable photos and playable WAV audio on first launch
        viewModelScope.launch(Dispatchers.IO) {
            val photo1 = mediaPlayer.ensureSamplePhoto("m08t_pov_001.png", "Sunset Overlook", 0xFF007AFF.toInt())
            val photo2 = mediaPlayer.ensureSamplePhoto("m08t_pov_002.png", "City Skyline", 0xFFFF9500.toInt())
            val audio1 = mediaPlayer.ensureSampleAudioWav("glasses_memo_01.wav")
            val video1 = mediaPlayer.ensureSampleVideoMp4("m08t_clip_004.mp4")

            val initial = listOf(
                MediaItem(
                    title = "M08T_POV_001.png",
                    type = MediaType.PICTURE,
                    timestampLabel = "Today • 10:42 AM",
                    isCollected = true,
                    filePath = photo1.absolutePath,
                    aiCaption = "8MP first-person sunset horizon capture"
                ),
                MediaItem(
                    title = "Glasses_Memo_01.wav",
                    type = MediaType.RECORDING,
                    timestampLabel = "Today • 10:18 AM",
                    durationLabel = "00:03",
                    filePath = audio1.absolutePath
                ),
                MediaItem(
                    title = "M08T_POV_002.png",
                    type = MediaType.PICTURE,
                    timestampLabel = "Today • 9:55 AM",
                    filePath = photo2.absolutePath,
                    aiCaption = "8MP golden-hour skyline snapshot"
                ),
                MediaItem(
                    title = "M08T_CLIP_004.mp4",
                    type = MediaType.VIDEO,
                    timestampLabel = "Today • 9:30 AM",
                    durationLabel = "00:05",
                    filePath = video1.absolutePath
                )
            )
            _album.value = initial
            syncWidgetState()
        }

        bleManager.onBatteryUpdated = { pct ->
            _glasses.value = _glasses.value.copy(batteryPercent = pct)
            syncWidgetState()
        }
        bleManager.onConnectionChanged = { connected, name, addr ->
            _glasses.value = _glasses.value.copy(
                isConnected = connected,
                isDemoMode = !connected,
                deviceName = name,
                macAddress = addr
            )
            syncWidgetState()
        }

        tts = TextToSpeech(application) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
            }
        }

        startHub()
        bleManager.detectPairedGlasses()
        audioEngine.refreshAudioRouteInfo()

        viewModelScope.launch {
            while (isActive) {
                val map = mutableMapOf<String, Float>()
                devices.value.forEach { dev ->
                    if (!dev.isMuted) {
                        val real = mixer.getDeviceLevel(dev.id)
                        map[dev.id] = if (dev.isSimulated) {
                            if (Random.nextFloat() < 0.25f) Random.nextFloat() * 0.42f else 0.04f
                        } else {
                            real
                        }
                    } else {
                        map[dev.id] = 0f
                    }
                }
                _deviceAudioLevels.value = map
                delay(120)
            }
        }
    }

    fun startHub() {
        val cfg = _settings.value
        hubServer.start(cfg.hubPort)
        audioEngine.start(cfg.bluetoothScoRouting)
    }

    fun restartHub() {
        audioEngine.stop()
        hubServer.stop()
        startHub()
        bleManager.detectPairedGlasses()
        audioEngine.refreshAudioRouteInfo()
        showBanner("Audio Hub active • Output: ${audioEngine.activeAudioOutputName.value}")
    }

    fun testGlassesAudio() {
        audioEngine.refreshAudioRouteInfo()
        audioEngine.playTestChimeToGlasses()
        showBanner("Playing test chime -> ${audioEngine.activeAudioOutputName.value}")
    }

    fun selectDevice(deviceId: String) {
        _selectedDeviceId.value = deviceId
    }

    fun setDeviceVolume(deviceId: String, volume: Float) {
        val cur = _deviceOverrides.value[deviceId]
        val muted = cur?.second ?: false
        _deviceOverrides.value = _deviceOverrides.value + (deviceId to (volume to muted))
        mixer.updateChannel(deviceId, volume, muted)
    }

    fun toggleDeviceMute(deviceId: String) {
        val dev = devices.value.find { it.id == deviceId } ?: return
        val newMuted = !dev.isMuted
        _deviceOverrides.value = _deviceOverrides.value + (deviceId to (dev.volume to newMuted))
        mixer.updateChannel(deviceId, dev.volume, newMuted)
    }

    fun addManualDevice(name: String, category: DeviceCategory) {
        val newDev = ConnectedDevice(
            name = name.ifBlank { category.label },
            category = category,
            ipAddress = "Local Slot",
            isSimulated = true
        )
        _localDevices.value = _localDevices.value + newDev
        _selectedDeviceId.value = newDev.id
        syncWidgetState()
        showBanner("Added ${newDev.name}")
    }

    fun removeLocalDevice(deviceId: String) {
        _localDevices.value = _localDevices.value.filterNot { it.id == deviceId }
        if (_selectedDeviceId.value == deviceId) {
            _selectedDeviceId.value = devices.value.firstOrNull { it.id != deviceId }?.id
        }
        syncWidgetState()
    }

    fun beginPushToTalk(deviceId: String) {
        val dev = devices.value.find { it.id == deviceId } ?: return
        _selectedDeviceId.value = deviceId
        _activePttDeviceId.value = deviceId
        audioEngine.setPttTarget(deviceId, dev.name)
    }

    fun endPushToTalk() {
        if (_activePttDeviceId.value != null) {
            _activePttDeviceId.value = null
            audioEngine.setPttTarget(null, null)
        }
    }

    // --- Glasses Quick Features ---

    fun takePhoto() {
        val cfg = _settings.value.bleProtocol
        bleManager.sendHexCommand(cfg, cfg.takePhotoHex, "Take Photo")
        val suffix = System.currentTimeMillis().toString().takeLast(4)
        val fileName = "m08t_img_$suffix.png"
        val accentColors = listOf(0xFF007AFF.toInt(), 0xFF34C759.toInt(), 0xFF5856D6.toInt(), 0xFFFF9500.toInt())
        val file = mediaPlayer.ensureSamplePhoto(fileName, "Capture $suffix", accentColors.random())
        val item = MediaItem(
            title = "M08T_IMG_$suffix.png",
            type = MediaType.PICTURE,
            timestampLabel = "Just now • ${nowTime()}",
            filePath = file.absolutePath
        )
        _album.value = listOf(item) + _album.value
        syncWidgetState()
        showBanner("Photo saved to Album (${item.title})")
    }

    fun toggleVideoRecording() {
        val cfg = _settings.value.bleProtocol
        bleManager.sendHexCommand(cfg, cfg.toggleVideoHex, "Toggle Video")
        val nowRec = !_glasses.value.isRecordingVideo
        _glasses.value = _glasses.value.copy(isRecordingVideo = nowRec, recordingSeconds = 0)
        if (nowRec) {
            startRecordingTimer()
            showBanner("Recording 1080p video on ${_glasses.value.deviceName}")
        } else {
            val secs = stopRecordingTimer()
            val suffix = System.currentTimeMillis().toString().takeLast(4)
            val videoFile = mediaPlayer.ensureSampleVideoMp4("m08t_vid_$suffix.mp4")
            val item = MediaItem(
                title = "M08T_VID_$suffix.mp4",
                type = MediaType.VIDEO,
                timestampLabel = "Just now • ${nowTime()}",
                durationLabel = formatDuration(secs.coerceAtLeast(5)),
                filePath = videoFile.absolutePath
            )
            _album.value = listOf(item) + _album.value
            syncWidgetState()
            showBanner("Video saved — tap in Library to play!")
        }
    }

    fun toggleAudioRecording() {
        val cfg = _settings.value.bleProtocol
        bleManager.sendHexCommand(cfg, cfg.toggleAudioHex, "Toggle Audio Recording")
        val nowRec = !_glasses.value.isRecordingAudio
        _glasses.value = _glasses.value.copy(isRecordingAudio = nowRec, recordingSeconds = 0)
        if (nowRec) {
            val outFile = File(appContext.filesDir, "recordings/memo_${System.currentTimeMillis()}.wav")
            audioEngine.startWavRecording(outFile)
            startRecordingTimer()
            showBanner("Recording glasses mic to WAV...")
        } else {
            val secs = stopRecordingTimer()
            val savedFile = audioEngine.stopWavRecording()
            val item = MediaItem(
                title = savedFile?.name ?: "Glasses_Memo_${System.currentTimeMillis().toString().takeLast(4)}.wav",
                type = MediaType.RECORDING,
                timestampLabel = "Just now • ${nowTime()}",
                durationLabel = formatDuration(secs.coerceAtLeast(1)),
                filePath = savedFile?.absolutePath
            )
            _album.value = listOf(item) + _album.value
            syncWidgetState()
            showBanner("Voice memo saved — tap in Album to listen")
        }
    }

    /**
     * Imports a real photo, video, or audio file from the user's phone storage into the Album
     * so they can view, listen, or apply Comic Book Light inside LensHub.
     */
    fun importLocalFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cr = appContext.contentResolver
                val mime = cr.getType(uri) ?: ""
                val mediaType = when {
                    mime.startsWith("video/") -> MediaType.VIDEO
                    mime.startsWith("audio/") -> MediaType.RECORDING
                    else -> MediaType.PICTURE
                }
                val ext = when (mediaType) {
                    MediaType.PICTURE -> "jpg"
                    MediaType.VIDEO -> "mp4"
                    MediaType.RECORDING -> "m4a"
                }
                val dir = File(appContext.filesDir, "imported").apply { mkdirs() }
                val dest = File(dir, "import_${System.currentTimeMillis()}.$ext")
                cr.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                }
                val item = MediaItem(
                    title = dest.name,
                    type = mediaType,
                    timestampLabel = "Imported • ${nowTime()}",
                    filePath = dest.absolutePath
                )
                withContext(Dispatchers.Main) {
                    _album.value = listOf(item) + _album.value
                    syncWidgetState()
                    showBanner("Imported ${mediaType.label} into Album")
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showBanner("Could not import file: ${e.message}")
                }
            }
        }
    }

    fun triggerSmartImageRecognition(customPrompt: String = "What am I looking at? Identify key objects and details concisely.") {
        takePhoto()
        sendAiPrompt(customPrompt, attachmentLabel = "M08T Camera Snapshot")
    }

    fun triggerWifiDirectSync(customIp: String? = null) {
        val cfg = _settings.value.bleProtocol
        bleManager.sendHexCommand(cfg, cfg.wifiSyncHex, "Wi-Fi Direct Sync")
        _glasses.value = _glasses.value.copy(wifiSyncActive = true)
        showBanner("Syncing videos & photos from M08T glasses...")
        viewModelScope.launch {
            val result = syncManager.syncMedia(bleManager.discoveredWifiIp.value, customIp)
            if (result.syncedItems.isNotEmpty()) {
                val existingPaths = _album.value.mapNotNull { it.filePath }.toSet()
                val newOnes = result.syncedItems.filter { it.filePath !in existingPaths }
                if (newOnes.isNotEmpty()) {
                    _album.value = newOnes + _album.value
                    syncWidgetState()
                }
            }
            _glasses.value = _glasses.value.copy(wifiSyncActive = false)
            showBanner(result.summaryMessage)
        }
    }

    fun toggleWakeWord(enabled: Boolean) {
        _glasses.value = _glasses.value.copy(wakeWordEnabled = enabled)
    }

    fun updateWakePhrase(phrase: String) {
        _glasses.value = _glasses.value.copy(wakePhrase = phrase)
    }

    fun updateTouchpadConfig(config: TouchpadConfig) {
        _touchpadConfig.value = config
        showBanner("Touchpad gestures updated")
    }

    // --- Album Actions ---

    fun toggleCollectMedia(id: String) {
        _album.value = _album.value.map {
            if (it.id == id) it.copy(isCollected = !it.isCollected) else it
        }
    }

    fun deleteMedia(id: String) {
        if (mediaPlayer.playback.value.activeItemId == id) {
            mediaPlayer.stop()
        }
        _album.value = _album.value.filterNot { it.id == id }
        syncWidgetState()
    }

    /**
     * Runs the real on-device ComicFilter on the photo's actual Bitmap file and saves the styled image.
     */
    fun applyComicBookStyle(mediaId: String) {
        val source = _album.value.find { it.id == mediaId } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val styledPath = try {
                val bmp = source.filePath?.let { BitmapFactory.decodeFile(it) }
                if (bmp != null) {
                    val comicBmp = ComicFilter.applyComicBookEffect(bmp)
                    val outDir = File(appContext.filesDir, "photos").apply { mkdirs() }
                    val outFile = File(outDir, "comic_${System.currentTimeMillis()}.png")
                    FileOutputStream(outFile).use { out ->
                        comicBmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                    }
                    bmp.recycle()
                    comicBmp.recycle()
                    outFile.absolutePath
                } else {
                    source.filePath
                }
            } catch (_: Exception) {
                source.filePath
            }

            val comicItem = source.copy(
                id = UUID.randomUUID().toString(),
                title = "COMIC_${source.title}",
                timestampLabel = "Comic Book Light • ${nowTime()}",
                filePath = styledPath,
                comicStyled = true
            )
            withContext(Dispatchers.Main) {
                _album.value = listOf(comicItem) + _album.value
                syncWidgetState()
                showBanner("Comic Book Light saved — tap to view!")
            }
        }
    }

    fun createOneTapVideo(selectedIds: List<String>, styleName: String) {
        val count = selectedIds.size.coerceAtLeast(1)
        val suffix = System.currentTimeMillis().toString().takeLast(3)
        val videoFile = mediaPlayer.ensureSampleVideoMp4("onetap_$suffix.mp4")
        val reel = MediaItem(
            title = "OneTap_${styleName.replace(" ", "")}_$suffix.mp4",
            type = MediaType.VIDEO,
            timestampLabel = "One-Tap Reel ($count clips) • ${nowTime()}",
            durationLabel = formatDuration(count * 5),
            isCollected = true,
            filePath = videoFile.absolutePath
        )
        _album.value = listOf(reel) + _album.value
        syncWidgetState()
        showBanner("One-Tap Video \"$styleName\" added to Album")
    }

    // --- AI Assistant & Translation ---

    fun sendAiPrompt(prompt: String, attachmentLabel: String? = null, speakReply: Boolean = false) {
        if (prompt.isBlank()) return
        val userMsg = ChatMessage(
            isUser = true,
            text = prompt,
            timestamp = nowTime(),
            attachmentLabel = attachmentLabel
        )
        _chatMessages.value = _chatMessages.value + userMsg
        _isAiThinking.value = true

        viewModelScope.launch {
            val reply = aiService.askAssistant(prompt, _settings.value)
            val botMsg = ChatMessage(isUser = false, text = reply, timestamp = nowTime())
            _chatMessages.value = _chatMessages.value + botMsg
            _isAiThinking.value = false
            if (speakReply) {
                speakText(reply)
            }
        }
    }

    fun translateSpeech(text: String, sourceLang: String, targetLang: String, speakOut: Boolean = true) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val translated = aiService.translate(text, sourceLang, targetLang, _settings.value)
            val entry = TranslationEntry(
                sourceLang = sourceLang,
                targetLang = targetLang,
                sourceText = text,
                translatedText = translated,
                timestamp = nowTime()
            )
            _translations.value = listOf(entry) + _translations.value
            if (speakOut) {
                speakText(translated)
            }
        }
    }

    fun setRoomId(roomId: String) {
        _activeRoomId.value = roomId.uppercase().ifBlank { "LENS-402" }
        showBanner("Joined Room ${_activeRoomId.value}")
    }

    fun sendRoomChat(text: String) {
        if (text.isBlank()) return
        hubServer.broadcastRoomMessage(_glasses.value.deviceName, text)
    }

    // --- Settings Persistence ---

    fun updateSettings(updated: AppSettings) {
        val portChanged = updated.hubPort != _settings.value.hubPort
        _settings.value = updated
        prefs.edit()
            .putBoolean("dark_appearance", updated.darkAppearance)
            .putString("ai_provider", updated.aiProvider.name)
            .putString("api_key", updated.apiKey)
            .putString("model_name", updated.modelName)
            .putInt("hub_port", updated.hubPort)
            .putBoolean("bt_sco", updated.bluetoothScoRouting)
            .putBoolean("ptt_haptic", updated.pttHapticFeedback)
            .putBoolean("vol_down_ptt", updated.volumeDownAsPtt)
            .putString("ble_svc", updated.bleProtocol.commandServiceUuid)
            .putString("ble_cmd", updated.bleProtocol.commandCharUuid)
            .putString("ble_photo", updated.bleProtocol.takePhotoHex)
            .putString("ble_video", updated.bleProtocol.toggleVideoHex)
            .putString("ble_audio", updated.bleProtocol.toggleAudioHex)
            .putString("ble_wifi", updated.bleProtocol.wifiSyncHex)
            .apply()
        if (portChanged) {
            restartHub()
        } else {
            showBanner("Settings saved")
        }
    }

    private fun loadSettings(): AppSettings {
        val provName = prefs.getString("ai_provider", AiProvider.GEMINI.name) ?: AiProvider.GEMINI.name
        val provider = AiProvider.entries.find { it.name == provName } ?: AiProvider.GEMINI
        val defaultBle = BleProtocolConfig()
        return AppSettings(
            darkAppearance = prefs.getBoolean("dark_appearance", false),
            aiProvider = provider,
            apiKey = prefs.getString("api_key", "") ?: "",
            modelName = prefs.getString("model_name", provider.defaultModel) ?: provider.defaultModel,
            hubPort = prefs.getInt("hub_port", 8765),
            bluetoothScoRouting = prefs.getBoolean("bt_sco", true),
            pttHapticFeedback = prefs.getBoolean("ptt_haptic", true),
            volumeDownAsPtt = prefs.getBoolean("vol_down_ptt", true),
            bleProtocol = BleProtocolConfig(
                commandServiceUuid = prefs.getString("ble_svc", defaultBle.commandServiceUuid) ?: defaultBle.commandServiceUuid,
                commandCharUuid = prefs.getString("ble_cmd", defaultBle.commandCharUuid) ?: defaultBle.commandCharUuid,
                takePhotoHex = prefs.getString("ble_photo", defaultBle.takePhotoHex) ?: defaultBle.takePhotoHex,
                toggleVideoHex = prefs.getString("ble_video", defaultBle.toggleVideoHex) ?: defaultBle.toggleVideoHex,
                toggleAudioHex = prefs.getString("ble_audio", defaultBle.toggleAudioHex) ?: defaultBle.toggleAudioHex,
                wifiSyncHex = prefs.getString("ble_wifi", defaultBle.wifiSyncHex) ?: defaultBle.wifiSyncHex
            )
        )
    }

    /**
     * Persists latest glasses status & preview photo path for the Android Home Screen Widget
     * and broadcasts an immediate widget refresh.
     */
    fun syncWidgetState() {
        val latestPhoto = _album.value.firstOrNull { it.type == MediaType.PICTURE && !it.filePath.isNullOrBlank() }
        val latestAny = _album.value.firstOrNull()
        prefs.edit()
            .putString("widget_device_name", _glasses.value.deviceName)
            .putInt("widget_battery", _glasses.value.batteryPercent)
            .putInt("widget_connected_count", devices.value.size)
            .putString("widget_preview_path", latestPhoto?.filePath ?: "")
            .putString("widget_preview_title", latestAny?.title ?: "No captures yet")
            .putString("widget_preview_sub", latestAny?.timestampLabel ?: "Tap Photo or Record to capture")
            .apply()
        LensHubWidgetProvider.requestUpdate(appContext)
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
        viewModelScope.launch {
            delay(3200)
            if (_statusBanner.value == message) {
                _statusBanner.value = null
            }
        }
    }

    private fun speakText(text: String) {
        try {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lenshub_tts")
        } catch (_: Exception) {
        }
    }

    private fun startRecordingTimer() {
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000)
                _glasses.value = _glasses.value.copy(recordingSeconds = _glasses.value.recordingSeconds + 1)
            }
        }
    }

    private fun stopRecordingTimer(): Int {
        recordingTimerJob?.cancel()
        val secs = _glasses.value.recordingSeconds
        _glasses.value = _glasses.value.copy(recordingSeconds = 0)
        return secs
    }

    private fun formatDuration(seconds: Int): String {
        val m = seconds / 60
        val s = seconds % 60
        return String.format(Locale.US, "%02d:%02d", m, s)
    }

    private fun nowTime(): String = SimpleDateFormat("h:mm a", Locale.US).format(Date())

    override fun onCleared() {
        super.onCleared()
        mediaPlayer.stop()
        audioEngine.stop()
        hubServer.stop()
        bleManager.disconnect()
        tts?.shutdown()
    }
}
