package com.example.network

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.data.db.AetherDatabase
import com.example.data.db.IndexedFileEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID

data class DlnaServerStatus(
    val isRunning: Boolean = false,
    val isInitializing: Boolean = false,
    val streamUrl: String = "",
    val sharedMediaCount: Int = 0,
    val statusMessage: String = ""
)

/**
 * UPnP / DLNA MediaServer Foreground Service.
 * Handles SSDP M-SEARCH + NOTIFY discovery, UPnP ContentDirectory:1 & ConnectionManager:1 SOAP
 * actions with proper XML-escaped DIDL-Lite payloads, and HTTP/1.1 Range media streaming + HTML index.
 */
class DlnaMediaService : Service() {

    companion object {
        private const val CHANNEL_ID = "aether_dlna_channel"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.example.dlna.START"
        const val ACTION_STOP = "com.example.dlna.STOP"

        private val _status = MutableStateFlow(DlnaServerStatus())
        val status: StateFlow<DlnaServerStatus> = _status.asStateFlow()

        fun start(context: Context) {
            if (!_status.value.isRunning) {
                _status.value = DlnaServerStatus(
                    isRunning = false,
                    isInitializing = true,
                    statusMessage = "Initializing DLNA service..."
                )
            }
            val intent = Intent(context, DlnaMediaService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            _status.value = DlnaServerStatus()
            val intent = Intent(context, DlnaMediaService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val serverUuid = "uuid:${UUID.nameUUIDFromBytes("AetherFiles-DLNA-MediaServer".toByteArray())}"
    private var httpServer: ServerSocket? = null
    private var ssdpSocket: MulticastSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    @Volatile
    private var mediaCatalog: List<IndexedFileEntity> = emptyList()
    @Volatile
    private var currentBaseUrl: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopServer()
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundNotification()
        startServer()
        return START_STICKY
    }

    override fun onDestroy() {
        stopServer()
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "DLNA Media Server",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("AetherFiles DLNA Server Active")
            .setContentText("Streaming local media across your Wi-Fi network")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private suspend fun refreshCatalog(): List<IndexedFileEntity> {
        val dao = AetherDatabase.getInstance(applicationContext).aetherDao()
        val items = dao.getAllVisibleFilesSnapshot().filter { item ->
            if (item.isEncrypted) return@filter false
            val isMediaMime = item.mimeType.startsWith("video/") ||
                item.mimeType.startsWith("audio/") ||
                item.mimeType.startsWith("image/")
            if (!isMediaMime) return@filter false
            val uri = Uri.parse(item.uriString)
            if (uri.scheme == "file") {
                uri.path?.let { File(it).let { f -> f.exists() && f.isFile } } == true
            } else {
                true
            }
        }
        mediaCatalog = items
        if (currentBaseUrl.isNotEmpty()) {
            _status.value = DlnaServerStatus(
                isRunning = true,
                isInitializing = false,
                streamUrl = "$currentBaseUrl/device.xml",
                sharedMediaCount = items.size,
                statusMessage = "Streaming ${items.size} media item(s)"
            )
        }
        return items
    }

    private fun startServer() {
        if (_status.value.isRunning || httpServer != null) return
        _status.value = DlnaServerStatus(
            isRunning = false,
            isInitializing = true,
            statusMessage = "Initializing DLNA service..."
        )
        scope.launch {
            try {
                val initialMedia = refreshCatalog()

                val (netIf, ip) = resolveLocalInterfaceAndIp()
                val socket = runCatching { ServerSocket(8200) }.getOrElse { ServerSocket(0) }
                httpServer = socket
                val port = socket.localPort
                val baseUrl = "http://$ip:$port"
                currentBaseUrl = baseUrl

                _status.value = DlnaServerStatus(
                    isRunning = true,
                    isInitializing = false,
                    streamUrl = "$baseUrl/device.xml",
                    sharedMediaCount = initialMedia.size,
                    statusMessage = "Streaming ${initialMedia.size} media item(s)"
                )

                launch { runSsdpResponder(baseUrl, netIf) }
                while (!socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handleHttpClient(client, baseUrl) }
                }
            } catch (t: Throwable) {
                _status.value = DlnaServerStatus(
                    isRunning = false,
                    isInitializing = false,
                    statusMessage = t.message ?: "Unable to initialize DLNA service"
                )
                stopSelf()
            }
        }
    }

    private fun stopServer() {
        val baseUrl = currentBaseUrl
        currentBaseUrl = ""
        runCatching {
            if (baseUrl.isNotEmpty()) {
                sendSsdpAliveOrBye(alive = false, baseUrl = baseUrl, netIf = resolveLocalInterfaceAndIp().first)
            }
        }
        runCatching { httpServer?.close() }
        runCatching { ssdpSocket?.close() }
        runCatching { if (multicastLock?.isHeld == true) multicastLock?.release() }
        httpServer = null
        ssdpSocket = null
        _status.value = DlnaServerStatus()
    }

    private fun runSsdpResponder(baseUrl: String, netIf: NetworkInterface?) {
        runCatching {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("AetherDlnaLock")?.apply {
                setReferenceCounted(true)
                acquire()
            }
            val group = InetAddress.getByName("239.255.255.250")
            val mSocket = MulticastSocket(null).apply {
                reuseAddress = true
                bind(InetSocketAddress(1900))
                if (netIf != null) {
                    runCatching { joinGroup(InetSocketAddress(group, 1900), netIf) }
                        .onFailure { joinGroup(group) }
                } else {
                    joinGroup(group)
                }
            }
            ssdpSocket = mSocket

            sendSsdpAliveOrBye(alive = true, baseUrl = baseUrl, netIf = netIf)

            val buf = ByteArray(4096)
            while (!mSocket.isClosed) {
                val packet = DatagramPacket(buf, buf.size)
                mSocket.receive(packet)
                val msg = String(packet.data, 0, packet.length, Charsets.UTF_8)
                if (!msg.startsWith("M-SEARCH", ignoreCase = true)) continue

                val stHeader = msg.lines()
                    .firstOrNull { it.startsWith("ST:", ignoreCase = true) }
                    ?.substringAfter(':')
                    ?.trim()
                    ?: "ssdp:all"

                val targetsToRespond = when (stHeader.lowercase()) {
                    "ssdp:all" -> listOf(
                        "upnp:rootdevice" to "$serverUuid::upnp:rootdevice",
                        serverUuid to serverUuid,
                        "urn:schemas-upnp-org:device:MediaServer:1" to "$serverUuid::urn:schemas-upnp-org:device:MediaServer:1",
                        "urn:schemas-upnp-org:service:ContentDirectory:1" to "$serverUuid::urn:schemas-upnp-org:service:ContentDirectory:1",
                        "urn:schemas-upnp-org:service:ConnectionManager:1" to "$serverUuid::urn:schemas-upnp-org:service:ConnectionManager:1"
                    )
                    "upnp:rootdevice" -> listOf(
                        "upnp:rootdevice" to "$serverUuid::upnp:rootdevice"
                    )
                    serverUuid.lowercase() -> listOf(
                        serverUuid to serverUuid
                    )
                    "urn:schemas-upnp-org:device:mediaserver:1" -> listOf(
                        "urn:schemas-upnp-org:device:MediaServer:1" to "$serverUuid::urn:schemas-upnp-org:device:MediaServer:1"
                    )
                    "urn:schemas-upnp-org:service:contentdirectory:1" -> listOf(
                        "urn:schemas-upnp-org:service:ContentDirectory:1" to "$serverUuid::urn:schemas-upnp-org:service:ContentDirectory:1"
                    )
                    "urn:schemas-upnp-org:service:connectionmanager:1" -> listOf(
                        "urn:schemas-upnp-org:service:ConnectionManager:1" to "$serverUuid::urn:schemas-upnp-org:service:ConnectionManager:1"
                    )
                    else -> emptyList()
                }

                targetsToRespond.forEach { (st, usn) ->
                    val response = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("CACHE-CONTROL: max-age=1800\r\n")
                        append("EXT:\r\n")
                        append("LOCATION: $baseUrl/device.xml\r\n")
                        append("SERVER: Android/UPnP/1.0 DLNADOC/1.50 AetherFiles/1.0\r\n")
                        append("ST: $st\r\n")
                        append("USN: $usn\r\n")
                        append("BOOTID.UPNP.ORG: 1\r\n")
                        append("CONFIGID.UPNP.ORG: 1\r\n\r\n")
                    }.toByteArray(Charsets.UTF_8)
                    val reply = DatagramPacket(response, response.size, packet.address, packet.port)
                    runCatching { mSocket.send(reply) }
                }
            }
        }
    }

    private fun sendSsdpAliveOrBye(alive: Boolean, baseUrl: String, netIf: NetworkInterface?) {
        val group = InetAddress.getByName("239.255.255.250")
        val sock = ssdpSocket ?: MulticastSocket().apply {
            if (netIf != null) runCatching { networkInterface = netIf }
        }
        val nts = if (alive) "ssdp:alive" else "ssdp:byebye"
        val entries = listOf(
            "upnp:rootdevice" to "$serverUuid::upnp:rootdevice",
            serverUuid to serverUuid,
            "urn:schemas-upnp-org:device:MediaServer:1" to "$serverUuid::urn:schemas-upnp-org:device:MediaServer:1",
            "urn:schemas-upnp-org:service:ContentDirectory:1" to "$serverUuid::urn:schemas-upnp-org:service:ContentDirectory:1",
            "urn:schemas-upnp-org:service:ConnectionManager:1" to "$serverUuid::urn:schemas-upnp-org:service:ConnectionManager:1"
        )
        entries.forEach { (nt, usn) ->
            val msg = buildString {
                append("NOTIFY * HTTP/1.1\r\n")
                append("HOST: 239.255.255.250:1900\r\n")
                if (alive) {
                    append("CACHE-CONTROL: max-age=1800\r\n")
                    append("LOCATION: $baseUrl/device.xml\r\n")
                }
                append("NT: $nt\r\n")
                append("NTS: $nts\r\n")
                if (alive) {
                    append("SERVER: Android/UPnP/1.0 DLNADOC/1.50 AetherFiles/1.0\r\n")
                }
                append("USN: $usn\r\n\r\n")
            }.toByteArray(Charsets.UTF_8)
            runCatching {
                sock.send(DatagramPacket(msg, msg.size, group, 1900))
            }
        }
        if (sock !== ssdpSocket) runCatching { sock.close() }
    }

    private suspend fun handleHttpClient(socket: Socket, baseUrl: String) {
        runCatching {
            socket.use { s ->
                s.soTimeout = 15_000
                val rawIn = BufferedInputStream(s.getInputStream())
                val requestLine = readHttpLine(rawIn) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val rawPath = parts[1].substringBefore('?')

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readHttpLine(rawIn) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                }

                val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 1024 * 1024) ?: 0
                val bodyText = if (contentLength > 0) {
                    val buf = ByteArray(contentLength)
                    var readTotal = 0
                    while (readTotal < contentLength) {
                        val n = rawIn.read(buf, readTotal, contentLength - readTotal)
                        if (n <= 0) break
                        readTotal += n
                    }
                    String(buf, 0, readTotal, Charsets.UTF_8)
                } else ""

                val out = s.getOutputStream()
                when {
                    rawPath == "/" || rawPath == "/index.html" -> {
                        val catalog = refreshCatalog()
                        val html = buildBrowserHtml(baseUrl, catalog)
                        writeHttpResponse(out, "200 OK", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8), headOnly = method == "HEAD")
                    }

                    rawPath == "/device.xml" -> {
                        val xml = """<?xml version="1.0" encoding="utf-8"?>
<root xmlns="urn:schemas-upnp-org:device-1-0">
  <specVersion><major>1</major><minor>0</minor></specVersion>
  <device>
    <deviceType>urn:schemas-upnp-org:device:MediaServer:1</deviceType>
    <friendlyName>AetherFiles Media Server</friendlyName>
    <manufacturer>AetherFiles</manufacturer>
    <modelName>AetherDLNA</modelName>
    <modelNumber>1.0</modelNumber>
    <UDN>$serverUuid</UDN>
    <dlna:X_DLNADOC xmlns:dlna="urn:schemas-dlna-org:device-1-0">DMS-1.50</dlna:X_DLNADOC>
    <serviceList>
      <service>
        <serviceType>urn:schemas-upnp-org:service:ContentDirectory:1</serviceType>
        <serviceId>urn:upnp-org:serviceId:ContentDirectory</serviceId>
        <SCPDURL>/ContentDirectory.xml</SCPDURL>
        <controlURL>/ctl/ContentDirectory</controlURL>
        <eventSubURL>/evt/ContentDirectory</eventSubURL>
      </service>
      <service>
        <serviceType>urn:schemas-upnp-org:service:ConnectionManager:1</serviceType>
        <serviceId>urn:upnp-org:serviceId:ConnectionManager</serviceId>
        <SCPDURL>/ConnectionManager.xml</SCPDURL>
        <controlURL>/ctl/ConnectionManager</controlURL>
        <eventSubURL>/evt/ConnectionManager</eventSubURL>
      </service>
    </serviceList>
  </device>
</root>"""
                        writeHttpResponse(out, "200 OK", "text/xml; charset=utf-8", xml.toByteArray(Charsets.UTF_8), headOnly = method == "HEAD")
                    }

                    rawPath == "/ContentDirectory.xml" -> {
                        writeHttpResponse(out, "200 OK", "text/xml; charset=utf-8", CONTENT_DIRECTORY_SCPD.toByteArray(Charsets.UTF_8), headOnly = method == "HEAD")
                    }

                    rawPath == "/ConnectionManager.xml" -> {
                        writeHttpResponse(out, "200 OK", "text/xml; charset=utf-8", CONNECTION_MANAGER_SCPD.toByteArray(Charsets.UTF_8), headOnly = method == "HEAD")
                    }

                    rawPath == "/ctl/ConnectionManager" -> {
                        val soapAction = headers["soapaction"].orEmpty()
                        val soapBody = when {
                            soapAction.contains("GetCurrentConnectionIDs", ignoreCase = true) ||
                                bodyText.contains("GetCurrentConnectionIDs", ignoreCase = true) -> {
                                """<u:GetCurrentConnectionIDsResponse xmlns:u="urn:schemas-upnp-org:service:ConnectionManager:1"><ConnectionIDs>0</ConnectionIDs></u:GetCurrentConnectionIDsResponse>"""
                            }
                            else -> {
                                val protocols = "http-get:*:video/mp4:*,http-get:*:video/x-matroska:*,http-get:*:video/webm:*,http-get:*:audio/mpeg:*,http-get:*:audio/flac:*,http-get:*:audio/mp4:*,http-get:*:image/jpeg:*,http-get:*:image/png:*,http-get:*:image/webp:*"
                                """<u:GetProtocolInfoResponse xmlns:u="urn:schemas-upnp-org:service:ConnectionManager:1"><Source>$protocols</Source><Sink></Sink></u:GetProtocolInfoResponse>"""
                            }
                        }
                        val env = wrapSoapEnvelope(soapBody)
                        writeHttpResponse(out, "200 OK", "text/xml; charset=utf-8", env.toByteArray(Charsets.UTF_8))
                    }

                    rawPath == "/ctl/ContentDirectory" -> {
                        val catalog = refreshCatalog()
                        val soapAction = headers["soapaction"].orEmpty()
                        val soapBody = buildContentDirectorySoapResponse(soapAction, bodyText, catalog, baseUrl)
                        val env = wrapSoapEnvelope(soapBody)
                        writeHttpResponse(out, "200 OK", "text/xml; charset=utf-8", env.toByteArray(Charsets.UTF_8))
                    }

                    rawPath.startsWith("/evt/") -> {
                        writeHttpResponse(out, "200 OK", "text/plain", ByteArray(0))
                    }

                    rawPath.startsWith("/media/") -> {
                        val idxStr = rawPath.removePrefix("/media/").substringBefore('/')
                        val idx = idxStr.toIntOrNull()
                        val catalog = mediaCatalog.ifEmpty { refreshCatalog() }
                        val item = idx?.let { catalog.getOrNull(it) }
                        if (item == null) {
                            writeHttpResponse(out, "404 Not Found", "text/plain", "Not Found".toByteArray())
                            return
                        }
                        serveMediaStream(out, item, headers["range"], headOnly = method == "HEAD")
                    }

                    else -> {
                        writeHttpResponse(out, "404 Not Found", "text/plain", "Not Found".toByteArray())
                    }
                }
            }
        }
    }

    private fun buildContentDirectorySoapResponse(
        soapAction: String,
        bodyText: String,
        catalog: List<IndexedFileEntity>,
        baseUrl: String
    ): String {
        return when {
            soapAction.contains("GetSearchCapabilities", ignoreCase = true) ||
                bodyText.contains("GetSearchCapabilities", ignoreCase = true) -> {
                """<u:GetSearchCapabilitiesResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><SearchCaps>dc:title,upnp:class</SearchCaps></u:GetSearchCapabilitiesResponse>"""
            }

            soapAction.contains("GetSortCapabilities", ignoreCase = true) ||
                bodyText.contains("GetSortCapabilities", ignoreCase = true) -> {
                """<u:GetSortCapabilitiesResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><SortCaps>dc:title</SortCaps></u:GetSortCapabilitiesResponse>"""
            }

            soapAction.contains("GetSystemUpdateID", ignoreCase = true) ||
                bodyText.contains("GetSystemUpdateID", ignoreCase = true) -> {
                """<u:GetSystemUpdateIDResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><Id>1</Id></u:GetSystemUpdateIDResponse>"""
            }

            soapAction.contains("Search", ignoreCase = true) ||
                bodyText.contains(":Search", ignoreCase = true) ||
                bodyText.contains("<Search", ignoreCase = true) -> {
                val startIdx = extractXmlTagValue(bodyText, "StartingIndex")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                val reqCount = extractXmlTagValue(bodyText, "RequestedCount")?.toIntOrNull()?.takeIf { it > 0 } ?: catalog.size
                val slice = if (startIdx >= catalog.size) emptyList() else catalog.drop(startIdx).take(reqCount)
                val itemsXml = slice.mapIndexed { offset, item ->
                    buildDidlItem(startIdx + offset, item, baseUrl)
                }.joinToString("")
                val rawDidl = """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">$itemsXml</DIDL-Lite>"""
                """<u:SearchResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><Result>${escapeXml(rawDidl)}</Result><NumberReturned>${slice.size}</NumberReturned><TotalMatches>${catalog.size}</TotalMatches><UpdateID>1</UpdateID></u:SearchResponse>"""
            }

            else -> {
                val objectId = extractXmlTagValue(bodyText, "ObjectID") ?: "0"
                val browseFlag = extractXmlTagValue(bodyText, "BrowseFlag") ?: "BrowseDirectChildren"
                val startIdx = extractXmlTagValue(bodyText, "StartingIndex")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                val reqCount = extractXmlTagValue(bodyText, "RequestedCount")?.toIntOrNull()?.takeIf { it > 0 } ?: catalog.size

                if (browseFlag.equals("BrowseMetadata", ignoreCase = true)) {
                    val inner = if (objectId == "0" || objectId.isBlank()) {
                        """<container id="0" parentID="-1" restricted="1" searchable="1" childCount="${catalog.size}"><dc:title>AetherFiles Media</dc:title><upnp:class>object.container.storageFolder</upnp:class></container>"""
                    } else {
                        val itemIdx = objectId.toIntOrNull()
                        val item = itemIdx?.let { catalog.getOrNull(it) }
                        if (item != null) buildDidlItem(itemIdx, item, baseUrl) else ""
                    }
                    val returned = if (inner.isEmpty()) 0 else 1
                    val rawDidl = """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">$inner</DIDL-Lite>"""
                    """<u:BrowseResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><Result>${escapeXml(rawDidl)}</Result><NumberReturned>$returned</NumberReturned><TotalMatches>$returned</TotalMatches><UpdateID>1</UpdateID></u:BrowseResponse>"""
                } else {
                    val (slice, totalMatches) = if (objectId == "0" || objectId.isBlank()) {
                        val sub = if (startIdx >= catalog.size) emptyList() else catalog.drop(startIdx).take(reqCount)
                        sub to catalog.size
                    } else {
                        emptyList<IndexedFileEntity>() to 0
                    }
                    val itemsXml = slice.mapIndexed { offset, item ->
                        buildDidlItem(startIdx + offset, item, baseUrl)
                    }.joinToString("")
                    val rawDidl = """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">$itemsXml</DIDL-Lite>"""
                    """<u:BrowseResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1"><Result>${escapeXml(rawDidl)}</Result><NumberReturned>${slice.size}</NumberReturned><TotalMatches>$totalMatches</TotalMatches><UpdateID>1</UpdateID></u:BrowseResponse>"""
                }
            }
        }
    }

    private fun buildDidlItem(idx: Int, item: IndexedFileEntity, baseUrl: String): String {
        val itemClass = when {
            item.mimeType.startsWith("video/") -> "object.item.videoItem"
            item.mimeType.startsWith("audio/") -> "object.item.audioItem.musicTrack"
            else -> "object.item.imageItem.photo"
        }
        val safeTitle = escapeXml(item.displayName)
        val safeMime = escapeXml(item.mimeType)
        val sizeAttr = if (item.sizeBytes > 0) """ size="${item.sizeBytes}"""" else ""
        val dlnaOp = "DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
        return """<item id="$idx" parentID="0" restricted="1"><dc:title>$safeTitle</dc:title><upnp:class>$itemClass</upnp:class><res protocolInfo="http-get:*:$safeMime:$dlnaOp"$sizeAttr>$baseUrl/media/$idx</res></item>"""
    }

    private fun serveMediaStream(
        out: OutputStream,
        item: IndexedFileEntity,
        rangeHeader: String?,
        headOnly: Boolean
    ) {
        val uri = Uri.parse(item.uriString)
        val totalSize = resolveActualLength(uri, item.sizeBytes)

        if (totalSize > 0 && rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            val rangeSpec = rangeHeader.removePrefix("bytes=").substringBefore(',').trim()
            val startStr = rangeSpec.substringBefore('-')
            val endStr = rangeSpec.substringAfter('-', "")
            val start = startStr.toLongOrNull() ?: 0L
            val end = (endStr.toLongOrNull() ?: (totalSize - 1)).coerceAtMost(totalSize - 1)
            if (start in 0..end && start < totalSize) {
                val length = end - start + 1
                val header = buildString {
                    append("HTTP/1.1 206 Partial Content\r\n")
                    append("Content-Type: ${item.mimeType}\r\n")
                    append("Content-Length: $length\r\n")
                    append("Content-Range: bytes $start-$end/$totalSize\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("transferMode.dlna.org: Streaming\r\n")
                    append("contentFeatures.dlna.org: DLNA.ORG_OP=01;DLNA.ORG_CI=0\r\n")
                    append("Connection: close\r\n\r\n")
                }
                out.write(header.toByteArray(Charsets.UTF_8))
                if (!headOnly) {
                    openStream(uri)?.use { input ->
                        skipFully(input, start)
                        copyBounded(input, out, length)
                    }
                }
                out.flush()
                return
            }
        }

        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: ${item.mimeType}\r\n")
            if (totalSize > 0) append("Content-Length: $totalSize\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("transferMode.dlna.org: Streaming\r\n")
            append("contentFeatures.dlna.org: DLNA.ORG_OP=01;DLNA.ORG_CI=0\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.UTF_8))
        if (!headOnly) {
            openStream(uri)?.use { it.copyTo(out, 32 * 1024) }
        }
        out.flush()
    }

    private fun openStream(uri: Uri): InputStream? {
        return runCatching {
            if (uri.scheme == "file") {
                uri.path?.let { File(it).inputStream() }
            } else {
                contentResolver.openInputStream(uri)
            }
        }.getOrNull()
    }

    private fun resolveActualLength(uri: Uri, fallbackSize: Long): Long {
        if (uri.scheme == "file") {
            val len = uri.path?.let { File(it).length() } ?: 0L
            if (len > 0L) return len
        } else {
            val fdLen = runCatching {
                contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            }.getOrDefault(-1L)
            if (fdLen > 0L) return fdLen
        }
        return fallbackSize
    }

    private fun skipFully(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val discard = ByteArray(16 * 1024)
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                val read = input.read(discard, 0, minOf(discard.size.toLong(), remaining).toInt())
                if (read <= 0) break
                remaining -= read
            }
        }
    }

    private fun copyBounded(input: InputStream, out: OutputStream, bytesToCopy: Long) {
        var remaining = bytesToCopy
        val buf = ByteArray(32 * 1024)
        while (remaining > 0) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val n = input.read(buf, 0, toRead)
            if (n <= 0) break
            out.write(buf, 0, n)
            remaining -= n
        }
    }

    private fun readHttpLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        var b = input.read()
        if (b == -1) return null
        while (b != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
            b = input.read()
        }
        return sb.toString()
    }

    private fun writeHttpResponse(
        out: OutputStream,
        status: String,
        contentType: String,
        body: ByteArray,
        headOnly: Boolean = false
    ) {
        val header = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.UTF_8))
        if (!headOnly && body.isNotEmpty()) {
            out.write(body)
        }
        out.flush()
    }

    private fun wrapSoapEnvelope(bodyInner: String): String {
        return """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body>$bodyInner</s:Body>
</s:Envelope>"""
    }

    private fun extractXmlTagValue(xml: String, tagName: String): String? {
        val regex = Regex("""<(?:\w+:)?$tagName(?:\s[^>]*)?>([^<]*)</(?:\w+:)?$tagName>""", RegexOption.IGNORE_CASE)
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun escapeXml(raw: String): String {
        return raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    private fun buildBrowserHtml(baseUrl: String, catalog: List<IndexedFileEntity>): String {
        val rows = catalog.mapIndexed { idx, item ->
            val name = escapeXml(item.displayName)
            val mime = escapeXml(item.mimeType)
            """<li><a href="$baseUrl/media/$idx">$name</a> <small>($mime, ${item.sizeBytes} B)</small></li>"""
        }.joinToString("")
        return """<!doctype html>
<html><head><meta charset="utf-8"><title>AetherFiles DLNA Media Server</title></head>
<body style="font-family:sans-serif;background:#131916;color:#f3f6fa;padding:24px;">
<h2>AetherFiles Media Server</h2>
<p>Sharing ${catalog.size} media item(s) — <a href="$baseUrl/device.xml" style="color:#ca0013;">device.xml</a></p>
<ul>$rows</ul>
</body></html>"""
    }

    private fun resolveLocalInterfaceAndIp(): Pair<NetworkInterface?, String> {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
            val preferred = interfaces.sortedBy { iface ->
                val n = iface.name.lowercase()
                when {
                    n.startsWith("wlan") || n.startsWith("ap") -> 0
                    n.startsWith("eth") -> 1
                    n.startsWith("tun") || n.startsWith("rmnet") || n.startsWith("dummy") -> 3
                    else -> 2
                }
            }
            for (iface in preferred) {
                val addr = iface.inetAddresses.toList()
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                    ?: iface.inetAddresses.toList().filterIsInstance<Inet4Address>().firstOrNull { !it.isLoopbackAddress }
                if (addr?.hostAddress != null) {
                    return@runCatching iface to addr.hostAddress!!
                }
            }
            null to "127.0.0.1"
        }.getOrDefault(null to "127.0.0.1")
    }
}

private const val CONTENT_DIRECTORY_SCPD = """<?xml version="1.0" encoding="utf-8"?>
<scpd xmlns="urn:schemas-upnp-org:service-1-0">
  <specVersion><major>1</major><minor>0</minor></specVersion>
  <actionList>
    <action>
      <name>Browse</name>
      <argumentList>
        <argument><name>ObjectID</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_ObjectID</relatedStateVariable></argument>
        <argument><name>BrowseFlag</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_BrowseFlag</relatedStateVariable></argument>
        <argument><name>Filter</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_Filter</relatedStateVariable></argument>
        <argument><name>StartingIndex</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_Index</relatedStateVariable></argument>
        <argument><name>RequestedCount</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_Count</relatedStateVariable></argument>
        <argument><name>SortCriteria</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_SortCriteria</relatedStateVariable></argument>
        <argument><name>Result</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_Result</relatedStateVariable></argument>
        <argument><name>NumberReturned</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_Count</relatedStateVariable></argument>
        <argument><name>TotalMatches</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_Count</relatedStateVariable></argument>
        <argument><name>UpdateID</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_UpdateID</relatedStateVariable></argument>
      </argumentList>
    </action>
    <action>
      <name>Search</name>
      <argumentList>
        <argument><name>ContainerID</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_ObjectID</relatedStateVariable></argument>
        <argument><name>SearchCriteria</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_SearchCriteria</relatedStateVariable></argument>
        <argument><name>Filter</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_Filter</relatedStateVariable></argument>
        <argument><name>StartingIndex</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_Index</relatedStateVariable></argument>
        <argument><name>RequestedCount</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_Count</relatedStateVariable></argument>
        <argument><name>SortCriteria</name><direction>in</direction><relatedStateVariable>A_ARG_TYPE_SortCriteria</relatedStateVariable></argument>
        <argument><name>Result</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_Result</relatedStateVariable></argument>
        <argument><name>NumberReturned</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_Count</relatedStateVariable></argument>
        <argument><name>TotalMatches</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_Count</relatedStateVariable></argument>
        <argument><name>UpdateID</name><direction>out</direction><relatedStateVariable>A_ARG_TYPE_UpdateID</relatedStateVariable></argument>
      </argumentList>
    </action>
    <action>
      <name>GetSearchCapabilities</name>
      <argumentList>
        <argument><name>SearchCaps</name><direction>out</direction><relatedStateVariable>SearchCapabilities</relatedStateVariable></argument>
      </argumentList>
    </action>
    <action>
      <name>GetSortCapabilities</name>
      <argumentList>
        <argument><name>SortCaps</name><direction>out</direction><relatedStateVariable>SortCapabilities</relatedStateVariable></argument>
      </argumentList>
    </action>
    <action>
      <name>GetSystemUpdateID</name>
      <argumentList>
        <argument><name>Id</name><direction>out</direction><relatedStateVariable>SystemUpdateID</relatedStateVariable></argument>
      </argumentList>
    </action>
  </actionList>
  <serviceStateTable>
    <stateVariable sendEvents="no"><name>A_ARG_TYPE_ObjectID</name><dataType>string</dataType></stateVariable>
    <stateVariable sendEvents="no"><name>A_ARG_TYPE_Result</name><dataType>string</dataType></stateVariable>
    <stateVariable sendEvents="no"><name>A_ARG_TYPE_SearchCriteria</name><dataType>string</dataType></stateVariable>
    <stateVariable sendEvents="no"><name>A_ARG_TYPE_BrowseFlag</name><dataType>string</dataType><allowedValueList><allowedValue>BrowseMetadata</allowedValue><allowedValue>BrowseDirectChildren</allowedValue></allowedValueList></stateVariable>
    <stateVariable sendEvents="no"><name>A_ARG_TYPE_Filter</name><dataType>string</dataType></stateVariable>
    <stateVariable sendEvents="no"><name>A_ARG_TYPE_SortCriteria</name><dataType>string</dataType></stateVariable>
    <stateVariable sendEvents="no"><name>A_ARG_TYPE_Index</name><dataType>ui4</dataType></stateVariable>
    <stateVariable sendEvents="no"><name>A_ARG_TYPE_Count</name><dataType>ui4</dataType></stateVariable>
    <stateVariable sendEvents="no"><name>A_ARG_TYPE_UpdateID</name><dataType>ui4</dataType></stateVariable>
    <stateVariable sendEvents="no"><name>SearchCapabilities</name><dataType>string</dataType></stateVariable>
    <stateVariable sendEvents="no"><name>SortCapabilities</name><dataType>string</dataType></stateVariable>
    <stateVariable sendEvents="yes"><name>SystemUpdateID</name><dataType>ui4</dataType></stateVariable>
  </serviceStateTable>
</scpd>"""

private const val CONNECTION_MANAGER_SCPD = """<?xml version="1.0" encoding="utf-8"?>
<scpd xmlns="urn:schemas-upnp-org:service-1-0">
  <specVersion><major>1</major><minor>0</minor></specVersion>
  <actionList>
    <action>
      <name>GetProtocolInfo</name>
      <argumentList>
        <argument><name>Source</name><direction>out</direction><relatedStateVariable>SourceProtocolInfo</relatedStateVariable></argument>
        <argument><name>Sink</name><direction>out</direction><relatedStateVariable>SinkProtocolInfo</relatedStateVariable></argument>
      </argumentList>
    </action>
    <action>
      <name>GetCurrentConnectionIDs</name>
      <argumentList>
        <argument><name>ConnectionIDs</name><direction>out</direction><relatedStateVariable>CurrentConnectionIDs</relatedStateVariable></argument>
      </argumentList>
    </action>
  </actionList>
  <serviceStateTable>
    <stateVariable sendEvents="yes"><name>SourceProtocolInfo</name><dataType>string</dataType></stateVariable>
    <stateVariable sendEvents="yes"><name>SinkProtocolInfo</name><dataType>string</dataType></stateVariable>
    <stateVariable sendEvents="yes"><name>CurrentConnectionIDs</name><dataType>string</dataType></stateVariable>
  </serviceStateTable>
</scpd>"""
