package com.example.repomap

import java.io.File
import kotlin.math.abs

/**
 * Pure-Kotlin offline repository map engine.
 * Scans a workspace project, extracts declarations and imports across
 * Kotlin, Java, Python, JS/TS, XML, and Gradle files, builds a cross-file
 * reference graph, ranks files using Personalized PageRank (with a 5x
 * teleport boost on recently edited files), and renders a token-budgeted map.
 */
object RepoMapBuilder {

    enum class Language { KOTLIN, JAVA, PYTHON, JAVASCRIPT, XML, GRADLE, MARKDOWN, OTHER }

    data class Symbol(
        val name: String,
        val kind: String,
        val line: Int,
        val signature: String,
    )

    data class FileNode(
        val path: String,
        val language: Language,
        val symbols: List<Symbol>,
        val imports: List<String>,
        val lineCount: Int,
        val rank: Double = 0.0,
    )

    data class RepoIndex(
        val projectRoot: File,
        val files: List<FileNode>,
        val rankedFiles: List<FileNode>,
        val totalSymbols: Int,
    )

    private val ignoredDirs = setOf(".git", ".gradle", "build", ".snapshots", ".mr-coder", ".mr-coder-meta", "node_modules")

    fun languageOf(file: File): Language = when {
        file.name.endsWith(".gradle.kts") || file.name.endsWith(".gradle") -> Language.GRADLE
        file.extension.lowercase() == "kt" || file.extension.lowercase() == "kts" -> Language.KOTLIN
        file.extension.lowercase() == "java" -> Language.JAVA
        file.extension.lowercase() == "py" -> Language.PYTHON
        file.extension.lowercase() in setOf("js", "jsx", "ts", "tsx") -> Language.JAVASCRIPT
        file.extension.lowercase() == "xml" -> Language.XML
        file.extension.lowercase() == "md" -> Language.MARKDOWN
        else -> Language.OTHER
    }

    fun isSourceFile(file: File): Boolean {
        if (!file.isFile || file.length() > 512 * 1024) return false
        return languageOf(file) != Language.OTHER
    }

    fun collectFiles(root: File): List<File> {
        if (!root.exists()) return emptyList()
        return root.walkTopDown()
            .onEnter { dir -> dir.name !in ignoredDirs }
            .filter { isSourceFile(it) }
            .sortedBy { it.relativeTo(root).path }
            .toList()
    }

    fun extractSymbols(text: String, language: Language): Pair<List<Symbol>, List<String>> {
        val symbols = ArrayList<Symbol>()
        val imports = ArrayList<String>()
        val lines = text.lines()

        val ktDeclRe = Regex("""^\s*(?:public|private|internal|protected|open|abstract|sealed|data|value|enum|suspend|override|inline|infix|operator|\s)*\b(class|interface|object|fun|val|var)\s+([A-Za-z_][A-Za-z0-9_]*)""")
        val javaDeclRe = Regex("""^\s*(?:public|private|protected|static|final|abstract|\s)*\b(class|interface|enum)\s+([A-Za-z_][A-Za-z0-9_]*)""")
        val javaMethodRe = Regex("""^\s*(?:public|private|protected|static|final|synchronized|\s)+[A-Za-z0-9_<>\[\], ?]+\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(""")
        val pyDeclRe = Regex("""^\s*(?:async\s+)?(def|class)\s+([A-Za-z_][A-Za-z0-9_]*)""")
        val jsDeclRe = Regex("""^\s*(?:export\s+)?(?:default\s+)?(?:async\s+)?(function|class|const|interface|type)\s+([A-Za-z_][A-Za-z0-9_]*)""")
        val xmlTagRe = Regex("""<\s*(manifest|application|activity|service|provider|resources|string|color|style)\b[^>]*?(?:android:name|name)="([^"]+)"""")

        lines.forEachIndexed { idx, raw ->
            val lineNum = idx + 1
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("//") || trimmed.startsWith("#") || trimmed.startsWith("*")) {
                return@forEachIndexed
            }

            if (trimmed.startsWith("import ")) {
                imports += trimmed.removePrefix("import ").substringBefore(" as ").trim().removeSuffix(";")
                return@forEachIndexed
            }

            when (language) {
                Language.KOTLIN -> {
                    ktDeclRe.find(raw)?.let { m ->
                        symbols += Symbol(
                            name = m.groupValues[2],
                            kind = m.groupValues[1],
                            line = lineNum,
                            signature = trimmed.take(90),
                        )
                    }
                }
                Language.JAVA -> {
                    val mType = javaDeclRe.find(raw)
                    if (mType != null) {
                        symbols += Symbol(mType.groupValues[2], mType.groupValues[1], lineNum, trimmed.take(90))
                    } else {
                        javaMethodRe.find(raw)?.let { m ->
                            val name = m.groupValues[1]
                            if (name !in setOf("if", "for", "while", "switch", "catch")) {
                                symbols += Symbol(name, "method", lineNum, trimmed.take(90))
                            }
                        }
                    }
                }
                Language.PYTHON -> {
                    pyDeclRe.find(raw)?.let { m ->
                        symbols += Symbol(m.groupValues[2], m.groupValues[1], lineNum, trimmed.take(90))
                    }
                }
                Language.JAVASCRIPT -> {
                    jsDeclRe.find(raw)?.let { m ->
                        symbols += Symbol(m.groupValues[2], m.groupValues[1], lineNum, trimmed.take(90))
                    }
                }
                Language.XML -> {
                    xmlTagRe.find(raw)?.let { m ->
                        symbols += Symbol(m.groupValues[2], m.groupValues[1], lineNum, trimmed.take(90))
                    }
                }
                Language.GRADLE -> {
                    if (trimmed.startsWith("id(") || trimmed.startsWith("implementation(") || trimmed.startsWith("applicationId")) {
                        symbols += Symbol(trimmed.take(40), "gradle", lineNum, trimmed.take(90))
                    }
                }
                Language.MARKDOWN -> {
                    if (trimmed.startsWith("#")) {
                        symbols += Symbol(trimmed.trimStart('#', ' '), "heading", lineNum, trimmed.take(90))
                    }
                }
                Language.OTHER -> Unit
            }
        }
        return symbols to imports
    }

    fun buildIndex(projectRoot: File, recentEditedFiles: Set<String> = emptySet()): RepoIndex {
        val rawFiles = collectFiles(projectRoot)
        val contents = HashMap<String, String>(rawFiles.size)
        val rawNodes = rawFiles.map { file ->
            val rel = file.relativeTo(projectRoot).path.replace('\\', '/')
            val text = runCatching { file.readText() }.getOrDefault("")
            contents[rel] = text
            val lang = languageOf(file)
            val (symbols, imports) = extractSymbols(text, lang)
            FileNode(
                path = rel,
                language = lang,
                symbols = symbols,
                imports = imports,
                lineCount = text.lines().size,
            )
        }

        if (rawNodes.isEmpty()) {
            return RepoIndex(projectRoot, emptyList(), emptyList(), 0)
        }

        val ranks = personalizedPageRank(rawNodes, contents, recentEditedFiles)
        val ranked = rawNodes.mapIndexed { idx, node -> node.copy(rank = ranks[idx]) }
            .sortedByDescending { it.rank }

        return RepoIndex(
            projectRoot = projectRoot,
            files = rawNodes,
            rankedFiles = ranked,
            totalSymbols = rawNodes.sumOf { it.symbols.size },
        )
    }

    private fun personalizedPageRank(
        nodes: List<FileNode>,
        contents: Map<String, String>,
        recentEditedFiles: Set<String>,
    ): DoubleArray {
        val n = nodes.size
        val adj = Array(n) { ArrayList<Int>() }
        val symbolOwners = HashMap<String, MutableList<Int>>()

        nodes.forEachIndexed { i, node ->
            node.symbols.forEach { sym ->
                if (sym.name.length >= 3) {
                    symbolOwners.getOrPut(sym.name) { ArrayList() }.add(i)
                }
            }
        }

        // Build directed edges from referencing file -> defining file
        nodes.forEachIndexed { i, node ->
            val text = contents[node.path].orEmpty()
            val seenTargets = HashSet<Int>()
            for (imp in node.imports) {
                val tail = imp.substringAfterLast('.')
                symbolOwners[tail]?.forEach { target ->
                    if (target != i && seenTargets.add(target)) adj[i].add(target)
                }
            }
            for ((symName, owners) in symbolOwners) {
                if (text.contains(symName)) {
                    owners.forEach { target ->
                        if (target != i && seenTargets.add(target)) adj[i].add(target)
                    }
                }
            }
        }

        // Teleport vector: 5x weight on recently edited files
        val teleport = DoubleArray(n) { i ->
            val base = 1.0 + nodes[i].symbols.size * 0.15
            if (nodes[i].path in recentEditedFiles) base * 5.0 else base
        }
        val tSum = teleport.sum().coerceAtLeast(1e-9)
        for (i in 0 until n) teleport[i] /= tSum

        var rank = teleport.copyOf()
        val damping = 0.85
        repeat(20) {
            val next = DoubleArray(n) { i -> (1.0 - damping) * teleport[i] }
            var danglingMass = 0.0
            for (i in 0 until n) {
                val out = adj[i]
                if (out.isEmpty()) {
                    danglingMass += rank[i]
                } else {
                    val share = damping * rank[i] / out.size
                    for (t in out) next[t] += share
                }
            }
            if (danglingMass > 0.0) {
                for (i in 0 until n) next[i] += damping * danglingMass * teleport[i]
            }
            var diff = 0.0
            for (i in 0 until n) diff += abs(next[i] - rank[i])
            rank = next
            if (diff < 1e-6) return rank
        }
        return rank
    }

    fun estimateTokens(text: String): Int = (text.length + 3) / 4

    fun renderMap(index: RepoIndex, maxTokens: Int = 2048): String {
        val ranked = index.rankedFiles
        if (ranked.isEmpty()) return "(empty workspace)"

        fun blockFor(node: FileNode, maxSyms: Int): String = buildString {
            append(node.path).append(" (").append(node.lineCount).append("L):\n")
            node.symbols.take(maxSyms).forEach { s ->
                append("  L").append(s.line).append(" ").append(s.kind).append(" ").append(s.name).append("\n")
            }
        }

        // Binary search on included file count to stay within maxTokens
        var lo = 1
        var hi = ranked.size
        var best = blockFor(ranked.first(), 8)
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            val candidate = buildString {
                ranked.take(mid).forEach { node ->
                    append(blockFor(node, 10))
                }
            }
            if (estimateTokens(candidate) <= maxTokens) {
                best = candidate
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return best.trimEnd()
    }

    fun buildMap(
        projectRoot: File,
        maxTokens: Int = 2048,
        recentEditedFiles: Set<String> = emptySet(),
    ): String = renderMap(buildIndex(projectRoot, recentEditedFiles), maxTokens)
}
