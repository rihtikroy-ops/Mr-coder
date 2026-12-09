package com.example.ui.models

import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppContainer
import com.example.data.AppSettings
import com.example.llama.ModelCatalog
import com.example.llama.ModelEntry
import com.example.llama.ModelStore
import com.example.llama.RamGuard
import com.example.llama.ThreadMode
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CoralRed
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

@Composable
fun ModelsScreen(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())

    var ram by remember { mutableStateOf(RamGuard.readStatus()) }
    var installed by remember { mutableStateOf<List<ModelStore.InstalledModel>>(emptyList()) }
    var activeOp by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }

    fun refresh() {
        ram = RamGuard.readStatus()
        installed = container.modelStore.listInstalled()
    }

    LaunchedEffect(Unit) { refresh() }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                var displayName = "imported-model.gguf"
                var totalSize = -1L
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                        if (sizeIdx >= 0) totalSize = cursor.getLong(sizeIdx)
                    }
                }
                withContext(Dispatchers.Main) {
                    activeOp = "Importing $displayName..."
                    progress = 0f
                }
                val res = context.contentResolver.openInputStream(uri)?.use { stream ->
                    container.modelStore.importGguf(stream, displayName, totalSize) { copied, total ->
                        val frac = if (total > 0) (copied.toFloat() / total).coerceIn(0f, 1f) else 0f
                        scope.launch(Dispatchers.Main) { progress = frac }
                    }
                } ?: Result.failure(IllegalStateException("Could not open selected file"))

                withContext(Dispatchers.Main) {
                    activeOp = null
                    refresh()
                    res.onSuccess {
                        Toast.makeText(context, "Imported ${it.name}", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, "Import failed: ${it.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    fun startDownload(entry: ModelEntry) {
        if (activeOp != null) return
        scope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                activeOp = "Downloading ${entry.displayName}..."
                progress = 0f
            }
            val res = container.modelStore.download(entry) { done, total ->
                val frac = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
                scope.launch(Dispatchers.Main) { progress = frac }
            }
            withContext(Dispatchers.Main) {
                activeOp = null
                refresh()
                res.onSuccess {
                    Toast.makeText(context, "Downloaded ${it.name}", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "Download failed (resumable): ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // RAM Guard Card
        item {
            val recommended = RamGuard.recommendMode(ram)
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianElevated),
                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Memory, contentDescription = null, tint = NeonCyan)
                        Text("Hardware RAM Guard", style = MaterialTheme.typography.titleMedium, color = NeonCyan)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${ram.availableMB()} MB free / ${ram.totalMB()} MB total (${ram.usedPercent()}% used) • ${RamGuard.clusterProfile()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { ram.usedPercent() / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (ram.usedPercent() > 85) CoralRed else NeonGreen,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Thread Mode (Recommended: ${recommended.label})",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ThreadMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.threadMode == mode,
                                onClick = { scope.launch { container.settings.setThreadMode(mode) } },
                                label = { Text("${mode.label} (${mode.threadsHint}T)") },
                            )
                        }
                    }
                }
            }
        }

        // Offline GGUF Import + Active Progress
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Offline Model Storage (GGUF)", style = MaterialTheme.typography.titleSmall, color = NeonGreen)
                    Text(
                        "Import local .gguf weights directly from device storage with SHA-256 verification, or connect llama-server in Setup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { importLauncher.launch(arrayOf("*/*")) },
                            enabled = activeOp == null,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = Obsidian),
                            modifier = Modifier.testTag("models_import_gguf_button"),
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Import .gguf")
                        }
                        OutlinedButton(onClick = {
                            val removed = container.modelStore.cleanStaleParts()
                            refresh()
                            Toast.makeText(context, "Cleaned $removed partial file(s)", Toast.LENGTH_SHORT).show()
                        }) { Text("Clean Parts") }
                    }
                    activeOp?.let { label ->
                        Text(label, style = MaterialTheme.typography.labelMedium, color = AmberGlow)
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = NeonCyan)
                    }
                }
            }
        }

        // Installed Models
        item {
            Text(
                text = "Installed Models (${installed.size})",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
            )
        }
        if (installed.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No .gguf files stored yet. Built-in Offline Code Synthesizer remains active even without GGUF weights.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        } else {
            items(installed, key = { it.name }) { model ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(model.name, style = MaterialTheme.typography.labelMedium, color = NeonGreen)
                                Text(
                                    "${model.sizeBytes / (1024 * 1024)} MB • sha256: ${model.sha256?.take(12) ?: "pending"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                            IconButton(onClick = {
                                container.modelStore.deleteInstalled(model.file)
                                refresh()
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete ${model.name}", tint = CoralRed)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { scope.launch { container.settings.setCoderModel(model.name) } }) {
                                Text(if (settings.coderModelId == model.name) "Coder ✓" else "Set Coder")
                            }
                            OutlinedButton(onClick = { scope.launch { container.settings.setPlannerModel(model.name) } }) {
                                Text(if (settings.plannerModelId == model.name) "Planner ✓" else "Set Planner")
                            }
                        }
                    }
                }
            }
        }

        // Catalog Entries
        item {
            Text(
                text = "Model Catalog (RAM-Guarded)",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        items(ModelCatalog.entries, key = { it.id }) { entry ->
            val verdict = RamGuard.check(entry.sizeBytes, ram)
            val isCoder = settings.coderModelId == entry.id
            val isPlanner = settings.plannerModelId == entry.id
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${entry.displayName} (${entry.quant})", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("${entry.sizeBytes / (1024L * 1024L)} MB", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                    }
                    Text(entry.notes, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text(
                        text = verdict.reason,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (verdict.canLoad) NeonGreen else AmberGlow,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { startDownload(entry) },
                            enabled = activeOp == null && (!entry.needsFlagshipRam || verdict.canLoad),
                            colors = ButtonDefaults.buttonColors(containerColor = ObsidianElevated, contentColor = NeonCyan),
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Download")
                        }
                        OutlinedButton(onClick = { scope.launch { container.settings.setCoderModel(entry.id) } }) {
                            Text(if (isCoder) "Coder ✓" else "Coder")
                        }
                        OutlinedButton(onClick = { scope.launch { container.settings.setPlannerModel(entry.id) } }) {
                            Text(if (isPlanner) "Planner ✓" else "Planner")
                        }
                    }
                }
            }
        }
    }
}
