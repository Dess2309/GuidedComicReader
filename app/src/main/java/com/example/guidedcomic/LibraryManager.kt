package com.example.guidedcomic

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.github.junrar.Archive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

data class LibraryItem(
    val title: String,
    val uri: Uri,
    val isCbr: Boolean,
    val coverFile: File?
)

object LibraryManager {

    private const val PREFS = "comic_library_prefs"
    private const val KEY_TREE_URI = "folder_tree_uri"
    private val imageExts = setOf("jpg", "jpeg", "png", "webp")

    fun saveFolderUri(context: Context, uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(uri, flags)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TREE_URI, uri.toString())
            .apply()
    }

    fun getSavedFolderUri(context: Context): Uri? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_TREE_URI, null) ?: return null
        return Uri.parse(raw)
    }

    suspend fun scanLibrary(context: Context, treeUri: Uri): List<LibraryItem> =
        withContext(Dispatchers.IO) {
            val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
            val items = mutableListOf<LibraryItem>()
            val coversDir = File(context.cacheDir, "covers").apply { mkdirs() }

            collectComics(root, context, coversDir, items)
            items.sortedBy { it.title.lowercase() }
        }

    private fun collectComics(
        dir: DocumentFile,
        context: Context,
        coversDir: File,
        out: MutableList<LibraryItem>
    ) {
        for (doc in dir.listFiles()) {
            if (doc.isDirectory) {
                collectComics(doc, context, coversDir, out)
            } else {
                val name = doc.name ?: continue
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext == "cbz" || ext == "cbr" || ext == "zip" || ext == "rar") {
                    val isCbr = ext == "cbr" || ext == "rar"
                    val coverFile = extractOrGetCover(context, doc.uri, name, isCbr, coversDir)
                    out.add(
                        LibraryItem(
                            title = name.substringBeforeLast('.'),
                            uri = doc.uri,
                            isCbr = isCbr,
                            coverFile = coverFile
                        )
                    )
                }
            }
        }
    }

    private fun extractOrGetCover(
        context: Context,
        uri: Uri,
        fileName: String,
        isCbr: Boolean,
        coversDir: File
    ): File? {
        val coverTarget = File(coversDir, "${fileName.hashCode()}.jpg")
        if (coverTarget.exists() && coverTarget.length() > 0) return coverTarget

        return try {
            if (isCbr) {
                val tempRar = File(coversDir, "tmp_${fileName.hashCode()}.cbr")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempRar).use { output -> input.copyTo(output) }
                }
                Archive(tempRar).use { archive ->
                    var header = archive.nextFileHeader()
                    while (header != null) {
                        val hName = header.fileName
                        if (!header.isDirectory && isImage(hName)) {
                            FileOutputStream(coverTarget).use { out ->
                                archive.extractFile(header, out)
                            }
                            break
                        }
                        header = archive.nextFileHeader()
                    }
                }
                tempRar.delete()
            } else {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    ZipInputStream(input).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory && !entry.name.contains("__MACOSX") && isImage(entry.name)) {
                                FileOutputStream(coverTarget).use { out -> zip.copyTo(out) }
                                break
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                    }
                }
            }
            if (coverTarget.exists()) coverTarget else null
        } catch (_: Exception) {
            null
        }
    }

    private fun isImage(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in imageExts
}
