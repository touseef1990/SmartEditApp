package com.smartedit.app.editor

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.smartedit.app.media.AudioExtractor
import com.smartedit.app.media.ExportProgress
import com.smartedit.app.media.SourceClip
import com.smartedit.app.media.VideoExporter
import com.smartedit.app.media.VideoImporter
import com.smartedit.app.media.WaveformExtractor
import com.smartedit.app.project.ProjectData
import com.smartedit.app.project.ProjectPersistence
import com.smartedit.core.Segment
import com.smartedit.core.SmartSyncEngine
import com.smartedit.core.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Snapshot for undo/redo — cheap because Track holds only small Segment lists, not media. */
private data class Snapshot(val video: Track, val audio: Track, val smartSync: Boolean)

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val engine = SmartSyncEngine(Track(emptyList()))
    private val clipsById = LinkedHashMap<String, SourceClip>()
    private val waveformByClip = LinkedHashMap<String, FloatArray>()
    private val volumeByClip = LinkedHashMap<String, Float>()

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    val player: ExoPlayer = ExoPlayer.Builder(application).build().apply {
        addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _uiState.value = _uiState.value.copy(isPlaying = isPlaying)
            }
        })
    }

    init {
        // Poll playhead position — ExoPlayer has no push-based position stream.
        viewModelScope.launch {
            while (true) {
                _uiState.value = _uiState.value.copy(playheadSeconds = player.currentPosition / 1000.0)
                kotlinx.coroutines.delay(100)
            }
        }
        refreshProjectList()
    }

    // ---------------- Import (Part 1) ----------------

    fun importVideo(uri: Uri) {
        viewModelScope.launch {
            val clip = VideoImporter.inspect(getApplication(), uri)
            clipsById[clip.clipId] = clip
            pushHistory()
            val newSegment = Segment(clip.clipId, 0.0, clip.durationSeconds)
            engine.applyVideoEdit { Track(it.segments + newSegment) }
            rebuildPlayerPlaylist()
            publishState(status = "Imported ${clip.displayName}")
        }
    }

    // ---------------- Playback (Part 6 of UI: play/pause/seek) ----------------

    fun togglePlayPause() {
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekTo(seconds: Double) {
        player.seekTo((seconds * 1000).toLong())
        _uiState.value = _uiState.value.copy(playheadSeconds = seconds)
    }

    // ---------------- Selection ----------------

    fun selectVideoSegment(index: Int?) {
        _uiState.value = _uiState.value.copy(selectedVideoSegmentIndex = index, selectedAudioSegmentIndex = null)
    }

    fun selectAudioSegment(index: Int?) {
        _uiState.value = _uiState.value.copy(selectedAudioSegmentIndex = index, selectedVideoSegmentIndex = null)
    }

    // ---------------- Trim / Split / Delete (Parts 7,8,9) ----------------

    fun trimSelectedSegment(newSourceStart: Double, newSourceEnd: Double) {
        val index = _uiState.value.selectedVideoSegmentIndex ?: return
        pushHistory()
        engine.applyVideoEdit { it.trimSegment(index, newSourceStart, newSourceEnd) }
        rebuildPlayerPlaylist()
        publishState(status = "Trimmed clip")
    }

    fun splitAtPlayhead() {
        pushHistory()
        val t = _uiState.value.playheadSeconds
        engine.applyVideoEdit { it.splitAt(t) }
        rebuildPlayerPlaylist()
        publishState(status = "Split at ${"%.1f".format(t)}s")
    }

    fun deleteSelectedSegment() {
        val index = _uiState.value.selectedVideoSegmentIndex ?: return
        pushHistory()
        engine.applyVideoEdit { it.deleteSegmentAt(index) }
        rebuildPlayerPlaylist()
        _uiState.value = _uiState.value.copy(selectedVideoSegmentIndex = null)
        publishState(status = "Deleted clip")
    }

    fun deleteTimelineRange(startSeconds: Double, endSeconds: Double) {
        pushHistory()
        engine.applyVideoEdit { it.deleteRange(startSeconds, endSeconds) }
        rebuildPlayerPlaylist()
        publishState(status = "Deleted ${"%.1f".format(endSeconds - startSeconds)}s")
    }

    fun reorderSegments(newOrder: List<Int>) {
        pushHistory()
        engine.applyVideoEdit { it.reorder(newOrder) }
        rebuildPlayerPlaylist()
        publishState(status = "Reordered clips")
    }

    // ---------------- Extract Audio (Part 1 item 4 / Part 3) ----------------

    fun extractAudioForAllClips() {
        viewModelScope.launch {
            val outputDir = File(getApplication<Application>().cacheDir, "extracted_audio").apply { mkdirs() }
            for (clip in clipsById.values) {
                if (!clip.hasAudio) continue
                try {
                    AudioExtractor.extractAudioTrack(getApplication(), clip, outputDir)
                    val waveform = WaveformExtractor.extract(getApplication(), clip.uri)
                    waveformByClip[clip.clipId] = waveform
                } catch (e: Exception) {
                    publishState(status = "Audio extraction failed: ${e.message}")
                }
            }
            // Smart Sync mirrors audio to video automatically; this call just
            // makes sure the mirror reflects the video track post-extraction.
            if (engine.smartSyncEnabled) engine.applyVideoEdit { it } // no-op edit forces re-mirror via applyVideoEdit path
            publishState(status = "Audio extracted — 🔗 Linked Audio")
        }
    }

    // ---------------- Smart Sync toggle (Part 5/12/14) ----------------

    fun setSmartSyncEnabled(enabled: Boolean) {
        pushHistory()
        if (enabled) {
            engine.enableSmartSyncAndReconcile()
            publishState(status = "🔗 Smart Sync ON — audio reconnected")
        } else {
            engine.disableSmartSync()
            publishState(status = "Smart Sync OFF — Manual Audio Mode")
        }
    }

    /** Manual-mode-only audio edits (Part 12): trim/move/delete the audio track independently. */
    fun editAudioTrackManually(edit: (Track) -> Track) {
        if (engine.smartSyncEnabled) return // guard: manual edits only apply when unlinked
        pushHistory()
        engine.setAudioTrack(edit(engine.audio))
        publishState()
    }

    /** Manual audio trim (item 11) — bounded by the segment's current source range, same as video trim. */
    fun trimSelectedAudioSegment(newSourceStart: Double, newSourceEnd: Double) {
        val index = _uiState.value.selectedAudioSegmentIndex ?: return
        editAudioTrackManually { it.trimSegment(index, newSourceStart, newSourceEnd) }
    }

    /** Manual audio split (item 12) at the current playhead. */
    fun splitAudioAtPlayhead() {
        val t = _uiState.value.playheadSeconds
        editAudioTrackManually { it.splitAt(t) }
    }

    /** Manual audio delete (item 13). */
    fun deleteSelectedAudioSegment() {
        val index = _uiState.value.selectedAudioSegmentIndex ?: return
        editAudioTrackManually { it.deleteSegmentAt(index) }
        _uiState.value = _uiState.value.copy(selectedAudioSegmentIndex = null)
    }

    /**
     * Manual audio move (item 10) — a real, free-form timeline nudge, not a
     * neighbor swap. Adjusts how much silence sits immediately before the
     * selected audio segment (its [Segment.leadingGap]); positive deltas
     * delay it, negative deltas pull it back, floored at 0 (flush against
     * whatever precedes it). Only meaningful in Manual Audio Mode — guarded
     * by [editAudioTrackManually].
     */
    fun nudgeAudioSegment(index: Int, deltaSeconds: Double) {
        val track = engine.audio
        if (index !in track.segments.indices) return
        val current = track.segments[index].leadingGap
        val newGap = (current + deltaSeconds).coerceAtLeast(0.0)
        editAudioTrackManually { it.setLeadingGap(index, newGap) }
    }

    /** Manual audio reorder — changes play order among segments (distinct from [nudgeAudioSegment], which changes position/timing). */
    fun reorderAudioSegment(fromIndex: Int, toIndex: Int) {
        val order = engine.audio.segments.indices.toMutableList()
        if (fromIndex !in order.indices || toIndex !in order.indices) return
        val moved = order.removeAt(fromIndex)
        order.add(toIndex, moved)
        editAudioTrackManually { it.reorder(order) }
        _uiState.value = _uiState.value.copy(selectedAudioSegmentIndex = toIndex)
    }

    // ---------------- Audio volume (Part 14) ----------------

    /** Per-clip linear gain (1.0 = unity), applied for real at export time via [GainAudioProcessor]. */
    fun setClipVolume(clipId: String, volume: Float) {
        volumeByClip[clipId] = volume.coerceIn(0f, 4f)
        publishState()
    }

    // ---------------- Undo / Redo (Part 8) ----------------

    private fun pushHistory() {
        undoStack.addLast(Snapshot(engine.video, engine.audio, engine.smartSyncEnabled))
        redoStack.clear()
        if (undoStack.size > 100) undoStack.removeFirst() // cap history depth
    }

    fun undo() {
        val snap = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(Snapshot(engine.video, engine.audio, engine.smartSyncEnabled))
        engine.restoreState(snap.video, snap.audio, snap.smartSync)
        rebuildPlayerPlaylist()
        publishState(status = "Undo")
    }

    fun redo() {
        val snap = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(Snapshot(engine.video, engine.audio, engine.smartSyncEnabled))
        engine.restoreState(snap.video, snap.audio, snap.smartSync)
        rebuildPlayerPlaylist()
        publishState(status = "Redo")
    }

    // ---------------- Export (Part 11) ----------------

    fun export(outputFile: File) {
        viewModelScope.launch {
            VideoExporter.export(getApplication(), engine.video, engine.audio, clipsById, outputFile, volumeByClip)
                .collect { progress ->
                    when (progress) {
                        is ExportProgress.Running ->
                            _uiState.value = _uiState.value.copy(exportProgressPercent = progress.percent)
                        is ExportProgress.Done -> {
                            _uiState.value = _uiState.value.copy(exportProgressPercent = null)
                            publishState(status = "Exported to ${progress.outputFile.name}")
                        }
                        is ExportProgress.Failed -> {
                            _uiState.value = _uiState.value.copy(exportProgressPercent = null)
                            publishState(status = "Export failed: ${progress.message}")
                        }
                    }
                }
        }
    }

    // ---------------- Project save/load (Part 23) ----------------

    private fun projectsBaseDir(): File = getApplication<Application>().filesDir

    fun refreshProjectList() {
        val names = ProjectPersistence.listProjects(projectsBaseDir())
        _uiState.value = _uiState.value.copy(availableProjects = names)
    }

    fun saveProject(name: String) {
        if (name.isBlank()) return
        val snapshot = ProjectData(
            smartSyncEnabled = engine.smartSyncEnabled,
            clips = clipsById.values.toList(),
            videoSegments = engine.video.segments,
            audioSegments = engine.audio.segments,
            volumeByClip = volumeByClip.toMap()
        )
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { ProjectPersistence.save(projectsBaseDir(), name, snapshot) }
                refreshProjectList()
                publishState(status = "Saved project \"$name\"")
            } catch (e: Exception) {
                publishState(status = "Save failed: ${e.message}")
            }
        }
    }

    fun loadProject(name: String) {
        viewModelScope.launch {
            try {
                val data = withContext(Dispatchers.IO) { ProjectPersistence.load(projectsBaseDir(), name) }
                pushHistory()

                clipsById.clear()
                data.clips.forEach { clipsById[it.clipId] = it }

                volumeByClip.clear()
                volumeByClip.putAll(data.volumeByClip)

                engine.restoreState(
                    video = ProjectPersistence.trackOf(data.videoSegments),
                    audio = ProjectPersistence.trackOf(data.audioSegments),
                    smartSync = data.smartSyncEnabled
                )

                // Waveforms aren't persisted (they're re-derivable from the
                // source file); re-extract them for clips that have audio.
                waveformByClip.clear()
                for (clip in data.clips) {
                    if (!clip.hasAudio) continue
                    try {
                        waveformByClip[clip.clipId] = WaveformExtractor.extract(getApplication(), clip.uri)
                    } catch (_: Exception) {
                        // Source Uri may no longer be readable (permission revoked,
                        // file moved/deleted) — timeline still loads without a waveform.
                    }
                }

                rebuildPlayerPlaylist()
                publishState(status = "Loaded project \"$name\"", projectName = name)
            } catch (e: Exception) {
                publishState(status = "Load failed: ${e.message}")
            }
        }
    }

    // ---------------- Internal ----------------

    private fun rebuildPlayerPlaylist() {
        val items = engine.video.segments.map { seg ->
            val clip = clipsById[seg.clipId] ?: return@map null
            MediaItem.Builder()
                .setUri(clip.uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs((seg.sourceStart * 1000).toLong())
                        .setEndPositionMs((seg.sourceEnd * 1000).toLong())
                        .build()
                )
                .build()
        }.filterNotNull()
        val wasPlaying = player.isPlaying
        player.setMediaItems(items)
        player.prepare()
        if (wasPlaying) player.play()
    }

    private fun publishState(status: String? = null, projectName: String? = null) {
        _uiState.value = _uiState.value.copy(
            clipsById = clipsById.toMap(),
            videoSegments = engine.video.withPositions(),
            audioSegments = engine.audio.withPositions(),
            waveformByClip = waveformByClip.toMap(),
            volumeByClip = volumeByClip.toMap(),
            smartSyncEnabled = engine.smartSyncEnabled,
            totalDurationSeconds = engine.video.totalDuration(),
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            statusMessage = status,
            projectName = projectName ?: _uiState.value.projectName
        )
    }

    override fun onCleared() {
        player.release()
        super.onCleared()
    }
}
