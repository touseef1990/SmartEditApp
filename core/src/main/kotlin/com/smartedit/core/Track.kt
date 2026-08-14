package com.smartedit.core

/**
 * An ordered, immutable list of segments. Every editing operation returns a
 * new Track — this is what makes cheap non-destructive undo/redo possible
 * (Part 8/9 of the spec): an undo step is just "restore the previous Track".
 */
class Track(val segments: List<Segment>) {

    fun withPositions(): List<PositionedSegment> {
        val out = ArrayList<PositionedSegment>(segments.size)
        var t = 0.0
        for (s in segments) {
            t += s.leadingGap // silence before this segment (Manual Audio Mode "move")
            out.add(PositionedSegment(t, t + s.duration, s))
            t += s.duration
        }
        return out
    }

    fun totalDuration(): Double = withPositions().lastOrNull()?.timelineEnd ?: 0.0

    /**
     * Delete a timeline range [delStart, delEnd). Works uniformly for
     * beginning-trim, middle-delete, or any arbitrary range — everything
     * after the deletion ripples left automatically because positions are
     * derived, not stored.
     */
    fun deleteRange(delStart: Double, delEnd: Double): Track {
        val newSegs = ArrayList<Segment>()
        for (ps in withPositions()) {
            val (ts, te, s) = ps
            if (te <= delStart || ts >= delEnd) {
                newSegs.add(s) // no overlap, keep as-is
                continue
            }
            if (ts < delStart) {
                // Left remainder starts where the original segment started,
                // so it keeps the original leading gap.
                val keepEndSrc = s.sourceStart + (delStart - ts)
                newSegs.add(Segment(s.clipId, s.sourceStart, keepEndSrc, leadingGap = s.leadingGap))
            }
            if (te > delEnd) {
                // Right remainder's timeline start is now wherever the
                // deletion ends — any gap it used to have is consumed by
                // the deletion, so it starts immediately with no gap.
                val keepStartSrc = s.sourceStart + (delEnd - ts)
                newSegs.add(Segment(s.clipId, keepStartSrc, s.sourceEnd, leadingGap = 0.0))
            }
        }
        return Track(newSegs)
    }

    fun splitAt(splitTime: Double): Track {
        val newSegs = ArrayList<Segment>()
        for ((ts, te, s) in withPositions()) {
            if (splitTime <= ts || splitTime >= te) {
                newSegs.add(s)
            } else {
                val cutSrc = s.sourceStart + (splitTime - ts)
                // First piece keeps this segment's leading gap (its timeline
                // start hasn't moved); the second piece starts immediately
                // after it, so it has no gap of its own.
                newSegs.add(Segment(s.clipId, s.sourceStart, cutSrc, leadingGap = s.leadingGap))
                newSegs.add(Segment(s.clipId, cutSrc, s.sourceEnd, leadingGap = 0.0))
            }
        }
        return Track(newSegs)
    }

    fun deleteSegmentAt(index: Int): Track =
        Track(segments.filterIndexed { i, _ -> i != index })

    fun reorder(newOrderIndices: List<Int>): Track =
        Track(newOrderIndices.map { segments[it] })

    /**
     * Directly replace one segment's source bounds — used for drag-handle
     * trim on an already-placed clip (as opposed to [deleteRange], which
     * removes an arbitrary timeline range and ripples everything after it).
     * The new bounds must stay within the segment's current bounds.
     */
    fun trimSegment(index: Int, newSourceStart: Double, newSourceEnd: Double): Track {
        val old = segments[index]
        require(newSourceStart >= old.sourceStart && newSourceEnd <= old.sourceEnd) {
            "Trim bounds must stay within the segment's current source range"
        }
        require(newSourceEnd > newSourceStart) { "Trimmed segment would be empty" }
        val newSegs = segments.toMutableList()
        newSegs[index] = Segment(old.clipId, newSourceStart, newSourceEnd, leadingGap = old.leadingGap)
        return Track(newSegs)
    }

    /**
     * Manual Audio Mode "move" (item 10) — a real, free-form timeline nudge.
     * Sets how much silence sits between this segment and whatever precedes
     * it (or timeline 0, if it's first). Increasing the gap moves the
     * segment later; decreasing it moves the segment earlier, down to a
     * floor of 0 (flush against the previous segment/timeline start).
     * Unlike [reorder], this changes the segment's *position*, not its
     * order — a genuine offset nudge, not a neighbor swap.
     */
    fun setLeadingGap(index: Int, gap: Double): Track {
        require(gap >= 0.0) { "leadingGap cannot be negative" }
        val old = segments[index]
        val newSegs = segments.toMutableList()
        newSegs[index] = Segment(old.clipId, old.sourceStart, old.sourceEnd, leadingGap = gap)
        return Track(newSegs)
    }

    /**
     * Maps a moment in a source file to its current position on this
     * timeline, or null if that moment isn't present anymore (e.g. it was
     * deleted). This is the function Smart Audio Sync is built on.
     */
    fun sourceTimeToTimeline(clipId: String, sourceTime: Double): Double? {
        for ((ts, _, s) in withPositions()) {
            if (s.clipId == clipId && sourceTime >= s.sourceStart && sourceTime < s.sourceEnd) {
                return ts + (sourceTime - s.sourceStart)
            }
        }
        return null
    }
}
