package com.gitz.aieditor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File
import android.os.SystemClock
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.roundToInt

private data class BackgroundVideoSample(
    val timestampMs: Long,
    val source: Bitmap,
    val cutout: Bitmap,
    val composite: Bitmap?,
    val processingMs: Long
)

@Composable
internal fun BackgroundVideoTestDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedVideoName by remember { mutableStateOf<String?>(null) }
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var rendering by remember { mutableStateOf(false) }
    var selectedBackgroundName by remember { mutableStateOf<String?>(null) }
    var backgroundBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var samples by remember { mutableStateOf<List<BackgroundVideoSample>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var totalElapsedMs by remember { mutableStateOf<Long?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var outputResolution by remember { mutableStateOf<String?>(null) }
    var renderProgressPercent by remember { mutableStateOf(0) }
    var renderElapsedMs by remember { mutableStateOf(0L) }
    var renderRemainingMs by remember { mutableStateOf<Long?>(null) }
    var renderPopupOffset by remember { mutableStateOf(IntOffset(18, 92)) }
    var renderStartedAtMs by remember { mutableStateOf(0L) }

    LaunchedEffect(rendering) {
        while (rendering) {
            renderElapsedMs = (SystemClock.elapsedRealtime() - renderStartedAtMs).coerceAtLeast(0L)
            renderRemainingMs = if (renderProgressPercent > 0) {
                (renderElapsedMs * (100 - renderProgressPercent) / renderProgressPercent).coerceAtLeast(0L)
            } else null
            delay(500)
        }
    }

    val backgroundPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null && !busy) {
            busy = true
            errorMessage = null
            scope.launch {
                try {
                    val decoded = withContext(Dispatchers.IO) {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        context.contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it, null, bounds)
                        }
                        val largest = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                        val sampleSize = (largest / 480).coerceAtLeast(1)
                        context.contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(
                                it, null,
                                BitmapFactory.Options().apply {
                                    inSampleSize = sampleSize
                                    inPreferredConfig = Bitmap.Config.ARGB_8888
                                }
                            )
                        }
                    } ?: error("Could not decode the background image.")
                    backgroundBitmap = decoded
                    selectedBackgroundName = uri.lastPathSegment?.substringAfterLast('/') ?: "Selected background"
                    samples = samples.map { sample ->
                        sample.copy(composite = composeBackground(sample.cutout, decoded))
                    }
                } catch (failure: Exception) {
                    errorMessage = failure.message ?: "Could not load the background image."
                } finally {
                    busy = false
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null && !busy) {
            busy = true
            samples = emptyList()
            totalElapsedMs = null
            errorMessage = null
            selectedVideoUri = uri
            selectedVideoName = uri.lastPathSegment?.substringAfterLast('/') ?: "Selected video"
            scope.launch {
                val startedAt = SystemClock.elapsedRealtime()
                var partialSamples: List<BackgroundVideoSample> = emptyList()
                try {
                    partialSamples = withContext(Dispatchers.Default) {
                        val retriever = MediaMetadataRetriever()
                        val processor = SelfieSegmentationProcessor(480)
                        val results = mutableListOf<BackgroundVideoSample>()
                        try {
                            retriever.setDataSource(context, uri)
                            val durationMs = retriever.extractMetadata(
                                MediaMetadataRetriever.METADATA_KEY_DURATION
                            )?.toLongOrNull()?.coerceAtLeast(1L)
                                ?: error("Could not read the video duration.")
                            val frameCount = ceil(durationMs.coerceAtMost(5_000L) / 1_000.0)
                                .toInt().coerceIn(1, 5)

                            for (index in 0 until frameCount) {
                                val timestampMs = (index * 1_000L).coerceAtMost((durationMs - 1L).coerceAtLeast(0L))
                                val rawFrame = retriever.getFrameAtTime(
                                    timestampMs * 1_000L,
                                    MediaMetadataRetriever.OPTION_CLOSEST
                                ) ?: continue
                                val sourceFrame = scaleForPreview(rawFrame, 480)
                                if (sourceFrame !== rawFrame) rawFrame.recycle()

                                val frameStartedAt = SystemClock.elapsedRealtime()
                                try {
                                    val mask = Tasks.await(processor.process(sourceFrame))
                                    val sourcePixels = IntArray(sourceFrame.width * sourceFrame.height)
                                    sourceFrame.getPixels(
                                        sourcePixels, 0, sourceFrame.width,
                                        0, 0, sourceFrame.width, sourceFrame.height
                                    )
                                    val outputPixels = IntArray(sourcePixels.size)
                                    for (y in 0 until sourceFrame.height) {
                                        val maskY = (((y + 0.5f) * mask.height) / sourceFrame.height)
                                            .toInt().coerceIn(0, mask.height - 1)
                                        for (x in 0 until sourceFrame.width) {
                                            val maskX = (((x + 0.5f) * mask.width) / sourceFrame.width)
                                                .toInt().coerceIn(0, mask.width - 1)
                                            val pixelIndex = y * sourceFrame.width + x
                                            val maskIndex = maskY * mask.width + maskX
                                            val alpha = (mask.confidence[maskIndex].coerceIn(0f, 1f) * 255f).toInt()
                                            outputPixels[pixelIndex] = (sourcePixels[pixelIndex] and 0x00FFFFFF) or (alpha shl 24)
                                        }
                                    }
                                    val cutout = Bitmap.createBitmap(
                                        sourceFrame.width, sourceFrame.height, Bitmap.Config.ARGB_8888
                                    ).apply {
                                        setPixels(outputPixels, 0, sourceFrame.width, 0, 0, sourceFrame.width, sourceFrame.height)
                                    }
                                    results.add(
                                        BackgroundVideoSample(
                                            timestampMs = timestampMs,
                                            source = sourceFrame,
                                            cutout = cutout,
                                            composite = backgroundBitmap?.let { composeBackground(cutout, it) },
                                            processingMs = SystemClock.elapsedRealtime() - frameStartedAt
                                        )
                                    )
                                } catch (frameError: Exception) {
                                    sourceFrame.recycle()
                                    throw frameError
                                }
                            }
                            if (results.isEmpty()) error("No video frames could be decoded.")
                            results
                        } catch (failure: Exception) {
                            results.forEach {
                                it.source.recycle()
                                it.cutout.recycle()
                            }
                            throw failure
                        } finally {
                            processor.close()
                            retriever.release()
                        }
                    }
                    samples = partialSamples
                    totalElapsedMs = SystemClock.elapsedRealtime() - startedAt
                } catch (failure: Exception) {
                    errorMessage = failure.cause?.message ?: failure.message ?: "Video test failed."
                    totalElapsedMs = SystemClock.elapsedRealtime() - startedAt
                } finally {
                    busy = false
                }
            }
        }
    }

    val diagnosticFile = remember { File(context.cacheDir, "gitz_remove_background_diagnostic.txt") }
    val diagnosticPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { destinationUri: Uri? ->
        if (destinationUri != null && diagnosticFile.exists()) {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(destinationUri, "w")
                            ?.use { output -> diagnosticFile.inputStream().use { it.copyTo(output) } }
                            ?: error("Could not save the diagnostic report.")
                    }
                    errorMessage = "Diagnostic report berhasil disimpan."
                } catch (failure: Exception) {
                    errorMessage = failure.message ?: "Could not save the diagnostic report."
                }
            }
        }
    }

    val exportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { destinationUri: Uri? ->
        val sourceUri = selectedVideoUri
        val replacementBackground = backgroundBitmap
        if (destinationUri != null && sourceUri != null && replacementBackground != null && !busy) {
            busy = true
            rendering = true
            renderProgressPercent = 0
            renderElapsedMs = 0L
            renderRemainingMs = null
            renderStartedAtMs = SystemClock.elapsedRealtime()
            errorMessage = null
            outputResolution = null
            diagnosticFile.delete()
            scope.launch {
                val temporaryFile = File(context.cacheDir, "gitz_remove_background_export.mp4")
                try {
                    withContext(Dispatchers.Default) {
                        BackgroundVideoMp4Renderer.render(
                            context = context,
                            sourceUri = sourceUri,
                            background = replacementBackground,
                            output = temporaryFile,
                            onProgress = { progress -> renderProgressPercent = progress.coerceIn(0, 100) },
                            diagnosticOutput = diagnosticFile,
                            onOutputDimensions = { width, height ->
                                outputResolution = "${width} × ${height}"
                            }
                        )
                    }
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(destinationUri, "w")
                            ?: error("Could not open the selected save location.")
                        output.use { stream ->
                            temporaryFile.inputStream().use { input -> input.copyTo(stream) }
                        }
                    }
                    renderProgressPercent = 100
                    errorMessage = "MP4 berhasil disimpan."
                    val completionTone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
                    completionTone.startTone(ToneGenerator.TONE_PROP_ACK, 220)
                    delay(300)
                    completionTone.release()
                } catch (failure: Exception) {
                    errorMessage = failure.cause?.message ?: failure.message ?: "MP4 export failed."
                } finally {
                    temporaryFile.delete()
                    rendering = false
                    busy = false
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { androidx.compose.material3.Text("Remove Background — Video Test") },
        text = {
            Box {
                Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                androidx.compose.material3.Text(
                    "Choose a video and a replacement background image. Preview samples are shown below. Export creates a separate MP4 (maximum 5 seconds, up to 480p) without changing the project or timeline.",
                    color = Color(0xFF9AA3B2),
                    fontSize = 12.sp
                )
                Button(
                    onClick = { backgroundPicker.launch(arrayOf("image/*")) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    androidx.compose.material3.Text("Choose Replacement Background")
                }
                selectedBackgroundName?.let {
                    androidx.compose.material3.Text("Background: $it", color = Color.White, fontSize = 11.sp)
                }
                Button(
                    onClick = { videoPicker.launch(arrayOf("video/*")) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    androidx.compose.material3.Text("Choose Video")
                }
                selectedVideoName?.let {
                    androidx.compose.material3.Text(it, color = Color.White, fontSize = 11.sp)
                }
                if (busy) {
                    androidx.compose.material3.Text(
                        if (rendering) "Rendering MP4 on this device…" else "Processing sample frames on this device…",
                        color = Color(0xFFFFD180),
                        fontSize = 12.sp
                    )
                }
                samples.forEachIndexed { index, sample ->
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        androidx.compose.material3.Text(
                            "FRAME ${index + 1} • ${"%.1f".format(sample.timestampMs / 1000f)}s • ${sample.processingMs} ms",
                            color = Color(0xFFB7C0CF),
                            fontSize = 10.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                androidx.compose.material3.Text("ORIGINAL", color = Color(0xFF9AA3B2), fontSize = 9.sp)
                                Image(
                                    sample.source.asImageBitmap(),
                                    contentDescription = "Original video frame",
                                    modifier = Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(6.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                androidx.compose.material3.Text("CUTOUT", color = Color(0xFF9AA3B2), fontSize = 9.sp)
                                Box(
                                    modifier = Modifier.fillMaxWidth().height(112.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color(0xFF303A35)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(Modifier.fillMaxSize()) {
                                        val cell = 12.dp.toPx()
                                        var y = 0f
                                        var row = 0
                                        while (y < size.height) {
                                            var x = 0f
                                            var col = 0
                                            while (x < size.width) {
                                                drawRect(
                                                    if ((row + col) % 2 == 0) Color(0xFF56635C) else Color(0xFF303A35),
                                                    androidx.compose.ui.geometry.Offset(x, y),
                                                    androidx.compose.ui.geometry.Size(cell, cell)
                                                )
                                                x += cell
                                                col++
                                            }
                                            y += cell
                                            row++
                                        }
                                    }
                                    Image(
                                        sample.cutout.asImageBitmap(),
                                        contentDescription = "Transparent person cutout",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                            }
                        }
                        sample.composite?.let { composite ->
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                androidx.compose.material3.Text("COMPOSITE PREVIEW", color = Color(0xFF9BE7B0), fontSize = 9.sp)
                                Image(
                                    composite.asImageBitmap(),
                                    contentDescription = "Person composited over replacement background",
                                    modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(6.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                }
                totalElapsedMs?.let {
                    androidx.compose.material3.Text(
                        "Total test time: $it ms",
                        color = Color(0xFF9BE7B0),
                        fontSize = 11.sp
                    )
                }
                errorMessage?.let {
                    androidx.compose.material3.Text(
                        it,
                        color = if (it == "MP4 berhasil disimpan.") Color(0xFF9BE7B0) else Color(0xFFFF8A80),
                        fontSize = 11.sp
                    )
                }
                outputResolution?.let {
                    androidx.compose.material3.Text(
                        "Resolusi video: $it",
                        color = Color(0xFF9BE7B0),
                        fontSize = 12.sp
                    )
                }
                Button(
                    onClick = { exportPicker.launch("gitz_remove_background.mp4") },
                    enabled = !busy && selectedVideoUri != null && backgroundBitmap != null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    androidx.compose.material3.Text("Export MP4 (max 5 seconds)")
                }
                Button(
                    onClick = { diagnosticPicker.launch("gitz_remove_background_diagnostic.txt") },
                    enabled = !busy && diagnosticFile.exists() && diagnosticFile.length() > 0L,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    androidx.compose.material3.Text("Save Diagnostic Report")
                }
                Spacer(Modifier.height(2.dp))
                androidx.compose.material3.Text(
                    "Export is limited to 5 seconds and up to 480p. The original audio is retained when available.",
                    color = Color(0xFF9AA3B2),
                    fontSize = 10.sp
                )
            }
                }

                if (rendering) {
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
                                    androidx.compose.material3.Text("REMOVE BG TEST", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    Spacer(Modifier.weight(1f))
                                    androidx.compose.material3.Text("GESER", fontSize = 9.sp, color = Color(0xFFB7A7E8))
                                }
                                androidx.compose.material3.Text(
                                    if (renderProgressPercent > 0) "$renderProgressPercent% selesai" else "Menyiapkan render…",
                                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White
                                )
                                LinearProgressIndicator(
                                    progress = { renderProgressPercent / 100f },
                                    modifier = Modifier.fillMaxWidth().height(5.dp),
                                    color = Color(0xFF9B7BFF),
                                    trackColor = Color(0xFF41495B)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        androidx.compose.material3.Text("Berjalan", fontSize = 9.sp, color = Color(0xFF9AA3B2))
                                        androidx.compose.material3.Text(formatTestRenderClock(renderElapsedMs), fontSize = 12.sp, color = Color.White)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        androidx.compose.material3.Text("Estimasi sisa", fontSize = 9.sp, color = Color(0xFF9AA3B2))
                                        androidx.compose.material3.Text(renderRemainingMs?.let { formatTestRenderClock(it) } ?: "Menghitung…", fontSize = 12.sp, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                androidx.compose.material3.Text("Close", color = Color.White)
            }
        },
        containerColor = Color(0xFF151923)
    )

}

private fun formatTestRenderClock(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}

private fun scaleForPreview(source: Bitmap, maxDimension: Int): Bitmap {
    val largest = maxOf(source.width, source.height)
    if (largest <= maxDimension) return source
    val scale = maxDimension.toFloat() / largest.toFloat()
    return Bitmap.createScaledBitmap(
        source,
        (source.width * scale).toInt().coerceAtLeast(1),
        (source.height * scale).toInt().coerceAtLeast(1),
        true
    )
}

 
private fun composeBackground(foreground: Bitmap, background: Bitmap): Bitmap {
    val output = Bitmap.createBitmap(
        foreground.width, foreground.height, Bitmap.Config.ARGB_8888
    )
    val canvas = AndroidCanvas(output)
    val scale = maxOf(
        foreground.width.toFloat() / background.width,
        foreground.height.toFloat() / background.height
    )
    val drawWidth = background.width * scale
    val drawHeight = background.height * scale
    val left = (foreground.width - drawWidth) / 2f
    val top = (foreground.height - drawHeight) / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(
        background,
        null,
        RectF(left, top, left + drawWidth, top + drawHeight),
        paint
    )
    canvas.drawBitmap(foreground, 0f, 0f, paint)
    return output
}
