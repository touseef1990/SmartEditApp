package com.smartedit.app.media

import android.net.Uri

/**
 * Metadata for one imported source file. `clipId` is what SmartSyncEngine's
 * Segment.clipId refers to, so it must be stable for the life of the project.
 */
data class SourceClip(
    val clipId: String,
    val uri: Uri,
    val displayName: String,
    val durationSeconds: Double,
    val width: Int,
    val height: Int,
    val fps: Float?,
    val hasAudio: Boolean
)
