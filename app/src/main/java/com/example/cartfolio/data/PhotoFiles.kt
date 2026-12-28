package com.example.cartfolio.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** Photos the user takes are kept in the app's private storage. */
object PhotoFiles {

    fun newFile(context: Context): File {
        val dir = File(context.filesDir, "photos").apply { mkdirs() }
        return File(dir, "photo_${System.currentTimeMillis()}.jpg")
    }

    /** A Uri the camera app is allowed to write the photo into. */
    fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /** Copies a picked image (e.g. from the gallery) into private storage. */
    fun copyIn(context: Context, source: Uri): File? {
        val out = newFile(context)
        return try {
            val input = context.contentResolver.openInputStream(source) ?: return null
            input.use { inp -> out.outputStream().use { inp.copyTo(it) } }
            out
        } catch (e: Exception) {
            out.delete()
            null
        }
    }

    fun delete(path: String?) {
        if (path != null) File(path).delete()
    }
}
