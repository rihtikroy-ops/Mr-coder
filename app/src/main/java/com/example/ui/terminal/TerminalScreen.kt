package com.example.ui.terminal

import android.os.StatFs
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.AppContainer
import com.example.buildengine.OfflineBuildVerifier
import com.example.llama.RamGuard
import com.example.repomap.RepoMapBuilder
import com.example.ui.theme.CoralRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.Obsidian
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

private data class TermEntry(
    val command: String,
    val output: String,
    val exitCode: Int,
)

@Composable
fun TerminalScreen(
    container: AppContainer,
    onWorkspaceChanged: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var cwd by remember { mutableStateOf(container.workspace.activeProject()) }

    val history = remember {
        mutableStateListOf(
            TermEntry(
                command = "init",
                output = "Mr Coder Offline Terminal ready in ${cwd.name}.\nType 'help' for built-in offline commands (ls, cd, cat, grep, tree, repomap, verify, snapshots, free, df) or shell utilities.",
                exitCode = 0,
            )
        )
    }

    LaunchedEffect(history.size) {
        if (history.isNotEmpty()) listState.animateScrollToItem(history.lastIndex)
    }

    fun isForbidden(cmd: String): Boolean {
        val low = cmd.lowercase()
        return low.contains("rm -rf /") || low.contains("mkfs") || low.contains("dd if=") || low.contains(":(){")
    }

    fun executeCommand(rawCmd: String) {
        val cmd = rawCmd.trim()
        if (cmd.isEmpty() || busy) return
        if (cmd == "clear") {
            history.clear()
            return
        }
        if (isForbidden(cmd)) {
            history += TermEntry(cmd, "Refused: destructive system pattern blocked.", 126)
            return
        }

        busy = true
        scope.launch(Dispatchers.IO) {
            val (out, code) = runOfflineCommand(container, cwd, cmd) { newDir ->
                cwd = newDir
            }
            withContext(Dispatchers.Main) {
                history += TermEntry(cmd, out.ifBlank { "(ok)" }, code)
                busy = false
                if (cmd.startsWith("touch ") || cmd.startsWith("mkdir ") || cmd.startsWith("rm ") || cmd.startsWith("verify")) {
                    onWorkspaceChanged()
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = "cwd: ${cwd.relativeToOrSelf(container.workspaceDir).path.ifBlank { "." }}",
            style = MaterialTheme.typography.labelMedium,
            color = NeonCyan,
            modifier = Modifier.padding(bottom = 4.dp),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("help", "ls", "tree", "repomap", "verify", "free", "df", "snapshots", "uname -a", "clear").forEach { quick ->
                AssistChip(
                    onClick = { executeCommand(quick) },
                    label = { Text(quick, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(history) { item ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    border = BorderStroke(1.dp, if (item.exitCode == 0) ObsidianBorder else CoralRed.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "$ ${item.command}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = NeonGreen,
                            )
                            Text(
                                text = "exit ${item.exitCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.exitCode == 0) TextSecondary else CoralRed,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = item.output,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = TextPrimary,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Enter command (e.g. repomap, verify, ls)...") },
                singleLine = true,
                enabled = !busy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("terminal_command_input"),
            )
            Button(
                onClick = {
                    val cmd = input
                    input = ""
                    executeCommand(cmd)
                },
                enabled = !busy && input.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = Obsidian),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("terminal_run_button"),
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Obsidian)
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Run command")
                }
            }
        }
    }
}

private fun runOfflineCommand(
    container: AppContainer,
    cwd: File,
    cmd: String,
    updateCwd: (File) -> Unit,
): Pair<String, Int> {
    val parts = cmd.split(Regex("\\s+")).filter { it.isNotBlank() }
    if (parts.isEmpty()) return "" to 0
    val verb = parts[0]
    val arg = parts.drop(1).joinToString(" ")

    fun resolveInWorkspace(rel: String): File? {
        if (rel.isBlank()) return cwd
        val candidate = if (rel == "..") cwd.parentFile ?: cwd else File(cwd, rel)
        val rootCanon = container.workspaceDir.canonicalPath
        val candCanon = candidate.canonicalPath
        return if (candCanon == rootCanon || candCanon.startsWith(rootCanon + File.separator)) candidate else null
    }

    return when (verb) {
        "help" -> """
            Built-in Offline IDE Commands:
              ls [dir]         List directory contents
              cd <dir>         Change directory inside workspace
              pwd              Print working directory
              tree             Show project file tree
              cat <file>       Print file contents
              head <file>      Print first 25 lines
              wc <file>        Count lines, words, bytes
              grep <query>     Search text across project files
              find <pattern>   Find files matching name
              mkdir <dir>      Create directory
              touch <file>     Create empty file
              rm <file>        Delete file (creates snapshot first)
              repomap          Run RepoMap PageRank analyzer on project
              verify           Run OfflineBuildVerifier & bundle ZIP
              snapshots        List workspace checkpoints
              free             Show live RAM from /proc/meminfo
              df               Show app storage free space
              clear            Clear terminal output
        """.trimIndent() to 0

        "pwd" -> cwd.absolutePath to 0

        "cd" -> {
            val target = if (arg.isBlank()) container.workspace.activeProject() else resolveInWorkspace(arg)
            if (target != null && target.exists() && target.isDirectory) {
                updateCwd(target)
                "cd -> ${target.relativeToOrSelf(container.workspaceDir).path.ifBlank { "." }}" to 0
            } else {
                "cd: directory not found or outside workspace: $arg" to 1
            }
        }

        "ls" -> {
            val target = resolveInWorkspace(arg)
            if (target == null || !target.exists()) return "ls: no such path: $arg" to 1
            val list = target.listFiles()?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name }).orEmpty()
            list.joinToString("\n") { f ->
                if (f.isDirectory) "${f.name}/" else "${f.name.padEnd(28)} ${f.length()} B"
            }.ifBlank { "(empty)" } to 0
        }

        "tree" -> {
            val out = StringBuilder()
            cwd.walkTopDown()
                .onEnter { it.name !in setOf(".git", ".gradle", "build", ".snapshots") }
                .take(120)
                .forEach { f ->
                    val rel = f.relativeTo(cwd).path
                    if (rel.isNotEmpty()) out.append(rel).append(if (f.isDirectory) "/" else "").append('\n')
                }
            out.toString().trimEnd() to 0
        }

        "cat", "head" -> {
            if (arg.isBlank()) return "$verb: missing file path" to 1
            val f = resolveInWorkspace(arg)
            if (f == null || !f.exists() || !f.isFile) return "$verb: file not found: $arg" to 1
            val lines = f.readLines()
            val shown = if (verb == "head") lines.take(25) else lines.take(200)
            shown.joinToString("\n") to 0
        }

        "wc" -> {
            val f = resolveInWorkspace(arg)
            if (f == null || !f.exists() || !f.isFile) return "wc: file not found: $arg" to 1
            val text = f.readText()
            val lines = text.lines().size
            val words = text.split(Regex("\\s+")).count { it.isNotBlank() }
            "$lines lines  $words words  ${f.length()} bytes  ${f.name}" to 0
        }

        "grep" -> {
            if (arg.isBlank()) return "grep: missing search query" to 1
            val hits = ArrayList<String>()
            cwd.walkTopDown()
                .onEnter { it.name !in setOf(".git", ".gradle", "build") }
                .filter { it.isFile && it.length() < 256_000 }
                .forEach { f ->
                    val rel = f.relativeTo(cwd).path
                    f.readLines().forEachIndexed { idx, line ->
                        if (line.contains(arg, ignoreCase = true) && hits.size < 50) {
                            hits += "$rel:${idx + 1}: ${line.trim()}"
                        }
                    }
                }
            (if (hits.isEmpty()) "(no matches)" else hits.joinToString("\n")) to 0
        }

        "find" -> {
            val hits = cwd.walkTopDown()
                .onEnter { it.name !in setOf(".git", ".gradle", "build") }
                .filter { arg.isBlank() || it.name.contains(arg, ignoreCase = true) }
                .take(60)
                .map { it.relativeTo(cwd).path }
                .filter { it.isNotEmpty() }
                .toList()
            hits.joinToString("\n").ifBlank { "(none)" } to 0
        }

        "mkdir" -> {
            val target = resolveInWorkspace(arg) ?: return "mkdir: invalid path" to 1
            if (target.mkdirs() || target.exists()) "created ${target.name}" to 0 else "mkdir failed" to 1
        }

        "touch" -> {
            val target = resolveInWorkspace(arg) ?: return "touch: invalid path" to 1
            target.parentFile?.mkdirs()
            if (!target.exists()) target.createNewFile()
            "touched ${target.name}" to 0
        }

        "rm" -> {
            val target = resolveInWorkspace(arg) ?: return "rm: invalid path" to 1
            if (!target.exists()) return "rm: not found: $arg" to 1
            container.snapshots.create("term-rm-${target.name}")
            if (target.deleteRecursively()) "deleted ${target.name} (snapshot saved)" to 0 else "rm failed" to 1
        }

        "repomap" -> {
            val map = RepoMapBuilder.buildMap(cwd, maxTokens = 1600)
            map to 0
        }

        "verify" -> {
            val res = OfflineBuildVerifier.verifyAndPackage(cwd)
            res.log to if (res.success) 0 else 1
        }

        "snapshots" -> {
            val list = container.snapshots.list()
            if (list.isEmpty()) "(no snapshots)" to 0
            else list.joinToString("\n") { "${it.id} (${it.fileCount} files)" } to 0
        }

        "free" -> {
            val ram = RamGuard.readStatus()
            "MemTotal: ${ram.totalMB()} MB\nMemAvailable: ${ram.availableMB()} MB\nUsed: ${ram.usedPercent()}%\nProfile: ${RamGuard.clusterProfile()}" to 0
        }

        "df" -> {
            val stat = StatFs(container.filesDir.absolutePath)
            val freeMB = stat.availableBytes / (1024L * 1024L)
            val totalMB = stat.totalBytes / (1024L * 1024L)
            "App Storage: $freeMB MB free / $totalMB MB total" to 0
        }

        "echo" -> arg to 0

        else -> runSystemShellWithTimeout(cwd, cmd)
    }
}

private fun runSystemShellWithTimeout(cwd: File, cmd: String): Pair<String, Int> = runCatching {
    val proc = ProcessBuilder("/system/bin/sh", "-c", cmd)
        .directory(cwd)
        .redirectErrorStream(true)
        .start()
    val finished = proc.waitFor(5, TimeUnit.SECONDS)
    if (!finished) {
        proc.destroyForcibly()
        "Command timed out after 5s" to 124
    } else {
        val out = proc.inputStream.bufferedReader().use { it.readText() }.take(8000)
        out to proc.exitValue()
    }
}.getOrElse { e ->
    "Shell error: ${e.message}" to 1
}
