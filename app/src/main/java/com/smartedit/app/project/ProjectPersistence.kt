package com.smartedit.app.project

import android.net.Uri
import com.smartedit.app.media.SourceClip
import com.smartedit.core.Segment
import com.smartedit.core.Track
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Everything needed to fully restore an editing session. */
data class ProjectData(
    val smartSyncEnabled: Boolean,
    val clips: List<SourceClip>,
    val videoSegments: List<Segment>,
    val audioSegments: List<Segment>,
    val volumeByClip: Map<String, Float>
)

/**
 * Part 23 — Project save/load. Uses plain JSON (org.json, already on the
 * Android platform — no extra dependency) rather than a binary format, so
 * project files are inspectable/portable. Only the source clip *references*
 * (content:// Uris) are stored, not the media itself — the same
 * non-destructive model used everywhere else in the app. Uris must have a
 * persisted read permission (already requested at import time in
 * MainActivity) to still resolve after the app process restarts.
 */
object ProjectPersistence {

    private const val SCHEMA_VERSION = 1

    fun projectsDir(baseDir: File): File =
        File(baseDir, "smartedit_projects").apply { mkdirs() }

    fun listProjects(baseDir: File): List<String> =
        projectsDir(baseDir).listFiles { f -> f.extension == "json" }
            ?.map { it.nameWithoutExtension }
            ?.sorted()
            ?: emptyList()

    fun save(baseDir: File, projectName: String, data: ProjectData): File {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("smartSyncEnabled", data.smartSyncEnabled)

        val clipsArray = JSONArray()
        for (clip in data.clips) {
            clipsArray.put(
                JSONObject().apply {
                    put("clipId", clip.clipId)
                    put("uri", clip.uri.toString())
                    put("displayName", clip.displayName)
                    put("durationSeconds", clip.durationSeconds)
                    put("width", clip.width)
                    put("height", clip.height)
                    put("fps", clip.fps?.toDouble() ?: JSONObject.NULL)
                    put("hasAudio", clip.hasAudio)
                }
            )
        }
        root.put("clips", clipsArray)
        root.put("video", segmentsToJson(data.videoSegments))
        root.put("audio", segmentsToJson(data.audioSegments))

        val volumeObj = JSONObject()
        for ((clipId, vol) in data.volumeByClip) volumeObj.put(clipId, vol.toDouble())
        root.put("volumeByClip", volumeObj)

        val file = File(projectsDir(baseDir), "$projectName.json")
        file.writeText(root.toString(2))
        return file
    }

    fun load(baseDir: File, projectName: String): ProjectData {
        val file = File(projectsDir(baseDir), "$projectName.json")
        val root = JSONObject(file.readText())

        val clips = ArrayList<SourceClip>()
        val clipsArray = root.getJSONArray("clips")
        for (i in 0 until clipsArray.length()) {
            val c = clipsArray.getJSONObject(i)
            clips.add(
                SourceClip(
                    clipId = c.getString("clipId"),
                    uri = Uri.parse(c.getString("uri")),
                    displayName = c.getString("displayName"),
                    durationSeconds = c.getDouble("durationSeconds"),
                    width = c.getInt("width"),
                    height = c.getInt("height"),
                    fps = if (c.isNull("fps")) null else c.getDouble("fps").toFloat(),
                    hasAudio = c.getBoolean("hasAudio")
                )
            )
        }

        val video = segmentsFromJson(root.getJSONArray("video"))
        val audio = segmentsFromJson(root.getJSONArray("audio"))

        val volumeByClip = LinkedHashMap<String, Float>()
        val volumeObj = root.optJSONObject("volumeByClip")
        if (volumeObj != null) {
            val keys = volumeObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                volumeByClip[k] = volumeObj.getDouble(k).toFloat()
            }
        }

        return ProjectData(
            smartSyncEnabled = root.getBoolean("smartSyncEnabled"),
            clips = clips,
            videoSegments = video,
            audioSegments = audio,
            volumeByClip = volumeByClip
        )
    }

    private fun segmentsToJson(segments: List<Segment>): JSONArray {
        val arr = JSONArray()
        for (s in segments) {
            arr.put(
                JSONObject().apply {
                    put("clipId", s.clipId)
                    put("sourceStart", s.sourceStart)
                    put("sourceEnd", s.sourceEnd)
                    put("leadingGap", s.leadingGap) // 0.0 unless manually moved (item 10)
                }
            )
        }
        return arr
    }

    private fun segmentsFromJson(arr: JSONArray): List<Segment> {
        val out = ArrayList<Segment>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                Segment(
                    o.getString("clipId"),
                    o.getDouble("sourceStart"),
                    o.getDouble("sourceEnd"),
                    // optDouble defaults to 0.0 so projects saved before the
                    // "move" feature existed still load correctly.
                    leadingGap = o.optDouble("leadingGap", 0.0)
                )
            )
        }
        return out
    }

    /** Convenience: rebuild a [Track] straight from loaded segments. */
    fun trackOf(segments: List<Segment>): Track = Track(segments)
}
