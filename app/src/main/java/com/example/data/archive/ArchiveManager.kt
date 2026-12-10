package com.example.data.archive

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.github.junrar.Archive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ArchiveEntryInfo(
    val name: String,
    val sizeBytes: Long,
    val isDirectory: Boolean
)

/**
 * Archive engine supporting ZIP inspection/compression, WinZip AES-256 encrypted ZIP creation
 * and extraction (via Zip4j), RAR extraction (via Junrar), and DOCX text reading.
 */
object ArchiveManager {

    suspend fun isZipEncrypted(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val tempFile = copyUriToTempIfNeeded(context, uri, "check_enc_${System.nanoTime()}.zip")
            ?: return@withContext false
        try {
            ZipFile(tempFile).use { zip ->
                zip.isValidZipFile && zip.isEncrypted
            }
        } catch (_: Throwable) {
            false
        } finally {
            if (uri.scheme != "file") tempFile.delete()
        }
    }

    suspend fun createEncryptedAesZip(
        sourceFiles: List<Pair<File, String>>,
        destZip: File,
        password: CharArray
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(password.isNotEmpty()) { "ZIP password cannot be empty" }
            destZip.parentFile?.mkdirs()
            if (destZip.exists()) destZip.delete()

            ZipFile(destZip, password).use { zipFile ->
                sourceFiles.forEach { (file, entryName) ->
                    if (file.exists() && file.isFile) {
                        val safeEntryName = entryName
                            .replace('\\', '/')
                            .substringAfterLast('/')
                            .ifBlank { file.name }
                        val params = ZipParameters().apply {
                            isEncryptFiles = true
                            encryptionMethod = EncryptionMethod.AES
                            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                            compressionMethod = CompressionMethod.DEFLATE
                            compressionLevel = CompressionLevel.NORMAL
                            fileNameInZip = safeEntryName
                        }
                        zipFile.addFile(file, params)
                    }
                }
            }
            destZip
        }
    }

    suspend fun decryptAesZipToDir(
        context: Context,
        uri: Uri,
        password: CharArray,
        targetDir: File
    ): Result<List<File>> = withContext(Dispatchers.IO) {
        val tempFile = copyUriToTempIfNeeded(context, uri, "unlock_${System.nanoTime()}.zip")
            ?: return@withContext Result.failure(IllegalStateException("Unable to read ZIP file"))
        try {
            runCatching {
                targetDir.mkdirs()
                val canonicalTarget = targetDir.canonicalPath + File.separator
                val extractedFiles = mutableListOf<File>()

                ZipFile(tempFile, password).use { zipFile ->
                    require(zipFile.isValidZipFile) { "Invalid ZIP archive" }
                    val headers = zipFile.fileHeaders
                    headers.forEach { header ->
                        val cleanRel = header.fileName.replace('\\', '/')
                        val candidate = File(targetDir, cleanRel)
                        if (!candidate.canonicalPath.startsWith(canonicalTarget)) {
                            throw SecurityException("Blocked unsafe ZIP entry path: $cleanRel")
                        }
                    }
                    zipFile.extractAll(targetDir.absolutePath)
                    headers.forEach { header ->
                        if (!header.isDirectory) {
                            val out = File(targetDir, header.fileName.replace('\\', '/'))
                            if (out.exists() && out.isFile) {
                                extractedFiles += out
                            }
                        }
                    }
                }
                extractedFiles
            }
        } finally {
            if (uri.scheme != "file") tempFile.delete()
        }
    }

    suspend fun listEntries(context: Context, uriString: String, fileName: String): List<ArchiveEntryInfo> =
        withContext(Dispatchers.IO) {
            val uri = Uri.parse(uriString)
            val isRar = fileName.endsWith(".rar", ignoreCase = true)
            if (isRar) {
                listRarEntries(context, uri)
            } else {
                listZipEntries(context, uri)
            }
        }

    suspend fun extractArchive(
        context: Context,
        uriString: String,
        fileName: String,
        targetDir: File
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            targetDir.mkdirs()
            val uri = Uri.parse(uriString)
            val isRar = fileName.endsWith(".rar", ignoreCase = true)
            if (isRar) {
                extractRar(context, uri, targetDir)
            } else {
                extractZip(context, uri, targetDir)
            }
        }
    }

    suspend fun compressFilesToZip(
        context: Context,
        items: List<Pair<String, Uri>>,
        destZip: File,
        compressionLevel: Int = Deflater.DEFAULT_COMPRESSION
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            destZip.parentFile?.mkdirs()
            ZipOutputStream(FileOutputStream(destZip).buffered()).use { zos ->
                zos.setLevel(compressionLevel.coerceIn(Deflater.NO_COMPRESSION, Deflater.BEST_COMPRESSION))
                val usedNames = mutableSetOf<String>()

                items.forEach { (displayName, uri) ->
                    val localFile = if (uri.scheme == "file") uri.path?.let { File(it) } else null
                    if (localFile != null && localFile.isDirectory) {
                        localFile.walkTopDown().filter { it.isFile }.forEach { child ->
                            val rel = child.relativeTo(localFile.parentFile ?: localFile).path.replace('\\', '/')
                            if (usedNames.add(rel)) {
                                child.inputStream().use { input ->
                                    zos.putNextEntry(ZipEntry(rel))
                                    input.copyTo(zos)
                                    zos.closeEntry()
                                }
                            }
                        }
                    } else {
                        var entryName = displayName
                        while (!usedNames.add(entryName)) {
                            entryName = "copy_$entryName"
                        }
                        openUriStream(context, uri)?.use { input ->
                            zos.putNextEntry(ZipEntry(entryName))
                            input.copyTo(zos)
                            zos.closeEntry()
                        }
                    }
                }
            }
            destZip
        }
    }

    suspend fun extractDocxPlainText(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            openUriStream(context, uri)?.use { stream ->
                ZipInputStream(stream.buffered()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (entry.name == "word/document.xml") {
                            val parser = Xml.newPullParser()
                            parser.setInput(zis, "UTF-8")
                            val sb = StringBuilder()
                            var event = parser.eventType
                            while (event != XmlPullParser.END_DOCUMENT) {
                                if (event == XmlPullParser.START_TAG && parser.name.endsWith("t")) {
                                    sb.append(parser.nextText())
                                } else if (event == XmlPullParser.END_TAG && parser.name.endsWith("p")) {
                                    sb.append('\n')
                                }
                                event = parser.next()
                            }
                            return@withContext sb.toString().trim()
                        }
                        entry = zis.nextEntry
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun listZipEntries(context: Context, uri: Uri): List<ArchiveEntryInfo> {
        val result = mutableListOf<ArchiveEntryInfo>()
        val temp = copyUriToTempIfNeeded(context, uri, "list_zip_${System.nanoTime()}.zip")
        if (temp != null) {
            val zip4jResult = runCatching {
                ZipFile(temp).use { zip ->
                    if (zip.isValidZipFile) {
                        zip.fileHeaders.take(100).map { h ->
                            ArchiveEntryInfo(
                                name = h.fileName.replace('\\', '/'),
                                sizeBytes = h.uncompressedSize.coerceAtLeast(0L),
                                isDirectory = h.isDirectory
                            )
                        }
                    } else emptyList()
                }
            }.getOrDefault(emptyList())
            if (uri.scheme != "file") temp.delete()
            if (zip4jResult.isNotEmpty()) return zip4jResult
        }

        runCatching {
            openUriStream(context, uri)?.use { stream ->
                ZipInputStream(stream.buffered()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null && result.size < 100) {
                        result += ArchiveEntryInfo(
                            name = entry.name,
                            sizeBytes = entry.size.coerceAtLeast(0L),
                            isDirectory = entry.isDirectory
                        )
                        entry = zis.nextEntry
                    }
                }
            }
        }
        return result
    }

    private fun listRarEntries(context: Context, uri: Uri): List<ArchiveEntryInfo> {
        val result = mutableListOf<ArchiveEntryInfo>()
        val tempFile = copyUriToTempIfNeeded(context, uri, "inspect.rar") ?: return emptyList()
        return try {
            Archive(tempFile).use { archive ->
                archive.fileHeaders.take(100).forEach { header ->
                    result += ArchiveEntryInfo(
                        name = header.fileName.replace('\\', '/'),
                        sizeBytes = header.fullUnpackSize,
                        isDirectory = header.isDirectory
                    )
                }
            }
            result
        } catch (_: Throwable) {
            emptyList()
        } finally {
            if (uri.scheme != "file") tempFile.delete()
        }
    }

    private fun extractZip(context: Context, uri: Uri, targetDir: File): Int {
        var count = 0
        val canonicalTarget = targetDir.canonicalPath + File.separator
        openUriStream(context, uri)?.use { stream ->
            ZipInputStream(stream.buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(targetDir, entry.name)
                    if (!outFile.canonicalPath.startsWith(canonicalTarget)) {
                        throw SecurityException("Blocked unsafe zip entry path: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().buffered().use { out -> zis.copyTo(out) }
                        count++
                    }
                    entry = zis.nextEntry
                }
            }
        } ?: error("Unable to open ZIP stream")
        return count
    }

    private fun extractRar(context: Context, uri: Uri, targetDir: File): Int {
        val sourceFile = copyUriToTempIfNeeded(context, uri, "extract.rar")
            ?: error("Unable to open RAR archive")
        val canonicalTarget = targetDir.canonicalPath + File.separator
        var count = 0
        try {
            Archive(sourceFile).use { archive ->
                if (archive.isEncrypted) {
                    error("Password-protected RAR archives are not supported")
                }
                for (header in archive.fileHeaders) {
                    val cleanName = header.fileName.replace('\\', '/')
                    val outFile = File(targetDir, cleanName)
                    if (!outFile.canonicalPath.startsWith(canonicalTarget)) {
                        throw SecurityException("Blocked unsafe RAR entry path: $cleanName")
                    }
                    if (header.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().buffered().use { out ->
                            archive.extractFile(header, out)
                        }
                        count++
                    }
                }
            }
        } finally {
            if (uri.scheme != "file") sourceFile.delete()
        }
        return count
    }

    private fun copyUriToTempIfNeeded(context: Context, uri: Uri, fallbackName: String): File? {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it) }?.takeIf { it.exists() }
        }
        val tmp = File(context.cacheDir, "tmp_$fallbackName")
        openUriStream(context, uri)?.use { input ->
            tmp.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        return tmp
    }

    private fun openUriStream(context: Context, uri: Uri): InputStream? {
        return if (uri.scheme == "file") {
            uri.path?.let { File(it).inputStream() }
        } else {
            context.contentResolver.openInputStream(uri)
        }
    }
}
