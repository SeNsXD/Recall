package com.recall.app.experimental.echowake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.sin

/**
 * Unit tests for [ClapDetector].
 *
 * Verifies:
 * - Successful double-clap detection within the timing window
 * - Rejection of single claps
 * - Rejection of claps spaced too far apart (> detection window)
 * - Rejection of echo / reverberation impulses (< minimum refractory period)
 * - Rejection of sustained speech / music tones
 * - Rejection of low-frequency thumps / rumbles
 * - Proper cooldown enforcement
 */
class ClapDetectorTest {

    private lateinit var detector: ClapDetector
    private var firstClapCount = 0
    private var doubleClapCount = 0

    @Before
    fun setUp() {
        firstClapCount = 0
        doubleClapCount = 0

        detector = ClapDetector(
            sensitivity = ClapSensitivity.MEDIUM,
            detectionWindowMs = 650L,
            cooldownMs = 3000L,
            onFirstClapDetected = { firstClapCount++ },
            onDoubleClapDetected = { doubleClapCount++ }
        )
    }

    /**
     * Generates a synthetic acoustic clap burst.
     * Peak impulse lasting ~20 ms at ~2.5 kHz with rapid decay.
     */
    private fun generateClapSamples(durationMs: Int = 30, peakAmp: Short = 20000): ShortArray {
        val sampleCount = (ClapDetector.SAMPLE_RATE * durationMs) / 1000
        val samples = ShortArray(sampleCount)
        val freq = 2500.0 // 2.5 kHz burst

        for (i in 0 until sampleCount) {
            val t = i.toDouble() / ClapDetector.SAMPLE_RATE
            // Exponential decay envelope
            val envelope = kotlin.math.exp(-i.toDouble() / (sampleCount * 0.25))
            val wave = sin(2.0 * Math.PI * freq * t)
            samples[i] = (peakAmp * envelope * wave).toInt().toShort()
        }
        return samples
    }

    /**
     * Generates silence / low ambient noise.
     */
    private fun generateSilence(durationMs: Int): ShortArray {
        val sampleCount = (ClapDetector.SAMPLE_RATE * durationMs) / 1000
        return ShortArray(sampleCount) { 30 } // Very low room noise floor
    }

    /**
     * Generates a sustained tone (e.g. human voice or music) with no rapid decay.
     */
    private fun generateSustainedTone(durationMs: Int, freq: Double = 1000.0, amp: Short = 15000): ShortArray {
        val sampleCount = (ClapDetector.SAMPLE_RATE * durationMs) / 1000
        val samples = ShortArray(sampleCount)
        for (i in 0 until sampleCount) {
            val t = i.toDouble() / ClapDetector.SAMPLE_RATE
            samples[i] = (amp * sin(2.0 * Math.PI * freq * t)).toInt().toShort()
        }
        return samples
    }

    /**
     * Generates a low-frequency thump (e.g. table bump or footstep) at 100 Hz.
     */
    private fun generateLowFrequencyThump(durationMs: Int = 40, amp: Short = 25000): ShortArray {
        val sampleCount = (ClapDetector.SAMPLE_RATE * durationMs) / 1000
        val samples = ShortArray(sampleCount)
        for (i in 0 until sampleCount) {
            val t = i.toDouble() / ClapDetector.SAMPLE_RATE
            val envelope = kotlin.math.exp(-i.toDouble() / (sampleCount * 0.5))
            samples[i] = (amp * envelope * sin(2.0 * Math.PI * 100.0 * t)).toInt().toShort()
        }
        return samples
    }

    @Test
    fun testValidDoubleClapDetected() {
        var currentTime = 10000L

        // Feed initial ambient silence so baseline stabilizes
        val silence = generateSilence(100)
        detector.processSamples(silence, silence.size, currentTime)
        currentTime += 100L

        // Clap 1
        val clap1 = generateClapSamples(durationMs = 25, peakAmp = 18000)
        detector.processSamples(clap1, clap1.size, currentTime)
        currentTime += 25L

        // Intermediate gap (300 ms silence)
        val gap = generateSilence(300)
        detector.processSamples(gap, gap.size, currentTime)
        currentTime += 300L

        // Clap 2
        val clap2 = generateClapSamples(durationMs = 25, peakAmp = 18000)
        detector.processSamples(clap2, clap2.size, currentTime)
        currentTime += 25L

        // Post-clap silence
        val post = generateSilence(50)
        detector.processSamples(post, post.size, currentTime)

        assertEquals("First clap should be registered", 1, firstClapCount)
        assertEquals("Double clap should be triggered", 1, doubleClapCount)
    }

    @Test
    fun testSingleClapDoesNotTriggerDoubleClap() {
        var currentTime = 10000L

        val silence = generateSilence(100)
        detector.processSamples(silence, silence.size, currentTime)
        currentTime += 100L

        // Single clap
        val clap = generateClapSamples(durationMs = 25, peakAmp = 18000)
        detector.processSamples(clap, clap.size, currentTime)
        currentTime += 25L

        // Silence exceeding detection window (800 ms)
        val longSilence = generateSilence(800)
        detector.processSamples(longSilence, longSilence.size, currentTime)

        assertEquals("First clap was registered", 1, firstClapCount)
        assertEquals("Double clap must NOT trigger for single clap", 0, doubleClapCount)
    }

    @Test
    fun testClapsTooFarApartDoNotTrigger() {
        var currentTime = 10000L

        val silence = generateSilence(100)
        detector.processSamples(silence, silence.size, currentTime)
        currentTime += 100L

        // Clap 1
        val clap1 = generateClapSamples(durationMs = 25, peakAmp = 18000)
        detector.processSamples(clap1, clap1.size, currentTime)
        currentTime += 25L

        // Gap of 1200 ms (detection window is 650 ms)
        val longGap = generateSilence(1200)
        detector.processSamples(longGap, longGap.size, currentTime)
        currentTime += 1200L

        // Clap 2
        val clap2 = generateClapSamples(durationMs = 25, peakAmp = 18000)
        detector.processSamples(clap2, clap2.size, currentTime)
        currentTime += 25L

        // Post silence
        val post = generateSilence(50)
        detector.processSamples(post, post.size, currentTime)

        // The second clap arrived after window timeout, so it acts as a new first clap
        assertEquals("Double clap must NOT trigger when gap exceeds window", 0, doubleClapCount)
    }

    @Test
    fun testReverberationOrTooFastImpulsesRejected() {
        var currentTime = 10000L

        val silence = generateSilence(100)
        detector.processSamples(silence, silence.size, currentTime)
        currentTime += 100L

        // Clap 1
        val clap1 = generateClapSamples(durationMs = 25, peakAmp = 18000)
        detector.processSamples(clap1, clap1.size, currentTime)
        currentTime += 25L

        // Only 50 ms gap (less than MIN_INTER_CLAP_INTERVAL_MS = 140ms)
        val tinyGap = generateSilence(50)
        detector.processSamples(tinyGap, tinyGap.size, currentTime)
        currentTime += 50L

        // Secondary impulse (echo/reverberation)
        val echo = generateClapSamples(durationMs = 20, peakAmp = 14000)
        detector.processSamples(echo, echo.size, currentTime)
        currentTime += 20L

        // Gap to finish window
        val end = generateSilence(700)
        detector.processSamples(end, end.size, currentTime)

        assertEquals("Echo/reverberation must not trigger double clap", 0, doubleClapCount)
    }

    @Test
    fun testSustainedNoiseRejected() {
        var currentTime = 10000L

        val silence = generateSilence(100)
        detector.processSamples(silence, silence.size, currentTime)
        currentTime += 100L

        // Sustained loud voice/whistle (150 ms)
        val speech = generateSustainedTone(durationMs = 150, freq = 2000.0, amp = 18000)
        detector.processSamples(speech, speech.size, currentTime)
        currentTime += 150L

        val post = generateSilence(300)
        detector.processSamples(post, post.size, currentTime)

        assertEquals("Sustained noise must not trigger clap detection", 0, firstClapCount)
        assertEquals(0, doubleClapCount)
    }

    @Test
    fun testLowFrequencyThumpRejected() {
        var currentTime = 10000L

        val silence = generateSilence(100)
        detector.processSamples(silence, silence.size, currentTime)
        currentTime += 100L

        // Low frequency table thump (100 Hz)
        val thump = generateLowFrequencyThump(durationMs = 40, amp = 25000)
        detector.processSamples(thump, thump.size, currentTime)
        currentTime += 40L

        val post = generateSilence(300)
        detector.processSamples(post, post.size, currentTime)

        assertEquals("Low-frequency thumps must be rejected by high-pass filter", 0, firstClapCount)
        assertEquals(0, doubleClapCount)
    }

    @Test
    fun testCooldownPreventsRepeatedTriggering() {
        var currentTime = 10000L

        // Trigger valid double clap
        val silence = generateSilence(100)
        detector.processSamples(silence, silence.size, currentTime)
        currentTime += 100L

        val clap1 = generateClapSamples(25, 18000)
        detector.processSamples(clap1, clap1.size, currentTime)
        currentTime += 25L

        val gap = generateSilence(300)
        detector.processSamples(gap, gap.size, currentTime)
        currentTime += 300L

        val clap2 = generateClapSamples(25, 18000)
        detector.processSamples(clap2, clap2.size, currentTime)
        currentTime += 25L

        assertEquals("Double clap triggered", 1, doubleClapCount)

        // Now during cooldown (cooldown is 3000 ms, advance only 1000 ms)
        val cooldownSilence = generateSilence(1000)
        detector.processSamples(cooldownSilence, cooldownSilence.size, currentTime)
        currentTime += 1000L

        // Attempt another clap during cooldown
        val clapDuringCooldown = generateClapSamples(25, 18000)
        detector.processSamples(clapDuringCooldown, clapDuringCooldown.size, currentTime)
        currentTime += 25L

        val gap2 = generateSilence(300)
        detector.processSamples(gap2, gap2.size, currentTime)
        currentTime += 300L

        val clap2DuringCooldown = generateClapSamples(25, 18000)
        detector.processSamples(clap2DuringCooldown, clap2DuringCooldown.size, currentTime)
        currentTime += 25L

        assertEquals("Double clap count should still be 1 during cooldown", 1, doubleClapCount)
    }
}
