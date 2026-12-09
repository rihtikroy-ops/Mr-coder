package com.example.agent

import com.example.AppContainer
import com.example.buildengine.ErrorSanitizer
import com.example.buildengine.OfflineBuildVerifier
import com.example.data.AppSettings
import com.example.repomap.RepoMapBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class DiffKind { USER, PLAN, TOOL, DIFF, ASSISTANT, BUILD, ERROR }

data class ChatEvent(
    val kind: DiffKind,
    val title: String,
    val body: String,
)

data class PendingBatch(
    val files: LinkedHashMap<String, String>,
    val originNote: String,
)

/**
 * 4-phase offline-capable coding agent:
 *  Phase 1: RepoMap scan (Personalized PageRank) + Plan
 *  Phase 2/3: Multi-file patch generation -> PendingBatch approval card
 *  Phase 4: Snapshot + Atomic Apply + OfflineBuildVerifier + Auto-Repair loop (3-5 rounds)
 */
class AgentOrchestrator(private val container: AppContainer) {

    private val fileBlockRe = Regex("```file:([^\\s`]+)\\s*\\n(.*?)```", RegexOption.DOT_MATCHES_ALL)

    suspend fun planAndGenerate(
        prompt: String,
        projectDir: File,
        settings: AppSettings,
        onEvent: (ChatEvent) -> Unit,
    ): PendingBatch? = withContext(Dispatchers.IO) {
        container.llamaServer.baseUrl = settings.llamaBaseUrl
        container.bridge.baseUrl = settings.bridgeBaseUrl

        onEvent(
            ChatEvent(
                DiffKind.TOOL,
                "Phase 1 • Repository Map",
                "Scanning ${projectDir.name} (AST symbol extraction + Personalized PageRank)...",
            )
        )
        val edited = recentEditedFiles(projectDir)
        val index = RepoMapBuilder.buildIndex(projectDir, edited)
        val repoMap = RepoMapBuilder.renderMap(index, maxTokens = 2500)
        onEvent(
            ChatEvent(
                DiffKind.TOOL,
                "Repo Map Ready",
                "${index.files.size} files, ${index.totalSymbols} symbols indexed.\nTop ranked: ${
                    index.rankedFiles.take(5).joinToString(", ") { it.path }
                }",
            )
        )
        onEvent(ChatEvent(DiffKind.ASSISTANT, "Repo Map Context", repoMap.take(3500)))

        val serverUp = !settings.offlineEnginePreferred && container.llamaServer.isReachable() ||
            (container.llamaServer.isReachable())

        val planText: String = if (serverUp) {
            onEvent(ChatEvent(DiffKind.PLAN, "Phase 1 • Planner (llama-server)", "Generating architecture plan..."))
            container.llamaServer.chat(
                messages = listOf(
                    "system" to "You are the planner of an offline Android coding agent. Output a concise plan: files to create/edit, key APIs, risks.",
                    "user" to "Project map:\n$repoMap\n\nTask: $prompt",
                ),
                maxTokens = 1024,
            ).getOrElse { localPlan(prompt, index) }
        } else {
            localPlan(prompt, index)
        }
        onEvent(ChatEvent(DiffKind.PLAN, "Execution Plan", planText))

        if (serverUp) {
            onEvent(ChatEvent(DiffKind.TOOL, "Phase 3 • Coder (llama-server)", "Generating multi-file patches..."))
            val coderPrompt = buildString {
                append("Output ONLY file blocks in this exact format:\n")
                append("```file:relative/path/File.kt\n<full content>\n```\n\n")
                append("REPO MAP:\n").append(repoMap).append("\n\nPLAN:\n").append(planText).append("\n\nTASK:\n").append(prompt)
            }
            val reply = container.llamaServer.chat(
                messages = listOf(
                    "system" to "Generate complete files inside ```file:path blocks.",
                    "user" to coderPrompt,
                ),
                maxTokens = 3072,
            ).getOrNull()

            if (!reply.isNullOrBlank()) {
                val parsed = parseFileBlocks(reply)
                if (parsed.files.isNotEmpty()) {
                    onEvent(
                        ChatEvent(
                            DiffKind.DIFF,
                            "Phase 3 • ${parsed.files.size} File(s) Await Approval",
                            parsed.files.keys.joinToString("\n"),
                        )
                    )
                    return@withContext parsed
                }
            }
        }

        // Offline Local Code Synthesizer (always available 100% offline)
        onEvent(
            ChatEvent(
                DiffKind.TOOL,
                "Phase 3 • Offline Code Synthesizer",
                if (serverUp) "Fallback to built-in offline synthesizer..." else "Using built-in offline Kotlin/Compose synthesizer (no external server required).",
            )
        )
        val offlineBatch = synthesizeOfflineBatch(prompt, projectDir, index)
        if (offlineBatch.files.isEmpty()) {
            onEvent(
                ChatEvent(
                    DiffKind.ASSISTANT,
                    "No Changes Needed",
                    "Project looks complete or prompt was informational. Try a concrete request like 'Add a stopwatch screen', 'Create a SettingsScreen', 'Add dark card counter', or 'Verify and fix errors'.",
                )
            )
            return@withContext null
        }

        onEvent(
            ChatEvent(
                DiffKind.DIFF,
                "Phase 3 • ${offlineBatch.files.size} File(s) Await Approval",
                offlineBatch.files.entries.joinToString("\n") { (path, content) ->
                    "$path (${content.lines().size} lines)"
                },
            )
        )
        offlineBatch
    }

    fun parseFileBlocks(reply: String): PendingBatch {
        val files = LinkedHashMap<String, String>()
        fileBlockRe.findAll(reply).forEach { m ->
            val path = m.groupValues[1].trim().removePrefix("/")
            var content = m.groupValues[2]
            if (!content.endsWith("\n")) content += "\n"
            if (path.isNotBlank()) files[path] = content
        }
        return PendingBatch(files, "Generated by llama-server")
    }

    suspend fun applyBatch(
        batch: PendingBatch,
        projectDir: File,
        onEvent: (ChatEvent) -> Unit,
    ): Boolean = withContext(Dispatchers.IO) {
        val snapshot = container.snapshots.create("pre-batch-${projectDir.name}")
        onEvent(
            ChatEvent(
                DiffKind.TOOL,
                "Snapshot Saved",
                "Checkpoint: ${snapshot.id} (${snapshot.fileCount} files). One-tap Undo available.",
            )
        )
        val pairs = batch.files.entries.map { it.key to it.value }
        val written = if (container.bridge.isUp()) {
            val relPairs = pairs.map { (rel, content) ->
                projectDir.relativeTo(container.workspaceDir).path.replace('\\', '/').trimEnd('/') +
                    "/" + rel.removePrefix("/") to content
            }
            container.bridge.writeBatch(relPairs, snapshot = false).getOrElse {
                container.bridge.writeBatchDirect(projectDir, pairs)
            }
            pairs.map { it.first }
        } else {
            container.bridge.writeBatchDirect(projectDir, pairs)
        }
        onEvent(ChatEvent(DiffKind.DIFF, "Applied ${written.size} File(s)", written.joinToString("\n")))
        true
    }

    suspend fun buildAndRepair(
        projectDir: File,
        settings: AppSettings,
        onEvent: (ChatEvent) -> Unit,
    ): File? = withContext(Dispatchers.IO) {
        onEvent(
            ChatEvent(
                DiffKind.BUILD,
                "Phase 4 • Offline Build & Verifier",
                "Verifying Gradle config, AndroidManifest, XML resources, and Kotlin/Java syntax in ${projectDir.name}...",
            )
        )

        var result = OfflineBuildVerifier.verifyAndPackage(projectDir)
        var retries = 0

        while (!result.success && retries < settings.maxRepairRetries) {
            retries++
            val error = result.error ?: ErrorSanitizer.sanitize(result.log, projectDir)
            onEvent(
                ChatEvent(
                    DiffKind.ERROR,
                    "Verification Failed • Repair Round $retries/${settings.maxRepairRetries}",
                    error.toPromptText(),
                )
            )
            val fixed = repairOnce(error, projectDir, settings, onEvent)
            if (!fixed) {
                onEvent(
                    ChatEvent(
                        DiffKind.ERROR,
                        "Auto-Repair Stopped",
                        "Could not automatically resolve remaining issue. Inspect the file in Editor and re-verify.",
                    )
                )
                break
            }
            result = OfflineBuildVerifier.verifyAndPackage(projectDir)
        }

        if (result.success) {
            val stageSummary = result.stages.joinToString("\n") { s ->
                "✓ ${s.name}: ${s.detail} (${s.durationMs}ms)"
            }
            onEvent(
                ChatEvent(
                    DiffKind.BUILD,
                    "Build & Verification Passed (${result.checkedFiles} files)",
                    "$stageSummary\n\nBundle: ${result.artifactFile?.relativeTo(projectDir)?.path}",
                )
            )
        } else {
            onEvent(
                ChatEvent(
                    DiffKind.ERROR,
                    "Build Failed",
                    result.error?.toPromptText() ?: result.log.take(2000),
                )
            )
        }

        container.workspace.appendBuildHistory(
            project = projectDir.name,
            success = result.success,
            artifactPath = result.artifactFile?.absolutePath,
        )
        result.artifactFile
    }

    private suspend fun repairOnce(
        error: ErrorSanitizer.BuildError,
        projectDir: File,
        settings: AppSettings,
        onEvent: (ChatEvent) -> Unit,
    ): Boolean {
        if (container.llamaServer.isReachable()) {
            val repoMap = RepoMapBuilder.buildMap(projectDir, 2048, recentEditedFiles(projectDir))
            val prompt = "Fix this Android build error by outputting complete ```file:path blocks:\n\n${error.toPromptText()}\n\nREPO MAP:\n$repoMap"
            val reply = container.llamaServer.chat(
                messages = listOf("system" to "Output only ```file:path blocks with fixed files.", "user" to prompt),
                maxTokens = 2048,
            ).getOrNull()
            if (!reply.isNullOrBlank()) {
                val batch = parseFileBlocks(reply)
                if (batch.files.isNotEmpty()) {
                    return applyBatch(batch, projectDir, onEvent)
                }
            }
        }

        // Deterministic offline self-repair for common syntax/package/XML issues
        val repairs = LinkedHashMap<String, String>()
        val pkgName = detectPackageName(projectDir)

        for (line in error.lines) {
            val relPath = line.substringBefore(":").trim()
            val target = File(projectDir, relPath)
            if (!target.exists() || !target.isFile) continue
            var text = target.readText()
            var changed = false

            if (line.contains("missing package declaration") && relPath.endsWith(".kt")) {
                text = "package $pkgName\n\n$text"
                changed = true
            }
            if (line.contains("source file is empty") && relPath.endsWith(".kt")) {
                val cls = target.nameWithoutExtension
                text = "package $pkgName\n\n// Restored placeholder for $cls\nclass $cls\n"
                changed = true
            }
            if (line.contains("unclosed '{'") && relPath.endsWith(".kt")) {
                val opens = text.count { it == '{' }
                val closes = text.count { it == '}' }
                if (opens > closes) {
                    text = text.trimEnd() + "\n" + "}".repeat(opens - closes) + "\n"
                    changed = true
                }
            }
            if (line.contains("unclosed '('") && relPath.endsWith(".kt")) {
                val opens = text.count { it == '(' }
                val closes = text.count { it == ')' }
                if (opens > closes) {
                    text = text.trimEnd() + ")".repeat(opens - closes) + "\n"
                    changed = true
                }
            }
            if (line.contains("unclosed block comment")) {
                text = text.trimEnd() + "\n*/\n"
                changed = true
            }

            if (changed) repairs[relPath] = text
        }

        if (repairs.isEmpty()) return false
        onEvent(ChatEvent(DiffKind.TOOL, "Offline Auto-Repair Patch", repairs.keys.joinToString(", ")))
        return applyBatch(PendingBatch(repairs, "Offline self-repair"), projectDir, onEvent)
    }

    private fun synthesizeOfflineBatch(
        prompt: String,
        projectDir: File,
        index: RepoMapBuilder.RepoIndex,
    ): PendingBatch {
        val lower = prompt.lowercase()
        val files = LinkedHashMap<String, String>()
        val pkgName = detectPackageName(projectDir)
        val pkgPath = "app/src/main/java/" + pkgName.replace('.', '/')

        when {
            lower.contains("fix") || lower.contains("verify") || lower.contains("check") -> {
                // No synthetic files needed unless broken; buildAndRepair will inspect & fix
                return PendingBatch(files, "Verification requested")
            }
            lower.contains("stopwatch") || lower.contains("timer") -> {
                files["$pkgPath/TimerScreen.kt"] = """
                    package $pkgName

                    import androidx.compose.foundation.layout.*
                    import androidx.compose.material3.*
                    import androidx.compose.runtime.*
                    import androidx.compose.ui.Alignment
                    import androidx.compose.ui.Modifier
                    import androidx.compose.ui.unit.dp
                    import kotlinx.coroutines.delay

                    @Composable
                    fun TimerScreen() {
                        var seconds by remember { mutableIntStateOf(0) }
                        var running by remember { mutableStateOf(false) }

                        LaunchedEffect(running) {
                            while (running) {
                                delay(1000L)
                                seconds++
                            }
                        }

                        val mins = seconds / 60
                        val secs = seconds % 60
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "%02d:%02d".format(mins, secs),
                                style = MaterialTheme.typography.displayMedium,
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(onClick = { running = !running }) {
                                    Text(if (running) "Pause" else "Start")
                                }
                                OutlinedButton(onClick = { running = false; seconds = 0 }) {
                                    Text("Reset")
                                }
                            }
                        }
                    }
                """.trimIndent() + "\n"
            }
            lower.contains("todo") || lower.contains("task") || lower.contains("checklist") -> {
                files["$pkgPath/TodoScreen.kt"] = """
                    package $pkgName

                    import androidx.compose.foundation.layout.*
                    import androidx.compose.foundation.lazy.LazyColumn
                    import androidx.compose.foundation.lazy.items
                    import androidx.compose.material3.*
                    import androidx.compose.runtime.*
                    import androidx.compose.ui.Alignment
                    import androidx.compose.ui.Modifier
                    import androidx.compose.ui.unit.dp

                    data class TodoTask(val id: Long, val title: String, val done: Boolean = false)

                    @Composable
                    fun TodoScreen() {
                        var input by remember { mutableStateOf("") }
                        val tasks = remember { mutableStateListOf<TodoTask>() }

                        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = input,
                                    onValueChange = { input = it },
                                    label = { Text("Add task") },
                                    modifier = Modifier.weight(1f),
                                )
                                Button(onClick = {
                                    if (input.isNotBlank()) {
                                        tasks.add(0, TodoTask(System.currentTimeMillis(), input.trim()))
                                        input = ""
                                    }
                                }) { Text("Add") }
                            }
                            Spacer(Modifier.height(12.dp))
                            LazyColumn {
                                items(tasks, key = { it.id }) { task ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = task.done,
                                            onCheckedChange = { checked ->
                                                val idx = tasks.indexOfFirst { it.id == task.id }
                                                if (idx >= 0) tasks[idx] = task.copy(done = checked)
                                            },
                                        )
                                        Text(task.title, style = MaterialTheme.typography.bodyLarge)
                                    }
                                }
                            }
                        }
                    }
                """.trimIndent() + "\n"
            }
            lower.contains("setting") || lower.contains("profile") -> {
                files["$pkgPath/SettingsScreen.kt"] = """
                    package $pkgName

                    import androidx.compose.foundation.layout.*
                    import androidx.compose.material3.*
                    import androidx.compose.runtime.*
                    import androidx.compose.ui.Alignment
                    import androidx.compose.ui.Modifier
                    import androidx.compose.ui.unit.dp

                    @Composable
                    fun SettingsScreen() {
                        var darkMode by remember { mutableStateOf(true) }
                        var offlineCache by remember { mutableStateOf(true) }

                        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                            Text("App Preferences", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Dark Theme")
                                Switch(checked = darkMode, onCheckedChange = { darkMode = it })
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Offline Cache")
                                Switch(checked = offlineCache, onCheckedChange = { offlineCache = it })
                            }
                        }
                    }
                """.trimIndent() + "\n"
            }
            else -> {
                val classBase = extractComponentName(prompt)
                val safeTitle = prompt.trim().replace("\"", "'").take(60)
                files["$pkgPath/${classBase}.kt"] = """
                    package $pkgName

                    import androidx.compose.foundation.layout.*
                    import androidx.compose.material3.*
                    import androidx.compose.runtime.*
                    import androidx.compose.ui.Modifier
                    import androidx.compose.ui.unit.dp

                    /**
                     * Generated offline by Mr Coder for task:
                     * $safeTitle
                     */
                    @Composable
                    fun ${classBase}View() {
                        var active by remember { mutableStateOf(true) }
                        Card(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text("$classBase", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(6.dp))
                                Text("Offline feature scaffold: $safeTitle", style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(12.dp))
                                Button(onClick = { active = !active }) {
                                    Text(if (active) "Active" else "Paused")
                                }
                            }
                        }
                    }
                """.trimIndent() + "\n"
            }
        }
        return PendingBatch(files, "Offline Local Code Synthesizer (${index.files.size} context files)")
    }

    private fun extractComponentName(prompt: String): String {
        val words = prompt.replace(Regex("[^A-Za-z0-9 ]"), " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.length > 2 && it.lowercase() !in setOf("add", "create", "make", "build", "new", "the", "for", "with", "and", "app", "offline") }
            .take(2)
        if (words.isEmpty()) return "FeatureModule"
        return words.joinToString("") { w ->
            w.lowercase().replaceFirstChar { it.uppercaseChar() }
        } + "Feature"
    }

    private fun detectPackageName(projectDir: File): String {
        val firstKt = RepoMapBuilder.collectFiles(projectDir)
            .firstOrNull { it.extension == "kt" }
        if (firstKt != null) {
            val pkgLine = firstKt.readLines().firstOrNull { it.trim().startsWith("package ") }
            if (pkgLine != null) {
                return pkgLine.trim().removePrefix("package ").trim()
            }
        }
        val slug = projectDir.name.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "sample" }
        return "com.mrcoder.$slug"
    }

    private fun localPlan(prompt: String, index: RepoMapBuilder.RepoIndex): String = buildString {
        append("OFFLINE LOCAL PLAN (RepoMap-backed)\n")
        append("Task: ").append(prompt).append("\n")
        append("Indexed Files: ").append(index.files.size).append(" (").append(index.totalSymbols).append(" symbols)\n")
        if (index.rankedFiles.isNotEmpty()) {
            append("Context Priority:\n")
            index.rankedFiles.take(6).forEach { f ->
                val syms = f.symbols.take(4).joinToString(", ") { it.name }.ifBlank { "resources/config" }
                append(" • ").append(f.path).append(" -> ").append(syms).append("\n")
            }
        }
        append("Strategy: Generate typed Kotlin/Compose patch -> Snapshot checkpoint -> Apply -> Offline verification & packaging.")
    }

    private fun recentEditedFiles(projectDir: File): Set<String> {
        val cutoff = System.currentTimeMillis() - 60 * 60 * 1000
        return RepoMapBuilder.collectFiles(projectDir)
            .filter { it.lastModified() >= cutoff }
            .map { it.relativeTo(projectDir).path.replace('\\', '/') }
            .toSet()
    }
}
