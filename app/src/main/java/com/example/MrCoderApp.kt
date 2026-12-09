package com.example

import android.app.Application
import com.example.agent.BridgeClient
import com.example.data.SettingsStore
import com.example.data.SnapshotManager
import com.example.data.WorkspaceStore
import com.example.llama.LlamaServerClient
import com.example.llama.ModelStore
import com.example.setup.SetupEngine
import java.io.File

/**
 * Manual service container keeping all offline workspace, model, snapshot,
 * settings, bridge/MCP, and setup services centralized and lightweight.
 */
class AppContainer(context: android.content.Context) {
    val filesDir: File = context.filesDir
    val workspaceDir: File = File(filesDir, "workspace").apply { mkdirs() }
    val modelsDir: File = File(filesDir, "models").apply { mkdirs() }
    val snapshotsDir: File = File(filesDir, "snapshots").apply { mkdirs() }

    val modelStore: ModelStore = ModelStore(modelsDir)
    val settings: SettingsStore = SettingsStore(context)
    val snapshots: SnapshotManager = SnapshotManager(workspaceDir, snapshotsDir)
    val workspace: WorkspaceStore = WorkspaceStore(workspaceDir)
    val bridge: BridgeClient = BridgeClient()
    val llamaServer: LlamaServerClient = LlamaServerClient()
    val setupEngine: SetupEngine by lazy { SetupEngine(context, this) }
}

class MrCoderApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
    }
}
