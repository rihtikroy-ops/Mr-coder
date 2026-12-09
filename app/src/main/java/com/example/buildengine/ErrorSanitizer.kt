package com.example.buildengine

import java.io.File

/**
 * Sanitizes compiler/verifier diagnostics by stripping absolute workspace paths,
 * classifying the failing stage, and capping log length for clean UI & agent prompts.
 */
object ErrorSanitizer {

    enum class Stage { MANIFEST, XML, KOTLIN, JAVA, GRADLE, PACKAGING, UNKNOWN }

    data class BuildError(
        val stage: Stage,
        val summary: String,
        val lines: List<String>,
    ) {
        fun toPromptText(): String = buildString {
            append("STAGE: ").append(stage.name).append("\n")
            append("SUMMARY: ").append(summary).append("\n")
            lines.forEach { append("  ").append(it).append("\n") }
        }.trimEnd()
    }

    fun sanitize(rawLog: String, projectDir: File? = null, maxLines: Int = 40): BuildError {
        val rootPath = projectDir?.absolutePath?.trimEnd('/') ?: ""
        val cleaned = rawLog
            .lines()
            .map { it.trimEnd() }
            .filter { it.isNotBlank() }
            .map { line ->
                var s = line
                if (rootPath.isNotEmpty()) {
                    s = s.replace("$rootPath/", "").replace(rootPath, ".")
                }
                s.replace(Regex("""/data/(?:user/\d+|data)/[^/\s]+/files/workspace/[^/\s]+/"""), "")
            }
            .distinct()
            .take(maxLines)

        val stage = classify(cleaned.joinToString("\n"))
        val summary = cleaned.firstOrNull {
            it.contains("ERROR", ignoreCase = true) ||
                it.contains("error:", ignoreCase = true) ||
                it.contains("Missing", ignoreCase = true) ||
                it.contains("Unclosed", ignoreCase = true) ||
                it.contains("Malformed", ignoreCase = true)
        } ?: cleaned.firstOrNull() ?: "Unknown verification failure"

        return BuildError(stage = stage, summary = summary, lines = cleaned)
    }

    fun classify(text: String): Stage = when {
        text.contains("AndroidManifest", ignoreCase = true) -> Stage.MANIFEST
        text.contains("AAPT", ignoreCase = true) || text.contains(".xml", ignoreCase = true) || text.contains("XmlPull", ignoreCase = true) -> Stage.XML
        text.contains("kotlinc", ignoreCase = true) || text.contains(".kt:", ignoreCase = true) || text.contains(".kts", ignoreCase = true) -> Stage.KOTLIN
        text.contains("javac", ignoreCase = true) || text.contains(".java:", ignoreCase = true) -> Stage.JAVA
        text.contains("gradle", ignoreCase = true) -> Stage.GRADLE
        text.contains("zip", ignoreCase = true) || text.contains("apksigner", ignoreCase = true) || text.contains("D8", ignoreCase = true) -> Stage.PACKAGING
        else -> Stage.UNKNOWN
    }
}
