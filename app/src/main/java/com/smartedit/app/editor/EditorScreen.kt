package com.smartedit.app.editor

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onImportClicked: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Smart Edit") },
                actions = {
                    TextButton(onClick = { viewModel.undo() }, enabled = state.canUndo) { Text("Undo") }
                    TextButton(onClick = { viewModel.redo() }, enabled = state.canRedo) { Text("Redo") }
                    TextButton(onClick = onImportClicked) { Text("Import") }
                    TextButton(onClick = {
                        val out = File(
                            viewModel.getApplication<android.app.Application>().getExternalFilesDir(null),
                            "export_${System.currentTimeMillis()}.mp4"
                        )
                        viewModel.export(out)
                    }) { Text("Export") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {

            VideoPreview(player = viewModel.player)

            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconTextButton(
                    label = if (state.isPlaying) "Pause" else "Play",
                    onClick = { viewModel.togglePlayPause() }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (state.smartSyncEnabled) "🔗 Smart Sync ON" else "Smart Sync OFF — Manual Audio")
                    Switch(
                        checked = state.smartSyncEnabled,
                        onCheckedChange = { viewModel.setSmartSyncEnabled(it) }
                    )
                }
            }

            state.statusMessage?.let {
                Text(it, modifier = Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodySmall)
            }

            state.exportProgressPercent?.let { percent ->
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier.fillMaxWidth().padding(8.dp)
                )
                Text("Exporting: $percent%", modifier = Modifier.padding(horizontal = 8.dp))
            }

            TimelineView(
                videoSegments = state.videoSegments,
                audioSegments = state.audioSegments,
                waveformByClip = state.waveformByClip,
                playheadSeconds = state.playheadSeconds,
                selectedIndex = state.selectedVideoSegmentIndex,
                selectedAudioIndex = state.selectedAudioSegmentIndex,
                totalDurationSeconds = state.totalDurationSeconds,
                onSeek = { viewModel.seekTo(it) },
                onSelectSegment = { viewModel.selectVideoSegment(it) },
                onSelectAudioSegment = { viewModel.selectAudioSegment(it) },
                onReorderVideoSegments = { viewModel.reorderSegments(it) },
                modifier = Modifier.fillMaxWidth()
            )

            state.selectedVideoSegmentIndex?.let { idx ->
                state.videoSegments.getOrNull(idx)?.let { seg ->
                    TrimControls(
                        segment = seg,
                        onCommitTrim = { newStart, newEnd -> viewModel.trimSelectedSegment(newStart, newEnd) }
                    )
                }
            }

            state.selectedAudioSegmentIndex?.let { idx ->
                state.audioSegments.getOrNull(idx)?.let { seg ->
                    AudioControls(
                        segment = seg,
                        segmentIndex = idx,
                        segmentCount = state.audioSegments.size,
                        smartSyncEnabled = state.smartSyncEnabled,
                        volume = state.volumeByClip[seg.segment.clipId] ?: 1f,
                        onCommitTrim = { newStart, newEnd -> viewModel.trimSelectedAudioSegment(newStart, newEnd) },
                        onSplit = { viewModel.splitAudioAtPlayhead() },
                        onDelete = { viewModel.deleteSelectedAudioSegment() },
                        onNudge = { deltaSeconds -> viewModel.nudgeAudioSegment(idx, deltaSeconds) },
                        onVolumeChange = { newVol -> viewModel.setClipVolume(seg.segment.clipId, newVol) }
                    )
                }
            }

            EditToolbar(
                hasSelection = state.selectedVideoSegmentIndex != null,
                onSplit = { viewModel.splitAtPlayhead() },
                onDeleteSelected = { viewModel.deleteSelectedSegment() },
                onExtractAudio = { viewModel.extractAudioForAllClips() }
            )

            ProjectBar(
                projectName = state.projectName,
                availableProjects = state.availableProjects,
                onSave = { viewModel.saveProject(it) },
                onLoad = { viewModel.loadProject(it) },
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
    }
}

@Composable
private fun IconTextButton(label: String, onClick: () -> Unit) {
    Button(onClick = onClick) { Text(label) }
}
