package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.AppSettings
import com.example.ui.chat.ChatScreen
import com.example.ui.chat.ChatViewModel
import com.example.ui.editor.EditorScreen
import com.example.ui.files.FilesScreen
import com.example.ui.models.ModelsScreen
import com.example.ui.setup.SetupScreen
import com.example.ui.terminal.TerminalScreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MrCoderTheme
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.Obsidian
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private enum class IdeTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    CHAT("chat", "Agent", Icons.Filled.SmartToy),
    EDITOR("editor", "Editor", Icons.Filled.Code),
    FILES("files", "Files", Icons.Filled.Folder),
    TERMINAL("terminal", "Shell", Icons.Filled.Terminal),
    MODELS("models", "Models", Icons.Filled.Memory),
    SETUP("setup", "Setup", Icons.Filled.Build),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MrCoderApp).container
        setContent {
            MrCoderTheme {
                MrCoderRoot(container = container)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MrCoderRoot(container: AppContainer) {
    val chatVm: ChatViewModel = viewModel()
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())

    var activeTab by remember { mutableStateOf(IdeTab.CHAT) }
    var currentFile by remember { mutableStateOf<File?>(null) }
    val openFiles = remember { mutableStateListOf<File>() }
    var filesRefreshKey by remember { mutableIntStateOf(0) }
    var activeProjectName by remember { mutableStateOf("default-app") }

    fun syncWorkspaceState() {
        filesRefreshKey++
        activeProjectName = container.workspace.activeProject().name
        chatVm.refreshProjectStatus()
    }

    fun openFileInEditor(file: File) {
        if (!file.exists() || !file.isFile) return
        if (openFiles.none { it.absolutePath == file.absolutePath }) {
            openFiles.add(file)
        }
        currentFile = file
        activeTab = IdeTab.EDITOR
    }

    LaunchedEffect(Unit) {
        val (projName, starterFile) = withContext(Dispatchers.IO) {
            container.workspace.ensureRoot()
            val proj = container.workspace.scaffoldSampleProject()
            val firstKt = proj.walkTopDown()
                .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
                .firstOrNull()
            proj.name to firstKt
        }
        activeProjectName = projName
        if (starterFile != null && currentFile == null) {
            openFiles.add(starterFile)
            currentFile = starterFile
        }
        container.llamaServer.baseUrl = settings.llamaBaseUrl
        container.bridge.baseUrl = settings.bridgeBaseUrl
        chatVm.refreshProjectStatus()
    }

    BackHandler(enabled = activeTab != IdeTab.CHAT) {
        activeTab = IdeTab.CHAT
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Obsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ObsidianSurface,
                        titleContentColor = TextPrimary,
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                color = ObsidianCard,
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.65f)),
                            ) {
                                Text(
                                    text = ">_",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = NeonGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "Mr Coder",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "offline IDE • $activeProjectName",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = NeonCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        contentColor = TextPrimary,
                    ) {
                        IdeTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonGreen,
                                    selectedTextColor = NeonGreen,
                                    indicatorColor = ObsidianCard,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(modifier = Modifier.width(4.dp))
                        IdeTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = NeonGreen,
                                    selectedTextColor = NeonGreen,
                                    indicatorColor = ObsidianCard,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.route}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when (activeTab) {
                        IdeTab.CHAT -> ChatScreen(
                            vm = chatVm,
                            onWorkspaceChanged = { syncWorkspaceState() },
                        )
                        IdeTab.EDITOR -> EditorScreen(
                            currentFile = currentFile,
                            openFiles = openFiles.toList(),
                            fontSizeSp = settings.editorFontSizeSp,
                            onSelectFile = { currentFile = it },
                            onCloseFile = { closed ->
                                openFiles.removeAll { it.absolutePath == closed.absolutePath }
                                if (currentFile?.absolutePath == closed.absolutePath) {
                                    currentFile = openFiles.lastOrNull()
                                }
                            },
                            onFileSaved = { syncWorkspaceState() },
                        )
                        IdeTab.FILES -> FilesScreen(
                            container = container,
                            refreshKey = filesRefreshKey,
                            onOpenFile = { openFileInEditor(it) },
                            onRefresh = { syncWorkspaceState() },
                            onBuildProject = {
                                activeTab = IdeTab.CHAT
                                chatVm.buildOnly { syncWorkspaceState() }
                            },
                        )
                        IdeTab.TERMINAL -> TerminalScreen(
                            container = container,
                            onWorkspaceChanged = { syncWorkspaceState() },
                        )
                        IdeTab.MODELS -> ModelsScreen(container = container)
                        IdeTab.SETUP -> SetupScreen(
                            container = container,
                            onOpenReportFile = { openFileInEditor(it) },
                        )
                    }
                }
            }
        }
    }
}
