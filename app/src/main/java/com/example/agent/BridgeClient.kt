package com.example.agent

import com.example.buildengine.OfflineBuildVerifier
import com.example.data.SnapshotManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Dual-mode Agent Tool Bridge & MCP Engine:
 *  1. Built-in In-Process Offline MCP Engine (always available, zero external daemon required)
 *     supporting read_file, list_dir, write_file, search_code, snapshot_create, verify_project.
 *  2. Optional HTTP loopback client for an external mr_coder_bridge (127.0.0.1:1234).
 */
class BridgeClient(
    @Volatile var baseUrl: String = "http://127.0.0.1:1234",
) {
    private fun request(method: String, path: String, body: JSONObject? = null, timeoutMs: Int = 10_000): JSONObject {
        val conn = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            connectTimeout = 1500
            readTimeout = timeoutMs
            requestMethod = method
            setRequestProperty("Content-Type", "application/json")
            if (body != null) doOutput = true
        }
        if (body != null) {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (text.isBlank()) error("Empty bridge response (HTTP $code) for $path")
        val json = JSONObject(text)
        if (code !in 200..299 || (json.has("ok") && !json.optBoolean("ok") && json.has("error"))) {
            error("Bridge $path HTTP $code: ${json.optString("error")}")
        }
        return json
    }

    fun health(): Result<JSONObject> = runCatching { request("GET", "/health") }
    fun isUp(): Boolean = health().isSuccess

    fun writeBatch(files: List<Pair<String, String>>, snapshot: Boolean = true): Result<String?> = runCatching {
        val arr = JSONArray()
        files.forEach { (path, content) ->
            arr.put(JSONObject().apply { put("path", path); put("content", content) })
        }
        val json = request(
            "POST",
            "/v1/batch/write",
            JSONObject().apply { put("files", arr); put("snapshot", snapshot) },
            timeoutMs = 30_000,
        )
        json.optString("snapshot").takeIf { it.isNotBlank() }
    }

    /**
     * Atomic direct-filesystem batch writer confined to [root].
     */
    fun writeBatchDirect(root: File, files: List<Pair<String, String>>): List<String> {
        val rootCanon = root.canonicalPath
        for ((rel, content) in files) {
            val clean = rel.replace('\\', '/').trimStart('/')
            val target = File(root, clean)
            val targetCanon = target.canonicalPath
            require(targetCanon == rootCanon || targetCanon.startsWith(rootCanon + File.separator)) {
                "Path escapes project root: $rel"
            }
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, target.name + ".mrcoder-tmp")
            tmp.writeText(content)
            if (!tmp.renameTo(target)) target.writeText(content)
        }
        return files.map { it.first }
    }

    // ---- Built-in In-Process Offline MCP Engine ----

    fun offlineMcpTools(): List<String> = listOf(
        "read_file",
        "list_dir",
        "write_file",
        "search_code",
        "snapshot_create",
        "verify_project",
    )

    fun callOfflineMcpTool(
        name: String,
        arguments: JSONObject,
        workspaceDir: File,
        snapshots: SnapshotManager,
    ): Result<String> = runCatching {
        fun safeResolve(rel: String): File {
            val clean = rel.replace('\\', '/').trimStart('/')
            val target = if (clean.isEmpty()) workspaceDir else File(workspaceDir, clean)
            val rootCanon = workspaceDir.canonicalPath
            val targetCanon = target.canonicalPath
            require(targetCanon == rootCanon || targetCanon.startsWith(rootCanon + File.separator)) {
                "Path escapes workspace: $rel"
            }
            return target
        }

        when (name) {
            "read_file" -> {
                val f = safeResolve(arguments.getString("path"))
                require(f.exists() && f.isFile) { "File not found: ${arguments.getString("path")}" }
                f.readText()
            }
            "list_dir" -> {
                val dir = safeResolve(arguments.optString("path", ""))
                require(dir.exists() && dir.isDirectory) { "Directory not found" }
                dir.listFiles()?.sortedBy { it.name }?.joinToString("\n") {
                    if (it.isDirectory) "${it.name}/" else "${it.name} (${it.length()}B)"
                }.orEmpty()
            }
            "write_file" -> {
                val rel = arguments.getString("path")
                val content = arguments.getString("content")
                snapshots.create("mcp-write")
                writeBatchDirect(workspaceDir, listOf(rel to content))
                "Wrote $rel (${content.length} chars)"
            }
            "search_code" -> {
                val query = arguments.getString("query")
                val matches = ArrayList<String>()
                workspaceDir.walkTopDown()
                    .onEnter { it.name !in setOf(".git", "build", ".gradle", ".snapshots") }
                    .filter { it.isFile && it.length() < 256_000 }
                    .forEach { file ->
                        val rel = file.relativeTo(workspaceDir).path
                        file.readLines().forEachIndexed { idx, line ->
                            if (line.contains(query, ignoreCase = true) && matches.size < 40) {
                                matches += "$rel:${idx + 1}: ${line.trim().take(100)}"
                            }
                        }
                    }
                if (matches.isEmpty()) "No matches for '$query'" else matches.joinToString("\n")
            }
            "snapshot_create" -> {
                val snap = snapshots.create(arguments.optString("label", "mcp"))
                "Snapshot ${snap.id} (${snap.fileCount} files)"
            }
            "verify_project" -> {
                val proj = safeResolve(arguments.optString("project", ""))
                val res = OfflineBuildVerifier.verifyAndPackage(proj)
                if (res.success) "PASS (${res.checkedFiles} files verified)" else "FAIL: ${res.error?.summary}"
            }
            else -> error("Unknown offline MCP tool: $name")
        }
    }
}
