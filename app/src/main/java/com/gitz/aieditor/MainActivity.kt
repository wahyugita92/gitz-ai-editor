package com.gitz.aieditor

import android.net.Uri
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

private val Background = Color(0xFF090B10)
private val Panel = Color(0xFF151923)
private val Accent = Color(0xFF8B5CF6)
private val Muted = Color(0xFF9AA3B2)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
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

@OptIn(UnstableApi::class)
@Composable
private fun GitzHome() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val savedPreferences = remember {
        context.getSharedPreferences("gitz_editor_state", android.content.Context.MODE_PRIVATE)
    }
    var visualUri by remember {
        mutableStateOf(savedPreferences.getString("visual_uri", null)?.let { saved -> runCatching { Uri.parse(saved) }.getOrNull() })
    }
    var visualDurationSeconds by remember {
        mutableStateOf(savedPreferences.getInt("visual_duration_seconds", 2))
    }
    var videoUri by remember {
        mutableStateOf(
            savedPreferences.getString("last_video_uri", null)?.let { saved ->
                runCatching { Uri.parse(saved) }.getOrNull()
            }
        )
    }
    var format by remember { mutableStateOf("9:16") }
    var style by remember { mutableStateOf("Modern") }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }
    var lastExportFile by remember { mutableStateOf<File?>(null) }
    var captionBusy by remember { mutableStateOf(false) }
    var captionStatus by remember { mutableStateOf<String?>(null) }
    var captionSuccessMessage by remember { mutableStateOf<String?>(null) }
    var captionWords by remember { mutableStateOf<List<CaptionWord>>(emptyList()) }
    var captionProgress by remember { mutableStateOf(0) }
    var settingsDialogOpen by remember { mutableStateOf(false) }
    var groqApiKey by remember { mutableStateOf(GroqApiKeyStore.load(context).orEmpty()) }
    var captionStyle by remember { mutableStateOf(CaptionStyleConfig()) }
    var customCaptionColorHex by remember { mutableStateOf("FFD54F") }
    var editingCaptionLineIndex by remember { mutableStateOf<Int?>(null) }
    var editingCaptionLineText by remember { mutableStateOf("") }
    var autoZoomEnabled by remember { mutableStateOf(true) }
    var previewClips by remember { mutableStateOf<List<Pair<Long, Long>>?>(null) }
    var previewGeneration by remember { mutableStateOf(0L) }
    var previewBusy by remember { mutableStateOf(false) }
    var previewStatus by remember { mutableStateOf<String?>(null) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val transcriptLines = remember(captionWords) { buildCaptionLines(captionWords) }

    fun prepareEditPreview(source: Uri) {
        if (previewBusy || isExporting) return
        previewBusy = true
        previewStatus = "Menganalisis jeda untuk preview..."
        Thread {
            try {
                val analysis = SilenceAutoEditor.analyze(context.applicationContext, source)
                mainHandler.post {
                    previewClips = analysis.clips
                    previewGeneration += 1L
                    previewBusy = false
                    previewStatus = "Preview siap: ${analysis.clips.size} klip, ${analysis.removedMs / 1000.0} detik jeda dipotong."
                }
            } catch (error: Throwable) {
                mainHandler.post {
                    previewBusy = false
                    previewStatus = "Gagal menyiapkan preview: " + (error.message ?: error.javaClass.simpleName)
                }
            }
        }.start()
    }

    fun runCaptionTranscription(source: Uri, apiKey: String) {
        captionStatus = "Menyiapkan audio untuk dikirim..."
        Thread {
            try {
                val words = GroqTranscriptionPipeline.transcribeVideo(
                    context.applicationContext,
                    source,
                    apiKey,
                    onChunkStarted = { chunk ->
                        mainHandler.post {
                            captionStatus = "Mengirim audio bagian $chunk ke layanan transkripsi..."
                        }
                    },
                    onChunkCompleted = { chunk, wordsFound ->
                        mainHandler.post {
                            captionStatus = "Bagian $chunk selesai · $wordsFound kata ditemukan."
                        }
                    }
                )
                mainHandler.post {
                    captionWords = words
                    captionBusy = false
                    captionStatus = if (words.isEmpty()) {
                        "Tidak ditemukan ucapan yang bisa dijadikan caption. Coba video dengan suara yang lebih jelas."
                    } else {
                        "Berhasil membuat Auto Caption · ${words.size} kata."
                    }
                    captionSuccessMessage = if (words.isNotEmpty()) {
                        "Berhasil membuat Auto Caption!\n\n${words.size} kata berhasil dikenali. Caption sekarang aktif di preview dan akan disertakan saat Auto Edit."
                    } else null
                }
            } catch (error: Throwable) {
                mainHandler.post {
                    captionBusy = false
                    captionStatus = "Auto Caption gagal: " + (error.message ?: error.javaClass.simpleName)
                }
            }
        }.start()
    }

    fun startCaption(source: Uri) {
        if (captionBusy) return
        val apiKey = groqApiKey.trim()
        if (apiKey.isBlank()) {
            captionStatus = "Masukkan Groq API key terlebih dahulu di Pengaturan."
            settingsDialogOpen = true
            return
        }
        captionBusy = true
        captionProgress = 0
        // Keep the previous transcript visible until the replacement succeeds.
        // A failed re-transcription must not erase captions the user already edited.
        runCaptionTranscription(source, apiKey)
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

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            // Keep read access after the picker activity ends and across app restarts.
            // Some document providers do not grant persistable permissions, so retain
            // the current-session URI even when persistence is unsupported.
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // The URI remains usable for this session if persistence is unavailable.
            } catch (_: UnsupportedOperationException) {
                // Provider does not support persistable document permissions.
            }
            videoUri = uri
            savedPreferences.edit().putString("last_video_uri", uri.toString()).apply()
            previewClips = null
            previewGeneration += 1L
            previewStatus = null
            captionWords = emptyList()
            captionStatus = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(Accent, Color(0xFF22D3EE)))),
                contentAlignment = Alignment.Center
            ) { Text("G", fontSize = 25.sp, fontWeight = FontWeight.Black, color = Color.White) }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("GITZ AI EDITOR", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                Text("Your video, edited smarter", fontSize = 11.sp, color = Muted)
            }
            Surface(
                shape = CircleShape,
                color = Panel,
                modifier = Modifier.clickable { settingsDialogOpen = true }
            ) {
                androidx.compose.material3.Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Pengaturan API",
                    tint = Color.White,
                    modifier = Modifier.padding(10.dp).size(20.dp)
                )
            }
        }

        Spacer(Modifier.height(28.dp))
        Text("Make something", fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text("great today.", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Accent)
        Spacer(Modifier.height(8.dp))
        Text(
            "Masukkan video talking head. Biar AI bantu mengerjakan editing yang repetitif.",
            fontSize = 13.sp, color = Muted, lineHeight = 19.sp
        )

        Spacer(Modifier.height(22.dp))
        if (videoUri == null) {
            Box(
                modifier = Modifier.fillMaxWidth().aspectRatio(1.65f)
                    .clip(RoundedCornerShape(22.dp)).background(Panel)
                    .border(1.dp, Color(0xFF343B4B), RoundedCornerShape(22.dp))
                    .clickable { videoPicker.launch(arrayOf("video/*")) },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(58.dp).clip(CircleShape).background(Color(0xFF29233E)), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(Icons.Outlined.FolderOpen, null, tint = Color(0xFFB9A1FF), modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Pilih video dari galeri", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text("MP4, MOV, dan format video lainnya", fontSize = 11.sp, color = Muted)
                }
            }
        } else {
            VideoPreview(uri = videoUri!!, words = captionWords, captionStyle = captionStyle, clips = previewClips, previewGeneration = previewGeneration, autoZoomEnabled = autoZoomEnabled, outputFormat = format, editingStyle = style)
            Spacer(Modifier.height(8.dp))
            Text("Video berhasil dipilih", color = Color(0xFF86EFAC), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(
                "Ketuk di sini untuk memilih video lain.",
                color = Muted, fontSize = 11.sp,
                modifier = Modifier.clickable { videoPicker.launch(arrayOf("video/*")) }
            )
        }

        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { videoUri?.let { prepareEditPreview(it) } },
            enabled = videoUri != null && !previewBusy && !captionBusy && !isExporting,
            modifier = Modifier.fillMaxWidth().height(58.dp),
            shape = RoundedCornerShape(15.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF22D3EE),
                contentColor = Color(0xFF071018),
                disabledContainerColor = Color(0xFF292D38),
                disabledContentColor = Color(0xFF8993A4)
            )
        ) {
            Text("▶", fontSize = 20.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(10.dp))
            Text(if (previewBusy) "MENYIAPKAN PREVIEW..." else "LIHAT PREVIEW AUTO EDIT", fontWeight = FontWeight.ExtraBold, letterSpacing = 0.3.sp)
        }
        Text(
            if (previewBusy) "Sedang menganalisis jeda video..." else "Cek hasil potongan dan susunan klip sebelum menekan AUTO EDIT.",
            color = Color(0xFF9AA3B2), fontSize = 11.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (previewStatus != null) {
            Text(previewStatus!!, color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }

        Spacer(Modifier.height(18.dp))
        Button(
            onClick = { videoUri?.let { startCaption(it) } },
            enabled = videoUri != null && !captionBusy && !isExporting,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF087E9B),
                disabledContainerColor = Color(0xFF292D38)
            )
        ) {
            androidx.compose.material3.Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(9.dp))
            Text(if (captionBusy) "SEDANG MEMBUAT CAPTION..." else if (captionWords.isNotEmpty()) "BUAT ULANG AUTO CAPTION" else "BUAT AUTO CAPTION", fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
        }
        if (captionStatus != null) {
            Spacer(Modifier.height(7.dp))
            Text(captionStatus!!, color = if (captionStatus!!.startsWith("Berhasil")) Color(0xFF86EFAC) else Color(0xFFB8C4D8), fontSize = 12.sp, fontWeight = if (captionStatus!!.startsWith("Berhasil")) FontWeight.Bold else FontWeight.Medium)
            if (captionBusy) {
                androidx.compose.material3.LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    color = Color(0xFF22D3EE),
                    trackColor = Color(0xFF263449)
                )
            }
        }
        if (captionWords.isNotEmpty()) {
            Spacer(Modifier.height(9.dp))
            Text("HASIL TRANSKRIP (${captionWords.size} kata)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF67E8F9))
            Text("Ketuk baris caption untuk mengoreksi teks.", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
            transcriptLines.take(8).forEachIndexed { index, line ->
                Text(
                    line.text,
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            editingCaptionLineIndex = index
                            editingCaptionLineText = line.text
                        }
                        .padding(top = 7.dp, bottom = 3.dp)
                )
            }
            if (transcriptLines.size > 8) {
                Text("Dan seterusnya...", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }

        if (captionWords.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text("PENGATURAN CAPTION", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Muted, letterSpacing = 1.sp)
            Spacer(Modifier.height(9.dp))
            Text("Font", fontSize = 12.sp, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(CaptionFontPreset.POPPINS_SEMIBOLD, CaptionFontPreset.MONTSERRAT).forEach { preset ->
                    FormatOption(preset.displayName, "", captionStyle.font == preset, Modifier.weight(1f)) {
                        captionStyle = captionStyle.copy(font = preset)
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(CaptionFontPreset.INTER, CaptionFontPreset.ROBOTO_CONDENSED).forEach { preset ->
                    FormatOption(preset.displayName, "", captionStyle.font == preset, Modifier.weight(1f)) {
                        captionStyle = captionStyle.copy(font = preset)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Animasi kata", fontSize = 12.sp, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(
                    CaptionAnimationMode.WORD_HIGHLIGHT to "A · Highlight",
                    CaptionAnimationMode.WORD_REPLACE to "B · Satu kata",
                    CaptionAnimationMode.WORD_ACCUMULATE to "C · Bertahap"
                ).forEach { (mode, label) ->
                    FormatOption(label, "", captionStyle.animation == mode, Modifier.weight(1f)) {
                        captionStyle = captionStyle.copy(animation = mode)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Warna kata aktif", fontSize = 12.sp, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CaptionColorPresets.colors.entries.take(4).forEach { (name, value) ->
                    FormatOption(name, "", captionStyle.activeWordColor == value, Modifier.weight(1f)) {
                        captionStyle = captionStyle.copy(activeWordColor = value)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CaptionColorPresets.colors.entries.drop(4).forEach { (name, value) ->
                    FormatOption(name, "", captionStyle.activeWordColor == value, Modifier.weight(1f)) {
                        captionStyle = captionStyle.copy(activeWordColor = value)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = customCaptionColorHex,
                onValueChange = { input ->
                    val hex = input.filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }.take(8).uppercase()
                    customCaptionColorHex = hex
                    if (hex.length == 6 || hex.length == 8) {
                        val argb = if (hex.length == 6) ("FF" + hex).toLong(16) else hex.toLong(16)
                        captionStyle = captionStyle.copy(activeWordColor = argb)
                    }
                },
                label = { Text("Warna custom HEX (6 atau 8 digit)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Text("Posisi caption", fontSize = 12.sp, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(
                    CaptionPosition.TOP_CENTER to "Atas",
                    CaptionPosition.CENTER to "Tengah",
                    CaptionPosition.BOTTOM_CENTER to "Bawah"
                ).forEach { (position, label) ->
                    FormatOption(label, "", captionStyle.position == position, Modifier.weight(1f)) {
                        captionStyle = captionStyle.copy(position = position)
                    }
                }
            }
            Text("Perubahan langsung terlihat di preview.", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
        }

        Spacer(Modifier.height(20.dp))
        Text("OUTPUT FORMAT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Muted, letterSpacing = 1.sp)
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FormatOption("9:16", "Vertical", format == "9:16", Modifier.weight(1f)) { format = "9:16" }
            FormatOption("16:9", "Horizontal", format == "16:9", Modifier.weight(1f)) { format = "16:9" }
            FormatOption("Original", "Asli", format == "Original", Modifier.weight(1f)) { format = "Original" }
        }
        Text("Format dipilih: $format", color = Color(0xFFC9B8FF), fontSize = 11.sp, modifier = Modifier.padding(top = 7.dp))

        Spacer(Modifier.height(19.dp))
        Text("EDITING STYLE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Muted, letterSpacing = 1.sp)
        Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            listOf("Modern", "Cinematic", "Podcast").forEach { item ->
                val selected = style == item
                Surface(
                    modifier = Modifier.weight(1f).clickable { style = item },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) Color(0xFF493477) else Panel,
                    border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Accent else Color(0xFF252B38))
                ) {
                    Text(
                        (if (selected) "✓ " else "") + item,
                        modifier = Modifier.padding(vertical = 12.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        fontSize = 12.sp,
                        color = Color.White,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
        Text("Style dipilih: $style", color = Color(0xFFC9B8FF), fontSize = 11.sp, modifier = Modifier.padding(top = 7.dp))

        Spacer(Modifier.height(16.dp))
        Text("AUTO ZOOM", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Muted, letterSpacing = 1.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            FormatOption("Aktif", "Zoom halus", autoZoomEnabled, Modifier.weight(1f)) { autoZoomEnabled = true }
            FormatOption("Mati", "Tanpa zoom", !autoZoomEnabled, Modifier.weight(1f)) { autoZoomEnabled = false }
        }

        Spacer(Modifier.height(18.dp))
        Text("VISUAL PENDUKUNG", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Muted, letterSpacing = 1.sp)
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { visualPicker.launch(arrayOf("image/*")) },
            enabled = !isExporting,
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF263449))
        ) {
            Text(if (visualUri == null) "PILIH GAMBAR B-ROLL" else "GANTI GAMBAR B-ROLL")
        }
        if (visualUri != null) {
            Text("DURASI CUTAWAY", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Muted, modifier = Modifier.padding(top = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                listOf(2, 3, 4, 5).forEach { seconds ->
                    FormatOption(
                        "$" + "seconds detik", "",
                        visualDurationSeconds == seconds,
                        Modifier.weight(1f)
                    ) {
                        visualDurationSeconds = seconds
                        savedPreferences.edit().putInt("visual_duration_seconds", seconds).apply()
                    }
                }
            }
            TextButton(onClick = {
                visualUri = null
                savedPreferences.edit().remove("visual_uri").apply()
            }, modifier = Modifier.align(Alignment.End)) {
                Text("HAPUS GAMBAR", color = Color(0xFFFF8A8A), fontSize = 10.sp)
            }
        } else {
            Text(
                "Opsional: pilih foto dari galeri sebagai cutaway di awal hasil export.",
                color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 5.dp)
            )
        }

        Spacer(Modifier.height(22.dp))
        Button(
            onClick = {
                val source = videoUri
                if (source != null && !isExporting) {
                    val enhanceVoice = style == "Podcast"
                    isExporting = true
                    exportMessage = null
                    Thread {
                        try {
                            // Audio analysis runs in the background so the UI stays responsive.
                            val analysis = SilenceAutoEditor.analyze(context, source)
                            val editedItems = SilenceAutoEditor.createEditedItems(context, source, analysis.clips, enhanceVoice, format, style, captionWords, captionStyle, autoZoomEnabled, visualUri, visualDurationSeconds)
                            val moviesFolder = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
                            val folder = File(moviesFolder, "Gitz AI Editor").apply { mkdirs() }
                            val output = File(folder, "Gitz_AutoEdit_" + System.currentTimeMillis() + ".mp4")
                            // Run every Transformer operation on one dedicated Looper.
                            // Media3 requires Transformer to be accessed from the same thread
                            // on which it was created.
                            val transformerThread = HandlerThread("GitzTransformer").apply { start() }
                            val transformerHandler = Handler(transformerThread.looper)
                            val mainHandler = Handler(Looper.getMainLooper())

                            transformerHandler.post {
                                try {
                                    val videoSequence = EditedMediaItemSequence.Builder(editedItems).build()
                                    val composition = Composition.Builder(listOf(videoSequence)).build()
                                    val transformer = Transformer.Builder(context)
                                        .addListener(object : Transformer.Listener {
                                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                                val removedSeconds = analysis.removedMs / 1000.0
                                                val message = "AUTO EDIT selesai!\\n\\nDurasi awal: ${analysis.originalDurationMs / 1000.0} detik\\nBagian yang dipotong: ${"%.1f".format(java.util.Locale.US, removedSeconds)} detik\\nJumlah klip: ${analysis.clips.size}\\n\\nFile MP4 tersimpan di:\\n${output.absolutePath}\\n\\nMotion graphic lower-third: aktif. ${if (enhanceVoice) "Podcast Voice Enhance: aktif (noise reduction ringan, EQ, compression, limiter)." else "Audio asli dipertahankan karena style bukan Podcast."}"
                                                mainHandler.post {
                                                    isExporting = false
                                                    lastExportFile = output
                                                    exportMessage = message
                                                }
                                                transformerThread.quitSafely()
                                            }

                                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                                val message = "Gagal merender hasil Auto Edit: " + (exportException.message ?: "format video belum didukung")
                                                mainHandler.post {
                                                    isExporting = false
                                                    exportMessage = message
                                                }
                                                transformerThread.quitSafely()
                                            }
                                        }).build()
                                    transformer.start(composition, output.absolutePath)
                                } catch (e: Exception) {
                                    val message = "Gagal memulai Transformer: " + (e.message ?: e.javaClass.simpleName)
                                    mainHandler.post {
                                        isExporting = false
                                        exportMessage = message
                                    }
                                    transformerThread.quitSafely()
                                }
                            }
                        } catch (e: Exception) {
                            Handler(Looper.getMainLooper()).post {
                                isExporting = false
                                exportMessage = "Auto Edit gagal saat analisis: " + (e.message ?: e.javaClass.simpleName)
                            }
                        }
                    }.start()
                }
            },
            enabled = videoUri != null && !isExporting,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, disabledContainerColor = Color(0xFF292D38))
        ) {
            androidx.compose.material3.Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(9.dp))
            Text(if (isExporting) "ANALISIS & EDIT VIDEO..." else "AUTO EDIT", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (isExporting) "Menganalisis suara dan merender potongan video. Jangan tutup aplikasi." else "Auto Edit memotong jeda hening, menambahkan lower-third, dan menyertakan caption jika sudah dibuat.",
            modifier = Modifier.fillMaxWidth(), color = Color(0xFF9AA3B2),
            fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
    }

    if (settingsDialogOpen) {
        AlertDialog(
            onDismissRequest = { settingsDialogOpen = false },
            title = { Text("Pengaturan Auto Caption") },
            text = {
                Column {
                    Text(
                        "Auto Caption memakai Groq Whisper Turbo secara online. API key disimpan terenkripsi di perangkat. Pengeditan caption dan export tetap offline.",
                        color = Muted,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = groqApiKey,
                        onValueChange = { groqApiKey = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Groq API Key") },
                        placeholder = { Text("gsk_...") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Buat API key gratis di console.groq.com. Kuota dan batas pemakaian ditentukan oleh Groq.",
                        color = Muted,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        GroqApiKeyStore.save(context, groqApiKey.trim())
                    }.onSuccess {
                        settingsDialogOpen = false
                        captionStatus = if (groqApiKey.isBlank()) "API key dihapus." else "API key tersimpan dengan aman."
                    }.onFailure { error ->
                        captionStatus = "Gagal menyimpan API key: " + (error.message ?: "kesalahan penyimpanan")
                    }
                }) { Text("Simpan") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        groqApiKey = ""
                        runCatching { GroqApiKeyStore.delete(context) }
                        settingsDialogOpen = false
                        captionStatus = "API key dihapus."
                    }) { Text("Hapus key") }
                    TextButton(onClick = { settingsDialogOpen = false }) { Text("Tutup") }
                }
            },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }

    if (captionSuccessMessage != null) {
        AlertDialog(
            onDismissRequest = { captionSuccessMessage = null },
            title = { Text("Berhasil membuat Auto Caption", color = Color(0xFF86EFAC)) },
            text = { Text(captionSuccessMessage!!) },
            confirmButton = {
                TextButton(onClick = { captionSuccessMessage = null }) { Text("Lihat caption") }
            },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }

    if (editingCaptionLineIndex != null) {
        AlertDialog(
            onDismissRequest = { editingCaptionLineIndex = null },
            title = { Text("Edit teks caption") },
            text = {
                Column {
                    Text("Timing kata tetap dipertahankan jika jumlah katanya sama.", color = Muted, fontSize = 12.sp)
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
                TextButton(onClick = {
                    val index = editingCaptionLineIndex
                    if (index != null) {
                        runCatching {
                            replaceCaptionLineText(captionWords, index, editingCaptionLineText)
                        }.onSuccess { updated ->
                            captionWords = updated
                            captionStatus = "Teks caption berhasil diperbarui."
                            editingCaptionLineIndex = null
                        }.onFailure { error ->
                            captionStatus = "Tidak bisa menyimpan caption: " + (error.message ?: "periksa teks")
                        }
                    }
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { editingCaptionLineIndex = null }) { Text("Batal") }
            },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }

    if (exportMessage != null) {
        AlertDialog(
            onDismissRequest = { if (!isExporting) exportMessage = null },
            title = { Text(if (exportMessage!!.startsWith("Video berhasil")) "Selesai diproses" else "Proses video") },
            text = { Text(exportMessage!!) },
            confirmButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (lastExportFile != null && exportMessage!!.startsWith("AUTO EDIT selesai")) {
                        TextButton(onClick = {
                            try {
                                val outputFile = lastExportFile
                                    ?: throw IllegalStateException("File hasil tidak ditemukan")
                                if (!outputFile.exists() || outputFile.length() <= 0L) {
                                    throw IllegalStateException("File hasil belum tersedia atau kosong")
                                }
                                val videoUri = androidx.core.content.FileProvider.getUriForFile(
                                    context, context.packageName + ".fileprovider", outputFile
                                )
                                val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(videoUri, "video/mp4")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(openIntent, "Putar hasil Auto Edit"))
                            } catch (e: Exception) {
                                exportMessage = "Tidak bisa membuka video otomatis. File tersimpan di:\n" +
                                    (lastExportFile?.absolutePath ?: "Movies/Gitz AI Editor")
                            }
                        }) { Text("Putar hasil video") }
                    }
                    TextButton(onClick = { exportMessage = null }) { Text("Mengerti") }
                }
            },
            containerColor = Panel,
            titleContentColor = Color.White,
            textContentColor = Muted
        )
    }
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
            Text((if (selected) "✓ " else "") + ratio, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(label, fontSize = 10.sp, color = if (selected) Color(0xFFE0D5FF) else Muted)
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPreview(
    uri: Uri,
    words: List<CaptionWord>,
    captionStyle: CaptionStyleConfig,
    clips: List<Pair<Long, Long>>?,
    previewGeneration: Long,
    autoZoomEnabled: Boolean,
    outputFormat: String,
    editingStyle: String
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(uri) { ExoPlayer.Builder(context).build() }
    var positionMs by remember(uri) { mutableStateOf(0L) }
    var activeClipIndex by remember(uri) { mutableStateOf(0) }
    var sourceAspectRatio by remember(uri) { mutableStateOf(16f / 9f) }
    val previewClips = clips?.takeIf { it.isNotEmpty() }

    DisposableEffect(player) {
        onDispose { player.release() }
    }
    DisposableEffect(player, previewClips, outputFormat, previewGeneration, captionStyle, words) {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val index = player.currentMediaItemIndex.coerceAtLeast(0)
                activeClipIndex = index
                val sourceStartMs = previewClips?.getOrNull(index)?.first ?: 0L
                positionMs = sourceStartMs + player.currentPosition.coerceAtLeast(0L)
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    sourceAspectRatio = videoSize.width.toFloat() / videoSize.height.toFloat()
                }
            }
        }
        player.addListener(listener)

        val mediaItems = previewClips?.mapNotNull { (startMs, endMs) ->
            if (startMs < 0L || endMs <= startMs) return@mapNotNull null
            val clipping = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(startMs)
                .setEndPositionMs(endMs)
                .build()
            MediaItem.Builder()
                .setUri(uri)
                .setClippingConfiguration(clipping)
                .build()
        }?.takeIf { it.isNotEmpty() } ?: listOf(MediaItem.fromUri(uri))

        // Rebuild the preview whenever the selected edit preview changes.
        // Keep ExoPlayer preview on the device decoder path; GL video effects are reserved
        // for export because they can leave a black surface on older Android devices.
        // Auto-play makes the first decoded frame visible instead of leaving a black idle surface.
        player.stop()
        player.clearMediaItems()
        player.setMediaItems(mediaItems, /* resetPosition = */ true)
        activeClipIndex = 0
        positionMs = 0L
        player.prepare()
        player.playWhenReady = true

        onDispose {
            player.removeListener(listener)
        }
    }

    // Keep caption timestamps on the original source timeline. ExoPlayer reports
    // currentPosition relative to each clipped media item, so add that clip's source
    // start time before resolving the active caption line.
    val captionLines = remember(words) { buildCaptionLines(words) }
    val activeLineIndex = activeCaptionLineIndex(captionLines, positionMs)

    DisposableEffect(player, words.isNotEmpty(), previewClips) {
        val handler = Handler(Looper.getMainLooper())
        val ticker = object : Runnable {
            override fun run() {
                val index = player.currentMediaItemIndex.coerceAtLeast(0)
                val sourceStartMs = previewClips?.getOrNull(index)?.first ?: 0L
                activeClipIndex = index
                positionMs = sourceStartMs + player.currentPosition.coerceAtLeast(0L)
                handler.postDelayed(this, 120L)
            }
        }
        if (words.isNotEmpty()) handler.post(ticker)
        onDispose { handler.removeCallbacks(ticker) }
    }

    Box(
        modifier = Modifier.fillMaxWidth().aspectRatio(when (outputFormat) { "9:16" -> 9f / 16f; "16:9" -> 16f / 9f; else -> sourceAspectRatio })
            .clip(RoundedCornerShape(18.dp))
    ) {
        AndroidView(
            factory = { viewContext ->
                // TextureView renders reliably inside a clipped/scrolling Compose layout.
                // The default SurfaceView can appear black when embedded in this preview card.
                (android.view.LayoutInflater.from(viewContext)
                    .inflate(R.layout.player_preview, null, false) as PlayerView).apply {
                    this.player = player
                    resizeMode = if (outputFormat == "Original") {
                        androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                    } else {
                        androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    }
                }
            },
            update = {
                it.player = player
                it.resizeMode = if (outputFormat == "Original") {
                    androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                } else {
                    androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        CaptionPreviewOverlay(
            line = captionLines.getOrNull(activeLineIndex),
            positionMs = positionMs,
            style = captionStyle,
            modifier = Modifier.fillMaxSize()
        )
        if (editingStyle == "Cinematic") {
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().fillMaxHeight(0.075f).background(Color.Black))
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.075f).background(Color.Black))
        }
    }
}