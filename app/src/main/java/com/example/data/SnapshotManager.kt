package com.example.data

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pre-edit workspace checkpoints stored under filesDir/snapshots/.
 * Always creates a safety backup before batch edits, file deletions, or restores.
 */
class SnapshotManager(
    private val workspaceDir: File,
    private val snapshotsDir: File,
) {
    private val excludedDirs = setOf(".snapshots", "build", ".gradle")

    data class Snapshot(
        val id: String,
        val dir: File,
        val createdAt: Long,
        val fileCount: Int,
    )

    @Synchronized
    fun create(label: String = "pre-edit", protectedId: String? = null): Snapshot {
        snapshotsDir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())
        val safeLabel = label.replace(Regex("[^A-Za-z0-9_-]"), "-").take(24)
        val id = "$stamp-$safeLabel"
        val dest = File(snapshotsDir, id).apply { mkdirs() }
        var count = 0

        if (workspaceDir.exists()) {
            workspaceDir.walkTopDown()
                .onEnter { dir -> dir.name !in excludedDirs }
                .forEach { src ->
                    val rel = src.relativeTo(workspaceDir)
                    val target = File(dest, rel.path)
                    if (src.isDirectory) {
                        target.mkdirs()
                    } else if (src.isFile) {
                        target.parentFile?.mkdirs()
                        src.copyTo(target, overwrite = true)
                        count++
                    }
                }
        }
        pruneOld(keep = 20, protectedId = protectedId)
        return Snapshot(id, dest, System.currentTimeMillis(), count)
    }

    fun list(): List<Snapshot> =
        snapshotsDir.listFiles { f -> f.isDirectory }
            ?.sortedByDescending { it.name }
            ?.map { dir ->
                Snapshot(
                    id = dir.name,
                    dir = dir,
                    createdAt = dir.lastModified(),
                    fileCount = dir.walkTopDown().count { it.isFile },
                )
            }
            .orEmpty()

    fun latestId(): String? = list().firstOrNull()?.id

    @Synchronized
    fun restore(id: String): Boolean {
        val safeName = File(id).name
        if (safeName != id || safeName.isBlank()) return false
        val src = File(snapshotsDir, safeName)
        if (!src.exists() || !src.isDirectory) return false

        // Protect target snapshot from prune during pre-restore backup
        runCatching { create("pre-restore", protectedId = safeName) }

        workspaceDir.listFiles()?.forEach { child ->
            if (child.name != ".mr-coder") child.deleteRecursively()
        }
        src.walkTopDown().forEach { item ->
            val rel = item.relativeTo(src).path
            if (rel.isEmpty()) return@forEach
            val target = File(workspaceDir, rel)
            if (item.isDirectory) {
                target.mkdirs()
            } else if (item.isFile) {
                target.parentFile?.mkdirs()
                item.copyTo(target, overwrite = true)
            }
        }
        return true
    }

    fun undoLast(): Boolean {
        val latest = list().firstOrNull { !it.id.contains("pre-restore") } ?: return false
        return restore(latest.id)
    }

    fun delete(id: String): Boolean {
        val safeName = File(id).name
        if (safeName != id) return false
        return File(snapshotsDir, safeName).deleteRecursively()
    }

    private fun pruneOld(keep: Int, protectedId: String? = null) {
        val all = snapshotsDir.listFiles { it.isDirectory }
            ?.sortedByDescending { it.name }
            .orEmpty()
        all.drop(keep)
            .filter { it.name != protectedId }
            .forEach { it.deleteRecursively() }
    }
}
