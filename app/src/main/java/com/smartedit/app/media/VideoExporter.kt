package com.smartedit.app.media

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.transformer.Effects
import androidx.media3.common.MediaItem
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.smartedit.core.Track
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.File

sealed class ExportProgress {
    data class Running(val percent: Int) : ExportProgress()
    data class Done(val outputFile: File) : ExportProgress()
    data class Failed(val message: String) : ExportProgress()
}

/**
 * Part 11 — Export. Walks the current video Track and audio Track (the
 * SmartSyncEngine's live state, including every trim/split/delete/reorder
 * the user made) and builds a Media3 Composition that actually concatenates
 * the real clipped source ranges — this is the same non-destructive model
 * from editing turned into a real render, not a re-recording of the preview.
 */
object VideoExporter {

    fun export(
        context: Context,
        video: Track,
        audio: Track,
        clipsById: Map<String, SourceClip>,
        outputFile: File,
        volumeByClip: Map<String, Float> = emptyMap()
    ): Flow<ExportProgress> = callbackFlow {
        val videoItems = video.segments.map { seg ->
            val clip = clipsById[seg.clipId] ?: error("Unknown clip ${seg.clipId}")
            val mediaItem = MediaItem.Builder()
                .setUri(clip.uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs((seg.sourceStart * 1000).toLong())
                        .setEndPositionMs((seg.sourceEnd * 1000).toLong())
                        .build()
                )
                .build()
            EditedMediaItem.Builder(mediaItem).setRemoveAudio(true).build()
        }
        val audioItems = audio.segments.map { seg ->
            val clip = clipsById[seg.clipId] ?: error("Unknown clip ${seg.clipId}")
            val mediaItem = MediaItem.Builder()
                .setUri(clip.uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs((seg.sourceStart * 1000).toLong())
                        .setEndPositionMs((seg.sourceEnd * 1000).toLong())
                        .build()
                )
                .build()
            val gain = volumeByClip[seg.clipId] ?: 1f
            val builder = EditedMediaItem.Builder(mediaItem).setRemoveVideo(true)
            // Real per-clip gain (Part 14 — Audio volume), applied only when
            // non-unity so untouched clips skip the extra decode/re-encode pass.
            if (gain != 1f) {
                builder.setEffects(Effects(listOf(GainAudioProcessor(gain)), emptyList()))
            }
            builder.build()
        }

        val videoSequence = EditedMediaItemSequence(videoItems)
        val composition = if (audioItems.isNotEmpty()) {
            val audioSequence = EditedMediaItemSequence(audioItems)
            Composition.Builder(videoSequence, audioSequence).build()
        } else {
            Composition.Builder(videoSequence).build()
        }

        if (outputFile.exists()) outputFile.delete()

        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(comp: Composition, exportResult: ExportResult) {
                    trySend(ExportProgress.Done(outputFile))
                    close()
                }
                override fun onError(comp: Composition, exportResult: ExportResult, exception: ExportException) {
                    trySend(ExportProgress.Failed(exception.message ?: "Export failed"))
                    close()
                }
            })
            .build()

        transformer.start(composition, outputFile.absolutePath)

        // Poll progress since Transformer reports it via a pull API, not a
        // push callback. Transformer.getProgress() must be called from the
        // same thread that created the Transformer (the calling/main thread
        // here) — polling from a raw background Thread, as an earlier pass
        // of this file did, throws IllegalStateException at runtime. A
        // Handler tied to that same Looper keeps every call on-thread.
        val handler = Handler(Looper.myLooper() ?: Looper.getMainLooper())
        val progressHolder = androidx.media3.transformer.ProgressHolder()
        var polling = true
        val pollRunnable = object : Runnable {
            override fun run() {
                if (!polling) return
                val state = transformer.getProgress(progressHolder)
                if (state == Transformer.PROGRESS_STATE_UNAVAILABLE) return
                trySend(ExportProgress.Running(progressHolder.progress))
                handler.postDelayed(this, 250)
            }
        }
        handler.postDelayed(pollRunnable, 250)

        awaitClose {
            polling = false
            handler.removeCallbacks(pollRunnable)
            transformer.cancel()
        }
    }
}
