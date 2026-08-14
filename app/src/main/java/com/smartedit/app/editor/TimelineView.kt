package com.smartedit.app.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartedit.core.PositionedSegment
import kotlin.math.max
import kotlin.math.min

private const val MIN_PIXELS_PER_SECOND = 10f
private const val MAX_PIXELS_PER_SECOND = 400f
private const val VIDEO_ROW_TOP = 8f
private const val VIDEO_ROW_HEIGHT = 60f
private const val AUDIO_ROW_TOP = 76f
private const val AUDIO_ROW_HEIGHT = 50f

@Composable
fun TimelineView(
    videoSegments: List<PositionedSegment>,
    audioSegments: List<PositionedSegment>,
    waveformByClip: Map<String, FloatArray>,
    playheadSeconds: Double,
    selectedIndex: Int?,
    selectedAudioIndex: Int? = null,
    totalDurationSeconds: Double,
    onSeek: (Double) -> Unit,
    onSelectSegment: (Int?) -> Unit,
    onSelectAudioSegment: (Int?) -> Unit = {},
    onReorderVideoSegments: (List<Int>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var pixelsPerSecond by remember { mutableFloatStateOf(60f) }
    val scrollState = rememberScrollState()

    // Live drag-to-reorder state (item 8): which video segment is being
    // dragged and where the pointer currently is, so we can draw a
    // following "ghost" rect and compute the drop target on release.
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragX by remember { mutableFloatStateOf(0f) }

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                "−",
                modifier = Modifier
                    .padding(4.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { pixelsPerSecond = max(MIN_PIXELS_PER_SECOND, pixelsPerSecond * 0.8f) }
                    },
                fontSize = 20.sp
            )
            Text(
                "+",
                modifier = Modifier
                    .padding(4.dp)
                    .pointerInput(Unit) {
                        detectTapGestures { pixelsPerSecond = min(MAX_PIXELS_PER_SECOND, pixelsPerSecond * 1.25f) }
                    },
                fontSize = 20.sp
            )
        }

        Text(
            "Tip: tap a clip to select it, tap-and-hold then drag to reorder",
            modifier = Modifier.padding(horizontal = 8.dp),
            fontSize = 11.sp
        )

        val totalWidthDp = (totalDurationSeconds * pixelsPerSecond).dp.coerceAtLeastZero()

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
        ) {
            Canvas(
                modifier = Modifier
                    .width(totalWidthDp + 40.dp)
                    .height(140.dp)
                    .background(Color(0xFF1B1B1F))
                    .pointerInput(videoSegments, audioSegments, pixelsPerSecond) {
                        detectTapGestures { offset ->
                            val tappedTime = (offset.x / pixelsPerSecond).toDouble()
                            when {
                                offset.y < VIDEO_ROW_TOP + VIDEO_ROW_HEIGHT -> {
                                    val hitIndex = videoSegments.indexOfFirst {
                                        tappedTime >= it.timelineStart && tappedTime < it.timelineEnd
                                    }
                                    if (hitIndex >= 0) onSelectSegment(hitIndex) else { onSeek(tappedTime); onSelectSegment(null) }
                                }
                                offset.y < AUDIO_ROW_TOP + AUDIO_ROW_HEIGHT -> {
                                    val hitIndex = audioSegments.indexOfFirst {
                                        tappedTime >= it.timelineStart && tappedTime < it.timelineEnd
                                    }
                                    if (hitIndex >= 0) onSelectAudioSegment(hitIndex) else { onSeek(tappedTime); onSelectAudioSegment(null) }
                                }
                                else -> {
                                    onSeek(tappedTime)
                                    onSelectSegment(null)
                                    onSelectAudioSegment(null)
                                }
                            }
                        }
                    }
                    .pointerInput(videoSegments, pixelsPerSecond) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                if (offset.y < VIDEO_ROW_TOP + VIDEO_ROW_HEIGHT) {
                                    val t = (offset.x / pixelsPerSecond).toDouble()
                                    val idx = videoSegments.indexOfFirst { t >= it.timelineStart && t < it.timelineEnd }
                                    if (idx >= 0) {
                                        draggingIndex = idx
                                        dragX = offset.x
                                        onSelectSegment(idx)
                                    }
                                }
                            },
                            onDrag = { change, _ ->
                                if (draggingIndex != null) dragX = change.position.x
                            },
                            onDragEnd = {
                                val from = draggingIndex
                                if (from != null) {
                                    val dropTime = (dragX / pixelsPerSecond).toDouble()
                                    var to = videoSegments.indexOfFirst { dropTime >= it.timelineStart && dropTime < it.timelineEnd }
                                    if (to < 0) to = if (dropTime <= 0.0) 0 else videoSegments.lastIndex
                                    if (to != from && to in videoSegments.indices) {
                                        val order = videoSegments.indices.toMutableList()
                                        val moved = order.removeAt(from)
                                        order.add(to, moved)
                                        onReorderVideoSegments(order)
                                    }
                                }
                                draggingIndex = null
                            },
                            onDragCancel = { draggingIndex = null }
                        )
                    }
            ) {
                val pps = pixelsPerSecond

                // --- video track ---
                videoSegments.forEachIndexed { index, seg ->
                    val x = (seg.timelineStart * pps).toFloat()
                    val w = ((seg.timelineEnd - seg.timelineStart) * pps).toFloat()
                    val isSelected = index == selectedIndex
                    val isDragging = index == draggingIndex
                    drawRect(
                        color = when {
                            isDragging -> Color(0xFF4C8BF5).copy(alpha = 0.5f)
                            isSelected -> Color(0xFF4C8BF5)
                            else -> Color(0xFF3A3A42)
                        },
                        topLeft = Offset(x, VIDEO_ROW_TOP),
                        size = androidx.compose.ui.geometry.Size(max(w - 2f, 1f), VIDEO_ROW_HEIGHT)
                    )
                }

                // --- ghost rect following the drag ---
                draggingIndex?.let { idx ->
                    val seg = videoSegments.getOrNull(idx)
                    if (seg != null) {
                        val w = ((seg.timelineEnd - seg.timelineStart) * pps).toFloat()
                        drawRect(
                            color = Color(0xFFFFC107).copy(alpha = 0.85f),
                            topLeft = Offset(dragX - w / 2f, VIDEO_ROW_TOP),
                            size = androidx.compose.ui.geometry.Size(max(w - 2f, 1f), VIDEO_ROW_HEIGHT)
                        )
                    }
                }

                // --- audio track: real waveform bars from decoded RMS buckets ---
                audioSegments.forEachIndexed { index, seg ->
                    val waveform = waveformByClip[seg.segment.clipId]
                    val x0 = (seg.timelineStart * pps).toFloat()
                    val w = ((seg.timelineEnd - seg.timelineStart) * pps).toFloat()
                    val isAudioSelected = index == selectedAudioIndex
                    drawRect(
                        color = if (isAudioSelected) Color(0xFF3A4A44) else Color(0xFF242428),
                        topLeft = Offset(x0, AUDIO_ROW_TOP),
                        size = androidx.compose.ui.geometry.Size(max(w - 2f, 1f), AUDIO_ROW_HEIGHT)
                    )
                    if (waveform != null && waveform.isNotEmpty()) {
                        val bucketsPerSecond = 20.0
                        val startBucket = (seg.segment.sourceStart * bucketsPerSecond).toInt().coerceIn(0, waveform.size - 1)
                        val endBucket = (seg.segment.sourceEnd * bucketsPerSecond).toInt().coerceIn(startBucket, waveform.size - 1)
                        val barCount = max(endBucket - startBucket, 1)
                        val barWidth = w / barCount
                        for (i in 0 until barCount) {
                            val amp = waveform[startBucket + i].coerceIn(0f, 1f)
                            val barHeight = amp * 44f
                            drawRect(
                                color = if (isAudioSelected) Color(0xFFFFC107) else Color(0xFF66D9C4),
                                topLeft = Offset(x0 + i * barWidth, AUDIO_ROW_TOP + (AUDIO_ROW_HEIGHT - barHeight) / 2f),
                                size = androidx.compose.ui.geometry.Size(max(barWidth - 1f, 1f), barHeight)
                            )
                        }
                    }
                }

                // --- playhead ---
                val playheadX = (playheadSeconds * pps).toFloat()
                drawRect(
                    color = Color(0xFFFF5252),
                    topLeft = Offset(playheadX, 0f),
                    size = androidx.compose.ui.geometry.Size(2f, 140f)
                )
            }
        }
    }
}

private fun androidx.compose.ui.unit.Dp.coerceAtLeastZero() = if (this.value < 0f) 0.dp else this
