package com.example.guidedcomic

import android.content.Context
import android.net.Uri
import com.github.junrar.Archive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

object ComicArchiveExtractor {

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp")

    suspend fun extractComic(context: Context, uri: Uri, displayName: String): List<ComicPage> =
        withContext(Dispatchers.IO) {
            val cacheFolder = File(context.cacheDir, "current_comic").apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }

            val isCbr = displayName.endsWith(".cbr", ignoreCase = true) ||
                    displayName.endsWith(".rar", ignoreCase = true)

            val extractedFiles = if (isCbr) {
                extractRar(context, uri, cacheFolder)
            } else {
                extractZip(context, uri, cacheFolder)
            }

            val sortedFiles = extractedFiles.sortedWith { a, b ->
                naturalCompare(a.name, b.name)
            }

            sortedFiles.mapIndexed { index, file ->
                ComicPage(
                    index = index,
                    file = file,
                    panels = PanelDetector.detectPanels(file)
                )
            }
        }

    private fun extractZip(context: Context, uri: Uri, targetDir: File): List<File> {
        val result = mutableListOf<File>()
        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            ZipInputStream(inputStream).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory && !name.contains("__MACOSX") && isImage(name)) {
                        val outFile = File(targetDir, File(name).name)
                        FileOutputStream(outFile).use { out -> zip.copyTo(out) }
                        result.add(outFile)
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        return result
    }

    private fun extractRar(context: Context, uri: Uri, targetDir: File): List<File> {
        val result = mutableListOf<File>()
        val tempRar = File(targetDir, "temp.cbr")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempRar).use { output -> input.copyTo(output) }
        }

        Archive(tempRar).use { archive ->
            var header = archive.nextFileHeader()
            while (header != null) {
                val name = header.fileName
                if (!header.isDirectory && isImage(name)) {
                    val outFile = File(targetDir, File(name).name)
                    FileOutputStream(outFile).use { out ->
                        archive.extractFile(header, out)
                    }
                    result.add(outFile)
                }
                header = archive.nextFileHeader()
            }
        }
        tempRar.delete()
        return result
    }

    private fun isImage(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in imageExtensions
    }

    private fun naturalCompare(a: String, b: String): Int {
        val re = Regex("(\\d+|\\D+)")
        val partsA = re.findAll(a).map { it.value }.toList()
        val partsB = re.findAll(b).map { it.value }.toList()
        for (i in 0 until minOf(partsA.size, partsB.size)) {
            val pA = partsA[i]
            val pB = partsB[i]
            val cmp = if (pA[0].isDigit() && pB[0].isDigit()) {
                pA.toIntOrNull()?.compareTo(pB.toIntOrNull() ?: 0) ?: pA.compareTo(pB)
            } else {
                pA.compareTo(pB, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return partsA.size.compareTo(partsB.size)
    }
}
