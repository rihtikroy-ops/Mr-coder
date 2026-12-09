package com.example.ui.setup

import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppContainer
import com.example.data.AppSettings
import com.example.setup.StepState
import com.example.setup.StepStatus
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

private fun statusColor(status: StepStatus): Color = when (status) {
    StepStatus.COMPLETED, StepStatus.NO_REPAIR_REQUIRED -> NeonGreen
    StepStatus.RUNNING -> NeonCyan
    StepStatus.NEEDS_REPAIR -> AmberGlow
    StepStatus.FAILED -> CoralRed
    StepStatus.NOT_STARTED -> TextMuted
}

@Composable
fun SetupScreen(
    container: AppContainer,
    onOpenReportFile: (File) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val setup = container.setupEngine
    val stepStates by setup.states.collectAsStateWithLifecycle()
    val busyStep by setup.busyStep.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())

    var llamaUrl by remember { mutableStateOf(settings.llamaBaseUrl) }
    var bridgeUrl by remember { mutableStateOf(settings.bridgeBaseUrl) }
    var offlinePreferred by remember { mutableStateOf(settings.offlineEnginePreferred) }
    var autoSave by remember { mutableStateOf(settings.autoSaveEditor) }
    var fontSizeSp by remember { mutableIntStateOf(settings.editorFontSizeSp) }
    var logsText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(settings) {
        llamaUrl = settings.llamaBaseUrl
        bridgeUrl = settings.bridgeBaseUrl
        offlinePreferred = settings.offlineEnginePreferred
        autoSave = settings.autoSaveEditor
        fontSizeSp = settings.editorFontSizeSp
    }

    val completedCount = stepStates.count {
        it.status == StepStatus.COMPLETED || it.status == StepStatus.NO_REPAIR_REQUIRED
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                border = BorderStroke(1.dp, ObsidianBorder),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Offline Diagnostics & Setup",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Text(
                                text = "$completedCount / ${stepStates.size} checks completed offline",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (completedCount == stepStates.size && stepStates.isNotEmpty()) NeonGreen else NeonCyan,
                            )
                        }
                        if (busyStep != null) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = NeonCyan,
                                strokeWidth = 2.dp,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { setup.runAll(scope) },
                            enabled = busyStep == null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonGreen,
                                contentColor = Obsidian,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("setup_run_all_button"),
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Run all setup steps", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Run All Steps")
                        }

                        OutlinedButton(
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    val report = setup.exportDiagnosticsReport()
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(context, "Saved ${report.name}", Toast.LENGTH_SHORT).show()
                                        onOpenReportFile(report)
                                    }
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("setup_export_report_button"),
                        ) {
                            Icon(Icons.Filled.Assessment, contentDescription = "Export diagnostics report", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export Report")
                        }

                        OutlinedButton(
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    val text = setup.readAllLogs()
                                    withContext(Dispatchers.Main) { logsText = text }
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("setup_view_logs_button"),
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = "View setup logs", modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("View Logs")
                        }
                    }
                }
            }
        }

        // Settings & Endpoints Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                border = BorderStroke(1.dp, ObsidianBorder),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = "Runtime settings",
                            tint = NeonCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "IDE & Local Endpoint Settings",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                    }

                    OutlinedTextField(
                        value = llamaUrl,
                        onValueChange = { llamaUrl = it },
                        label = { Text("Optional local llama-server URL") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_llama_url_input"),
                    )

                    OutlinedTextField(
                        value = bridgeUrl,
                        onValueChange = { bridgeUrl = it },
                        label = { Text("Optional external MCP bridge URL") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_bridge_url_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Prefer Offline Synthesizer", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("Falls back automatically when llama-server is offline", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Switch(
                            checked = offlinePreferred,
                            onCheckedChange = { offlinePreferred = it },
                            modifier = Modifier.testTag("setup_offline_preferred_switch"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Save Editor", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("Persist open code buffer edits automatically", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Switch(
                            checked = autoSave,
                            onCheckedChange = { autoSave = it },
                            modifier = Modifier.testTag("setup_autosave_switch"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Editor Font Size: ${fontSizeSp}sp",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (fontSizeSp > 10) fontSizeSp-- },
                                modifier = Modifier.testTag("setup_font_minus"),
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "Decrease editor font size", tint = NeonCyan)
                            }
                            Text(
                                text = "$fontSizeSp",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = NeonGreen,
                            )
                            IconButton(
                                onClick = { if (fontSizeSp < 22) fontSizeSp++ },
                                modifier = Modifier.testTag("setup_font_plus"),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Increase editor font size", tint = NeonCyan)
                            }
                        }
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                container.settings.setEndpoints(llamaUrl, bridgeUrl)
                                container.settings.setOfflineEnginePreferred(offlinePreferred)
                                container.settings.setAutoSaveEditor(autoSave)
                                container.settings.setEditorFontSize(fontSizeSp)
                                container.llamaServer.baseUrl = llamaUrl.trim().trimEnd('/')
                                container.bridge.baseUrl = bridgeUrl.trim().trimEnd('/')
                                Toast.makeText(context, "Settings saved", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Obsidian),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("setup_save_settings_button"),
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = "Save IDE settings", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Settings")
                    }
                }
            }
        }

        items(stepStates, key = { it.step.number }) { item ->
            SetupStepCard(
                item = item,
                busy = busyStep != null,
                isRunningThis = busyStep == item.step.number || (busyStep == -1 && item.status == StepStatus.RUNNING),
                onRun = { setup.runStep(item.step, scope) },
            )
        }
    }

    logsText?.let { text ->
        AlertDialog(
            onDismissRequest = { logsText = null },
            title = { Text("Setup & Verification Logs") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = text.ifBlank { "No logs recorded yet." },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = TextPrimary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { logsText = null }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun SetupStepCard(
    item: StepState,
    busy: Boolean,
    isRunningThis: Boolean,
    onRun: () -> Unit,
) {
    val badgeColor = statusColor(item.status)
    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, if (isRunningThis) NeonCyan else ObsidianBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val icon = when (item.status) {
                        StepStatus.COMPLETED, StepStatus.NO_REPAIR_REQUIRED -> Icons.Filled.CheckCircle
                        StepStatus.NEEDS_REPAIR -> Icons.Filled.WarningAmber
                        StepStatus.FAILED -> Icons.Filled.ErrorOutline
                        else -> Icons.Filled.PlayArrow
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = item.status.label,
                        tint = badgeColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${item.step.number}. ${item.step.title}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                    )
                }

                Surface(
                    color = ObsidianElevated,
                    shape = MaterialTheme.shapes.extraSmall,
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
                ) {
                    Text(
                        text = item.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.step.explanation,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )

            if (item.detail.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.detail,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = TextPrimary,
                )
            }

            if (item.lastRunAt != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Last run: ${item.lastRunAt} (${item.durationMs} ms)",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onRun,
                enabled = !busy,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("setup_run_step_${item.step.number}"),
            ) {
                if (isRunningThis) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = NeonCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(item.step.buttonLabel)
            }
        }
    }
}
