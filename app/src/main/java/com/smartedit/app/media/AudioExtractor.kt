package com.smartedit.app.media

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Part 1/4 of the spec: "Extract Audio" — pulls the real audio track out of
 * a source video into its own file using Media3's Transformer (which wraps
 * MediaCodec/MediaMuxer). This is genuine decode+remux, not a UI-only
 * toggle: the resulting file is playable audio you can hand to anything.
 *
 * Must be called from a thread with a Looper (the main thread is fine —
 * Transformer itself does the heavy work off-thread).
 */
object AudioExtractor {

    suspend fun extractAudioTrack(context: Context, sourceClip: SourceClip, outputDir: File): File {
        require(sourceClip.hasAudio) { "Source clip has no audio track to extract" }
        val outputFile = File(outputDir, "${sourceClip.clipId}_audio.m4a")
        if (outputFile.exists()) outputFile.delete()

        val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(sourceClip.uri))
            .setRemoveVideo(true) // audio-only export
            .build()

        return suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(context)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: androidx.media3.transformer.Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(outputFile)
                    }
                    override fun onError(
                        composition: androidx.media3.transformer.Composition,
                        exportResult: ExportResult,
                        exception: ExportException
                    ) {
                        if (cont.isActive) cont.resumeWithException(exception)
                    }
                })
                .build()

            transformer.start(editedItem, outputFile.absolutePath)
            cont.invokeOnCancellation { transformer.cancel() }
        }
    }
}
