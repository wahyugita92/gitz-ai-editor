package com.gitz.aieditor

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class ProjectActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var appLanguage by remember { mutableStateOf(AppLanguageStore.read(this@ProjectActivity)) }
            ProvideAppLanguage(
                language = appLanguage,
                onLanguageChange = { selected ->
                    appLanguage = selected
                    AppLanguageStore.write(this@ProjectActivity, selected)
                }
            ) {
                MaterialTheme(colorScheme = darkColorScheme(
                    primary = Color(0xFFB9A1FF),
                    background = Color(0xFF090B10),
                    surface = Color(0xFF151923),
                    onBackground = Color.White,
                    onSurface = Color.White
                )) {
                    ProjectListScreen(
                        onOpen = { projectId ->
                            startActivity(Intent(this@ProjectActivity, MainActivity::class.java).putExtra("project_id", projectId))
                            finish()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectListScreen(onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { ProjectStore(context) }
    var projects by remember { mutableStateOf(store.list()) }
    var newName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<GitzProject?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<GitzProject?>(null) }
    var createDialog by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF090B10)) {
        Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            AppText("GITZ PROJECTS", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            AppText("Select a project to start editing.", color = Color(0xFF9CA3AF), fontSize = 13.sp)
            if (projects.isEmpty()) {
                Column(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    AppText("No projects yet.", color = Color(0xFF9CA3AF))
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(projects, key = { it.id }) { project ->
                        Row(
                            modifier = Modifier.fillMaxWidth().background(Color(0xFF151923), RoundedCornerShape(12.dp)).clickable { onOpen(project.id) }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                AppText(project.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                AppText(if (project.sourceUri.isBlank()) "No media added" else "Project saved", color = Color(0xFF9CA3AF), fontSize = 11.sp)
                            }
                            TextButton(onClick = { onOpen(project.id) }) { AppText("Open") }
                            TextButton(onClick = { renameTarget = project; renameValue = project.name }) { AppText("Rename") }
                            TextButton(onClick = { deleteTarget = project }) { AppText("Delete", color = Color(0xFFF87171)) }
                        }
                    }
                }
            }
            Button(onClick = { newName = ""; createDialog = true }, modifier = Modifier.fillMaxWidth()) { AppText("Add Project") }
        }
    }
    if (createDialog) AlertDialog(
        onDismissRequest = { createDialog = false },
        title = { AppText("Project Name") },
        text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true, label = { AppText("Project name") }) },
        confirmButton = { TextButton(enabled = newName.isNotBlank(), onClick = {
            runCatching { store.create(newName.trim(), "", "9:16") }.onSuccess { created -> projects = store.list(); createDialog = false; onOpen(created.id) }
        }) { AppText("Create") } },
        dismissButton = { TextButton(onClick = { createDialog = false }) { AppText("Cancel") } }
    )
    if (renameTarget != null) AlertDialog(
        onDismissRequest = { renameTarget = null },
        title = { AppText("Rename Project") },
        text = { OutlinedTextField(value = renameValue, onValueChange = { renameValue = it }, singleLine = true) },
        confirmButton = { TextButton(enabled = renameValue.isNotBlank(), onClick = {
            renameTarget?.let { target -> runCatching { store.update(target.copy(name = renameValue.trim())) }.onSuccess { projects = store.list() } }
            renameTarget = null
        }) { AppText("Save") } },
        dismissButton = { TextButton(onClick = { renameTarget = null }) { AppText("Cancel") } }
    )
    if (deleteTarget != null) AlertDialog(
        onDismissRequest = { deleteTarget = null },
        title = { AppText("Delete Project?") },
        text = { AppText("Source videos and rendered files will not be deleted.") },
        confirmButton = { TextButton(onClick = {
            deleteTarget?.let { store.delete(it.id) }
            projects = store.list()
            deleteTarget = null
        }) { AppText("Delete", color = Color(0xFFF87171)) } },
        dismissButton = { TextButton(onClick = { deleteTarget = null }) { AppText("Cancel") } }
    )
}
