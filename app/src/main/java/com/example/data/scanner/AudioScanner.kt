package com.example.data.scanner

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.data.local.db.ImportedTrackEntity
import com.example.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

class AudioScanner(private val context: Context) {

    private val supportedExtensions = setOf("mp3", "wav", "aac", "flac", "ogg", "m4a", "opus", "webm")

    suspend fun scanDeviceAudio(): List<Song> = withContext(Dispatchers.IO) {
        val discovered = LinkedHashMap<String, Song>()

        val contentUris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                MediaStore.getExternalVolumeNames(context)
                    .map { volumeName -> MediaStore.Audio.Media.getContentUri(volumeName) }
            }.getOrDefault(listOf(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI))
        } else {
            listOf(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.IS_MUSIC,
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 10000"

        for (collectionUri in contentUris) {
            runCatching {
                context.contentResolver.query(
                    collectionUri,
                    projection,
                    selection,
                    null,
                    "${MediaStore.Audio.Media.TITLE} ASC",
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                    val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                    val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                    val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                    val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val duration = cursor.getLong(durationCol).coerceAtLeast(0L)
                        if (duration < 3000L) continue // skip tiny notification pings/clicks

                        val rawTitle = cursor.getString(titleCol).orEmpty().trim()
                        val rawArtist = cursor.getString(artistCol).orEmpty().trim()
                        val rawAlbum = cursor.getString(albumCol).orEmpty().trim()
                        val albumId = cursor.getLong(albumIdCol)
                        val mime = cursor.getString(mimeCol).orEmpty().ifBlank { "audio/mpeg" }
                        val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                        val path = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                        val folder = if (path.isNotBlank()) File(path).parentFile?.name.orEmpty() else "Device"

                        val songUri = ContentUris.withAppendedId(collectionUri, id).toString()
                        val artUri = if (albumId > 0L) {
                            ContentUris.withAppendedId(
                                Uri.parse("content://media/external/audio/albumart"),
                                albumId,
                            ).toString()
                        } else {
                            null
                        }

                        val songId = "ms_$id"
                        discovered[songId] = Song(
                            id = songId,
                            uri = songUri,
                            title = rawTitle.ifBlank { File(path).nameWithoutExtension.ifBlank { "Unknown Track" } },
                            artist = cleanUnknown(rawArtist, "Unknown Artist"),
                            album = cleanUnknown(rawAlbum, "Unknown Album"),
                            albumId = albumId,
                            durationMs = duration,
                            trackNumber = cursor.getInt(trackCol),
                            year = cursor.getInt(yearCol),
                            dateAddedSec = cursor.getLong(dateCol),
                            mimeType = mime,
                            sizeBytes = size,
                            artworkUri = artUri,
                            sourceFolder = folder,
                            isSafImported = false,
                        )
                    }
                }
            }
        }
        discovered.values.toList()
    }

    suspend fun importAudioUris(uris: List<Uri>): List<ImportedTrackEntity> = withContext(Dispatchers.IO) {
        val result = mutableListOf<ImportedTrackEntity>()
        for (uri in uris) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            extractTrackEntity(uri, "Imported")?.let { result.add(it) }
        }
        result
    }

    suspend fun importAudioFolder(treeUri: Uri): List<ImportedTrackEntity> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val collected = mutableListOf<ImportedTrackEntity>()
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val folderName = rootDocId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Folder" }
        scanDocumentTree(treeUri, rootDocId, folderName, collected, depth = 0)
        collected
    }

    private fun scanDocumentTree(
        treeUri: Uri,
        parentDocId: String,
        folderName: String,
        output: MutableList<ImportedTrackEntity>,
        depth: Int,
    ) {
        if (depth > 4) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idCol)
                    val displayName = cursor.getString(nameCol).orEmpty()
                    val mime = cursor.getString(mimeCol).orEmpty()
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        scanDocumentTree(treeUri, docId, displayName.ifBlank { folderName }, output, depth + 1)
                    } else {
                        val ext = displayName.substringAfterLast('.', "").lowercase()
                        if (mime.startsWith("audio/") || ext in supportedExtensions) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            extractTrackEntity(docUri, folderName)?.let { output.add(it) }
                        }
                    }
                }
            }
        }
    }

    private fun extractTrackEntity(uri: Uri, folderName: String): ImportedTrackEntity? {
        val hashId = "saf_${sha1Short(uri.toString())}"
        var displayName = "Audio Track"
        var sizeBytes = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { c ->
                if (c.moveToFirst()) {
                    val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nIdx >= 0) displayName = c.getString(nIdx).orEmpty().ifBlank { displayName }
                    if (sIdx >= 0) sizeBytes = c.getLong(sIdx).coerceAtLeast(0L)
                }
            }
        }

        val mime = context.contentResolver.getType(uri) ?: "audio/mpeg"
        var title = displayName.substringBeforeLast('.')
        var artist = "Unknown Artist"
        var album = folderName.ifBlank { "Imported Audio" }
        var durationMs = 0L
        var artworkPath: String? = null

        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }?.let { title = it.trim() }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }?.let { artist = it.trim() }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() }?.let { album = it.trim() }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.let { durationMs = it.coerceAtLeast(0L) }
            val embeddedArt = retriever.embeddedPicture
            if (embeddedArt != null && embeddedArt.isNotEmpty()) {
                val artDir = File(context.filesDir, "artwork").apply { mkdirs() }
                val artFile = File(artDir, "$hashId.jpg")
                FileOutputStream(artFile).use { it.write(embeddedArt) }
                artworkPath = Uri.fromFile(artFile).toString()
            }
        }
        runCatching { retriever.release() }

        return ImportedTrackEntity(
            id = hashId,
            uri = uri.toString(),
            title = title.ifBlank { "Audio Track" },
            artist = cleanUnknown(artist, "Unknown Artist"),
            album = cleanUnknown(album, "Imported Audio"),
            durationMs = durationMs,
            mimeType = mime,
            sizeBytes = sizeBytes,
            dateAddedSec = System.currentTimeMillis() / 1000L,
            artworkPath = artworkPath,
            sourceFolder = folderName,
        )
    }

    private fun cleanUnknown(value: String, fallback: String): String {
        return if (value.isBlank() || value.equals("<unknown>", ignoreCase = true)) fallback else value
    }

    private fun sha1Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }
}
