package fr.sonfire.downloader.storage

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import java.io.File

class StorageExporter(private val context: Context) {
    fun export(source: File, mimeType: String?, requestedName: String, folder: String? = null, checkActive: () -> Unit = {}): Uri {
        checkActive()
        val tree = DestinationPreferences(context).selectedTree()
        if (tree == null && source.length() > context.filesDir.usableSpace - 4L * 1024 * 1024) error("ENOSPC")
        val segments = fr.sonfire.downloader.domain.ExportOrganization.segments(folder)
        return if (tree != null) exportToTree(source, tree, mimeType, requestedName, segments, checkActive)
        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) exportToMediaStore(source, mimeType, requestedName, segments, checkActive)
        else error("Choisissez un dossier de destination dans les réglages.")
    }

    private fun exportToTree(source: File, tree: Uri, mimeType: String?, requestedName: String, segments: List<String>, checkActive: () -> Unit): Uri {
        val resolver = context.contentResolver
        var parentId = DocumentsContract.getTreeDocumentId(tree)
        var parent = DocumentsContract.buildDocumentUriUsingTree(tree, parentId)
        for (segment in segments) {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
            var found: Uri? = null
            resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) if (cursor.getString(1) == segment) {
                    check(cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) { "Un fichier porte déjà le nom du sous-dossier demandé." }
                    found = DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0))
                    break
                }
            } ?: error("Impossible de consulter le dossier choisi.")
            parent = found ?: DocumentsContract.createDocument(resolver, parent, DocumentsContract.Document.MIME_TYPE_DIR, segment)
                ?: error("Impossible de créer le sous-dossier.")
            parentId = DocumentsContract.getDocumentId(parent)
        }
        val existing = childNames(tree, parentId)
        val name = uniqueName(requestedName, existing)
        val target = DocumentsContract.createDocument(resolver, parent, mimeType ?: "application/octet-stream", name)
            ?: error("Impossible de créer le fichier dans le dossier choisi.")
        try {
            resolver.openOutputStream(target, "w")?.use { output -> source.inputStream().use { CancellableCopy.copy(it, output, checkActive) } }
                ?: error("Impossible d’ouvrir le fichier de destination.")
        } catch (error: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, target) }
            throw error
        }
        return target
    }

    private fun childNames(tree: Uri, parentId: String): Set<String> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        return buildSet {
            context.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun exportToMediaStore(source: File, mimeType: String?, requestedName: String, segments: List<String>, checkActive: () -> Unit): Uri {
        val resolver = context.contentResolver
        val collection = collectionFor(mimeType)
        val root = when {
            mimeType?.startsWith("video/") == true -> "Movies/SonFire"
            mimeType?.startsWith("audio/") == true -> "Music/SonFire"
            mimeType?.startsWith("image/") == true -> "Pictures/SonFire"
            else -> "Download/SonFire"
        }
        val relativePath = (listOf(root) + segments).joinToString("/")
        val existing = mutableSetOf<String>()
        resolver.query(collection, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), "${MediaStore.MediaColumns.RELATIVE_PATH}=?", arrayOf("$relativePath/"), null)?.use { c ->
            while (c.moveToNext()) existing += c.getString(0)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, uniqueName(requestedName, existing))
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType ?: "application/octet-stream")
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val target = resolver.insert(collection, values) ?: error("Impossible de créer le fichier dans le stockage partagé.")
        try {
            resolver.openOutputStream(target, "w")?.use { output -> source.inputStream().use { CancellableCopy.copy(it, output, checkActive) } }
                ?: error("Impossible d’ouvrir le stockage partagé.")
            resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (error: Exception) {
            resolver.delete(target, null, null)
            throw error
        }
        return target
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun collectionFor(mimeType: String?): Uri = when {
        mimeType?.startsWith("video/") == true -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        mimeType?.startsWith("audio/") == true -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        mimeType?.startsWith("image/") == true -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    }

    companion object {
        fun uniqueName(requested: String, existing: Set<String>): String {
            if (requested !in existing) return requested
            val dot = requested.lastIndexOf('.').takeIf { it > 0 } ?: requested.length
            val base = requested.substring(0, dot); val extension = requested.substring(dot)
            var suffix = 1
            while ("$base ($suffix)$extension" in existing) suffix++
            return "$base ($suffix)$extension"
        }
    }
}
