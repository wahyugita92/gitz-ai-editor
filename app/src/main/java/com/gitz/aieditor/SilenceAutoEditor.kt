package com.gitz.aieditor

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.effect.Presentation
import androidx.media3.effect.OverlayEffect
import java.nio.ByteOrder
import kotlin.math.sqrt

@UnstableApi
object SilenceAutoEditor {
    data class Result(
        val clips: List<Pair<Long, Long>>,
        val originalDurationMs: Long,
        val removedMs: Long
    )

    fun analyze(context: Context, uri: Uri): Result {
        val retriever = MediaMetadataRetriever()
        val durationMs = try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            retriever.release()
        }
        require(durationMs > 0L) { "Durasi video tidak terbaca." }

        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrack = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(i)
                val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    audioFormat = candidate
                    break
                }
            }
            require(audioTrack >= 0 && audioFormat != null) { "Video ini tidak memiliki audio untuk dianalisis." }
            extractor.selectTrack(audioTrack)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME)!!
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(audioFormat, null, null, 0)
            decoder.start()

            val voiced = HashMap<Int, Boolean>()
            var inputDone = false
            var outputDone = false
            var outputSampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            var outputChannels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            val info = MediaCodec.BufferInfo()
            var guard = 0

            while (!outputDone && guard++ < 200000) {
                if (!inputDone) {
                    val inputIndex = decoder.dequeueInputBuffer(10000)
                    if (inputIndex >= 0) {
                        val inputBuffer = decoder.getInputBuffer(inputIndex)!!
                        val size = extractor.readSampleData(inputBuffer, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, extractor.sampleFlags)
                            extractor.advance()
                        }
                    }
                }

                when (val outputIndex = decoder.dequeueOutputBuffer(info, 10000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val out = decoder.outputFormat
                        if (out.containsKey(MediaFormat.KEY_SAMPLE_RATE)) outputSampleRate = out.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (out.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) outputChannels = out.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (outputIndex >= 0) {
                        val buffer = decoder.getOutputBuffer(outputIndex)
                        if (buffer != null && info.size > 0 && info.presentationTimeUs >= 0) {
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val pcm = buffer.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            var sumSquares = 0.0
                            var count = 0
                            while (pcm.hasRemaining()) {
                                val sample = pcm.get().toDouble() / 32768.0
                                sumSquares += sample * sample
                                count++
                            }
                            val rms = if (count == 0) 0.0 else sqrt(sumSquares / count)
                            val frameCount = count / outputChannels.coerceAtLeast(1)
                            val chunkMs = (frameCount * 1000L / outputSampleRate.coerceAtLeast(1)).coerceAtLeast(1L)
                            val startBucket = (info.presentationTimeUs / 100000L).toInt()
                            val endBucket = ((info.presentationTimeUs / 1000L + chunkMs) / 100L).toInt()
                            for (bucket in startBucket..endBucket) {
                                if (rms >= 0.018) voiced[bucket] = true
                                else if (!voiced.containsKey(bucket)) voiced[bucket] = false
                            }
                        }
                        outputDone = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        decoder.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }

            val totalBuckets = ((durationMs + 99L) / 100L).toInt()
            val active = (0 until totalBuckets).map { voiced[it] == true }
            val minSilenceBuckets = 5
            val paddingMs = 120L
            val clips = mutableListOf<Pair<Long, Long>>()
            var runStart = -1
            var lastVoice = -1
            var i = 0
            while (i < totalBuckets) {
                if (active[i]) {
                    if (runStart < 0) runStart = i
                    lastVoice = i
                    i++
                } else if (runStart >= 0) {
                    var j = i
                    while (j < totalBuckets && !active[j]) j++
                    val silenceLength = j - i
                    if (silenceLength >= minSilenceBuckets || j >= totalBuckets) {
                        val start = (runStart * 100L - paddingMs).coerceAtLeast(0L)
                        val end = (lastVoice * 100L + 100L + paddingMs).coerceAtMost(durationMs)
                        if (end - start >= 300L) clips.add(start to end)
                        runStart = -1
                    }
                    i = j
                } else {
                    i++
                }
            }
            if (runStart >= 0) {
                val start = (runStart * 100L - paddingMs).coerceAtLeast(0L)
                val end = durationMs
                if (end - start >= 300L) clips.add(start to end)
            }

            val safeClips = if (clips.isEmpty()) listOf(0L to durationMs) else clips
            val keptMs = safeClips.sumOf { it.second - it.first }
            return Result(safeClips, durationMs, (durationMs - keptMs).coerceAtLeast(0L))
        } finally {
            try { decoder?.stop() } catch (_: Exception) { }
            try { decoder?.release() } catch (_: Exception) { }
            extractor.release()
        }
    }

    /**
     * Builds one sequential export track from the ordered footage timeline.
     * Caption timestamps are interpreted on the assembled timeline, then translated
     * back to each source clip's trimmed source-time range before overlays are drawn.
     */
    fun createTimelineEditedItems(
        context: Context,
        footage: List<FootageClip>,
        outputFormat: String,
        captionWords: List<CaptionWord>,
        captionStyle: CaptionStyleConfig,
        visualUri: Uri?,
        visualDurationSeconds: Int,
        voiceEnhancementStrength: Float,
        transitionStyle: String,
        transitionDurationMs: Int,
        transitionConfigs: Map<String, ClipTransitionConfig> = emptyMap(),
        canvasFillMode: Boolean = false,
        zoomKeyframes: List<ZoomKeyframe> = emptyList(),
        overlayClips: List<OverlayClip> = emptyList()
    ): List<EditedMediaItem> {
        require(footage.isNotEmpty()) { "Tambahkan minimal satu footage." }
        val unsupportedTransitions = transitionConfigs.values
            .filter { it.durationMs > 0 && it.style !in setOf("Dip to Black", "Dip to White", "Flash", "Film Burn 1", "Film Burn 2", "Light Leak 1", "Light Leak 2") }
            .map { it.style }.distinct()
        require(unsupportedTransitions.isEmpty()) {
            "Efek ${unsupportedTransitions.joinToString(", ")} belum tersedia untuk render. Pilih salah satu dari 7 transisi yang tersedia atau Cut."
        }
        val renderSegments = footage.mapIndexed { index, clip ->
            OverlayRenderSegment(clip.id, footage.take(index).sumOf { it.durationMs }, clip.durationMs)
        }
        val imageOverlays = overlayClips.filter { it.mediaType == OverlayMediaType.IMAGE }
        val overlaySlicesByFootage = OverlayTimelineMapper.map(imageOverlays, renderSegments)
            .groupBy { it.footageId }
        var timelineOffsetMs = 0L
        return footage.mapIndexed { index, clip ->
            val clipStartOnTimeline = timelineOffsetMs
            val clipEndOnTimeline = clipStartOnTimeline + clip.durationMs
            val localCaptionWords = if (clip.mediaType == FootageMediaType.IMAGE) emptyList() else captionWords.mapNotNull { word ->
                val overlapStart = maxOf(word.startMs, clipStartOnTimeline)
                val overlapEnd = minOf(word.endMs, clipEndOnTimeline)
                if (overlapEnd <= overlapStart) null else CaptionWord(
                    text = word.text,
                    startMs = clip.trimStartMs + (overlapStart - clipStartOnTimeline),
                    endMs = clip.trimStartMs + (overlapEnd - clipStartOnTimeline)
                )
            }
            // Keyframes are authored on the assembled timeline used by Preview.
            // Convert them to source timestamps; still images start at local time zero.
            val clipSourceStartMs = if (clip.mediaType == FootageMediaType.IMAGE) 0L else clip.trimStartMs
            val clipZoomKeyframes = if (zoomKeyframes.isEmpty()) {
                emptyList()
            } else {
                buildList {
                    // Preserve the interpolated state at this clip's start, including
                    // keyframes placed on earlier footage, then retain future points so
                    // interpolation does not stop at this clip's OUT point.
                    ManualZoomEffect.interpolateKeyframe(zoomKeyframes, clipStartOnTimeline)?.let { atStart ->
                        add(atStart.copy(timeMs = clipSourceStartMs))
                    }
                    zoomKeyframes.filter { it.timeMs > clipStartOnTimeline }.forEach { point ->
                        add(point.copy(timeMs = clipSourceStartMs + (point.timeMs - clipStartOnTimeline)))
                    }
                }.distinctBy { it.timeMs }.sortedBy { it.timeMs }
            }
            val previousTransition = if (index > 0) {
                transitionConfigs["${footage[index - 1].id}|${clip.id}"]
            } else null
            val nextTransition = if (index < footage.lastIndex) {
                transitionConfigs["${clip.id}|${footage[index + 1].id}"]
            } else null
            val previousDipColor = when (previousTransition?.style) {
                "Dip to Black" -> android.graphics.Color.BLACK
                "Dip to White" -> android.graphics.Color.WHITE
                else -> null
            }
            val nextDipColor = when (nextTransition?.style) {
                "Dip to Black" -> android.graphics.Color.BLACK
                "Dip to White" -> android.graphics.Color.WHITE
                else -> null
            }
            val previousFadePlan = previousTransition?.let {
                TransitionEdgeFadePlan.create(it.startOffsetMs, it.durationMs, clip.durationMs.toInt())
            }
            val edgeFadeInStartMs = previousFadePlan?.fadeInStartMs ?: 0
            val edgeFadeInDurationMs = previousFadePlan?.fadeInDurationMs ?: 0
            val nextFadePlan = nextTransition?.let {
                TransitionEdgeFadePlan.create(it.startOffsetMs, it.durationMs, clip.durationMs.toInt())
            }
            val edgeFadeOutDurationMs = nextFadePlan?.fadeOutDurationMs ?: 0
            val edgeFadeOutStartMs = nextFadePlan?.fadeOutStartMs ?: clip.durationMs.toInt().coerceAtLeast(0)
            val items = createEditedItems(
                context = context,
                uri = Uri.parse(clip.sourceUri),
                clips = listOf(if (clip.mediaType == FootageMediaType.IMAGE) 0L to clip.durationMs else clip.trimStartMs to clip.trimEndMs),
                enhanceVoice = clip.mediaType == FootageMediaType.VIDEO,
                outputFormat = outputFormat,
                editingStyle = "Standard",
                captionWords = localCaptionWords,
                captionStyle = captionStyle,
                visualUri = if (index == 0) visualUri else null,
                visualDurationSeconds = visualDurationSeconds,
                voiceEnhancementStrength = voiceEnhancementStrength,
                zoomKeyframes = clipZoomKeyframes,
                transitionStyle = "Cut",
                transitionDurationMs = transitionDurationMs,
                edgeFadeInColor = previousDipColor,
                edgeFadeOutColor = nextDipColor,
                edgeFadeInDurationMs = edgeFadeInDurationMs,
                edgeFadeOutDurationMs = edgeFadeOutDurationMs,
                edgeFadeInStartMs = edgeFadeInStartMs,
                edgeFadeOutStartMs = edgeFadeOutStartMs,
                edgeFlashInDurationMs = if (previousTransition?.style == "Flash") edgeFadeInDurationMs else 0,
                edgeFlashOutDurationMs = if (nextTransition?.style == "Flash") edgeFadeOutDurationMs else 0,
                edgeLightBurnInStyle = previousTransition?.style?.takeIf { it.startsWith("Light Leak") || it.startsWith("Film Burn") },
                edgeLightBurnOutStyle = nextTransition?.style?.takeIf { it.startsWith("Light Leak") || it.startsWith("Film Burn") },
                canvasScale = clip.canvasScale,
                canvasOffsetX = clip.canvasOffsetX,
                canvasOffsetY = clip.canvasOffsetY,
                canvasFillMode = canvasFillMode,
                imageInput = clip.mediaType == FootageMediaType.IMAGE,
                timedImageOverlays = overlaySlicesByFootage[clip.id].orEmpty().mapNotNull { slice ->
                    val overlay = imageOverlays.firstOrNull { it.id == slice.overlayId } ?: return@mapNotNull null
                    TimedImageOverlaySpec(
                        uri = Uri.parse(overlay.sourceUri),
                        startMs = slice.itemStartMs,
                        endMs = slice.itemEndMs,
                        scale = overlay.scale,
                        offsetX = overlay.offsetX,
                        offsetY = overlay.offsetY,
                        opacity = overlay.opacity
                    )
                }
            )
            timelineOffsetMs = clipEndOnTimeline
            items
        }.flatten()
    }

    fun createEditedItems(
        context: Context,
        uri: Uri,
        clips: List<Pair<Long, Long>>,
        enhanceVoice: Boolean = false,
        outputFormat: String = "Original",
        editingStyle: String = "Modern",
        captionWords: List<CaptionWord> = emptyList(),
        captionStyle: CaptionStyleConfig = CaptionStyleConfig(),
        visualUri: Uri? = null,
        visualDurationSeconds: Int = 2,
        voiceEnhancementStrength: Float = 0.8f,
        zoomKeyframes: List<ZoomKeyframe> = emptyList(),
        transitionStyle: String = "Cut",
        transitionDurationMs: Int = 350,
        edgeFadeInColor: Int? = null,
        edgeFadeOutColor: Int? = null,
        edgeFadeInDurationMs: Int = 0,
        edgeFadeOutDurationMs: Int = 0,
        edgeFadeInStartMs: Int = 0,
        edgeFadeOutStartMs: Int = 0,
        edgeFlashInDurationMs: Int = 0,
        edgeFlashOutDurationMs: Int = 0,
        edgeLightBurnInStyle: String? = null,
        edgeLightBurnOutStyle: String? = null,
        canvasScale: Float = 1f,
        canvasOffsetX: Float = 0f,
        canvasOffsetY: Float = 0f,
        canvasFillMode: Boolean = false,
        timedImageOverlays: List<TimedImageOverlaySpec> = emptyList(),
        timedImageOverlaysByClip: Map<Int, List<TimedImageOverlaySpec>> = emptyMap(),
        imageInput: Boolean = false
    ): List<EditedMediaItem> {
        var sequenceStartMs = 0L
        return clips.mapIndexed { index, (startMs, endMs) ->
            val currentSequenceStartMs = sequenceStartMs
            sequenceStartMs += (endMs - startMs).coerceAtLeast(0L)
            val itemBuilder = MediaItem.Builder().setUri(uri)
            if (imageInput) {
                itemBuilder.setImageDurationMs((endMs - startMs).coerceAtLeast(1L))
            } else {
                val clipping = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build()
                itemBuilder.setClippingConfiguration(clipping)
            }
            val item = itemBuilder.build()

            val builder = EditedMediaItem.Builder(item)
            if (imageInput) builder.setFrameRate(30).setRemoveAudio(true)
            // Apply the selected aspect ratio to every retained clip.
            val videoEffects = mutableListOf<androidx.media3.common.Effect>()
            val targetAspectRatio = when (outputFormat) {
                "9:16" -> 9f / 16f
                "16:9" -> 16f / 9f
                else -> null
            }
            // First establish the exact output canvas and Fit/Fill layout.
            // Preview applies the user's pinch transform to the already-laid-out PlayerView,
            // so Render must apply the manual transform AFTER Presentation as well.
            if (targetAspectRatio != null) {
                videoEffects.add(Presentation.createForAspectRatio(
                    targetAspectRatio,
                    if (canvasFillMode) Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                    else Presentation.LAYOUT_SCALE_TO_FIT
                ))
            }

            // The combined canvas/keyframe transform is added after the transition effects below.

            if (clips.size > 1 && transitionStyle in setOf("Slide Left", "Slide Right", "Whip Pan Left", "Whip Pan Right")) {
                videoEffects.add(
                    ClipMotionTransitionEffect.create(
                        clipDurationMs = endMs - startMs,
                        transitionDurationMs = transitionDurationMs,
                        style = transitionStyle
                    )
                )
            }

            if (clips.size > 1 && (transitionStyle == "Zoom In" || transitionStyle == "Zoom Out")) {
                videoEffects.add(
                    ClipZoomTransitionEffect.create(
                        clipDurationMs = endMs - startMs,
                        transitionDurationMs = transitionDurationMs,
                        zoomIn = transitionStyle == "Zoom In"
                    )
                )
            }

            if (clips.size > 1 && transitionStyle == "Spin") {
                videoEffects.add(
                    ClipSpinTransitionEffect.create(
                        clipDurationMs = endMs - startMs,
                        transitionDurationMs = transitionDurationMs
                    )
                )
            }
            // Match Preview's single graphicsLayer transform: combine pinch and keyframe
            // scale/pan in one matrix so neither pan offset is multiplied by the other scale.
            val combinedZoom = ManualZoomEffect.createCombined(
                zoomKeyframes, startMs, canvasScale, canvasOffsetX, canvasOffsetY
            )
            if (combinedZoom != null) videoEffects.add(combinedZoom)

            // Cinematic style adds subtle widescreen-style black bars.
            val overlays = mutableListOf<androidx.media3.effect.TextureOverlay>()
            if (index == 0 && visualUri != null) overlays.add(ImageCutawayOverlay(context, visualUri, visualDurationSeconds * 1_000_000L))
            (timedImageOverlays + timedImageOverlaysByClip[index].orEmpty()).forEach { spec ->
                overlays.add(TimedImageCanvasOverlay(context, spec))
            }
            if (editingStyle == "Cinematic") overlays.add(CinematicBarsOverlay())
            if (edgeFadeInColor != null && edgeFadeInDurationMs > 0) {
                overlays.add(ClipFadeOverlay(
                    clipDurationUs = (endMs - startMs).coerceAtLeast(0L) * 1_000L,
                    fadeDurationUs = edgeFadeInDurationMs.toLong() * 1_000L,
                    fadeColor = edgeFadeInColor,
                    fadeInEnabled = true,
                    fadeOutEnabled = false,
                    fadeInStartUs = edgeFadeInStartMs.toLong() * 1_000L
                ))
            }
            if (edgeFadeOutColor != null && edgeFadeOutDurationMs > 0) {
                overlays.add(ClipFadeOverlay(
                    clipDurationUs = (endMs - startMs).coerceAtLeast(0L) * 1_000L,
                    fadeDurationUs = edgeFadeOutDurationMs.toLong() * 1_000L,
                    fadeColor = edgeFadeOutColor,
                    fadeInEnabled = false,
                    fadeOutEnabled = true,
                    fadeOutStartUs = edgeFadeOutStartMs.toLong() * 1_000L
                ))
            }
            if (clips.size == 1) {
                if (edgeFlashInDurationMs > 0) {
                    overlays.add(ClipFlashEdgeOverlay(
                        clipDurationUs = (endMs - startMs).coerceAtLeast(0L) * 1_000L,
                        flashDurationUs = edgeFlashInDurationMs.toLong() * 1_000L,
                        incoming = true
                    ))
                }
                if (edgeFlashOutDurationMs > 0) {
                    overlays.add(ClipFlashEdgeOverlay(
                        clipDurationUs = (endMs - startMs).coerceAtLeast(0L) * 1_000L,
                        flashDurationUs = edgeFlashOutDurationMs.toLong() * 1_000L,
                        incoming = false
                    ))
                }
                if (edgeLightBurnInStyle != null && edgeFadeInDurationMs > 0) {
                    overlays.add(ClipLightBurnOverlay(
                        clipDurationUs = (endMs - startMs).coerceAtLeast(0L) * 1_000L,
                        effectDurationUs = edgeFadeInDurationMs.toLong() * 1_000L,
                        style = edgeLightBurnInStyle,
                        incoming = true,
                        effectStartUs = edgeFadeInStartMs.toLong() * 1_000L
                    ))
                }
                if (edgeLightBurnOutStyle != null && edgeFadeOutDurationMs > 0) {
                    overlays.add(ClipLightBurnOverlay(
                        clipDurationUs = (endMs - startMs).coerceAtLeast(0L) * 1_000L,
                        effectDurationUs = edgeFadeOutDurationMs.toLong() * 1_000L,
                        style = edgeLightBurnOutStyle,
                        incoming = false,
                        effectStartUs = edgeFadeOutStartMs.toLong() * 1_000L
                    ))
                }
            }
            if ((transitionStyle == "Fade through black" || transitionStyle == "Fade through white") && clips.size > 1) {
                overlays.add(ClipFadeOverlay(
                    clipDurationUs = (endMs - startMs).coerceAtLeast(0L) * 1_000L,
                    fadeDurationUs = transitionDurationMs.coerceIn(150, 900).toLong() * 1_000L,
                    fadeColor = if (transitionStyle == "Fade through white") android.graphics.Color.WHITE else android.graphics.Color.BLACK
                ))
            }

            if (transitionStyle == "Flash" && clips.size > 1) {
                overlays.add(ClipFlashOverlay(
                    clipDurationUs = (endMs - startMs).coerceAtLeast(0L) * 1_000L,
                    flashDurationUs = transitionDurationMs.coerceIn(150, 900).toLong() * 1_000L
                ))
            }

            // Remap source-video word timestamps to this clipped item's local timeline.
            if (captionWords.isNotEmpty()) {
                val clipCaptionWords = mapCaptionWordsToClip(captionWords, startMs, endMs)
                if (clipCaptionWords.isNotEmpty()) {
                    overlays.add(
                        CaptionCanvasOverlay(
                            clipCaptionWords,
                            captionStyle,
                            context.resources.getFont(captionStyle.font.androidFontRes()),
                            currentSequenceStartMs,
                            endMs - startMs
                        )
                    )
                }
            }
            if (overlays.isNotEmpty()) videoEffects.add(OverlayEffect(overlays))

            // Podcast polish is applied to every retained clip, with a fresh processor instance per item.
            val audioProcessors = if (enhanceVoice && !imageInput) listOf(PodcastVoiceProcessor(voiceEnhancementStrength)) else emptyList()
            if (audioProcessors.isNotEmpty() || videoEffects.isNotEmpty()) {
                builder.setEffects(Effects(audioProcessors, videoEffects))
            }
            builder.build()
        }
    }
}
