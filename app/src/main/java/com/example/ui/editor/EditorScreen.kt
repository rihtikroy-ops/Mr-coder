package com.example.ui.editor

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.Obsidian
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File

@Composable
fun EditorScreen(
    currentFile: File?,
    openFiles: List<File>,
    fontSizeSp: Int,
    onSelectFile: (File) -> Unit,
    onCloseFile: (File) -> Unit,
    onFileSaved: () -> Unit,
) {
    val context = LocalContext.current
    val buffers = remember { mutableStateMapOf<String, TextFieldValue>() }
    val savedSnapshots = remember { mutableStateMapOf<String, String>() }
    val undoStacks = remember { mutableStateMapOf<String, ArrayDeque<TextFieldValue>>() }
    val redoStacks = remember { mutableStateMapOf<String, ArrayDeque<TextFieldValue>>() }

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    val activePath = currentFile?.absolutePath

    LaunchedEffect(activePath, refreshTrigger) {
        if (currentFile != null && currentFile.exists() && currentFile.isFile) {
            val path = currentFile.absolutePath
            if (!buffers.containsKey(path)) {
                val diskText = runCatching { currentFile.readText() }.getOrDefault("")
                buffers[path] = TextFieldValue(diskText)
                savedSnapshots[path] = diskText
                undoStacks[path] = ArrayDeque()
                redoStacks[path] = ArrayDeque()
            }
        }
    }

    val currentValue = activePath?.let { buffers[it] } ?: TextFieldValue("")
    val isDirty = activePath != null && buffers[activePath]?.text != savedSnapshots[activePath]

    fun updateBuffer(newValue: TextFieldValue) {
        val path = activePath ?: return
        val prev = buffers[path]
        if (prev != null && prev.text != newValue.text) {
            val undo = undoStacks.getOrPut(path) { ArrayDeque() }
            if (undo.size >= 80) undo.removeFirst()
            undo.addLast(prev)
            redoStacks[path]?.clear()
        }
        buffers[path] = newValue
    }

    fun saveActive() {
        val f = currentFile ?: return
        val path = f.absolutePath
        val content = buffers[path]?.text ?: return
        runCatching {
            f.writeText(content)
            savedSnapshots[path] = content
            onFileSaved()
            Toast.makeText(context, "Saved ${f.name}", Toast.LENGTH_SHORT).show()
        }.onFailure {
            Toast.makeText(context, "Save error: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun undoActive() {
        val path = activePath ?: return
        val undo = undoStacks[path] ?: return
        if (undo.isEmpty()) return
        val current = buffers[path]
        if (current != null) redoStacks.getOrPut(path) { ArrayDeque() }.addLast(current)
        buffers[path] = undo.removeLast()
    }

    fun redoActive() {
        val path = activePath ?: return
        val redo = redoStacks[path] ?: return
        if (redo.isEmpty()) return
        val current = buffers[path]
        if (current != null) undoStacks.getOrPut(path) { ArrayDeque() }.addLast(current)
        buffers[path] = redo.removeLast()
    }

    fun insertSymbol(symbol: String) {
        val path = activePath ?: return
        val cur = buffers[path] ?: return
        val sel = cur.selection
        val start = minOf(sel.start, sel.end)
        val end = maxOf(sel.start, sel.end)
        val newText = cur.text.substring(0, start) + symbol + cur.text.substring(end)
        val cursor = start + symbol.length
        updateBuffer(TextFieldValue(newText, TextRange(cursor)))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Open File Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ObsidianSurface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (openFiles.isEmpty()) {
                Text(
                    text = "Open a file from Files tab",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            } else {
                openFiles.forEach { file ->
                    val selected = file.absolutePath == activePath
                    val dirty = buffers[file.absolutePath]?.text != savedSnapshots[file.absolutePath]
                    Surface(
                        color = if (selected) ObsidianElevated else ObsidianCard,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, if (selected) NeonCyan else ObsidianBorder),
                        modifier = Modifier.clickable { onSelectFile(file) },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = (if (dirty) "• " else "") + file.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) NeonGreen else TextSecondary,
                            )
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close ${file.name}",
                                tint = TextMuted,
                                modifier = Modifier
                                    .padding(start = 6.dp)
                                    .size(16.dp)
                                    .clickable { onCloseFile(file) },
                            )
                        }
                    }
                }
            }
        }

        // Toolbar
        if (currentFile != null) {
            val lineCount = currentValue.text.lines().size
            val cursorIdx = currentValue.selection.start.coerceIn(0, currentValue.text.length)
            val currentLine = currentValue.text.substring(0, cursorIdx).count { it == '\n' } + 1

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianCard)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { saveActive() },
                        modifier = Modifier.testTag("editor_save_button"),
                    ) {
                        Icon(
                            Icons.Filled.Save,
                            contentDescription = "Save file",
                            tint = if (isDirty) AmberGlow else NeonGreen,
                        )
                    }
                    IconButton(
                        onClick = { undoActive() },
                        modifier = Modifier.testTag("editor_undo_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = TextPrimary)
                    }
                    IconButton(
                        onClick = { redoActive() },
                        modifier = Modifier.testTag("editor_redo_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", tint = TextPrimary)
                    }
                    IconButton(
                        onClick = { showSearch = !showSearch },
                        modifier = Modifier.testTag("editor_search_button"),
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = "Find and replace", tint = NeonCyan)
                    }
                }
                Text(
                    text = "Ln $currentLine/$lineCount • ${currentFile.extension.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isDirty) AmberGlow else TextSecondary,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }

            // Collapsible Find & Replace Bar
            AnimatedVisibility(visible = showSearch) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ObsidianElevated)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Find") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = replaceText,
                            onValueChange = { replaceText = it },
                            label = { Text("Replace") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            if (searchQuery.isNotEmpty()) {
                                val from = (currentValue.selection.end).coerceIn(0, currentValue.text.length)
                                val idx = currentValue.text.indexOf(searchQuery, startIndex = from, ignoreCase = true)
                                    .let { if (it < 0) currentValue.text.indexOf(searchQuery, ignoreCase = true) else it }
                                if (idx >= 0) {
                                    updateBuffer(currentValue.copy(selection = TextRange(idx, idx + searchQuery.length)))
                                }
                            }
                        }) { Text("Find Next") }
                        TextButton(onClick = {
                            if (searchQuery.isNotEmpty()) {
                                val updated = currentValue.text.replace(searchQuery, replaceText)
                                updateBuffer(TextFieldValue(updated, TextRange(0)))
                            }
                        }) { Text("Replace All") }
                    }
                }
            }

            // Code Canvas + Line Gutter
            val vScroll = rememberScrollState()
            val hScroll = rememberScrollState()
            val codeStyle = TextStyle(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp + 6).sp,
                color = TextPrimary,
            )
            val syntax = remember(currentFile.extension) {
                CodeSyntaxVisualTransformation(currentFile.extension)
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Obsidian)
                    .verticalScroll(vScroll),
            ) {
                // Line number gutter
                Column(
                    modifier = Modifier
                        .background(ObsidianSurface)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    val lines = currentValue.text.lines().size.coerceAtLeast(1)
                    for (ln in 1..lines) {
                        Text(
                            text = ln.toString(),
                            style = codeStyle.copy(color = TextMuted),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .horizontalScroll(hScroll)
                        .padding(10.dp),
                ) {
                    BasicTextField(
                        value = currentValue,
                        onValueChange = { updateBuffer(it) },
                        textStyle = codeStyle,
                        cursorBrush = SolidColor(NeonGreen),
                        visualTransformation = syntax,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_code_field"),
                    )
                }
            }

            // Quick Symbol Accessory Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianSurface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("{", "}", "(", ")", "[", "]", "=", "->", "\"", ";", ":", "<", ">", "    ").forEach { sym ->
                    AssistChip(
                        onClick = { insertSymbol(sym) },
                        label = {
                            Text(
                                text = if (sym == "    ") "TAB" else sym,
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonCyan,
                            )
                        },
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.Code, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text("No file selected", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Pick any file from the Files tab to edit with JetBrains Mono syntax highlighting.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }
    }
}
