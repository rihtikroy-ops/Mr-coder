package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.MediaFolder
import com.example.model.MediaItemModel
import com.example.model.MediaKind
import com.example.model.OpenSourceStreams
import com.example.model.PlaybackUiState
import com.example.model.PlayerSettings
import com.example.ui.components.PrismActionButton
import com.example.ui.components.PrismFolderIcon
import com.example.ui.components.PrismMediaProgressBar
import com.example.ui.components.PrismSurfaceCard
import com.example.ui.components.PrismText
import com.example.ui.components.formatDuration
import com.example.ui.components.formatFileSize
import com.example.ui.theme.LocalPrismTheme

private enum class LibraryTab(val label: String) {
    FOLDERS("Folders"),
    VIDEOS("Videos"),
    MUSIC("Music"),
    STREAMS("Streams")
}

@Composable
fun LibraryScreen(
    folders: List<MediaFolder>,
    isScanning: Boolean,
    settings: PlayerSettings,
    playbackState: PlaybackUiState,
    hasMediaPermission: Boolean,
    onRequestMediaPermission: () -> Unit,
    onFolderPicked: (android.net.Uri) -> Unit,
    onSingleFilePicked: (android.net.Uri) -> Unit,
    onRemoveFolder: (String) -> Unit,
    onPlayMedia: (List<MediaItemModel>, Int) -> Unit,
    onAddAndPlayStream: (String, String) -> Unit,
    onOpenFullPlayer: () -> Unit,
    onToggleHiddenFolders: () -> Unit,
    onNavigateThemes: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPrismTheme.current
    var activeTab by remember { mutableStateOf(LibraryTab.FOLDERS) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var openFolder by remember { mutableStateOf<MediaFolder?>(null) }
    var showStreamDialog by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let(onFolderPicked) }

    val mediaFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onSingleFilePicked) }

    BackHandler(enabled = openFolder != null) {
        openFolder = null
    }

    val allItems = remember(folders) { folders.flatMap { it.items } }
    val filteredFolders = remember(folders, searchQuery) {
        if (searchQuery.isBlank()) folders
        else folders.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.items.any { m -> m.title.contains(searchQuery, ignoreCase = true) }
        }
    }
    val videoItems = remember(allItems, searchQuery) {
        allItems.filter { it.kind == MediaKind.VIDEO }
            .filter { searchQuery.isBlank() || it.title.contains(searchQuery, ignoreCase = true) }
    }
    val audioItems = remember(allItems, searchQuery) {
        allItems.filter { it.kind == MediaKind.AUDIO }
            .filter { searchQuery.isBlank() || it.title.contains(searchQuery, ignoreCase = true) }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = if (playbackState.currentItem != null) 168.dp else 108.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Sleek MX-style compact header (no bloated hero banner!)
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (openFolder != null) {
                        IconButton(
                            onClick = { openFolder = null },
                            modifier = Modifier.testTag("folder_back_btn")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = theme.textPrimary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        PrismText(
                            text = openFolder?.name ?: "PrismX Player",
                            style = MaterialTheme.typography.headlineMedium,
                            isHeroTitle = true
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                onClick = onNavigateThemes,
                                shape = CircleShape,
                                color = theme.primary.copy(alpha = 0.2f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, theme.primary.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = "${theme.id.number}. ${theme.id.title}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = theme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                            if (theme.ambientReactive) {
                                Icon(
                                    Icons.Rounded.GraphicEq,
                                    contentDescription = "Ambient Active",
                                    tint = theme.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // Compact quick-add menu (for extra SAF folder, single file, or stream URL)
                    Box {
                        IconButton(
                            onClick = { showAddMenu = true },
                            modifier = Modifier.testTag("library_add_menu_btn")
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "Open file, folder, or stream",
                                tint = theme.textPrimary
                            )
                        }
                        DropdownMenu(
                            expanded = showAddMenu,
                            onDismissRequest = { showAddMenu = false },
                            containerColor = theme.menuBg
                        ) {
                            DropdownMenuItem(
                                text = { Text("Open Video / Audio File", color = theme.textPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.FileOpen, contentDescription = null, tint = theme.primary) },
                                onClick = {
                                    showAddMenu = false
                                    mediaFilePicker.launch(arrayOf("video/*", "audio/*"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Add Extra Folder", color = theme.textPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = theme.primary) },
                                onClick = {
                                    showAddMenu = false
                                    folderPicker.launch(null)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Play Network Stream URL", color = theme.textPrimary) },
                                leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null, tint = theme.primary) },
                                onClick = {
                                    showAddMenu = false
                                    showStreamDialog = true
                                }
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleHiddenFolders,
                        modifier = Modifier.testTag("toggle_hidden_quick_btn")
                    ) {
                        Icon(
                            imageVector = if (settings.showHiddenFolders) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                            contentDescription = "Toggle hidden dot folders",
                            tint = if (settings.showHiddenFolders) theme.accent else theme.textSecondary
                        )
                    }

                    IconButton(
                        onClick = {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                        modifier = Modifier.testTag("library_search_btn")
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search media",
                            tint = theme.textPrimary
                        )
                    }
                }
            }

            // Expandable Search bar
            item(key = "search") {
                AnimatedVisibility(visible = showSearch, enter = fadeIn(), exit = fadeOut()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search folders, videos, audio...", color = theme.textSecondary) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = theme.primary) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = theme.primary,
                            unfocusedBorderColor = theme.borderColor,
                            focusedTextColor = theme.textPrimary,
                            unfocusedTextColor = theme.textPrimary
                        ),
                        shape = RoundedCornerShape(theme.cornerRadius),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_search_input")
                    )
                }
            }

            // Subtle non-intrusive background scan bar
            if (isScanning) {
                item(key = "scan_bar") {
                    LinearProgressIndicator(
                        color = theme.primary,
                        trackColor = theme.sliderTrack,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(CircleShape)
                    )
                }
            }

            // Clean category tabs
            if (openFolder == null) {
                item(key = "tabs") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(LibraryTab.entries) { tab ->
                            val selected = activeTab == tab
                            FilterChip(
                                selected = selected,
                                onClick = { activeTab = tab },
                                label = {
                                    Text(
                                        text = when (tab) {
                                            LibraryTab.FOLDERS -> "Folders (${filteredFolders.size})"
                                            LibraryTab.VIDEOS -> "Videos (${videoItems.size})"
                                            LibraryTab.MUSIC -> "Music (${audioItems.size})"
                                            LibraryTab.STREAMS -> "Streams"
                                        },
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = theme.primary,
                                    selectedLabelColor = Color(0xFF060A12),
                                    containerColor = theme.card,
                                    labelColor = theme.textPrimary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = theme.borderColor,
                                    selectedBorderColor = theme.primary
                                ),
                                modifier = Modifier.testTag("tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Minimal permission prompt ONLY if device permission was denied & library has no local files
            if (!hasMediaPermission && folders.isEmpty() && openFolder == null && activeTab != LibraryTab.STREAMS) {
                item(key = "perm_banner") {
                    PrismSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = theme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                PrismText("Media Access Needed", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Allow video & audio access to auto-load gallery & hidden folders.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.textSecondary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            PrismActionButton(
                                label = "Allow",
                                icon = Icons.Rounded.FolderOpen,
                                onClick = onRequestMediaPermission,
                                filled = true
                            )
                        }
                    }
                }
            }

            // Content body — straight into folders, videos, music, or streams!
            val currentFolder = openFolder
            if (currentFolder != null) {
                itemsIndexed(currentFolder.items, key = { _, it -> it.id }) { idx, item ->
                    MediaRowCard(
                        item = item,
                        onClick = { onPlayMedia(currentFolder.items, idx) }
                    )
                }
            } else {
                when (activeTab) {
                    LibraryTab.FOLDERS -> {
                        if (filteredFolders.isEmpty() && hasMediaPermission && !isScanning) {
                            item(key = "empty_folders") {
                                CompactEmptyHint("No video or music folders found on this device yet.")
                            }
                        } else {
                            items(filteredFolders, key = { it.path }) { folder ->
                                FolderCard(
                                    folder = folder,
                                    onClick = { openFolder = folder },
                                    onRemove = folder.treeUriString?.let { uri -> { onRemoveFolder(uri) } }
                                )
                            }
                        }
                    }

                    LibraryTab.VIDEOS -> {
                        if (videoItems.isEmpty() && hasMediaPermission && !isScanning) {
                            item(key = "empty_videos") {
                                CompactEmptyHint("No videos found on this device yet.")
                            }
                        } else {
                            itemsIndexed(videoItems, key = { _, it -> it.id }) { idx, item ->
                                MediaRowCard(
                                    item = item,
                                    onClick = { onPlayMedia(videoItems, idx) }
                                )
                            }
                        }
                    }

                    LibraryTab.MUSIC -> {
                        if (audioItems.isEmpty() && hasMediaPermission && !isScanning) {
                            item(key = "empty_music") {
                                CompactEmptyHint("No music or audio files found on this device yet.")
                            }
                        } else {
                            itemsIndexed(audioItems, key = { _, it -> it.id }) { idx, item ->
                                MediaRowCard(
                                    item = item,
                                    onClick = { onPlayMedia(audioItems, idx) }
                                )
                            }
                        }
                    }

                    LibraryTab.STREAMS -> {
                        item(key = "custom_stream") {
                            PrismSurfaceCard(
                                onClick = { showStreamDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("custom_stream_card")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(theme.primary.copy(alpha = 0.22f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Public, contentDescription = null, tint = theme.primary)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        PrismText("Play Network Stream URL", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "HLS (.m3u8), MP4, MKV, MP3 live streaming",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = theme.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                        itemsIndexed(OpenSourceStreams.curated, key = { _, it -> it.id }) { idx, stream ->
                            MediaRowCard(
                                item = stream,
                                onClick = { onPlayMedia(OpenSourceStreams.curated, idx) }
                            )
                        }
                    }
                }
            }
        }

        val activeItem = playbackState.currentItem
        if (activeItem != null) {
            MiniPlayerDock(
                item = activeItem,
                state = playbackState,
                onOpenPlayer = onOpenFullPlayer,
                onTogglePlay = onTogglePlayPause,
                onSeek = onSeek,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            )
        }
    }

    if (showStreamDialog) {
        StreamUrlDialog(
            onDismiss = { showStreamDialog = false },
            onPlay = { title, url ->
                showStreamDialog = false
                onAddAndPlayStream(title, url)
            }
        )
    }
}

@Composable
private fun CompactEmptyHint(text: String) {
    val theme = LocalPrismTheme.current
    PrismSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = theme.textSecondary,
            modifier = Modifier.padding(18.dp)
        )
    }
}

@Composable
private fun FolderCard(
    folder: MediaFolder,
    onClick: () -> Unit,
    onRemove: (() -> Unit)?
) {
    val theme = LocalPrismTheme.current
    PrismSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("folder_card_${folder.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PrismFolderIcon(isHidden = folder.isHidden, size = 52.dp)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrismText(
                        text = folder.name,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (folder.isHidden) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = theme.accent.copy(alpha = 0.22f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, theme.accent.copy(alpha = 0.65f))
                        ) {
                            Text(
                                "HIDDEN",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.accent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${folder.videoCount} videos • ${folder.audioCount} audio",
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.textSecondary
                )
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove folder", tint = theme.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun MediaRowCard(
    item: MediaItemModel,
    onClick: () -> Unit
) {
    val theme = LocalPrismTheme.current
    PrismSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("media_card_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 74.dp, height = 50.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(theme.primary.copy(alpha = 0.30f), theme.secondary.copy(alpha = 0.24f))
                        )
                    )
                    .border(1.dp, theme.borderColor.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (item.kind == MediaKind.VIDEO) Icons.Rounded.Movie else Icons.Rounded.MusicNote,
                    contentDescription = item.kind.name,
                    tint = theme.primary,
                    modifier = Modifier.size(24.dp)
                )
                if (item.durationMs > 0L) {
                    Text(
                        text = formatDuration(item.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .background(Color(0xAA000000), RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                PrismText(text = item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                Spacer(Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.folderName,
                        style = MaterialTheme.typography.bodySmall,
                        color = theme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.resolutionLabel.isNotBlank()) {
                        Text(
                            text = "• ${item.resolutionLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.primary
                        )
                    } else if (item.sizeBytes > 0L) {
                        Text(
                            text = "• ${formatFileSize(item.sizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = theme.textSecondary
                        )
                    }
                    if (item.isHidden) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Hidden item", tint = theme.accent, modifier = Modifier.size(12.dp))
                    }
                }
            }
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = "Play ${item.title}",
                tint = theme.primary,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
private fun MiniPlayerDock(
    item: MediaItemModel,
    state: PlaybackUiState,
    onOpenPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPrismTheme.current
    PrismSurfaceCard(
        isFooter = true,
        onClick = onOpenPlayer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("mini_player_dock")
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(theme.primary.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.kind == MediaKind.VIDEO) Icons.Rounded.Movie else Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = theme.primary
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    PrismText(item.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (state.isPlaying) "Playing • Tap to expand" else "Paused • Background ready",
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.textSecondary
                    )
                }
                IconButton(onClick = onTogglePlay, modifier = Modifier.testTag("mini_play_pause_btn")) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = theme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            PrismMediaProgressBar(
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                bufferedMs = state.bufferedMs,
                onSeek = onSeek,
                showTimes = true
            )
        }
    }
}

@Composable
private fun StreamUrlDialog(
    onDismiss: () -> Unit,
    onPlay: (String, String) -> Unit
) {
    val theme = LocalPrismTheme.current
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = theme.menuBg,
        title = { PrismText("Play Network Stream", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("https://... (.mp4 / .m3u8 / .mp3)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stream_url_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onPlay(title, url) },
                modifier = Modifier.testTag("stream_play_confirm_btn")
            ) {
                Text("Play Now", color = theme.primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = theme.textSecondary)
            }
        }
    )
}
