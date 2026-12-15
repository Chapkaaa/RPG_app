package app.liferpg.core.data.notes

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract

/** Storage Access Framework glue for the folder picked with `ACTION_OPEN_DOCUMENT_TREE`. */
object NotesFolderAccess {

    /** Keeps read/write access across reboots and returns a human-readable folder label. */
    fun persist(resolver: ContentResolver, tree: Uri): String {
        resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        return label(resolver, tree)
    }

    /** "Documents/Vault" for primary storage ids like `primary:Documents/Vault`, else the display name. */
    fun label(resolver: ContentResolver, tree: Uri): String {
        val docId = DocumentsContract.getTreeDocumentId(tree)
        val pathPart = docId.substringAfter(':', "")
        if (docId.contains(':') && pathPart.isNotEmpty()) return pathPart
        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
        return runCatching {
            resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: docId
    }

    /** True if the app still holds the persisted permission (the user can revoke it in system settings). */
    fun hasAccess(resolver: ContentResolver, tree: String): Boolean =
        resolver.persistedUriPermissions.any { it.uri.toString() == tree && it.isReadPermission && it.isWritePermission }
}
