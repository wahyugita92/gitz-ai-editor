package com.gitz.aieditor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Assigns a still or video replacement background to one timeline footage clip.
 * Rendering and preview compositing are wired in a later integration stage.
 */
@Composable
internal fun BackgroundReplacementPickerDialog(
    clip: FootageClip?,
    onSelect: (Uri, BackgroundReplacementMediaType) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) onSelect(uri, BackgroundReplacementMediaType.IMAGE)
    }
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) onSelect(uri, BackgroundReplacementMediaType.VIDEO)
    }

    val currentType = clip?.backgroundReplacementMediaType
    val currentLabel = when {
        clip?.backgroundReplacementUri == null -> "No replacement background selected."
        currentType == BackgroundReplacementMediaType.VIDEO -> "A replacement background video is assigned to this footage."
        else -> "A replacement background image is assigned to this footage."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Remove Background") },
        text = {
            Text(
                if (clip == null) "Select a footage clip first."
                else "$currentLabel Choose a photo or video to place behind the person."
            )
        },
        confirmButton = {
            TextButton(
                onClick = { imagePicker.launch(arrayOf("image/*")) },
                enabled = clip != null
            ) { Text("Choose Photo") }
        },
        dismissButton = {
            androidx.compose.foundation.layout.Row {
                TextButton(
                    onClick = { videoPicker.launch(arrayOf("video/*")) },
                    enabled = clip != null
                ) { Text("Choose Video") }
                if (clip?.backgroundReplacementUri != null) {
                    TextButton(onClick = onRemove) { Text("Remove") }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
        containerColor = Color(0xFF20232B),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFB8BEC9)
    )
}
