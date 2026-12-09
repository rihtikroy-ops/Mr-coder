package com.example.llama

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Owns filesDir/models/:
 *  - Lists installed .gguf models & .sha256 sidecars
 *  - Imports .gguf models offline via Storage Access Framework InputStream
 *  - Resumable HTTPS downloads with Range + SHA-256 verification
 *  - Cleans stale .part files
 */
class ModelStore(private val modelsDir: File) {

    data class InstalledModel(
        val name: String,
        val file: File,
        val sizeBytes: Long,
        val sha256: String?,
    )

    init {
        modelsDir.mkdirs()
    }

    fun listInstalled(): List<InstalledModel> =
        modelsDir.listFiles { f -> f.isFile && f.extension.equals("gguf", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?.map { f ->
                InstalledModel(
                    name = f.name,
                    file = f,
                    sizeBytes = f.length(),
                    sha256 = readSidecar(f),
                )
            }
            .orEmpty()

    fun partFile(entry: ModelEntry): File = File(modelsDir, finalFile(entry).name + ".part")
    fun finalFile(entry: ModelEntry): File = File(modelsDir, entry.downloadUrl.substringAfterLast('/').ifBlank { "${entry.id}.gguf" })
    private fun sidecarFile(modelFile: File): File = File(modelsDir, modelFile.name + ".sha256")

    fun deleteInstalled(file: File): Boolean {
        sidecarFile(file).delete()
        return file.delete()
    }

    fun readSidecar(modelFile: File): String? {
        val sc = sidecarFile(modelFile)
        return if (sc.exists()) runCatching { sc.readText().trim() }.getOrNull() else null
    }

    fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun verifyOrRecord(file: File, expectedSha: String?): Boolean {
        val actual = sha256Of(file)
        if (!expectedSha.isNullOrBlank() && !actual.equals(expectedSha, ignoreCase = true)) {
            return false
        }
        sidecarFile(file).writeText(actual)
        return true
    }

    fun download(
        entry: ModelEntry,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): Result<File> {
        modelsDir.mkdirs()
        val dest = finalFile(entry)
        val part = partFile(entry)
        var downloaded = if (part.exists()) part.length() else 0L

        val conn = (URL(entry.downloadUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 120_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "MrCoder/1.0")
            if (downloaded > 0) setRequestProperty("Range", "bytes=$downloaded-")
        }
        return try {
            val code = conn.responseCode
            val appending = code == HttpURLConnection.HTTP_PARTIAL
            if (code != HttpURLConnection.HTTP_OK && !appending) {
                return Result.failure(java.io.IOException("HTTP $code from host"))
            }
            if (!appending) downloaded = 0L
            val total = if (appending) {
                conn.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
                    ?: (downloaded + conn.contentLengthLong)
            } else {
                conn.contentLengthLong.coerceAtLeast(entry.sizeBytes)
            }
            conn.inputStream.use { input ->
                FileOutputStream(part, appending).use { out ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        downloaded += n
                        onProgress(downloaded, total)
                    }
                }
            }
            if (!verifyOrRecord(part, entry.sha256)) {
                part.delete()
                return Result.failure(java.io.IOException("SHA-256 verification failed"))
            }
            if (dest.exists()) dest.delete()
            if (!part.renameTo(dest)) {
                part.copyTo(dest, overwrite = true)
                part.delete()
            }
            Result.success(dest)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            conn.disconnect()
        }
    }

    fun importGguf(
        input: InputStream,
        fileName: String,
        expectedTotalBytes: Long = -1L,
        onProgress: (copied: Long, total: Long) -> Unit = { _, _ -> },
    ): Result<InstalledModel> = runCatching {
        modelsDir.mkdirs()
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .let { if (it.endsWith(".gguf", ignoreCase = true)) it else "$it.gguf" }
        val tmp = File(modelsDir, "$safeName.part")
        val dest = File(modelsDir, safeName)
        var copied = 0L
        input.use { src ->
            FileOutputStream(tmp).use { out ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    val n = src.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    copied += n
                    onProgress(copied, expectedTotalBytes)
                }
            }
        }
        if (copied == 0L) {
            tmp.delete()
            error("Imported file was empty")
        }
        val sha = sha256Of(tmp)
        if (dest.exists()) dest.delete()
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
        sidecarFile(dest).writeText(sha)
        InstalledModel(dest.name, dest, dest.length(), sha)
    }

    fun cleanStaleParts(): Int {
        var removed = 0
        modelsDir.listFiles { f -> f.isFile && f.name.endsWith(".part") }?.forEach {
            if (it.delete()) removed++
        }
        return removed
    }
}
