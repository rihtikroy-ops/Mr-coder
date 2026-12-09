package com.example.ui.chat

import android.app.Application
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.MrCoderApp
import com.example.agent.AgentOrchestrator
import com.example.agent.ChatEvent
import com.example.agent.DiffKind
import com.example.agent.PendingBatch
import com.example.data.AppSettings
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CoralRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.Obsidian
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ChatUiState(
    val events: List<ChatEvent> = listOf(
        ChatEvent(
            DiffKind.ASSISTANT,
            "Mr Coder Offline Agent Ready",
            "Works 100% offline with RepoMap (Personalized PageRank), Kotlin/Compose code synthesis, Snapshot checkpoints, and multi-stage static build verification.\n\nSend a prompt below or tap Verify & Package.",
        )
    ),
    val pendingBatch: PendingBatch? = null,
    val busy: Boolean = false,
    val lastArtifact: File? = null,
    val activeProjectName: String = "default-app",
    val serverOnline: Boolean = false,
)

class ChatViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as MrCoderApp).container
    private val orchestrator = AgentOrchestrator(container)

    val settings: StateFlow<AppSettings> = container.settings.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _ui = MutableStateFlow(ChatUiState())
    val ui: StateFlow<ChatUiState> = _ui

    init {
        refreshProjectStatus()
    }

    fun refreshProjectStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            val proj = container.workspace.activeProject()
            container.llamaServer.baseUrl = settings.value.llamaBaseUrl
            val online = container.llamaServer.isReachable()
            _ui.value = _ui.value.copy(
                activeProjectName = proj.name,
                serverOnline = online,
            )
        }
    }

    private fun appendEvent(event: ChatEvent) {
        _ui.value = _ui.value.copy(events = _ui.value.events + event)
    }

    fun send(prompt: String, onWorkspaceChanged: () -> Unit = {}) {
        val clean = prompt.trim()
        if (clean.isEmpty() || _ui.value.busy) return

        viewModelScope.launch {
            _ui.value = _ui.value.copy(busy = true, pendingBatch = null)
            appendEvent(ChatEvent(DiffKind.USER, "Task • ${_ui.value.activeProjectName}", clean))
            val projectDir = withContext(Dispatchers.IO) { container.workspace.activeProject() }
            val batch = orchestrator.planAndGenerate(clean, projectDir, settings.value) { ev ->
                appendEvent(ev)
            }
            if (batch == null && (clean.contains("verify", true) || clean.contains("fix", true) || clean.contains("build", true))) {
                val artifact = orchestrator.buildAndRepair(projectDir, settings.value) { ev ->
                    appendEvent(ev)
                }
                _ui.value = _ui.value.copy(lastArtifact = artifact)
                onWorkspaceChanged()
            }
            _ui.value = _ui.value.copy(pendingBatch = batch, busy = false)
        }
    }

    fun approveAndBuild(buildAfter: Boolean = true, onWorkspaceChanged: () -> Unit = {}) {
        val batch = _ui.value.pendingBatch ?: return
        if (_ui.value.busy) return

        viewModelScope.launch {
            _ui.value = _ui.value.copy(busy = true, pendingBatch = null)
            val projectDir = withContext(Dispatchers.IO) { container.workspace.activeProject() }
            orchestrator.applyBatch(batch, projectDir) { ev -> appendEvent(ev) }
            var artifact = _ui.value.lastArtifact
            if (buildAfter) {
                artifact = orchestrator.buildAndRepair(projectDir, settings.value) { ev -> appendEvent(ev) }
            }
            _ui.value = _ui.value.copy(busy = false, lastArtifact = artifact)
            onWorkspaceChanged()
        }
    }

    fun rejectPending() {
        if (_ui.value.pendingBatch == null) return
        _ui.value = _ui.value.copy(pendingBatch = null)
        appendEvent(ChatEvent(DiffKind.TOOL, "Patch Rejected", "No files were modified."))
    }

    fun buildOnly(onWorkspaceChanged: () -> Unit = {}) {
        if (_ui.value.busy) return
        viewModelScope.launch {
            _ui.value = _ui.value.copy(busy = true)
            val projectDir = withContext(Dispatchers.IO) { container.workspace.activeProject() }
            val artifact = orchestrator.buildAndRepair(projectDir, settings.value) { ev -> appendEvent(ev) }
            _ui.value = _ui.value.copy(busy = false, lastArtifact = artifact)
            onWorkspaceChanged()
        }
    }

    fun undoLast(onWorkspaceChanged: () -> Unit = {}) {
        if (_ui.value.busy) return
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) { container.snapshots.undoLast() }
            if (restored) {
                appendEvent(ChatEvent(DiffKind.TOOL, "Undo Complete", "Restored workspace to previous snapshot checkpoint."))
                onWorkspaceChanged()
            } else {
                appendEvent(ChatEvent(DiffKind.ERROR, "Nothing to Undo", "No prior batch snapshot found yet."))
            }
        }
    }

    fun clearChat() {
        _ui.value = _ui.value.copy(
            events = listOf(
                ChatEvent(
                    DiffKind.ASSISTANT,
                    "Session Cleared",
                    "Ready for your next offline coding task on ${_ui.value.activeProjectName}.",
                )
            ),
            pendingBatch = null,
        )
    }

    fun setRetries(retries: Int) {
        viewModelScope.launch { container.settings.setMaxRetries(retries) }
    }
}

private fun kindColor(kind: DiffKind): Color = when (kind) {
    DiffKind.USER -> NeonCyan
    DiffKind.PLAN -> VioletAccent
    DiffKind.TOOL -> TextSecondary
    DiffKind.DIFF -> NeonGreen
    DiffKind.ASSISTANT -> NeonCyan
    DiffKind.BUILD -> NeonGreen
    DiffKind.ERROR -> CoralRed
}

@Composable
fun ChatScreen(
    vm: ChatViewModel,
    onWorkspaceChanged: () -> Unit,
) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var prompt by remember { mutableStateOf("") }
    var previewFile by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val src = state.lastArtifact
        if (uri != null && src != null && src.exists()) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    src.inputStream().use { it.copyTo(out) }
                }
                Toast.makeText(context, "Exported ${src.name}", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Export failed: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        vm.refreshProjectStatus()
    }

    LaunchedEffect(state.events.size) {
        if (state.events.isNotEmpty()) {
            listState.animateScrollToItem(state.events.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        // Status & Quick Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = ObsidianElevated,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, ObsidianBorder),
            ) {
                Text(
                    text = "${state.activeProjectName} • ${if (state.serverOnline) "llama-server" else "Offline Engine"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.serverOnline) NeonGreen else NeonCyan,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            AssistChip(
                onClick = { vm.buildOnly(onWorkspaceChanged) },
                enabled = !state.busy,
                label = { Text("Verify & Build") },
                leadingIcon = { Icon(Icons.Filled.Build, contentDescription = "Verify and build", modifier = Modifier.size(16.dp)) },
                colors = AssistChipDefaults.assistChipColors(labelColor = NeonGreen),
                modifier = Modifier.testTag("chat_verify_build_button"),
            )
            AssistChip(
                onClick = { vm.undoLast(onWorkspaceChanged) },
                enabled = !state.busy,
                label = { Text("Undo Batch") },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo last batch", modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("chat_undo_button"),
            )
            AssistChip(
                onClick = { vm.clearChat() },
                enabled = !state.busy,
                label = { Text("Clear") },
                leadingIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear chat", modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("chat_clear_button"),
            )
        }

        // Repair Retry Slider
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Auto-Repair Retries: ${settings.maxRepairRetries}",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                modifier = Modifier.width(168.dp),
            )
            Slider(
                value = settings.maxRepairRetries.toFloat(),
                onValueChange = { vm.setRetries(it.toInt()) },
                valueRange = 3f..5f,
                steps = 1,
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_retries_slider"),
            )
        }

        // Quick Offline Task Prompts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                "Add a stopwatch screen",
                "Create a todo task screen",
                "Add settings screen",
                "Verify and fix errors",
            ).forEach { chipPrompt ->
                AssistChip(
                    onClick = { prompt = chipPrompt },
                    label = { Text(chipPrompt, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }

        // Events Feed
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.events) { ev ->
                val accent = kindColor(ev.kind)
                Card(
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "${ev.kind.name} • ${ev.title}",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = ev.body,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = TextPrimary,
                        )
                    }
                }
            }
        }

        // Pending Approval Batch Card
        AnimatedVisibility(visible = state.pendingBatch != null) {
            val batch = state.pendingBatch
            if (batch != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ObsidianElevated),
                    border = BorderStroke(1.5.dp, NeonGreen),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .testTag("chat_approval_card"),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Approve ${batch.files.size} Generated File(s)?",
                            style = MaterialTheme.typography.titleSmall,
                            color = NeonGreen,
                        )
                        Text(
                            text = batch.originNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            batch.files.keys.forEach { path ->
                                AssistChip(
                                    onClick = { previewFile = if (previewFile == path) null else path },
                                    label = { Text(path.substringAfterLast('/')) },
                                )
                            }
                        }
                        if (previewFile != null && batch.files.containsKey(previewFile)) {
                            Surface(
                                color = Obsidian,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 140.dp)
                                    .padding(vertical = 6.dp),
                            ) {
                                Text(
                                    text = batch.files[previewFile].orEmpty().take(1500),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = TextPrimary,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .verticalScroll(rememberScrollState()),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { vm.approveAndBuild(buildAfter = true, onWorkspaceChanged = onWorkspaceChanged) },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = Obsidian),
                                modifier = Modifier.testTag("chat_approve_build_button"),
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = "Approve and build", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Approve & Build")
                            }
                            OutlinedButton(
                                onClick = { vm.approveAndBuild(buildAfter = false, onWorkspaceChanged = onWorkspaceChanged) },
                                modifier = Modifier.testTag("chat_approve_only_button"),
                            ) {
                                Text("Apply")
                            }
                            OutlinedButton(
                                onClick = { vm.rejectPending() },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralRed),
                                modifier = Modifier.testTag("chat_reject_button"),
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Reject patch", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        // Verified Artifact Export Bar
        val artifact = state.lastArtifact
        if (artifact != null && artifact.exists()) {
            Surface(
                color = ObsidianElevated,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, AmberGlow.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${artifact.name} (${artifact.length() / 1024} KB)",
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberGlow,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { exportZipLauncher.launch(artifact.name) },
                        modifier = Modifier.testTag("chat_export_bundle_button"),
                    ) {
                        Icon(Icons.Filled.FileDownload, contentDescription = "Save bundle", tint = NeonGreen)
                    }
                    IconButton(
                        onClick = {
                            runCatching {
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", artifact)
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/zip"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(share, "Share Verified Bundle"))
                            }.onFailure {
                                Toast.makeText(context, "Share unavailable: ${it.message}", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.testTag("chat_share_bundle_button"),
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Share bundle", tint = NeonCyan)
                    }
                }
            }
        }

        // Prompt Input Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                placeholder = { Text("Describe a screen, feature, or build fix...") },
                maxLines = 3,
                enabled = !state.busy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_prompt_input"),
            )
            Button(
                onClick = {
                    val text = prompt
                    prompt = ""
                    vm.send(text, onWorkspaceChanged)
                },
                enabled = !state.busy && prompt.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = Obsidian),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("chat_send_button"),
            ) {
                if (state.busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Obsidian)
                } else {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send prompt")
                }
            }
        }
    }
}
