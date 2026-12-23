package com.mathdesign.app

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.util.UUID

/** Grants the camera access to one private capture file at a time. */
class CaptureProvider : ContentProvider() {
    companion object {
        fun create(context: android.content.Context): Uri {
            val directory = File(context.cacheDir, "captures").apply { mkdirs() }
            val file = File(directory, "${UUID.randomUUID()}.jpg").apply { createNewFile() }
            return Uri.Builder().scheme("content").authority("${context.packageName}.capture")
                .appendPath(file.name).build()
        }

        fun file(context: android.content.Context, uri: Uri): File {
            val name = uri.lastPathSegment.orEmpty()
            require(uri.scheme == "content" && uri.authority == "${context.packageName}.capture" &&
                uri.pathSegments.size == 1 && name.matches(Regex("[0-9a-f-]{36}\\.jpg")))
            return File(File(context.cacheDir, "captures"), name)
        }
    }

    override fun onCreate() = true
    override fun getType(uri: Uri) = "image/jpeg"
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val target = file(requireNotNull(context), uri)
        val flags = when (mode) {
            "r" -> ParcelFileDescriptor.MODE_READ_ONLY
            "w", "wt" -> ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE
            "rw", "rwt" -> ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE
            else -> throw IllegalArgumentException("Unsupported file mode")
        }
        return ParcelFileDescriptor.open(target, flags)
    }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val target = file(requireNotNull(context), uri)
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(columns).apply {
            addRow(columns.map { when (it) {
                OpenableColumns.DISPLAY_NAME -> target.name
                OpenableColumns.SIZE -> target.length()
                else -> null
            } })
        }
    }
    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
}
