package com.smartedit.core

/**
 * Owns the video track and its linked audio track.
 *
 * While Smart Sync is ON, the audio track is simply re-derived as a mirror
 * of the video track's segment list after every video edit — since the
 * extracted audio comes from the same source clips, mirroring the segment
 * list *is* the source-time mapping.
 *
 * While Smart Sync is OFF (Manual Audio Mode), the audio track evolves
 * independently (Part 12). Re-enabling Smart Sync reconciles the audio back
 * onto the current video by source time: any audio whose underlying video
 * content has since been deleted from the timeline is dropped; everything
 * else is repositioned to match where its source content now lives.
 */
class SmartSyncEngine(initialVideo: Track) {

    var video: Track = initialVideo
        private set
    var audio: Track = Track(initialVideo.segments)
        private set
    var smartSyncEnabled: Boolean = true
        private set

    /** Apply any Track-returning edit function to the video, e.g. Track::deleteRange. */
    fun applyVideoEdit(edit: (Track) -> Track) {
        video = edit(video)
        if (smartSyncEnabled) {
            audio = Track(video.segments) // re-mirror
        }
    }

    fun setAudioTrack(newAudio: Track) {
        // only meaningful in Manual Mode; ignored while linked
        if (!smartSyncEnabled) audio = newAudio
    }

    fun disableSmartSync() {
        smartSyncEnabled = false
    }

    /** Used by the app's undo/redo history stack to jump to a prior snapshot. */
    fun restoreState(video: Track, audio: Track, smartSync: Boolean) {
        this.video = video
        this.audio = audio
        this.smartSyncEnabled = smartSync
    }

    fun enableSmartSyncAndReconcile(sampleStep: Double = 0.02) {
        smartSyncEnabled = true
        val reconciled = ArrayList<Segment>()
        for ((_, _, s) in audio.withPositions()) {
            var t = s.sourceStart
            var runStartSrc: Double? = null
            while (t < s.sourceEnd) {
                val tl = video.sourceTimeToTimeline(s.clipId, t)
                if (tl != null) {
                    if (runStartSrc == null) runStartSrc = t
                } else {
                    if (runStartSrc != null) {
                        reconciled.add(Segment(s.clipId, runStartSrc, t))
                        runStartSrc = null
                    }
                }
                t += sampleStep
            }
            if (runStartSrc != null) {
                reconciled.add(Segment(s.clipId, runStartSrc, s.sourceEnd))
            }
        }
        audio = Track(reconciled)
    }
}
