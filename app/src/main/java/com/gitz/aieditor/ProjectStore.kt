package com.gitz.aieditor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Local project index; source media and rendered MP4 files stay untouched. */
data class GitzProject(
    val id: String,
    val name: String,
    val sourceUri: String,
    val outputFormat: String,
    val updatedAt: Long,
    val editStateJson: String = "{}"
)

class ProjectStore(context: Context) {
    private val directory = File(context.applicationContext.filesDir, "projects")
    private val indexFile = File(directory, "projects.json")

    @Synchronized
    fun list(): List<GitzProject> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(indexFile.readText())
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val source = item.optString("sourceUri")
                    if (source.isBlank()) continue
                    add(
                        GitzProject(
                            id = id,
                            name = item.optString("name").ifBlank { "Proyek tanpa nama" },
                            sourceUri = source,
                            outputFormat = item.optString("outputFormat").ifBlank { "9:16" },
                            updatedAt = item.optLong("updatedAt", 0L),
                            editStateJson = item.optString("editStateJson").ifBlank { "{}" }
                        )
                    )
                }
            }.sortedByDescending { it.updatedAt }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun create(name: String, sourceUri: String, outputFormat: String, editStateJson: String = "{}"): GitzProject {
        require(sourceUri.isNotBlank()) { "Video sumber belum dipilih." }
        val project = GitzProject(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Proyek " + (list().size + 1) },
            sourceUri = sourceUri,
            outputFormat = outputFormat,
            updatedAt = System.currentTimeMillis(),
            editStateJson = validState(editStateJson)
        )
        write(list() + project)
        return project
    }

    @Synchronized
    fun update(project: GitzProject): GitzProject {
        require(project.id.isNotBlank()) { "ID proyek tidak valid." }
        require(project.sourceUri.isNotBlank()) { "Video sumber belum dipilih." }
        val updated = project.copy(
            name = project.name.trim().ifBlank { "Proyek tanpa nama" },
            updatedAt = System.currentTimeMillis(),
            editStateJson = validState(project.editStateJson)
        )
        val projects = list().toMutableList()
        val index = projects.indexOfFirst { it.id == updated.id }
        if (index >= 0) projects[index] = updated else projects.add(updated)
        write(projects)
        return updated
    }

    @Synchronized
    fun delete(projectId: String) {
        write(list().filterNot { it.id == projectId })
    }

    private fun validState(raw: String): String =
        runCatching { JSONObject(raw).toString() }.getOrDefault("{}")

    private fun write(projects: List<GitzProject>) {
        directory.mkdirs()
        val array = JSONArray()
        projects.distinctBy { it.id }.forEach { project ->
            array.put(
                JSONObject()
                    .put("id", project.id)
                    .put("name", project.name)
                    .put("sourceUri", project.sourceUri)
                    .put("outputFormat", project.outputFormat)
                    .put("updatedAt", project.updatedAt)
                    .put("editStateJson", validState(project.editStateJson))
            )
        }
        val temporary = File(directory, "projects.json.tmp")
        temporary.writeText(array.toString())
        if (indexFile.exists() && !indexFile.delete()) {
            temporary.delete()
            throw IllegalStateException("Tidak bisa memperbarui daftar proyek.")
        }
        if (!temporary.renameTo(indexFile)) {
            temporary.delete()
            throw IllegalStateException("Tidak bisa menyimpan daftar proyek.")
        }
    }
}
