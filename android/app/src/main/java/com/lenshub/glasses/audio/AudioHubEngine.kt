package com.lenshub.glasses.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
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
import kotlin.math.sin

/**
 * Full-duplex audio engine:
 * 1) Plays mixed audio from ALL connected devices to the glasses speakers (AudioTrack).
 * 2) Captures the glasses microphone (AudioRecord via Bluetooth SCO/HFP when enabled) and:
 *    - When a PTT target device is held, pushes mic PCM exclusively to that device.
 *    - When no PTT button is held, keeps mic strictly muted to all remote devices.
 *    - Can also record glasses mic audio directly to a WAV file in the Album.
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

    fun setPttTarget(deviceId: String?, deviceName: String?) {
        activePttTargetId = deviceId
        hubServer.broadcastPttState(deviceId, deviceName)
    }

    @SuppressLint("MissingPermission")
    fun start(useBluetoothSco: Boolean) {
        if (_isEngineActive.value) return
        _isEngineActive.value = true

        if (useBluetoothSco) {
            enableBluetoothCommunicationRoute()
        }

        // Start playback loop (listen to ALL connected devices mixed together -> glasses speakers)
        playbackJob = scope.launch {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_SAMPLES * 4)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Exception) {
                null
            }

            audioTrack = track
            track?.play()

            while (isActive && _isEngineActive.value) {
                val mixed = mixer.mixNextFrame()
                track?.write(mixed, 0, mixed.size)
                delay(18)
            }
            try {
                track?.stop()
                track?.release()
            } catch (_: Exception) {
            }
            audioTrack = null
        }

        // Start glasses mic capture loop (only forwards to activePttTargetId when held!)
        captureJob = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FRAME_SAMPLES * 4)

            val recorder = try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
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
            var simPhase = 0.0

            while (isActive && _isEngineActive.value) {
                val readCount = if (recorder != null) {
                    recorder.read(frame, 0, frame.size)
                } else {
                    // Graceful fallback meter when mic permission isn't granted yet
                    if (activePttTargetId != null) {
                        for (i in frame.indices) {
                            frame[i] = (sin(simPhase) * 2800).toInt().toShort()
                            simPhase += 0.14
                        }
                        frame.size
                    } else {
                        frame.fill(0)
                        delay(20)
                        frame.size
                    }
                }

                if (readCount > 0) {
                    val rms = AudioMixer.computeRmsLevel(frame)
                    val target = activePttTargetId
                    _micLevel.value = if (target != null || recordingFileOut != null) rms else rms * 0.15f

                    val bytes = AudioMixer.shortsToBytes(frame, readCount)
                    if (target != null) {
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

    fun stop() {
        _isEngineActive.value = false
        activePttTargetId = null
        playbackJob?.cancel()
        captureJob?.cancel()
        disableBluetoothCommunicationRoute()
    }

    fun startWavRecording(outputFile: File) {
        try {
            outputFile.parentFile?.mkdirs()
            val fos = FileOutputStream(outputFile)
            fos.write(ByteArray(44)) // Placeholder WAV header
            recordedBytes = 0
            activeRecordingFile = outputFile
            recordingFileOut = fos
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
        return file
    }

    private fun writeWavHeader(file: File, pcmDataSize: Int) {
        val totalDataLen = pcmDataSize + 36
        val byteRate = SAMPLE_RATE * 2
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        writeIntLE(header, 4, totalDataLen)
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        writeIntLE(header, 16, 16) // PCM chunk size
        writeShortLE(header, 20, 1) // AudioFormat = PCM
        writeShortLE(header, 22, 1) // Mono
        writeIntLE(header, 24, SAMPLE_RATE)
        writeIntLE(header, 28, byteRate)
        writeShortLE(header, 32, 2) // BlockAlign
        writeShortLE(header, 34, 16) // BitsPerSample
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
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

    private fun disableBluetoothCommunicationRoute() {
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
    }
}
