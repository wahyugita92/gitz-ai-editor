package com.gitz.aieditor

import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Intent
import android.content.ClipData
import android.view.View
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.media.MediaMetadataRetriever
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlin.math.sqrt
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.outlined.Redo
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.zIndex
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.media3.transformer.ProgressHolder
import kotlin.math.roundToInt
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Composition
import androidx.media3.transformer.Transformer
import androidx.media3.effect.Presentation
import androidx.media3.ui.PlayerView

private const val TIMELINE_LANE_GAP_DP = 0
private const val TIMELINE_IMAGE_LANE_HEIGHT_DP = 22
private const val TIMELINE_RULER_HEIGHT_DP = 17
private const val TIMELINE_CAPTION_LANE_HEIGHT_DP = 30
private const val TIMELINE_OVERLAY_LANE_HEIGHT_DP = 30
private const val TIMELINE_FOOTAGE_LANE_HEIGHT_DP = 40
private const val TIMELINE_PLACEHOLDER_LANE_HEIGHT_DP = 30
private const val MAX_EDIT_HISTORY_STEPS = 30
private const val MAX_EDIT_HISTORY_BYTES = 8L * 1024L * 1024L

private enum class TimelineDeleteType { FOOTAGE, OVERLAY, CAPTION }
private data class TimelineDeleteTarget(val type: TimelineDeleteType, val id: String, val label: String)

private data class EditHistorySnapshot(
    val footageTimeline: FootageTimeline,
    val transitionConfigs: Map<String, ClipTransitionConfig>,
    val captionWords: List<CaptionWord>,
    val captionStyle: CaptionStyleConfig,
    val format: String,
    val voiceEnhancementStrength: Float,
    val zoomKeyframes: List<ZoomKeyframe>,
    val transitionStyle: String,
    val transitionDurationMs: Int,
    val manualCutRanges: List<Pair<Long, Long>>,
    val visualUri: Uri?,
    val visualDurationSeconds: Int,
    val overlayImageUri: Uri?,
    val overlayTimeline: OverlayTimeline
)

private val Background = Color(0xFF090B10)
private val Panel = Color(0xFF151923)
private val Accent = Color(0xFF8B5CF6)
private val Muted = Color(0xFF9AA3B2)
private val FootagePalette = listOf(
    Color(0xFF2585D8), Color(0xFF9255D8), Color(0xFF269B68), Color(0xFFE58A32), Color(0xFFD94F67),
    Color(0xFF16A6A6), Color(0xFFC5A329), Color(0xFF5269C9), Color(0xFFA65D36), Color(0xFFD34CA5),
    Color(0xFF70A83B), Color(0xFF4B9BC4), Color(0xFF9B75A8), Color(0xFFC45C45), Color(0xFF71818F)
)
private fun footageColor(index: Int): Color = if (index in FootagePalette.indices) FootagePalette[index] else Color.hsv((index * 137.508f) % 360f, 0.68f, 0.84f)

private const val DEFAULT_IMAGE_FOOTAGE_DURATION_MS = 5_000L

private fun detectFootageMediaType(context: android.content.Context, uri: Uri): FootageMediaType? {
    val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()?.lowercase()
    val extension = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase()
    val supportedImage = mimeType in setOf("image/jpeg", "image/png", "image/jpg") || extension in setOf("jpg", "jpeg", "png")
    val looksLikeImage = mimeType?.startsWith("image/") == true || extension in setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "avif")
    return when {
        supportedImage -> FootageMediaType.IMAGE
        looksLikeImage -> null
        else -> FootageMediaType.VIDEO
    }
}

private fun readVideoDuration(context: android.content.Context, uri: Uri): Long {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
    } finally {
        runCatching { retriever.release() }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var appLanguage by remember { mutableStateOf(AppLanguageStore.read(this@MainActivity)) }
            ProvideAppLanguage(
                language = appLanguage,
                onLanguageChange = { selected ->
                    appLanguage = selected
                    AppLanguageStore.write(this@MainActivity, selected)
                }
            ) {
                MaterialTheme(
                    colorScheme = darkColorScheme(
                        primary = Accent,
                        background = Background,
                        surface = Panel,
                        onBackground = Color.White,
                        onSurface = Color.White
                    )
                ) { GitzHome() }
            }
        }
    }
}

@OptIn(UnstableApi::class, ExperimentalFoundationApi::class)
@Composable
private fun GitzHome() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val launchProjectId = remember {
        (context as? android.app.Activity)?.intent?.getStringExtra("project_id")
    }
    val launchProject = remember(launchProjectId) {
        launchProjectId?.let { id -> ProjectStore(context).list().firstOrNull { it.id == id } }
    }
    val launchEditState = remember(launchProjectId, launchProject?.editStateJson) {
        launchProject?.editStateJson?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { org.json.JSONObject(raw) }.getOrNull()
        }
    }
    val savedPreferences = remember(launchProjectId) {
        val targetName = launchProjectId?.let { "gitz_editor_state_$it" } ?: "gitz_editor_state"
        val target = context.getSharedPreferences(targetName, android.content.Context.MODE_PRIVATE)
        if (launchProjectId != null && target.all.isEmpty()) {
            val project = ProjectStore(context).list().firstOrNull { it.id == launchProjectId }
            val legacy = context.getSharedPreferences("gitz_editor_state", android.content.Context.MODE_PRIVATE)
            if (project != null && project.sourceUri.isNotBlank() &&
                legacy.getString("last_video_uri", null) == project.sourceUri
            ) {
                val editor = target.edit()
                legacy.all.forEach { (key, value) ->
                    when (value) {
                        is String -> editor.putString(key, value)
                        is Int -> editor.putInt(key, value)
                        is Long -> editor.putLong(key, value)
                        is Float -> editor.putFloat(key, value)
                        is Boolean -> editor.putBoolean(key, value)
                        is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                    }
                }
                editor.apply()
            }
        }
        target
    }
    val projectStore = remember { ProjectStore(context) }
    var projects by remember { mutableStateOf(projectStore.list()) }
    var showProjectPage by remember { mutableStateOf(false) }
    var createProjectDialogOpen by remember { mutableStateOf(false) }
    var newProjectName by remember { mutableStateOf("") }
    var activeProjectId by remember { mutableStateOf<String?>(launchProjectId) }
    var projectDialogOpen by remember { mutableStateOf(false) }
    var renameProject by remember { mutableStateOf<GitzProject?>(null) }
    var renameProjectName by remember { mutableStateOf("") }
    var deleteProject by remember { mutableStateOf<GitzProject?>(null) }
    var resetEditDialogOpen by remember { mutableStateOf(false) }
    var addMediaDialogOpen by remember { mutableStateOf(false) }
    var clearCacheDialogOpen by remember { mutableStateOf(false) }
    var visualUri by remember {
        mutableStateOf(savedPreferences.getString("visual_uri", null)?.let { saved -> runCatching { Uri.parse(saved) }.getOrNull() })
    }
    var visualDurationSeconds by remember {
        mutableStateOf(savedPreferences.getInt("visual_duration_seconds", 2))
    }
    var overlayImageUri by remember {
        mutableStateOf(savedPreferences.getString("overlay_image_uri", null)?.let { saved -> runCatching { Uri.parse(saved) }.getOrNull() })
    }
    var overlayTimeline by remember {
        mutableStateOf(OverlayTimelineCodec.decode(savedPreferences.getString("overlay_timeline_v1", null)))
    }
    var selectedOverlayClipId by remember { mutableStateOf<String?>(null) }
    var overlaySettingsOpen by remember { mutableStateOf(false) }
    var videoUri by remember {
        mutableStateOf(
            savedPreferences.getString("last_video_uri", launchProject?.sourceUri?.takeIf { it.isNotBlank() })?.let { saved ->
                runCatching { Uri.parse(saved) }.getOrNull()
            }
        )
    }
    fun decodeFootageTimeline(serialized: String): FootageTimeline = FootageTimeline(
        serialized.lines().filter { it.isNotBlank() }.mapIndexedNotNull { rowIndex, row ->
            val parts = row.split("\t")
            if (parts.size < 3) null else runCatching {
                val sourceDuration = parts[2].toLong()
                if (parts.size >= 6) {
                    FootageClip(
                        parts[0], parts[1], sourceDuration,
                        trimStartMs = parts[3].toLong(),
                        trimEndMs = parts[4].toLong(),
                        label = parts[5],
                        colorIndex = parts.getOrNull(6)?.toIntOrNull() ?: rowIndex,
                        canvasScale = parts.getOrNull(7)?.toFloatOrNull()?.coerceIn(0.5f, 4f) ?: 1f,
                        canvasOffsetX = parts.getOrNull(8)?.toFloatOrNull()?.coerceIn(-100f, 100f) ?: 0f,
                        canvasOffsetY = parts.getOrNull(9)?.toFloatOrNull()?.coerceIn(-100f, 100f) ?: 0f,
                        canvasScaleLandscape = parts.getOrNull(10)?.toFloatOrNull()?.coerceIn(0.5f, 4f) ?: 1f,
                        canvasOffsetXLandscape = parts.getOrNull(11)?.toFloatOrNull()?.coerceIn(-100f, 100f) ?: 0f,
                        canvasOffsetYLandscape = parts.getOrNull(12)?.toFloatOrNull()?.coerceIn(-100f, 100f) ?: 0f,
                        mediaType = parts.getOrNull(13)?.let { runCatching { FootageMediaType.valueOf(it) }.getOrNull() } ?: FootageMediaType.VIDEO,
                        backgroundReplacementUri = parts.getOrNull(14)?.takeIf { it.isNotBlank() },
                        backgroundReplacementMediaType = parts.getOrNull(15)?.let { runCatching { BackgroundReplacementMediaType.valueOf(it) }.getOrNull() } ?: BackgroundReplacementMediaType.IMAGE
                    )
                } else FootageClip(parts[0], parts[1], sourceDuration, label = parts.getOrNull(3) ?: "Footage", colorIndex = rowIndex)
            }.getOrNull()
        }
    )
    fun encodeFootageTimeline(timeline: FootageTimeline): String = timeline.clips.joinToString("\n") {
        listOf(
            it.id, it.sourceUri, it.sourceDurationMs.toString(),
            it.trimStartMs.toString(), it.trimEndMs.toString(),
            it.label.replace("\t", " "), it.colorIndex.toString(),
            it.canvasScale.toString(), it.canvasOffsetX.toString(), it.canvasOffsetY.toString(),
            it.canvasScaleLandscape.toString(), it.canvasOffsetXLandscape.toString(), it.canvasOffsetYLandscape.toString(),
            it.mediaType.name, it.backgroundReplacementUri.orEmpty(), it.backgroundReplacementMediaType.name
        ).joinToString("\t")
    }
    val storedTimeline = savedPreferences.getString("footage_timeline_v1", "").orEmpty()
    val initialProjectTimeline = remember(launchProjectId, storedTimeline) {
        val decoded = decodeFootageTimeline(storedTimeline)
        if (decoded.clips.isNotEmpty() || launchProject?.sourceUri.isNullOrBlank()) {
            decoded
        } else {
            val source = launchProject!!.sourceUri
            val uri = Uri.parse(source)
            val mediaType = detectFootageMediaType(context, uri) ?: FootageMediaType.VIDEO
            val duration = if (mediaType == FootageMediaType.IMAGE) DEFAULT_IMAGE_FOOTAGE_DURATION_MS
                else runCatching { readVideoDuration(context, uri) }.getOrDefault(1L).coerceAtLeast(1L)
            FootageTimeline(listOf(FootageClip(
                id = "project_" + launchProject.id,
                sourceUri = source,
                sourceDurationMs = duration,
                label = if (mediaType == FootageMediaType.IMAGE) "Photo 1" else "Video 1",
                colorIndex = 0,
                mediaType = mediaType
            )))
        }
    }
    var footageTimeline by remember { mutableStateOf(initialProjectTimeline) }
    if (storedTimeline.isBlank() && initialProjectTimeline.clips.isNotEmpty()) {
        val serialized = encodeFootageTimeline(initialProjectTimeline)
        savedPreferences.edit().putString("footage_timeline_v1", serialized)
            .putString("footage_timeline_initial_v1", serialized)
            .putString("last_video_uri", initialProjectTimeline.clips.first().sourceUri)
            .apply()
    }
    if (!savedPreferences.contains("footage_timeline_initial_v1") && storedTimeline.isNotBlank()) {
        savedPreferences.edit().putString("footage_timeline_initial_v1", storedTimeline).apply()
    }
    if (!savedPreferences.contains("format_initial_v1")) {
        savedPreferences.edit().putString("format_initial_v1", savedPreferences.getString("format", "9:16") ?: "9:16").apply()
    }
    var transitionConfigs by remember {
        mutableStateOf(
            savedPreferences.getString("clip_transitions_v1", "").orEmpty()
                .lines().filter { it.isNotBlank() }.mapNotNull { line ->
                    val parts = line.split("\t")
                    if (parts.size < 3) null else runCatching {
                        val duration = parts[2].toInt().coerceIn(0, 6000)
                        val startOffset = parts.getOrNull(3)?.toIntOrNull() ?: -(duration / 2)
                        parts[0] to ClipTransitionConfig(parts[1], duration, startOffset)
                    }.getOrNull()
                }.toMap()
        )
    }
    LaunchedEffect(transitionConfigs) {
        savedPreferences.edit().putString(
            "clip_transitions_v1",
            transitionConfigs.entries.joinToString("\n") { (clipId, config) ->
                listOf(clipId, config.style, config.durationMs.toString(), config.startOffsetMs.toString()).joinToString("\t")
            }
        ).apply()
    }
    var pendingReplacementClipId by remember { mutableStateOf<String?>(null) }
    var trimDialogClipId by remember { mutableStateOf<String?>(null) }
    var trimStartDraftMs by remember { mutableStateOf(0L) }
    var trimEndDraftMs by remember { mutableStateOf(1L) }
    var selectedFootageClipId by remember { mutableStateOf(footageTimeline.clips.firstOrNull()?.id) }
    var activeDeleteTarget by remember { mutableStateOf(selectedFootageClipId?.let { TimelineDeleteTarget(TimelineDeleteType.FOOTAGE, it, "Main Video") }) }
    var previewPlayheadPositionMs by remember { mutableStateOf(0L) }
    var previewIsPlaying by remember { mutableStateOf(false) }
    var previewSeekRequestMs by remember { mutableStateOf(0L) }
    var previewSeekRequestToken by remember { mutableStateOf(0L) }
    var previewAutoPlaySeekToken by remember { mutableStateOf(0L) }
    var trimModeActive by remember { mutableStateOf(false) }
    var format by remember { mutableStateOf(launchProject?.outputFormat ?: "9:16") }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var renderProgressPercent by remember { mutableStateOf(0) }
    var renderElapsedMs by remember { mutableStateOf(0L) }
    var renderRemainingMs by remember { mutableStateOf<Long?>(null) }
    var renderPopupOffset by remember { mutableStateOf(IntOffset(18, 92)) }
    var lastExportFile by remember { mutableStateOf<File?>(null) }
    var captionBusy by remember { mutableStateOf(false) }
    var captionStatus by remember { mutableStateOf<String?>(null) }
    var captionSuccessMessage by remember { mutableStateOf<String?>(null) }
    var captionWords by remember(launchProjectId) {
        mutableStateOf(
            launchEditState?.optJSONArray("captionWords")?.let { array ->
                buildList {
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        val text = item.optString("text")
                        val start = item.optLong("startMs", 0L)
                        val end = item.optLong("endMs", 0L)
                        val blockId = item.optString("blockId")
                        val ownerClipId = item.optString("ownerClipId")
                        if (text.isNotBlank() && end > start) add(CaptionWord(text, start, end, blockId, ownerClipId))
                    }
                }
            }?.let { words ->
                ensureCaptionBlockIds(words, launchEditState.optInt("captionWordsPerLine", 3).coerceIn(1, 10))
            }.orEmpty()
        )
    }
    var captionProgress by remember { mutableStateOf(0) }
    var settingsDialogOpen by remember { mutableStateOf(false) }
    var toolDialog by remember { mutableStateOf<String?>(null) }
    var pendingTimelineTransition by remember { mutableStateOf<String?>(null) }
    var selectedTransitionFolder by remember { mutableStateOf("Basic") }
    var groqApiKey by remember { mutableStateOf(GroqApiKeyStore.load(context).orEmpty()) }
    var captionStyle by remember(launchProjectId) {
        mutableStateOf(
            CaptionStyleConfig(
                font = runCatching { CaptionFontPreset.valueOf(launchEditState?.optString("captionFont").orEmpty()) }.getOrDefault(CaptionFontPreset.POPPINS_SEMIBOLD),
                animation = runCatching { CaptionAnimationMode.valueOf(launchEditState?.optString("captionAnimation").orEmpty()) }.getOrDefault(CaptionAnimationMode.WORD_HIGHLIGHT),
                activeWordColor = launchEditState?.optLong("captionActiveColor", 0xFFFFD54FL) ?: 0xFFFFD54FL,
                inactiveWordColor = launchEditState?.optLong("captionInactiveColor", 0xFFFFFFFFL) ?: 0xFFFFFFFFL,
                position = runCatching { CaptionPosition.valueOf(launchEditState?.optString("captionPosition").orEmpty()) }.getOrDefault(CaptionPosition.BOTTOM_CENTER),
                fontSizeSp = (launchEditState?.optDouble("captionFontSize", 16.0) ?: 16.0).toFloat().coerceIn(12f, 48f),
                wordsPerLine = (launchEditState?.optInt("captionWordsPerLine", 3) ?: 3).coerceIn(1, 10),
                offsetX = (launchEditState?.optDouble("captionOffsetX", 0.0) ?: 0.0).toFloat().coerceIn(-0.45f, 0.45f),
                offsetY = (launchEditState?.optDouble("captionOffsetY", 0.0) ?: 0.0).toFloat().coerceIn(-0.45f, 0.45f)
            )
        )
    }
    var captionFontMenuOpen by remember { mutableStateOf(false) }
    var captionAnimationMenuOpen by remember { mutableStateOf(false) }
    var captionPositionMenuOpen by remember { mutableStateOf(false) }
    var captionColorMenuOpen by remember { mutableStateOf(false) }
    var groqSettingsExpanded by remember { mutableStateOf(false) }
    var customCaptionColorHex by remember { mutableStateOf("FFD54F") }
    var editingCaptionBlockId by remember { mutableStateOf<String?>(null) }
    var editingCaptionLineText by remember { mutableStateOf("") }
    var editingCaptionLineOriginalText by remember { mutableStateOf("") }
    var voiceEnhancementStrength by remember { mutableStateOf(0.8f) }
    var zoomKeyframes by remember { mutableStateOf<List<ZoomKeyframe>>(emptyList()) }
    // Keep the newest pinch transform available to Render immediately; the persisted timeline is debounced. 
    var liveCanvasTransforms by remember { mutableStateOf<Map<String, Triple<Float, Float, Float>>>(emptyMap()) }
    var transitionStyle by remember { mutableStateOf("Cut") }
    var transitionDurationMs by remember { mutableStateOf(350) }
    var keyframeTimeInput by remember { mutableStateOf("0") }
    var keyframeScaleInput by remember { mutableStateOf("1.15") }
    var keyframeXInput by remember { mutableStateOf("0") }
    var keyframeYInput by remember { mutableStateOf("0") }
    var manualCutStartInput by remember { mutableStateOf("0") }
    var manualCutEndInput by remember { mutableStateOf("2") }
    var manualCutRanges by remember { mutableStateOf<List<Pair<Long, Long>>>(emptyList()) }
    var previewClips by remember { mutableStateOf<List<Pair<Long, Long>>?>(null) }
    var previewGeneration by remember { mutableStateOf(0L) }
    var previewBusy by remember { mutableStateOf(false) }
    var previewStatus by remember { mutableStateOf<String?>(null) }
    var backgroundPreviewBusy by remember { mutableStateOf(false) }
    var backgroundPreviewGeneration by remember { mutableStateOf(0L) }
    var backgroundPreviewUris by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val backgroundPreviewScope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val transcriptLines = remember(captionWords, captionStyle.wordsPerLine) {
        buildCaptionLines(captionWords, captionStyle.wordsPerLine)
    }
    fun saveCaptionDraft(): Boolean {
        val blockId = editingCaptionBlockId ?: return false
        val currentBlock = buildCaptionBlocksById(captionWords).firstOrNull { it.id == blockId }
            ?: return false
        if (editingCaptionLineText == editingCaptionLineOriginalText) return true
        return runCatching {
            replaceCaptionBlockText(captionWords, blockId, editingCaptionLineText)
        }.onSuccess { updated ->
            captionWords = updated
            val resolvedBlock = buildCaptionBlocksById(updated).firstOrNull { it.id == currentBlock.id }
                ?: return@onSuccess
            editingCaptionBlockId = resolvedBlock.id
            editingCaptionLineText = resolvedBlock.text
            editingCaptionLineOriginalText = editingCaptionLineText
            captionStatus = "Captions text updated."
        }.onFailure { error ->
            captionStatus = "Unable to save captions: " + (error.message ?: "check the text")
        }.isSuccess
    }
    var undoHistory by remember { mutableStateOf<List<EditHistorySnapshot>>(emptyList()) }
    var redoHistory by remember { mutableStateOf<List<EditHistorySnapshot>>(emptyList()) }
    var lastHistorySnapshot by remember { mutableStateOf<EditHistorySnapshot?>(null) }
    var pendingDeleteTarget by remember { mutableStateOf<TimelineDeleteTarget?>(null) }
    var rememberDeleteChoice by remember { mutableStateOf(false) }
    var dontShowDeleteConfirmation by remember { mutableStateOf(context.getSharedPreferences("gitz_editor_preferences", android.content.Context.MODE_PRIVATE).getBoolean("skip_delete_confirmation", false)) }
    val currentEditSnapshot = EditHistorySnapshot(
        footageTimeline = footageTimeline,
        transitionConfigs = transitionConfigs.toMap(),
        captionWords = captionWords.toList(),
        captionStyle = captionStyle,
        format = format,
        voiceEnhancementStrength = voiceEnhancementStrength,
        zoomKeyframes = zoomKeyframes.toList(),
        transitionStyle = transitionStyle,
        transitionDurationMs = transitionDurationMs,
        manualCutRanges = manualCutRanges.toList(),
        visualUri = visualUri,
        visualDurationSeconds = visualDurationSeconds,
        overlayImageUri = overlayImageUri,
        overlayTimeline = overlayTimeline
    )

    fun estimateHistorySnapshotBytes(snapshot: EditHistorySnapshot): Long {
        var bytes = 512L
        snapshot.footageTimeline.clips.forEach { clip ->
            bytes += 160L + (clip.id.length + clip.sourceUri.length + clip.label.length) * 2L
        }
        snapshot.transitionConfigs.forEach { (clipId, config) ->
            bytes += 96L + (clipId.length + config.style.length) * 2L
        }
        snapshot.captionWords.forEach { word ->
            bytes += 48L + word.text.length * 2L
        }
        bytes += 128L // Captions style and format values.
        bytes += snapshot.format.length * 2L
        bytes += snapshot.zoomKeyframes.size * 96L
        bytes += snapshot.manualCutRanges.size * 32L
        bytes += snapshot.visualUri?.toString()?.length?.times(2L) ?: 0L
        bytes += snapshot.overlayImageUri?.toString()?.length?.times(2L) ?: 0L
        snapshot.overlayTimeline.clips.forEach { clip -> bytes += 192L + (clip.id.length + clip.sourceUri.length + clip.label.length) * 2L }
        return bytes
    }

    fun trimHistoryToBudget() {
        fun totalHistoryBytes(): Long =
            undoHistory.sumOf { estimateHistorySnapshotBytes(it) } +
                redoHistory.sumOf { estimateHistorySnapshotBytes(it) } +
                (lastHistorySnapshot?.let { estimateHistorySnapshotBytes(it) } ?: 0L)

        while (
            undoHistory.size + redoHistory.size > MAX_EDIT_HISTORY_STEPS ||
            totalHistoryBytes() > MAX_EDIT_HISTORY_BYTES
        ) {
            // Drop the oldest reachable edit first. Undo is stored oldest-to-newest;
            // redo's next item is at the end, so it is oldest when Undo is empty.
            if (undoHistory.isNotEmpty()) {
                undoHistory = undoHistory.drop(1)
            } else if (redoHistory.isNotEmpty()) {
                redoHistory = redoHistory.dropLast(1)
            } else {
                break
            }
        }
    }

    fun applyHistorySnapshot(snapshot: EditHistorySnapshot) {
        footageTimeline = snapshot.footageTimeline
        val restoredSelection = selectedFootageClipId
            ?.takeIf { id -> snapshot.footageTimeline.clips.any { it.id == id } }
            ?: snapshot.footageTimeline.clips.firstOrNull()?.id
        selectedFootageClipId = restoredSelection
        videoUri = snapshot.footageTimeline.clips
            .firstOrNull { it.id == restoredSelection }
            ?.sourceUri?.let(Uri::parse)
        savedPreferences.edit()
            .putString("footage_timeline_v1", encodeFootageTimeline(snapshot.footageTimeline))
            .putString("last_video_uri", videoUri?.toString())
            .apply()
        transitionConfigs = snapshot.transitionConfigs.toMap()
        captionWords = snapshot.captionWords
        captionStyle = snapshot.captionStyle
        format = snapshot.format
        voiceEnhancementStrength = snapshot.voiceEnhancementStrength
        zoomKeyframes = snapshot.zoomKeyframes
        transitionStyle = snapshot.transitionStyle
        transitionDurationMs = snapshot.transitionDurationMs
        manualCutRanges = snapshot.manualCutRanges
        visualUri = snapshot.visualUri
        visualDurationSeconds = snapshot.visualDurationSeconds
        overlayImageUri = snapshot.overlayImageUri
        overlayTimeline = snapshot.overlayTimeline
        savedPreferences.edit().putString("overlay_image_uri", overlayImageUri?.toString())
            .putString("overlay_timeline_v1", OverlayTimelineCodec.encode(overlayTimeline)).apply()
        previewClips = null
        previewGeneration += 1L
        previewStatus = "Editing changes restored."
    }

    fun undoEdit() {
        val target = undoHistory.lastOrNull() ?: return
        val current = lastHistorySnapshot ?: currentEditSnapshot
        undoHistory = undoHistory.dropLast(1)
        redoHistory = redoHistory + current
        lastHistorySnapshot = target
        applyHistorySnapshot(target)
        trimHistoryToBudget()
    }

    fun redoEdit() {
        val target = redoHistory.lastOrNull() ?: return
        val current = lastHistorySnapshot ?: currentEditSnapshot
        redoHistory = redoHistory.dropLast(1)
        undoHistory = undoHistory + current
        lastHistorySnapshot = target
        applyHistorySnapshot(target)
        trimHistoryToBudget()
    }

    fun prepareEditPreview(source: Uri) {
        if (previewBusy || isExporting) return
        previewBusy = true
        previewStatus = "Analyzing pauses for preview..."
        Thread {
            try {
                val analysis = SilenceAutoEditor.analyze(context.applicationContext, source)
                val keptClips = subtractClipRanges(analysis.clips, manualCutRanges)
                require(keptClips.isNotEmpty()) { "No footage remains after manual cuts." }
                mainHandler.post {
                    previewClips = keptClips
                    previewGeneration += 1L
                    previewBusy = false
                    previewStatus = "Preview ready: ${keptClips.size} clips · pauses and manual cuts applied."
                }
            } catch (error: Throwable) {
                mainHandler.post {
                    previewBusy = false
                    previewStatus = "Failed to prepare preview: " + (error.message ?: error.javaClass.simpleName)
                }
            }
        }.start()
    }

    fun runCaptionTranscription(footage: List<FootageClip>, apiKey: String) {
        captionStatus = "Preparing ${footage.count { it.mediaType == FootageMediaType.VIDEO }} videos for Auto Captions..."
        Thread {
            try {
                val words = GroqTranscriptionPipeline.transcribeTimeline(
                    context.applicationContext,
                    footage,
                    apiKey,
                    onClipStarted = { clip, total ->
                        mainHandler.post { captionStatus = "Analyzing footage $clip of $total..." }
                    },
                    onChunkStarted = { clip, chunk ->
                        mainHandler.post { captionStatus = "Footage $clip · uploading audio segment $chunk..." }
                    },
                    onChunkCompleted = { clip, chunk, wordsFound ->
                        mainHandler.post { captionStatus = "Footage $clip · segment $chunk complete · $wordsFound words." }
                    }
                )
                mainHandler.post {
                    // Updating captionWords recomposes the overlay directly. Do not restart ExoPlayer:
                    // older devices can stall while preparing the same video again.
                    captionWords = ensureCaptionBlockIds(words, captionStyle.wordsPerLine)
                    captionBusy = false
                    captionStatus = if (words.isEmpty()) {
                        "No speech was detected for captions. Try a video with clearer audio."
                    } else {
                        "Auto Captions created · ${words.size} words."
                    }
                    captionSuccessMessage = if (words.isNotEmpty()) {
                        "Auto Captions created!\n\n${words.size} words recognized. Captionss are now active in the preview and will be included in the MP4 render."
                    } else null
                }
            } catch (error: Throwable) {
                val root = generateSequence(error) { it.cause }.last()
                val detail = when (root) {
                    is java.net.UnknownHostException -> "Unable to connect to the internet/DNS. Check your connection and try again."
                    is java.net.SocketTimeoutException -> "Connection to Groq timed out. Try another network or try again later."
                    is javax.net.ssl.SSLException -> "HTTPS connection to Groq failed: " + (root.message ?: "certificate or network issue")
                    is java.io.IOException -> "Failed to read or upload audio: " + (root.message ?: root.javaClass.simpleName)
                    else -> error.message ?: error.javaClass.simpleName
                }
                mainHandler.post {
                    captionBusy = false
                    captionStatus = "Auto Captions failed: $detail"
                }
            }
        }.start()
    }

    fun startCaption() {
        if (captionBusy) return
        val apiKey = groqApiKey.trim()
        if (apiKey.isBlank()) {
            captionStatus = "Enter your Groq API key in Caption Settings first."
            toolDialog = "caption"
            return
        }
        val sources = footageTimeline.clips.ifEmpty {
            listOfNotNull(videoUri?.let { uri ->
                runCatching {
                    val type = detectFootageMediaType(context, uri) ?: error("Unsupported image format. Use JPG, JPEG, or PNG.")
                    val duration = if (type == FootageMediaType.IMAGE) DEFAULT_IMAGE_FOOTAGE_DURATION_MS else readVideoDuration(context, uri)
                    FootageClip("single-${uri.hashCode()}", uri.toString(), duration, label = "Footage", mediaType = type)
                }.getOrNull()
            })
        }
        if (sources.none { it.mediaType == FootageMediaType.VIDEO }) {
            captionStatus = "Add a video before creating Auto Captionss."
            return
        }
        captionBusy = true
        captionProgress = 0
        // Keep the previous transcript visible until the replacement succeeds.
        // A failed re-transcription must not erase captions the user already edited.
        runCaptionTranscription(sources, apiKey)
    }

    val visualPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
            } catch (_: UnsupportedOperationException) {
            }
            visualUri = uri
            savedPreferences.edit().putString("visual_uri", uri.toString()).apply()
        }
    }

    fun persistFootageTimeline(timeline: FootageTimeline) {
        footageTimeline = timeline
        savedPreferences.edit().putString("footage_timeline_v1", encodeFootageTimeline(timeline)).apply()
    }
    fun persistOverlayTimeline(updated: OverlayTimeline) {
        overlayTimeline = updated
        savedPreferences.edit().putString("overlay_timeline_v1", OverlayTimelineCodec.encode(updated)).apply()
    }

    fun deleteTimelineTarget(target: TimelineDeleteTarget) {
        when (target.type) {
            TimelineDeleteType.FOOTAGE -> {
                val previousClips = footageTimeline.clips
                val targetIndex = previousClips.indexOfFirst { it.id == target.id }
                if (targetIndex < 0) return
                val updated = footageTimeline.remove(target.id)
                captionWords = rebaseCaptionWordsForTimeline(captionWords, previousClips, updated.clips)
                val oldBoundaries = previousClips.zipWithNext().map { pair -> pair.first.id + "|" + pair.second.id }.toSet()
                val newBoundaries = updated.clips.zipWithNext().map { pair -> pair.first.id + "|" + pair.second.id }.toSet()
                transitionConfigs = transitionConfigs.filterKeys { it in (oldBoundaries intersect newBoundaries) }
                persistFootageTimeline(updated)
                val nextClip = updated.clips.getOrNull(targetIndex) ?: updated.clips.lastOrNull()
                selectedFootageClipId = nextClip?.id
                videoUri = nextClip?.sourceUri?.let(Uri::parse)
                savedPreferences.edit().putString("last_video_uri", videoUri?.toString()).apply()
                previewClips = null
                previewGeneration += 1L
                val duration = updated.clips.sumOf { it.durationMs }.coerceAtLeast(1L)
                previewPlayheadPositionMs = previewPlayheadPositionMs.coerceIn(0L, (duration - 1L).coerceAtLeast(0L))
                previewSeekRequestMs = previewPlayheadPositionMs
                previewSeekRequestToken += 1L
            }
            TimelineDeleteType.OVERLAY -> {
                if (overlayTimeline.clips.none { it.id == target.id }) return
                persistOverlayTimeline(overlayTimeline.remove(target.id))
                if (selectedOverlayClipId == target.id) { selectedOverlayClipId = null; overlaySettingsOpen = false }
            }
            TimelineDeleteType.CAPTION -> {
                if (captionWords.none { it.blockId == target.id }) return
                captionWords = captionWords.filterNot { it.blockId == target.id }
                if (editingCaptionBlockId == target.id) editingCaptionBlockId = null
            }
        }
        activeDeleteTarget = null
        pendingDeleteTarget = null
    }

    fun requestDeleteSelected() {
        val target = activeDeleteTarget ?: return
        if (dontShowDeleteConfirmation) deleteTimelineTarget(target)
        else { rememberDeleteChoice = false; pendingDeleteTarget = target }
    }

    fun addOverlayMedia(uri: Uri, isVideo: Boolean) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val sourceDuration = if (isVideo) runCatching { readVideoDuration(context, uri) }.getOrDefault(1L).coerceAtLeast(1L) else 5000L
        val clip = OverlayClip(
            id = "overlay_" + System.nanoTime().toString(),
            sourceUri = uri.toString(),
            mediaType = if (isVideo) OverlayMediaType.VIDEO else OverlayMediaType.IMAGE,
            sourceDurationMs = sourceDuration,
            positionMs = previewPlayheadPositionMs.coerceAtLeast(0L),
            trimEndMs = sourceDuration,
            label = if (isVideo) "Video Overlay" else "Image Overlay"
        )
        persistOverlayTimeline(overlayTimeline.add(clip))
        selectedOverlayClipId = clip.id
        previewStatus = if (isVideo) "Video added to the OVERLAY track." else "Image added to the OVERLAY track."
    }

    val overlayImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) addOverlayMedia(uri, false)
    }
    val overlayVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) addOverlayMedia(uri, true)
    }

    val footagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val firstNewColorIndex = (footageTimeline.clips.maxOfOrNull { it.colorIndex } ?: -1) + 1
            val additions = uris.mapIndexedNotNull { index, uri ->
                try {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: SecurityException) {
                } catch (_: UnsupportedOperationException) {
                }
                runCatching {
                    val mediaType = detectFootageMediaType(context, uri) ?: return@mapIndexedNotNull null
                    FootageClip(
                        id = "clip_" + System.nanoTime().toString() + "_" + footageTimeline.clips.size,
                        sourceUri = uri.toString(),
                        sourceDurationMs = if (mediaType == FootageMediaType.IMAGE) DEFAULT_IMAGE_FOOTAGE_DURATION_MS else readVideoDuration(context, uri),
                        label = (if (mediaType == FootageMediaType.IMAGE) "Photo " else "Video ") + (footageTimeline.clips.size + index + 1),
                        colorIndex = firstNewColorIndex + index,
                        mediaType = mediaType
                    )
                }.getOrNull()
            }
            if (additions.isNotEmpty()) {
                val wasEmpty = footageTimeline.clips.isEmpty()
                var updated = footageTimeline
                additions.forEach { updated = updated.add(it) }
                val baseline = decodeFootageTimeline(savedPreferences.getString("footage_timeline_initial_v1", "").orEmpty())
                var updatedBaseline = baseline
                additions.forEach { clip -> updatedBaseline = updatedBaseline.add(clip) }
                savedPreferences.edit().putString("footage_timeline_initial_v1", encodeFootageTimeline(updatedBaseline)).apply()
                persistFootageTimeline(updated)
                if (wasEmpty) {
                    val first = Uri.parse(additions.first().sourceUri)
                    videoUri = first
                    savedPreferences.edit().putString("last_video_uri", first.toString()).apply()
                }
                selectedFootageClipId = additions.last().id
                captionStatus = "Footage added to the Timeline."
            }
        }
    }

    val replaceFootagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val clipId = pendingReplacementClipId
        pendingReplacementClipId = null
        if (uri != null && clipId != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
            } catch (_: UnsupportedOperationException) {
            }
            runCatching {
                val mediaType = detectFootageMediaType(context, uri) ?: error("Unsupported image format. Use JPG, JPEG, or PNG.")
                val duration = if (mediaType == FootageMediaType.IMAGE) DEFAULT_IMAGE_FOOTAGE_DURATION_MS else readVideoDuration(context, uri)
                val currentClip = footageTimeline.clips.firstOrNull { it.id == clipId }
                    ?: error("The clip to replace could not be found.")
                val updated = footageTimeline.replaceSource(
                    clipId = clipId,
                    sourceUri = uri.toString(),
                    sourceDurationMs = duration,
                    label = if (mediaType == FootageMediaType.IMAGE) "Photo" else "Video",
                    mediaType = mediaType
                )
                persistFootageTimeline(updated)
                if (videoUri?.toString() == currentClip.sourceUri) {
                    videoUri = uri
                    savedPreferences.edit().putString("last_video_uri", uri.toString()).apply()
                }
                previewClips = null
                previewGeneration += 1L
                val attachedCaptions = rebaseCaptionWordsForTimeline(captionWords, footageTimeline.clips, footageTimeline.clips)
                captionWords = attachedCaptions.filterNot { it.ownerClipId == clipId }
                captionStatus = "Footage replaced. Captions for that clip were removed; captions on other clips were kept."
                previewStatus = "Footage source updated."
            }.onFailure { error ->
                captionStatus = "Failed to replace footage: " + (error.message ?: error.javaClass.simpleName)
            }
        }
    }

    // Initial import supports selecting several videos in one picker session.
    // Keep this separate from footagePicker, which appends clips to an existing timeline.
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val importedClips = uris.mapIndexedNotNull { index, uri ->
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    // The URI can still be used for the current session.
                } catch (_: UnsupportedOperationException) {
                    // Some document providers do not support persistable grants.
                }
                runCatching {
                    val mediaType = detectFootageMediaType(context, uri) ?: return@mapIndexedNotNull null
                    val duration = if (mediaType == FootageMediaType.IMAGE) DEFAULT_IMAGE_FOOTAGE_DURATION_MS else readVideoDuration(context, uri)
                    FootageClip(
                        id = "clip_" + System.nanoTime().toString() + "_" + index,
                        sourceUri = uri.toString(),
                        sourceDurationMs = duration,
                        label = (if (mediaType == FootageMediaType.IMAGE) "Photo " else "Video ") + (index + 1),
                        colorIndex = index,
                        mediaType = mediaType
                    )
                }.getOrNull()
            }

            if (importedClips.isNotEmpty()) {
                val firstUri = Uri.parse(importedClips.first().sourceUri)
                var importedTimeline = FootageTimeline()
                importedClips.forEach { clip ->
                    importedTimeline = importedTimeline.add(clip)
                }
                persistFootageTimeline(importedTimeline)
                savedPreferences.edit()
                    .putString("footage_timeline_initial_v1", encodeFootageTimeline(importedTimeline))
                    .putString("format_initial_v1", format)
                    .apply()
                videoUri = firstUri
                savedPreferences.edit().putString("last_video_uri", firstUri.toString()).apply()
                selectedFootageClipId = importedClips.first().id
                val existingProject = projectStore.list().firstOrNull { it.id == activeProjectId }
                if (existingProject != null) {
                    runCatching {
                        projectStore.update(existingProject.copy(sourceUri = firstUri.toString(), outputFormat = format))
                    }
                } else {
                    val createdProject = runCatching {
                        projectStore.create("Project " + (projectStore.list().size + 1), firstUri.toString(), format)
                    }.getOrNull()
                    activeProjectId = createdProject?.id
                }
                projects = projectStore.list()
                previewClips = null
                previewGeneration += 1L
                previewStatus = null
                captionWords = emptyList()
                captionStatus = null
                manualCutRanges = emptyList()
            } else {
                captionStatus = "Unable to read the video. Try selecting another video file."
            }
        }
    }


    val renderAction: () -> Unit = {
                val source = videoUri
                if (source != null && !isExporting) {
                    val enhanceVoice = true
                    isExporting = true
                    renderProgressPercent = 0
                    renderElapsedMs = 0L
                    renderRemainingMs = null
                    exportMessage = null
                    Thread {
                        val backgroundReplacementFiles = mutableListOf<File>()
                        try {
                            // Render the saved footage order as one sequential Media3 sequence.
                            val baseRenderTimeline = footageTimeline.clips.map { clip ->
                                val formatClip = if (format == "16:9") clip.copy(canvasScale = clip.canvasScaleLandscape, canvasOffsetX = clip.canvasOffsetXLandscape, canvasOffsetY = clip.canvasOffsetYLandscape) else clip
                                val live = liveCanvasTransforms[format + "|" + clip.id]
                                if (live == null) formatClip else formatClip.copy(canvasScale = live.first, canvasOffsetX = live.second, canvasOffsetY = live.third)
                            }
                            require(baseRenderTimeline.isNotEmpty()) { "Add footage before rendering." }
                            val renderTimeline = baseRenderTimeline.map { clip ->
                                if (clip.mediaType != FootageMediaType.VIDEO || clip.backgroundReplacementUri.isNullOrBlank()) {
                                    clip
                                } else {
                                    val renderedBackgroundFile = File(
                                        context.cacheDir,
                                        "gitz_bg_" + clip.id.replace(Regex("[^A-Za-z0-9_-]"), "_") + "_" + System.currentTimeMillis() + ".mp4"
                                    )
                                    backgroundReplacementFiles.add(renderedBackgroundFile)
                                    renderBackgroundReplacementClip(context, clip, renderedBackgroundFile)
                                }
                            }
                            val totalDurationMs: Long
                            val removedDurationMs: Long
                            val outputClipCount: Int
                            val renderSegments: List<OverlayRenderSegment>
                            val editedItems = if (renderTimeline.size == 1) {
                                // A single timeline footage is exported as-is; do not silently run
                                // silence analysis/Auto Cut unless the user explicitly chooses that workflow.
                                // Preserve the saved IN/OUT trim and any manual cut ranges.
                                val onlyClip = renderTimeline.single()
                                val sourceUri = Uri.parse(onlyClip.sourceUri)
                                val finalClips = if (onlyClip.mediaType == FootageMediaType.IMAGE) {
                                    listOf(0L to onlyClip.durationMs)
                                } else subtractClipRanges(
                                    listOf(onlyClip.trimStartMs to onlyClip.trimEndMs),
                                    manualCutRanges
                                )
                                require(finalClips.isNotEmpty()) {
                                    "No footage remains after trimming and manual cuts."
                                }
                                totalDurationMs = onlyClip.sourceDurationMs
                                removedDurationMs = (onlyClip.sourceDurationMs -
                                    finalClips.sumOf { it.second - it.first }).coerceAtLeast(0L)
                                outputClipCount = finalClips.size
                                var singleTimelineOffsetMs = 0L
                                val singleRenderSegments = finalClips.mapIndexed { index, range ->
                                    val segment = OverlayRenderSegment(
                                        footageId = "single-$index",
                                        timelineStartMs = singleTimelineOffsetMs,
                                        durationMs = range.second - range.first
                                    )
                                    singleTimelineOffsetMs += segment.durationMs
                                    segment
                                }
                                renderSegments = singleRenderSegments
                                SilenceAutoEditor.createEditedItems(
                                    context, sourceUri, finalClips, enhanceVoice, format, "Standard",
                                    captionWords, captionStyle, visualUri,
                                    visualDurationSeconds, voiceEnhancementStrength, zoomKeyframes,
                                    transitionStyle, transitionDurationMs,
                                    canvasScale = onlyClip.canvasScale,
                                    canvasOffsetX = onlyClip.canvasOffsetX,
                                    canvasOffsetY = onlyClip.canvasOffsetY,
                                    canvasFillMode = false,
                                    imageInput = onlyClip.mediaType == FootageMediaType.IMAGE,
                                )
                            } else {
                                // For multiple sources, keep each clip intact and preserve timeline order.
                                // Auto Cut is deliberately not applied across unrelated source files.
                                totalDurationMs = renderTimeline.sumOf { it.durationMs }
                                removedDurationMs = 0L
                                outputClipCount = renderTimeline.size
                                var multiTimelineOffsetMs = 0L
                                renderSegments = renderTimeline.map { clip ->
                                    OverlayRenderSegment(
                                        footageId = clip.id,
                                        timelineStartMs = multiTimelineOffsetMs,
                                        durationMs = clip.durationMs
                                    ).also { multiTimelineOffsetMs += it.durationMs }
                                }
                                SilenceAutoEditor.createTimelineEditedItems(
                                    context = context,
                                    footage = renderTimeline,
                                    outputFormat = format,
                                    captionWords = captionWords,
                                    captionStyle = captionStyle,
                                    visualUri = visualUri,
                                    visualDurationSeconds = visualDurationSeconds,
                                    voiceEnhancementStrength = voiceEnhancementStrength,
                                    transitionStyle = transitionStyle,
                                    transitionDurationMs = transitionDurationMs,
                                    transitionConfigs = transitionConfigs,
                                    canvasFillMode = false,
                                    zoomKeyframes = zoomKeyframes,
                                    overlayClips = emptyList()
                                )
                            }
                            val moviesFolder = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
                            val folder = File(moviesFolder, "Gitz AI Editor").apply { mkdirs() }
                            val output = File(folder, "Gitz_Render_" + System.currentTimeMillis() + ".mp4")
                            // Run every Transformer operation on one dedicated Looper.
                            // Media3 requires Transformer to be accessed from the same thread
                            // on which it was created.
                            val transformerThread = HandlerThread("GitzTransformer").apply { start() }
                            val transformerHandler = Handler(transformerThread.looper)
                            val mainHandler = Handler(Looper.getMainLooper())

                            transformerHandler.post {
                                try {
                                    val videoSequence = EditedMediaItemSequence.Builder(editedItems).build()
                                    val overlayLayerPlans = OverlayCompositionLayerPlanner.plan(
                                        overlayTimeline.clips,
                                        renderSegments
                                    )
                                    val builtOverlayLayers = OverlayCompositionLayerFactory.build(
                                        overlayLayerPlans,
                                        renderSegments.maxOfOrNull { it.timelineEndMs } ?: 0L
                                    )
                                    // Media3's compositor draws the first registered sequence on top.
                                    // Reverse the OVERLAY track order, then place main VIDEO at the bottom.
                                    val compositionSequences = buildList {
                                        builtOverlayLayers.asReversed().forEach { add(it.sequence) }
                                        add(videoSequence)
                                    }
                                    val compositionBuilder = Composition.Builder(compositionSequences)
                                    if (builtOverlayLayers.isNotEmpty()) {
                                        compositionBuilder.setVideoCompositorSettings(
                                            OverlayCompositionLayerFactory.compositorSettings(
                                                builtOverlayLayers
                                            )
                                        )
                                    }
                                    val composition = compositionBuilder.build()
                                    var progressPoller: Runnable? = null
                                    val renderStartedAtMs = SystemClock.elapsedRealtime()
                                    val transformer = Transformer.Builder(context)
                                        .addListener(object : Transformer.Listener {
                                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                                progressPoller?.let(transformerHandler::removeCallbacks)
                                                backgroundReplacementFiles.forEach { it.delete() }
                                                val elapsed = SystemClock.elapsedRealtime() - renderStartedAtMs
                                                val removedSeconds = removedDurationMs / 1000.0
                                                val message = "MP4 RENDER COMPLETE!\n\nTimeline duration: ${totalDurationMs / 1000.0} seconds\nRemoved duration: ${"%.1f".format(java.util.Locale.US, removedSeconds)} seconds\nClip count: ${outputClipCount}\n\nMP4 file saved at:\n${output.absolutePath}\n\n${if (enhanceVoice) "Podcast Voice Enhance: aktif (noise reduction ringan, EQ, compression, limiter)." else "Voice enhancement selalu aktif."}"
                                                mainHandler.post {
                                                    renderProgressPercent = 100
                                                    renderElapsedMs = elapsed
                                                    renderRemainingMs = 0L
                                                    isExporting = false
                                                    lastExportFile = output
                                                    exportMessage = message
                                                    runCatching {
                                                        val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
                                                        tone.startTone(ToneGenerator.TONE_PROP_ACK, 450)
                                                        mainHandler.postDelayed({ tone.release() }, 700L)
                                                    }
                                                }
                                                transformerThread.quitSafely()
                                            }

                                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                                progressPoller?.let(transformerHandler::removeCallbacks)
                                                backgroundReplacementFiles.forEach { it.delete() }
                                                val message = "Failed to render MP4: " + (exportException.message ?: "unsupported video format")
                                                mainHandler.post {
                                                    isExporting = false
                                                    exportMessage = message
                                                }
                                                transformerThread.quitSafely()
                                            }
                                        }).build()
                                    val progressHolder = ProgressHolder()
                                    progressPoller = object : Runnable {
                                        override fun run() {
                                            val elapsed = SystemClock.elapsedRealtime() - renderStartedAtMs
                                            val progressState = runCatching { transformer.getProgress(progressHolder) }.getOrDefault(Transformer.PROGRESS_STATE_UNAVAILABLE)
                                            if (progressState == Transformer.PROGRESS_STATE_AVAILABLE) {
                                                val percent = progressHolder.progress.coerceIn(0, 99)
                                                val remaining = if (percent > 0) (elapsed * (100 - percent) / percent).coerceAtLeast(0L) else null
                                                mainHandler.post {
                                                    renderProgressPercent = percent
                                                    renderElapsedMs = elapsed
                                                    renderRemainingMs = remaining
                                                }
                                            } else {
                                                mainHandler.post { renderElapsedMs = elapsed }
                                            }
                                            transformerHandler.postDelayed(this, 500L)
                                        }
                                    }
                                    transformerHandler.post(progressPoller!!)
                                    transformer.start(composition, output.absolutePath)
                                } catch (e: Exception) {
                                    backgroundReplacementFiles.forEach { it.delete() }
                                    val message = "Failed to start Transformer: " + (e.message ?: e.javaClass.simpleName)
                                    mainHandler.post {
                                        isExporting = false
                                        exportMessage = message
                                    }
                                    transformerThread.quitSafely()
                                }
                            }
                        } catch (e: Exception) {
                            backgroundReplacementFiles.forEach { it.delete() }
                            Handler(Looper.getMainLooper()).post {
                                isExporting = false
                                exportMessage = "MP4 render failed during analysis: " + (e.message ?: e.javaClass.simpleName)
                            }
                        }
                    }.start()
                }
            }

    Column(
        modifier = Modifier.fillMaxSize().background(Background).padding(horizontal = 5.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                    .background(Brush.linearGradient(listOf(Accent, Color(0xFF22D3EE)))),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.gitz_launcher_foreground),
                    contentDescription = "Logo Gitz owl ungu",
                    modifier = Modifier.fillMaxSize().padding(2.dp),
                    contentScale = ContentScale.Fit
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                AppText("GITZ AI EDITOR", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.7.sp)
                AppText(if (activeProjectId != null) "Active project" else "AI video workspace", fontSize = 10.sp, color = Muted)
            }
            PreviewIconControl(Icons.Outlined.RestartAlt, "Reset", !isExporting && videoUri != null) { resetEditDialogOpen = true }
            TextAction("Render", enabled = !isExporting && videoUri != null, accent = true, onClick = renderAction)
            TextAction("Project", onClick = {
                context.startActivity(android.content.Intent(context, ProjectActivity::class.java))
                (context as? android.app.Activity)?.finish()
            })
            TextAction("Settings", onClick = { settingsDialogOpen = true })
        }

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            if (videoUri == null) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(16.dp))
                        .background(Panel).border(1.dp, Color(0xFF343B4B), RoundedCornerShape(16.dp))
                        .clickable { videoPicker.launch(arrayOf("video/*", "image/*")) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.material3.Icon(Icons.Outlined.FolderOpen, null, tint = Color(0xFFB9A1FF), modifier = Modifier.size(30.dp))
                        Spacer(Modifier.height(8.dp))
                        AppText("Select Media", fontWeight = FontWeight.SemiBold)
                        AppText("MP4 · MOV · JPG · JPEG · PNG", fontSize = 10.sp, color = Muted)
                    }
                }
            } else {
                Box(Modifier.fillMaxWidth()) {
                VideoPreview(playlist = footageTimeline.clips.ifEmpty { listOf(FootageClip("single", videoUri!!.toString(), 1L, label = "Footage")) }, previewSourceOverrides = backgroundPreviewUris, selectedClipId = selectedFootageClipId, canDeleteSelected = activeDeleteTarget != null, words = captionWords, captionStyle = captionStyle, clips = if (footageTimeline.clips.size <= 1) previewClips else null,
                    previewGeneration = previewGeneration, outputFormat = format, overlayImageUri = overlayImageUri, overlayClips = overlayTimeline.clips,
                    onCanvasTransformLiveChange = { clipId, scale, offsetX, offsetY ->
                        liveCanvasTransforms = liveCanvasTransforms + ((format + "|" + clipId) to Triple(scale, offsetX, offsetY))
                    },
                    onCanvasTransformChange = { clipId, scale, offsetX, offsetY ->
                        val updated = footageTimeline.copy(clips = footageTimeline.clips.map { clip ->
                            if (clip.id == clipId) { if (format == "16:9") clip.copy(canvasScaleLandscape = scale, canvasOffsetXLandscape = offsetX, canvasOffsetYLandscape = offsetY) else clip.copy(canvasScale = scale, canvasOffsetX = offsetX, canvasOffsetY = offsetY) } else clip
                        })
                        persistFootageTimeline(updated)
                        liveCanvasTransforms = liveCanvasTransforms - (format + "|" + clipId)
                    },
                    editingStyle = "Standard", zoomKeyframes = zoomKeyframes,
                    transitionConfigs = transitionConfigs,
                    seekRequestMs = previewSeekRequestMs,
                    seekRequestToken = previewSeekRequestToken,
                    autoPlaySeekRequestToken = previewAutoPlaySeekToken,
                    pauseForTrimMode = trimModeActive,
                    onPositionChange = { previewPlayheadPositionMs = it },
                    onPlaybackStateChange = { previewIsPlaying = it },
                    onCaptionPositionChange = { x, y -> captionStyle = captionStyle.copy(offsetX = x, offsetY = y) },
                    onCaptionFontSizeChange = { size -> captionStyle = captionStyle.copy(fontSizeSp = size.coerceIn(12f, 48f)) },
                    onResetClick = { resetEditDialogOpen = true },
                    onUndoClick = { undoEdit() },
                    onRedoClick = { redoEdit() },
                    canUndo = undoHistory.isNotEmpty(),
                    canRedo = redoHistory.isNotEmpty(),
                    canDeleteSelected = activeDeleteTarget != null,
                    onDeleteSelectedClick = { requestDeleteSelected() },
                    onSplitClick = { splitAtMs ->
                        val clipIndex = footageTimeline.clips.indexOfFirst { it.id == selectedFootageClipId }
                        val clip = footageTimeline.clips.getOrNull(clipIndex)
                        if (clip != null && clipIndex >= 0) {
                            val clipStartMs = footageTimeline.clips.take(clipIndex).sumOf { it.durationMs }
                            val offsetInClipMs = splitAtMs - clipStartMs
                            if (offsetInClipMs > 0L && offsetInClipMs < clip.durationMs) {
                                val splitSourceMs = clip.trimStartMs + offsetInClipMs
                                val secondClipId = java.util.UUID.randomUUID().toString()
                                val firstPart = clip.copy(trimEndMs = splitSourceMs)
                                val secondPart = clip.copy(id = secondClipId, trimStartMs = splitSourceMs)
                                val updatedClips = footageTimeline.clips.toMutableList().apply {
                                    set(clipIndex, firstPart)
                                    add(clipIndex + 1, secondPart)
                                }
                                val nextClip = footageTimeline.clips.getOrNull(clipIndex + 1)
                                if (nextClip != null) {
                                    val oldBoundary = "${clip.id}|${nextClip.id}"
                                    val nextBoundary = "${secondClipId}|${nextClip.id}"
                                    val oldTransition = transitionConfigs[oldBoundary]
                                    if (oldTransition != null) {
                                        transitionConfigs = transitionConfigs.toMutableMap().apply {
                                            remove(oldBoundary)
                                            put(nextBoundary, oldTransition)
                                        }
                                    }
                                }
                                persistFootageTimeline(FootageTimeline(updatedClips))
                                selectedFootageClipId = secondClipId
                                previewPlayheadPositionMs = splitAtMs
                                previewGeneration += 1L
                                previewClips = null
                                previewStatus = "Clip split at the playhead position."
                            } else {
                                previewStatus = "The playhead must be inside the selected clip to split it."
                            }
                        } else {
                            previewStatus = "Select a clip to split first."
                        }
                    },
                    isExporting = isExporting,
                    toolsContent = {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val hasVideoFootage = footageTimeline.clips.any { it.mediaType == FootageMediaType.VIDEO } || (footageTimeline.clips.isEmpty() && videoUri?.let { detectFootageMediaType(context, it) == FootageMediaType.VIDEO } == true)
                            val firstVideoUri = footageTimeline.clips.firstOrNull { it.mediaType == FootageMediaType.VIDEO }?.sourceUri?.let { Uri.parse(it) }
                            CompactTool("Auto Cut", "Cut Pauses", enabled = hasVideoFootage && !previewBusy && !isExporting,
                                onClick = { (firstVideoUri ?: videoUri)?.let { prepareEditPreview(it) } },
                                onLongClick = { toolDialog = "cut" }, modifier = Modifier.width(64.dp))
                            CompactTool("Captions", "Settings", enabled = hasVideoFootage && !captionBusy && !isExporting,
                                onClick = { toolDialog = "caption" },
                                onLongClick = { toolDialog = "caption" }, modifier = Modifier.width(64.dp))
                            CompactTool("Audio", "Voice clean", enabled = hasVideoFootage,
                                onClick = { toolDialog = "audio" }, onLongClick = { toolDialog = "audio" }, modifier = Modifier.width(64.dp))
                            CompactTool("Style", captionStyle.font.displayName, enabled = true,
                                onClick = { toolDialog = "caption" }, onLongClick = { toolDialog = "caption" }, modifier = Modifier.width(64.dp))
                            CompactTool("Canvas", format, enabled = videoUri != null,
                                onClick = { toolDialog = "format" }, onLongClick = { toolDialog = "format" }, modifier = Modifier.width(64.dp))
                            CompactTool("Transitions", "Settings", enabled = videoUri != null,
                                onClick = { toolDialog = "transition" }, onLongClick = { toolDialog = "transition" }, modifier = Modifier.width(64.dp))
                            CompactTool("Remove BG", "Green Screen", enabled = true,
                                onClick = { toolDialog = "remove_background" }, onLongClick = { toolDialog = "remove_background" }, modifier = Modifier.width(64.dp))
                            AppText("Overlay", modifier = Modifier.width(64.dp).padding(horizontal = 1.dp, vertical = 5.dp), color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Medium, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            AppText("Add Text", modifier = Modifier.width(64.dp).padding(horizontal = 1.dp, vertical = 5.dp), color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Medium, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            AppText("Music", modifier = Modifier.width(64.dp).padding(horizontal = 1.dp, vertical = 5.dp), color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Medium, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    })
                }
            }
        }

        if (videoUri != null) {
            TimelineEditor(
                clips = footageTimeline.clips,
                selectedClipId = selectedFootageClipId,
                playheadPositionMs = previewPlayheadPositionMs,
                isPlaying = previewIsPlaying,
                onTrimModeChange = { trimModeActive = it },
                onPlayheadSeek = { target ->
                    previewPlayheadPositionMs = target
                    previewSeekRequestMs = target
                    previewSeekRequestToken += 1L
                },
                onTimelineTap = { target ->
                    previewPlayheadPositionMs = target
                    previewSeekRequestMs = target
                    previewAutoPlaySeekToken += 1L
                },
                captionWords = captionWords,
                onCaptionWordTap = { word ->
                    val block = buildCaptionBlocksById(captionWords).firstOrNull { it.id == word.blockId }
                    if (block != null) {
                        activeDeleteTarget = TimelineDeleteTarget(TimelineDeleteType.CAPTION, block.id, "Caption")
                        editingCaptionBlockId = block.id
                        editingCaptionLineText = block.text
                        editingCaptionLineOriginalText = block.text
                    }
                },
                overlayClips = overlayTimeline.clips,
                selectedOverlayClipId = selectedOverlayClipId,
                onOverlayClipSelect = {
                    selectedOverlayClipId = it
                    activeDeleteTarget = overlayTimeline.clips.firstOrNull { clip -> clip.id == it }?.let { clip -> TimelineDeleteTarget(TimelineDeleteType.OVERLAY, clip.id, clip.label) }
                    overlaySettingsOpen = true
                },
                onOverlayClipMove = { id, positionMs ->
                    overlayTimeline.clips.firstOrNull { it.id == id }?.let { clip ->
                        val safePosition = positionMs.coerceAtLeast(0L)
                        if (safePosition != clip.positionMs) {
                            persistOverlayTimeline(overlayTimeline.replace(clip.copy(positionMs = safePosition)))
                        }
                    }
                },
                onRemoveOverlayClip = { id ->
                    persistOverlayTimeline(overlayTimeline.remove(id))
                    if (selectedOverlayClipId == id) {
                        selectedOverlayClipId = null
                        overlaySettingsOpen = false
                    }
                },
                overlayImageUri = overlayImageUri,
                onAddOverlayImage = { overlayImagePicker.launch(arrayOf("image/*")) },
                onRemoveOverlayImage = {
                    overlayImageUri = null
                    savedPreferences.edit().remove("overlay_image_uri").apply()
                    previewStatus = "Image removed from the Overlay track."
                },
                transitionConfigs = transitionConfigs,
                pendingTransitionStyle = pendingTimelineTransition,
                onTransitionDropComplete = { pendingTimelineTransition = null; toolDialog = null },
                onTransitionChange = { boundaryClipId, config ->
                    transitionConfigs = transitionConfigs.toMutableMap().apply {
                        if (config.style == "Cut" || config.durationMs == 0) remove(boundaryClipId)
                        else put(boundaryClipId, config)
                    }
                },
                enabled = !isExporting && !captionBusy,
                onAdd = { addMediaDialogOpen = true },
                onSelect = { clip ->
                    activeDeleteTarget = TimelineDeleteTarget(TimelineDeleteType.FOOTAGE, clip.id, clip.label)
                    selectedFootageClipId = clip.id
                    val selected = Uri.parse(clip.sourceUri)
                    videoUri = selected
                    savedPreferences.edit().putString("last_video_uri", selected.toString()).apply()
                    previewClips = null
                    previewGeneration += 1L
                },
                onReplace = { clip ->
                    pendingReplacementClipId = clip.id
                    replaceFootagePicker.launch(arrayOf("video/*", "image/*"))
                },
                onTrimRange = { clip, startMs, endMs ->
                    runCatching {
                        val previousClips = footageTimeline.clips
                        val updated = footageTimeline.trim(clip.id, startMs, endMs)
                        captionWords = rebaseCaptionWordsForTimeline(captionWords, previousClips, updated.clips)
                        persistFootageTimeline(updated)
                        // Refresh the main preview on every drag update so it follows the trim handles.
                        previewGeneration += 1L
                    }
                },
                onMoveToOverlay = { clip, originalStartMs ->
                    if (clip.mediaType == FootageMediaType.VIDEO && footageTimeline.clips.size > 1) {
                        val previousClips = footageTimeline.clips
                        val updatedFootage = footageTimeline.remove(clip.id)
                        val overlay = OverlayClip(
                            id = "overlay_move_" + System.nanoTime().toString(),
                            sourceUri = clip.sourceUri,
                            mediaType = OverlayMediaType.VIDEO,
                            sourceDurationMs = clip.sourceDurationMs,
                            positionMs = originalStartMs.coerceAtLeast(0L),
                            trimStartMs = clip.trimStartMs,
                            trimEndMs = clip.trimEndMs,
                            label = clip.label
                        )
                        val oldBoundaries = previousClips.zipWithNext().map { (left, right) -> "${left.id}|${right.id}" }.toSet()
                        val newBoundaries = updatedFootage.clips.zipWithNext().map { (left, right) -> "${left.id}|${right.id}" }.toSet()
                        transitionConfigs = transitionConfigs.filterKeys { it in (oldBoundaries intersect newBoundaries) }
                        captionWords = rebaseCaptionWordsForTimeline(captionWords, previousClips, updatedFootage.clips)
                        persistOverlayTimeline(overlayTimeline.add(overlay))
                        persistFootageTimeline(updatedFootage)
                        if (selectedFootageClipId == clip.id) {
                            val removedIndex = previousClips.indexOfFirst { it.id == clip.id }
                            val nextClip = updatedFootage.clips.getOrNull(removedIndex)
                                ?: updatedFootage.clips.lastOrNull()
                            selectedFootageClipId = nextClip?.id
                            videoUri = nextClip?.sourceUri?.let(Uri::parse)
                            savedPreferences.edit().putString("last_video_uri", videoUri?.toString()).apply()
                        }
                        // Removing a Main Video item shortens the main clock. Clamp the preview
                        // playhead and explicitly seek the rebuilt player so it cannot remain at
                        // a timestamp that no longer exists on the edited timeline.
                        val newMainDurationMs = updatedFootage.clips.sumOf { it.durationMs }.coerceAtLeast(1L)
                        previewPlayheadPositionMs = previewPlayheadPositionMs.coerceIn(0L, (newMainDurationMs - 1L).coerceAtLeast(0L))
                        previewSeekRequestMs = previewPlayheadPositionMs
                        previewSeekRequestToken += 1L
                        previewClips = null
                        previewGeneration += 1L
                        selectedOverlayClipId = overlay.id
                        activeDeleteTarget = TimelineDeleteTarget(TimelineDeleteType.OVERLAY, overlay.id, overlay.label)
                        overlaySettingsOpen = false
                        previewStatus = "Video moved to OVERLAY. Its captions were removed."
                    }
                },
                onMove = { clip, index ->
                    val previousClips = footageTimeline.clips
                    val updated = footageTimeline.move(clip.id, index)
                    val oldBoundaries = previousClips.zipWithNext().map { (left, right) -> "${left.id}|${right.id}" }.toSet()
                    val newBoundaries = updated.clips.zipWithNext().map { (left, right) -> "${left.id}|${right.id}" }.toSet()
                    val preservedBoundaries = oldBoundaries intersect newBoundaries
                    transitionConfigs = transitionConfigs.filterKeys { it in preservedBoundaries }
                    captionWords = rebaseCaptionWordsForTimeline(captionWords, previousClips, updated.clips)
                    persistFootageTimeline(updated)
                },
                deleteRequestToken = deleteSelectedRequestToken,
                onDeleteRequestHandled = { deleteSelectedRequestToken = 0 },
                onDelete = { clip ->
                    val previousClips = footageTimeline.clips
                    val updated = footageTimeline.remove(clip.id)
                    captionWords = rebaseCaptionWordsForTimeline(captionWords, previousClips, updated.clips)
                    val oldBoundaries = previousClips.zipWithNext().map { (left, right) -> "${left.id}|${right.id}" }.toSet()
                    val newBoundaries = updated.clips.zipWithNext().map { (left, right) -> "${left.id}|${right.id}" }.toSet()
                    val preservedBoundaries = oldBoundaries intersect newBoundaries
                    transitionConfigs = transitionConfigs.filterKeys { it in preservedBoundaries }
                    persistFootageTimeline(updated)
                    if (selectedFootageClipId == clip.id) {
                        val nextClip = updated.clips.firstOrNull()
                        selectedFootageClipId = nextClip?.id
                        val next = nextClip?.sourceUri?.let { Uri.parse(it) }
                        videoUri = next
                        savedPreferences.edit().putString("last_video_uri", next?.toString()).apply()
                        previewClips = null
                        previewGeneration += 1L
                    }
                }
            )
        }


        if (previewBusy || backgroundPreviewBusy || captionBusy || previewStatus != null || captionStatus != null) {
            AppText(
                when {
                    backgroundPreviewBusy -> "Preparing replacement background preview..."
                    captionBusy -> captionStatus ?: "Creating captions..."
                    previewBusy -> "Analyzing video pauses..."
                    captionStatus?.startsWith("Success") == true -> captionStatus!!
                    else -> previewStatus ?: captionStatus.orEmpty()
                },
                color = if (captionStatus?.startsWith("Success") == true) Color(0xFF86EFAC) else Muted,
                fontSize = 10.sp, maxLines = 2
            )
            if (captionBusy || previewBusy || backgroundPreviewBusy) androidx.compose.material3.LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(3.dp), color = Color(0xFF22D3EE), trackColor = Panel
            )
        }




    }


    val selectedOverlayClip = overlayTimeline.clips.firstOrNull { it.id == selectedOverlayClipId }
    if (overlaySettingsOpen && selectedOverlayClip != null) {
        val clip = selectedOverlayClip
        val mainDurationMs = footageTimeline.clips.sumOf { it.durationMs }.coerceAtLeast(1L)
        AlertDialog(
            onDismissRequest = { overlaySettingsOpen = false },
            title = { AppText(if (clip.isVideo) "Video Overlay Settings" else "Image Overlay Settings") },
            text = {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    AppText("Timeline position: ${clip.positionMs / 1000f} sec", fontSize = 12.sp)
                    Slider(value = clip.positionMs.toFloat().coerceIn(0f, mainDurationMs.toFloat()),
                        onValueChange = { value -> persistOverlayTimeline(overlayTimeline.replace(clip.copy(positionMs = value.toLong()))) },
                        valueRange = 0f..mainDurationMs.toFloat())
                    AppText("Trim IN: ${clip.trimStartMs / 1000f} sec", fontSize = 12.sp)
                    Slider(value = clip.trimStartMs.toFloat(), onValueChange = { value ->
                        val start = value.toLong().coerceIn(0L, clip.trimEndMs - 1L)
                        persistOverlayTimeline(overlayTimeline.replace(clip.copy(trimStartMs = start)))
                    }, valueRange = 0f..(clip.sourceDurationMs - 1L).coerceAtLeast(1L).toFloat())
                    AppText("Trim OUT: ${clip.trimEndMs / 1000f} sec · Duration: ${clip.durationMs / 1000f} sec", fontSize = 12.sp)
                    Slider(value = clip.trimEndMs.toFloat(), onValueChange = { value ->
                        val end = value.toLong().coerceIn(clip.trimStartMs + 1L, clip.sourceDurationMs)
                        persistOverlayTimeline(overlayTimeline.replace(clip.copy(trimEndMs = end)))
                    }, valueRange = 1f..clip.sourceDurationMs.coerceAtLeast(1L).toFloat())
                    AppText("Scale: ${(clip.scale * 100).toInt()}%", fontSize = 12.sp)
                    Slider(value = clip.scale, onValueChange = { value -> persistOverlayTimeline(overlayTimeline.replace(clip.copy(scale = value))) }, valueRange = 0.1f..5f)
                    AppText("Horizontal position: ${(clip.offsetX * 100).toInt()}%", fontSize = 12.sp)
                    Slider(value = clip.offsetX, onValueChange = { value -> persistOverlayTimeline(overlayTimeline.replace(clip.copy(offsetX = value))) }, valueRange = -1f..1f)
                    AppText("Vertical position: ${(clip.offsetY * 100).toInt()}%", fontSize = 12.sp)
                    Slider(value = clip.offsetY, onValueChange = { value -> persistOverlayTimeline(overlayTimeline.replace(clip.copy(offsetY = value))) }, valueRange = -1f..1f)
                    AppText("Opacity: ${(clip.opacity * 100).toInt()}%", fontSize = 12.sp)
                    Slider(value = clip.opacity, onValueChange = { value -> persistOverlayTimeline(overlayTimeline.replace(clip.copy(opacity = value))) }, valueRange = 0f..1f)
                    if (clip.isVideo) {
                        AppText("Overlay volume: ${(clip.volume * 100).toInt()}%", fontSize = 12.sp)
                        Slider(value = clip.volume, onValueChange = { value -> persistOverlayTimeline(overlayTimeline.replace(clip.copy(volume = value))) }, valueRange = 0f..1f)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = clip.muted, onCheckedChange = { muted ->
                                persistOverlayTimeline(overlayTimeline.replace(clip.copy(muted = muted)))
                            })
                            AppText("Mute overlay video audio", fontSize = 12.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = clip.removeBackground, onCheckedChange = { enabled ->
                                persistOverlayTimeline(overlayTimeline.replace(clip.copy(removeBackground = enabled)))
                            })
                            AppText("Remove Background (person)", fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { overlaySettingsOpen = false }) { AppText("Done") } },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        persistOverlayTimeline(overlayTimeline.remove(clip.id))
                        if (selectedOverlayClipId == clip.id) selectedOverlayClipId = null
                        overlaySettingsOpen = false
                    }) { AppText("Delete clip", color = Color(0xFFF87171)) }
                    TextButton(onClick = { overlaySettingsOpen = false }) { AppText("Close") }
                }
            }
        )
    }

    LaunchedEffect(activeProjectId) {
        undoHistory = emptyList()
        redoHistory = emptyList()
        lastHistorySnapshot = null
    }

    LaunchedEffect(activeProjectId, currentEditSnapshot) {
        // Coalesce continuous gestures (trim handles, canvas pinch/drag) into
        // one history step after the user finishes the gesture.
        delay(350)
        val previous = lastHistorySnapshot
        if (previous == null) {
            lastHistorySnapshot = currentEditSnapshot
        } else if (previous != currentEditSnapshot) {
            undoHistory = undoHistory + previous
            redoHistory = emptyList()
            lastHistorySnapshot = currentEditSnapshot
            trimHistoryToBudget()
        }
    }

    LaunchedEffect(videoUri, format, captionWords, captionStyle, zoomKeyframes, manualCutRanges, transitionStyle, transitionDurationMs, voiceEnhancementStrength, visualUri, visualDurationSeconds, overlayImageUri, overlayTimeline, activeProjectId) {
        val source = videoUri
        val id = activeProjectId
        if (source != null && id != null) {
            val state = org.json.JSONObject()
                .put("captionWords", org.json.JSONArray().apply {
                    captionWords.forEach { word ->
                        put(org.json.JSONObject().put("text", word.text).put("startMs", word.startMs).put("endMs", word.endMs).put("blockId", word.blockId).put("ownerClipId", word.ownerClipId))
                    }
                })
                .put("captionFont", captionStyle.font.name)
                .put("captionAnimation", captionStyle.animation.name)
                .put("captionPosition", captionStyle.position.name)
                .put("captionActiveColor", captionStyle.activeWordColor)
                .put("captionInactiveColor", captionStyle.inactiveWordColor)
                .put("captionFontSize", captionStyle.fontSizeSp.toDouble())
                .put("captionWordsPerLine", captionStyle.wordsPerLine)
                .put("captionOffsetX", captionStyle.offsetX.toDouble())
                .put("captionOffsetY", captionStyle.offsetY.toDouble())
                .put("zoomKeyframes", org.json.JSONArray().apply {
                    zoomKeyframes.forEach { point -> put(org.json.JSONObject().put("timeMs", point.timeMs).put("scale", point.scale.toDouble()).put("offsetX", point.offsetX.toDouble()).put("offsetY", point.offsetY.toDouble())) }
                })
                .put("manualCutRanges", org.json.JSONArray().apply {
                    manualCutRanges.forEach { (start, end) -> put(org.json.JSONArray().put(start).put(end)) }
                })
                .put("transitionStyle", transitionStyle)
                .put("transitionDurationMs", transitionDurationMs)
                .put("voiceEnhancementStrength", voiceEnhancementStrength.toDouble())
                .put("visualUri", visualUri?.toString().orEmpty())
                .put("visualDurationSeconds", visualDurationSeconds)
                .put("overlayImageUri", overlayImageUri?.toString().orEmpty())
                .put("overlayTimeline", OverlayTimelineCodec.encode(overlayTimeline))
            runCatching {
                val existing = projectStore.list().firstOrNull { it.id == id }
                if (existing != null) {
                    projectStore.update(existing.copy(sourceUri = source.toString(),
                        outputFormat = format, editStateJson = state.toString()))
                    projects = projectStore.list()
                }
            }
        }
    }

    val trimDialogClip = footageTimeline.clips.firstOrNull { it.id == trimDialogClipId }
    if (trimDialogClipId != null && trimDialogClip != null) {
        val sourceDuration = trimDialogClip.sourceDurationMs.coerceAtLeast(2L)
        val safeStart = trimStartDraftMs.coerceIn(0L, sourceDuration - 1L)
        val safeEnd = trimEndDraftMs.coerceIn(safeStart + 1L, sourceDuration)
        fun formatTrimTime(ms: Long): String {
            val seconds = ms.coerceAtLeast(0L) / 1000L
            val millis = ms.coerceAtLeast(0L) % 1000L
            return "%02d:%02d.%1d".format(seconds / 60L, seconds % 60L, millis / 100L)
        }
        AlertDialog(
            onDismissRequest = { trimDialogClipId = null },
            title = { AppText("Trim · ${trimDialogClip.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppText("Set the section of the video you want to use.", color = Muted, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        AppText("Start  ${formatTrimTime(safeStart)}", color = Color.White, fontSize = 12.sp)
                        AppText("End  ${formatTrimTime(safeEnd)}", color = Color.White, fontSize = 12.sp)
                    }
                    AppText("Start point", color = Muted, fontSize = 10.sp)
                    androidx.compose.material3.Slider(
                        value = safeStart.toFloat(),
                        onValueChange = { value ->
                            trimStartDraftMs = value.toLong().coerceIn(0L, (safeEnd - 1L).coerceAtLeast(0L))
                        },
                        valueRange = 0f..sourceDuration.toFloat()
                    )
                    AppText("End point", color = Muted, fontSize = 10.sp)
                    androidx.compose.material3.Slider(
                        value = safeEnd.toFloat(),
                        onValueChange = { value ->
                            trimEndDraftMs = value.toLong().coerceIn((safeStart + 1L).coerceAtMost(sourceDuration), sourceDuration)
                        },
                        valueRange = 1f..sourceDuration.toFloat()
                    )
                    AppText("Used duration: ${((safeEnd - safeStart) / 1000f)} sec", color = Color(0xFF86EFAC), fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        val updated = footageTimeline.trim(trimDialogClip.id, safeStart, safeEnd)
                        persistFootageTimeline(updated)
                        previewClips = null
                        previewGeneration += 1L
                        captionWords = emptyList()
                        captionStatus = "Trim updated. Recreate Auto Captionss to match the new timing."
                        previewStatus = "Footage range updated."
                    }.onFailure {
                        captionStatus = "Failed to save trim: " + (it.message ?: "error")
                    }
                    trimDialogClipId = null
                }) { AppText("Save") }
            },
            dismissButton = {
                TextButton(onClick = { trimDialogClipId = null }) { AppText("Cancel") }
            },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }

    if (addMediaDialogOpen) {
        AlertDialog(
            onDismissRequest = { addMediaDialogOpen = false },
            title = { AppText("Add Media") },
            text = {
                AppText(
                    "Choose the media you want to add to the timeline.",
                    color = Muted
                )
            },
            confirmButton = {
                Column {
                    TextButton(onClick = {
                        addMediaDialogOpen = false
                        footagePicker.launch(arrayOf("video/*"))
                    }) {
                        AppText("VIDEO · Main Footage", color = Color.White)
                    }
                    TextButton(onClick = {
                        addMediaDialogOpen = false
                        footagePicker.launch(arrayOf("image/*"))
                    }) {
                        AppText("PHOTO · Main Footage", color = Color.White)
                    }
                    TextButton(onClick = {
                        addMediaDialogOpen = false
                        overlayImagePicker.launch(arrayOf("image/*"))
                    }) {
                        AppText("OVERLAY · Image", color = Color.White)
                    }
                    TextButton(onClick = {
                        addMediaDialogOpen = false
                        overlayVideoPicker.launch(arrayOf("video/*"))
                    }) {
                        AppText("OVERLAY · Video", color = Color.White)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { addMediaDialogOpen = false }) { AppText("Cancel") }
            },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }

    if (resetEditDialogOpen) {
        AlertDialog(
            onDismissRequest = { resetEditDialogOpen = false },
            title = { AppText("Reset all edits?") },
            text = {
                AppText(
                    "All editing settings for this project will be reset, including captions, zoom, manual cuts, transitions, audio, and additional visuals. Source videos, projects, the Groq API key, and existing rendered files will not be deleted.",
                    color = Muted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    previewIsPlaying = false
                    trimModeActive = false
                    previewPlayheadPositionMs = 0L
                    previewSeekRequestMs = 0L
                    previewSeekRequestToken += 1L
                    previewAutoPlaySeekToken += 1L
                    val initialTimeline = decodeFootageTimeline(
                        savedPreferences.getString("footage_timeline_initial_v1", "").orEmpty()
                    )
                    persistFootageTimeline(initialTimeline)
                    selectedFootageClipId = initialTimeline.clips.firstOrNull()?.id
                    videoUri = initialTimeline.clips.firstOrNull()?.sourceUri?.let(Uri::parse)
                    savedPreferences.edit()
                        .putString("last_video_uri", videoUri?.toString())
                        .apply()
                    captionWords = emptyList()
                    captionStyle = CaptionStyleConfig()
                    format = savedPreferences.getString("format_initial_v1", "9:16") ?: "9:16"
                    voiceEnhancementStrength = 0.8f
                    zoomKeyframes = emptyList()
                    transitionConfigs = emptyMap()
                    transitionStyle = "Cut"
                    transitionDurationMs = 350
                    manualCutRanges = emptyList()
                    previewClips = null
                    previewGeneration += 1L
                    visualUri = null
                    visualDurationSeconds = 2
                    overlayImageUri = null
                    overlayTimeline = OverlayTimeline()
                    selectedOverlayClipId = null
                    savedPreferences.edit().remove("visual_uri").remove("overlay_image_uri").remove("overlay_timeline_v1").apply()
                    previewStatus = "Project reset to its initial state after importing footage."
                    captionStatus = "All editing settings have been reset."
                    captionSuccessMessage = null
                    previewStatus = "Preview restored to the original video."
                    undoHistory = emptyList()
                    redoHistory = emptyList()
                    lastHistorySnapshot = null
                    resetEditDialogOpen = false
                }) { AppText("Reset Edits", color = Color(0xFFFCA5A5)) }
            },
            dismissButton = {
                TextButton(onClick = { resetEditDialogOpen = false }) { AppText("Cancel") }
            },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }

    if (showProjectPage) {
        Box(
            modifier = Modifier.fillMaxSize().background(Background).zIndex(20f).padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(Accent, Color(0xFF22D3EE)))),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.gitz_launcher_foreground),
                        contentDescription = "Logo Gitz owl ungu",
                        modifier = Modifier.fillMaxSize().padding(4.dp),
                        contentScale = ContentScale.Fit
                    )
                }
                AppText("GITZ PROJECTS", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                if (projects.isEmpty()) {
                    AppText("No projects yet.", color = Muted)
                } else {
                    projects.forEach { project ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(Panel).clickable {
                                    if (project.sourceUri.isBlank()) {
                                        activeProjectId = project.id
                                        footageTimeline = FootageTimeline()
                                        videoUri = null
                                        selectedFootageClipId = null
                                        captionWords = emptyList()
                                        manualCutRanges = emptyList()
                                        previewClips = null
                                        previewGeneration += 1L
                                        savedPreferences.edit().remove("last_video_uri")
                                            .putString("footage_timeline_v1", "")
                                            .putString("footage_timeline_initial_v1", "")
                                            .apply()
                                        showProjectPage = false
                                    } else {
                                        showProjectPage = false
                                        projectDialogOpen = true
                                    }
                                }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                AppText(project.name, fontWeight = FontWeight.SemiBold)
                                AppText(if (project.sourceUri.isBlank()) "No video added" else "Project saved", color = Muted, fontSize = 11.sp)
                            }
                            AppText("Open", color = Color(0xFFB9A1FF))
                        }
                    }
                }
                Button(
                    onClick = { newProjectName = ""; createProjectDialogOpen = true },
                    modifier = Modifier.fillMaxWidth()
                ) { AppText("Add Project") }
            }
        }
    }

    if (createProjectDialogOpen) {
        AlertDialog(
            onDismissRequest = { createProjectDialogOpen = false },
            title = { AppText("Project Name") },
            text = {
                OutlinedTextField(
                    value = newProjectName,
                    onValueChange = { newProjectName = it },
                    singleLine = true,
                    label = { AppText("Project name") },
                    placeholder = { AppText("Enter project name") }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newProjectName.isNotBlank(),
                    onClick = {
                        runCatching {
                            projectStore.create(newProjectName.trim(), "", "9:16")
                        }.onSuccess { created ->
                            projects = projectStore.list()
                            activeProjectId = created.id
                            footageTimeline = FootageTimeline()
                            videoUri = null
                            selectedFootageClipId = null
                            captionWords = emptyList()
                            captionStyle = CaptionStyleConfig()
                            manualCutRanges = emptyList()
                            zoomKeyframes = emptyList()
                            transitionConfigs = emptyMap()
                            transitionStyle = "Cut"
                            transitionDurationMs = 350
                            visualUri = null
                            overlayImageUri = null
                            overlayTimeline = OverlayTimeline()
                            previewClips = null
                            previewGeneration += 1L
                            savedPreferences.edit()
                                .remove("last_video_uri").remove("visual_uri").remove("overlay_image_uri")
                                .putString("footage_timeline_v1", "")
                                .putString("footage_timeline_initial_v1", "")
                                .putString("overlay_timeline_v1", "")
                                .apply()
                            createProjectDialogOpen = false
                            showProjectPage = false
                        }.onFailure {
                            previewStatus = "Failed to create project: " + (it.message ?: "error")
                        }
                    }
                ) { AppText("Create") }
            },
            dismissButton = {
                TextButton(onClick = { createProjectDialogOpen = false }) { AppText("Cancel") }
            },
            containerColor = Panel
        )
    }

    if (projectDialogOpen) {
        AlertDialog(
            onDismissRequest = { projectDialogOpen = false },
            title = { AppText("My Projects") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppText("Each selected video will be created as a separate project. Editing changes are saved automatically.", color = Muted, fontSize = 12.sp)
                    if (projects.isEmpty()) {
                        AppText("No projects yet. Select a video to create your first project.", color = Muted)
                    } else {
                        projects.forEach { project ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    AppText(project.name, fontWeight = FontWeight.SemiBold)
                                    AppText(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(project.updatedAt)), color = Muted, fontSize = 10.sp)
                                }
                                TextButton(onClick = {
                                    renameProject = project
                                    renameProjectName = project.name
                                }) { AppText("Rename") }
                                TextButton(onClick = {
                                    runCatching {
                                        projectStore.create(
                                            project.name + " (Copy)",
                                            project.sourceUri,
                                            project.outputFormat,
                                            project.editStateJson
                                        )
                                    }.onSuccess { projects = projectStore.list() }
                                        .onFailure { previewStatus = "Failed to duplicate project: " + (it.message ?: "error") }
                                }) { AppText("Duplicate") }
                                TextButton(onClick = { deleteProject = project }) { AppText("Delete", color = Color(0xFFF87171)) }
                                TextButton(onClick = {
                                    val uri = Uri.parse(project.sourceUri)
                                    runCatching {
                                        context.contentResolver.openFileDescriptor(uri, "r")?.close()
                                    }.onSuccess {
                                        val state = org.json.JSONObject(project.editStateJson)
                                        val restoredWords = state.optJSONArray("captionWords")?.let { array ->
                                            buildList {
                                                for (i in 0 until array.length()) {
                                                    val item = array.optJSONObject(i) ?: continue
                                                    val text = item.optString("text")
                                                    val start = item.optLong("startMs", 0L)
                                                    val end = item.optLong("endMs", 0L)
                                                    val blockId = item.optString("blockId")
                                                    val ownerClipId = item.optString("ownerClipId")
                                                    if (text.isNotBlank() && end > start) add(CaptionWord(text, start, end, blockId, ownerClipId))
                                                }
                                            }
                                        }.orEmpty()
                                        val restoredCuts = state.optJSONArray("manualCutRanges")?.let { array ->
                                            buildList {
                                                for (i in 0 until array.length()) {
                                                    val range = array.optJSONArray(i) ?: continue
                                                    if (range.length() >= 2) {
                                                        val start = range.optLong(0)
                                                        val end = range.optLong(1)
                                                        if (end > start) add(start to end)
                                                    }
                                                }
                                            }
                                        }.orEmpty()
                                        val restoredKeyframes = state.optJSONArray("zoomKeyframes")?.let { array ->
                                            buildList {
                                                for (i in 0 until array.length()) {
                                                    val item = array.optJSONObject(i) ?: continue
                                                    runCatching {
                                                        add(ZoomKeyframe(item.optLong("timeMs"), item.optDouble("scale", 1.15).toFloat(),
                                                            item.optDouble("offsetX", 0.0).toFloat(), item.optDouble("offsetY", 0.0).toFloat()))
                                                    }
                                                }
                                            }
                                        }.orEmpty()
                                        videoUri = uri
                                        activeProjectId = project.id
                                        format = project.outputFormat
                                        captionWords = ensureCaptionBlockIds(restoredWords, state.optInt("captionWordsPerLine", 3).coerceIn(1, 10))
                                        captionStyle = CaptionStyleConfig(
                                            font = runCatching { CaptionFontPreset.valueOf(state.optString("captionFont")) }.getOrDefault(CaptionFontPreset.POPPINS_SEMIBOLD),
                                            animation = runCatching { CaptionAnimationMode.valueOf(state.optString("captionAnimation")) }.getOrDefault(CaptionAnimationMode.WORD_HIGHLIGHT),
                                            activeWordColor = state.optLong("captionActiveColor", 0xFFFFD54FL),
                                            inactiveWordColor = state.optLong("captionInactiveColor", 0xFFFFFFFFL),
                                            position = runCatching { CaptionPosition.valueOf(state.optString("captionPosition")) }.getOrDefault(CaptionPosition.BOTTOM_CENTER),
                                            fontSizeSp = state.optDouble("captionFontSize", 16.0).toFloat().coerceIn(12f, 48f),
                                            wordsPerLine = state.optInt("captionWordsPerLine", 3).coerceIn(1, 10),
                                            offsetX = state.optDouble("captionOffsetX", 0.0).toFloat().coerceIn(-0.45f, 0.45f),
                                            offsetY = state.optDouble("captionOffsetY", 0.0).toFloat().coerceIn(-0.45f, 0.45f)
                                        )
                                        manualCutRanges = restoredCuts
                                        zoomKeyframes = restoredKeyframes
                                        transitionStyle = state.optString("transitionStyle", "Cut")
                                        transitionDurationMs = state.optInt("transitionDurationMs", 350).coerceIn(0, 5000)
                                        voiceEnhancementStrength = state.optDouble("voiceEnhancementStrength", 0.8).toFloat().coerceIn(0f, 1f)
                                        visualUri = state.optString("visualUri").takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                                        visualDurationSeconds = state.optInt("visualDurationSeconds", 2).coerceIn(1, 30)
                                        overlayImageUri = state.optString("overlayImageUri").takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                                        overlayTimeline = OverlayTimelineCodec.decode(state.optString("overlayTimeline"))
                                        selectedOverlayClipId = overlayTimeline.clips.firstOrNull()?.id
                                        savedPreferences.edit().putString("overlay_image_uri", overlayImageUri?.toString())
                                            .putString("overlay_timeline_v1", OverlayTimelineCodec.encode(overlayTimeline)).apply()
                                        savedPreferences.edit().putString("last_video_uri", uri.toString()).apply()
                                        previewClips = null
                                        previewGeneration += 1L
                                        previewStatus = "Project opened and editing settings restored."
                                        projectDialogOpen = false
                                    }.onFailure {
                                        previewStatus = "The source video cannot be accessed. The file may have been moved or deleted."
                                    }
                                }) { AppText("Open") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { projectDialogOpen = false }) { AppText("Close") } },
            containerColor = Panel
        )
    }

    if (renameProject != null) {
        AlertDialog(
            onDismissRequest = { renameProject = null },
            title = { AppText("Rename Project") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = renameProjectName,
                    onValueChange = { renameProjectName = it },
                    singleLine = true,
                    label = { AppText("Project name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val selected = renameProject
                    if (selected != null && renameProjectName.isNotBlank()) {
                        runCatching {
                            projectStore.update(selected.copy(name = renameProjectName.trim()))
                        }.onSuccess { projects = projectStore.list() }
                            .onFailure { previewStatus = "Failed to rename: " + (it.message ?: "error") }
                    }
                    renameProject = null
                }, enabled = renameProjectName.isNotBlank()) { AppText("Save") }
            },
            dismissButton = { TextButton(onClick = { renameProject = null }) { AppText("Cancel") } },
            containerColor = Panel
        )
    }

    if (deleteProject != null) {
        AlertDialog(
            onDismissRequest = { deleteProject = null },
            title = { AppText("Delete Project?") },
            text = { AppText("This project's editing data will be removed from the list. Source videos and rendered files will not be deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    val selected = deleteProject
                    if (selected != null) {
                        runCatching { projectStore.delete(selected.id) }
                            .onSuccess {
                                projects = projectStore.list()
                                if (activeProjectId == selected.id) activeProjectId = null
                            }
                            .onFailure { previewStatus = "Failed to delete project: " + (it.message ?: "error") }
                    }
                    deleteProject = null
                }) { AppText("Delete", color = Color(0xFFF87171)) }
            },
            dismissButton = { TextButton(onClick = { deleteProject = null }) { AppText("Cancel") } },
            containerColor = Panel
        )
    }

    if (toolDialog != null) {
        when (toolDialog) {
            "caption" -> AlertDialog(
                onDismissRequest = { toolDialog = null },
                title = { AppText("Captions Settings") },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        androidx.compose.material3.HorizontalDivider(color = Muted.copy(alpha = 0.25f))
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { groqSettingsExpanded = !groqSettingsExpanded }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppText("Groq Settings", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            AppText(if (groqSettingsExpanded) "⌃" else "⌄", color = Muted, fontSize = 16.sp)
                        }
                        if (groqSettingsExpanded) {
                            AppText("Auto Captions · Groq Whisper Turbo (online)", color = Muted, fontSize = 11.sp)
                            OutlinedTextField(
                                value = groqApiKey,
                                onValueChange = { groqApiKey = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { AppText("Groq API Key") },
                                placeholder = { AppText("gsk_...") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation()
                            )
                            androidx.compose.material3.Text(
                                text = androidx.compose.ui.text.buildAnnotatedString {
                                    append("No API key yet? Visit ")
                                    pushStyle(
                                        androidx.compose.ui.text.SpanStyle(
                                            color = Color.Red,
                                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                            textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline
                                        )
                                    )
                                    append("console.groq.com/keys")
                                    pop()
                                    append(", sign in or create an account, generate an API key, then paste it here.")
                                },
                                modifier = Modifier.clickable {
                                    runCatching {
                                        val browserIntent = Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://console.groq.com/keys")
                                        )
                                        context.startActivity(
                                            Intent.createChooser(browserIntent, "Pilih browser")
                                        )
                                    }
                                },
                                color = Muted,
                                fontSize = 10.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = {
                                    groqApiKey = ""
                                    runCatching { GroqApiKeyStore.delete(context) }
                                    captionStatus = "API key removed."
                                }) { AppText("Delete key", color = Color(0xFFF87171), fontSize = 11.sp) }
                                TextButton(onClick = {
                                    val keyToSave = groqApiKey.trim()
                                    if (keyToSave.isBlank()) {
                                        captionStatus = "Enter your Groq API key before saving."
                                    } else {
                                        runCatching {
                                            GroqApiKeyStore.save(context, keyToSave)
                                        }.onSuccess {
                                            captionStatus = "Groq API key saved securely."
                                        }.onFailure { error ->
                                            captionStatus = "Failed to save API key: " + (error.message ?: "storage error")
                                        }
                                    }
                                }) { AppText("Save API Key", fontSize = 11.sp) }
                            }
                        }
                        AppText("Font", color = Muted, fontSize = 11.sp)
                        Box {
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .border(1.dp, Muted.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .clickable { captionFontMenuOpen = true }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppText(captionStyle.font.displayName, fontSize = 13.sp)
                                AppText("⌄", color = Muted, fontSize = 16.sp)
                            }
                            DropdownMenu(expanded = captionFontMenuOpen, onDismissRequest = { captionFontMenuOpen = false }) {
                                CaptionFontPreset.values().forEach { font ->
                                    DropdownMenuItem(
                                        text = { AppText(font.displayName, fontSize = 13.sp) },
                                        onClick = {
                                            captionStyle = captionStyle.copy(font = font)
                                            captionFontMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        AppText("Animation", color = Muted, fontSize = 11.sp)
                        Box {
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .border(1.dp, Muted.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .clickable { captionAnimationMenuOpen = true }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppText(
                                    when (captionStyle.animation) {
                                        CaptionAnimationMode.WORD_HIGHLIGHT -> "Word Highlight (Active Word)"
                                        CaptionAnimationMode.WORD_REPLACE -> "Word Replace (One Word)"
                                        CaptionAnimationMode.WORD_ACCUMULATE -> "Word Accumulate (Progressive)"
                                    },
                                    fontSize = 13.sp
                                )
                                AppText("⌄", color = Muted, fontSize = 16.sp)
                            }
                            DropdownMenu(expanded = captionAnimationMenuOpen, onDismissRequest = { captionAnimationMenuOpen = false }) {
                                listOf(
                                    CaptionAnimationMode.WORD_HIGHLIGHT to "Word Highlight (Active Word)",
                                    CaptionAnimationMode.WORD_REPLACE to "Word Replace (One Word)",
                                    CaptionAnimationMode.WORD_ACCUMULATE to "Word Accumulate (Progressive)"
                                ).forEach { (mode, label) ->
                                    DropdownMenuItem(
                                        text = { AppText(label, fontSize = 13.sp) },
                                        onClick = {
                                            captionStyle = captionStyle.copy(animation = mode)
                                            captionAnimationMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        AppText("Position", color = Muted, fontSize = 11.sp)
                        Box {
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .border(1.dp, Muted.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .clickable { captionPositionMenuOpen = true }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppText(
                                    when (captionStyle.position) {
                                        CaptionPosition.TOP_CENTER -> "Top Center"
                                        CaptionPosition.CENTER -> "Center"
                                        CaptionPosition.BOTTOM_CENTER -> "Bottom Center"
                                    },
                                    fontSize = 13.sp
                                )
                                AppText("⌄", color = Muted, fontSize = 16.sp)
                            }
                            DropdownMenu(expanded = captionPositionMenuOpen, onDismissRequest = { captionPositionMenuOpen = false }) {
                                listOf(
                                    CaptionPosition.TOP_CENTER to "Top Center",
                                    CaptionPosition.CENTER to "Center",
                                    CaptionPosition.BOTTOM_CENTER to "Bottom Center"
                                ).forEach { (position, label) ->
                                    DropdownMenuItem(
                                        text = { AppText(label, fontSize = 13.sp) },
                                        onClick = {
                                            captionStyle = captionStyle.copy(position = position)
                                            captionPositionMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                        AppText("Active Word Color", color = Muted, fontSize = 11.sp)
                        val captionColorOptions = listOf(
                            "Yellow" to 0xFFFFD54F,
                            "White" to 0xFFFFFFFF,
                            "Cyan" to 0xFF22D3EE,
                            "Green" to 0xFF4ADE80,
                            "Red" to 0xFFEF4444,
                            "Purple" to 0xFFA78BFA,
                            "Pink" to 0xFFF472B6
                        )
                        val selectedCaptionColor = captionColorOptions.firstOrNull { it.second == captionStyle.activeWordColor }?.first ?: "Yellow"
                        Box {
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .border(1.dp, Muted.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .clickable { captionColorMenuOpen = true }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier.size(14.dp).clip(CircleShape)
                                            .background(Color(captionStyle.activeWordColor))
                                    )
                                    AppText(selectedCaptionColor, fontSize = 13.sp)
                                }
                                AppText("⌄", color = Muted, fontSize = 16.sp)
                            }
                            DropdownMenu(expanded = captionColorMenuOpen, onDismissRequest = { captionColorMenuOpen = false }) {
                                captionColorOptions.forEach { (label, colorValue) ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Box(Modifier.size(14.dp).clip(CircleShape).background(Color(colorValue)))
                                                AppText(label, fontSize = 13.sp)
                                            }
                                        },
                                        onClick = {
                                            captionStyle = captionStyle.copy(activeWordColor = colorValue)
                                            captionColorMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }

                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { toolDialog = null }) { AppText("Done") }
                        Button(
                            enabled = !captionBusy && !isExporting,
                            onClick = {
                                val keyToSave = groqApiKey.trim()
                                if (keyToSave.isNotBlank()) {
                                    runCatching { GroqApiKeyStore.save(context, keyToSave) }
                                        .onFailure { error ->
                                            captionStatus = "Failed to save API key: " + (error.message ?: "storage error")
                                        }
                                }
                                if (keyToSave.isNotBlank() || GroqApiKeyStore.load(context).orEmpty().isNotBlank()) {
                                    toolDialog = null
                                    startCaption()
                                } else {
                                    captionStatus = "Enter your Groq API key before generating captions."
                                }
                            }
                        ) { AppText(if (captionBusy) "Generating..." else "Generate Captions", fontSize = 12.sp) }
                    }
                },
                containerColor = Panel
            )
            "audio" -> AlertDialog(
                onDismissRequest = { toolDialog = null },
                title = { AppText("Audio Enhancement") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppText("Voice enhancement is enabled during rendering.", color = Color.White)
                        AppText("Adjust voice processing strength:", color = Muted, fontSize = 12.sp)
                        androidx.compose.material3.Slider(
                            value = voiceEnhancementStrength,
                            onValueChange = { voiceEnhancementStrength = it },
                            valueRange = 0f..1f
                        )
                        AppText(
                            when {
                                voiceEnhancementStrength < 0.25f -> "Light · minimal voice changes"
                                voiceEnhancementStrength < 0.7f -> "Medium · balance clarity and natural sound"
                                else -> "Strong · more noticeable pause-noise reduction"
                            },
                            color = Color(0xFF86EFAC),
                            fontSize = 12.sp
                        )
                        AppText("Offline processing: high-pass, EQ, expander, compressor, and limiter. This is not AI denoising; heavy noise or overlapping voices may still be audible.", color = Muted, fontSize = 11.sp)
                    }
                },
                confirmButton = { TextButton(onClick = { toolDialog = null }) { AppText("Got it") } },
                containerColor = Panel
            )
            "zoom" -> AlertDialog(
                onDismissRequest = { toolDialog = null },
                title = { AppText("Zoom & Keyframe") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        AppText("Manual keyframe · video time (seconds)", color = Muted, fontSize = 12.sp)
                        OutlinedTextField(
                            value = keyframeTimeInput,
                            onValueChange = { keyframeTimeInput = it.filter { ch -> ch.isDigit() || ch == '.' }.take(8) },
                            label = { AppText("Time (seconds)") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = keyframeScaleInput,
                            onValueChange = { keyframeScaleInput = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5) },
                            label = { AppText("Zoom scale (1.0–2.5)") },
                            singleLine = true
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = keyframeXInput,
                                onValueChange = { keyframeXInput = it.filter { ch -> ch.isDigit() || ch == '-' || ch == '.' }.take(6) },
                                label = { AppText("Offset X (-1 to 1)") },
                                modifier = Modifier.weight(1f), singleLine = true
                            )
                            OutlinedTextField(
                                value = keyframeYInput,
                                onValueChange = { keyframeYInput = it.filter { ch -> ch.isDigit() || ch == '-' || ch == '.' }.take(6) },
                                label = { AppText("Offset Y (-1 to 1)") },
                                modifier = Modifier.weight(1f), singleLine = true
                            )
                        }
                        TextButton(onClick = {
                            val seconds = keyframeTimeInput.toDoubleOrNull()
                            val scale = keyframeScaleInput.toFloatOrNull()
                            val offsetX = keyframeXInput.toFloatOrNull() ?: 0f
                            val offsetY = keyframeYInput.toFloatOrNull() ?: 0f
                            if (seconds != null && scale != null && seconds >= 0.0 && scale in 1f..2.5f && offsetX in -1f..1f && offsetY in -1f..1f) {
                                val point = ZoomKeyframe((seconds * 1000.0).toLong(), scale, offsetX, offsetY)
                                zoomKeyframes = (zoomKeyframes.filterNot { it.timeMs == point.timeMs } + point).sortedBy { it.timeMs }
                                keyframeTimeInput = (seconds + 1.0).toString()
                            } else {
                                previewStatus = "Invalid keyframe values. Scale must be 1.0–2.5 and X/Y positions must be between -1 and 1."
                            }
                        }) { AppText("＋ Add Keyframe") }
                        AppText("Saved keyframes: ${zoomKeyframes.size}", color = Color(0xFF86EFAC), fontSize = 12.sp)
                        zoomKeyframes.forEach { point ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AppText("${point.timeMs / 1000.0}s · ${"%.2f".format(java.util.Locale.US, point.scale)}x · X ${point.offsetX} Y ${point.offsetY}", color = Muted, modifier = Modifier.weight(1f), fontSize = 11.sp)
                                TextButton(onClick = { zoomKeyframes = zoomKeyframes.filterNot { it.timeMs == point.timeMs } }) { AppText("Delete") }
                            }
                        }
                        AppText("Manual keyframes are applied according to video time in Preview and Render.", color = Muted, fontSize = 11.sp)
                    }
                },
                confirmButton = { TextButton(onClick = { toolDialog = null }) { AppText("Done") } },
                containerColor = Panel
            )
            "format" -> AlertDialog(
                onDismissRequest = { toolDialog = null },
                title = { AppText("Video Format") },
                text = {
                    Column {
                        listOf("9:16", "16:9", "Original").forEach { item ->
                            TextButton(onClick = { format = item; toolDialog = null }) { AppText((if (format == item) "✓ " else "") + item) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { toolDialog = null }) { AppText("Close") } },
                containerColor = Panel
            )
            "transition" -> AlertDialog(
                onDismissRequest = { toolDialog = null },
                title = { AppText("Transitions", color = Color.White, fontSize = 15.sp) },
                text = {
                    val transitionFolders = listOf("Basic", "Film Burn", "Light Leak")
                    val transitionLibrary = mapOf(
                        "Basic" to listOf("Dip to Black" to "◒", "Dip to White" to "◓", "Flash" to "✦"),
                        "Film Burn" to listOf("Film Burn 1" to "🔥", "Film Burn 2" to "▧"),
                        "Light Leak" to listOf("Light Leak 1" to "☀", "Light Leak 2" to "✦")
                    )
                    val effects = transitionLibrary[selectedTransitionFolder].orEmpty()
                    Column(
                        modifier = Modifier.width(280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            transitionFolders.forEachIndexed { index, folder ->
                                val folderIcon = listOf("▤", "▧", "☼")[index]
                                Surface(
                                    modifier = Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(7.dp))
                                        .clickable { selectedTransitionFolder = folder },
                                    color = if (selectedTransitionFolder == folder) Color(0xFF393052) else Color(0xFF202737),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, if (selectedTransitionFolder == folder) Accent else Color(0xFF394357))
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        AppText("$folderIcon " + when (folder) { "Film Burn" -> "Burn"; "Light Leak" -> "Leak"; else -> "Basic" }, color = Color.White, fontSize = 10.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            effects.chunked(3).forEachIndexed { rowIndex, group ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    group.forEachIndexed { columnIndex, item ->
                                        val effect = item.first
                                        val glyph = item.second
                                        val effectIndex = rowIndex * 3 + columnIndex
                                        val thumbnailBrush = when (selectedTransitionFolder) {
                                            "Film Burn" -> when (effectIndex % 4) {
                                                0 -> Brush.linearGradient(listOf(Color(0xFFFFD36A), Color(0xFFFF6B21), Color(0xFF24131C)))
                                                1 -> Brush.linearGradient(listOf(Color(0xFFFF553D), Color(0xFF9D1C25), Color(0xFF17131D)))
                                                2 -> Brush.linearGradient(listOf(Color(0xFFFFF0C2), Color(0xFFFF8A35), Color(0xFF351A20)))
                                                else -> Brush.linearGradient(listOf(Color(0xFFFFA34A), Color(0xFF3B171B), Color(0xFF111827)))
                                            }
                                            "Light Leak" -> when (effectIndex % 5) {
                                                0 -> Brush.linearGradient(listOf(Color(0xFFFFD45C), Color(0xFFFF7138), Color(0xFF26152D)))
                                                1 -> Brush.linearGradient(listOf(Color(0xFFFF7890), Color(0xFFE52F53), Color(0xFF21152D)))
                                                2 -> Brush.linearGradient(listOf(Color(0xFFFFE36B), Color(0xFF72A66A), Color(0xFF17243B)))
                                                3 -> Brush.linearGradient(listOf(Color(0xFF5BA8FF), Color(0xFF2854B8), Color(0xFF111827)))
                                                else -> Brush.linearGradient(listOf(Color(0xFFE879F9), Color(0xFF8B5CF6), Color(0xFF21152D)))
                                            }
                                            else -> when (effectIndex % 5) {
                                                0 -> Brush.linearGradient(listOf(Color(0xFF9BC5FF), Color(0xFF456CB4), Color(0xFF18243A)))
                                                1 -> Brush.linearGradient(listOf(Color(0xFFCBD5E1), Color(0xFF64748B), Color(0xFF111827)))
                                                2 -> Brush.linearGradient(listOf(Color(0xFF111827), Color(0xFF475569), Color(0xFFE2E8F0)))
                                                3 -> Brush.linearGradient(listOf(Color(0xFF60A5FA), Color(0xFF1D4ED8), Color(0xFF172554)))
                                                else -> Brush.linearGradient(listOf(Color(0xFF818CF8), Color(0xFF4338CA), Color(0xFF172554)))
                                            }
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Surface(
                                                modifier = Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(6.dp))
                                                    .clickable { pendingTimelineTransition = effect; toolDialog = null }
                                                    .dragAndDropSource {
                                                        startTransfer(
                                                            DragAndDropTransferData(
                                                                clipData = ClipData.newPlainText("gitz-transition", effect),
                                                                flags = View.DRAG_FLAG_GLOBAL
                                                            )
                                                        )
                                                    },
                                                color = Color(0xFF202737),
                                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF48536A))
                                            ) {
                                                Box(
                                                    modifier = Modifier.fillMaxSize().background(thumbnailBrush),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    AppText(glyph, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            AppText(
                                                effect,
                                                color = Color(0xFFE5E7EB),
                                                fontSize = 8.sp,
                                                lineHeight = 10.sp,
                                                maxLines = 2,
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth().heightIn(min = 18.dp)
                                            )
                                        }
                                    }
                                    repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                        AppText("Drag a thumbnail to a footage join.", color = Muted, fontSize = 8.sp)
                    }
                },
                confirmButton = {},
                containerColor = Panel,
                tonalElevation = 4.dp
            )
            "manualcut" -> AlertDialog(
                onDismissRequest = { toolDialog = null },
                title = { AppText("Manual Footage Cut") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppText("Enter the start and end times (seconds). The section between them will be removed.", color = Muted, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = manualCutStartInput, onValueChange = { manualCutStartInput = it.filter { ch -> ch.isDigit() || ch == '.' }.take(9) }, label = { AppText("Start (seconds)") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = manualCutEndInput, onValueChange = { manualCutEndInput = it.filter { ch -> ch.isDigit() || ch == '.' }.take(9) }, label = { AppText("End (seconds)") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        TextButton(onClick = {
                            val start = manualCutStartInput.toDoubleOrNull()
                            val end = manualCutEndInput.toDoubleOrNull()
                            if (start != null && end != null && start >= 0.0 && end > start) {
                                val range = (start * 1000.0).toLong() to (end * 1000.0).toLong()
                                manualCutRanges = (manualCutRanges + range).sortedBy { it.first }
                                manualCutStartInput = end.toString()
                                manualCutEndInput = (end + 2.0).toString()
                            } else previewStatus = "Invalid cut times. Make sure the end time is greater than the start time."
                        }) { AppText("＋ Add Excluded Range") }
                        if (manualCutRanges.isEmpty()) AppText("No ranges selected.", color = Muted, fontSize = 12.sp)
                        manualCutRanges.forEachIndexed { index, range ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AppText("${index + 1}. ${"%.2f".format(java.util.Locale.US, range.first / 1000.0)}s – ${"%.2f".format(java.util.Locale.US, range.second / 1000.0)}s", modifier = Modifier.weight(1f), color = Color.White, fontSize = 12.sp)
                                TextButton(onClick = { manualCutRanges = manualCutRanges.filterIndexed { i, _ -> i != index } }) { AppText("Delete") }
                            }
                        }
                        AppText("This cut is applied to the preview and exported video. Make sure the times match the video duration.", color = Muted, fontSize = 11.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val source = footageTimeline.clips.firstOrNull { it.mediaType == FootageMediaType.VIDEO }?.sourceUri?.let { Uri.parse(it) }
                            ?: videoUri?.takeIf { detectFootageMediaType(context, it) == FootageMediaType.VIDEO }
                        if (source != null && !previewBusy) {
                            previewBusy = true
                            previewStatus = "Applying manual cuts..."
                            val ranges = manualCutRanges
                            Thread {
                                try {
                                    val base = SilenceAutoEditor.analyze(context.applicationContext, source).clips
                                    val kept = subtractClipRanges(base, ranges)
                                    require(kept.isNotEmpty()) { "No footage remains after applying the cuts." }
                                    mainHandler.post {
                                        previewClips = kept
                                        previewGeneration += 1L
                                        previewBusy = false
                                        previewStatus = "Manual cuts applied · ${kept.size} clips remaining."
                                        toolDialog = null
                                    }
                                } catch (error: Throwable) {
                                    mainHandler.post {
                                        previewBusy = false
                                        previewStatus = "Failed to apply cuts: " + (error.message ?: error.javaClass.simpleName)
                                    }
                                }
                            }.start()
                        }
                    }) { AppText("Apply to Preview") }
                },
                dismissButton = { TextButton(onClick = { toolDialog = null }) { AppText("Close") } },
                containerColor = Panel
            )
            "remove_background" -> AlertDialog(
                onDismissRequest = { toolDialog = null },
                title = { AppText("Remove Background") },
                text = {
                    AppText(
                        "Tambahkan video orang ke track Overlay, pilih klipnya, lalu aktifkan Remove Background (person) di pengaturan klip.",
                        color = Muted
                    )
                },
                confirmButton = {
                    TextButton(onClick = { toolDialog = null }) { AppText("OK") }
                },
                containerColor = Panel
            )
            "cut" -> AlertDialog(
                onDismissRequest = { toolDialog = null },
                title = { AppText("Auto Cut") },
                text = { AppText("Auto Cut detects silent pauses and rearranges clips. Analysis starts when you tap Auto Cut.", color = Muted) },
                confirmButton = { TextButton(onClick = { toolDialog = null }) { AppText("Got it") } },
                containerColor = Panel
            )
        }
    }

    if (settingsDialogOpen) {
        AlertDialog(
            onDismissRequest = { settingsDialogOpen = false },
            title = { AppText("General Settings") },
            text = {
                Column {
                    AppText("Language", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    val selectedLanguage = LocalAppLanguage.current
                    val setAppLanguage = LocalSetAppLanguage.current
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { setAppLanguage(AppLanguage.ENGLISH) }) {
                            AppText(if (selectedLanguage == AppLanguage.ENGLISH) "✓ English" else "English")
                        }
                        TextButton(onClick = { setAppLanguage(AppLanguage.INDONESIAN) }) {
                            AppText(if (selectedLanguage == AppLanguage.INDONESIAN) "✓ Bahasa Indonesia" else "Bahasa Indonesia")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { settingsDialogOpen = false }) { AppText("Close") }
            },
            dismissButton = {
                TextButton(onClick = { settingsDialogOpen = false; clearCacheDialogOpen = true }) { AppText("Clear Cache") }
            },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }

    if (clearCacheDialogOpen) {
        AlertDialog(
            onDismissRequest = { clearCacheDialogOpen = false },
            title = { AppText("Clear app cache?") },
            text = { AppText("Only temporary files will be deleted. Projects, source videos, rendered MP4 files, settings, and the Groq API key will remain safe.", color = Muted) },
            confirmButton = {
                TextButton(enabled = !captionBusy && !previewBusy && !isExporting, onClick = {
                    fun clearCacheDirectory(directory: File?) {
                        if (directory == null || !directory.exists()) return
                        directory.listFiles()?.forEach { child ->
                            if (child.isDirectory) child.deleteRecursively() else child.delete()
                        }
                    }
                    clearCacheDirectory(context.cacheDir)
                    clearCacheDirectory(context.externalCacheDir)
                    previewStatus = "Temporary cache cleared."
                    clearCacheDialogOpen = false
                }) { AppText("Clear Cache", color = Color(0xFFFCA5A5)) }
            },
            dismissButton = { TextButton(onClick = { clearCacheDialogOpen = false }) { AppText("Cancel") } },
            containerColor = Panel
        )
    }
    if (captionSuccessMessage != null) {
        AlertDialog(
            onDismissRequest = { captionSuccessMessage = null },
            title = { AppText("Auto Captions Created", color = Color(0xFF86EFAC)) },
            text = { AppText(captionSuccessMessage!!) },
            confirmButton = {
                TextButton(onClick = { captionSuccessMessage = null }) { AppText("View Captions") }
            },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }

    if (editingCaptionBlockId != null) {
        val currentEditLines = buildCaptionBlocksById(captionWords)
        val currentEditIndex = captionBlockIndex(currentEditLines, editingCaptionBlockId.orEmpty())
        if (currentEditIndex < 0) editingCaptionBlockId = null
        val hasUnsavedCaptionChanges = editingCaptionLineText != editingCaptionLineOriginalText
        AlertDialog(
            onDismissRequest = { editingCaptionBlockId = null },
            title = { AppText("Edit Captions Text") },
            text = {
                Column {
                    AppText("Word timing stays within the original caption interval.", color = Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = editingCaptionLineText,
                        onValueChange = { editingCaptionLineText = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        maxLines = 4
                    )
                }
            },
            confirmButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        enabled = adjacentCaptionBlockId(
                            currentEditLines, editingCaptionBlockId.orEmpty(), -1
                        ) != null,
                        onClick = {
                            if (saveCaptionDraft()) {
                                val linesAfterSave = buildCaptionBlocksById(captionWords)
                                val savedBlockId = editingCaptionBlockId
                                val targetId = savedBlockId?.let {
                                    adjacentCaptionBlockId(linesAfterSave, it, -1)
                                }
                                val targetLine = targetId?.let { id -> linesAfterSave.firstOrNull { it.id == id } }
                                if (targetLine != null) {
                                    editingCaptionBlockId = targetLine.id
                                    editingCaptionLineText = targetLine.text
                                    editingCaptionLineOriginalText = targetLine.text
                                }
                            }
                        }
                    ) { AppText("Previous") }
                    TextButton(
                        enabled = adjacentCaptionBlockId(
                            currentEditLines, editingCaptionBlockId.orEmpty(), 1
                        ) != null,
                        onClick = {
                            if (saveCaptionDraft()) {
                                val linesAfterSave = buildCaptionBlocksById(captionWords)
                                val savedBlockId = editingCaptionBlockId
                                val targetId = savedBlockId?.let {
                                    adjacentCaptionBlockId(linesAfterSave, it, 1)
                                }
                                val targetLine = targetId?.let { id -> linesAfterSave.firstOrNull { it.id == id } }
                                if (targetLine != null) {
                                    editingCaptionBlockId = targetLine.id
                                    editingCaptionLineText = targetLine.text
                                    editingCaptionLineOriginalText = targetLine.text
                                }
                            }
                        }
                    ) { AppText("Next") }
                    Button(
                        onClick = { saveCaptionDraft() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (hasUnsavedCaptionChanges) Color(0xFFE53935) else Accent,
                            contentColor = Color.White
                        )
                    ) { AppText("Save") }
                    TextButton(onClick = { editingCaptionBlockId = null }) { AppText("Exit") }
                }
            },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }

    if (isExporting) {
        Popup(
            alignment = Alignment.TopStart,
            offset = renderPopupOffset,
            properties = PopupProperties(focusable = false)
        ) {
            Surface(
                modifier = Modifier.width(238.dp).pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        renderPopupOffset = IntOffset(
                            (renderPopupOffset.x + dragAmount.x.roundToInt()).coerceAtLeast(0),
                            (renderPopupOffset.y + dragAmount.y.roundToInt()).coerceAtLeast(0)
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF202638),
                shadowElevation = 12.dp,
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF6652A8))
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppText("GITZ RENDER", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Spacer(Modifier.weight(1f))
                        AppText("GESER", fontSize = 9.sp, color = Color(0xFFB7A7E8))
                    }
                    AppText(
                        if (renderProgressPercent > 0) "$renderProgressPercent% selesai" else "Menyiapkan render…",
                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White
                    )
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { renderProgressPercent / 100f },
                        modifier = Modifier.fillMaxWidth().height(5.dp),
                        color = Color(0xFF9B7BFF),
                        trackColor = Color(0xFF41495B)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            AppText("Berjalan", fontSize = 9.sp, color = Muted)
                            AppText(formatRenderClock(renderElapsedMs), fontSize = 12.sp, color = Color.White)
                        }
                        Column(Modifier.weight(1f)) {
                            AppText("Estimasi sisa", fontSize = 9.sp, color = Muted)
                            AppText(renderRemainingMs?.let { formatRenderClock(it) } ?: "Menghitung…", fontSize = 12.sp, color = Color.White)
                        }
                    }
                }
            }
        }
    }
    if (exportMessage != null) {
        AlertDialog(
            onDismissRequest = { if (!isExporting) exportMessage = null },
            title = { AppText(if (exportMessage!!.startsWith("Video processed successfully")) "Processing Complete" else "Video Processing") },
            text = { AppText(exportMessage!!) },
            confirmButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (lastExportFile != null && exportMessage!!.startsWith("MP4 RENDER COMPLETE")) {
                        TextButton(onClick = {
                            try {
                                val outputFile = lastExportFile
                                    ?: throw IllegalStateException("Output file not found")
                                if (!outputFile.exists() || outputFile.length() <= 0L) {
                                    throw IllegalStateException("Output file is unavailable or empty")
                                }
                                val videoUri = androidx.core.content.FileProvider.getUriForFile(
                                    context, context.packageName + ".fileprovider", outputFile
                                )
                                val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(videoUri, "video/mp4")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(openIntent, "Play rendered MP4"))
                            } catch (e: Exception) {
                                exportMessage = "Unable to open the video automatically. File saved at:\n" +
                                    (lastExportFile?.absolutePath ?: "Movies/Gitz AI Editor")
                            }
                        }) { AppText("Play Rendered Video") }
                    }
                    TextButton(onClick = { exportMessage = null }) { AppText("Got it") }
                }
            },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }
}


private fun formatRenderClock(milliseconds: Long): String {
    val totalSeconds = milliseconds.coerceAtLeast(0L) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(java.util.Locale.US, minutes, seconds)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LongPressIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    accent: Boolean = false,
    iconSize: androidx.compose.ui.unit.Dp = 18.dp,
    touchSize: androidx.compose.ui.unit.Dp = 38.dp
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Surface(
        modifier = modifier
            .size(touchSize)
            .clip(RoundedCornerShape(11.dp))
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = {
                    android.widget.Toast.makeText(context, label, android.widget.Toast.LENGTH_SHORT).show()
                }
            ),
        shape = RoundedCornerShape(11.dp),
        color = when {
            accent && enabled -> Accent
            selected -> Accent.copy(alpha = 0.28f)
            else -> Panel
        },
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected || accent) Accent.copy(alpha = 0.65f) else Color(0xFF303849)
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) Color.White else Muted.copy(alpha = 0.4f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TextAction(
    label: String,
    enabled: Boolean = true,
    accent: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AppText(
        text = label,
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onClick)
            .padding(horizontal = 3.dp, vertical = 4.dp),
        color = when {
            !enabled -> Muted.copy(alpha = 0.4f)
            accent -> Color(0xFF67E8F9)
            else -> Color.White
        },
        fontSize = 10.sp,
        fontWeight = if (accent) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactTool(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AppText(
        text = title,
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 1.dp, vertical = 5.dp),
        color = if (enabled) Color.White else Muted.copy(alpha = 0.4f),
        fontSize = 9.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}

@Composable
private fun FormatOption(
    ratio: String,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(13.dp),
        color = if (selected) Color(0xFF493477) else Panel,
        border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Accent else Color(0xFF252B38))
    ) {
        Column(modifier = Modifier.padding(vertical = 11.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AppText((if (selected) "✓ " else "") + ratio, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            AppText(label, fontSize = 10.sp, color = if (selected) Color(0xFFE0D5FF) else Muted)
        }
    }
}

/** Smoothly interpolate manual zoom keyframes on the original source-video timeline. */
private fun interpolatePreviewKeyframe(points: List<ZoomKeyframe>, timeMs: Long): ZoomKeyframe? {
    if (points.isEmpty()) return null
    val sorted = points.sortedBy { it.timeMs }.toMutableList()
    if (sorted.first().timeMs > 0L) sorted.add(0, ZoomKeyframe(0L, 1f))
    if (timeMs <= sorted.first().timeMs) return sorted.first()
    if (timeMs >= sorted.last().timeMs) return sorted.last()
    val rightIndex = sorted.indexOfFirst { it.timeMs >= timeMs }.coerceAtLeast(1)
    val left = sorted[rightIndex - 1]
    val right = sorted[rightIndex]
    val span = (right.timeMs - left.timeMs).coerceAtLeast(1L)
    val t = ((timeMs - left.timeMs).toFloat() / span).coerceIn(0f, 1f)
    val eased = t * t * (3f - 2f * t)
    return ZoomKeyframe(
        timeMs = timeMs,
        scale = left.scale + (right.scale - left.scale) * eased,
        offsetX = left.offsetX + (right.offsetX - left.offsetX) * eased,
        offsetY = left.offsetY + (right.offsetY - left.offsetY) * eased
    )
}

/** Subtract source-timeline removal ranges from retained source clips. */
private fun subtractClipRanges(clips: List<Pair<Long, Long>>, removalRanges: List<Pair<Long, Long>>): List<Pair<Long, Long>> {
    var result = clips
    for ((rawStart, rawEnd) in removalRanges.sortedBy { it.first }) {
        val start = rawStart.coerceAtLeast(0L)
        val end = rawEnd.coerceAtLeast(start)
        if (end <= start) continue
        result = result.flatMap { (clipStart, clipEnd) ->
            if (end <= clipStart || start >= clipEnd) listOf(clipStart to clipEnd)
            else buildList {
                if (start > clipStart) add(clipStart to start.coerceAtMost(clipEnd))
                if (end < clipEnd) add(end.coerceAtLeast(clipStart) to clipEnd)
            }
        }
    }
    return result.filter { it.second - it.first >= 100L }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPreview(
    playlist: List<FootageClip>,
    previewSourceOverrides: Map<String, String>,
    selectedClipId: String?,
    words: List<CaptionWord>,
    captionStyle: CaptionStyleConfig,
    clips: List<Pair<Long, Long>>?,
    previewGeneration: Long,
    outputFormat: String,
    overlayImageUri: Uri?,
    overlayClips: List<OverlayClip>,
    onCanvasTransformLiveChange: (String, Float, Float, Float) -> Unit,
    onCanvasTransformChange: (String, Float, Float, Float) -> Unit,
    editingStyle: String,
    zoomKeyframes: List<ZoomKeyframe>,
    transitionConfigs: Map<String, ClipTransitionConfig>,
    seekRequestMs: Long,
    seekRequestToken: Long,
    autoPlaySeekRequestToken: Long,
    pauseForTrimMode: Boolean,
    onPositionChange: (Long) -> Unit,
    onPlaybackStateChange: (Boolean) -> Unit,
    onCaptionPositionChange: (Float, Float) -> Unit,
    onCaptionFontSizeChange: (Float) -> Unit,
    onResetClick: () -> Unit,
    onUndoClick: () -> Unit,
    onRedoClick: () -> Unit,
    canUndo: Boolean,
    canRedo: Boolean,
    canDeleteSelected: Boolean,
    onDeleteSelectedClick: () -> Unit,
    onSplitClick: (Long) -> Unit,
    isExporting: Boolean,
    toolsContent: @Composable () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val playlistMediaKey = remember(playlist, previewSourceOverrides) {
        playlist.map { clip ->
            listOf(clip.id, clip.sourceUri, clip.trimStartMs, clip.trimEndMs, clip.mediaType.name,
                clip.backgroundReplacementUri, clip.backgroundReplacementMediaType.name,
                previewSourceOverrides[backgroundPreviewKey(clip)])
        }
    }
    val playlistUris = remember(playlistMediaKey) {
        playlist.map { clip -> Uri.parse(previewSourceOverrides[backgroundPreviewKey(clip)] ?: clip.sourceUri) }
    }
    val playlistItems = remember(playlistMediaKey) {
        playlist.map { clip ->
            val previewUri = previewSourceOverrides[backgroundPreviewKey(clip)] ?: clip.sourceUri
            val itemBuilder = MediaItem.Builder().setUri(Uri.parse(previewUri))
            if (clip.mediaType == FootageMediaType.IMAGE) {
                itemBuilder.setImageDurationMs(clip.durationMs)
            } else {
                itemBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs)
                        .setEndPositionMs(clip.trimEndMs)
                        .build()
                )
            }
            itemBuilder.build()
        }
    }
    val playlistDurations = remember(playlist) { playlist.map { it.durationMs.coerceAtLeast(1L) } }
    val totalPlaylistDuration = playlistDurations.sum().coerceAtLeast(1L)
    val player = remember(playlistMediaKey) { ExoPlayer.Builder(context).build() }
    // Prefer Media3's resolved clipped-window durations when available. Metadata
    // durations remain the fallback while a source window is still unresolved.
    fun currentPlaybackDurations(): List<Long> {
        val timeline = player.currentTimeline
        return playlist.indices.map { clipIndex ->
            val actualDuration = if (clipIndex < timeline.windowCount) {
                timeline.getWindow(clipIndex, androidx.media3.common.Timeline.Window()).durationMs
            } else androidx.media3.common.C.TIME_UNSET
            if (actualDuration > 0L && actualDuration != androidx.media3.common.C.TIME_UNSET) {
                actualDuration
            } else playlistDurations[clipIndex]
        }
    }
    var positionMs by remember(playlistUris) { mutableStateOf(0L) }
    var durationMs by remember(playlistUris) { mutableStateOf(totalPlaylistDuration) }
    var isPlaying by remember(playlistUris) { mutableStateOf(true) }
    LaunchedEffect(isPlaying) { onPlaybackStateChange(isPlaying) }
    var activeClipIndex by remember(playlistUris) { mutableStateOf(0) }
    var sourceAspectRatio by remember(playlistUris) { mutableStateOf(16f / 9f) }
    var previewZoomScale by remember(playlistUris) { mutableStateOf(1f) }
    var previewZoomX by remember(playlistUris) { mutableStateOf(0f) }
    var previewZoomY by remember(playlistUris) { mutableStateOf(0f) }
    // Read the latest playback/keyframe transform inside pointerInput without
    // restarting the gesture detector every time the playback ticker advances.
    val latestPreviewZoomScale = rememberUpdatedState(previewZoomScale)
    val latestPreviewZoomX = rememberUpdatedState(previewZoomX)
    val latestPreviewZoomY = rememberUpdatedState(previewZoomY)
    // Manual Canvas position is stored by clip identity, so changing the active footage
    // does not carry the previous footage position into the next one.
    val canvasTransformKey = remember(playlist, outputFormat) { playlist.map { clip -> if (outputFormat == "16:9") listOf(clip.id, clip.canvasScaleLandscape, clip.canvasOffsetXLandscape, clip.canvasOffsetYLandscape) else listOf(clip.id, clip.canvasScale, clip.canvasOffsetX, clip.canvasOffsetY) } }
    val manualCanvasOffsets = remember(canvasTransformKey) {
        mutableStateMapOf<String, Offset>().apply {
            playlist.forEach { clip -> put(clip.id, if (outputFormat == "16:9") Offset(clip.canvasOffsetXLandscape, clip.canvasOffsetYLandscape) else Offset(clip.canvasOffsetX, clip.canvasOffsetY)) }
        }
    }
    val manualCanvasScales = remember(canvasTransformKey) {
        mutableStateMapOf<String, Float>().apply {
            playlist.forEach { clip -> put(clip.id, if (outputFormat == "16:9") clip.canvasScaleLandscape else clip.canvasScale) }
        }
    }
    val latestOnCanvasTransformChange = rememberUpdatedState(onCanvasTransformChange)
    val activeCanvasClipId = playlist.getOrNull(activeClipIndex)?.id
    val activeCanvasOffset = activeCanvasClipId?.let { manualCanvasOffsets[it] } ?: Offset.Zero
    val activeCanvasScale = activeCanvasClipId?.let { manualCanvasScales[it] } ?: 1f
    LaunchedEffect(activeCanvasClipId, activeCanvasOffset, activeCanvasScale) {
        if (activeCanvasClipId != null) {
            delay(350)
            latestOnCanvasTransformChange.value(
                activeCanvasClipId,
                activeCanvasScale,
                activeCanvasOffset.x,
                activeCanvasOffset.y
            )
        }
    }
    var canvasGuideX by remember(playlist.map { it.id }) { mutableStateOf(0) }
    var canvasGuideY by remember(playlist.map { it.id }) { mutableStateOf(0) }
    LaunchedEffect(outputFormat, sourceAspectRatio, activeClipIndex) {
        canvasGuideX = 0
        canvasGuideY = 0
    }
    val previewClips = clips?.takeIf { it.isNotEmpty() }?.takeIf { playlist.size <= 1 }

    fun seekGlobalTimeline(targetMs: Long) {
        val durations = currentPlaybackDurations()
        val totalDuration = durations.sum().coerceAtLeast(1L)
        var remaining = targetMs.coerceIn(0L, totalDuration)
        var targetIndex = 0
        while (targetIndex < durations.lastIndex && remaining >= durations[targetIndex]) {
            remaining -= durations[targetIndex]
            targetIndex++
        }
        player.seekTo(targetIndex, remaining.coerceIn(0L, durations[targetIndex]))
        activeClipIndex = targetIndex
        positionMs = targetMs.coerceIn(0L, totalDuration)
    }

DisposableEffect(player) {
        onDispose { player.release() }
    }
    LaunchedEffect(pauseForTrimMode) {
        if (pauseForTrimMode) {
            player.pause()
            player.playWhenReady = false
            isPlaying = false
        }
    }
    LaunchedEffect(seekRequestToken) {
        if (seekRequestToken > 0L) {
            player.pause()
            seekGlobalTimeline(seekRequestMs)
            isPlaying = false
            onPositionChange(seekRequestMs.coerceIn(0L, totalPlaylistDuration))
        }
    }
    LaunchedEffect(autoPlaySeekRequestToken) {
        if (autoPlaySeekRequestToken > 0L) {
            seekGlobalTimeline(seekRequestMs)
            player.playWhenReady = true
            player.play()
            isPlaying = true
            onPositionChange(seekRequestMs.coerceIn(0L, totalPlaylistDuration))
        }
    }
    DisposableEffect(player, playlistItems, previewClips, outputFormat, previewGeneration, selectedClipId) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val pixelCorrectedRatio =
                        videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio /
                            videoSize.height.toFloat()
                    sourceAspectRatio = if (
                        videoSize.unappliedRotationDegrees == 90 ||
                        videoSize.unappliedRotationDegrees == 270
                    ) {
                        1f / pixelCorrectedRatio
                    } else {
                        pixelCorrectedRatio
                    }
                }
            }
        }
        player.addListener(listener)
        // Load each source once as a playlist. ExoPlayer advances to the next
        // footage automatically, preserving the order selected in the footage list.
        player.stop()
        player.clearMediaItems()
        val targetClipIndex = playlist.indexOfFirst { it.id == selectedClipId }.takeIf { it >= 0 } ?: 0
        player.setMediaItems(playlistItems, targetClipIndex, 0L)
        activeClipIndex = targetClipIndex
        positionMs = playlistDurations.take(targetClipIndex).sum()
        // No automatic Fit/Fill crop effect: show the complete source frame initially.
        player.setVideoEffects(emptyList())
        player.prepare()
        if (!previewClips.isNullOrEmpty() && playlist.size <= 1) {
            // previewClips use original-source timestamps, while a clipped MediaItem
            // seeks from the beginning of its retained window.
            val sourceStartMs = playlist[targetClipIndex].trimStartMs
            val firstKeptPositionMs = (previewClips.first().first - sourceStartMs)
                .coerceIn(0L, playlistDurations[targetClipIndex])
            player.seekTo(targetClipIndex, firstKeptPositionMs)
        } else player.seekTo(targetClipIndex, 0L)
        if (pauseForTrimMode) {
            player.pause()
            player.playWhenReady = false
            isPlaying = false
        } else {
            player.playWhenReady = true
            isPlaying = true
        }
        onDispose { player.removeListener(listener) }
    }

    // Keep caption timestamps on the original source timeline. ExoPlayer reports
    // currentPosition relative to each clipped media item, so add that clip's source
    // start time before resolving the active caption line.
    val captionLines = remember(words, captionStyle.wordsPerLine) { buildCaptionLines(words, captionStyle.wordsPerLine) }
    val activeLineIndex = activeCaptionLineIndex(captionLines, positionMs)
    // Preview Dip transitions as a color overlay centered on each clip boundary.
    // The same per-boundary settings are consumed by the export pipeline.
    val activeDipOverlay = run {
        var elapsedBeforeClip = 0L
        var strongestAlpha = 0f
        var overlayColor: Color? = null
        for (index in 0 until playlist.lastIndex) {
            elapsedBeforeClip += playlist[index].durationMs
            val config = transitionConfigs["${playlist[index].id}|${playlist[index + 1].id}"]
            val color = when (config?.style) {
                "Dip to Black" -> Color.Black
                "Dip to White" -> Color.White
                else -> null
            }
            val duration = config?.durationMs?.coerceIn(0, 6000) ?: 0
            if (color != null && duration > 0) {
                val transitionStart = elapsedBeforeClip + (config?.startOffsetMs ?: -(duration / 2))
                val transitionEnd = transitionStart + duration
                // The edit point is the fixed peak of a dip. The left and right
                // handles control their own fade lengths independently.
                val fadePlan = TransitionEdgeFadePlan.create(
                    config?.startOffsetMs ?: -(duration / 2),
                    duration,
                    Int.MAX_VALUE
                )
                val leftDuration = fadePlan.fadeOutDurationMs.toLong()
                val rightDuration = fadePlan.fadeInDurationMs.toLong()
                val alpha = if (positionMs in transitionStart..transitionEnd) {
                    if (positionMs <= elapsedBeforeClip) {
                        if (leftDuration > 0L) {
                            smoothTransitionProgress((positionMs - transitionStart).toFloat() / leftDuration.toFloat())
                        } else 1f
                    } else {
                        if (rightDuration > 0L) {
                            smoothTransitionProgress((transitionEnd - positionMs).toFloat() / rightDuration.toFloat())
                        } else 1f
                    }
                } else 0f
                if (alpha > strongestAlpha) {
                    strongestAlpha = alpha
                    overlayColor = color
                }
            }
        }
        if (strongestAlpha > 0f && overlayColor != null) overlayColor to strongestAlpha else null
    }
    // Preview the Flash preset as a white pulse around the cut, using the same
    // independently positioned left/right transition durations as the export.
    val activeFlashAlpha = run {
        var elapsedBeforeClip = 0L
        var strongestAlpha = 0f
        for (index in 0 until playlist.lastIndex) {
            elapsedBeforeClip += playlist[index].durationMs
            val config = transitionConfigs["${playlist[index].id}|${playlist[index + 1].id}"]
            val duration = config?.durationMs?.coerceIn(0, 6000) ?: 0
            if (config?.style == "Flash" && duration > 0) {
                val startOffset = config.startOffsetMs
                val transitionStart = elapsedBeforeClip + startOffset
                val transitionEnd = transitionStart + duration
                val fadePlan = TransitionEdgeFadePlan.create(startOffset, duration, Int.MAX_VALUE)
                val alpha = when {
                    positionMs in transitionStart..elapsedBeforeClip && fadePlan.fadeOutDurationMs > 0 ->
                        smoothTransitionProgress((positionMs - transitionStart).toFloat() / fadePlan.fadeOutDurationMs.toFloat()) * 0.78f
                    positionMs > elapsedBeforeClip && positionMs in elapsedBeforeClip..transitionEnd && fadePlan.fadeInDurationMs > 0 ->
                        smoothTransitionProgress((transitionEnd - positionMs).toFloat() / fadePlan.fadeInDurationMs.toFloat()) * 0.78f
                    else -> 0f
                }
                strongestAlpha = maxOf(strongestAlpha, alpha)
            }
        }
        strongestAlpha
    }

    val activeLightBurn = run {
        var elapsedBeforeClip = 0L
        var strongest: Pair<String, Float>? = null
        for (index in 0 until playlist.lastIndex) {
            elapsedBeforeClip += playlist[index].durationMs
            val config = transitionConfigs["${playlist[index].id}|${playlist[index + 1].id}"]
            val duration = config?.durationMs?.coerceIn(0, 6000) ?: 0
            val style = config?.style
            if (style != null && (style.startsWith("Light Leak") || style.startsWith("Film Burn")) && duration > 0) {
                val start = elapsedBeforeClip + config.startOffsetMs
                val end = start + duration
                val plan = TransitionEdgeFadePlan.create(config.startOffsetMs, duration, Int.MAX_VALUE)
                val alpha = when {
                    positionMs in start..elapsedBeforeClip && plan.fadeOutDurationMs > 0 ->
                        ((positionMs - start).toFloat() / plan.fadeOutDurationMs.toFloat()).coerceIn(0f, 1f) * 0.72f
                    positionMs > elapsedBeforeClip && positionMs in start..end && plan.fadeInDurationMs > 0 ->
                        ((end - positionMs).toFloat() / plan.fadeInDurationMs.toFloat()).coerceIn(0f, 1f) * 0.72f
                    else -> 0f
                }
                if (alpha > (strongest?.second ?: 0f)) strongest = style to alpha
            }
        }
        strongest
    }

    DisposableEffect(player, previewClips, zoomKeyframes) {
        val handler = Handler(Looper.getMainLooper())
        val ticker = object : Runnable {
            override fun run() {
                val playbackDurations = currentPlaybackDurations()
                val playbackTotalDuration = playbackDurations.sum().coerceAtLeast(1L)
                val index = player.currentMediaItemIndex.coerceIn(0, playlist.lastIndex.coerceAtLeast(0))
                val localPosition = player.currentPosition.coerceAtLeast(0L)
                val offset = playbackDurations.take(index).sum()
                var currentPosition = offset + localPosition
                if (!previewClips.isNullOrEmpty() && playlist.size <= 1) {
                    // Silence/Manual Cut ranges are stored on the original source
                    // timeline. Convert the clipped player's local position back to
                    // source time for range checks, and convert seek targets the
                    // other way before seeking inside the clipped MediaItem.
                    val sourceStartMs = playlist[index].trimStartMs
                    val sourcePositionMs = sourceStartMs + localPosition
                    val currentClip = previewClips.indexOfFirst {
                        sourcePositionMs >= it.first && sourcePositionMs < it.second
                    }
                    val firstKeptPositionMs = (previewClips.first().first - sourceStartMs)
                        .coerceIn(0L, playlistDurations[index])
                    if (currentClip < 0 && sourcePositionMs >= previewClips.last().second) {
                        player.pause()
                        player.seekTo(index, firstKeptPositionMs)
                        currentPosition = firstKeptPositionMs
                    } else if (currentClip < 0 && sourcePositionMs < previewClips.first().first) {
                        player.seekTo(index, firstKeptPositionMs)
                        currentPosition = firstKeptPositionMs
                    }
                }
                activeClipIndex = index
                positionMs = currentPosition
                onPositionChange(currentPosition)
                durationMs = playbackTotalDuration
                // Single-source clips use original-source time; multi-footage uses assembled time.
                val keyframeTimeMs = if (playlist.size == 1) {
                    playlist[0].trimStartMs + localPosition
                } else currentPosition
                val manual = interpolatePreviewKeyframe(zoomKeyframes, keyframeTimeMs)
                if (manual != null) {
                    previewZoomScale = manual.scale
                    previewZoomX = manual.offsetX
                    previewZoomY = manual.offsetY
                } else {
                    previewZoomScale = 1f
                    previewZoomX = 0f
                    previewZoomY = 0f
                }
                handler.postDelayed(this, 100L)
            }
        }
        handler.post(ticker)
        onDispose { handler.removeCallbacks(ticker) }
    }

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      androidx.compose.foundation.layout.BoxWithConstraints(
          modifier = Modifier.fillMaxWidth(),
          contentAlignment = Alignment.Center
      ) {
          // Playback remains a square viewing area; the actual canvas inside it
          // follows the selected export ratio and is visibly bounded.
          val previewRatio = when (outputFormat) {
              "9:16" -> 9f / 16f
              "16:9" -> 16f / 9f
              else -> sourceAspectRatio.coerceIn(0.1f, 10f)
          }
          val controlRoom = 48.dp
          val guideScope = rememberCoroutineScope()
          val availablePreviewHeight = (maxHeight - controlRoom).coerceAtLeast(120.dp)
          val frameSide = minOf(320.dp, maxWidth, availablePreviewHeight)
          val frameHeight = frameSide
          val frameWidth = frameSide
          val canvasWidth = if (previewRatio < 1f) frameSide * previewRatio else frameSide
          val canvasHeight = if (previewRatio > 1f) frameSide / previewRatio else frameSide
          Box(
              modifier = Modifier.width(frameWidth).height(frameHeight)
                  .background(Color(0xFF090909)),
              contentAlignment = Alignment.Center
          ) {
          Box(
              modifier = Modifier.width(canvasWidth).height(canvasHeight)
                  .clip(RoundedCornerShape(0.dp))
                  .pointerInput(canvasTransformKey, activeClipIndex, sourceAspectRatio, previewRatio) {
                      var guideClearJob: kotlinx.coroutines.Job? = null
                      detectTransformGestures { _, pan, zoomChange, _ ->
                          val clipId = playlist.getOrNull(activeClipIndex)?.id ?: return@detectTransformGestures
                          val currentOffset = manualCanvasOffsets[clipId] ?: Offset.Zero
                          val currentScale = manualCanvasScales[clipId] ?: 1f
                          var nextScale = (currentScale * zoomChange).coerceIn(0.5f, 4f)
                          // Fill must cover the canvas for either source orientation.
                          val fillScale = if (sourceAspectRatio > 0f && previewRatio > 0f) {
                              maxOf(previewRatio / sourceAspectRatio, sourceAspectRatio / previewRatio)
                          } else Float.POSITIVE_INFINITY
                          // Stronger Zoom magnet: use a wider 8dp capture zone around Fill.
                          // Once captured, snap exactly to Fill; the next gesture can still
                          // zoom beyond it because this is not a permanent clamp.
                          val zoomMagnetRange = 8.dp.toPx() / size.height.coerceAtLeast(1).toFloat()
                          val currentKeyframeScale = latestPreviewZoomScale.value
                          val currentKeyframeX = latestPreviewZoomX.value
                          val currentKeyframeY = latestPreviewZoomY.value
                          val targetManualScale = fillScale / currentKeyframeScale.coerceAtLeast(0.001f)
                          if (fillScale.isFinite() &&
                              kotlin.math.abs(nextScale - targetManualScale) <= zoomMagnetRange) {
                              nextScale = targetManualScale.coerceIn(0.5f, 4f)
                          }
                          val rawOffset = currentOffset + Offset(
                              pan.x / size.width.coerceAtLeast(1).toFloat(),
                              pan.y / size.height.coerceAtLeast(1).toFloat()
                          )
                          val snapDistanceX = 3.dp.toPx() / size.width.coerceAtLeast(1).toFloat()
                          val snapDistanceY = 3.dp.toPx() / size.height.coerceAtLeast(1).toFloat()

                          // Use the actual FIT-rendered source bounds for each axis.
                          // A generic (scale - 1) offset is wrong whenever FIT letterboxes
                          // the source horizontally or vertically.
                          val fitWidth = minOf(1f, sourceAspectRatio / previewRatio)
                          val fitHeight = minOf(1f, previewRatio / sourceAspectRatio)
                          val effectiveScale = currentKeyframeScale * nextScale
                          fun snapAxis(
                               raw: Float,
                               fittedExtent: Float,
                               keyframeOffset: Float,
                               snapDistance: Float
                           ): Pair<Float, Int> {
                               val halfExtent = fittedExtent * effectiveScale / 2f
                               val keyOffset = keyframeOffset * 0.5f
                               val candidates = listOf(
                                   Triple(-keyOffset, 1, kotlin.math.abs(raw + keyOffset)),
                                   Triple(-0.5f + halfExtent - keyOffset, 2, kotlin.math.abs(raw - (-0.5f + halfExtent - keyOffset))),
                                   Triple(0.5f - halfExtent - keyOffset, 3, kotlin.math.abs(raw - (0.5f - halfExtent - keyOffset)))
                               )
                               val nearest = candidates.minByOrNull { it.third }
                               return if (nearest != null && nearest.third <= snapDistance) nearest.first to nearest.second else raw to 0
                           }

                           val snappedX = snapAxis(rawOffset.x, fitWidth, currentKeyframeX, snapDistanceX)
                           val snappedY = snapAxis(rawOffset.y, fitHeight, currentKeyframeY, snapDistanceY)
                           manualCanvasOffsets[clipId] = Offset(snappedX.first, snappedY.first)
                          manualCanvasScales[clipId] = nextScale
                          onCanvasTransformLiveChange(clipId, nextScale, snappedX.first, snappedY.first)
                          canvasGuideX = snappedX.second
                          canvasGuideY = snappedY.second
                          guideClearJob?.cancel()
                          guideClearJob = guideScope.launch {
                              delay(300)
                              canvasGuideX = 0
                              canvasGuideY = 0
                          }
                      }
                  }
          ) {
        AndroidView(
            factory = { viewContext ->
                // TextureView renders reliably inside a clipped/scrolling Compose layout.
                // The default SurfaceView can appear black when embedded in this preview card.
                (android.view.LayoutInflater.from(viewContext)
                    .inflate(R.layout.player_preview, null, false) as PlayerView).apply {
                    this.player = player
                    useController = false
                    // Presentation handles Fill crop, so PlayerView must not crop again.
                    resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
            },
            update = {
                it.player = player
                it.useController = false
                // Presentation handles Fill crop, so PlayerView must not crop again.
                it.resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
            },
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val clipId = playlist.getOrNull(activeClipIndex)?.id
                val manualScale = clipId?.let { manualCanvasScales[it] } ?: 1f
                scaleX = previewZoomScale * manualScale
                scaleY = previewZoomScale * manualScale
                val manualOffset = clipId?.let { manualCanvasOffsets[it] } ?: Offset.Zero
                // Keyframe offsets use half-frame units, matching Media3 normalized coordinates.
                // Manual pinch offsets intentionally keep their existing full-frame mapping.
                translationX = previewZoomX * size.width * 0.5f + manualOffset.x * size.width
                translationY = previewZoomY * size.height * 0.5f + manualOffset.y * size.height
            }
        )
        val overlayBitmap by produceState<Bitmap?>(initialValue = null, key1 = overlayImageUri) {
            value = if (overlayImageUri == null) null else withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.contentResolver
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(overlayImageUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    var sampleSize = 1
                    val largestSide = maxOf(bounds.outWidth, bounds.outHeight)
                    while (largestSide > 1280 * sampleSize && sampleSize < 16) sampleSize *= 2
                    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    resolver.openInputStream(overlayImageUri)?.use { BitmapFactory.decodeStream(it, null, options) }
                }.getOrNull()
            }
        }
        overlayBitmap?.let { bitmap ->
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Visual overlay",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }

        // Timed still-image overlays are decoded off the UI thread and only
        // composited while the playhead is inside each clip's timeline range.
        val activeImageOverlays = overlayClips.filter {
            it.mediaType == OverlayMediaType.IMAGE &&
                positionMs >= it.positionMs && positionMs < it.endPositionMs
        }
        var timedOverlayBitmaps by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
        LaunchedEffect(activeImageOverlays.map { it.id to it.sourceUri }) {
            timedOverlayBitmaps = withContext(Dispatchers.IO) {
                activeImageOverlays.mapNotNull { clip ->
                    val bitmap = runCatching {
                        val uri = Uri.parse(clip.sourceUri)
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                        var sample = 1
                        val largest = maxOf(bounds.outWidth, bounds.outHeight)
                        while (largest > 1280 * sample && sample < 16) sample *= 2
                        val options = BitmapFactory.Options().apply { inSampleSize = sample }
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    }.getOrNull()
                    if (bitmap != null) clip.id to bitmap else null
                }.toMap()
            }
        }
        activeImageOverlays.forEach { clip ->
            timedOverlayBitmaps[clip.id]?.let { bitmap ->
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = clip.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        alpha = clip.opacity
                        scaleX = clip.scale
                        scaleY = clip.scale
                        translationX = clip.offsetX * size.width
                        translationY = clip.offsetY * size.height
                    }
                )
            }
        }

        // Keep the currently active clip visible while preparing the next one.
        // The old implementation selected the preloaded clip instead of the active
        // clip, hiding A up to 750 ms before B actually started.
        val videoOverlayPreloadWindowMs = 750L
        val activeVideoOverlay = overlayClips.lastOrNull {
            it.isVideo && positionMs >= it.positionMs && positionMs < it.endPositionMs
        }
        val nextVideoOverlay = overlayClips.lastOrNull {
            it.isVideo &&
                it.id != activeVideoOverlay?.id &&
                positionMs >= (it.positionMs - videoOverlayPreloadWindowMs).coerceAtLeast(0L) &&
                positionMs < it.positionMs
        }
        var readyVideoOverlayIds by remember { mutableStateOf<Set<String>>(emptySet()) }
        // Readiness is recorded during the hidden pre-roll too, so the outgoing
        // clip does not need to cover a decoder startup gap at the cut.
        // For an exact A-to-B cut, hold A's last frame until B has actually
        // rendered its first frame. This avoids exposing the main footage while
        // B's decoder/surface is starting.
        // Metadata durations and millisecond timeline positions can differ by a
        // few milliseconds after rounding. Strict equality can expose the main
        // footage for a frame even when the overlay blocks visually touch.
        val overlayCutToleranceMs = 120L
        val outgoingVideoOverlay = activeVideoOverlay?.let { current ->
            overlayClips.lastOrNull { previous ->
                previous.isVideo && previous.id != current.id &&
                    kotlin.math.abs(previous.endPositionMs - current.positionMs) <= overlayCutToleranceMs
            }
        }?.takeIf { activeVideoOverlay.id !in readyVideoOverlayIds }

        // Keep the final decoded frame of an overlay visible briefly after OUT.
        // The same keyed player remains composed across the active -> ending
        // transition, so the main preview cannot flash through while its frame
        // catches up at the handoff.
        val endingVideoOverlay = if (activeVideoOverlay == null) {
            overlayClips.lastOrNull { clip ->
                clip.isVideo &&
                    positionMs >= clip.endPositionMs &&
                    positionMs < clip.endPositionMs + overlayCutToleranceMs
            }
        } else null

        val videoPreviewLayers = buildList {
            outgoingVideoOverlay?.let { add(Triple(it, false, true)) }
            endingVideoOverlay?.let { add(Triple(it, false, true)) }
            activeVideoOverlay?.let { add(Triple(it, true, true)) }
            nextVideoOverlay?.let { add(Triple(it, false, false)) }
        }
        // A single keyed call site lets the preloaded B player become the active
        // player without being destroyed/recreated at the cut.
        videoPreviewLayers.forEach { (clip, clipIsActive, showSurface) ->
            androidx.compose.runtime.key(clip.id) {
                TimedVideoOverlayPreview(
                    clip = clip,
                    timelinePositionMs = if (clipIsActive) positionMs else clip.positionMs,
                    isMainPlaying = isPlaying,
                    isClipActive = clipIsActive,
                    showSurface = showSurface,
                    holdLastFrame = !clipIsActive && (clip.id == outgoingVideoOverlay?.id || clip.id == endingVideoOverlay?.id),
                    onFirstFrameRendered = {
                        readyVideoOverlayIds = readyVideoOverlayIds + clip.id
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        // Release decoded preview bitmaps when the active overlay set changes
        // or the preview leaves composition. This prevents old images accumulating
        // in memory while scrubbing between overlay clips on low-memory devices.
        DisposableEffect(timedOverlayBitmaps) {
            val bitmapsToRelease = timedOverlayBitmaps.values.toList()
            onDispose {
                bitmapsToRelease.forEach { bitmap ->
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
        }
        activeDipOverlay?.let { (color, alpha) ->
            Box(
                modifier = Modifier.fillMaxSize()
                    .background(color.copy(alpha = alpha))
            )
        }
        if (activeFlashAlpha > 0f) {
            Box(
                modifier = Modifier.fillMaxSize()
                    .background(Color.White.copy(alpha = activeFlashAlpha))
            )
        }
        activeLightBurn?.takeIf { it.second > 0f }?.let { (style, alpha) ->
            val colors = when (style) {
                "Film Burn 1" -> listOf(Color(0x00FFB347), Color(0xD9FF7A24), Color(0xBFFF3B20), Color(0x00A31F16))
                "Film Burn 2" -> listOf(Color(0x00FFF1B8), Color(0xE8FFD36A), Color(0xCFFF5A24), Color(0x009A1D22))
                "Light Leak 1" -> listOf(Color(0x00FFF2A8), Color(0xA8FFB347), Color(0x88FF6B35), Color(0x00FF3D2E))
                else -> listOf(Color(0x00B7E8FF), Color(0xA8F472B6), Color(0x887A8CFF), Color(0x003A6EA5))
            }
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.linearGradient(colors.map { it.copy(alpha = it.alpha * alpha) })
                )
            )
        }
        if (canvasGuideX != 0 || canvasGuideY != 0) {
            Canvas(Modifier.fillMaxSize()) {
                val guideColor = Color(0xFF35D7FF)
                val guideWidth = 1.5.dp.toPx()
                if (canvasGuideX == 1) {
                    drawLine(guideColor, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), guideWidth)
                } else if (canvasGuideX == 2) {
                    drawLine(guideColor, Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), size.height), guideWidth)
                } else if (canvasGuideX == 3) {
                    drawLine(guideColor, Offset(size.width - 1.dp.toPx(), 0f), Offset(size.width - 1.dp.toPx(), size.height), guideWidth)
                }
                if (canvasGuideY == 1) {
                    drawLine(guideColor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), guideWidth)
                } else if (canvasGuideY == 2) {
                    drawLine(guideColor, Offset(0f, 1.dp.toPx()), Offset(size.width, 1.dp.toPx()), guideWidth)
                } else if (canvasGuideY == 3) {
                    drawLine(guideColor, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), guideWidth)
                }
            }
        }
        CaptionPreviewOverlay(
            line = captionLines.getOrNull(activeLineIndex),
            positionMs = positionMs,
            style = captionStyle,
            modifier = Modifier.fillMaxSize(),
            onPositionChange = onCaptionPositionChange,
            onFontSizeChange = onCaptionFontSizeChange
        )
        if (editingStyle == "Cinematic") {
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().fillMaxHeight(0.075f).background(Color.Black))
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.075f).background(Color.Black))
        }
        // Preview-only white frame border with four small center marks.
        // Kept outside the transformed video so zoom/pan never moves it; not rendered.
        Canvas(Modifier.fillMaxSize()) {
            val guideColor = Color.White
            val stroke = 1.5.dp.toPx()
            val inset = stroke / 2f
            val markLength = 4.dp.toPx()
            drawLine(guideColor, Offset(inset, inset), Offset(size.width - inset, inset), stroke)
            drawLine(guideColor, Offset(inset, size.height - inset), Offset(size.width - inset, size.height - inset), stroke)
            drawLine(guideColor, Offset(inset, inset), Offset(inset, size.height - inset), stroke)
            drawLine(guideColor, Offset(size.width - inset, inset), Offset(size.width - inset, size.height - inset), stroke)
            val centerX = size.width / 2f
            val centerY = size.height / 2f
            // Each short mark touches the border and extends inward.
            drawLine(guideColor, Offset(centerX, inset), Offset(centerX, inset + markLength), stroke)
            drawLine(guideColor, Offset(centerX, size.height - inset), Offset(centerX, size.height - inset - markLength), stroke)
            drawLine(guideColor, Offset(inset, centerY), Offset(inset + markLength, centerY), stroke)
            drawLine(guideColor, Offset(size.width - inset, centerY), Offset(size.width - inset - markLength, centerY), stroke)
        }
          }
          }
      }
      }
      Row(
          modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically
      ) {
          PreviewIconControl(Icons.Outlined.Undo, "Undo", canUndo && !isExporting, onUndoClick)
          PreviewIconControl(Icons.Outlined.Redo, "Redo", canRedo && !isExporting, onRedoClick)
          PreviewIconControl(if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (isPlaying) "Pause" else "Play", !isExporting, onClick = {
              if (player.isPlaying || player.playWhenReady) {
                  player.pause()
                  isPlaying = false
              } else if (pauseForTrimMode) {
                  // Resume at the exact current playlist position while Trim Mode is active.
                  // ExoPlayer's playlist advances into subsequent footage automatically.
                  player.playWhenReady = true
                  player.play()
                  isPlaying = true
              } else {
                  val retainedClips = previewClips
                  val atEndOfAutoCut = !retainedClips.isNullOrEmpty() &&
                      player.currentPosition >= retainedClips.last().second
                  if (atEndOfAutoCut || player.playbackState == Player.STATE_ENDED) {
                      player.seekTo(0, retainedClips?.firstOrNull()?.first ?: 0L)
                  }
                  player.playWhenReady = true
                  player.play()
                  isPlaying = true
              }
          })
          PreviewIconControl(Icons.Outlined.ContentCut, "Split", !isExporting, onClick = {
              if (player.isPlaying || player.playWhenReady) {
                  player.pause()
                  isPlaying = false
              }
              onSplitClick(positionMs)
          })
          PreviewIconControl(Icons.Outlined.Delete, "Delete", canDeleteSelected && !isExporting, onDeleteSelectedClick)
      }
      toolsContent()
    }
}

@Composable
private fun PreviewIconControl(
    image: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier.size(38.dp)
            .clip(CircleShape)
            .background(if (enabled) Color(0xFF202838) else Color(0xFF151923))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = image,
            contentDescription = description,
            tint = if (enabled) Color.White else Color(0xFF626B78),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun TimelineEditor(
    clips: List<FootageClip>,
    selectedClipId: String?,
    canDeleteSelected: Boolean,
    playheadPositionMs: Long,
    isPlaying: Boolean,
    onTrimModeChange: (Boolean) -> Unit,
    onPlayheadSeek: (Long) -> Unit,
    onTimelineTap: (Long) -> Unit,
    captionWords: List<CaptionWord>,
    onCaptionWordTap: (CaptionWord) -> Unit,
    overlayClips: List<OverlayClip>,
    selectedOverlayClipId: String?,
    onOverlayClipSelect: (String) -> Unit,
    onOverlayClipMove: (String, Long) -> Unit,
    onRemoveOverlayClip: (String) -> Unit,
    overlayImageUri: Uri?,
    onAddOverlayImage: () -> Unit,
    onRemoveOverlayImage: () -> Unit,
    transitionConfigs: Map<String, ClipTransitionConfig>,
    pendingTransitionStyle: String?,
    onTransitionDropComplete: () -> Unit,
    onTransitionChange: (String, ClipTransitionConfig) -> Unit,
    enabled: Boolean,
    onAdd: () -> Unit,
    onSelect: (FootageClip) -> Unit,
    onReplace: (FootageClip) -> Unit,
    onTrimRange: (FootageClip, Long, Long) -> Unit,
    onMoveToOverlay: (FootageClip, Long) -> Unit,
    onMove: (FootageClip, Int) -> Unit,
    deleteRequestToken: Int,
    onDeleteRequestHandled: () -> Unit,
    onDelete: (FootageClip) -> Unit
) {
    val selectedIndex = clips.indexOfFirst { it.id == selectedClipId }
    val selectedClip = clips.getOrNull(selectedIndex)
    val totalDuration = clips.sumOf { it.durationMs }.coerceAtLeast(1L)
    val density = LocalDensity.current.density
    var timelineZoom by remember { mutableStateOf(9f) }
    val pxPerSecond = timelineZoom
    val timelineScroll = rememberScrollState()
    var trimModeClipId by remember { mutableStateOf<String?>(null) }
    // Preserve the selected footage's exact horizontal timeline position for the whole trim session.
    var trimModeClipStartPx by remember { mutableStateOf<Float?>(null) }
    // Only the newly excluded segment from the current handle gesture may appear red.
    var trimPreviewClipId by remember { mutableStateOf<String?>(null) }
    var trimPreviewStartMs by remember { mutableStateOf<Long?>(null) }
    var trimPreviewEndMs by remember { mutableStateOf<Long?>(null) }
    // A second quick tap on the same footage enters Trim Mode.
    var lastFootageTapClipId by remember { mutableStateOf<String?>(null) }
    var lastFootageTapUptimeMs by remember { mutableStateOf(0L) }
    // Freeze the playhead's timeline coordinate when trim mode starts.
    // Dragging IN/OUT changes clip duration, but must not move the indicator.
    var trimModePlayheadMs by remember { mutableStateOf<Long?>(null) }
    // Freeze the playhead's visual timeline coordinate while IN/OUT handles change the trim range.
    var trimModePlayheadFixedX by remember { mutableStateOf<Float?>(null) }
    // Freeze ruler mapping for the entire trim session; handle movement must not remap time.
    var trimModeRulerStartMs by remember { mutableStateOf<Long?>(null) }
    var trimModeRulerClipDurationMs by remember { mutableStateOf<Long?>(null) }
    var trimModeRulerTotalDurationMs by remember { mutableStateOf<Long?>(null) }
    var pendingDeleteClip by remember { mutableStateOf<FootageClip?>(null) }
    val appContext = LocalContext.current
    var dontShowDeleteConfirmation by remember {
        mutableStateOf(
            appContext.getSharedPreferences("gitz_editor_preferences", android.content.Context.MODE_PRIVATE)
                .getBoolean("skip_delete_confirmation", false)
        )
    }
    var rememberDeleteChoice by remember { mutableStateOf(false) }
    LaunchedEffect(deleteRequestToken) {
        if (deleteRequestToken > 0) {
            val clip = clips.getOrNull(selectedIndex)
            if (clip != null) {
                if (dontShowDeleteConfirmation) onDelete(clip)
                else {
                    rememberDeleteChoice = false
                    pendingDeleteClip = clip
                }
            }
            onDeleteRequestHandled()
        }
    }
    // The ruler always represents the edited timeline duration. Opening trim mode
    // must not stretch the playback clock to the full source duration.
    val displayedTimelineDuration = trimModeRulerTotalDurationMs ?: totalDuration
    var clipZoomScales by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var footageDropIndicatorX by remember { mutableStateOf<Float?>(null) }
    var footageDropIndicatorWidth by remember { mutableStateOf(0f) }
    fun zoomScale(clipId: String): Float = clipZoomScales[clipId] ?: 1f
    fun shownDurationMs(clip: FootageClip): Long =
        if (clip.id == trimModeClipId) clip.sourceDurationMs else clip.durationMs
    fun clipWidthPx(clip: FootageClip): Float =
        (shownDurationMs(clip) / 1000f * pxPerSecond * zoomScale(clip.id))
            .coerceAtLeast(((if (clip.id == trimModeClipId) 30f else 20f) * zoomScale(clip.id)).coerceAtLeast(8f))
    fun timelineWidthPx(): Float = clips.sumOf { clipWidthPx(it).toDouble() }.toFloat() + 38f
    fun clipStartPx(index: Int): Float = clips.take(index).sumOf { clipWidthPx(it).toDouble() }.toFloat()
    fun timelineTimeToPx(timeMs: Long): Float {
        var remaining = timeMs.coerceAtLeast(0L)
        var x = 0f
        clips.forEach { clip ->
            val frozenTrimClip = clip.id == trimModeClipId && trimModeRulerStartMs != null
            val duration = (if (frozenTrimClip) trimModeRulerClipDurationMs else clip.durationMs)?.coerceAtLeast(1L) ?: clip.durationMs.coerceAtLeast(1L)
            val width = clipWidthPx(clip)
            if (remaining <= duration) {
                // Map ticks with the IN/duration captured at Trim Mode entry, not live handle values.
                val sourceTime = if (frozenTrimClip) trimModeRulerStartMs!! + remaining else remaining
                val sourceDuration = if (frozenTrimClip) clip.sourceDurationMs.coerceAtLeast(1L) else duration
                return x + (sourceTime.toFloat() / sourceDuration).coerceIn(0f, 1f) * width
            }
            x += width
            remaining -= duration
        }
        return x
    }
    // Only follow the preview clock while playback is actively running.
    // Selecting footage to enter Trim Mode can rebuild the preview player and emit
    // a temporary position; while paused, that must never overwrite the playhead
    // position captured at Trim Mode entry or a manual ruler seek.
    LaunchedEffect(playheadPositionMs, isPlaying, trimModeClipId) {
        if (trimModeClipId != null && isPlaying) {
            trimModePlayheadMs = playheadPositionMs
            trimModePlayheadFixedX = timelineTimeToPx(playheadPositionMs)
        }
    }

    // In Trim Mode, ruler input is the sole manual playhead control.
    // Update the displayed time and X together before requesting a paused preview frame.
    fun seekTrimPlayhead(targetMs: Long) {
        val boundedTarget = targetMs.coerceIn(0L, displayedTimelineDuration)
        trimModePlayheadMs = boundedTarget
        trimModePlayheadFixedX = timelineTimeToPx(boundedTarget)
        onPlayheadSeek(boundedTarget)
    }

    fun timelinePxToTime(px: Float): Long {
        var remainingPx = px.coerceAtLeast(0f)
        var elapsedMs = 0L
        clips.forEach { clip ->
            val frozenTrimClip = clip.id == trimModeClipId && trimModeRulerStartMs != null
            val duration = (if (frozenTrimClip) trimModeRulerClipDurationMs else clip.durationMs)?.coerceAtLeast(1L) ?: clip.durationMs.coerceAtLeast(1L)
            val width = clipWidthPx(clip).coerceAtLeast(1f)
            if (remainingPx <= width) {
                val fraction = (remainingPx / width).coerceIn(0f, 1f)
                val localMs = if (frozenTrimClip) {
                    (fraction * clip.sourceDurationMs - trimModeRulerStartMs!!).toLong().coerceIn(0L, duration)
                } else {
                    (fraction * duration).toLong().coerceIn(0L, duration)
                }
                return (elapsedMs + localMs).coerceAtMost(displayedTimelineDuration)
            }
            remainingPx -= width
            elapsedMs += duration
        }
        return elapsedMs.coerceAtMost(displayedTimelineDuration)
    }
    fun scaleAtTimelineTime(timeMs: Long): Float {
        var remaining = timeMs.coerceAtLeast(0L)
        clips.forEach { clip ->
            val duration = shownDurationMs(clip)
            if (remaining <= duration) return zoomScale(clip.id)
            remaining -= duration
        }
        return 1f
    }
    Column(Modifier.fillMaxWidth().offset(y = (-4).dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (clips.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(9.dp)).background(Panel).border(1.dp, Color(0xFF303849), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
                TextAction("+ Add Footage", enabled = enabled, onClick = onAdd)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                // Labels mirror the six visible timeline tracks below.
                Column(Modifier.width(50.dp), verticalArrangement = Arrangement.spacedBy(TIMELINE_LANE_GAP_DP.dp)) {
                    Box(Modifier.height(TIMELINE_RULER_HEIGHT_DP.dp))
                    Box(Modifier.height(TIMELINE_PLACEHOLDER_LANE_HEIGHT_DP.dp), contentAlignment = Alignment.CenterStart) {
                        AppText("TEXT", color = Color(0xFFD6DCE8), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.height(TIMELINE_CAPTION_LANE_HEIGHT_DP.dp), contentAlignment = Alignment.CenterStart) {
                        AppText("CAPTION", color = Color(0xFFD4BFFF), fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.height(TIMELINE_OVERLAY_LANE_HEIGHT_DP.dp), contentAlignment = Alignment.CenterStart) {
                        AppText("OVERLAY", color = Color(0xFF8FD7FF), fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.height(TIMELINE_FOOTAGE_LANE_HEIGHT_DP.dp), contentAlignment = Alignment.CenterStart) {
                        AppText("MAIN MEDIA", color = Color(0xFFB8C7DD), fontSize = 7.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Box(Modifier.height(TIMELINE_PLACEHOLDER_LANE_HEIGHT_DP.dp), contentAlignment = Alignment.CenterStart) {
                        AppText("AUDIO", color = Color(0xFF9DD7B3), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(Modifier.height(TIMELINE_PLACEHOLDER_LANE_HEIGHT_DP.dp), contentAlignment = Alignment.CenterStart) {
                        AppText("MUSIC", color = Color(0xFFE6C58C), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Column(
                    Modifier.weight(1f)
                        .pointerInput(clips, playheadPositionMs) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                var previousSpan = 0f
                                var pinchTargetClipId: String? = null
                                do {
                                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.size >= 2) {
                                        val first = pressed[0].position
                                        val second = pressed[1].position
                                        val dx = first.x - second.x
                                        val dy = first.y - second.y
                                        val span = sqrt(dx * dx + dy * dy)
                                        if (previousSpan == 0f) {
                                            // The red playhead alone selects the zoom target.
                                            var elapsed = 0L
                                            val playheadMs = playheadPositionMs.coerceIn(0L, totalDuration)
                                            pinchTargetClipId = clips.firstOrNull { clip ->
                                                val inside = playheadMs >= elapsed &&
                                                    (playheadMs < elapsed + clip.durationMs ||
                                                        (clip === clips.lastOrNull() && playheadMs == elapsed + clip.durationMs))
                                                if (!inside) elapsed += clip.durationMs
                                                inside
                                            }?.id
                                        }
                                        val targetId = pinchTargetClipId
                                        if (targetId != null && previousSpan > 0f && span > 0f) {
                                            val factor = span / previousSpan
                                            if (kotlin.math.abs(factor - 1f) > 0.002f) {
                                                val targetIndex = clips.indexOfFirst { it.id == targetId }
                                                if (targetIndex >= 0) {
                                                    val targetClip = clips[targetIndex]
                                                    val playheadMs = playheadPositionMs.coerceIn(0L, totalDuration)
                                                    val targetStartMs = clips.take(targetIndex).sumOf { it.durationMs }
                                                    val oldScale = zoomScale(targetId)
                                                    val newScale = (oldScale * factor).coerceIn(0.35f, 4f)
                                                    if (newScale != oldScale) {
                                                        val localFraction = (playheadMs - targetStartMs).toFloat() /
                                                            targetClip.durationMs.coerceAtLeast(1L)
                                                        val oldPlayheadX = clipStartPx(targetIndex) +
                                                            localFraction * clipWidthPx(targetClip)
                                                        clipZoomScales = clipZoomScales + (targetId to newScale)
                                                        val newPlayheadX = clipStartPx(targetIndex) +
                                                            localFraction * clipWidthPx(targetClip)
                                                        timelineScroll.dispatchRawDelta((newPlayheadX - oldPlayheadX) * density)
                                                    }
                                                    event.changes.forEach { it.consume() }
                                                }
                                            }
                                        }
                                        previousSpan = span
                                    } else {
                                        previousSpan = 0f
                                        pinchTargetClipId = null
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                        .horizontalScroll(timelineScroll),
                    verticalArrangement = Arrangement.spacedBy(TIMELINE_LANE_GAP_DP.dp)
                ) {
                    // Ruler: time labels on top, second ticks below, with a red synced playhead marker.
                    val rulerWidth = timelineWidthPx().coerceAtLeast(42f).dp
                    val rulerPlayheadMs = (trimModePlayheadMs ?: playheadPositionMs).coerceIn(0L, displayedTimelineDuration)
                    val rulerPlayheadX = (trimModePlayheadFixedX ?: timelineTimeToPx(rulerPlayheadMs)).dp
                    Box(
                        Modifier.width(rulerWidth).height(TIMELINE_RULER_HEIGHT_DP.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFF17191E))
                             .pointerInput(displayedTimelineDuration, pxPerSecond, enabled, clips, clipZoomScales, trimModeClipId) {
                                detectTapGestures { tap ->
                                    if (enabled) {
                                        val target = timelinePxToTime(tap.x / density + timelineScroll.value / density).coerceIn(0L, displayedTimelineDuration)
                                        if (trimModeClipId != null) {
                                            // A ruler tap moves the playhead to that exact timeline position
                                            // and displays one paused frame. It never starts playback.
                                            seekTrimPlayhead(target)
                                        } else {
                                            onTimelineTap(target)
                                        }
                                    }
                                }
                            }
                            .pointerInput(enabled) {
                                if (enabled) {
                                    detectHorizontalDragGestures { change, dragAmount ->
                                        // Horizontal swipes scroll the shared timeline.
                                        // Taps remain handled by the ruler's separate tap detector.
                                        change.consume()
                                        timelineScroll.dispatchRawDelta(-dragAmount)
                                    }
                                }
                            }
                    ) {
                        val labelStep = 5
                        val labelCount = (displayedTimelineDuration / 1000L / labelStep).toInt() + 1
                        for (tick in 0..labelCount) {
                            val second = tick * labelStep
                            val x = timelineTimeToPx(second * 1000L).dp
                            if (x <= rulerWidth) {
                                AppText(
                                    text = "%02d:%02d".format(second / 60, second % 60),
                                    modifier = Modifier.offset(x = x + 3.dp, y = 0.dp),
                                    color = Color(0xFFD0D5DE),
                                    fontSize = 8.sp,
                                    maxLines = 1
                                )
                            }
                        }
                        Canvas(Modifier.fillMaxSize()) {
                            val seconds = (displayedTimelineDuration / 1000f).toInt() + 1
                            for (second in 0..seconds) {
                                val x = timelineTimeToPx(second * 1000L) * density
                                if (x > size.width) break
                                val major = second % 5 == 0
                                drawLine(
                                    color = if (major) Color(0xFFB8C7DD) else Color(0xFF657184),
                                    start = androidx.compose.ui.geometry.Offset(x, if (major) 9.dp.toPx() else 12.dp.toPx()),
                                    end = androidx.compose.ui.geometry.Offset(x, size.height),
                                    strokeWidth = if (major) 1.3.dp.toPx() else 0.8.dp.toPx()
                                )
                            }
                            val playX = (trimModePlayheadFixedX ?: timelineTimeToPx(rulerPlayheadMs)) * density
                            drawLine(
                                color = Color(0xFFFF5252),
                                start = androidx.compose.ui.geometry.Offset(playX, 7.dp.toPx()),
                                end = androidx.compose.ui.geometry.Offset(playX, size.height),
                                strokeWidth = 2.dp.toPx()
                            )
                            val marker = androidx.compose.ui.graphics.Path().apply {
                                moveTo(playX, 7.dp.toPx())
                                lineTo(playX - 4.dp.toPx(), 2.dp.toPx())
                                lineTo(playX + 4.dp.toPx(), 2.dp.toPx())
                                close()
                            }
                            drawPath(marker, Color(0xFFFF5252))
                        }
                    }
                    // Empty TEXT track: visual placeholder only, with no editing behavior.
                    Box(
                        Modifier.width(timelineWidthPx().coerceAtLeast(42f).dp)
                            .height(TIMELINE_PLACEHOLDER_LANE_HEIGHT_DP.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF151B24))
                            .border(1.dp, Color(0xFF303849), RoundedCornerShape(4.dp))
                    )
                    // Caption visuals keep their original size; a wider transparent hit target makes
                    // short word blocks selectable even when the timeline is fully zoomed out.
                    val captionTrackWidth = timelineWidthPx().coerceAtLeast(42f).dp
                    val captionPlayheadMs = (trimModePlayheadMs ?: playheadPositionMs).coerceIn(0L, displayedTimelineDuration)
                    Box(Modifier.width(captionTrackWidth).height(TIMELINE_CAPTION_LANE_HEIGHT_DP.dp)) {
                        captionWords.forEach { word ->
                            val isActiveWord = captionPlayheadMs >= word.startMs && captionPlayheadMs < word.endMs
                            val wordX = timelineTimeToPx(word.startMs).dp
                            val wordWidth = (timelineTimeToPx(word.endMs) - timelineTimeToPx(word.startMs)).coerceAtLeast(16f).dp
                            val touchWidth = maxOf(wordWidth, 36.dp)
                            val touchX = (wordX - (touchWidth - wordWidth) / 2f).coerceAtLeast(0.dp)
                            Box(
                                Modifier.offset(x = touchX).width(touchWidth).height(TIMELINE_CAPTION_LANE_HEIGHT_DP.dp)
                                    .clickable(enabled = enabled) { onCaptionWordTap(word) },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier.width(wordWidth).height(21.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(if (isActiveWord) Color(0xFFE53935) else Color(0xFF7153B5))
                                        .border(1.dp, if (isActiveWord) Color(0xFFFF8A80) else Color(0xFF9B83DC), RoundedCornerShape(3.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AppText(word.text, color = Color.White, fontSize = 7.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                    // Overlay uses a stable horizontal time scale independent of Main Video's
                    // changing clip list. This keeps the moved clip's full trimmed duration visible.
                    val overlayLaneWidthPx = maxOf(
                        timelineWidthPx().coerceAtLeast(42f),
                        (overlayClips.maxOfOrNull { it.endPositionMs }?.toFloat()?.div(1000f)
                            ?.times(pxPerSecond) ?: 0f) + 38f
                    )
                    Box(
                        Modifier.width(overlayLaneWidthPx.dp).height(TIMELINE_OVERLAY_LANE_HEIGHT_DP.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF111B25))
                            .border(1.dp, Color(0xFF30485A), RoundedCornerShape(4.dp))
                    ) {
                        overlayClips.forEach { overlay ->
                            val clipX = (overlay.positionMs / 1000f * pxPerSecond).dp
                            val clipWidth = (overlay.durationMs / 1000f * pxPerSecond).coerceAtLeast(18f).dp
                            val chosen = overlay.id == selectedOverlayClipId
                            Row(
                                Modifier.offset(x = clipX).width(clipWidth).fillMaxHeight()
                                    .padding(end = 1.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (chosen) Color(0xFF236A83) else if (overlay.isVideo) Color(0xFF245B55) else Color(0xFF24506A))
                                    .border(if (chosen) 1.dp else 0.dp, if (chosen) Color.White else Color.Transparent, RoundedCornerShape(3.dp))
                                    .pointerInput(overlay.id, enabled, pxPerSecond) {
                                        var accumulatedDragPx = 0f
                                        detectDragGestures(
                                            onDragStart = { accumulatedDragPx = 0f },
                                            onDrag = { change, dragAmount ->
                                                if (enabled) {
                                                    change.consume()
                                                    accumulatedDragPx += dragAmount.x
                                                    val deltaMs = (accumulatedDragPx / density / pxPerSecond.coerceAtLeast(0.1f) * 1000f).toLong()
                                                    onOverlayClipMove(overlay.id, (overlay.positionMs + deltaMs).coerceAtLeast(0L))
                                                }
                                            }
                                        )
                                    }
                                    .clickable(enabled = enabled, onClick = { onOverlayClipSelect(overlay.id) })
                                    .padding(horizontal = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppText(
                                    (if (overlay.isVideo) "▶ " else "▧ ") + overlay.label,
                                    color = Color.White,
                                    fontSize = 7.sp,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }
                        if (overlayClips.isEmpty()) {
                            AppText("No overlay clips yet", Modifier.align(Alignment.CenterStart).padding(horizontal = 7.dp),
                                color = Color(0xFF8FAFC3), fontSize = 8.sp)
                        }
                    }
                    // The main editing timeline remains unchanged below the visual-only overlay lane.
                    Box(
                        Modifier.width(timelineWidthPx().coerceAtLeast(42f).dp).height(TIMELINE_FOOTAGE_LANE_HEIGHT_DP.dp)
                    ) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                        clips.forEachIndexed { index, clip ->
                            val isTrimming = clip.id == trimModeClipId
                            val sourceWidth = (clip.sourceDurationMs / 1000f * pxPerSecond * zoomScale(clip.id)).coerceAtLeast((30f * zoomScale(clip.id)).coerceAtLeast(8f)).dp
                            val leftTrimWidth = if (isTrimming) sourceWidth * (clip.trimStartMs.toFloat() / clip.sourceDurationMs.coerceAtLeast(1L)) else 0.dp
                            val activeWidth = if (isTrimming) sourceWidth * (clip.durationMs.toFloat() / clip.sourceDurationMs.coerceAtLeast(1L)) else clipWidthPx(clip).coerceAtLeast(20f).dp
                            val clipColor = footageColor(clip.colorIndex)
                            // Keep the original footage block fixed at full source width.
                            // Unused ranges are not drawn as separate black, red, or transparent regions.
                            val displayWidth = if (isTrimming) sourceWidth else activeWidth
                            val frozenPositionOffset = if (isTrimming && trimModeClipStartPx != null) {
                                (trimModeClipStartPx!! - clipStartPx(index)).dp
                            } else 0.dp
                            Box(Modifier.offset(x = frozenPositionOffset).width(displayWidth).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                                // Keep the full source footprint fixed, but paint only the retained
                                // IN..OUT portion. Excluded source ranges use the normal timeline
                                // surface color, so no trimmed footage block/region is visible.
                                .background(if (isTrimming) Color(0xFF101216) else clipColor.copy(alpha = if (clip.id == selectedClipId) 1f else 0.95f))
                                .border(
                                    if (clip.id == selectedClipId && !isTrimming) 2.dp else 0.dp,
                                    if (clip.id == selectedClipId && !isTrimming) Color.White else Color.Transparent,
                                    RoundedCornerShape(4.dp)
                                )
                            ) {
                                if (isTrimming) {
                                    // The outer timeline footprint and following clip positions stay fixed.
                                    // Only the retained segment is painted; excluded IN/OUT ranges are
                                    // indistinguishable from the ordinary timeline background.
                                    Box(
                                        Modifier.align(Alignment.CenterStart)
                                            .offset(x = leftTrimWidth)
                                            .width(activeWidth)
                                            .fillMaxHeight()
                                            .background(clipColor.copy(alpha = if (clip.id == selectedClipId) 1f else 0.95f))
                                    )
                                    Column(
                                        Modifier.align(Alignment.CenterStart).offset(x = leftTrimWidth)
                                            .width(activeWidth).fillMaxHeight()
                                            .padding(horizontal = 5.dp, vertical = 4.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        AppText("${index + 1} · ${clip.label}", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        AppText("${clip.durationMs / 1000L}s", color = Color(0xFFC6D2E2), fontSize = 8.sp)
                                    }
                                    // Trim boundaries mark the exact retained IN and OUT edges.
                                    Box(Modifier.align(Alignment.CenterStart).offset(x = leftTrimWidth - 1.dp).width(2.dp).fillMaxHeight().background(Color(0xFFFFD166)))
                                    Box(Modifier.align(Alignment.CenterStart).offset(x = leftTrimWidth + activeWidth - 1.dp).width(2.dp).fillMaxHeight().background(Color(0xFFFFD166)))
                                    AppText("IN", Modifier.align(Alignment.TopStart).offset(x = leftTrimWidth + 2.dp, y = 2.dp), color = Color(0xFFFFE3A1), fontSize = 7.sp, fontWeight = FontWeight.Bold)
                                    AppText("OUT", Modifier.align(Alignment.TopStart).offset(x = leftTrimWidth + activeWidth - 22.dp, y = 2.dp), color = Color(0xFFFFE3A1), fontSize = 7.sp, fontWeight = FontWeight.Bold)
                                    Box(
                                        Modifier.align(Alignment.CenterStart).offset(x = leftTrimWidth - 6.dp)
                                            .width(12.dp).fillMaxHeight()
                                            .background(Color(0xFFFFD166), RoundedCornerShape(3.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(Modifier.width(2.dp).height(20.dp).background(Color(0xFF382B18), RoundedCornerShape(2.dp)))
                                    }
                                    Box(
                                        Modifier.align(Alignment.CenterStart).offset(x = leftTrimWidth + activeWidth - 6.dp)
                                            .width(12.dp).fillMaxHeight()
                                            .background(Color(0xFFFFD166), RoundedCornerShape(3.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(Modifier.width(2.dp).height(20.dp).background(Color(0xFF382B18), RoundedCornerShape(2.dp)))
                                    }
                                } else {
                                    Column(Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 4.dp), verticalArrangement = Arrangement.SpaceBetween) {
                                        AppText("${index + 1} · ${clip.label}", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        AppText("${clip.durationMs / 1000L}s", color = Color(0xFFC6D2E2), fontSize = 8.sp)
                                    }
                                }
                            }
                        }
                    }
                    // Translucent insertion ghost: shows the exact slot where the dragged footage will land.
                    footageDropIndicatorX?.let { indicatorX ->
                        Box(
                            Modifier.offset(x = (indicatorX / density).dp)
                                .width((footageDropIndicatorWidth / density).coerceAtLeast(20f).dp)
                                .height(40.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0x6657D9FF))
                                .border(2.dp, Color(0xFF70E5FF), RoundedCornerShape(4.dp))
                                .zIndex(2f)
                        )
                    }
                    // Read the latest configs/callback without restarting the parent gesture detector mid-drag.
                    val latestTransitionConfigs by rememberUpdatedState(transitionConfigs)
                    val latestTransitionChange by rememberUpdatedState(onTransitionChange)
                    val latestTimelineClips by rememberUpdatedState(clips)
                    val latestTrimRangeChange by rememberUpdatedState(onTrimRange)
                    val latestMoveToOverlay by rememberUpdatedState(onMoveToOverlay)
                    // Gesture coordinates live on this fixed, full-row overlay, never on the
                    // transition block whose left edge and width change while it is resized.
                    Box(
                        Modifier.fillMaxSize().pointerInput(enabled, pxPerSecond, trimModeClipId, pendingTransitionStyle, clipZoomScales) {
                            if (enabled) {
                                awaitEachGesture {
                                    val gestureClips = latestTimelineClips
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    // Clear any stale excluded-range overlay at the start of every new touch.
                                    // It may only be re-enabled after this gesture crosses trim-handle drag slop.
                                    trimPreviewClipId = null
                                    trimPreviewStartMs = null
                                    trimPreviewEndMs = null
                                    val startX = down.position.x
                                    val startY = down.position.y
                                    val hitSlop = 32.dp.toPx()
                                    var chosenIndex = -1
                                    var chosenMode = 0
                                    var chosenDistance = Float.MAX_VALUE
                                    var initialLeft = 0
                                    var initialRight = 0
                                    var trimHandleClipIndex = -1
                                    var trimHandleMode = 0 // 1 = IN, 2 = OUT
                                    var initialTrimStartMs = 0L
                                    var initialTrimEndMs = 0L
                                    var trimHandleDistance = Float.MAX_VALUE
                                    var clipStartPxForTrim = 0f
                                    gestureClips.forEach { item ->
                                        if (item.id == trimModeClipId) {
                                            val inX = clipStartPxForTrim + (item.trimStartMs.toFloat() / item.sourceDurationMs.coerceAtLeast(1L)) * clipWidthPx(item) * density
                                            val outX = clipStartPxForTrim + (item.trimEndMs.toFloat() / item.sourceDurationMs.coerceAtLeast(1L)) * clipWidthPx(item) * density
                                            val inDistance = kotlin.math.abs(startX - inX)
                                            val outDistance = kotlin.math.abs(startX - outX)
                                            if (inDistance <= hitSlop && inDistance < trimHandleDistance) {
                                                trimHandleDistance = inDistance
                                                trimHandleClipIndex = gestureClips.indexOf(item)
                                                trimHandleMode = 1
                                                initialTrimStartMs = item.trimStartMs
                                                initialTrimEndMs = item.trimEndMs
                                            }
                                            if (outDistance <= hitSlop && outDistance < trimHandleDistance) {
                                                trimHandleDistance = outDistance
                                                trimHandleClipIndex = gestureClips.indexOf(item)
                                                trimHandleMode = 2
                                                initialTrimStartMs = item.trimStartMs
                                                initialTrimEndMs = item.trimEndMs
                                            }
                                        }
                                        val itemWidth = clipWidthPx(item) * density
                                        clipStartPxForTrim += itemWidth
                                    }
                                    if (trimHandleClipIndex >= 0) chosenIndex = -1
                                    for (i in 0 until gestureClips.lastIndex) {
                                        val leftClip = gestureClips[i]
                                        val rightClip = gestureClips[i + 1]
                                        val seamDp = gestureClips.take(i + 1).fold(0f) { total, item ->
                                            total + clipWidthPx(item)
                                        }
                                        val seamPx = seamDp * density
                                        val boundary = "${leftClip.id}|${rightClip.id}"
                                        val config = latestTransitionConfigs[boundary] ?: ClipTransitionConfig()
                                        val l = config.startOffsetMs.coerceIn(-3000, 0)
                                        val r = (config.startOffsetMs + config.durationMs).coerceIn(0, 3000)
                                        val lx = seamPx + l / 1000f * (clipWidthPx(leftClip) / (shownDurationMs(leftClip).coerceAtLeast(1L) / 1000f)) * density
                                        val rx = seamPx + r / 1000f * (clipWidthPx(rightClip) / (shownDurationMs(rightClip).coerceAtLeast(1L) / 1000f)) * density
                                        val dl = kotlin.math.abs(startX - lx)
                                        val dr = kotlin.math.abs(startX - rx)
                                        if (dl < chosenDistance && dl <= hitSlop) {
                                            chosenDistance = dl; chosenIndex = i; chosenMode = 1
                                            initialLeft = l; initialRight = r
                                        }
                                        if (dr < chosenDistance && dr <= hitSlop) {
                                            chosenDistance = dr; chosenIndex = i; chosenMode = 2
                                            initialLeft = l; initialRight = r
                                        }
                                    }
                                    var dragging = false
                                    var trimHandleDragging = false
                                    var lastLeft = initialLeft
                                    var lastRight = initialRight
                                    val pointerId = down.id
                                    val touchSlop = viewConfiguration.touchSlop
                                    // The transition hit-area is drawn above the footage row. Handle
                                    // footage long-press here as well, without moving the existing
                                    // transition gesture detector or changing the timeline layout.
                                    var clipIndexAtDown = -1
                                    var clipStartAtDownMs = 0L
                                    var clipCursorPx = 0f
                                    var clipStartMs = 0L
                                    var clipStartAtDownPx = 0f
                                    var tapOnTrimmedFootage = false
                                    gestureClips.forEachIndexed { i, item ->
                                        // Trim mode renders the selected source at its full source width.
                                        // Use that same width for hit testing so a tap on the visible
                                        // footage is recognized even outside the retained IN/OUT range.
                                        val widthPx = if (item.id == trimModeClipId) {
                                            (item.sourceDurationMs / 1000f * pxPerSecond * zoomScale(item.id))
                                                .coerceAtLeast((30f * zoomScale(item.id)).coerceAtLeast(8f)) * density
                                        } else clipWidthPx(item) * density
                                        if (clipIndexAtDown == -1 && startX >= clipCursorPx && startX <= clipCursorPx + widthPx) {
                                            clipIndexAtDown = i
                                            clipStartAtDownMs = clipStartMs
                                            clipStartAtDownPx = clipCursorPx
                                            tapOnTrimmedFootage = item.id == trimModeClipId
                                        }
                                        clipCursorPx += widthPx
                                        clipStartMs += item.durationMs
                                    }
                                    val tapUptimeMs = down.uptimeMillis
                                    var footageDragStarted = false
                                    var footageMoveToOverlayStarted = false
                                    var footageDragDropX = startX
                                    var footageDragDropY = startY
                                    // Cache the remaining clip widths and their prefix positions once per
                                    // gesture. This avoids rebuilding lists and summing widths on every
                                    // pointer event while the transparent insertion placeholder moves.
                                    val movingFootage = gestureClips.getOrNull(clipIndexAtDown)
                                    val movingFootageWidthPx = movingFootage?.let { clipWidthPx(it) * density } ?: 0f
                                    val remainingFootageWidthsPx = FloatArray((gestureClips.size - 1).coerceAtLeast(0))
                                    var remainingWidthIndex = 0
                                    gestureClips.forEachIndexed { index, item ->
                                        if (index != clipIndexAtDown) {
                                            remainingFootageWidthsPx[remainingWidthIndex++] = clipWidthPx(item) * density
                                        }
                                    }
                                    val remainingFootagePrefixPx = FloatArray(remainingFootageWidthsPx.size + 1)
                                    for (i in remainingFootageWidthsPx.indices) {
                                        remainingFootagePrefixPx[i + 1] = remainingFootagePrefixPx[i] + remainingFootageWidthsPx[i]
                                    }
                                    var lastPlaceholderSlot = -1
                                    val footageDragStartTimeoutMs = minOf(viewConfiguration.longPressTimeoutMillis, 400L)
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                        val dx = change.position.x - startX
                                        val dy = change.position.y - startY
                                        footageDragDropX = change.position.x
                                        footageDragDropY = change.position.y
                                        // Footage can be moved vertically from Main Video into the
                                        // immediately-above Overlay lane after a long press.
                                        if (!footageDragStarted && !footageMoveToOverlayStarted &&
                                            trimModeClipId == null && clipIndexAtDown >= 0 &&
                                            gestureClips.size > 1 &&
                                            gestureClips[clipIndexAtDown].mediaType == FootageMediaType.VIDEO &&
                                            chosenIndex < 0 && trimHandleClipIndex < 0 && change.pressed &&
                                            change.uptimeMillis - tapUptimeMs >= footageDragStartTimeoutMs &&
                                            dy < -touchSlop && kotlin.math.abs(dy) > kotlin.math.abs(dx)) {
                                            footageMoveToOverlayStarted = true
                                            dragging = true
                                            change.consume()
                                        }
                                        if (footageMoveToOverlayStarted) change.consume()
                                        // Footage reorder is a separate long-press-and-drag gesture.
                                        // It is disabled in Trim Mode so all existing trim gestures stay intact.
                                        if (!footageDragStarted && !footageMoveToOverlayStarted && trimModeClipId == null &&
                                            clipIndexAtDown >= 0 && chosenIndex < 0 && trimHandleClipIndex < 0 &&
                                            change.pressed &&
                                            change.uptimeMillis - tapUptimeMs >= footageDragStartTimeoutMs &&
                                            kotlin.math.abs(dx) > touchSlop &&
                                            kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                                            footageDragStarted = true
                                            dragging = true
                                            footageDropIndicatorWidth = movingFootageWidthPx
                                            change.consume()
                                        }
                                        if (footageDragStarted) {
                                            // Binary-search the insertion slot using cached clip centers.
                                            // Only publish state when the slot changes, reducing recompositions.
                                            var low = 0
                                            var high = remainingFootageWidthsPx.size
                                            while (low < high) {
                                                val mid = (low + high) ushr 1
                                                val centerX = remainingFootagePrefixPx[mid] + remainingFootageWidthsPx[mid] / 2f
                                                if (change.position.x >= centerX) low = mid + 1 else high = mid
                                            }
                                            val boundedSlot = low
                                            if (boundedSlot != lastPlaceholderSlot) {
                                                footageDropIndicatorX = remainingFootagePrefixPx[boundedSlot]
                                                lastPlaceholderSlot = boundedSlot
                                            }
                                            change.consume()
                                        }
                                        if (!dragging && (chosenIndex >= 0 || trimHandleClipIndex >= 0) &&
                                            kotlin.math.abs(dx) > touchSlop &&
                                            kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                                            dragging = true
                                            trimHandleDragging = trimHandleClipIndex >= 0
                                        }
                                        if (dragging && trimHandleDragging && trimHandleClipIndex >= 0) {
                                            val trimClip = gestureClips[trimHandleClipIndex]
                                            val deltaMs = (dx / density / clipWidthPx(trimClip) * trimClip.sourceDurationMs).toLong()
                                            if (trimHandleMode == 1) {
                                                val newStart = (initialTrimStartMs + deltaMs).coerceIn(0L, initialTrimEndMs - 500L)
                                                if (newStart != initialTrimStartMs) {
                                                    if (newStart > initialTrimStartMs) {
                                                        trimPreviewClipId = trimClip.id
                                                        trimPreviewStartMs = initialTrimStartMs
                                                        trimPreviewEndMs = newStart
                                                    } else {
                                                        trimPreviewClipId = null
                                                        trimPreviewStartMs = null
                                                        trimPreviewEndMs = null
                                                    }
                                                    latestTrimRangeChange(trimClip, newStart, initialTrimEndMs)
                                                }
                                            } else {
                                                val newEnd = (initialTrimEndMs + deltaMs).coerceIn(initialTrimStartMs + 500L, trimClip.sourceDurationMs)
                                                if (newEnd != initialTrimEndMs) {
                                                    if (newEnd < initialTrimEndMs) {
                                                        trimPreviewClipId = trimClip.id
                                                        trimPreviewStartMs = newEnd
                                                        trimPreviewEndMs = initialTrimEndMs
                                                    } else {
                                                        trimPreviewClipId = null
                                                        trimPreviewStartMs = null
                                                        trimPreviewEndMs = null
                                                    }
                                                    latestTrimRangeChange(trimClip, initialTrimStartMs, newEnd)
                                                }
                                            }
                                            change.consume()
                                        }
                                        if (dragging && chosenIndex >= 0 && !trimHandleDragging) {
                                            val leftClip = gestureClips[chosenIndex]
                                            val rightClip = gestureClips[chosenIndex + 1]
                                            val boundary = "${leftClip.id}|${rightClip.id}"
                                            val transitionClip = if (chosenMode == 1) leftClip else rightClip
                                             val transitionScale = clipWidthPx(transitionClip) / (shownDurationMs(transitionClip).coerceAtLeast(1L) / 1000f)
                                             val deltaMs = (dx / density / transitionScale * 1000f).toInt()
                                            val leftLimit = maxOf(-3000, -leftClip.durationMs.toInt().coerceAtLeast(0))
                                            val rightLimit = minOf(3000, rightClip.durationMs.toInt().coerceAtLeast(0))
                                            val nextLeft: Int
                                            val nextRight: Int
                                            if (chosenMode == 1) {
                                                nextLeft = (initialLeft + deltaMs).coerceIn(leftLimit, minOf(0, initialRight - 1))
                                                nextRight = initialRight
                                            } else {
                                                nextLeft = initialLeft
                                                nextRight = (initialRight + deltaMs).coerceIn(maxOf(0, initialLeft + 1), rightLimit)
                                            }
                                            if (nextLeft != lastLeft || nextRight != lastRight) {
                                                val old = latestTransitionConfigs[boundary] ?: ClipTransitionConfig()
                                                latestTransitionChange(
                                                    boundary,
                                                    old.copy(startOffsetMs = nextLeft, durationMs = nextRight - nextLeft)
                                                )
                                                lastLeft = nextLeft
                                                lastRight = nextRight
                                            }
                                            change.consume()
                                        }
                                        if (!change.pressed) {
                                            break
                                        }
                                    }
                                    if (footageMoveToOverlayStarted && clipIndexAtDown in gestureClips.indices &&
                                        footageDragDropY >= -TIMELINE_OVERLAY_LANE_HEIGHT_DP.dp.toPx() &&
                                        footageDragDropY <= 0f) {
                                        val movedClip = gestureClips[clipIndexAtDown]
                                        onSelect(movedClip)
                                        latestMoveToOverlay(movedClip, clipStartAtDownMs)
                                    }
                                    if (footageDragStarted && clipIndexAtDown in gestureClips.indices) {
                                        footageDropIndicatorX = null
                                        footageDropIndicatorWidth = 0f
                                        val movedClip = gestureClips[clipIndexAtDown]
                                        // Calculate the insertion slot from the center of each other
                                        // footage block. Clip identity keeps its trim range and color.
                                        var targetIndex = 0
                                        var cursorX = 0f
                                        gestureClips.forEachIndexed { index, item ->
                                            if (index != clipIndexAtDown) {
                                                val itemWidth = clipWidthPx(item) * density
                                                if (footageDragDropX >= cursorX + itemWidth / 2f) targetIndex++
                                                cursorX += itemWidth
                                            } else {
                                                cursorX += clipWidthPx(item) * density
                                            }
                                        }
                                        val finalIndex = targetIndex.coerceIn(0, (gestureClips.size - 1).coerceAtLeast(0))
                                        if (finalIndex != clipIndexAtDown) {
                                            onSelect(movedClip)
                                            onMove(movedClip, finalIndex)
                                        }
                                    }
                                    // The red excluded-range preview is strictly gesture-scoped.
                                    // Never carry it into the next tap, hold, or trim session.
                                    trimPreviewClipId = null
                                    trimPreviewStartMs = null
                                    trimPreviewEndMs = null
                                    // Releasing an IN/OUT handle only ends that drag. Trim Mode stays
                                    // active until the user taps a footage block.
                                    // A single tap on any footage exits Trim Mode. The tapped footage
                                    // becomes selected, but does not enter Trim Mode until held again.
                                    if (!dragging && pendingTransitionStyle == null &&
                                        clipIndexAtDown >= 0 && trimHandleClipIndex < 0) {
                                        val targetClip = gestureClips[clipIndexAtDown]
                                        if (trimModeClipId != null) {
                                            // A single tap on any footage exits Trim Mode.
                                            trimModeClipId = null
                                            trimModeClipStartPx = null
                                            onTrimModeChange(false)
                                            trimPreviewClipId = null
                                            trimPreviewStartMs = null
                                            trimPreviewEndMs = null
                                            trimModePlayheadMs = null
                                            trimModePlayheadFixedX = null
                                            trimModeRulerStartMs = null
                                            trimModeRulerClipDurationMs = null
                                            trimModeRulerTotalDurationMs = null
                                            lastFootageTapClipId = null
                                            lastFootageTapUptimeMs = 0L
                                            onSelect(targetClip)
                                        } else {
                                            val isQuickSecondTap = lastFootageTapClipId == targetClip.id &&
                                                tapUptimeMs >= lastFootageTapUptimeMs &&
                                                tapUptimeMs - lastFootageTapUptimeMs <= viewConfiguration.doubleTapTimeoutMillis
                                            if (isQuickSecondTap) {
                                                // Enter Trim Mode only on a quick second tap. Use the second
                                                // tap's exact position inside the compact footage block.
                                                onSelect(targetClip)
                                                val compactWidthDp = clipWidthPx(targetClip).coerceAtLeast(1f)
                                                val touchFraction = ((startX / density - clipStartAtDownPx / density) /
                                                    compactWidthDp).coerceIn(0f, 1f)
                                                val entryOffsetMs = (touchFraction * targetClip.durationMs).toLong()
                                                val entryPlayheadMs = (clipStartAtDownMs + entryOffsetMs)
                                                    .coerceIn(0L, totalDuration)
                                                val sourcePlayheadMs = targetClip.trimStartMs + entryOffsetMs
                                                val sourceWidthDp = (targetClip.sourceDurationMs / 1000f * pxPerSecond * zoomScale(targetClip.id))
                                                    .coerceAtLeast((30f * zoomScale(targetClip.id)).coerceAtLeast(8f))
                                                val clipStartDp = clipStartAtDownPx / density
                                                val fixedPlayheadX = clipStartDp + (sourcePlayheadMs.toFloat() /
                                                    targetClip.sourceDurationMs.coerceAtLeast(1L)) * sourceWidthDp
                                                trimModeClipStartPx = clipStartAtDownPx / density
                                                trimModeRulerStartMs = targetClip.trimStartMs
                                                trimModeRulerClipDurationMs = targetClip.durationMs
                                                trimModeRulerTotalDurationMs = totalDuration
                                                trimModeClipId = targetClip.id
                                                trimModePlayheadFixedX = fixedPlayheadX
                                                trimModePlayheadMs = entryPlayheadMs
                                                onTrimModeChange(true)
                                                onPlayheadSeek(entryPlayheadMs)
                                                trimPreviewClipId = null
                                                trimPreviewStartMs = null
                                                trimPreviewEndMs = null
                                                lastFootageTapClipId = null
                                                lastFootageTapUptimeMs = 0L
                                            } else {
                                                // First tap only selects footage; it does not seek.
                                                onSelect(targetClip)
                                                lastFootageTapClipId = targetClip.id
                                                lastFootageTapUptimeMs = tapUptimeMs
                                            }
                                        }
                                    } else if (dragging || trimHandleClipIndex >= 0) {
                                        // A drag/handle gesture must never count toward double-tap entry.
                                        lastFootageTapClipId = null
                                        lastFootageTapUptimeMs = 0L
                                    }
                                    if (!dragging && pendingTransitionStyle != null) {
                                        val nearestSeam = (0 until clips.lastIndex).minByOrNull { i ->
                                            val x = gestureClips.take(i + 1).sumOf { (clipWidthPx(it) * density).toDouble() }.toFloat()
                                            kotlin.math.abs(startX - x)
                                        }
                                        if (nearestSeam != null) {
                                            val leftClip = gestureClips[nearestSeam]
                                            val rightClip = gestureClips[nearestSeam + 1]
                                            val seamX = gestureClips.take(nearestSeam + 1).sumOf { (clipWidthPx(it) * density).toDouble() }.toFloat()
                                            if (kotlin.math.abs(startX - seamX) <= 24.dp.toPx()) {
                                                val boundary = "${leftClip.id}|${rightClip.id}"
                                                val style = pendingTransitionStyle
                                                if (style == "Cut") latestTransitionChange(boundary, ClipTransitionConfig())
                                                else {
                                                    val requestedDefaultDuration = 1000
                                                    val d = requestedDefaultDuration.coerceAtMost(TransitionEngine.maxCenteredDurationMs(leftClip, rightClip).coerceAtLeast(100))
                                                    latestTransitionChange(boundary, ClipTransitionConfig(style = style, durationMs = d, startOffsetMs = -(d / 2)))
                                                }
                                                onTransitionDropComplete()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    ) {
                        clips.forEachIndexed { index, clip ->
                            if (index < clips.lastIndex) {
                                val nextClip = clips[index + 1]
                                val boundaryId = "${clip.id}|${nextClip.id}"
                                val transition = transitionConfigs[boundaryId] ?: ClipTransitionConfig()
                                var isDropHovered by remember(boundaryId) { mutableStateOf(false) }
                                val transitionDropTarget = remember(boundaryId, clip, nextClip) {
                                    object : DragAndDropTarget {
                                        override fun onEntered(event: DragAndDropEvent) {
                                            isDropHovered = true
                                        }
                                        override fun onExited(event: DragAndDropEvent) {
                                            isDropHovered = false
                                        }
                                        override fun onEnded(event: DragAndDropEvent) {
                                            isDropHovered = false
                                        }
                                        override fun onDrop(event: DragAndDropEvent): Boolean {
                                            val effect = runCatching {
                                                event.toAndroidDragEvent().clipData?.getItemAt(0)?.text?.toString()
                                            }.getOrNull()
                                            if (effect.isNullOrBlank()) return false
                                            if (effect == "Cut") {
                                                onTransitionChange(boundaryId, ClipTransitionConfig())
                                            } else {
                                                val maxDuration = TransitionEngine.maxCenteredDurationMs(clip, nextClip).coerceAtLeast(100)
                                                val duration = 1000.coerceAtMost(maxDuration)
                                                onTransitionChange(
                                                    boundaryId,
                                                    ClipTransitionConfig(
                                                        style = effect,
                                                        durationMs = duration,
                                                        startOffsetMs = -(duration / 2)
                                                    )
                                                )
                                            }
                                            isDropHovered = false
                                            onTransitionDropComplete()
                                            return true
                                        }
                                    }
                                }
                                // The footage seam is always time 0. Left and right handles
                                // are independent signed coordinates around that fixed anchor.
                                val transitionLeftMs = transition.startOffsetMs.coerceIn(-3000, 0)
                                val transitionRightMs = (transition.startOffsetMs + transition.durationMs).coerceIn(0, 3000)
                                val normalizedTransitionDuration = (transitionRightMs - transitionLeftMs).coerceAtLeast(0)
                                val transitionWidth = if (normalizedTransitionDuration > 0) {
                                    ((-transitionLeftMs / 1000f * (clipWidthPx(clip) / (shownDurationMs(clip).coerceAtLeast(1L) / 1000f))) +
                                        (transitionRightMs / 1000f * (clipWidthPx(nextClip) / (shownDurationMs(nextClip).coerceAtLeast(1L) / 1000f))))
                                        .coerceAtLeast(18f).dp
                                } else 24.dp
                                val joinX = clips.take(index + 1).sumOf { clipWidthPx(it).toDouble() }.toFloat().dp
                                // Place the left edge from its negative offset; x=0 remains
                                // exactly on the footage seam regardless of either handle.
                                Box(
                                    Modifier.align(Alignment.CenterStart)
                                         .offset(x = if (normalizedTransitionDuration > 0) joinX + (transitionLeftMs / 1000f * (clipWidthPx(clip) / (shownDurationMs(clip).coerceAtLeast(1L) / 1000f))).dp else joinX - 12.dp)
                                        .width(transitionWidth)
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                         .background(if (normalizedTransitionDuration > 0) Color(0xFFFFA726) else Color(0xFF303846))
                                        .border(2.dp, if (isDropHovered) Color(0xFF66E3FF) else if (normalizedTransitionDuration > 0) Color(0xFFFFCC80) else Color(0xFF8290A5), RoundedCornerShape(3.dp))
                                        .dragAndDropTarget(
                                            shouldStartDragAndDrop = { event ->
                                                runCatching {
                                                    event.toAndroidDragEvent().clipDescription?.hasMimeType("text/plain") == true
                                                }.getOrDefault(false)
                                            },
                                            target = transitionDropTarget
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (normalizedTransitionDuration > 0) {
                                        Canvas(Modifier.fillMaxSize()) {
                                            val step = 10.dp.toPx()
                                            var x = -size.height
                                            while (x < size.width) {
                                                drawLine(
                                                    color = Color(0xFF8A3B00),
                                                    start = androidx.compose.ui.geometry.Offset(x, 0f),
                                                    end = androidx.compose.ui.geometry.Offset(x + size.height, size.height),
                                                    strokeWidth = 2.dp.toPx()
                                                )
                                                x += step
                                            }
                                        }
                                        // Visible trim handles: each edge is independently draggable.
                                        Canvas(Modifier.align(Alignment.CenterStart).width(12.dp).fillMaxHeight()) {
                                            val x = size.width / 2f
                                            val gripColor = Color(0xFF6D3B0B)
                                            drawLine(gripColor, androidx.compose.ui.geometry.Offset(x - 2.dp.toPx(), size.height * 0.34f), androidx.compose.ui.geometry.Offset(x - 2.dp.toPx(), size.height * 0.66f), 1.5.dp.toPx())
                                            drawLine(gripColor, androidx.compose.ui.geometry.Offset(x + 2.dp.toPx(), size.height * 0.34f), androidx.compose.ui.geometry.Offset(x + 2.dp.toPx(), size.height * 0.66f), 1.5.dp.toPx())
                                        }
                                        Canvas(Modifier.align(Alignment.CenterEnd).width(12.dp).fillMaxHeight()) {
                                            val x = size.width / 2f
                                            val gripColor = Color(0xFF6D3B0B)
                                            drawLine(gripColor, androidx.compose.ui.geometry.Offset(x - 2.dp.toPx(), size.height * 0.34f), androidx.compose.ui.geometry.Offset(x - 2.dp.toPx(), size.height * 0.66f), 1.5.dp.toPx())
                                            drawLine(gripColor, androidx.compose.ui.geometry.Offset(x + 2.dp.toPx(), size.height * 0.34f), androidx.compose.ui.geometry.Offset(x + 2.dp.toPx(), size.height * 0.66f), 1.5.dp.toPx())
                                        }
                                    } else {
                                        AppText("+", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                // Dedicated drop target centered exactly on the footage seam.
                                // It lights cyan while a transition effect is dragged over it.
                                Box(
                                    Modifier.align(Alignment.CenterStart)
                                        .offset(x = joinX - 22.dp)
                                        .width(44.dp)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isDropHovered) Color(0x6642D9FF) else Color.Transparent)
                                        .then(
                                            if (isDropHovered) Modifier.border(2.dp, Color(0xFF42D9FF), RoundedCornerShape(6.dp))
                                            else Modifier
                                        )
                                        .dragAndDropTarget(
                                            shouldStartDragAndDrop = { event ->
                                                runCatching {
                                                    event.toAndroidDragEvent().clipDescription?.hasMimeType("text/plain") == true
                                                }.getOrDefault(false)
                                            },
                                            target = transitionDropTarget
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isDropHovered) {
                                        Box(
                                            Modifier.width(4.dp).fillMaxHeight(0.85f)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(Color(0xFF8CEBFF))
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // The add control occupies only the trailing gutter; footage positions and durations stay unchanged.
                    val addX = clips.sumOf { clipWidthPx(it).toDouble() }.toFloat().coerceAtLeast(42f).dp
                    Box(
                        Modifier.offset(x = addX + 3.dp, y = 6.dp).size(28.dp)
                            .clip(CircleShape).background(if (enabled) Color(0xFF238B57) else Color(0xFF46515F))
                            .clickable(enabled = enabled, onClick = onAdd),
                        contentAlignment = Alignment.Center
                    ) {
                        AppText("+", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    }
                    // Playhead overlays the footage track only; it does not enter the ruler or caption track.
                    val indicatorPositionMs = trimModePlayheadMs ?: playheadPositionMs
                    val boundedPlayhead = indicatorPositionMs.coerceIn(0L, displayedTimelineDuration)
                    // Every timeline layer uses the same linear time-to-pixel mapping.
                    // Clip blocks are laid out edge-to-edge, so no per-clip visual offset belongs here.
                    val playheadX = (trimModePlayheadFixedX ?: timelineTimeToPx(boundedPlayhead)).dp
                    // The playhead is a visual indicator only on the footage track.
                    // All seeking gestures are handled exclusively by the ruler above.
                    Box(
                        Modifier.offset(x = (playheadX - 12.dp).coerceAtLeast(0.dp))
                            .width(24.dp).height(40.dp)
                    )
                    Box(Modifier.offset(x = (playheadX - 1.dp).coerceAtLeast(0.dp)).width(2.dp).height(40.dp).background(Color(0xFFFF5252)))
                    Box(Modifier.offset(x = (playheadX - 4.dp).coerceAtLeast(0.dp)).width(8.dp).height(7.dp).clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp)).background(Color(0xFFFF5252)))
                    }
                    // AUDIO and MUSIC are empty visual placeholders only.
                    Box(
                        Modifier.width(timelineWidthPx().coerceAtLeast(42f).dp)
                            .height(TIMELINE_PLACEHOLDER_LANE_HEIGHT_DP.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF151D19))
                            .border(1.dp, Color(0xFF355343), RoundedCornerShape(4.dp))
                    )
                    Box(
                        Modifier.width(timelineWidthPx().coerceAtLeast(42f).dp)
                            .height(TIMELINE_PLACEHOLDER_LANE_HEIGHT_DP.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF211D16))
                            .border(1.dp, Color(0xFF57452A), RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    }
    val deletingClip = pendingDeleteClip
    if (deletingClip != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteClip = null },
            title = { AppText("Delete footage?", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppText(
                        "Are you sure you want to remove " + deletingClip.label + " from the timeline? The original file on your device will not be deleted.",
                        color = Color(0xFFD1D5DB)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = rememberDeleteChoice, onCheckedChange = { rememberDeleteChoice = it })
                        AppText("Don't show this confirmation again", color = Color(0xFFE5E7EB), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (rememberDeleteChoice) {
                        dontShowDeleteConfirmation = true
                        appContext.getSharedPreferences("gitz_editor_preferences", android.content.Context.MODE_PRIVATE)
                            .edit().putBoolean("skip_delete_confirmation", true).apply()
                    }
                    onDelete(deletingClip)
                    pendingDeleteClip = null
                }) { AppText("Delete", color = Color(0xFFF87171)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteClip = null }) {
                    AppText("Cancel", color = Color(0xFFE5E7EB))
                }
            },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Color(0xFFD1D5DB)
        )
    }

}

/**
 * Pre-renders one footage clip with its selected replacement background.
 * The generated MP4 keeps the source's full duration so existing timeline
 * IN/OUT trims and manual cut ranges remain expressed in their original timebase.
 */
private fun backgroundPreviewKey(clip: FootageClip): String = listOf(
    clip.id, clip.sourceUri, clip.backgroundReplacementUri.orEmpty(), clip.backgroundReplacementMediaType.name
).joinToString("|")

private fun renderBackgroundReplacementClip(
    context: android.content.Context,
    clip: FootageClip,
    output: File
): FootageClip {
    require(clip.mediaType == FootageMediaType.VIDEO) {
        "Remove Background replacement currently requires video footage."
    }
    val replacementUri = Uri.parse(clip.backgroundReplacementUri
        ?: error("Replacement background URI is missing."))
    var backgroundBitmap: Bitmap? = null
    val backgroundVideoUri = if (clip.backgroundReplacementMediaType == BackgroundReplacementMediaType.VIDEO) {
        replacementUri
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(replacementUri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) {
            "Could not read the replacement background image."
        }
        var sampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 1920) sampleSize *= 2
        backgroundBitmap = context.contentResolver.openInputStream(replacementUri)?.use {
            BitmapFactory.decodeStream(
                it, null,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            )
        } ?: error("Could not decode the replacement background image.")
        null
    }
    try {
        BackgroundVideoMp4Renderer.render(
            context = context,
            sourceUri = Uri.parse(clip.sourceUri),
            background = backgroundBitmap,
            output = output,
            sourceStartMs = 0L,
            sourceEndMs = clip.sourceDurationMs,
            maxDurationMs = null,
            backgroundVideoUri = backgroundVideoUri
        )
    } finally {
        backgroundBitmap?.takeIf { !it.isRecycled }?.recycle()
    }
    return clip.copy(
        sourceUri = Uri.fromFile(output).toString(),
        backgroundReplacementUri = null,
        backgroundReplacementMediaType = BackgroundReplacementMediaType.IMAGE
    )
}