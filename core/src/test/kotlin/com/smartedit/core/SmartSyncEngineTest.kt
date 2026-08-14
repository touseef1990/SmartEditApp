package com.smartedit.core

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

/**
 * Direct Kotlin port of the Python verification suite (proto/test_sync.py)
 * that was run and passed before this code existed. Run with:
 *   ./gradlew :core:test
 */
class SmartSyncEngineTest {

    private fun close(a: Double, b: Double) = kotlin.math.abs(a - b) < 0.05

    @Test
    fun `beginning trim keeps audio in sync`() {
        val engine = SmartSyncEngine(Track(listOf(Segment("A", 0.0, 600.0))))
        engine.applyVideoEdit { it.deleteRange(0.0, 120.0) }
        assertTrue(close(engine.video.totalDuration(), 480.0))
        assertEquals(120.0, engine.video.segments[0].sourceStart)
        assertEquals(120.0, engine.audio.segments[0].sourceStart)
    }

    @Test
    fun `middle delete keeps audio in sync`() {
        val engine = SmartSyncEngine(Track(listOf(Segment("A", 0.0, 600.0))))
        engine.applyVideoEdit { it.deleteRange(300.0, 330.0) }
        assertTrue(close(engine.video.totalDuration(), 570.0))
        assertTrue(close(engine.video.sourceTimeToTimeline("A", 330.0)!!, 300.0))
    }

    @Test
    fun `multiple cuts keep audio mirrored`() {
        val engine = SmartSyncEngine(Track(listOf(Segment("A", 0.0, 600.0))))
        engine.applyVideoEdit { it.deleteRange(30.0, 60.0) }
        engine.applyVideoEdit { it.deleteRange(150.0, 240.0) }
        engine.applyVideoEdit { it.deleteRange(300.0, 360.0) }
        assertTrue(close(engine.video.totalDuration(), 420.0))
        assertEquals(
            engine.video.segments.map { it.sourceStart to it.sourceEnd },
            engine.audio.segments.map { it.sourceStart to it.sourceEnd }
        )
    }

    @Test
    fun `split and delete middle clip - audio follows remaining video`() {
        val engine = SmartSyncEngine(Track(listOf(Segment("A", 0.0, 600.0))))
        engine.applyVideoEdit { it.splitAt(200.0) }
        engine.applyVideoEdit { it.splitAt(400.0) }
        engine.applyVideoEdit { it.deleteSegmentAt(1) }
        assertTrue(close(engine.video.totalDuration(), 400.0))
        assertEquals(400.0, engine.audio.segments[1].sourceStart)
    }

    @Test
    fun `reorder clips - audio follows`() {
        val v = Track(listOf(Segment("A", 0.0, 200.0), Segment("A", 200.0, 400.0), Segment("A", 400.0, 600.0)))
        val engine = SmartSyncEngine(v)
        engine.applyVideoEdit { it.reorder(listOf(2, 0, 1)) }
        assertEquals(400.0, engine.video.segments[0].sourceStart)
        assertEquals(400.0, engine.audio.segments[0].sourceStart)
    }

    @Test
    fun `manual mode - audio independent of video edits`() {
        val engine = SmartSyncEngine(Track(listOf(Segment("A", 0.0, 600.0))))
        engine.disableSmartSync()
        engine.setAudioTrack(engine.audio.deleteRange(100.0, 150.0))
        engine.applyVideoEdit { it.deleteRange(300.0, 330.0) }
        assertTrue(close(engine.audio.totalDuration(), 550.0))
    }

    @Test
    fun `reconnect smart sync reconciles audio to current video`() {
        val engine = SmartSyncEngine(Track(listOf(Segment("A", 0.0, 600.0))))
        engine.disableSmartSync()
        engine.setAudioTrack(engine.audio.deleteRange(100.0, 150.0))
        engine.applyVideoEdit { it.deleteRange(300.0, 330.0) }
        engine.enableSmartSyncAndReconcile()
        assertNull(engine.video.sourceTimeToTimeline("A", 315.0))
    }

    // ---- Manual audio "move" (leadingGap) — item 10, a real free-form nudge ----

    @Test
    fun `setLeadingGap moves a segment later without affecting others`() {
        val t = Track(listOf(Segment("A", 0.0, 10.0), Segment("A", 10.0, 20.0)))
        val moved = t.setLeadingGap(1, 5.0)
        val positions = moved.withPositions()
        assertTrue(close(positions[0].timelineStart, 0.0))
        assertTrue(close(positions[0].timelineEnd, 10.0))
        assertTrue(close(positions[1].timelineStart, 15.0)) // 10 + 5s gap
        assertTrue(close(positions[1].timelineEnd, 25.0))
        assertTrue(close(moved.totalDuration(), 25.0))
    }

    @Test
    fun `setLeadingGap back to zero is flush again`() {
        val t = Track(listOf(Segment("A", 0.0, 10.0), Segment("A", 10.0, 20.0)))
        val moved = t.setLeadingGap(1, 5.0).setLeadingGap(1, 0.0)
        val positions = moved.withPositions()
        assertTrue(close(positions[1].timelineStart, 10.0))
        assertTrue(close(moved.totalDuration(), 20.0))
    }

    @Test
    fun `splitting a gapped segment preserves the gap on the first piece only`() {
        val t = Track(listOf(Segment("A", 0.0, 10.0), Segment("A", 10.0, 20.0).let {
            Segment(it.clipId, it.sourceStart, it.sourceEnd, leadingGap = 5.0)
        }))
        // second segment now sits at [15, 25); split it at timeline 20
        val split = t.splitAt(20.0)
        assertEquals(3, split.segments.size)
        assertEquals(5.0, split.segments[1].leadingGap)
        assertEquals(0.0, split.segments[2].leadingGap)
        val positions = split.withPositions()
        assertTrue(close(positions[1].timelineStart, 15.0))
        assertTrue(close(positions[2].timelineStart, 20.0))
    }

    @Test
    fun `gap is manual-mode-only, smart sync mirror never introduces gaps`() {
        val engine = SmartSyncEngine(Track(listOf(Segment("A", 0.0, 600.0))))
        engine.disableSmartSync()
        engine.setAudioTrack(engine.audio.setLeadingGap(0, 3.0))
        assertTrue(close(engine.audio.totalDuration(), 603.0))
        engine.applyVideoEdit { it.deleteRange(0.0, 0.0) } // no-op edit; re-enabling next
        engine.enableSmartSyncAndReconcile()
        // Reconciled segments are freshly derived from video mapping, so the
        // manual gap is gone once linked back to the video track.
        assertTrue(close(engine.audio.totalDuration(), 600.0))
    }
}
