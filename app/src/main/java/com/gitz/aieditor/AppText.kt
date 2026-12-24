package com.gitz.aieditor

import android.content.Context
import androidx.compose.material3.Text as MaterialText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit

enum class AppLanguage(val storedValue: String) {
    ENGLISH("en"),
    INDONESIAN("id");

    companion object {
        fun from(value: String?): AppLanguage =
            if (value == INDONESIAN.storedValue) INDONESIAN else ENGLISH
    }
}

object AppLanguageStore {
    private const val PREFS = "gitz_editor_preferences"
    private const val KEY_LANGUAGE = "app_language"

    fun read(context: Context): AppLanguage =
        AppLanguage.from(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LANGUAGE, "en"))

    fun write(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANGUAGE, language.storedValue).apply()
    }
}

val LocalAppLanguage = compositionLocalOf { AppLanguage.ENGLISH }
val LocalSetAppLanguage = staticCompositionLocalOf<(AppLanguage) -> Unit> { {} }

@Composable
fun ProvideAppLanguage(
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalAppLanguage provides language,
        LocalSetAppLanguage provides onLanguageChange,
        content = content
    )
}

private val indonesianText = mapOf(
    "GITZ AI EDITOR" to "GITZ AI EDITOR",
    "Active project" to "Proyek aktif",
    "AI video workspace" to "Ruang kerja video AI",
    "MP4 · MOV · JPG · JPEG · PNG" to "MP4 · MOV · JPG · JPEG · PNG",
    "No media added" to "Belum ada media",
    "No video added" to "Belum ada video",
    "Project saved" to "Proyek tersimpan",
    "Trim · " to "Potong · ",
    "Zoom scale (1.0–2.5)" to "Skala zoom (1.0–2.5)",
    "Processing Complete" to "Pemrosesan Selesai",
    "Video Processing" to "Pemrosesan Video",
    "Apply to Preview" to "Terapkan ke Preview",
    "Auto Cut detects silent pauses and rearranges clips. Analysis starts when you tap Auto Cut." to "Auto Cut mendeteksi jeda hening dan menyusun ulang klip. Analisis dimulai saat Anda menekan Auto Cut.",
    "Auto Captions uses Groq Whisper Turbo online. The API key is stored encrypted on the device. Captions editing and export remain offline." to "Auto Captions menggunakan Groq Whisper Turbo secara online. API key disimpan terenkripsi di perangkat. Pengeditan caption dan ekspor tetap dapat dilakukan offline.",
    "Get a free API key at console.groq.com. Usage quotas and limits are determined by Groq." to "Dapatkan API key gratis di console.groq.com. Kuota dan batas penggunaan ditentukan oleh Groq.",
    "Only temporary files will be deleted. Projects, source videos, rendered MP4 files, settings, and the Groq API key will remain safe." to "Hanya file sementara yang akan dihapus. Proyek, video sumber, file MP4 hasil render, pengaturan, dan Groq API key tetap aman.",
    "API key removed." to "API key dihapus.",
    "API key saved. Starting Auto Captions..." to "API key disimpan. Memulai Auto Captions...",
    "Video processed successfully" to "Video berhasil diproses",
    "Select Media" to "Pilih Media",
    "Video Overlay Settings" to "Pengaturan Overlay Video",
    "Image Overlay Settings" to "Pengaturan Overlay Gambar",
    "Mute overlay video audio" to "Bisukan audio video overlay",
    "All editing settings for this project will be reset, including captions, zoom, manual cuts, transitions, audio, and additional visuals. Source videos, projects, the Groq API key, and existing rendered files will not be deleted." to "Semua pengaturan edit proyek ini akan direset, termasuk caption, zoom, potongan manual, transisi, audio, dan visual tambahan. Video sumber, proyek, Groq API key, dan file hasil render yang ada tidak akan dihapus.",
    "This project's editing data will be removed from the list. Source videos and rendered files will not be deleted." to "Data edit proyek ini akan dihapus dari daftar. Video sumber dan file hasil render tidak akan dihapus.",
    "Source videos and rendered files will not be deleted." to "Video sumber dan file hasil render tidak akan dihapus.",
    "Active word color and text correction are still available in Advanced Settings." to "Warna kata aktif dan koreksi teks tetap tersedia di Advanced Settings.",
    "Offline processing: high-pass, EQ, expander, compressor, and limiter. This is not AI denoising; heavy noise or overlapping voices may still be audible." to "Pemrosesan offline: high-pass, EQ, expander, compressor, dan limiter. Ini bukan peredam noise AI; noise berat atau suara yang tumpang tindih mungkin masih terdengar.",
    "Choose the media you want to add to the timeline." to "Pilih media yang ingin ditambahkan ke timeline.",
    "Overlay volume: " to "Volume overlay: ",
    "Overlay" to "Overlay",
    "Add Text" to "Tambah Teks",
    "Music" to "Musik",
    "Done" to "Selesai",
    "Close" to "Tutup",
    "Set the section of the video you want to use." to "Atur bagian video yang ingin digunakan.",
    "Start point" to "Titik awal",
    "End point" to "Titik akhir",
    "Save" to "Simpan",
    "Cancel" to "Batal",
    "Add Media" to "Tambah Media",
    "Choose the media you want to add to the timeline." to "Pilih media yang ingin ditambahkan ke timeline.",
    "VIDEO · Main Footage" to "VIDEO · Media Utama",
    "PHOTO · Main Footage" to "FOTO · Media Utama",
    "OVERLAY · Image" to "OVERLAY · Gambar",
    "OVERLAY · Video" to "OVERLAY · Video",
    "Reset all edits?" to "Reset semua edit?",
    "Reset Edits" to "Reset Edit",
    "GITZ PROJECTS" to "PROYEK GITZ",
    "Select a project to start editing." to "Pilih proyek untuk mulai mengedit.",
    "No projects yet." to "Belum ada proyek.",
    "Open" to "Buka",
    "Add Project" to "Tambah Proyek",
    "Project Name" to "Nama Proyek",
    "Project name" to "Nama proyek",
    "Enter project name" to "Masukkan nama proyek",
    "Create" to "Buat",
    "My Projects" to "Proyek Saya",
    "Each selected video will be created as a separate project. Editing changes are saved automatically." to "Setiap video yang dipilih akan dibuat sebagai proyek terpisah. Perubahan edit disimpan otomatis.",
    "No projects yet. Select a video to create your first project." to "Belum ada proyek. Pilih video untuk membuat proyek pertama.",
    "Rename" to "Ubah Nama",
    "Duplicate" to "Duplikat",
    "Delete" to "Hapus",
    "Rename Project" to "Ubah Nama Proyek",
    "Delete Project?" to "Hapus Proyek?",
    "Captions Settings" to "Pengaturan Caption",
    "Font" to "Font",
    "Animation" to "Animasi",
    "Position" to "Posisi",
    "Audio Enhancement" to "Peningkatan Audio",
    "Voice enhancement is enabled during rendering." to "Peningkatan suara aktif saat proses render.",
    "Adjust voice processing strength:" to "Atur tingkat pemrosesan suara:",
    "Got it" to "Mengerti",
    "Zoom & Keyframe" to "Zoom & Keyframe",
    "Manual keyframe · video time (seconds)" to "Keyframe manual · waktu video (detik)",
    "Time (seconds)" to "Waktu (detik)",
    "Offset X (-1 to 1)" to "Offset X (-1 sampai 1)",
    "Offset Y (-1 to 1)" to "Offset Y (-1 sampai 1)",
    "＋ Add Keyframe" to "＋ Tambah Keyframe",
    "Manual keyframes are applied according to video time in Preview and Render." to "Keyframe manual diterapkan sesuai waktu video pada Preview dan Render.",
    "Video Format" to "Format Video",
    "Transitions" to "Transisi",
    "Drag a thumbnail to a footage join." to "Seret thumbnail ke sambungan klip.",
    "This cut is applied to the preview and exported video. Make sure the times match the video duration." to "Potongan ini diterapkan pada preview dan video hasil ekspor. Pastikan waktunya sesuai dengan durasi video.",
    "Manual Footage Cut" to "Potong Klip Manual",
    "Enter the start and end times (seconds). The section between them will be removed." to "Masukkan waktu mulai dan selesai (detik). Bagian di antaranya akan dihapus.",
    "Start (seconds)" to "Mulai (detik)",
    "End (seconds)" to "Selesai (detik)",
    "＋ Add Excluded Range" to "＋ Tambah Rentang yang Dihapus",
    "No ranges selected." to "Belum ada rentang yang dipilih.",
    "Apply to Preview" to "Terapkan ke preview",
    "Auto Cut" to "Auto Cut",
    "Auto Captions Settings" to "Pengaturan Auto Captions",
    "Groq API Key" to "Groq API Key",
    "Save & Start" to "Simpan & Mulai",
    "Delete key" to "Hapus key",
    "Clear Cache" to "Hapus Cache",
    "Clear app cache?" to "Hapus cache aplikasi?",
    "Auto Captions Created" to "Auto Captions Dibuat",
    "View Captions" to "Lihat Caption",
    "Edit Captions Text" to "Edit Teks Caption",
    "Word timing is preserved if the word count stays the same." to "Timing kata dipertahankan jika jumlah kata tetap sama.",
    "Play Rendered Video" to "Putar Video Hasil Render",
    "TEXT" to "TEKS",
    "CAPTION" to "CAPTION",
    "OVERLAY" to "OVERLAY",
    "MAIN MEDIA" to "MEDIA UTAMA",
    "AUDIO" to "AUDIO",
    "MUSIC" to "MUSIK",
    "No overlay clips yet" to "Belum ada klip overlay",
    "IN" to "MASUK",
    "OUT" to "KELUAR",
    "Delete footage?" to "Hapus klip?",
    "Don't show this confirmation again" to "Jangan tampilkan konfirmasi ini lagi",
    "Theme" to "Tema",
    "Dark" to "Gelap",
    "Light" to "Terang",
    "System" to "Sistem",
    "Language" to "Bahasa",
    "English" to "English",
    "Bahasa Indonesia" to "Bahasa Indonesia",
    "Settings" to "Pengaturan",
    "Timeline" to "Timeline",
    "Trim" to "Potong",
    "Start" to "Mulai",
    "End" to "Selesai",
    "sec" to "detik"
)

fun appLocalizedText(text: String, language: AppLanguage): String {
    if (language == AppLanguage.ENGLISH) return text
    indonesianText[text]?.let { return it }
    return when {
        text.startsWith("Are you sure you want to remove ") -> text.replaceFirst("Are you sure you want to remove ", "Yakin ingin menghapus ")
        text.endsWith(" Burn") -> text.replace(" Burn", " Bakar")
        text.endsWith(" Leak") -> text.replace(" Leak", " Bocor")
        text.endsWith(" Basic") -> text.replace(" Basic", " Dasar")
        text.startsWith("Trim · ") -> text.replaceFirst("Trim · ", "Potong · ")
        text.startsWith("Failed to save API key: ") -> text.replaceFirst("Failed to save API key: ", "Gagal menyimpan API key: ")
        text.startsWith("Timeline position: ") -> text.replaceFirst("Timeline position: ", "Posisi timeline: ")
        text.startsWith("Trim IN: ") -> text.replaceFirst("Trim IN: ", "Potong MASUK: ")
        text.startsWith("Trim OUT: ") -> text.replaceFirst("Trim OUT: ", "Potong KELUAR: ").replace(" · Duration: ", " · Durasi: ").replace(" sec", " detik")
        text.startsWith("Scale: ") -> text.replaceFirst("Scale: ", "Skala: ")
        text.startsWith("Horizontal position: ") -> text.replaceFirst("Horizontal position: ", "Posisi horizontal: ")
        text.startsWith("Vertical position: ") -> text.replaceFirst("Vertical position: ", "Posisi vertikal: ")
        text.startsWith("Opacity: ") -> text.replaceFirst("Opacity: ", "Opasitas: ")
        text.startsWith("Overlay volume: ") -> text.replaceFirst("Overlay volume: ", "Volume overlay: ")
        text.startsWith("Start  ") -> text.replaceFirst("Start  ", "Mulai  ")
        text.startsWith("End  ") -> text.replaceFirst("End  ", "Selesai  ")
        text.startsWith("Used duration: ") -> text.replaceFirst("Used duration: ", "Durasi terpakai: ").replace(" sec", " detik")
        text.startsWith("Saved keyframes: ") -> text.replaceFirst("Saved keyframes: ", "Keyframe tersimpan: ")
        text.startsWith("No projects yet.") -> text.replaceFirst("No projects yet.", "Belum ada proyek.")
        else -> text
    }
}

@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = androidx.compose.material3.LocalTextStyle.current
) {
    val language = LocalAppLanguage.current
    MaterialText(
        text = appLocalizedText(text, language),
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = letterSpacing,
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = lineHeight,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        onTextLayout = onTextLayout,
        style = style
    )
}
