package com.example.data.mime

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import java.io.File
import java.io.InputStream
import java.util.Locale

/** High-level content categories used for workspace filters, analytics charts, and visual badges. */
enum class FileCategory(val label: String) {
    DOCUMENTS("Documents"),
    IMAGES("Images"),
    VIDEO("Video"),
    AUDIO("Audio"),
    ARCHIVES("Archives"),
    CODE("Code"),
    VAULT("Vault"),
    OTHER("Other")
}

/**
 * Resolves accurate MIME types via Android ContentResolver, OOXML-safe magic byte sniffing,
 * and file extension heuristics, plus temp/hidden file detection.
 */
object MimeDetector {

    private val hiddenNames = setOf(".DS_Store", "Thumbs.db", "desktop.ini", ".nomedia", "lost+found")
    private val tempExtensions = setOf("tmp", "temp", "bak", "swp", "part", "crdownload", "cache")
    private val codeExtensions = setOf(
        "kt", "kts", "java", "rs", "ts", "tsx", "js", "jsx", "py", "go",
        "c", "cpp", "h", "hpp", "json", "xml", "yaml", "yml", "toml", "md", "sh", "sql"
    )
    private val archiveExtensions = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "apk")
    private val docExtensions = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "rtf", "odt", "ods", "odp", "epub")
    private val zipContainerNonArchiveExtensions = setOf("docx", "xlsx", "pptx", "odt", "ods", "odp", "epub", "apk", "jar")

    fun isHiddenOrTemp(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.US)
        if (lower.startsWith(".") || lower.endsWith("~")) return true
        if (fileName in hiddenNames) return true
        val ext = lower.substringAfterLast('.', "")
        return ext in tempExtensions
    }

    fun detectMime(context: Context, uri: Uri, displayName: String): String {
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        val resolverType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!resolverType.isNullOrBlank() &&
            resolverType != "application/octet-stream" &&
            !(resolverType == "application/zip" && ext in zipContainerNonArchiveExtensions)
        ) {
            return resolverType
        }
        val headerMime = runCatching {
            context.contentResolver.openInputStream(uri)?.use { sniffMagicBytes(it) }
        }.getOrNull()
        if (!headerMime.isNullOrBlank()) {
            if (headerMime == "application/zip" && ext in zipContainerNonArchiveExtensions) {
                return detectByExtension(displayName)
            }
            return headerMime
        }

        return detectByExtension(displayName)
    }

    fun detectMime(file: File): String {
        if (file.isDirectory) return "inode/directory"
        if (file.name.endsWith(".aethervault", ignoreCase = true)) return "application/x-aether-vault"
        val ext = file.name.substringAfterLast('.', "").lowercase(Locale.US)
        val headerMime = runCatching {
            file.inputStream().use { sniffMagicBytes(it) }
        }.getOrNull()
        if (!headerMime.isNullOrBlank()) {
            if (headerMime == "application/zip" && ext in zipContainerNonArchiveExtensions) {
                return detectByExtension(file.name)
            }
            return headerMime
        }
        return detectByExtension(file.name)
    }

    fun detectByExtension(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isEmpty()) return "application/octet-stream"
        return when (ext) {
            "md" -> "text/markdown"
            "txt" -> "text/plain"
            "csv" -> "text/csv"
            "json" -> "application/json"
            "pdf" -> "application/pdf"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "odt" -> "application/vnd.oasis.opendocument.text"
            "ods" -> "application/vnd.oasis.opendocument.spreadsheet"
            "odp" -> "application/vnd.oasis.opendocument.presentation"
            "rtf" -> "application/rtf"
            "epub" -> "application/epub+zip"
            "zip" -> "application/zip"
            "kt", "kts", "rs", "py", "ts", "tsx", "js", "yaml", "yml", "toml" -> "text/x-$ext"
            "7z" -> "application/x-7z-compressed"
            "rar" -> "application/vnd.rar"
            "mkv" -> "video/x-matroska"
            "flac" -> "audio/flac"
            "apk" -> "application/vnd.android.package-archive"
            "aethervault" -> "application/x-aether-vault"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: "application/octet-stream"
        }
    }

    fun sniffMagicBytes(input: InputStream): String? {
        val header = ByteArray(32)
        val count = input.read(header)
        if (count < 4) return null

        // PDF: %PDF
        if (header[0] == 0x25.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x44.toByte() && header[3] == 0x46.toByte()
        ) return "application/pdf"

        // PNG: 89 50 4E 47
        if (header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
        ) return "image/png"

        // JPEG: FF D8 FF
        if (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
            return "image/jpeg"
        }

        // GIF8
        if (header[0] == 0x47.toByte() && header[1] == 0x49.toByte() &&
            header[2] == 0x46.toByte() && header[3] == 0x38.toByte()
        ) return "image/gif"

        // WEBP: RIFF....WEBP
        if (count >= 12 && header[0] == 0x52.toByte() && header[1] == 0x49.toByte() &&
            header[8] == 0x57.toByte() && header[9] == 0x45.toByte() &&
            header[10] == 0x42.toByte() && header[11] == 0x50.toByte()
        ) return "image/webp"

        // ZIP / DOCX / APK: PK\x03\x04
        if (header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() && header[3] == 0x04.toByte()
        ) return "application/zip"

        // GZIP: 1F 8B
        if (header[0] == 0x1F.toByte() && header[1] == 0x8B.toByte()) return "application/gzip"

        // MP3: ID3 or frame sync
        if ((header[0] == 0x49.toByte() && header[1] == 0x44.toByte() && header[2] == 0x33.toByte()) ||
            (header[0] == 0xFF.toByte() && (header[1].toInt() and 0xE0) == 0xE0)
        ) return "audio/mpeg"

        // MP4: ....ftyp
        if (count >= 8 && header[4] == 0x66.toByte() && header[5] == 0x74.toByte() &&
            header[6] == 0x79.toByte() && header[7] == 0x70.toByte()
        ) return "video/mp4"

        // Vault container: AEF1
        if (header[0] == 0x41.toByte() && header[1] == 0x45.toByte() &&
            header[2] == 0x46.toByte() && header[3] == 0x31.toByte()
        ) return "application/x-aether-vault"

        return null
    }

    fun categorize(mimeType: String, fileName: String, isEncrypted: Boolean): FileCategory {
        if (isEncrypted || mimeType == "application/x-aether-vault") return FileCategory.VAULT
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return when {
            mimeType.startsWith("image/") -> FileCategory.IMAGES
            mimeType.startsWith("video/") -> FileCategory.VIDEO
            mimeType.startsWith("audio/") -> FileCategory.AUDIO
            ext in codeExtensions || mimeType.startsWith("text/x-") || mimeType == "application/json" -> FileCategory.CODE
            ext in docExtensions || mimeType == "application/pdf" || mimeType.startsWith("text/") ||
                mimeType.contains("document") || mimeType.contains("spreadsheet") ||
                mimeType.contains("presentation") || mimeType.contains("wordprocessingml") ||
                mimeType.contains("spreadsheetml") || mimeType.contains("presentationml") -> FileCategory.DOCUMENTS
            mimeType == "application/zip" || mimeType.contains("compressed") || ext in archiveExtensions -> FileCategory.ARCHIVES
            else -> FileCategory.OTHER
        }
    }
}
