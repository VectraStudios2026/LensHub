package com.lenshub.glasses.ui

import android.app.Application
import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lenshub.glasses.ai.AiService
import com.lenshub.glasses.audio.AudioHubEngine
import com.lenshub.glasses.audio.AudioMixer
import com.lenshub.glasses.ble.GlassesBleManager
import com.lenshub.glasses.hub.MultiDeviceHubServer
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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

class LensHubViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("lenshub_prefs", Context.MODE_PRIVATE)
    private val aiService = AiService()

    val mixer = AudioMixer()
    val hubServer = MultiDeviceHubServer(application, mixer)
    val audioEngine = AudioHubEngine(application, mixer, hubServer)
    val bleManager = GlassesBleManager(application)

    private var tts: TextToSpeech? = null
    private var recordingTimerJob: Job? = null

    private val _glasses = MutableStateFlow(GlassesState(isConnected = true, isDemoMode = true))
    val glasses: StateFlow<GlassesState> = _glasses.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    // Local/demo devices merged with live WebSocket devices so user can test immediately AND add real devices
    private val _localDevices = MutableStateFlow(
        listOf(
            ConnectedDevice(
                id = "sim-pc",
                name = "Work Laptop (Discord / Calls)",
                category = DeviceCategory.PC_LAPTOP,
                ipAddress = "Demo Channel",
                volume = 0.85f,
                isSimulated = true
            ),
            ConnectedDevice(
                id = "sim-phone",
                name = "Work Phone (Line 2)",
                category = DeviceCategory.PHONE_TABLET,
                ipAddress = "Demo Channel",
                volume = 0.80f,
                isSimulated = true
            ),
            ConnectedDevice(
                id = "sim-radio",
                name = "Two-Way Radio / Dispatch",
                category = DeviceCategory.RADIO_BT,
                ipAddress = "Demo Channel",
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

    private val _album = MutableStateFlow(
        listOf(
            MediaItem(
                title = "M08T_POV_001.jpg",
                type = MediaType.PICTURE,
                timestampLabel = "Today 10:42 AM",
                isCollected = true,
                aiCaption = "Outdoor street view captured in 8MP"
            ),
            MediaItem(
                title = "M08T_CLIP_004.mp4",
                type = MediaType.VIDEO,
                timestampLabel = "Today 10:35 AM",
                durationLabel = "00:24"
            ),
            MediaItem(
                title = "Glasses_Memo_01.wav",
                type = MediaType.RECORDING,
                timestampLabel = "Today 10:18 AM",
                durationLabel = "00:15"
            )
        )
    )
    val album: StateFlow<List<MediaItem>> = _album.asStateFlow()

    private val _chatMessages = MutableStateFlow(
        listOf(
            ChatMessage(
                isUser = false,
                text = "Welcome to LensHub AI! Say \"Hey Lens\" or ask me anything. I can identify photos from your M08T glasses, translate speech, or summarize voice memos.",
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
        bleManager.onBatteryUpdated = { pct ->
            _glasses.value = _glasses.value.copy(batteryPercent = pct)
        }
        bleManager.onConnectionChanged = { connected, name, addr ->
            _glasses.value = _glasses.value.copy(
                isConnected = connected,
                isDemoMode = !connected,
                deviceName = name,
                macAddress = addr
            )
        }

        tts = TextToSpeech(application) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
            }
        }

        // Start embedded multi-device audio hub server + audio engine
        startHub()

        // Smooth level meter refresh loop
        viewModelScope.launch {
            while (isActive) {
                val map = mutableMapOf<String, Float>()
                devices.value.forEach { dev ->
                    if (!dev.isMuted) {
                        val real = mixer.getDeviceLevel(dev.id)
                        map[dev.id] = if (dev.isSimulated) {
                            // Subtle ambient activity on demo channels so user sees Listen-All monitoring
                            if (Random.nextFloat() < 0.25f) Random.nextFloat() * 0.45f else 0.04f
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
        showBanner("Audio Hub restarted on ${hubServer.hubUrl.value}")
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
        showBanner("Added ${newDev.name} to Listen-All Mixer")
    }

    fun removeLocalDevice(deviceId: String) {
        _localDevices.value = _localDevices.value.filterNot { it.id == deviceId }
        if (_selectedDeviceId.value == deviceId) {
            _selectedDeviceId.value = devices.value.firstOrNull { it.id != deviceId }?.id
        }
    }

    /**
     * Press-and-hold PTT: opens glasses microphone EXCLUSIVELY to [deviceId].
     * All other connected devices remain muted from your mic while you still hear everyone.
     */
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
        val item = MediaItem(
            title = "M08T_IMG_${System.currentTimeMillis().toString().takeLast(4)}.jpg",
            type = MediaType.PICTURE,
            timestampLabel = "Just now • ${nowTime()}"
        )
        _album.value = listOf(item) + _album.value
        showBanner("Photo captured (${item.title})")
    }

    fun toggleVideoRecording() {
        val cfg = _settings.value.bleProtocol
        bleManager.sendHexCommand(cfg, cfg.toggleVideoHex, "Toggle Video")
        val nowRec = !_glasses.value.isRecordingVideo
        _glasses.value = _glasses.value.copy(isRecordingVideo = nowRec, recordingSeconds = 0)
        if (nowRec) {
            startRecordingTimer()
            showBanner("1080p EIS Video recording started on ${_glasses.value.deviceName}")
        } else {
            val secs = stopRecordingTimer()
            val item = MediaItem(
                title = "M08T_VID_${System.currentTimeMillis().toString().takeLast(4)}.mp4",
                type = MediaType.VIDEO,
                timestampLabel = "Just now • ${nowTime()}",
                durationLabel = formatDuration(secs.coerceAtLeast(1))
            )
            _album.value = listOf(item) + _album.value
            showBanner("Video saved to Album (${item.durationLabel})")
        }
    }

    fun toggleAudioRecording() {
        val cfg = _settings.value.bleProtocol
        bleManager.sendHexCommand(cfg, cfg.toggleAudioHex, "Toggle Audio Recording")
        val nowRec = !_glasses.value.isRecordingAudio
        _glasses.value = _glasses.value.copy(isRecordingAudio = nowRec, recordingSeconds = 0)
        if (nowRec) {
            val outFile = File(getApplication<Application>().filesDir, "recordings/memo_${System.currentTimeMillis()}.wav")
            audioEngine.startWavRecording(outFile)
            startRecordingTimer()
            showBanner("Recording glasses microphone to WAV...")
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
            showBanner("Voice recording saved (${item.durationLabel})")
        }
    }

    fun triggerSmartImageRecognition(customPrompt: String = "What am I looking at? Identify key objects and details concisely.") {
        takePhoto()
        sendAiPrompt(customPrompt, attachmentLabel = "M08T Camera Snapshot")
    }

    fun triggerWifiDirectSync() {
        val cfg = _settings.value.bleProtocol
        bleManager.sendHexCommand(cfg, cfg.wifiSyncHex, "Wi-Fi Direct Sync")
        _glasses.value = _glasses.value.copy(wifiSyncActive = true)
        showBanner("Requested M08T Wi-Fi Direct media transfer mode")
        viewModelScope.launch {
            delay(2500)
            _glasses.value = _glasses.value.copy(wifiSyncActive = false)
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
        _album.value = _album.value.filterNot { it.id == id }
    }

    fun applyComicBookStyle(mediaId: String) {
        val source = _album.value.find { it.id == mediaId } ?: return
        val comicItem = source.copy(
            id = UUID.randomUUID().toString(),
            title = "COMIC_${source.title}",
            timestampLabel = "Comic Book Light • ${nowTime()}",
            comicStyled = true
        )
        _album.value = listOf(comicItem) + _album.value
        showBanner("Comic Book Light style applied -> ${comicItem.title}")
    }

    fun createOneTapVideo(selectedIds: List<String>, styleName: String) {
        val count = selectedIds.size.coerceAtLeast(1)
        val reel = MediaItem(
            title = "OneTap_${styleName.replace(" ", "")}_${System.currentTimeMillis().toString().takeLast(3)}.mp4",
            type = MediaType.VIDEO,
            timestampLabel = "One-Tap Reel ($count clips) • ${nowTime()}",
            durationLabel = formatDuration(count * 5),
            isCollected = true
        )
        _album.value = listOf(reel) + _album.value
        showBanner("One-Tap Video \"$styleName\" rendered to Album!")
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
        showBanner("Joined Chat Room ${_activeRoomId.value}")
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
        audioEngine.stop()
        hubServer.stop()
        bleManager.disconnect()
        tts?.shutdown()
    }
}
