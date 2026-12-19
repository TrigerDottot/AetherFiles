package com.example.network

import android.util.Base64
import android.util.Xml
import com.example.data.db.CloudConnectionEntity
import com.example.data.prefs.SshAuthMode
import com.example.security.CryptoManager
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.Properties
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Supported remote mount protocols for browsing, uploading, downloading, and background sync.
 */
enum class CloudProvider(val label: String, val defaultPort: Int, val endpointHint: String) {
    /** SSH File Transfer Protocol powered by JSch. */
    SFTP("SFTP (SSH)", 22, "sftp.example.com"),

    /** HTTP/HTTPS WebDAV server (Nextcloud, ownCloud, Synology NAS, Caddy, Apache). */
    WEBDAV("WebDAV (Nextcloud / NAS)", 443, "https://nas.example.com/remote.php/dav/files/user")
}

/**
 * Normalized metadata describing an entry inside a remote SFTP or WebDAV directory listing.
 */
data class RemoteEntry(
    val name: String,
    val remotePathOrId: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val mimeType: String,
    val lastModifiedMs: Long = 0L
)

data class RemoteEntryDetails(
    val entry: RemoteEntry,
    val sha256Hex: String?
)

/**
 * Remote storage client supporting SFTP (JSch password & SSH Key) and WebDAV (HTTP/HTTPS
 * `PROPFIND`/`MKCOL`/`PUT`/`GET`) using a shared pooled [OkHttpClient].
 */
class RemoteStorageService {

    private val httpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 32
                maxRequestsPerHost = 8
            }
        )
        .connectionPool(ConnectionPool(5, 5, TimeUnit.MINUTES))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    /**
     * Tests connectivity and lists directory entries at [connection]'s configured root or optional [subPath].
     */
    suspend fun testAndList(
        connection: CloudConnectionEntity,
        subPath: String = ""
    ): Result<List<RemoteEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val secret = CryptoManager.decryptString(connection.encryptedSecret)
            when (resolveProvider(connection.provider)) {
                CloudProvider.WEBDAV -> listWebDav(connection, secret, subPath)
                CloudProvider.SFTP -> listSftp(connection, secret, subPath)
            }
        }
    }

    /**
     * Uploads [localFile] with content type [mimeType] to the configured SFTP or WebDAV endpoint
     * under optional [targetSubPath] (either directory or `subdir/filename`).
     */
    suspend fun uploadFile(
        connection: CloudConnectionEntity,
        localFile: File,
        mimeType: String,
        targetRelativePath: String = localFile.name
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val secret = CryptoManager.decryptString(connection.encryptedSecret)
            when (resolveProvider(connection.provider)) {
                CloudProvider.WEBDAV -> uploadWebDav(connection, secret, localFile, mimeType, targetRelativePath)
                CloudProvider.SFTP -> uploadSftp(connection, secret, localFile, targetRelativePath)
            }
        }
    }

    /**
     * Downloads a remote [entry] from [connection] into [destFile].
     */
    suspend fun downloadEntry(
        connection: CloudConnectionEntity,
        entry: RemoteEntry,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val secret = CryptoManager.decryptString(connection.encryptedSecret)
            when (resolveProvider(connection.provider)) {
                CloudProvider.WEBDAV -> downloadWebDav(connection, secret, entry, destFile)
                CloudProvider.SFTP -> downloadSftp(connection, secret, entry, destFile)
            }
            destFile
        }
    }

    /**
     * Creates a remote folder [folderName] inside optional [parentSubPath] (safe no-op if already exists).
     */
    suspend fun createRemoteDirectory(
        connection: CloudConnectionEntity,
        parentSubPath: String,
        folderName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = folderName.trim().trim('/').replace("..", "")
            require(cleanName.isNotEmpty() && !cleanName.contains('/')) { "Invalid folder name" }
            val combined = if (parentSubPath.isBlank()) cleanName else "${parentSubPath.trim('/')}/$cleanName"
            ensureRemoteDirectory(connection, combined).getOrThrow()
            combined
        }
    }

    /**
     * Ensures nested [relativeDirPath] exists on the SFTP or WebDAV host.
     */
    suspend fun ensureRemoteDirectory(
        connection: CloudConnectionEntity,
        relativeDirPath: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = relativeDirPath.trim('/').takeIf { it.isNotEmpty() } ?: return@runCatching
            val secret = CryptoManager.decryptString(connection.encryptedSecret)
            when (resolveProvider(connection.provider)) {
                CloudProvider.SFTP -> withSftp(connection, secret) { sftp ->
                    ensureSftpDirChain(sftp, resolveSftpPath(connection, clean))
                }
                CloudProvider.WEBDAV -> ensureWebDavDirChain(connection, secret, clean)
            }
        }
    }

    /**
     * Streams [entry] in fixed buffers to compute its SHA-256 digest and inspect live metadata.
     */
    suspend fun inspectRemoteEntry(
        connection: CloudConnectionEntity,
        entry: RemoteEntry
    ): Result<RemoteEntryDetails> = withContext(Dispatchers.IO) {
        runCatching {
            val secret = CryptoManager.decryptString(connection.encryptedSecret)
            val digest = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(16 * 1024)
            if (!entry.isDirectory) {
                when (resolveProvider(connection.provider)) {
                    CloudProvider.WEBDAV -> {
                        val targetUrl = if (entry.remotePathOrId.startsWith("http", true)) {
                            validateHttpUrl(entry.remotePathOrId)
                        } else {
                            combineWebDavUrl(connection.hostOrEndpoint, entry.remotePathOrId)
                        }
                        val reqBuilder = Request.Builder().url(targetUrl).get()
                        applyHttpAuth(reqBuilder, connection.username, secret)
                        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                            if (!resp.isSuccessful) error("WebDAV HTTP ${resp.code}")
                            resp.body?.byteStream()?.use { input ->
                                while (true) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    digest.update(buf, 0, n)
                                }
                            }
                        }
                    }
                    CloudProvider.SFTP -> withSftp(connection, secret) { sftp ->
                        sftp.get(entry.remotePathOrId).use { input ->
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                digest.update(buf, 0, n)
                            }
                        }
                    }
                }
            }
            val hex = if (entry.isDirectory) null else digest.digest().joinToString("") { "%02x".format(it) }
            RemoteEntryDetails(entry = entry, sha256Hex = hex)
        }
    }

    private fun resolveProvider(raw: String): CloudProvider {
        return CloudProvider.entries.firstOrNull { it.name == raw }
            ?: throw IllegalStateException("Unsupported remote provider '$raw'. Only SFTP and WebDAV are supported.")
    }

    // --- WebDAV ---

    private fun listWebDav(conn: CloudConnectionEntity, passwordOrToken: String, subPath: String): List<RemoteEntry> {
        val url = combineWebDavUrl(conn.hostOrEndpoint, subPath)
        val body = """<?xml version="1.0" encoding="utf-8" ?>
            <D:propfind xmlns:D="DAV:">
              <D:prop><D:displayname/><D:getcontentlength/><D:getcontenttype/><D:getlastmodified/><D:resourcetype/></D:prop>
            </D:propfind>""".trimIndent().toRequestBody("application/xml".toMediaType())

        val reqBuilder = Request.Builder()
            .url(url)
            .method("PROPFIND", body)
            .header("Depth", "1")
        applyHttpAuth(reqBuilder, conn.username, passwordOrToken)

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 207) {
                error("WebDAV HTTP ${resp.code}: ${resp.message}")
            }
            val xml = resp.body?.string().orEmpty()
            return parseWebDavPropfind(xml, url)
        }
    }

    private fun ensureWebDavDirChain(conn: CloudConnectionEntity, secret: String, relativePath: String) {
        val segments = relativePath.split('/').filter { it.isNotBlank() && it != "." && it != ".." }
        var cur = ""
        for (seg in segments) {
            cur = if (cur.isEmpty()) seg else "$cur/$seg"
            val url = combineWebDavUrl(conn.hostOrEndpoint, cur)
            val reqBuilder = Request.Builder()
                .url(url)
                .method("MKCOL", ByteArray(0).toRequestBody(null))
            applyHttpAuth(reqBuilder, conn.username, secret)
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                // 201 Created, 405 Method Not Allowed / 301 Moved already exists
                if (!resp.isSuccessful && resp.code != 405 && resp.code != 301 && resp.code != 409) {
                    error("WebDAV MKCOL failed at $cur: HTTP ${resp.code}")
                }
            }
        }
    }

    private fun uploadWebDav(
        conn: CloudConnectionEntity,
        secret: String,
        file: File,
        mimeType: String,
        targetRelativePath: String
    ) {
        val cleanRel = targetRelativePath.trim('/').ifBlank { file.name }
        val url = combineWebDavUrl(conn.hostOrEndpoint, cleanRel)
        val reqBuilder = Request.Builder()
            .url(url)
            .put(file.asRequestBody(mimeType.toMediaType()))
        applyHttpAuth(reqBuilder, conn.username, secret)
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) error("WebDAV upload failed: HTTP ${resp.code}")
        }
    }

    private fun downloadWebDav(conn: CloudConnectionEntity, secret: String, entry: RemoteEntry, dest: File) {
        val targetUrl = if (entry.remotePathOrId.startsWith("http", true)) {
            validateHttpUrl(entry.remotePathOrId)
        } else {
            combineWebDavUrl(conn.hostOrEndpoint, entry.remotePathOrId)
        }
        val reqBuilder = Request.Builder().url(targetUrl).get()
        applyHttpAuth(reqBuilder, conn.username, secret)
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) error("WebDAV download failed: HTTP ${resp.code}")
            dest.parentFile?.mkdirs()
            resp.body?.byteStream()?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    private fun parseWebDavPropfind(xml: String, requestedUrl: String): List<RemoteEntry> {
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))
        val entries = mutableListOf<RemoteEntry>()
        var href = ""
        var displayName = ""
        var contentLength = 0L
        var lastModifiedMs = 0L
        var mime = "application/octet-stream"
        var isDir = false
        var insideResponse = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfterLast(':').lowercase()
                    when (tag) {
                        "response" -> {
                            insideResponse = true
                            href = ""; displayName = ""; contentLength = 0L
                            lastModifiedMs = 0L; mime = "application/octet-stream"; isDir = false
                        }
                        "href" -> if (insideResponse) href = parser.nextText().trim()
                        "displayname" -> if (insideResponse) displayName = parser.nextText().trim()
                        "getcontentlength" -> if (insideResponse) contentLength = parser.nextText().trim().toLongOrNull() ?: 0L
                        "getcontenttype" -> if (insideResponse) mime = parser.nextText().trim()
                        "getlastmodified" -> if (insideResponse) lastModifiedMs = parseHttpDate(parser.nextText().trim())
                        "collection" -> if (insideResponse) isDir = true
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.substringAfterLast(':').equals("response", true) && insideResponse) {
                        val name = displayName.ifBlank { href.trimEnd('/').substringAfterLast('/') }
                        if (name.isNotBlank()) {
                            entries += RemoteEntry(
                                name = name,
                                remotePathOrId = href,
                                isDirectory = isDir,
                                sizeBytes = contentLength,
                                mimeType = if (isDir) "inode/directory" else mime,
                                lastModifiedMs = lastModifiedMs
                            )
                        }
                        insideResponse = false
                    }
                }
            }
            event = parser.next()
        }
        val reqPathNorm = runCatching { java.net.URI(requestedUrl).path.trimEnd('/') }.getOrDefault("")
        val filtered = entries.filterIndexed { idx, entry ->
            val entryPath = runCatching {
                if (entry.remotePathOrId.startsWith("http", true)) java.net.URI(entry.remotePathOrId).path
                else entry.remotePathOrId
            }.getOrDefault(entry.remotePathOrId).trimEnd('/')
            !(idx == 0 && (entryPath == reqPathNorm || entry.isDirectory))
        }
        return filtered.ifEmpty { entries.drop(1) }
    }

    private val httpDateFormatters: ThreadLocal<Array<SimpleDateFormat>> = ThreadLocal.withInitial {
        val gmt = TimeZone.getTimeZone("GMT")
        arrayOf(
            SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply { timeZone = gmt },
            SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).apply { timeZone = gmt },
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = gmt }
        )
    }

    private fun parseHttpDate(raw: String): Long {
        if (raw.isBlank()) return 0L
        val formatters = httpDateFormatters.get() ?: return 0L
        for (fmt in formatters) {
            val parsed = runCatching { fmt.parse(raw)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }

    private fun combineWebDavUrl(endpoint: String, subPath: String): String {
        val base = validateHttpUrl(endpoint).trimEnd('/')
        val clean = subPath.trim('/').replace("..", "")
        return if (clean.isEmpty()) base else "$base/$clean"
    }

    // --- SFTP (JSch) ---

    private fun <T> withSftp(conn: CloudConnectionEntity, secret: String, block: (ChannelSftp) -> T): T {
        val jsch = JSch()
        var privBytes: ByteArray? = null
        var passBytes: ByteArray? = null
        val isKeyMode = conn.authMode == SshAuthMode.SSH_KEY.name && conn.encryptedSshPrivateKey.isNotBlank()
        if (isKeyMode) {
            val decryptedKey = CryptoManager.decryptString(conn.encryptedSshPrivateKey)
            require(decryptedKey.isNotBlank()) { "Configured SSH private key could not be decrypted" }
            privBytes = decryptedKey.toByteArray(Charsets.UTF_8)
            passBytes = secret.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
            jsch.addIdentity("aether-sftp-${conn.id}", privBytes, null, passBytes)
        }
        val session = jsch.getSession(conn.username, conn.hostOrEndpoint.trim(), conn.port.takeIf { it > 0 } ?: 22)
        if (!isKeyMode) {
            session.setPassword(secret)
        }
        val config = Properties().apply {
            put("StrictHostKeyChecking", "no")
        }
        session.setConfig(config)
        session.timeout = 15_000
        try {
            session.connect(15_000)
            val channel = session.openChannel("sftp") as ChannelSftp
            channel.connect(10_000)
            try {
                return block(channel)
            } finally {
                channel.disconnect()
            }
        } finally {
            privBytes?.fill(0)
            passBytes?.fill(0)
            runCatching { session.disconnect() }
        }
    }

    private fun resolveSftpPath(conn: CloudConnectionEntity, subPath: String): String {
        val base = conn.remoteRootPath.ifBlank { "." }.trimEnd('/')
        val clean = subPath.trim('/').replace("..", "")
        return if (clean.isEmpty()) base else "$base/$clean"
    }

    private fun ensureSftpDirChain(sftp: ChannelSftp, fullDirPath: String) {
        val isAbsolute = fullDirPath.startsWith("/")
        val segments = fullDirPath.split('/').filter { it.isNotBlank() && it != "." }
        var current = if (isAbsolute) "" else "."
        for (seg in segments) {
            current = if (current.isEmpty()) "/$seg" else "$current/$seg"
            val exists = runCatching { sftp.stat(current).isDir }.getOrDefault(false)
            if (!exists) {
                runCatching { sftp.mkdir(current) }
            }
        }
    }

    private fun listSftp(conn: CloudConnectionEntity, secret: String, subPath: String): List<RemoteEntry> =
        withSftp(conn, secret) { sftp ->
            val path = resolveSftpPath(conn, subPath)
            val vector = sftp.ls(path)
            val result = mutableListOf<RemoteEntry>()
            for (obj in vector) {
                val item = obj as ChannelSftp.LsEntry
                if (item.filename == "." || item.filename == "..") continue
                result += RemoteEntry(
                    name = item.filename,
                    remotePathOrId = "${path.trimEnd('/')}/${item.filename}",
                    isDirectory = item.attrs.isDir,
                    sizeBytes = item.attrs.size,
                    mimeType = if (item.attrs.isDir) "inode/directory" else "application/octet-stream",
                    lastModifiedMs = item.attrs.mTime.toLong() * 1000L
                )
            }
            result.sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        }

    private fun uploadSftp(
        conn: CloudConnectionEntity,
        secret: String,
        file: File,
        targetRelativePath: String
    ) {
        withSftp(conn, secret) { sftp ->
            val cleanRel = targetRelativePath.trim('/').ifBlank { file.name }
            val fullTarget = resolveSftpPath(conn, cleanRel)
            val parent = fullTarget.substringBeforeLast('/', "")
            if (parent.isNotEmpty() && parent != ".") {
                ensureSftpDirChain(sftp, parent)
            }
            sftp.put(file.absolutePath, fullTarget)
        }
    }

    private fun downloadSftp(conn: CloudConnectionEntity, secret: String, entry: RemoteEntry, dest: File) {
        withSftp(conn, secret) { sftp ->
            dest.parentFile?.mkdirs()
            sftp.get(entry.remotePathOrId, dest.absolutePath)
        }
    }

    private fun applyHttpAuth(builder: Request.Builder, username: String, secret: String) {
        if (username.isBlank() && secret.isNotBlank()) {
            builder.header("Authorization", "Bearer $secret")
        } else if (username.isNotBlank()) {
            val token = Base64.encodeToString("$username:$secret".toByteArray(), Base64.NO_WRAP)
            builder.header("Authorization", "Basic $token")
        }
    }

    private fun validateHttpUrl(raw: String): String {
        val trimmed = raw.trim()
        require(trimmed.startsWith("https://", true) || trimmed.startsWith("http://", true)) {
            "Endpoint must start with https:// or http://"
        }
        return trimmed
    }
}
