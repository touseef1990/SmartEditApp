package com.smartedit.app.media

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Decodes the real audio samples of a file and reduces them to one RMS
 * amplitude value per bucket, for drawing an actual waveform (Part 3 —
 * not a random/generated squiggle).
 */
object WaveformExtractor {

    /** @param bucketsPerSecond resolution of the resulting waveform. */
    suspend fun extract(context: Context, uri: Uri, bucketsPerSecond: Int = 20): FloatArray =
        withContext(Dispatchers.Default) {
            val extractor = MediaExtractor()
            extractor.setDataSource(context, uri, null)

            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) {
                extractor.release()
                return@withContext FloatArray(0)
            }
            extractor.selectTrack(audioTrackIndex)

            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val samplesPerBucket = (sampleRate * channels) / bucketsPerSecond.coerceAtLeast(1)

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val buckets = ArrayList<Float>()
            var sumSquares = 0.0
            var countInBucket = 0

            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEOS = false
            var sawOutputEOS = false

            while (!sawOutputEOS) {
                if (!sawInputEOS) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inIndex)!!
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEOS = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                if (outIndex >= 0) {
                    val outputBuffer = codec.getOutputBuffer(outIndex)!!
                    outputBuffer.order(ByteOrder.LITTLE_ENDIAN)
                    val shortBuffer = outputBuffer.asShortBuffer()
                    var i = 0
                    while (i < shortBuffer.remaining()) {
                        val sample = shortBuffer.get(i) / 32768.0
                        sumSquares += sample * sample
                        countInBucket++
                        if (countInBucket >= samplesPerBucket) {
                            buckets.add(sqrt(sumSquares / countInBucket).toFloat())
                            sumSquares = 0.0
                            countInBucket = 0
                        }
                        i++
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        sawOutputEOS = true
                    }
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    // format now known precisely; not needed for RMS calc
                }
            }
            if (countInBucket > 0) buckets.add(sqrt(sumSquares / countInBucket).toFloat())

            codec.stop()
            codec.release()
            extractor.release()

            buckets.toFloatArray()
        }
}
