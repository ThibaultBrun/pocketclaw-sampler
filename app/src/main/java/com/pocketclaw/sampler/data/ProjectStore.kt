package com.pocketclaw.sampler.data

import android.content.Context
import com.pocketclaw.sampler.model.Project
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Persists projects/kits to app storage. Each project is a folder containing
 * `project.json` plus its WAV samples, so a kit is fully self-contained and
 * portable.
 */
class ProjectStore(context: Context) {

    private val root = File(context.filesDir, "projects").apply { mkdirs() }
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    fun projectDir(name: String): File = File(root, sanitize(name)).apply { mkdirs() }

    fun samplesDir(name: String): File = File(projectDir(name), "samples").apply { mkdirs() }

    fun save(project: Project) {
        val dir = projectDir(project.name)
        File(dir, "project.json").writeText(json.encodeToString(project))
        rememberLast(project.name)
    }

    fun load(name: String): Project? {
        val f = File(projectDir(name), "project.json")
        if (!f.exists()) return null
        return runCatching { json.decodeFromString<Project>(f.readText()) }.getOrNull()
    }

    fun list(): List<String> =
        root.listFiles { f -> f.isDirectory }?.map { it.name }?.sorted() ?: emptyList()

    fun delete(name: String) {
        projectDir(name).deleteRecursively()
    }

    // Remember the last-opened project so the app reopens it on launch.
    private val lastFile = File(root, ".last")
    fun rememberLast(name: String) { runCatching { lastFile.writeText(name) } }
    fun lastProject(): String? =
        runCatching { lastFile.readText().trim() }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun sanitize(name: String) =
        name.replace(Regex("[^A-Za-z0-9 _-]"), "_").trim().ifBlank { "Untitled" }
}
