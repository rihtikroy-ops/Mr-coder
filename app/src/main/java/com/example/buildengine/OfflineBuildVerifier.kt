package com.example.buildengine

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Offline-first multi-stage build & static verification pipeline:
 *  Stage 1: Project structure & Gradle config check
 *  Stage 2: AndroidManifest.xml + res XML pull-parser validation
 *  Stage 3: Kotlin/Java lexer-level syntax, bracket/string balance & package checks
 *  Stage 4: Verified project artifact packaging (.zip bundle with build-manifest.txt)
 */
object OfflineBuildVerifier {

    data class StageReport(
        val name: String,
        val passed: Boolean,
        val detail: String,
        val durationMs: Long,
    )

    data class VerificationResult(
        val success: Boolean,
        val stages: List<StageReport>,
        val error: ErrorSanitizer.BuildError?,
        val artifactFile: File?,
        val log: String,
        val checkedFiles: Int,
    )

    private val ignoredDirs = setOf(".git", ".gradle", "build", ".snapshots", ".mr-coder", ".mr-coder-meta")

    fun verifyAndPackage(projectDir: File): VerificationResult {
        val stages = ArrayList<StageReport>()
        val logBuf = StringBuilder()
        val issues = ArrayList<String>()
        var checkedFiles = 0

        fun log(line: String) {
            logBuf.append(line).append('\n')
        }

        // Stage 1: Project configuration
        val t1 = System.currentTimeMillis()
        val settingsKts = File(projectDir, "settings.gradle.kts")
        val rootBuildKts = File(projectDir, "build.gradle.kts")
        val appBuildKts = File(projectDir, "app/build.gradle.kts")
        val s1Issues = ArrayList<String>()
        if (!settingsKts.exists() && !File(projectDir, "settings.gradle").exists()) {
            s1Issues += "ERROR Gradle: missing settings.gradle.kts in ${projectDir.name}"
        }
        if (!appBuildKts.exists() && !rootBuildKts.exists()) {
            s1Issues += "ERROR Gradle: missing build.gradle.kts"
        }
        if (appBuildKts.exists()) {
            checkedFiles++
            val ktsText = appBuildKts.readText()
            validateBalancedCode(appBuildKts.relativeTo(projectDir).path, ktsText, s1Issues)
        }
        issues += s1Issues
        stages += StageReport(
            name = "1. Gradle Config",
            passed = s1Issues.isEmpty(),
            detail = if (s1Issues.isEmpty()) "settings.gradle.kts & build.gradle.kts valid" else s1Issues.first(),
            durationMs = System.currentTimeMillis() - t1,
        )
        log("[Stage 1] Gradle config: ${if (s1Issues.isEmpty()) "PASS" else s1Issues.joinToString("; ")}")

        // Stage 2: Manifest & XML resources
        val t2 = System.currentTimeMillis()
        val s2Issues = ArrayList<String>()
        val manifest = File(projectDir, "app/src/main/AndroidManifest.xml")
        if (!manifest.exists()) {
            s2Issues += "ERROR AndroidManifest.xml: missing app/src/main/AndroidManifest.xml"
        } else {
            checkedFiles++
            val mText = manifest.readText()
            validateXml("app/src/main/AndroidManifest.xml", mText, s2Issues)
            if (!mText.contains("<manifest")) s2Issues += "ERROR AndroidManifest.xml: missing <manifest> root"
            if (!mText.contains("<application")) s2Issues += "ERROR AndroidManifest.xml: missing <application> tag"
            if (!mText.contains("android.intent.action.MAIN")) s2Issues += "ERROR AndroidManifest.xml: missing MAIN launcher intent-filter"
        }
        val resDir = File(projectDir, "app/src/main/res")
        if (resDir.exists()) {
            resDir.walkTopDown()
                .filter { it.isFile && it.extension.equals("xml", ignoreCase = true) }
                .forEach { xmlFile ->
                    checkedFiles++
                    val rel = xmlFile.relativeTo(projectDir).path.replace('\\', '/')
                    validateXml(rel, xmlFile.readText(), s2Issues)
                }
        }
        issues += s2Issues
        stages += StageReport(
            name = "2. Manifest & XML",
            passed = s2Issues.isEmpty(),
            detail = if (s2Issues.isEmpty()) "Manifest & XML resources parsed cleanly" else s2Issues.first(),
            durationMs = System.currentTimeMillis() - t2,
        )
        log("[Stage 2] Manifest & XML: ${if (s2Issues.isEmpty()) "PASS" else s2Issues.joinToString("; ")}")

        // Stage 3: Kotlin & Java source verification
        val t3 = System.currentTimeMillis()
        val s3Issues = ArrayList<String>()
        val srcFiles = projectDir.walkTopDown()
            .onEnter { it.name !in ignoredDirs }
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
            .sortedBy { it.path }
            .toList()

        if (srcFiles.isEmpty()) {
            s3Issues += "ERROR Kotlin: no .kt or .java source files found"
        }
        for (src in srcFiles) {
            checkedFiles++
            val rel = src.relativeTo(projectDir).path.replace('\\', '/')
            val text = src.readText()
            if (text.isBlank()) {
                s3Issues += "$rel:1: error: source file is empty"
                continue
            }
            val firstNonComment = text.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() && !it.startsWith("//") && !it.startsWith("/*") && !it.startsWith("*") }
            if (firstNonComment != null && !firstNonComment.startsWith("package ")) {
                s3Issues += "$rel:1: error: missing package declaration"
            }
            validateBalancedCode(rel, text, s3Issues)
        }
        issues += s3Issues
        stages += StageReport(
            name = "3. Kotlin / Java",
            passed = s3Issues.isEmpty(),
            detail = if (s3Issues.isEmpty()) "${srcFiles.size} source file(s) verified" else s3Issues.first(),
            durationMs = System.currentTimeMillis() - t3,
        )
        log("[Stage 3] Kotlin/Java (${srcFiles.size} files): ${if (s3Issues.isEmpty()) "PASS" else s3Issues.joinToString("; ")}")

        // Stage 4: Package verified project bundle
        val t4 = System.currentTimeMillis()
        var artifact: File? = null
        val s4Issues = ArrayList<String>()
        if (issues.isEmpty()) {
            runCatching {
                val outDir = File(projectDir, "build/outputs/bundle").apply { mkdirs() }
                val outZip = File(outDir, "${projectDir.name}-verified.zip")
                packageProjectZip(projectDir, outZip)
                artifact = outZip
            }.onFailure {
                s4Issues += "ERROR packaging bundle: ${it.message}"
            }
        } else {
            s4Issues += "Skipped packaging due to earlier verification error(s)"
        }
        issues += s4Issues
        stages += StageReport(
            name = "4. Bundle Package",
            passed = issues.isEmpty() && artifact != null,
            detail = artifact?.let { "Packaged ${it.name} (${it.length() / 1024} KB)" } ?: s4Issues.firstOrNull().orEmpty(),
            durationMs = System.currentTimeMillis() - t4,
        )
        log("[Stage 4] Package: ${artifact?.absolutePath ?: s4Issues.joinToString("; ")}")

        val success = issues.isEmpty() && artifact != null
        val fullLog = if (issues.isEmpty()) logBuf.toString() else logBuf.toString() + "\n" + issues.joinToString("\n")
        val sanitized = if (success) null else ErrorSanitizer.sanitize(issues.joinToString("\n"), projectDir)

        return VerificationResult(
            success = success,
            stages = stages,
            error = sanitized,
            artifactFile = artifact,
            log = fullLog.trimEnd(),
            checkedFiles = checkedFiles,
        )
    }

    fun packageProjectZip(projectDir: File, destZip: File): File {
        destZip.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(destZip))).use { zip ->
            projectDir.walkTopDown()
                .onEnter { dir -> dir.name !in ignoredDirs }
                .filter { it.isFile }
                .sortedBy { it.path }
                .forEach { file ->
                    val rel = file.relativeTo(projectDir).path.replace('\\', '/')
                    zip.putNextEntry(ZipEntry(rel))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
        }
        return destZip
    }

    private fun validateXml(relPath: String, content: String, issues: MutableList<String>) {
        runCatching {
            val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            }
            val builder = factory.newDocumentBuilder()
            builder.parse(org.xml.sax.InputSource(StringReader(content)))
        }.onFailure { e ->
            val msg = (e.message ?: "Malformed XML").lineSequence().first().take(120)
            issues += "$relPath: error: XML parse failed - $msg"
        }
    }

    private fun validateBalancedCode(relPath: String, content: String, issues: MutableList<String>) {
        val stack = ArrayDeque<Pair<Char, Int>>()
        var line = 1
        var i = 0
        var inLineComment = false
        var inBlockComment = false
        var inString = false
        var inRawString = false
        var inChar = false

        while (i < content.length) {
            val c = content[i]
            val next = if (i + 1 < content.length) content[i + 1] else '\u0000'

            if (c == '\n') {
                line++
                inLineComment = false
                i++
                continue
            }
            if (inLineComment) {
                i++
                continue
            }
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false
                    i += 2
                } else {
                    i++
                }
                continue
            }
            if (inRawString) {
                if (c == '"' && next == '"' && i + 2 < content.length && content[i + 2] == '"') {
                    inRawString = false
                    i += 3
                } else {
                    i++
                }
                continue
            }
            if (inString) {
                if (c == '\\') {
                    i += 2
                } else if (c == '"') {
                    inString = false
                    i++
                } else {
                    i++
                }
                continue
            }
            if (inChar) {
                if (c == '\\') {
                    i += 2
                } else if (c == '\'') {
                    inChar = false
                    i++
                } else {
                    i++
                }
                continue
            }

            if (c == '/' && next == '/') {
                inLineComment = true
                i += 2
                continue
            }
            if (c == '/' && next == '*') {
                inBlockComment = true
                i += 2
                continue
            }
            if (c == '"' && next == '"' && i + 2 < content.length && content[i + 2] == '"') {
                inRawString = true
                i += 3
                continue
            }
            if (c == '"') {
                inString = true
                i++
                continue
            }
            if (c == '\'') {
                inChar = true
                i++
                continue
            }

            when (c) {
                '{', '(', '[' -> stack.addLast(c to line)
                '}', ')', ']' -> {
                    val expected = when (c) {
                        '}' -> '{'
                        ')' -> '('
                        else -> '['
                    }
                    if (stack.isEmpty()) {
                        issues += "$relPath:$line: error: unexpected closing '$c'"
                        return
                    }
                    val (open, openLine) = stack.removeLast()
                    if (open != expected) {
                        issues += "$relPath:$line: error: mismatched '$c' (opened '$open' at line $openLine)"
                        return
                    }
                }
            }
            i++
        }

        if (inBlockComment) {
            issues += "$relPath:$line: error: unclosed block comment /*"
        }
        if (inString || inRawString) {
            issues += "$relPath:$line: error: unclosed string literal"
        }
        if (stack.isNotEmpty()) {
            val (open, openLine) = stack.last()
            issues += "$relPath:$openLine: error: unclosed '$open'"
        }
    }
}
