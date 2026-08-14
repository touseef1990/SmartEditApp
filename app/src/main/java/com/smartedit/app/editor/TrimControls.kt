package com.smartedit.app.editor

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.smartedit.core.PositionedSegment

/**
 * Part 7 — Trim, exposed as start/end sliders bounded by the selected
 * segment's CURRENT source range (so repeated trims keep narrowing
 * correctly). Committing calls the same Track.trimSegment used by the
 * SmartSyncEngine-backed ViewModel — this is the real trim operation, not a
 * cosmetic control.
 */
@Composable
fun TrimControls(
    segment: PositionedSegment,
    onCommitTrim: (newSourceStart: Double, newSourceEnd: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val bounds = segment.segment
    var start by remember(segment) { mutableFloatStateOf(bounds.sourceStart.toFloat()) }
    var end by remember(segment) { mutableFloatStateOf(bounds.sourceEnd.toFloat()) }

    Column(modifier = modifier.padding(8.dp)) {
        Text("Trim: ${"%.1f".format(start)}s – ${"%.1f".format(end)}s")
        Text("In point", style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
        Slider(
            value = start,
            valueRange = bounds.sourceStart.toFloat()..(end - 0.1f).coerceAtLeast(bounds.sourceStart.toFloat()),
            onValueChange = { start = it },
            onValueChangeFinished = { onCommitTrim(start.toDouble(), end.toDouble()) }
        )
        Text("Out point", style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
        Slider(
            value = end,
            valueRange = (start + 0.1f)..bounds.sourceEnd.toFloat(),
            onValueChange = { end = it },
            onValueChangeFinished = { onCommitTrim(start.toDouble(), end.toDouble()) }
        )
    }
}
