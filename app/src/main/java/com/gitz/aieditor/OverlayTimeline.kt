package com.gitz.aieditor

import org.json.JSONArray
import org.json.JSONObject

/**
 * A single independently timed visual/audio item composited over the main footage.
 *
 * positionMs is measured on the final edited timeline. trimStartMs/trimEndMs refer
 * to the original source. List order is also the compositing order (later items
 * are drawn above earlier items when their time ranges overlap).
 */
enum class OverlayMediaType { IMAGE, VIDEO }

data class OverlayClip(
    val id: String,
    val sourceUri: String,
    val mediaType: OverlayMediaType,
    val sourceDurationMs: Long,
    val positionMs: Long = 0L,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceDurationMs,
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val opacity: Float = 1f,
    val volume: Float = 1f,
    val muted: Boolean = false,
    val removeBackground: Boolean = false,
    val label: String = if (mediaType == OverlayMediaType.IMAGE) "Image" else "Video overlay"
) {
    init {
        require(id.isNotBlank()) { "Overlay id cannot be blank." }
        require(sourceUri.isNotBlank()) { "Overlay source cannot be blank." }
        require(sourceDurationMs > 0L) { "Overlay source duration must be positive." }
        require(positionMs >= 0L) { "Overlay position cannot be negative." }
        require(trimStartMs >= 0L && trimEndMs <= sourceDurationMs && trimEndMs > trimStartMs) {
            "Overlay trim range is invalid."
        }
        require(scale in 0.1f..5f) { "Overlay scale is outside the supported range." }
        require(offsetX in -1f..1f && offsetY in -1f..1f) { "Overlay position is outside the supported range." }
        require(opacity in 0f..1f) { "Overlay opacity must be between 0 and 1." }
        require(volume in 0f..1f) { "Overlay volume must be between 0 and 1." }
    }

    val durationMs: Long get() = trimEndMs - trimStartMs
    val endPositionMs: Long get() = positionMs + durationMs
    val isVideo: Boolean get() = mediaType == OverlayMediaType.VIDEO
}

/** Immutable collection for the single OVERLAY lane. */
data class OverlayTimeline(val clips: List<OverlayClip> = emptyList()) {
    init {
        require(clips.map { it.id }.distinct().size == clips.size) {
            "Every overlay clip must have a unique id."
        }
    }

    fun add(clip: OverlayClip, index: Int = clips.size): OverlayTimeline {
        require(clips.none { it.id == clip.id }) { "Overlay clip already exists." }
        require(index in 0..clips.size) { "Overlay insert position is invalid." }
        return copy(clips = clips.toMutableList().apply { add(index, clip) })
    }

    fun replace(clip: OverlayClip): OverlayTimeline {
        val index = clips.indexOfFirst { it.id == clip.id }
        require(index >= 0) { "Overlay clip was not found." }
        return copy(clips = clips.toMutableList().apply { set(index, clip) })
    }

    fun remove(clipId: String): OverlayTimeline =
        copy(clips = clips.filterNot { it.id == clipId })

    fun move(clipId: String, toIndex: Int): OverlayTimeline {
        val fromIndex = clips.indexOfFirst { it.id == clipId }
        require(fromIndex >= 0) { "Overlay clip was not found." }
        require(toIndex in clips.indices) { "Overlay destination is invalid." }
        if (fromIndex == toIndex) return this
        val reordered = clips.toMutableList()
        val moved = reordered.removeAt(fromIndex)
        reordered.add(toIndex, moved)
        return copy(clips = reordered)
    }

    val maxEndPositionMs: Long get() = clips.maxOfOrNull { it.endPositionMs } ?: 0L
}

/** Versioned JSON persistence; unknown/malformed records are skipped safely. */
object OverlayTimelineCodec {
    private const val VERSION = 1

    fun encode(timeline: OverlayTimeline): String {
        val array = JSONArray()
        timeline.clips.forEach { clip ->
            array.put(
                JSONObject()
                    .put("id", clip.id)
                    .put("sourceUri", clip.sourceUri)
                    .put("mediaType", clip.mediaType.name)
                    .put("sourceDurationMs", clip.sourceDurationMs)
                    .put("positionMs", clip.positionMs)
                    .put("trimStartMs", clip.trimStartMs)
                    .put("trimEndMs", clip.trimEndMs)
                    .put("scale", clip.scale.toDouble())
                    .put("offsetX", clip.offsetX.toDouble())
                    .put("offsetY", clip.offsetY.toDouble())
                    .put("opacity", clip.opacity.toDouble())
                    .put("volume", clip.volume.toDouble())
                    .put("muted", clip.muted)
                    .put("removeBackground", clip.removeBackground)
                    .put("label", clip.label)
            )
        }
        return JSONObject().put("version", VERSION).put("clips", array).toString()
    }

    fun decode(raw: String?): OverlayTimeline {
        if (raw.isNullOrBlank()) return OverlayTimeline()
        return runCatching {
            val root = JSONObject(raw)
            if (root.optInt("version", 0) != VERSION) return OverlayTimeline()
            val array = root.optJSONArray("clips") ?: return OverlayTimeline()
            val decoded = buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val clip = runCatching {
                        val sourceDuration = item.getLong("sourceDurationMs")
                        val type = OverlayMediaType.valueOf(item.getString("mediaType"))
                        OverlayClip(
                            id = item.getString("id"),
                            sourceUri = item.getString("sourceUri"),
                            mediaType = type,
                            sourceDurationMs = sourceDuration,
                            positionMs = item.optLong("positionMs", 0L),
                            trimStartMs = item.optLong("trimStartMs", 0L),
                            trimEndMs = item.optLong("trimEndMs", sourceDuration),
                            scale = item.optDouble("scale", 1.0).toFloat(),
                            offsetX = item.optDouble("offsetX", 0.0).toFloat(),
                            offsetY = item.optDouble("offsetY", 0.0).toFloat(),
                            opacity = item.optDouble("opacity", 1.0).toFloat(),
                            volume = item.optDouble("volume", 1.0).toFloat(),
                            muted = item.optBoolean("muted", false),
                            removeBackground = item.optBoolean("removeBackground", false),
                            label = item.optString("label").ifBlank {
                                if (type == OverlayMediaType.IMAGE) "Image" else "Video overlay"
                            }
                        )
                    }.getOrNull()
                    if (clip != null) add(clip)
                }
            }
            OverlayTimeline(decoded.distinctBy { it.id })
        }.getOrDefault(OverlayTimeline())
    }
}
