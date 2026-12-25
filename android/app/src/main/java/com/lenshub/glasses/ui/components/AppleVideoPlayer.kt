package com.lenshub.glasses.ui.components

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Rock-solid TextureView + MediaPlayer video player that renders cleanly inside Compose Dialogs
 * (unlike SurfaceView/VideoView which can show a black screen inside Compose overlays)
 * and routes audio explicitly over Bluetooth A2DP (USAGE_MEDIA) to connected M08T glasses.
 */
@Composable
fun AppleVideoPlayer(
    videoPath: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var durationMs by remember { mutableIntStateOf(1) }
    var positionMs by remember { mutableIntStateOf(0) }
    var aspectRatio by remember { mutableFloatStateOf(16f / 9f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var focusRequest by remember { mutableStateOf<AudioFocusRequest?>(null) }

    // Poll playback position smoothly
    LaunchedEffect(mediaPlayer, isPlaying, isPrepared) {
        while (mediaPlayer != null && isPrepared && isPlaying) {
            try {
                positionMs = mediaPlayer?.currentPosition ?: positionMs
            } catch (_: Exception) {
            }
            delay(120)
        }
    }

    DisposableEffect(videoPath) {
        onDispose {
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            } catch (_: Exception) {
            }
            mediaPlayer = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let {
                    try { audioManager.abandonAudioFocusRequest(it) } catch (_: Exception) {}
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                            try {
                                // Ensure MODE_NORMAL & Bluetooth A2DP media route
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    audioManager.clearCommunicationDevice()
                                } else {
                                    @Suppress("DEPRECATION")
                                    audioManager.stopBluetoothSco()
                                    @Suppress("DEPRECATION")
                                    audioManager.isBluetoothScoOn = false
                                }
                                audioManager.mode = AudioManager.MODE_NORMAL

                                val attrs = AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                    .build()

                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                                        .setAudioAttributes(attrs)
                                        .setOnAudioFocusChangeListener { }
                                        .build()
                                    focusRequest = req
                                    audioManager.requestAudioFocus(req)
                                }

                                val mp = MediaPlayer().apply {
                                    setAudioAttributes(attrs)
                                    setSurface(Surface(st))
                                    if (videoPath.startsWith("content://") || videoPath.startsWith("android.resource://")) {
                                        setDataSource(ctx, Uri.parse(videoPath))
                                    } else {
                                        setDataSource(videoPath)
                                    }
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                        val btA2dp = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
                                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                                                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                                        }
                                        if (btA2dp != null) preferredDevice = btA2dp
                                    }
                                    isLooping = false
                                    setOnVideoSizeChangedListener { _, w, h ->
                                        if (w > 0 && h > 0) {
                                            aspectRatio = (w.toFloat() / h.toFloat()).coerceIn(0.45f, 2.5f)
                                        }
                                    }
                                    setOnPreparedListener { player ->
                                        durationMs = player.duration.coerceAtLeast(1)
                                        isPrepared = true
                                        player.setVolume(1f, 1f)
                                        player.start()
                                        isPlaying = true
                                    }
                                    setOnCompletionListener {
                                        isPlaying = false
                                        positionMs = durationMs
                                    }
                                    setOnErrorListener { _, what, extra ->
                                        errorMsg = "Video decoder error ($what/$extra)"
                                        isPrepared = true
                                        true
                                    }
                                    prepareAsync()
                                }
                                mediaPlayer = mp
                            } catch (e: Exception) {
                                errorMsg = "Unable to play video: ${e.message ?: "unsupported format"}"
                                isPrepared = true
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {}
                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            try {
                                mediaPlayer?.stop()
                                mediaPlayer?.release()
                            } catch (_: Exception) {
                            }
                            mediaPlayer = null
                            return true
                        }
                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .clickable {
                    val mp = mediaPlayer ?: return@clickable
                    if (!isPrepared) return@clickable
                    if (isPlaying) {
                        mp.pause()
                        isPlaying = false
                    } else {
                        if (positionMs >= durationMs - 150) mp.seekTo(0)
                        mp.start()
                        isPlaying = true
                    }
                }
        )

        if (!isPrepared && errorMsg == null) {
            CircularProgressIndicator(color = Color.White)
        }

        if (errorMsg != null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.75f))
                    .padding(20.dp)
            ) {
                Text(errorMsg ?: "", color = Color(0xFFFF453A), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                Text("Try importing an MP4/H.264 video or syncing from M08T Wi-Fi.", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
            }
        }

        // Apple-style Bottom Playback Controls Bar
        if (isPrepared && errorMsg == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(formatVideoTime(positionMs), color = Color.White, fontSize = 11.sp)
                    Slider(
                        value = (positionMs.toFloat() / durationMs.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f),
                        onValueChange = { frac ->
                            val target = (frac * durationMs).toInt()
                            positionMs = target
                            try { mediaPlayer?.seekTo(target) } catch (_: Exception) {}
                        },
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color(0xFF0A84FF),
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        )
                    )
                    Text(formatVideoTime(durationMs), color = Color.White, fontSize = 11.sp)
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        val next = (positionMs - 10_000).coerceAtLeast(0)
                        positionMs = next
                        try { mediaPlayer?.seekTo(next) } catch (_: Exception) {}
                    }) {
                        Icon(Icons.Default.Replay10, contentDescription = "Back 10s", tint = Color.White)
                    }

                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0A84FF))
                            .clickable {
                                val mp = mediaPlayer ?: return@clickable
                                if (isPlaying) {
                                    mp.pause()
                                    isPlaying = false
                                } else {
                                    if (positionMs >= durationMs - 150) mp.seekTo(0)
                                    mp.start()
                                    isPlaying = true
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play or Pause",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    IconButton(onClick = {
                        val next = (positionMs + 10_000).coerceAtMost(durationMs)
                        positionMs = next
                        try { mediaPlayer?.seekTo(next) } catch (_: Exception) {}
                    }) {
                        Icon(Icons.Default.Forward10, contentDescription = "Forward 10s", tint = Color.White)
                    }

                    IconButton(onClick = {
                        isMuted = !isMuted
                        val vol = if (isMuted) 0f else 1f
                        try { mediaPlayer?.setVolume(vol, vol) } catch (_: Exception) {}
                    }) {
                        Icon(
                            if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Mute",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

private fun formatVideoTime(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val m = totalSec / 60
    val s = totalSec % 60
    return String.format(Locale.US, "%d:%02d", m, s)
}
