package com.example.ui.files

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.AppContainer
import com.example.data.ProjectTemplate
import com.example.data.SnapshotManager
import com.example.data.WorkspaceStore
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CoralRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.Obsidian
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class TreeRow(
    val file: File,
    val depth: Int,
)

@Composable
fun FilesScreen(
    container: AppContainer,
    refreshKey: Int,
    onOpenFile: (File) -> Unit,
    onRefresh: () -> Unit,
    onBuildProject: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var projects by remember { mutableStateOf<List<File>>(emptyList()) }
    var activeProject by remember { mutableStateOf(container.workspace.activeProject()) }
    var rows by remember { mutableStateOf<List<TreeRow>>(emptyList()) }
    var tick by remember { mutableIntStateOf(0) }

    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var showSnapshotsDialog by remember { mutableStateOf(false) }

    val exportProjectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val res = runCatching {
                    val tmpDir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val zip = container.workspace.exportProjectZip(activeProject, tmpDir)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        zip.inputStream().use { it.copyTo(out) }
                    }
                    zip.name
                }
                withContext(Dispatchers.Main) {
                    res.onSuccess { name ->
                        Toast.makeText(context, "Exported $name", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    fun reload() {
        scope.launch(Dispatchers.IO) {
            container.workspace.ensureRoot()
            val projList = container.workspace.projects()
            val active = container.workspace.activeProject()
            val collected = ArrayList<TreeRow>()
            val ignored = setOf(".git", ".gradle", "build", ".snapshots")

            fun walk(dir: File, depth: Int) {
                if (depth > 4) return
                val children = dir.listFiles()?.sortedWith(
                    compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() }
                ).orEmpty()
                for (child in children) {
                    if (child.name in ignored) continue
                    collected += TreeRow(child, depth)
                    if (child.isDirectory) walk(child, depth + 1)
                }
            }
            walk(active, 0)
            withContext(Dispatchers.Main) {
                projects = projList
                activeProject = active
                rows = collected
            }
        }
    }

    LaunchedEffect(refreshKey, tick) { reload() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // Project Switcher Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            projects.forEach { proj ->
                FilterChip(
                    selected = proj.name == activeProject.name,
                    onClick = {
                        container.workspace.setActiveProject(proj)
                        tick++
                        onRefresh()
                    },
                    label = { Text(proj.name) },
                )
            }
            AssistChip(
                onClick = { showNewProjectDialog = true },
                label = { Text("+ Project") },
                modifier = Modifier.testTag("files_new_project_button"),
            )
        }

        // Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AssistChip(
                onClick = { showNewFileDialog = true },
                label = { Text("+ File") },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("files_new_file_button"),
            )
            AssistChip(
                onClick = { showNewFolderDialog = true },
                label = { Text("+ Folder") },
                leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("files_new_folder_button"),
            )
            AssistChip(
                onClick = { showSnapshotsDialog = true },
                label = { Text("Snapshots") },
                leadingIcon = { Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("files_snapshots_button"),
            )
            AssistChip(
                onClick = { showHistoryDialog = true },
                label = { Text("Builds") },
                leadingIcon = { Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("files_history_button"),
            )
            AssistChip(
                onClick = { exportProjectLauncher.launch("${activeProject.name}.zip") },
                label = { Text("Export ZIP") },
                leadingIcon = { Icon(Icons.Filled.Archive, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("files_export_zip_button"),
            )
            AssistChip(
                onClick = onBuildProject,
                label = { Text("Verify") },
                leadingIcon = { Icon(Icons.Filled.Build, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("files_verify_button"),
            )
        }

        // File Tree
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(rows, key = { it.file.absolutePath }) { row ->
                val f = row.file
                Card(
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = (row.depth * 14).dp)
                        .clickable {
                            if (f.isFile) onOpenFile(f)
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (f.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                            contentDescription = null,
                            tint = if (f.isDirectory) AmberGlow else NeonCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = f.name,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = TextPrimary,
                            )
                            if (f.isFile) {
                                Text(
                                    text = "${f.length()} B",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                        }
                        IconButton(
                            onClick = { renameTarget = f },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = "Rename ${f.name}", tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    container.snapshots.create("pre-delete-${f.name}")
                                    f.deleteRecursively()
                                    withContext(Dispatchers.Main) {
                                        tick++
                                        onRefresh()
                                        Toast.makeText(context, "Deleted ${f.name} (snapshot saved)", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete ${f.name}", tint = CoralRed, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    // New Project Dialog
    if (showNewProjectDialog) {
        var name by remember { mutableStateOf("") }
        var selectedTemplate by remember { mutableStateOf(ProjectTemplate.COMPOSE_APP) }
        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            title = { Text("Create Offline Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Project name (e.g. my-timer)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_project_name_input"),
                    )
                    Text("Template:", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    ProjectTemplate.entries.forEach { tmpl ->
                        Surface(
                            color = if (selectedTemplate == tmpl) ObsidianElevated else ObsidianCard,
                            border = BorderStroke(1.dp, if (selectedTemplate == tmpl) NeonGreen else ObsidianBorder),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth().clickable { selectedTemplate = tmpl },
                        ) {
                            Column(Modifier.padding(8.dp)) {
                                Text(tmpl.label, style = MaterialTheme.typography.labelMedium, color = NeonGreen)
                                Text(tmpl.description, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val created = container.workspace.createProject(name, selectedTemplate)
                        if (created != null) {
                            showNewProjectDialog = false
                            tick++
                            onRefresh()
                        } else {
                            Toast.makeText(context, "Enter a valid project name", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = Obsidian),
                    modifier = Modifier.testTag("confirm_create_project_button"),
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewProjectDialog = false }) { Text("Cancel") } },
        )
    }

    // New File Dialog
    if (showNewFileDialog) {
        var relPath by remember { mutableStateOf("app/src/main/java/NewFile.kt") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Create File") },
            text = {
                OutlinedTextField(
                    value = relPath,
                    onValueChange = { relPath = it },
                    label = { Text("Relative path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = container.workspace.resolveSafe(activeProject, relPath)
                    if (target != null) {
                        target.parentFile?.mkdirs()
                        if (!target.exists()) target.writeText("")
                        showNewFileDialog = false
                        tick++
                        onRefresh()
                        onOpenFile(target)
                    } else {
                        Toast.makeText(context, "Invalid path", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") } },
        )
    }

    // New Folder Dialog
    if (showNewFolderDialog) {
        var relPath by remember { mutableStateOf("app/src/main/res/layout") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Create Folder") },
            text = {
                OutlinedTextField(
                    value = relPath,
                    onValueChange = { relPath = it },
                    label = { Text("Relative folder path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = container.workspace.resolveSafe(activeProject, relPath)
                    if (target != null) {
                        target.mkdirs()
                        showNewFolderDialog = false
                        tick++
                        onRefresh()
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") } },
        )
    }

    // Rename Dialog
    renameTarget?.let { target ->
        var newName by remember(target) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename ${target.name}") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    val clean = File(newName.trim()).name
                    if (clean.isNotBlank()) {
                        val dest = File(target.parentFile, clean)
                        target.renameTo(dest)
                        renameTarget = null
                        tick++
                        onRefresh()
                    }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } },
        )
    }

    // Snapshots Dialog
    if (showSnapshotsDialog) {
        var snaps by remember { mutableStateOf<List<SnapshotManager.Snapshot>>(emptyList()) }
        LaunchedEffect(showSnapshotsDialog) {
            snaps = withContext(Dispatchers.IO) { container.snapshots.list() }
        }
        AlertDialog(
            onDismissRequest = { showSnapshotsDialog = false },
            title = { Text("Workspace Snapshots (${snaps.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                container.snapshots.create("manual-${activeProject.name}")
                                val updated = container.snapshots.list()
                                withContext(Dispatchers.Main) { snaps = updated }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Create Checkpoint Now") }
                    if (snaps.isEmpty()) {
                        Text("No snapshots recorded yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    } else {
                        LazyColumn(modifier = Modifier.height(220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(snaps, key = { it.id }) { s ->
                                Surface(
                                    color = ObsidianCard,
                                    border = BorderStroke(1.dp, ObsidianBorder),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(s.id, style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                                            Text("${s.fileCount} files", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                        }
                                        TextButton(onClick = {
                                            scope.launch(Dispatchers.IO) {
                                                val ok = container.snapshots.restore(s.id)
                                                withContext(Dispatchers.Main) {
                                                    showSnapshotsDialog = false
                                                    tick++
                                                    onRefresh()
                                                    Toast.makeText(
                                                        context,
                                                        if (ok) "Restored ${s.id}" else "Restore failed",
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                            }
                                        }) { Text("Restore", color = NeonGreen) }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSnapshotsDialog = false }) { Text("Close") } },
        )
    }

    // Build History Dialog
    if (showHistoryDialog) {
        var entries by remember { mutableStateOf<List<WorkspaceStore.BuildHistoryEntry>>(emptyList()) }
        LaunchedEffect(showHistoryDialog) {
            entries = withContext(Dispatchers.IO) { container.workspace.buildHistory() }
        }
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Build History") },
            text = {
                if (entries.isEmpty()) {
                    Text("No builds recorded yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                } else {
                    LazyColumn(modifier = Modifier.height(240.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(entries) { entry ->
                            Surface(
                                color = ObsidianCard,
                                border = BorderStroke(1.dp, if (entry.success) NeonGreen.copy(alpha = 0.4f) else CoralRed.copy(alpha = 0.4f)),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(8.dp)) {
                                    Text(
                                        text = "${if (entry.success) "PASS" else "FAIL"} • ${entry.project}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (entry.success) NeonGreen else CoralRed,
                                    )
                                    Text(entry.time, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    if (entry.artifact.isNotBlank()) {
                                        Text(entry.artifact.substringAfterLast('/'), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHistoryDialog = false }) { Text("Close") } },
        )
    }
}
