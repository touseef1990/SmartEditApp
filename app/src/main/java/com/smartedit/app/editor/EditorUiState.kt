package com.smartedit.app.editor

import com.smartedit.app.media.SourceClip
import com.smartedit.core.PositionedSegment

data class EditorUiState(
    val clipsById: Map<String, SourceClip> = emptyMap(),
    val videoSegments: List<PositionedSegment> = emptyList(),
    val audioSegments: List<PositionedSegment> = emptyList(),
    val waveformByClip: Map<String, FloatArray> = emptyMap(),
    val volumeByClip: Map<String, Float> = emptyMap(),
    val smartSyncEnabled: Boolean = true,
    val selectedVideoSegmentIndex: Int? = null,
    val selectedAudioSegmentIndex: Int? = null,
    val playheadSeconds: Double = 0.0,
    val isPlaying: Boolean = false,
    val totalDurationSeconds: Double = 0.0,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val exportProgressPercent: Int? = null, // null = not exporting
    val statusMessage: String? = null,
    val projectName: String = "MyProject",
    val availableProjects: List<String> = emptyList()
)
