package com.example.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.model.MediaFolder
import com.example.model.MediaItemModel
import com.example.model.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class MediaScannerRepository(private val context: Context) {

    private val videoExtensions = setOf(
        "mp4", "mkv", "mov", "avi", "webm", "flv", "wmv", "m4v", "3gp", "ts", "mts", "m3u8"
    )
    private val audioExtensions = setOf(
        "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "amr"
    )

    /**
     * Full automatic background device scan:
     * 1. Queries MediaStore.Video & MediaStore.Audio for all gallery/download/WhatsApp/camera media.
     * 2. Walks accessible public storage roots (including dot-prefixed hidden folders like .secret / .nomedia).
     * 3. Scans any user-added SAF folder trees & app-scoped storage.
     * 4. Merges & deduplicates cleanly while respecting the showHiddenFolders setting (ON by default).
     */
    suspend fun scanAllFolders(
        savedTreeUris: Set<String>,
        savedStreams: Set<String>,
        showHiddenFolders: Boolean
    ): List<MediaFolder> = withContext(Dispatchers.IO) {
        val grouped = linkedMapOf<String, MutableList<MediaItemModel>>()
        val folderNames = mutableMapOf<String, String>()
        val hiddenFlags = mutableMapOf<String, Boolean>()
        val treeUrisByFolder = mutableMapOf<String, String?>()
        val seenKeys = hashSetOf<String>()

        fun addItem(folderKey: String, name: String, isHidden: Boolean, treeUri: String?, item: MediaItemModel, dedupKey: String) {
            if (isHidden && !showHiddenFolders) return
            if (!seenKeys.add(dedupKey)) return
            grouped.getOrPut(folderKey) { mutableListOf() }.add(item)
            folderNames[folderKey] = name
            hiddenFlags[folderKey] = (hiddenFlags[folderKey] ?: false) || isHidden
            if (treeUri != null) treeUrisByFolder[folderKey] = treeUri
        }

        // 1. MediaStore VIDEO (phone Gallery, Camera, Downloads, WhatsApp, Movies, Telegram, etc.)
        scanMediaStoreVideos(showHiddenFolders) { folderPath, folderName, isHidden, item, dedupKey ->
            addItem(folderPath, folderName, isHidden, null, item, dedupKey)
        }

        // 2. MediaStore AUDIO (Music, Recordings, Downloads, WhatsApp Audio, etc.)
        scanMediaStoreAudio(showHiddenFolders) { folderPath, folderName, isHidden, item, dedupKey ->
            addItem(folderPath, folderName, isHidden, null, item, dedupKey)
        }

        // 3. Direct filesystem scan for dot-prefixed hidden folders & .nomedia folders that MediaStore skips
        scanAccessibleFilesystemRoots(showHiddenFolders) { folderPath, folderName, isHidden, item, dedupKey ->
            addItem(folderPath, folderName, isHidden, null, item, dedupKey)
        }

        // 4. User-picked SAF folder trees (persisted across restarts)
        savedTreeUris.forEach { uriString ->
            runCatching {
                val treeUri = Uri.parse(uriString)
                val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                if (rootDoc != null && rootDoc.exists() && rootDoc.isDirectory) {
                    val discovered = mutableMapOf<String, MutableList<MediaItemModel>>()
                    val flags = mutableMapOf<String, Boolean>()
                    scanDocumentTree(
                        doc = rootDoc,
                        currentPath = rootDoc.name ?: "Picked Folder",
                        currentFolderName = rootDoc.name ?: "Picked Folder",
                        insideHidden = (rootDoc.name ?: "").startsWith("."),
                        showHiddenFolders = showHiddenFolders,
                        outItems = discovered,
                        hiddenFlags = flags,
                        depth = 0
                    )
                    discovered.forEach { (folderPath, items) ->
                        val isHidden = flags[folderPath] ?: false
                        val fname = folderPath.substringAfterLast('/')
                        items.forEach { item ->
                            addItem(folderPath, fname, isHidden, uriString, item, "saf:${item.uriString}")
                        }
                    }
                }
            }
        }

        // 5. App-scoped storage directories
        listOfNotNull(context.filesDir, context.getExternalFilesDir(null)).forEach { root ->
            runCatching {
                root.walkTopDown().maxDepth(4).filter { it.isFile }.forEach { file ->
                    val kind = classifyExtension(file.name) ?: return@forEach
                    val parent = file.parentFile ?: return@forEach
                    val relPath = runCatching { parent.relativeTo(root).path }.getOrDefault(parent.name)
                    val isHidden = relPath.split('/').any { it.startsWith(".") } || file.name.startsWith(".")
                    if (isHidden && !showHiddenFolders) return@forEach
                    val item = MediaItemModel(
                        id = "file_${file.absolutePath.hashCode()}",
                        title = file.nameWithoutExtension.ifBlank { file.name },
                        uriString = Uri.fromFile(file).toString(),
                        folderName = parent.name,
                        folderPath = parent.absolutePath,
                        isHidden = isHidden,
                        kind = kind,
                        sizeBytes = file.length(),
                        durationMs = 0L
                    )
                    addItem(
                        folderKey = parent.absolutePath,
                        name = parent.name,
                        isHidden = isHidden,
                        treeUri = null,
                        item = item,
                        dedupKey = file.absolutePath.lowercase()
                    )
                }
            }
        }

        // 6. User-saved network streams
        if (savedStreams.isNotEmpty()) {
            savedStreams.forEach { entry ->
                val parts = entry.split("|", limit = 2)
                if (parts.size != 2 || parts[1].isBlank()) return@forEach
                val url = parts[1]
                val isAudio = audioExtensions.any { url.lowercase().endsWith(".$it") }
                val item = MediaItemModel(
                    id = "stream_${url.hashCode()}",
                    title = parts[0].ifBlank { url.substringAfterLast('/') },
                    uriString = url,
                    folderName = "My Streams",
                    folderPath = "streams://saved",
                    isHidden = false,
                    kind = if (isAudio) MediaKind.AUDIO else MediaKind.VIDEO,
                    resolutionLabel = "Stream",
                    isStream = true
                )
                addItem("streams://saved", "My Streams", false, null, item, "stream:$url")
            }
        }

        grouped.map { (path, items) ->
            MediaFolder(
                path = path,
                name = folderNames[path] ?: path.substringAfterLast('/'),
                isHidden = hiddenFlags[path] ?: false,
                treeUriString = treeUrisByFolder[path],
                items = items.sortedBy { it.title.lowercase() }
            )
        }.sortedWith(compareByDescending<MediaFolder> { it.isHidden }.thenBy { it.name.lowercase() })
    }

    private fun scanMediaStoreVideos(
        showHiddenFolders: Boolean,
        onFound: (folderPath: String, folderName: String, isHidden: Boolean, item: MediaItemModel, dedupKey: String) -> Unit
    ) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.TITLE)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            @Suppress("DEPRECATION")
            add(MediaStore.Video.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val hCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                } else -1
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol) ?: "Video" else "Video"
                    val title = if (titleCol >= 0) cursor.getString(titleCol)?.takeIf { it.isNotBlank() } else null
                    val dur = if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val height = if (hCol >= 0) cursor.getInt(hCol) else 0
                    val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val relPath = if (relCol >= 0) cursor.getString(relCol) else null
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) else null

                    val parentPath = rawPath?.let { File(it).parent }
                        ?: relPath?.trimEnd('/')
                        ?: bucket
                        ?: "Videos"
                    val folderName = bucket?.takeIf { it.isNotBlank() }
                        ?: parentPath.substringAfterLast('/').ifBlank { "Videos" }
                    val isHidden = parentPath.split('/').any { it.startsWith(".") } || displayName.startsWith(".")
                    if (isHidden && !showHiddenFolders) continue

                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val resLabel = when {
                        height >= 2160 -> "4K"
                        height >= 1440 -> "2K"
                        height >= 1080 -> "1080p"
                        height >= 720 -> "720p"
                        height > 0 -> "${height}p"
                        else -> ""
                    }
                    val item = MediaItemModel(
                        id = "msv_$id",
                        title = title ?: displayName.substringBeforeLast('.').ifBlank { displayName },
                        uriString = contentUri.toString(),
                        folderName = folderName,
                        folderPath = parentPath,
                        isHidden = isHidden,
                        kind = MediaKind.VIDEO,
                        sizeBytes = size,
                        durationMs = dur,
                        resolutionLabel = resLabel
                    )
                    val dedup = rawPath?.lowercase() ?: contentUri.toString()
                    onFound(parentPath, folderName, isHidden, item, dedup)
                }
            }
        }
    }

    private fun scanMediaStoreAudio(
        showHiddenFolders: Boolean,
        onFound: (folderPath: String, folderName: String, isHidden: Boolean, item: MediaItemModel, dedupKey: String) -> Unit
    ) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                } else -1
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol) ?: "Audio" else "Audio"
                    val title = if (titleCol >= 0) cursor.getString(titleCol)?.takeIf { it.isNotBlank() } else null
                    val dur = if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val relPath = if (relCol >= 0) cursor.getString(relCol) else null
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) else null

                    val parentPath = rawPath?.let { File(it).parent }
                        ?: relPath?.trimEnd('/')
                        ?: bucket
                        ?: "Music"
                    val folderName = bucket?.takeIf { it.isNotBlank() }
                        ?: parentPath.substringAfterLast('/').ifBlank { "Music" }
                    val isHidden = parentPath.split('/').any { it.startsWith(".") } || displayName.startsWith(".")
                    if (isHidden && !showHiddenFolders) continue

                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val item = MediaItemModel(
                        id = "msa_$id",
                        title = title ?: displayName.substringBeforeLast('.').ifBlank { displayName },
                        uriString = contentUri.toString(),
                        folderName = folderName,
                        folderPath = parentPath,
                        isHidden = isHidden,
                        kind = MediaKind.AUDIO,
                        sizeBytes = size,
                        durationMs = dur
                    )
                    val dedup = rawPath?.lowercase() ?: contentUri.toString()
                    onFound(parentPath, folderName, isHidden, item, dedup)
                }
            }
        }
    }

    private fun scanAccessibleFilesystemRoots(
        showHiddenFolders: Boolean,
        onFound: (folderPath: String, folderName: String, isHidden: Boolean, item: MediaItemModel, dedupKey: String) -> Unit
    ) {
        val extRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull() ?: return
        val rootsToWalk = linkedSetOf(
            File(extRoot, "DCIM"),
            File(extRoot, "Movies"),
            File(extRoot, "Music"),
            File(extRoot, "Download"),
            File(extRoot, "Podcasts"),
            File(extRoot, "Audiobooks"),
            File(extRoot, "Recordings")
        )
        // Also discover top-level .dot hidden folders on shared storage!
        runCatching {
            extRoot.listFiles()?.forEach { child ->
                if (child.isDirectory && (child.name.startsWith(".") || showHiddenFolders)) {
                    rootsToWalk.add(child)
                }
            }
        }

        rootsToWalk.forEach { dir ->
            if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return@forEach
            val pathName = dir.name
            if (pathName.equals("Android", ignoreCase = true)) return@forEach
            val rootHidden = pathName.startsWith(".")
            if (rootHidden && !showHiddenFolders) return@forEach
            runCatching {
                dir.walkTopDown()
                    .onEnter { sub ->
                        val name = sub.name
                        if (name.equals("Android", ignoreCase = true)) return@onEnter false
                        if (name.startsWith(".") && !showHiddenFolders) return@onEnter false
                        true
                    }
                    .maxDepth(4)
                    .filter { it.isFile }
                    .forEach { file ->
                        val kind = classifyExtension(file.name) ?: return@forEach
                        val parent = file.parentFile ?: return@forEach
                        val rel = runCatching { parent.relativeTo(extRoot).path }.getOrDefault(parent.name)
                        val isHidden = rootHidden || rel.split('/').any { it.startsWith(".") } || file.name.startsWith(".")
                        if (isHidden && !showHiddenFolders) return@forEach
                        val item = MediaItemModel(
                            id = "fs_${file.absolutePath.hashCode()}",
                            title = file.nameWithoutExtension.ifBlank { file.name },
                            uriString = Uri.fromFile(file).toString(),
                            folderName = parent.name,
                            folderPath = parent.absolutePath,
                            isHidden = isHidden,
                            kind = kind,
                            sizeBytes = file.length(),
                            durationMs = 0L
                        )
                        onFound(parent.absolutePath, parent.name, isHidden, item, file.absolutePath.lowercase())
                    }
            }
        }
    }

    private fun scanDocumentTree(
        doc: DocumentFile,
        currentPath: String,
        currentFolderName: String,
        insideHidden: Boolean,
        showHiddenFolders: Boolean,
        outItems: MutableMap<String, MutableList<MediaItemModel>>,
        hiddenFlags: MutableMap<String, Boolean>,
        depth: Int
    ) {
        if (depth > 4) return
        val children = runCatching { doc.listFiles() }.getOrNull() ?: return
        for (child in children) {
            val name = child.name ?: continue
            val childHidden = insideHidden || name.startsWith(".")
            if (child.isDirectory) {
                if (!childHidden || showHiddenFolders) {
                    scanDocumentTree(
                        doc = child,
                        currentPath = "$currentPath/$name",
                        currentFolderName = name,
                        insideHidden = childHidden,
                        showHiddenFolders = showHiddenFolders,
                        outItems = outItems,
                        hiddenFlags = hiddenFlags,
                        depth = depth + 1
                    )
                }
            } else if (child.isFile) {
                val kind = classifyMimeOrExt(child.type, name) ?: continue
                if (childHidden && !showHiddenFolders) continue
                val uri = child.uri
                val item = MediaItemModel(
                    id = "saf_${uri.toString().hashCode()}",
                    title = name.substringBeforeLast('.').ifBlank { name },
                    uriString = uri.toString(),
                    folderName = currentFolderName,
                    folderPath = currentPath,
                    isHidden = childHidden,
                    kind = kind,
                    sizeBytes = child.length(),
                    durationMs = 0L
                )
                outItems.getOrPut(currentPath) { mutableListOf() }.add(item)
                hiddenFlags[currentPath] = insideHidden
            }
        }
    }

    fun resolveSingleDocument(uri: Uri): MediaItemModel? {
        var name = uri.lastPathSegment ?: "Media Item"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        }
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        val kind = classifyMimeOrExt(mime, name) ?: MediaKind.VIDEO
        return MediaItemModel(
            id = "picked_${uri.toString().hashCode()}",
            title = name.substringBeforeLast('.').ifBlank { name },
            uriString = uri.toString(),
            folderName = "Opened File",
            folderPath = "picked://single",
            isHidden = name.startsWith("."),
            kind = kind,
            sizeBytes = size,
            durationMs = readLocalDuration(uri)
        )
    }

    private fun readLocalDuration(uri: Uri): Long {
        return runCatching {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, uri)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            retriever.release()
            dur
        }.getOrDefault(0L)
    }

    private fun classifyMimeOrExt(mime: String?, name: String): MediaKind? {
        if (mime != null) {
            if (mime.startsWith("video/")) return MediaKind.VIDEO
            if (mime.startsWith("audio/")) return MediaKind.AUDIO
        }
        return classifyExtension(name)
    }

    private fun classifyExtension(name: String): MediaKind? {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when {
            ext in videoExtensions -> MediaKind.VIDEO
            ext in audioExtensions -> MediaKind.AUDIO
            else -> null
        }
    }
}
