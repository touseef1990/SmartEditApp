package com.smartedit.app.editor

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.smartedit.core.PositionedSegment

/**
 * Manual Audio Mode controls (Parts 10-14) for the currently selected audio
 * segment: trim in/out points, split at playhead, delete, a real free-form
 * move (time-offset nudge — not a neighbor swap), and set clip volume.
 * Trim/split/delete/move only take effect while Smart Sync is off (guarded
 * upstream in the ViewModel); volume applies regardless of Smart Sync state.
 */
@Composable
fun AudioControls(
    segment: PositionedSegment,
    segmentIndex: Int,
    segmentCount: Int,
    smartSyncEnabled: Boolean,
    volume: Float,
    onCommitTrim: (newSourceStart: Double, newSourceEnd: Double) -> Unit,
    onSplit: () -> Unit,
    onDelete: () -> Unit,
    onNudge: (deltaSeconds: Double) -> Unit,
    onVolumeChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val bounds = segment.segment
    var start by remember(segment) { mutableFloatStateOf(bounds.sourceStart.toFloat()) }
    var end by remember(segment) { mutableFloatStateOf(bounds.sourceEnd.toFloat()) }
    var vol by remember(segmentIndex, volume) { mutableFloatStateOf(volume) }

    Column(modifier = modifier.padding(8.dp)) {
        Text("Audio clip ${segmentIndex + 1} of $segmentCount", style = MaterialTheme.typography.labelSmall)

        Text("Volume: ${(vol * 100).toInt()}%")
        Slider(
            value = vol,
            valueRange = 0f..2f,
            onValueChange = { vol = it },
            onValueChangeFinished = { onVolumeChange(vol) }
        )

        if (!smartSyncEnabled) {
            Text("Trim: ${"%.1f".format(start)}s – ${"%.1f".format(end)}s")
            Slider(
                value = start,
                valueRange = bounds.sourceStart.toFloat()..(end - 0.1f).coerceAtLeast(bounds.sourceStart.toFloat()),
                onValueChange = { start = it },
                onValueChangeFinished = { onCommitTrim(start.toDouble(), end.toDouble()) }
            )
            Slider(
                value = end,
                valueRange = (start + 0.1f)..bounds.sourceEnd.toFloat(),
                onValueChange = { end = it },
                onValueChangeFinished = { onCommitTrim(start.toDouble(), end.toDouble()) }
            )

            Text(
                if (bounds.leadingGap > 0.01)
                    "Move: delayed by ${"%.1f".format(bounds.leadingGap)}s"
                else
                    "Move: no offset",
                style = MaterialTheme.typography.labelSmall
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onNudge(-0.5) }, enabled = bounds.leadingGap > 0.0) { Text("◀ Move earlier 0.5s") }
                Button(onClick = { onNudge(0.5) }) { Text("Move later 0.5s ▶") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSplit) { Text("Split") }
                Button(onClick = onDelete) { Text("Delete") }
            }
        } else {
            Text(
                "Turn off Smart Sync to trim, split, delete, or move this audio clip independently of the video.",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
