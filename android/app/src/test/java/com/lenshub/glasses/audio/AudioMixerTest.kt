package com.lenshub.glasses.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioMixerTest {

    @Test
    fun mixesMultipleUnmutedDevicesSimultaneously() {
        val mixer = AudioMixer(frameSamples = 4)
        mixer.updateChannel("pc", volume = 1.0f, muted = false)
        mixer.updateChannel("phone", volume = 0.5f, muted = false)

        val pcFrame = shortArrayOf(1000, 2000, -1000, 0)
        val phoneFrame = shortArrayOf(2000, 1000, 2000, 4000)

        mixer.submitPcm16("pc", AudioMixer.shortsToBytes(pcFrame))
        mixer.submitPcm16("phone", AudioMixer.shortsToBytes(phoneFrame))

        val mixed = mixer.mixNextFrame()
        assertEquals(2000.toShort(), mixed[0])
        assertEquals(2500.toShort(), mixed[1])
        assertEquals(0.toShort(), mixed[2])
        assertEquals(2000.toShort(), mixed[3])
    }

    @Test
    fun mutedChannelIsExcludedWhileOthersContinuePlaying() {
        val mixer = AudioMixer(frameSamples = 4)
        mixer.updateChannel("pc", volume = 1.0f, muted = true)
        mixer.updateChannel("radio", volume = 1.0f, muted = false)

        mixer.submitPcm16("pc", AudioMixer.shortsToBytes(shortArrayOf(5000, 5000, 5000, 5000)))
        mixer.submitPcm16("radio", AudioMixer.shortsToBytes(shortArrayOf(1200, -1200, 600, -600)))

        val mixed = mixer.mixNextFrame()
        assertEquals(1200.toShort(), mixed[0])
        assertEquals((-1200).toShort(), mixed[1])
        assertEquals(0f, mixer.getDeviceLevel("pc"), 0.001f)
    }

    @Test
    fun clampsLoudSignalsWithoutOverflowWrap() {
        val mixer = AudioMixer(frameSamples = 2)
        mixer.updateChannel("a", volume = 1.0f, muted = false)
        mixer.updateChannel("b", volume = 1.0f, muted = false)

        mixer.submitPcm16("a", AudioMixer.shortsToBytes(shortArrayOf(30000, -30000)))
        mixer.submitPcm16("b", AudioMixer.shortsToBytes(shortArrayOf(30000, -30000)))

        val mixed = mixer.mixNextFrame()
        assertEquals(Short.MAX_VALUE, mixed[0])
        assertEquals(Short.MIN_VALUE, mixed[1])
        assertTrue(AudioMixer.computePeakLevel(mixed) >= 0.99f)
    }
}
