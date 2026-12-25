package com.lenshub.glasses.audio

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Real-time 16-bit PCM multi-channel audio mixer.
 * Combines incoming audio frames from all connected devices so the glasses wearer
 * listens to every unmuted device simultaneously, with independent per-device volume.
 */
class AudioMixer(val frameSamples: Int = 320) {

    data class ChannelConfig(
        val volume: Float = 0.85f,
        val muted: Boolean = false
    )

    private val queues = ConcurrentHashMap<String, ConcurrentLinkedQueue<ShortArray>>()
    private val configs = ConcurrentHashMap<String, ChannelConfig>()
    private val levels = ConcurrentHashMap<String, Float>()

    fun updateChannel(deviceId: String, volume: Float, muted: Boolean) {
        configs[deviceId] = ChannelConfig(volume.coerceIn(0f, 1.5f), muted)
    }

    fun removeChannel(deviceId: String) {
        queues.remove(deviceId)
        configs.remove(deviceId)
        levels.remove(deviceId)
    }

    fun submitPcm16(deviceId: String, pcmBytes: ByteArray) {
        if (pcmBytes.size < 2) return
        val samples = bytesToShorts(pcmBytes)
        val queue = queues.computeIfAbsent(deviceId) { ConcurrentLinkedQueue() }
        // Prevent unbounded latency buildup (cap at ~200ms = 10 frames)
        while (queue.size > 10) {
            queue.poll()
        }
        queue.offer(samples)
        levels[deviceId] = computeRmsLevel(samples)
    }

    fun getDeviceLevel(deviceId: String): Float = levels[deviceId] ?: 0f

    fun hasPendingAudio(): Boolean = queues.values.any { it.isNotEmpty() }

    /**
     * Pulls one frame from each active device queue and mixes them into a single PCM-16 frame
     * using soft-clamped summation so multiple simultaneous speakers never wrap/clip harshly.
     */
    fun mixNextFrame(): ShortArray {
        val acc = IntArray(frameSamples)
        var anyActive = false

        for ((deviceId, queue) in queues) {
            val frame = queue.poll()
            if (frame == null) {
                levels[deviceId] = (levels[deviceId] ?: 0f) * 0.7f
                continue
            }
            val cfg = configs[deviceId] ?: ChannelConfig()
            if (cfg.muted || cfg.volume <= 0.001f) {
                levels[deviceId] = 0f
                continue
            }
            anyActive = true
            val count = min(frameSamples, frame.size)
            for (i in 0 until count) {
                acc[i] += (frame[i] * cfg.volume).toInt()
            }
        }

        val out = ShortArray(frameSamples)
        if (!anyActive) return out

        for (i in 0 until frameSamples) {
            out[i] = acc[i].coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    companion object {
        fun bytesToShorts(bytes: ByteArray): ShortArray {
            val count = bytes.size / 2
            val shorts = ShortArray(count)
            for (i in 0 until count) {
                val lo = bytes[i * 2].toInt() and 0xFF
                val hi = bytes[i * 2 + 1].toInt()
                shorts[i] = ((hi shl 8) or lo).toShort()
            }
            return shorts
        }

        fun shortsToBytes(shorts: ShortArray, count: Int = shorts.size): ByteArray {
            val out = ByteArray(count * 2)
            for (i in 0 until count) {
                val v = shorts[i].toInt()
                out[i * 2] = (v and 0xFF).toByte()
                out[i * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
            }
            return out
        }

        fun computeRmsLevel(samples: ShortArray): Float {
            if (samples.isEmpty()) return 0f
            var sum = 0.0
            for (s in samples) {
                val n = s / 32768.0
                sum += n * n
            }
            val rms = sqrt(sum / samples.size).toFloat()
            return (rms * 3.5f).coerceIn(0f, 1f)
        }

        fun computePeakLevel(samples: ShortArray): Float {
            var peak = 0
            for (s in samples) {
                val a = abs(s.toInt())
                if (a > peak) peak = a
            }
            return (peak / 32768f).coerceIn(0f, 1f)
        }
    }
}
