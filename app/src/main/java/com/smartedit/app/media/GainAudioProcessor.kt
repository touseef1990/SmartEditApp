package com.smartedit.app.media

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Real (not cosmetic) per-clip audio gain, used by [VideoExporter] to honor
 * the volume the user set for a clip (Part 14 — Audio volume) during the
 * actual render, not just in a UI label. Multiplies every 16-bit PCM sample
 * by [gain] and clips to the valid range to avoid wraparound artifacts.
 *
 * `gain` is linear (1.0 = unity, 0.0 = silence, >1.0 = amplify). Callers
 * that expose volume as 0..100% or dB should convert before constructing.
 */
class GainAudioProcessor(@Volatile var gain: Float) : BaseAudioProcessor() {

    @Throws(AudioProcessor.UnhandledAudioFormatException::class)
    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        // Pass-through format: we only scale sample amplitude, not layout.
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        outputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val g = gain
        while (inputBuffer.hasRemaining()) {
            val sample = inputBuffer.short.toInt()
            val scaled = (sample * g).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            outputBuffer.putShort(scaled.toShort())
        }
        outputBuffer.flip()
    }
}
