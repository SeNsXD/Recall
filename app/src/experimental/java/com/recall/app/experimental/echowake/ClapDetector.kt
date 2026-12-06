package com.recall.app.experimental.echowake

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * High-performance, battery-efficient on-device double-clap acoustic impulse detector.
 *
 * Physical Clap Acoustics:
 * 1. Rapid Attack: Rise time < 8 ms with sharp crest factor (peak / RMS >= 2.0).
 * 2. High Frequency Content: Resonates between 1.5 kHz and 4.5 kHz. A 1-pole digital
 *    high-pass filter eliminates low rumble, table bumps, and footsteps.
 * 3. Fast Exponential Decay: Sustained energy (> 60 ms) from human speech or music
 *    is rejected.
 * 4. Two Distinct Impulses: Requires two verified claps separated by a minimum refractory
 *    gap (140 ms) within a configurable detection window (default 650 ms).
 * 5. Cooldown: Prevents duplicate triggers and avoids self-activation when Echo responds.
 *
 * Privacy Guarantee:
 * Audio frames are processed strictly in transient ShortArray buffers in-memory and
 * immediately overwritten. No audio is ever recorded to disk or sent to any network.
 */
class ClapDetector(
    var sensitivity: ClapSensitivity = ClapSensitivity.MEDIUM,
    var detectionWindowMs: Long = EchoWakePreferences.DEFAULT_DETECTION_WINDOW_MS,
    var cooldownMs: Long = EchoWakePreferences.DEFAULT_COOLDOWN_MS,
    var onFirstClapDetected: (() -> Unit)? = null,
    var onDoubleClapDetected: (() -> Unit)? = null,
    var onAudioLevel: ((rms: Float) -> Unit)? = null
) {
    companion object {
        const val SAMPLE_RATE = 16000
        const val FRAME_SIZE = 256 // 16 ms per frame at 16 kHz

        // High-pass filter constant for ~1200 Hz cutoff at 16 kHz:
        // RC = 1 / (2 * pi * 1200) ≈ 0.000132629
        // dt = 1 / 16000 = 0.0000625
        // alpha = RC / (RC + dt) ≈ 0.6796
        private const val HPF_ALPHA = 0.68f

        // Minimum quiet duration after first clap before second clap can be registered (rejects echo)
        private const val MIN_INTER_CLAP_INTERVAL_MS = 140L

        // Maximum duration an impulse can sustain before being classified as sustained noise (speech/whistle)
        private const val MAX_IMPULSE_SUSTAIN_MS = 70L
    }

    private enum class State {
        IDLE,
        AWAITING_SECOND_CLAP,
        COOLDOWN
    }

    private var state = State.IDLE
    private var firstClapTimestamp = 0L
    private var cooldownStartTimestamp = 0L

    // Adaptive noise floor tracking (exponential moving average)
    private var ambientRms = 120.0f

    // High-pass filter memory
    private var prevInputSample = 0.0f
    private var prevFilteredSample = 0.0f

    // Transient impulse tracking for duration validation
    private var impulseStartMs = 0L
    private var impulsePeakRms = 0.0f
    private var impulseActive = false

    // Frame buffer for 16 ms processing chunks
    private val frameBuffer = FloatArray(FRAME_SIZE)
    private var frameBufferPos = 0

    /**
     * Feeds raw 16-bit PCM mono samples from AudioRecord into the detector.
     * This function is non-blocking, allocates no heap memory in the hot loop,
     * and processes audio on the calling thread.
     */
    fun processSamples(samples: ShortArray, count: Int, currentTimeMs: Long = System.currentTimeMillis()) {
        for (i in 0 until count) {
            val raw = samples[i].toFloat()

            // 1-pole high-pass filter: y[n] = alpha * (y[n-1] + x[n] - x[n-1])
            val filtered = HPF_ALPHA * (prevFilteredSample + raw - prevInputSample)
            prevInputSample = raw
            prevFilteredSample = filtered

            frameBuffer[frameBufferPos++] = filtered
            if (frameBufferPos >= FRAME_SIZE) {
                processFrame(frameBuffer, FRAME_SIZE, currentTimeMs)
                frameBufferPos = 0
            }
        }
    }

    private fun processFrame(frame: FloatArray, size: Int, now: Long) {
        // 1. Calculate Peak, RMS energy and Zero-Crossing Rate
        var sumSquares = 0.0
        var peak = 0.0f
        var zeroCrossings = 0

        var prevVal = frame[0]
        for (i in 0 until size) {
            val v = frame[i]
            val absV = abs(v)
            if (absV > peak) peak = absV
            sumSquares += (v * v).toDouble()

            if ((v >= 0f && prevVal < 0f) || (v < 0f && prevVal >= 0f)) {
                zeroCrossings++
            }
            prevVal = v
        }

        val rms = sqrt(sumSquares / size).toFloat()
        val zcr = zeroCrossings.toFloat() / size
        val crestFactor = if (rms > 1.0f) peak / rms else 0.0f

        onAudioLevel?.invoke(rms)

        // 2. Manage Cooldown state
        if (state == State.COOLDOWN) {
            if (now - cooldownStartTimestamp >= cooldownMs) {
                state = State.IDLE
                impulseActive = false
            } else {
                // In cooldown, ignore all audio but adapt ambient floor smoothly
                ambientRms = 0.98f * ambientRms + 0.02f * rms.coerceIn(50f, 2500f)
                return
            }
        }

        // 3. Manage Second Clap Timeout
        if (state == State.AWAITING_SECOND_CLAP) {
            if (now - firstClapTimestamp > detectionWindowMs) {
                // Double-clap window expired without second clap -> revert to IDLE
                state = State.IDLE
                impulseActive = false
            }
        }

        // 4. Acoustic impulse validation:
        // - Peak must exceed preset threshold
        // - RMS must rise sharply over ambient floor (attack)
        // - Crest factor must be sharp (>= 2.0)
        // - ZCR must indicate high frequencies (>= 0.10)
        val meetsPeak = peak >= sensitivity.peakThreshold
        val meetsAttack = rms >= (ambientRms * sensitivity.energyRatio)
        val meetsCrest = crestFactor >= 2.0f
        val meetsZcr = zcr >= 0.10f

        val isImpulse = meetsPeak && meetsAttack && meetsCrest && meetsZcr

        if (isImpulse) {
            if (!impulseActive) {
                // Onset of a new impulse
                impulseActive = true
                impulseStartMs = now
                impulsePeakRms = rms
            } else {
                // Tracking existing impulse peak
                if (rms > impulsePeakRms) impulsePeakRms = rms
                // Check if sound has been sustained for too long (e.g. human voice or shout)
                if (now - impulseStartMs > MAX_IMPULSE_SUSTAIN_MS) {
                    // Sustained loud noise: disqualify this impulse
                    impulseActive = false
                }
            }
        } else {
            if (impulseActive) {
                // The sound has dropped below the threshold.
                // Verify that the impulse duration was short (valid clap burst).
                val duration = now - impulseStartMs
                impulseActive = false

                if (duration <= MAX_IMPULSE_SUSTAIN_MS) {
                    onValidClapImpulse(now)
                }
            }

            // Adapt ambient noise floor slowly when quiet
            if (rms < ambientRms * 1.5f) {
                ambientRms = 0.96f * ambientRms + 0.04f * max(50.0f, rms)
            }
        }
    }

    private fun onValidClapImpulse(timestamp: Long) {
        when (state) {
            State.IDLE -> {
                // First valid clap registered
                firstClapTimestamp = timestamp
                state = State.AWAITING_SECOND_CLAP
                onFirstClapDetected?.invoke()
            }
            State.AWAITING_SECOND_CLAP -> {
                val delta = timestamp - firstClapTimestamp
                if (delta >= MIN_INTER_CLAP_INTERVAL_MS && delta <= detectionWindowMs) {
                    // Valid Double-Clap!
                    state = State.COOLDOWN
                    cooldownStartTimestamp = timestamp
                    onDoubleClapDetected?.invoke()
                } else if (delta < MIN_INTER_CLAP_INTERVAL_MS) {
                    // Too fast: likely room reverberation or echo from clap 1; ignore
                } else {
                    // Timed out: treat this as the new first clap
                    firstClapTimestamp = timestamp
                    onFirstClapDetected?.invoke()
                }
            }
            State.COOLDOWN -> {
                // Ignored during cooldown
            }
        }
    }

    /**
     * Resets the internal state machine and filter registers.
     */
    fun reset() {
        state = State.IDLE
        firstClapTimestamp = 0L
        cooldownStartTimestamp = 0L
        impulseActive = false
        prevInputSample = 0.0f
        prevFilteredSample = 0.0f
        frameBufferPos = 0
        ambientRms = 120.0f
    }
}
