package com.example.network

import android.util.Base64
import android.util.Xml
import com.example.data.db.CloudConnectionEntity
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
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.util.Properties
import java.util.concurrent.TimeUnit

enum class CloudProvider(val label: String, val defaultPort: Int, val endpointHint: String) {
    GOOGLE_DRIVE("Google Drive", 443, "https://www.googleapis.com/drive/v3"),
    ONEDRIVE("Microsoft OneDrive", 443, "https://graph.microsoft.com/v1.0"),
    ICLOUD("iCloud Drive (WebDAV Bridge)", 443, "https://webdav.icloud.example/dav"),
    SFTP("SFTP (SSH)", 22, "sftp.example.com"),
    WEBDAV("WebDAV (Nextcloud / NAS)", 443, "https://cloud.example.com/remote.php/dav/files/user")
}

data class RemoteEntry(
    val name: String,
    val remotePathOrId: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val mimeType: String
)

/**
 * Multi-protocol remote storage client supporting SFTP (JSch), WebDAV/iCloud, Google Drive v3,
 * and Microsoft OneDrive Graph APIs using a shared pooled [OkHttpClient] and Keystore-decrypted
 * connection secrets.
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

    suspend fun testAndList(connection: CloudConnectionEntity): Result<List<RemoteEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val secret = CryptoManager.decryptString(connection.encryptedSecret)
                when (CloudProvider.valueOf(connection.provider)) {
                    CloudProvider.WEBDAV, CloudProvider.ICLOUD -> listWebDav(connection, secret)
                    CloudProvider.SFTP -> listSftp(connection, secret)
                    CloudProvider.GOOGLE_DRIVE -> listGoogleDrive(secret)
                    CloudProvider.ONEDRIVE -> listOneDrive(secret)
                }
            }
        }

    suspend fun uploadFile(
        connection: CloudConnectionEntity,
        localFile: File,
        mimeType: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val secret = CryptoManager.decryptString(connection.encryptedSecret)
            when (CloudProvider.valueOf(connection.provider)) {
                CloudProvider.WEBDAV, CloudProvider.ICLOUD -> uploadWebDav(connection, secret, localFile, mimeType)
                CloudProvider.SFTP -> uploadSftp(connection, secret, localFile)
                CloudProvider.GOOGLE_DRIVE -> uploadGoogleDrive(secret, localFile, mimeType)
                CloudProvider.ONEDRIVE -> uploadOneDrive(secret, localFile, mimeType)
            }
        }
    }

    suspend fun downloadEntry(
        connection: CloudConnectionEntity,
        entry: RemoteEntry,
        destFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val secret = CryptoManager.decryptString(connection.encryptedSecret)
            when (CloudProvider.valueOf(connection.provider)) {
                CloudProvider.WEBDAV, CloudProvider.ICLOUD -> downloadWebDav(connection, secret, entry, destFile)
                CloudProvider.SFTP -> downloadSftp(connection, secret, entry, destFile)
                CloudProvider.GOOGLE_DRIVE -> downloadGoogleDrive(secret, entry, destFile)
                CloudProvider.ONEDRIVE -> downloadOneDrive(secret, entry, destFile)
            }
            destFile
        }
    }

    // --- WebDAV ---
    private fun listWebDav(conn: CloudConnectionEntity, passwordOrToken: String): List<RemoteEntry> {
        val url = validateHttpUrl(conn.hostOrEndpoint)
        val body = """<?xml version="1.0" encoding="utf-8" ?>
            <D:propfind xmlns:D="DAV:">
              <D:prop><D:displayname/><D:getcontentlength/><D:getcontenttype/><D:resourcetype/></D:prop>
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
            return parseWebDavPropfind(xml)
        }
    }

    private fun uploadWebDav(conn: CloudConnectionEntity, secret: String, file: File, mimeType: String) {
        val base = validateHttpUrl(conn.hostOrEndpoint).trimEnd('/')
        val reqBuilder = Request.Builder()
            .url("$base/${file.name}")
            .put(file.asRequestBody(mimeType.toMediaType()))
        applyHttpAuth(reqBuilder, conn.username, secret)
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) error("WebDAV upload failed: HTTP ${resp.code}")
        }
    }

    private fun downloadWebDav(conn: CloudConnectionEntity, secret: String, entry: RemoteEntry, dest: File) {
        val targetUrl = if (entry.remotePathOrId.startsWith("http")) {
            validateHttpUrl(entry.remotePathOrId)
        } else {
            val base = validateHttpUrl(conn.hostOrEndpoint).trimEnd('/')
            "$base/${entry.name}"
        }
        val reqBuilder = Request.Builder().url(targetUrl).get()
        applyHttpAuth(reqBuilder, conn.username, secret)
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) error("WebDAV download failed: HTTP ${resp.code}")
            resp.body?.byteStream()?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    private fun parseWebDavPropfind(xml: String): List<RemoteEntry> {
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))
        val entries = mutableListOf<RemoteEntry>()
        var href = ""
        var displayName = ""
        var contentLength = 0L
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
                            href = ""; displayName = ""; contentLength = 0L; mime = "application/octet-stream"; isDir = false
                        }
                        "href" -> if (insideResponse) href = parser.nextText().trim()
                        "displayname" -> if (insideResponse) displayName = parser.nextText().trim()
                        "getcontentlength" -> if (insideResponse) contentLength = parser.nextText().trim().toLongOrNull() ?: 0L
                        "getcontenttype" -> if (insideResponse) mime = parser.nextText().trim()
                        "collection" -> if (insideResponse) isDir = true
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.substringAfterLast(':').equals("response", true) && insideResponse) {
                        val name = displayName.ifBlank { href.trimEnd('/').substringAfterLast('/') }
                        if (name.isNotBlank()) {
                            entries += RemoteEntry(name, href, isDir, contentLength, mime)
                        }
                        insideResponse = false
                    }
                }
            }
            event = parser.next()
        }
        return entries.drop(1).ifEmpty { entries }
    }

    // --- SFTP (JSch) ---
    private fun <T> withSftp(conn: CloudConnectionEntity, password: String, block: (ChannelSftp) -> T): T {
        val jsch = JSch()
        val session = jsch.getSession(conn.username, conn.hostOrEndpoint.trim(), conn.port.takeIf { it > 0 } ?: 22)
        session.setPassword(password)
        val config = Properties().apply {
            put("StrictHostKeyChecking", "no")
        }
        session.setConfig(config)
        session.timeout = 15_000
        session.connect(15_000)
        val channel = session.openChannel("sftp") as ChannelSftp
        channel.connect(10_000)
        try {
            return block(channel)
        } finally {
            channel.disconnect()
            session.disconnect()
        }
    }

    private fun listSftp(conn: CloudConnectionEntity, password: String): List<RemoteEntry> =
        withSftp(conn, password) { sftp ->
            val path = conn.remoteRootPath.ifBlank { "." }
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
                    mimeType = if (item.attrs.isDir) "inode/directory" else "application/octet-stream"
                )
            }
            result
        }

    private fun uploadSftp(conn: CloudConnectionEntity, password: String, file: File) {
        withSftp(conn, password) { sftp ->
            val remoteDir = conn.remoteRootPath.ifBlank { "." }.trimEnd('/')
            sftp.put(file.absolutePath, "$remoteDir/${file.name}")
        }
    }

    private fun downloadSftp(conn: CloudConnectionEntity, password: String, entry: RemoteEntry, dest: File) {
        withSftp(conn, password) { sftp ->
            sftp.get(entry.remotePathOrId, dest.absolutePath)
        }
    }

    // --- Google Drive REST v3 ---
    private fun listGoogleDrive(bearerToken: String): List<RemoteEntry> {
        require(bearerToken.isNotBlank()) { "OAuth Bearer token is required for Google Drive" }
        val req = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?pageSize=30&fields=files(id,name,mimeType,size)")
            .header("Authorization", "Bearer $bearerToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Google Drive HTTP ${resp.code}: ${resp.message}")
            val json = JSONObject(resp.body?.string().orEmpty())
            val arr = json.optJSONArray("files") ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val mime = o.optString("mimeType", "application/octet-stream")
                    add(
                        RemoteEntry(
                            name = o.optString("name"),
                            remotePathOrId = o.optString("id"),
                            isDirectory = mime == "application/vnd.google-apps.folder",
                            sizeBytes = o.optString("size", "0").toLongOrNull() ?: 0L,
                            mimeType = mime
                        )
                    )
                }
            }
        }
    }

    private fun uploadGoogleDrive(bearerToken: String, file: File, mimeType: String) {
        require(bearerToken.isNotBlank()) { "OAuth Bearer token is required" }
        val req = Request.Builder()
            .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=media")
            .header("Authorization", "Bearer $bearerToken")
            .header("X-Upload-Content-Type", mimeType)
            .post(file.asRequestBody(mimeType.toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Google Drive upload HTTP ${resp.code}")
        }
    }

    private fun downloadGoogleDrive(bearerToken: String, entry: RemoteEntry, dest: File) {
        val req = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files/${entry.remotePathOrId}?alt=media")
            .header("Authorization", "Bearer $bearerToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Google Drive download HTTP ${resp.code}")
            resp.body?.byteStream()?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    // --- OneDrive Microsoft Graph ---
    private fun listOneDrive(bearerToken: String): List<RemoteEntry> {
        require(bearerToken.isNotBlank()) { "OAuth Bearer token is required for OneDrive" }
        val req = Request.Builder()
            .url("https://graph.microsoft.com/v1.0/me/drive/root/children?\$top=30")
            .header("Authorization", "Bearer $bearerToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("OneDrive HTTP ${resp.code}: ${resp.message}")
            val json = JSONObject(resp.body?.string().orEmpty())
            val arr = json.optJSONArray("value") ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val isFolder = o.has("folder")
                    val mime = o.optJSONObject("file")?.optString("mimeType") ?: "application/octet-stream"
                    add(
                        RemoteEntry(
                            name = o.optString("name"),
                            remotePathOrId = o.optString("id"),
                            isDirectory = isFolder,
                            sizeBytes = o.optLong("size", 0L),
                            mimeType = if (isFolder) "inode/directory" else mime
                        )
                    )
                }
            }
        }
    }

    private fun uploadOneDrive(bearerToken: String, file: File, mimeType: String) {
        require(bearerToken.isNotBlank()) { "OAuth Bearer token is required" }
        val req = Request.Builder()
            .url("https://graph.microsoft.com/v1.0/me/drive/root:/${file.name}:/content")
            .header("Authorization", "Bearer $bearerToken")
            .put(file.asRequestBody(mimeType.toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("OneDrive upload HTTP ${resp.code}")
        }
    }

    private fun downloadOneDrive(bearerToken: String, entry: RemoteEntry, dest: File) {
        val req = Request.Builder()
            .url("https://graph.microsoft.com/v1.0/me/drive/items/${entry.remotePathOrId}/content")
            .header("Authorization", "Bearer $bearerToken")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("OneDrive download HTTP ${resp.code}")
            resp.body?.byteStream()?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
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
