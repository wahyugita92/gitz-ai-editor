package com.gitz.crashdetective;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int PICK_LOG = 41;
    private static final String TARGET_PACKAGE = "com.gitz.aieditor";
    private TextView status;
    private TextView report;
    private String importedLog = "";
    private String reportText = "Belum ada laporan. Impor file logcat untuk mulai menganalisis.";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.rgb(10, 13, 20));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(26), dp(20), dp(28));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("GITZ CRASH DETECTIVE");
        title.setTextColor(Color.WHITE);
        title.setTextSize(23);
        title.setTypeface(null, 1);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Pemeriksa log crash Android • Android 8.1+");
        subtitle.setTextColor(Color.rgb(155, 170, 190));
        subtitle.setTextSize(13);
        subtitle.setPadding(0, dp(7), 0, dp(20));
        root.addView(subtitle);

        TextView target = new TextView(this);
        target.setText("TARGET APLIKASI\n" + TARGET_PACKAGE);
        target.setTextColor(Color.rgb(45, 212, 191));
        target.setTextSize(14);
        target.setPadding(dp(14), dp(14), dp(14), dp(14));
        target.setBackgroundColor(Color.rgb(24, 34, 43));
        root.addView(target);

        Button importButton = makeButton("1. PILIH FILE LOGCAT");
        root.addView(importButton);
        importButton.setOnClickListener(v -> chooseLog());

        status = new TextView(this);
        status.setText("Belum ada file log yang dipilih.");
        status.setTextColor(Color.LTGRAY);
        status.setTextSize(13);
        status.setPadding(0, dp(10), 0, dp(14));
        root.addView(status);

        Button analyzeButton = makeButton("2. ANALISIS PENYEBAB CRASH");
        root.addView(analyzeButton);
        analyzeButton.setOnClickListener(v -> analyze());

        Button saveButton = makeButton("3. BAGIKAN LAPORAN");
        root.addView(saveButton);
        saveButton.setOnClickListener(v -> shareReport());

        TextView heading = new TextView(this);
        heading.setText("HASIL PEMERIKSAAN");
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(15);
        heading.setTypeface(null, 1);
        heading.setPadding(0, dp(22), 0, dp(10));
        root.addView(heading);

        report = new TextView(this);
        report.setText(reportText);
        report.setTextColor(Color.rgb(225, 231, 240));
        report.setTextSize(13);
        report.setTextIsSelectable(true);
        report.setPadding(dp(14), dp(14), dp(14), dp(14));
        report.setBackgroundColor(Color.rgb(24, 28, 38));
        root.addView(report);

        TextView guide = new TextView(this);
        guide.setText("\nCARA MENGAMBIL LOG DARI WINDOWS\n"
                + "1. Aktifkan USB debugging di HP.\n"
                + "2. Sambungkan HP ke laptop dan izinkan USB debugging.\n"
                + "3. Buka CMD di folder Android platform-tools.\n"
                + "4. Jalankan perintah berikut:\n\n"
                + "adb logcat -c\n"
                + "adb shell monkey -p " + TARGET_PACKAGE + " 1\n"
                + "adb logcat -d -v time > gitz-crash.txt\n\n"
                + "5. Pilih gitz-crash.txt di aplikasi ini.\n"
                + "Catatan: ambil log segera setelah aplikasi tertutup. "
                + "File log dapat memuat informasi pribadi; periksa sebelum dibagikan.");
        guide.setTextColor(Color.rgb(155, 170, 190));
        guide.setTextSize(12);
        guide.setPadding(0, dp(18), 0, 0);
        root.addView(guide);

        setContentView(scroll);
    }

    private Button makeButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(13);
        button.setTextColor(Color.WHITE);
        button.setAllCaps(false);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(22, 119, 130)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        lp.topMargin = dp(8);
        button.setLayoutParams(lp);
        return button;
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void chooseLog() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/plain", "text/*", "application/octet-stream"});
        startActivityForResult(intent, PICK_LOG);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_LOG || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try (InputStream input = getContentResolver().openInputStream(uri);
             BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            StringBuilder builder = new StringBuilder();
            String line;
            int count = 0;
            while ((line = reader.readLine()) != null && count < 250000) {
                builder.append(line).append('\n');
                count++;
            }
            importedLog = builder.toString();
            String name = getDisplayName(uri);
            status.setText("File: " + name + " • " + count + " baris terbaca");
            reportText = "File berhasil dimuat. Tekan ANALISIS PENYEBAB CRASH.";
            report.setText(reportText);
        } catch (Exception e) {
            Toast.makeText(this, "Gagal membaca file: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private String getDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) { }
        return uri.getLastPathSegment() == null ? "file log" : uri.getLastPathSegment();
    }

    private void analyze() {
        if (importedLog.isEmpty()) {
            Toast.makeText(this, "Pilih file logcat terlebih dahulu.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] lines = importedLog.split("\\r?\\n");
        List<String> hits = new ArrayList<>();
        List<String> causes = new ArrayList<>();
        boolean targetSeen = importedLog.contains(TARGET_PACKAGE);
        boolean fatal = false;
        boolean oom = false;
        boolean nativeCrash = false;
        boolean permission = false;
        boolean resource = false;
        boolean missingClass = false;

        for (String line : lines) {
            String lower = line.toLowerCase(Locale.ROOT);
            boolean relevant = lower.contains(TARGET_PACKAGE)
                    || lower.contains("fatal exception")
                    || lower.contains("androidruntime")
                    || lower.contains("caused by:")
                    || lower.contains("fatal signal");
            if (relevant && hits.size() < 100) hits.add(line.trim());
            if (lower.contains("fatal exception")) fatal = true;
            if (lower.contains("outofmemoryerror") || lower.contains("failed to allocate")) oom = true;
            if (lower.contains("fatal signal") || lower.contains("signal 6") || lower.contains("signal 11")) nativeCrash = true;
            if (lower.contains("securityexception") || lower.contains("permission denial")) permission = true;
            if (lower.contains("resources$notfoundexception") || lower.contains("inflater") && lower.contains("exception")) resource = true;
            if (lower.contains("noclassdeffounderror") || lower.contains("classnotfoundexception")) missingClass = true;
        }

        if (oom) causes.add("Kemungkinan kehabisan memori (OutOfMemoryError / alokasi gagal). Periksa penggunaan RAM, ukuran bitmap/video, dan proses saat startup.");
        if (nativeCrash) causes.add("Terindikasi native crash (Fatal signal). Penyebab detail biasanya memerlukan baris tombstone/debuggerd atau log native di sekitar kejadian.");
        if (permission) causes.add("Terindikasi masalah izin Android (SecurityException / Permission Denial). Periksa permission dan akses file/media.");
        if (resource) causes.add("Terindikasi masalah pemuatan resource atau layout.");
        if (missingClass) causes.add("Terindikasi class/dependency tidak ditemukan. Periksa dependency, desugaring, dan konfigurasi build.");
        if (fatal && causes.isEmpty()) causes.add("Ada FATAL EXCEPTION. Lihat blok AndroidRuntime dan baris Caused by untuk menemukan exception utama.");
        if (!fatal && !nativeCrash && !oom && !permission && !resource && !missingClass) {
            causes.add("Pola crash yang umum belum ditemukan. File mungkin diambil setelah buffer log dibersihkan, atau bagian error tidak ikut tersimpan.");
        }

        StringBuilder out = new StringBuilder();
        out.append("GITZ CRASH DETECTIVE — LAPORAN\n");
        out.append("Target: ").append(TARGET_PACKAGE).append('\n');
        out.append("Baris log: ").append(lines.length).append('\n');
        out.append("Package muncul di log: ").append(targetSeen ? "YA" : "TIDAK").append('\n');
        out.append("FATAL EXCEPTION: ").append(fatal ? "YA" : "TIDAK TERDETEKSI").append("\n\n");
        out.append("KEMUNGKINAN PENYEBAB\n");
        for (String cause : causes) out.append("• ").append(cause).append('\n');
        out.append("\nPOTONGAN LOG YANG RELEVAN\n");
        if (hits.isEmpty()) out.append("Tidak ada baris relevan ditemukan.\n");
        for (String hit : hits) out.append(hit).append('\n');
        out.append("\nCatatan: hasil ini adalah deteksi pola, bukan diagnosis pasti. Cocokkan stack trace lengkap, terutama Caused by, dengan kode sumber.");
        reportText = out.toString();
        report.setText(reportText);
        status.setText("Analisis selesai • " + hits.size() + " baris relevan ditemukan");
    }

    private void shareReport() {
        if (reportText.startsWith("Belum ada laporan")) {
            Toast.makeText(this, "Belum ada laporan untuk dibagikan.", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "Gitz Crash Detective report");
        send.putExtra(Intent.EXTRA_TEXT, reportText);
        startActivity(Intent.createChooser(send, "Bagikan laporan crash"));
    }
}
