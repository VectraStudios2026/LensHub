package com.lenshub.glasses.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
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
import kotlin.math.PI
import kotlin.math.sin

data class AudioPlaybackState(
    val activeItemId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val error: String? = null
)

/**
 * Real Android MediaPlayer wrapper with explicit AudioFocus + Bluetooth A2DP routing
 * so Library audio playback ALWAYS routes cleanly to connected M08T glasses.
 */
class MediaPlaybackManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var mediaPlayer: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var progressJob: Job? = null

    private val _playback = MutableStateFlow(AudioPlaybackState())
    val playback: StateFlow<AudioPlaybackState> = _playback.asStateFlow()

    fun togglePlayAudio(itemId: String, filePath: String?) {
        val current = _playback.value
        if (current.activeItemId == itemId && mediaPlayer != null) {
            if (current.isPlaying) {
                mediaPlayer?.pause()
                _playback.value = current.copy(isPlaying = false)
            } else {
                ensureMediaAudioRouteAndFocus()
                mediaPlayer?.start()
                _playback.value = current.copy(isPlaying = true)
                startProgressLoop()
            }
            return
        }

        stop()
        if (filePath.isNullOrBlank()) {
            _playback.value = AudioPlaybackState(activeItemId = itemId, error = "No audio file attached")
            return
        }

        try {
            ensureMediaAudioRouteAndFocus()

            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                if (filePath.startsWith("content://")) {
                    setDataSource(context, Uri.parse(filePath))
                } else {
                    setDataSource(filePath)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val btA2dp = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                    }
                    if (btA2dp != null) {
                        preferredDevice = btA2dp
                    }
                }
                setVolume(1.0f, 1.0f)
                prepare()
                start()
            }
            mp.setOnCompletionListener {
                _playback.value = _playback.value.copy(isPlaying = false, positionMs = _playback.value.durationMs)
                progressJob?.cancel()
                abandonFocus()
            }
            mediaPlayer = mp
            _playback.value = AudioPlaybackState(
                activeItemId = itemId,
                isPlaying = true,
                positionMs = 0,
                durationMs = mp.duration.coerceAtLeast(1)
            )
            startProgressLoop()
        } catch (e: Exception) {
            _playback.value = AudioPlaybackState(
                activeItemId = itemId,
                isPlaying = false,
                error = "Playback failed: ${e.message ?: "unsupported format"}"
            )
        }
    }

    fun seekTo(ms: Int) {
        val mp = mediaPlayer ?: return
        try {
            mp.seekTo(ms.coerceIn(0, mp.duration.coerceAtLeast(0)))
            _playback.value = _playback.value.copy(positionMs = mp.currentPosition)
        } catch (_: Exception) {
        }
    }

    fun stop() {
        progressJob?.cancel()
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        abandonFocus()
        _playback.value = AudioPlaybackState()
    }

    private fun ensureMediaAudioRouteAndFocus() {
        try {
            // Ensure we are NOT stuck in MODE_IN_COMMUNICATION / SCO which silences A2DP
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.stopBluetoothSco()
                @Suppress("DEPRECATION")
                audioManager.isBluetoothScoOn = false
            }
            audioManager.mode = AudioManager.MODE_NORMAL

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setOnAudioFocusChangeListener { }
                    .build()
                focusRequest = req
                audioManager.requestAudioFocus(req)
            }
        } catch (_: Exception) {
        }
    }

    private fun abandonFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                focusRequest = null
            }
        } catch (_: Exception) {
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive && mediaPlayer != null && _playback.value.isPlaying) {
                val mp = mediaPlayer ?: break
                val pos = try { mp.currentPosition } catch (_: Exception) { 0 }
                val dur = try { mp.duration } catch (_: Exception) { 1 }
                _playback.value = _playback.value.copy(positionMs = pos, durationMs = dur.coerceAtLeast(1))
                delay(120)
            }
        }
    }

    fun ensureSamplePhoto(filename: String, title: String, accentHex: Int = 0xFF007AFF.toInt()): File {
        val dir = File(context.filesDir, "photos").apply { mkdirs() }
        val file = File(dir, filename)
        if (file.exists() && file.length() > 100) return file

        val w = 960
        val h = 640
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(accentHex, 0xFF5856D6.toInt(), 0xFF1C1C1E.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 255, 255, 255) }
        c.drawCircle(w * 0.72f, h * 0.28f, 74f, sunPaint)

        val hillPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 28, 28, 30) }
        val path1 = android.graphics.Path().apply {
            moveTo(0f, h * 0.72f)
            lineTo(w * 0.28f, h * 0.44f)
            lineTo(w * 0.56f, h * 0.66f)
            lineTo(w * 0.82f, h * 0.38f)
            lineTo(w.toFloat(), h * 0.58f)
            lineTo(w.toFloat(), h.toFloat())
            lineTo(0f, h.toFloat())
            close()
        }
        c.drawPath(path1, hillPaint1)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 34f
            isFakeBoldText = true
        }
        c.drawText("M08T POV • $title", 48f, h - 56f, textPaint)

        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
        }
        bmp.recycle()
        return file
    }

    fun ensureSampleAudioWav(filename: String): File {
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val file = File(dir, filename)
        if (file.exists() && file.length() > 100) return file

        val sampleRate = 16000
        val seconds = 3
        val totalSamples = sampleRate * seconds
        val pcm = ByteArray(totalSamples * 2)
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.50)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val noteIdx = ((t / 0.75).toInt()).coerceIn(0, notes.lastIndex)
            val localT = t - noteIdx * 0.75
            val env = sin(PI * (localT / 0.75).coerceIn(0.0, 1.0))
            val sample = (sin(2.0 * PI * notes[noteIdx] * t) * 14000.0 * env).toInt().toShort()
            pcm[i * 2] = (sample.toInt() and 0xFF).toByte()
            pcm[i * 2 + 1] = ((sample.toInt() ushr 8) and 0xFF).toByte()
        }

        val dataSize = pcm.size
        val header = ByteArray(44)
        "RIFF".toByteArray().copyInto(header, 0)
        writeIntLE(header, 4, dataSize + 36)
        "WAVE".toByteArray().copyInto(header, 8)
        "fmt ".toByteArray().copyInto(header, 12)
        writeIntLE(header, 16, 16)
        writeShortLE(header, 20, 1)
        writeShortLE(header, 22, 1)
        writeIntLE(header, 24, sampleRate)
        writeIntLE(header, 28, sampleRate * 2)
        writeShortLE(header, 32, 2)
        writeShortLE(header, 34, 16)
        "data".toByteArray().copyInto(header, 36)
        writeIntLE(header, 40, dataSize)

        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(pcm)
        }
        return file
    }

    fun ensureSampleVideoMp4(filename: String): File {
        val dir = File(context.filesDir, "videos").apply { mkdirs() }
        val file = File(dir, filename)
        if (file.exists() && file.length() > 1024) return file
        try {
            context.resources.openRawResource(com.lenshub.glasses.R.raw.sample_pov).use { input ->
                FileOutputStream(file).use { output -> input.copyTo(output) }
            }
        } catch (_: Exception) {
        }
        return file
    }

    fun extractVideoThumbnail(videoPath: String): Bitmap? {
        return try {
            val retriever = android.media.MediaMetadataRetriever()
            retriever.setDataSource(videoPath)
            val frame = retriever.getFrameAtTime(500_000L)
            retriever.release()
            frame
        } catch (_: Exception) {
            null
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
