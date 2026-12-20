package com.gitz.aieditor

/**
 * One item in the final sequential export. timelineStartMs is its position
 * after edits/cuts, not its source-media timestamp.
 */
data class OverlayRenderSegment(
    val footageId: String,
    val timelineStartMs: Long,
    val durationMs: Long
) {
    init {
        require(footageId.isNotBlank())
        require(timelineStartMs >= 0L)
        require(durationMs > 0L)
    }

    val timelineEndMs: Long get() = timelineStartMs + durationMs
}

/**
 * The part of an overlay that belongs on one exported footage item.
 * itemStartMs/itemEndMs are local to that output item; sourceStartMs/sourceEndMs
 * refer to the overlay's original source and preserve its IN/OUT trim.
 */
data class OverlayRenderSlice(
    val overlayId: String,
    val footageId: String,
    val itemStartMs: Long,
    val itemEndMs: Long,
    val sourceStartMs: Long,
    val sourceEndMs: Long
)

/**
 * Maps global edited-timeline overlay intervals onto each sequential output item.
 * Half-open intervals are used throughout: an overlay ending exactly at a cut
 * does not leak into the following item.
 */
object OverlayTimelineMapper {
    fun map(
        overlays: List<OverlayClip>,
        segments: List<OverlayRenderSegment>
    ): List<OverlayRenderSlice> {
        if (overlays.isEmpty() || segments.isEmpty()) return emptyList()
        val orderedSegments = segments.sortedBy { it.timelineStartMs }
        require(orderedSegments.zipWithNext().all { (a, b) ->
            a.timelineEndMs <= b.timelineStartMs
        }) { "Output segments must not overlap." }

        return buildList {
            overlays.forEach { overlay ->
                segments.forEach { segment ->
                    val overlapStart = maxOf(overlay.positionMs, segment.timelineStartMs)
                    val overlapEnd = minOf(overlay.endPositionMs, segment.timelineEndMs)
                    if (overlapEnd > overlapStart) {
                        val offsetInOverlay = overlapStart - overlay.positionMs
                        add(
                            OverlayRenderSlice(
                                overlayId = overlay.id,
                                footageId = segment.footageId,
                                itemStartMs = overlapStart - segment.timelineStartMs,
                                itemEndMs = overlapEnd - segment.timelineStartMs,
                                sourceStartMs = overlay.trimStartMs + offsetInOverlay,
                                sourceEndMs = overlay.trimStartMs + offsetInOverlay + (overlapEnd - overlapStart)
                            )
                        )
                    }
                }
            }
        }
    }
}
