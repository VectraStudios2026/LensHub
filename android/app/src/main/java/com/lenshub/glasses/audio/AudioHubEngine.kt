package com.lenshub.glasses.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import com.lenshub.glasses.hub.MultiDeviceHubServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.math.PI
import kotlin.math.sin

/**
 * Full-duplex audio engine designed for Bluetooth AI Glasses (M08T):
 *
 * KEY DESIGN FIX:
 * - Keeps Android in AudioManager.MODE_NORMAL by default so Bluetooth A2DP stereo playback
 *   (MediaPlayer, VideoView, TTS, and Listen-All AudioTrack) stays connected to the glasses!
 * - Only writes to AudioTrack when remote devices are actually sending audio (never holds a
 *   silent VOICE_COMMUNICATION stream that breaks A2DP on Samsung/Android).
 * - Only activates Bluetooth SCO / MODE_IN_COMMUNICATION ON DEMAND while Push-to-Talk is held
 *   or while recording a voice memo, and immediately restores MODE_NORMAL when released!
 */
class AudioHubEngine(
    private val context: Context,
    val mixer: AudioMixer,
    private val hubServer: MultiDeviceHubServer
) {
    companion object {
        const val SAMPLE_RATE = 16000
        const val FRAME_SAMPLES = 320 // 20ms @ 16kHz
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var playbackJob: Job? = null
    private var captureJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var audioRecord: AudioRecord? = null

    @Volatile
    private var useBluetoothScoForMic: Boolean = true

    @Volatile
    private var activePttTargetId: String? = null

    @Volatile
    private var recordingFileOut: FileOutputStream? = null
    private var activeRecordingFile: File? = null
    private var recordedBytes: Int = 0

    private val _isEngineActive = MutableStateFlow(false)
    val isEngineActive: StateFlow<Boolean> = _isEngineActive.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _bluetoothMicRouted = MutableStateFlow(false)
    val bluetoothMicRouted: StateFlow<Boolean> = _bluetoothMicRouted.asStateFlow()

    private val _activeAudioOutputName = MutableStateFlow("Phone Speaker")
    val activeAudioOutputName: StateFlow<String> = _activeAudioOutputName.asStateFlow()

    private val _isBluetoothAudioConnected = MutableStateFlow(false)
    val isBluetoothAudioConnected: StateFlow<Boolean> = _isBluetoothAudioConnected.asStateFlow()

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshAudioRouteInfo()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshAudioRouteInfo()
        }
    }

    init {
        try {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, null)
        } catch (_: Exception) {
        }
        refreshAudioRouteInfo()
    }

    fun refreshAudioRouteInfo() {
        try {
            val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val btA2dp = outputs.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
            }
            val btSco = outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
            val chosen = btA2dp ?: btSco
            if (chosen != null) {
                val product = chosen.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth Glasses"
                val modeTag = if (chosen.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) "BT Call" else "BT Audio"
                _activeAudioOutputName.value = "$product ($modeTag)"
                _isBluetoothAudioConnected.value = true
            } else {
                _activeAudioOutputName.value = "Phone Speaker"
                _isBluetoothAudioConnected.value = false
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Plays a crisp 0.45s verification chime directly over USAGE_MEDIA (Bluetooth A2DP)
     * so the user can immediately verify sound is reaching their M08T glasses.
     */
    fun playTestChimeToGlasses() {
        scope.launch {
            restoreNormalMediaMode()
            val sr = 24000
            val count = (sr * 0.45).toInt()
            val samples = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sr
                val freq = if (t < 0.22) 659.25 else 880.0
                val env = sin(PI * ((t % 0.22) / 0.22).coerceIn(0.0, 1.0))
                samples[i] = (sin(2.0 * PI * freq * t) * 14000.0 * env).toInt().toShort()
            }
            val track = buildMediaAudioTrack(sr, samples.size * 2) ?: return@launch
            try {
                track.play()
                track.write(samples, 0, samples.size)
                delay(500)
                track.stop()
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    fun setPttTarget(deviceId: String?, deviceName: String?) {
        activePttTargetId = deviceId
        hubServer.broadcastPttState(deviceId, deviceName)
        if (deviceId != null) {
            if (useBluetoothScoForMic) {
                enableBluetoothCommunicationRoute()
            }
            ensureCaptureRunning()
        } else {
            if (recordingFileOut == null) {
                stopCaptureAndRestoreMedia()
            }
        }
    }

    fun start(useBluetoothSco: Boolean) {
        useBluetoothScoForMic = useBluetoothSco
        if (_isEngineActive.value) return
        _isEngineActive.value = true

        // Always start in MODE_NORMAL so Bluetooth A2DP audio stays connected to glasses!
        restoreNormalMediaMode()
        refreshAudioRouteInfo()

        // Playback loop: ONLY writes to USAGE_MEDIA AudioTrack when remote devices send audio
        playbackJob = scope.launch {
            while (isActive && _isEngineActive.value) {
                if (!mixer.hasPendingAudio()) {
                    delay(35)
                    continue
                }
                val track = audioTrack ?: buildMediaAudioTrack(SAMPLE_RATE, FRAME_SAMPLES * 8)?.also {
                    it.play()
                    audioTrack = it
                }
                val mixed = mixer.mixNextFrame()
                track?.write(mixed, 0, mixed.size)
                delay(18)
            }
            releaseAudioTrack()
        }
    }

    fun stop() {
        _isEngineActive.value = false
        activePttTargetId = null
        playbackJob?.cancel()
        stopCaptureAndRestoreMedia()
        releaseAudioTrack()
    }

    fun startWavRecording(outputFile: File) {
        try {
            outputFile.parentFile?.mkdirs()
            val fos = FileOutputStream(outputFile)
            fos.write(ByteArray(44))
            recordedBytes = 0
            activeRecordingFile = outputFile
            recordingFileOut = fos
            if (useBluetoothScoForMic) {
                enableBluetoothCommunicationRoute()
            }
            ensureCaptureRunning()
        } catch (_: Exception) {
        }
    }

    fun stopWavRecording(): File? {
        val fos = recordingFileOut ?: return null
        val file = activeRecordingFile
        recordingFileOut = null
        activeRecordingFile = null
        try {
            fos.flush()
            fos.close()
            if (file != null) {
                writeWavHeader(file, recordedBytes)
            }
        } catch (_: Exception) {
        }
        if (activePttTargetId == null) {
            stopCaptureAndRestoreMedia()
        }
        return file
    }

    @SuppressLint("MissingPermission")
    private fun ensureCaptureRunning() {
        if (captureJob?.isActive == true) return
        captureJob = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_SAMPLES * 4)

            val source = if (useBluetoothScoForMic) {
                MediaRecorder.AudioSource.VOICE_COMMUNICATION
            } else {
                MediaRecorder.AudioSource.MIC
            }

            val recorder = try {
                AudioRecord(
                    source,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                ).takeIf { it.state == AudioRecord.STATE_INITIALIZED }
            } catch (_: Exception) {
                null
            }

            audioRecord = recorder
            recorder?.startRecording()
            val frame = ShortArray(FRAME_SAMPLES)

            while (isActive && (activePttTargetId != null || recordingFileOut != null)) {
                val readCount = if (recorder != null) {
                    recorder.read(frame, 0, frame.size)
                } else {
                    frame.fill(0)
                    delay(20)
                    frame.size
                }

                if (readCount > 0) {
                    val rms = AudioMixer.computeRmsLevel(frame)
                    _micLevel.value = rms
                    val bytes = AudioMixer.shortsToBytes(frame, readCount)
                    activePttTargetId?.let { target ->
                        hubServer.sendPttAudio(target, bytes)
                    }
                    recordingFileOut?.let { out ->
                        try {
                            out.write(bytes)
                            recordedBytes += bytes.size
                        } catch (_: Exception) {
                        }
                    }
                }
            }

            try {
                recorder?.stop()
                recorder?.release()
            } catch (_: Exception) {
            }
            audioRecord = null
            _micLevel.value = 0f
        }
    }

    private fun stopCaptureAndRestoreMedia() {
        captureJob?.cancel()
        captureJob = null
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null
        _micLevel.value = 0f
        restoreNormalMediaMode()
    }

    private fun buildMediaAudioTrack(sampleRate: Int, bufferBytes: Int): AudioTrack? {
        return try {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(bufferBytes)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            // Explicitly prefer connected Bluetooth A2DP glasses if available
            val btA2dp = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            }
            if (btA2dp != null) {
                track.preferredDevice = btA2dp
            }
            track
        } catch (_: Exception) {
            null
        }
    }

    private fun releaseAudioTrack() {
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null
    }

    private fun enableBluetoothCommunicationRoute() {
        try {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val btDevice = audioManager.availableCommunicationDevices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
                if (btDevice != null) {
                    _bluetoothMicRouted.value = audioManager.setCommunicationDevice(btDevice)
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.startBluetoothSco()
                @Suppress("DEPRECATION")
                audioManager.isBluetoothScoOn = true
                _bluetoothMicRouted.value = true
            }
        } catch (_: Exception) {
            _bluetoothMicRouted.value = false
        }
    }

    fun restoreNormalMediaMode() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.stopBluetoothSco()
                @Suppress("DEPRECATION")
                audioManager.isBluetoothScoOn = false
            }
            audioManager.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {
        }
        _bluetoothMicRouted.value = false
        refreshAudioRouteInfo()
    }

    private fun writeWavHeader(file: File, pcmDataSize: Int) {
        val totalDataLen = pcmDataSize + 36
        val byteRate = SAMPLE_RATE * 2
        val header = ByteArray(44)
        "RIFF".toByteArray().copyInto(header, 0)
        writeIntLE(header, 4, totalDataLen)
        "WAVE".toByteArray().copyInto(header, 8)
        "fmt ".toByteArray().copyInto(header, 12)
        writeIntLE(header, 16, 16)
        writeShortLE(header, 20, 1)
        writeShortLE(header, 22, 1)
        writeIntLE(header, 24, SAMPLE_RATE)
        writeIntLE(header, 28, byteRate)
        writeShortLE(header, 32, 2)
        writeShortLE(header, 34, 16)
        "data".toByteArray().copyInto(header, 36)
        writeIntLE(header, 40, pcmDataSize)
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(0)
            raf.write(header)
        }
    }

    private fun writeIntLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }

    private fun writeShortLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }
}
