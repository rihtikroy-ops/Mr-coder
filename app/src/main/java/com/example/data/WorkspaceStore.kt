package com.example.data

import com.example.buildengine.OfflineBuildVerifier
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ProjectTemplate(val label: String, val description: String) {
    COMPOSE_APP("Compose App", "Material 3 Compose starter with state counter"),
    CALCULATOR("Calculator App", "Offline scientific-ready Compose calculator"),
    NOTES("Offline Notes", "Local notes & checklist Compose app"),
    EMPTY_KOTLIN("Empty Kotlin", "Minimal clean Android Kotlin starter"),
}

/**
 * Workspace owner under filesDir/workspace/.
 * Manages multiple offline projects, safe path confinement, build history,
 * project ZIP export, and built-in project templates.
 */
class WorkspaceStore(private val workspaceDir: File) {

    val metaDir: File get() = File(workspaceDir, ".mr-coder").apply { mkdirs() }
    private val activeFile: File get() = File(metaDir, "active-project.txt")

    data class BuildHistoryEntry(
        val time: String,
        val project: String,
        val success: Boolean,
        val artifact: String,
    )

    fun ensureRoot() {
        workspaceDir.mkdirs()
        metaDir
    }

    fun projects(): List<File> =
        workspaceDir.listFiles { f -> f.isDirectory && f.name != ".mr-coder" }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()

    fun activeProject(): File {
        val name = runCatching { activeFile.readText().trim() }.getOrDefault("")
        val dir = if (name.isNotBlank()) File(workspaceDir, name) else projects().firstOrNull()
        return (dir ?: File(workspaceDir, "default-app")).apply { mkdirs() }
    }

    fun setActiveProject(dir: File) {
        metaDir
        activeFile.writeText(dir.name)
    }

    fun clearActiveProject() {
        metaDir
        activeFile.writeText("")
    }

    fun hasActiveProjectName(): Boolean =
        runCatching { activeFile.readText().trim().isNotEmpty() }.getOrDefault(false)

    fun createProject(rawName: String, template: ProjectTemplate = ProjectTemplate.COMPOSE_APP): File? {
        val safe = rawName.trim().replace(Regex("[^A-Za-z0-9_-]"), "-").trim('-')
        if (safe.isBlank()) return null
        val dir = File(workspaceDir, safe)
        if (!dir.exists()) dir.mkdirs()
        scaffoldTemplate(dir, template)
        setActiveProject(dir)
        return dir
    }

    fun appendBuildHistory(project: String, success: Boolean, artifactPath: String?) {
        runCatching {
            metaDir
            val line = JSONObject().apply {
                put("time", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
                put("project", project)
                put("success", success)
                put("artifact", artifactPath ?: "")
            }.toString()
            File(metaDir, "build-history.jsonl").appendText(line + "\n")
        }
    }

    fun buildHistory(limit: Int = 30): List<BuildHistoryEntry> = runCatching {
        val f = File(metaDir, "build-history.jsonl")
        if (!f.exists()) emptyList()
        else f.readLines().takeLast(limit).reversed().mapNotNull { line ->
            runCatching {
                val o = JSONObject(line)
                BuildHistoryEntry(
                    time = o.optString("time"),
                    project = o.optString("project"),
                    success = o.optBoolean("success"),
                    artifact = o.optString("artifact"),
                )
            }.getOrNull()
        }
    }.getOrDefault(emptyList())

    fun projectsRoot(): File = workspaceDir

    fun exportProjectZip(projectDir: File, destDir: File): File {
        val out = File(destDir, "${projectDir.name}-source.zip")
        return OfflineBuildVerifier.packageProjectZip(projectDir, out)
    }

    fun scaffoldSampleProject(dir: File = File(workspaceDir, "default-app")): File =
        scaffoldTemplate(dir, ProjectTemplate.COMPOSE_APP)

    fun scaffoldTemplate(dir: File, template: ProjectTemplate): File {
        dir.mkdirs()
        val pkgSlug = dir.name.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "sample" }
        val pkgName = "com.mrcoder.$pkgSlug"
        val pkgPath = "app/src/main/java/com/mrcoder/$pkgSlug"

        fun writeIfAbsent(rel: String, content: String) {
            val f = File(dir, rel)
            f.parentFile?.mkdirs()
            if (!f.exists()) f.writeText(content.trimIndent() + "\n")
        }

        writeIfAbsent(
            "settings.gradle.kts",
            """
            pluginManagement {
                repositories { google(); mavenCentral(); gradlePluginPortal() }
            }
            dependencyResolutionManagement {
                repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                repositories { google(); mavenCentral() }
            }
            rootProject.name = "${dir.name}"
            include(":app")
            """
        )

        writeIfAbsent(
            "build.gradle.kts",
            """
            plugins {
                id("com.android.application") version "8.7.3" apply false
                id("org.jetbrains.kotlin.android") version "2.0.21" apply false
                id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
            }
            """
        )

        writeIfAbsent(
            "app/build.gradle.kts",
            """
            plugins {
                id("com.android.application")
                id("org.jetbrains.kotlin.android")
                id("org.jetbrains.kotlin.plugin.compose")
            }

            android {
                namespace = "$pkgName"
                compileSdk = 35
                defaultConfig {
                    applicationId = "$pkgName"
                    minSdk = 26
                    targetSdk = 35
                    versionCode = 1
                    versionName = "1.0"
                }
                buildTypes { release { isMinifyEnabled = false } }
                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }
                kotlinOptions { jvmTarget = "17" }
                buildFeatures { compose = true }
            }

            dependencies {
                val bom = platform("androidx.compose:compose-bom:2024.12.01")
                implementation(bom)
                implementation("androidx.core:core-ktx:1.15.0")
                implementation("androidx.activity:activity-compose:1.9.3")
                implementation("androidx.compose.ui:ui")
                implementation("androidx.compose.material3:material3")
            }
            """
        )

        writeIfAbsent(
            "app/src/main/res/values/strings.xml",
            """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <string name="app_name">${dir.name}</string>
            </resources>
            """
        )

        writeIfAbsent(
            "app/src/main/AndroidManifest.xml",
            """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <application
                    android:label="@string/app_name"
                    android:theme="@android:style/Theme.Material.NoActionBar">
                    <activity
                        android:name=".MainActivity"
                        android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
            """
        )

        val mainKt = when (template) {
            ProjectTemplate.COMPOSE_APP -> """
                package $pkgName

                import android.os.Bundle
                import androidx.activity.ComponentActivity
                import androidx.activity.compose.setContent
                import androidx.compose.foundation.layout.*
                import androidx.compose.material3.*
                import androidx.compose.runtime.*
                import androidx.compose.ui.Alignment
                import androidx.compose.ui.Modifier
                import androidx.compose.ui.unit.dp

                class MainActivity : ComponentActivity() {
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                        setContent {
                            MaterialTheme(colorScheme = darkColorScheme()) {
                                AppHomeScreen()
                            }
                        }
                    }
                }

                @Composable
                fun AppHomeScreen() {
                    var count by remember { mutableIntStateOf(0) }
                    Surface(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Built with Mr Coder", style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(12.dp))
                            Text("Offline Count: ${'$'}count", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = { count++ }) { Text("Increment") }
                        }
                    }
                }
            """
            ProjectTemplate.CALCULATOR -> """
                package $pkgName

                import android.os.Bundle
                import androidx.activity.ComponentActivity
                import androidx.activity.compose.setContent
                import androidx.compose.foundation.layout.*
                import androidx.compose.material3.*
                import androidx.compose.runtime.*
                import androidx.compose.ui.Modifier
                import androidx.compose.ui.unit.dp

                class MainActivity : ComponentActivity() {
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                        setContent {
                            MaterialTheme(colorScheme = darkColorScheme()) {
                                CalculatorScreen()
                            }
                        }
                    }
                }

                @Composable
                fun CalculatorScreen() {
                    var display by remember { mutableStateOf("0") }
                    var firstOperand by remember { mutableStateOf<Double?>(null) }
                    var pendingOp by remember { mutableStateOf<String?>(null) }

                    fun applyOp(op: String) {
                        val current = display.toDoubleOrNull() ?: 0.0
                        if (firstOperand == null) {
                            firstOperand = current
                        } else if (pendingOp != null) {
                            val res = when (pendingOp) {
                                "+" -> firstOperand!! + current
                                "-" -> firstOperand!! - current
                                "*" -> firstOperand!! * current
                                "/" -> if (current != 0.0) firstOperand!! / current else 0.0
                                else -> current
                            }
                            firstOperand = res
                            display = res.toString().removeSuffix(".0")
                        }
                        pendingOp = if (op == "=") null else op
                        if (op != "=") display = "0"
                    }

                    Surface(modifier = Modifier.fillMaxSize()) {
                        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                            Text(display, style = MaterialTheme.typography.displayMedium)
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("7", "8", "9", "/").forEach { key ->
                                    Button(onClick = {
                                        if (key in listOf("/", "*", "-", "+", "=")) applyOp(key)
                                        else display = if (display == "0") key else display + key
                                    }) { Text(key) }
                                }
                            }
                        }
                    }
                }
            """
            ProjectTemplate.NOTES -> """
                package $pkgName

                import android.os.Bundle
                import androidx.activity.ComponentActivity
                import androidx.activity.compose.setContent
                import androidx.compose.foundation.layout.*
                import androidx.compose.foundation.lazy.LazyColumn
                import androidx.compose.foundation.lazy.items
                import androidx.compose.material3.*
                import androidx.compose.runtime.*
                import androidx.compose.ui.Modifier
                import androidx.compose.ui.unit.dp

                data class NoteItem(val id: Long, val title: String, val body: String)

                class MainActivity : ComponentActivity() {
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                        setContent {
                            MaterialTheme(colorScheme = darkColorScheme()) {
                                NotesScreen()
                            }
                        }
                    }
                }

                @Composable
                fun NotesScreen() {
                    var draft by remember { mutableStateOf("") }
                    val notes = remember { mutableStateListOf(NoteItem(1L, "Welcome", "100% offline notes")) }
                    Surface(modifier = Modifier.fillMaxSize()) {
                        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                label = { Text("New note") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = {
                                if (draft.isNotBlank()) {
                                    notes.add(0, NoteItem(System.currentTimeMillis(), "Note", draft.trim()))
                                    draft = ""
                                }
                            }) { Text("Save Note") }
                            Spacer(Modifier.height(12.dp))
                            LazyColumn {
                                items(notes, key = { it.id }) { item ->
                                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text(item.title, style = MaterialTheme.typography.titleSmall)
                                            Text(item.body, style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            """
            ProjectTemplate.EMPTY_KOTLIN -> """
                package $pkgName

                import android.os.Bundle
                import androidx.activity.ComponentActivity
                import androidx.activity.compose.setContent
                import androidx.compose.material3.MaterialTheme
                import androidx.compose.material3.Text

                class MainActivity : ComponentActivity() {
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                        setContent {
                            MaterialTheme {
                                Text("Hello from ${dir.name}")
                            }
                        }
                    }
                }
            """
        }

        writeIfAbsent("$pkgPath/MainActivity.kt", mainKt)
        writeIfAbsent(
            "README.md",
            """
            # ${dir.name}
            Created offline inside Mr Coder (${template.label}).
            Verify & package anytime from the Agent tab or Terminal (`verify`).
            """
        )
        return dir
    }

    fun resolveSafe(root: File, rel: String): File? {
        val clean = rel.replace('\\', '/').trimStart('/')
        val target = File(root, clean)
        val rootCanon = root.canonicalPath
        val targetCanon = target.canonicalPath
        return if (targetCanon == rootCanon || targetCanon.startsWith(rootCanon + File.separator)) target else null
    }
}
