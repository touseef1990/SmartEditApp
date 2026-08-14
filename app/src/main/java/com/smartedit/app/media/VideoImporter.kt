package com.smartedit.app.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.util.UUID

/**
 * Reads real metadata from a content:// Uri the user picked (Part 1 —
 * import: duration, resolution, frame rate, whether an audio track exists).
 * No placeholder values — everything here comes from decoding the file's
 * actual track formats.
 */
object VideoImporter {

    fun inspect(context: Context, uri: Uri): SourceClip {
        val retriever = MediaMetadataRetriever()
        var width = 0
        var height = 0
        var durationMs = 0L
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
        } finally {
            retriever.release()
        }

        // MediaMetadataRetriever doesn't expose fps or "has audio" reliably,
        // so pull real track formats via MediaExtractor.
        var fps: Float? = null
        var hasAudio = false
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val format: MediaFormat = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                when {
                    mime.startsWith("video/") -> {
                        if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                            fps = format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
                        }
                    }
                    mime.startsWith("audio/") -> hasAudio = true
                }
            }
        } finally {
            extractor.release()
        }

        val displayName = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "clip"

        return SourceClip(
            clipId = UUID.randomUUID().toString(),
            uri = uri,
            displayName = displayName,
            durationSeconds = durationMs / 1000.0,
            width = width,
            height = height,
            fps = fps,
            hasAudio = hasAudio
        )
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        } catch (e: Exception) {
            null
        }
    }
}
