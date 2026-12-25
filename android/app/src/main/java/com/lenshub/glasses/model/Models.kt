package com.lenshub.glasses.model

import java.util.UUID

enum class DeviceCategory(val label: String) {
    PC_LAPTOP("PC / Laptop"),
    PHONE_TABLET("Phone / Tablet"),
    AI_GLASSES("AI Glasses"),
    RADIO_BT("Radio / BT Bridge")
}

data class ConnectedDevice(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val category: DeviceCategory,
    val ipAddress: String = "Local",
    val isOnline: Boolean = true,
    val isListening: Boolean = true,
    val volume: Float = 0.85f,
    val isMuted: Boolean = false,
    val isReceivingAudio: Boolean = false,
    val audioLevel: Float = 0f,
    val isSimulated: Boolean = false
)

data class GlassesState(
    val deviceName: String = "M08T_F2B7",
    val macAddress: String = "F2:B7:08:4A:19:C2",
    val isConnected: Boolean = false,
    val isDemoMode: Boolean = true,
    val batteryPercent: Int = 59,
    val rssi: Int = -54,
    val storageUsedMb: Int = 640,
    val storageTotalMb: Int = 4096,
    val isRecordingVideo: Boolean = false,
    val isRecordingAudio: Boolean = false,
    val recordingSeconds: Int = 0,
    val wakeWordEnabled: Boolean = true,
    val wakePhrase: String = "Hey Lens",
    val wearDetectionEnabled: Boolean = true,
    val wifiSyncActive: Boolean = false
)

data class BleScanItem(
    val name: String,
    val address: String,
    val rssi: Int
)

data class BleProtocolConfig(
    val commandServiceUuid: String = "0000fff0-0000-1000-8000-00805f9b34fb",
    val commandCharUuid: String = "0000fff1-0000-1000-8000-00805f9b34fb",
    val notifyCharUuid: String = "0000fff2-0000-1000-8000-00805f9b34fb",
    val takePhotoHex: String = "AA 01 01 00 55",
    val toggleVideoHex: String = "AA 01 02 00 55",
    val toggleAudioHex: String = "AA 01 03 00 55",
    val wifiSyncHex: String = "AA 02 01 00 55"
)

enum class MediaType(val label: String) {
    PICTURE("Picture"),
    VIDEO("Video"),
    RECORDING("Recording")
}

data class MediaItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val type: MediaType,
    val timestampLabel: String,
    val durationLabel: String? = null,
    val isCollected: Boolean = false,
    val filePath: String? = null,
    val comicStyled: Boolean = false,
    val aiCaption: String? = null
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestamp: String,
    val attachmentLabel: String? = null
)

enum class AiProvider(val label: String, val defaultModel: String) {
    GEMINI("Google Gemini", "gemini-2.5-flash"),
    OPENAI("OpenAI", "gpt-4o-mini"),
    OFFLINE("Offline Demo Mode", "local-fallback")
}

data class TouchpadConfig(
    val singleTap: String = "Play / Pause Media",
    val doubleTap: String = "Take Photo",
    val tripleTap: String = "Next Track",
    val longPress: String = "Push-to-Talk (Selected Device)",
    val swipeForward: String = "Volume Up",
    val swipeBackward: String = "Volume Down"
)

data class TranslationEntry(
    val id: String = UUID.randomUUID().toString(),
    val sourceLang: String,
    val targetLang: String,
    val sourceText: String,
    val translatedText: String,
    val timestamp: String
)

data class AppSettings(
    val darkAppearance: Boolean = false,
    val aiProvider: AiProvider = AiProvider.GEMINI,
    val apiKey: String = "",
    val modelName: String = "gemini-2.5-flash",
    val hubPort: Int = 8765,
    val bluetoothScoRouting: Boolean = true,
    val pttHapticFeedback: Boolean = true,
    val volumeDownAsPtt: Boolean = true,
    val bleProtocol: BleProtocolConfig = BleProtocolConfig()
)
