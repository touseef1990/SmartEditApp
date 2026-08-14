package com.smartedit.core

/**
 * A single piece of a track, referencing a range of a source media file.
 * Timeline position is intentionally NOT stored here — it is always derived
 * by walking the track, so it can never drift out of sync with edits.
 */
data class Segment(
    val clipId: String,
    val sourceStart: Double,   // seconds into the source media
    val sourceEnd: Double,
    // Silence inserted on the timeline immediately before this segment,
    // relative to the end of the previous segment (or timeline 0 for the
    // first segment). Always 0 for segments mirrored from the video track;
    // only meaningful in Manual Audio Mode, where it's how a free-form
    // "move" (item 10) is represented without needing a separate gap/blank
    // clip type. See Track.withPositions() and Track.setLeadingGap().
    val leadingGap: Double = 0.0
) {
    val duration: Double get() = sourceEnd - sourceStart

    init {
        require(sourceEnd > sourceStart) { "sourceEnd must be after sourceStart" }
        require(leadingGap >= 0.0) { "leadingGap cannot be negative" }
    }
}

/** A segment placed at a computed timeline position (read-only view). */
data class PositionedSegment(
    val timelineStart: Double,
    val timelineEnd: Double,
    val segment: Segment
)
