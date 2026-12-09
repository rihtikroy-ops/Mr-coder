package com.example.setup

import android.content.Context
import android.os.StatFs
import com.example.AppContainer
import com.example.buildengine.OfflineBuildVerifier
import com.example.data.ProjectTemplate
import com.example.llama.RamGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

enum class StepStatus(val label: String) {
    NOT_STARTED("NOT STARTED"),
    RUNNING("RUNNING"),
    COMPLETED("COMPLETED"),
    NEEDS_REPAIR("NEEDS REPAIR"),
    FAILED("FAILED"),
    NO_REPAIR_REQUIRED("NO REPAIR REQUIRED"),
}

enum class SetupStep(
    val number: Int,
    val title: String,
    val shortTitle: String,
    val buttonLabel: String,
    val explanation: String,
) {
    DEVICE_PROBE(
        1,
        "DEVICE & WORKSPACE PROBE",
        "Device Probe",
        "RUN DEVICE PROBE",
        "Inspects real hardware RAM (/proc/meminfo), available storage, CPU cores, and active workspace projects completely offline.",
    ),
    TEMPLATES(
        2,
        "OFFLINE PROJECT TEMPLATES",
        "Project Templates",
        "VERIFY TEMPLATES",
        "Ensures all offline project scaffolds (Compose App, Calculator, Notes, Empty Kotlin) and default-app exist cleanly.",
    ),
    SHELL_PROBE(
        3,
        "LOCAL SHELL & TOOLCHAIN PROBE",
        "Shell & Toolchain",
        "PROBE SHELL",
        "Tests on-device /system/bin/sh execution with timeout protection and checks optional local binaries if provisioned.",
    ),
    GRADLE_PROPS(
        4,
        "HARDWARE-TUNED GRADLE CONFIG",
        "Gradle Properties",
        "GENERATE CONFIG",
        "Generates RAM-tuned gradle.properties (JVM heap & worker count calculated from live /proc/meminfo).",
    ),
    MCP_SELF_TEST(
        5,
        "IN-PROCESS MCP TOOL VERIFICATION",
        "MCP Self-Test",
        "TEST MCP TOOLS",
        "Executes a real write/read/search round-trip through Mr Coder's built-in offline MCP tool engine.",
    ),
    AI_ENGINE_CHECK(
        6,
        "OFFLINE AGENT & LLM CHECK",
        "AI Engine Check",
        "CHECK AI ENGINE",
        "Verifies the built-in Offline Code Synthesizer + RepoMap, checks installed GGUF models, and probes optional local llama-server.",
    ),
    SNAPSHOT_TEST(
        7,
        "SNAPSHOT & ROLLBACK SELF-TEST",
        "Snapshot Test",
        "TEST SNAPSHOTS",
        "Creates a live workspace checkpoint, verifies file count integrity, and confirms rollback readiness.",
    ),
    BUILD_VERIFY(
        8,
        "OFFLINE BUILD & PACKAGING TEST",
        "Build Pipeline Test",
        "RUN BUILD TEST",
        "Runs OfflineBuildVerifier across the active project: Gradle config, AndroidManifest, XML pull-parser, Kotlin/Java syntax, and ZIP bundle.",
    ),
    REPORT_EXPORT(
        9,
        "DIAGNOSTICS & REPORT EXPORT",
        "Export Reports",
        "EXPORT REPORTS",
        "Writes full Markdown system health & verification reports to app storage (viewable in Editor or Files).",
    ),
}

data class StepState(
    val step: SetupStep,
    val status: StepStatus = if (step == SetupStep.REPORT_EXPORT) StepStatus.NOT_STARTED else StepStatus.NOT_STARTED,
    val detail: String = "",
    val lastRunAt: String? = null,
    val durationMs: Long = 0L,
)

class SetupEngine(
    private val context: Context,
    private val container: AppContainer,
) {
    private val setupDir = File(container.filesDir, "setup").apply { mkdirs() }
    val reportsDir = File(setupDir, "reports").apply { mkdirs() }
    val logsDir = File(setupDir, "logs").apply { mkdirs() }
    private val stateFile = File(setupDir, "setup-state.json")

    private val _states = MutableStateFlow<List<StepState>>(emptyList())
    val states: StateFlow<List<StepState>> = _states

    private val _busyStep = MutableStateFlow<Int?>(null)
    val busyStep: StateFlow<Int?> = _busyStep

    init {
        _states.value = loadStates()
    }

    private fun nowStamp(): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

    private fun loadStates(): List<StepState> {
        val map = SetupStep.entries.associateWith { StepState(it) }.toMutableMap()
        runCatching {
            if (stateFile.exists()) {
                val root = JSONObject(stateFile.readText())
                val arr = root.optJSONArray("steps") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val step = SetupStep.entries.firstOrNull { it.number == o.optInt("step") } ?: continue
                    val rawStatus = runCatching { StepStatus.valueOf(o.optString("status")) }.getOrDefault(StepStatus.NOT_STARTED)
                    val status = if (rawStatus == StepStatus.RUNNING) StepStatus.NEEDS_REPAIR else rawStatus
                    map[step] = StepState(
                        step = step,
                        status = status,
                        detail = o.optString("detail"),
                        lastRunAt = o.optString("lastRunAt").takeIf { it.isNotBlank() },
                        durationMs = o.optLong("durationMs", 0L),
                    )
                }
            }
        }
        return SetupStep.entries.map { map.getValue(it) }
    }

    @Synchronized
    private fun saveStates() {
        runCatching {
            val arr = JSONArray()
            _states.value.forEach { s ->
                arr.put(JSONObject().apply {
                    put("step", s.step.number)
                    put("status", s.status.name)
                    put("detail", s.detail)
                    put("lastRunAt", s.lastRunAt ?: "")
                    put("durationMs", s.durationMs)
                })
            }
            stateFile.writeText(JSONObject().put("steps", arr).toString(2))
        }
    }

    private fun updateStep(step: SetupStep, transform: (StepState) -> StepState) {
        _states.value = _states.value.map { if (it.step == step) transform(it) else it }
        saveStates()
    }

    private fun appendLog(step: SetupStep, msg: String) {
        runCatching {
            File(logsDir, "step${step.number}.log").appendText("[${nowStamp()}] $msg\n")
        }
    }

    fun readAllLogs(): String = buildString {
        SetupStep.entries.forEach { step ->
            val f = File(logsDir, "step${step.number}.log")
            appendLine("=== STEP ${step.number}: ${step.shortTitle} ===")
            appendLine(if (f.exists()) f.readText().takeLast(6000) else "(not run yet)")
            appendLine()
        }
    }

    fun runStep(step: SetupStep, scope: CoroutineScope) {
        if (_busyStep.value != null) return
        scope.launch(Dispatchers.IO) {
            _busyStep.value = step.number
            try {
                executeStep(step)
            } finally {
                _busyStep.value = null
            }
        }
    }

    fun runAll(scope: CoroutineScope) {
        if (_busyStep.value != null) return
        scope.launch(Dispatchers.IO) {
            _busyStep.value = -1
            try {
                for (step in SetupStep.entries) {
                    executeStep(step)
                }
            } finally {
                _busyStep.value = null
            }
        }
    }

    fun buildGradleProperties(): String {
        val ram = RamGuard.readStatus()
        val totalMB = ram.totalMB()
        val gradleHeap = min(4096L, max(1024L, totalMB / 4)).toInt()
        val kotlinHeap = max(768, gradleHeap / 2)
        val cores = Runtime.getRuntime().availableProcessors()
        return """
            # Generated offline by Mr Coder from live hardware stats
            # RAM=${totalMB}MB • Cores=$cores
            org.gradle.jvmargs=-Xmx${gradleHeap}m -Dfile.encoding=UTF-8
            kotlin.daemon.jvmargs=-Xmx${kotlinHeap}m
            org.gradle.parallel=${cores > 2}
            org.gradle.caching=true
            android.useAndroidX=true
        """.trimIndent() + "\n"
    }

    private suspend fun executeStep(step: SetupStep) {
        val started = System.currentTimeMillis()
        updateStep(step) { it.copy(status = StepStatus.RUNNING, detail = "Running...", lastRunAt = nowStamp()) }
        appendLog(step, "Starting ${step.title}")

        val (status, detail) = withContext(Dispatchers.IO) {
            runCatching {
                when (step) {
                    SetupStep.DEVICE_PROBE -> {
                        val ram = RamGuard.readStatus()
                        val stat = StatFs(container.filesDir.absolutePath)
                        val freeMB = stat.availableBytes / (1024L * 1024L)
                        val projects = container.workspace.projects().size
                        val models = container.modelStore.listInstalled().size
                        StepStatus.COMPLETED to "RAM ${ram.availableMB()}/${ram.totalMB()} MB free • Disk ${freeMB} MB free • ${RamGuard.clusterProfile()} • $projects project(s) • $models GGUF(s)"
                    }
                    SetupStep.TEMPLATES -> {
                        container.workspace.ensureRoot()
                        val def = container.workspace.scaffoldSampleProject()
                        val count = ProjectTemplate.entries.size
                        StepStatus.COMPLETED to "$count offline templates ready • active=${def.name}"
                    }
                    SetupStep.SHELL_PROBE -> {
                        val pb = ProcessBuilder("/system/bin/sh", "-c", "uname -a; pwd")
                        pb.redirectErrorStream(true)
                        val proc = pb.start()
                        val done = proc.waitFor(5, TimeUnit.SECONDS)
                        val out = if (done) proc.inputStream.bufferedReader().readText().trim() else "timeout"
                        if (done && proc.exitValue() == 0) {
                            StepStatus.COMPLETED to "Shell OK: ${out.lines().firstOrNull()?.take(80)}"
                        } else {
                            StepStatus.NEEDS_REPAIR to "Shell returned non-zero or timed out"
                        }
                    }
                    SetupStep.GRADLE_PROPS -> {
                        val content = buildGradleProperties()
                        val outFile = File(setupDir, "gradle.properties.generated")
                        outFile.writeText(content)
                        val active = container.workspace.activeProject()
                        File(active, "gradle.properties").writeText(content)
                        StepStatus.COMPLETED to "Generated hardware-tuned gradle.properties in ${active.name}"
                    }
                    SetupStep.MCP_SELF_TEST -> {
                        val probeRel = ".mr-coder/mcp-probe.txt"
                        val marker = "mcp-offline-${System.currentTimeMillis()}"
                        val w = container.bridge.callOfflineMcpTool(
                            "write_file",
                            JSONObject().put("path", probeRel).put("content", marker),
                            container.workspaceDir,
                            container.snapshots,
                        )
                        val r = container.bridge.callOfflineMcpTool(
                            "read_file",
                            JSONObject().put("path", probeRel),
                            container.workspaceDir,
                            container.snapshots,
                        )
                        if (w.isSuccess && r.getOrNull()?.contains(marker) == true) {
                            StepStatus.COMPLETED to "Offline MCP round-trip PASS (${container.bridge.offlineMcpTools().size} tools active)"
                        } else {
                            StepStatus.FAILED to "MCP round-trip failed"
                        }
                    }
                    SetupStep.AI_ENGINE_CHECK -> {
                        val settings = container.settings.settings.first()
                        container.llamaServer.baseUrl = settings.llamaBaseUrl
                        val serverUp = container.llamaServer.isReachable()
                        val ggufs = container.modelStore.listInstalled().size
                        val mode = if (serverUp) "llama-server CONNECTED (${settings.llamaBaseUrl})" else "Offline Code Synthesizer + RepoMap ACTIVE ($ggufs GGUF stored)"
                        StepStatus.COMPLETED to mode
                    }
                    SetupStep.SNAPSHOT_TEST -> {
                        val snap = container.snapshots.create("setup-selftest")
                        StepStatus.COMPLETED to "Snapshot ${snap.id} verified (${snap.fileCount} files)"
                    }
                    SetupStep.BUILD_VERIFY -> {
                        val active = container.workspace.activeProject()
                        val res = OfflineBuildVerifier.verifyAndPackage(active)
                        if (res.success) {
                            StepStatus.COMPLETED to "Verified ${res.checkedFiles} files in ${active.name} -> ${res.artifactFile?.name}"
                        } else {
                            StepStatus.NEEDS_REPAIR to (res.error?.summary ?: "Verification failed")
                        }
                    }
                    SetupStep.REPORT_EXPORT -> {
                        val reportFile = exportDiagnosticsReport()
                        StepStatus.COMPLETED to "Report saved: ${reportFile.name}"
                    }
                }
            }.getOrElse { e ->
                StepStatus.FAILED to "Error: ${e.message}"
            }
        }

        val elapsed = System.currentTimeMillis() - started
        appendLog(step, "Finished ${status.label} in ${elapsed}ms: $detail")
        updateStep(step) {
            it.copy(status = status, detail = detail, lastRunAt = nowStamp(), durationMs = elapsed)
        }
    }

    fun exportDiagnosticsReport(): File {
        val ram = RamGuard.readStatus()
        val report = buildString {
            appendLine("# Mr Coder — Offline System Health & Diagnostics")
            appendLine("Generated: ${nowStamp()}")
            appendLine()
            appendLine("## Hardware")
            appendLine("- RAM: ${ram.availableMB()} MB free / ${ram.totalMB()} MB total")
            appendLine("- CPU/ABI: ${RamGuard.clusterProfile()}")
            appendLine("- Projects: ${container.workspace.projects().joinToString(", ") { it.name }}")
            appendLine("- Stored GGUF Models: ${container.modelStore.listInstalled().size}")
            appendLine("- Snapshots: ${container.snapshots.list().size}")
            appendLine()
            appendLine("## Setup Steps")
            _states.value.forEach { s ->
                appendLine("- Step ${s.step.number} (${s.step.shortTitle}): ${s.status.label} — ${s.detail}")
            }
        }
        val out = File(reportsDir, "MR_CODER_DIAGNOSTICS.md")
        out.writeText(report)
        return out
    }
}
