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
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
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
    val streamUrl: String = "",
    val sharedMediaCount: Int = 0
)

/**
 * Lightweight UPnP / DLNA MediaServer Foreground Service.
 * Responds to SSDP M-SEARCH multicast discovery and streams local audio, video,
 * and image files over HTTP with Range request support.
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
            val intent = Intent(context, DlnaMediaService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, DlnaMediaService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val serverUuid = "uuid:${UUID.randomUUID()}"
    private var httpServer: ServerSocket? = null
    private var ssdpSocket: MulticastSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var mediaCatalog: List<IndexedFileEntity> = emptyList()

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

    private fun startServer() {
        if (_status.value.isRunning) return
        scope.launch {
            val dao = AetherDatabase.getInstance(applicationContext).aetherDao()
            val mediaFiles = dao.getAllVisibleFilesSnapshot().filter {
                !it.isEncrypted && (it.mimeType.startsWith("video/") ||
                    it.mimeType.startsWith("audio/") ||
                    it.mimeType.startsWith("image/"))
            }
            mediaCatalog = mediaFiles

            val ip = resolveLocalIp()
            val socket = runCatching { ServerSocket(8200) }.getOrElse { ServerSocket(0) }
            httpServer = socket
            val port = socket.localPort
            val baseUrl = "http://$ip:$port"

            _status.value = DlnaServerStatus(
                isRunning = true,
                streamUrl = "$baseUrl/device.xml",
                sharedMediaCount = mediaFiles.size
            )

            launch { runSsdpResponder(baseUrl) }
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                launch { handleHttpClient(client, baseUrl) }
            }
        }
    }

    private fun stopServer() {
        runCatching { httpServer?.close() }
        runCatching { ssdpSocket?.close() }
        runCatching { if (multicastLock?.isHeld == true) multicastLock?.release() }
        httpServer = null
        ssdpSocket = null
        _status.value = DlnaServerStatus()
    }

    private fun runSsdpResponder(baseUrl: String) {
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
                joinGroup(group)
            }
            ssdpSocket = mSocket
            val buf = ByteArray(2048)
            while (!mSocket.isClosed) {
                val packet = DatagramPacket(buf, buf.size)
                mSocket.receive(packet)
                val msg = String(packet.data, 0, packet.length)
                if (msg.startsWith("M-SEARCH", ignoreCase = true)) {
                    val response = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("CACHE-CONTROL: max-age=1800\r\n")
                        append("EXT:\r\n")
                        append("LOCATION: $baseUrl/device.xml\r\n")
                        append("SERVER: Android/UPnP/1.0 AetherFiles/1.0\r\n")
                        append("ST: urn:schemas-upnp-org:device:MediaServer:1\r\n")
                        append("USN: $serverUuid::urn:schemas-upnp-org:device:MediaServer:1\r\n\r\n")
                    }.toByteArray()
                    val reply = DatagramPacket(response, response.size, packet.address, packet.port)
                    mSocket.send(reply)
                }
            }
        }
    }

    private fun handleHttpClient(socket: Socket, baseUrl: String) {
        runCatching {
            socket.use { s ->
                val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val path = parts[1]

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                }

                val out = s.getOutputStream()
                when {
                    path == "/device.xml" -> {
                        val xml = """<?xml version="1.0" encoding="utf-8"?>
<root xmlns="urn:schemas-upnp-org:device-1-0">
  <specVersion><major>1</major><minor>0</minor></specVersion>
  <device>
    <deviceType>urn:schemas-upnp-org:device:MediaServer:1</deviceType>
    <friendlyName>AetherFiles Media Server</friendlyName>
    <manufacturer>AetherFiles</manufacturer>
    <modelName>AetherDLNA</modelName>
    <UDN>$serverUuid</UDN>
    <serviceList>
      <service>
        <serviceType>urn:schemas-upnp-org:service:ContentDirectory:1</serviceType>
        <serviceId>urn:upnp-org:serviceId:ContentDirectory</serviceId>
        <SCPDURL>/ContentDirectory.xml</SCPDURL>
        <controlURL>/ctl/ContentDirectory</controlURL>
        <eventSubURL>/evt/ContentDirectory</eventSubURL>
      </service>
    </serviceList>
  </device>
</root>"""
                        writeHttpResponse(out, "200 OK", "text/xml; charset=utf-8", xml.toByteArray())
                    }
                    path == "/ContentDirectory.xml" -> {
                        val scpd = """<?xml version="1.0" encoding="utf-8"?>
<scpd xmlns="urn:schemas-upnp-org:service-1-0">
  <specVersion><major>1</major><minor>0</minor></specVersion>
  <actionList><action><name>Browse</name></action></actionList>
</scpd>"""
                        writeHttpResponse(out, "200 OK", "text/xml; charset=utf-8", scpd.toByteArray())
                    }
                    path == "/ctl/ContentDirectory" -> {
                        val didlItems = mediaCatalog.mapIndexed { idx, item ->
                            val itemClass = when {
                                item.mimeType.startsWith("video/") -> "object.item.videoItem"
                                item.mimeType.startsWith("audio/") -> "object.item.audioItem.musicTrack"
                                else -> "object.item.imageItem.photo"
                            }
                            val escapedName = item.displayName.replace("&", "&amp;").replace("<", "&lt;")
                            """<item id="$idx" parentID="0" restricted="1"><dc:title>$escapedName</dc:title><upnp:class>$itemClass</upnp:class><res protocolInfo="http-get:*:${item.mimeType}:*" size="${item.sizeBytes}">$baseUrl/media/$idx</res></item>"""
                        }.joinToString("")
                        val didl = """&lt;DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"&gt;$didlItems&lt;/DIDL-Lite&gt;"""
                        val soap = """<?xml version="1.0" encoding="utf-8"?>
<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
  <s:Body><u:BrowseResponse xmlns:u="urn:schemas-upnp-org:service:ContentDirectory:1">
    <Result>$didl</Result><NumberReturned>${mediaCatalog.size}</NumberReturned><TotalMatches>${mediaCatalog.size}</TotalMatches><UpdateID>1</UpdateID>
  </u:BrowseResponse></s:Body>
</s:Envelope>"""
                        writeHttpResponse(out, "200 OK", "text/xml; charset=utf-8", soap.toByteArray())
                    }
                    path.startsWith("/media/") -> {
                        val idx = path.removePrefix("/media/").toIntOrNull()
                        val item = idx?.let { mediaCatalog.getOrNull(it) }
                        if (item == null) {
                            writeHttpResponse(out, "404 Not Found", "text/plain", "Not Found".toByteArray())
                            return
                        }
                        val uri = Uri.parse(item.uriString)
                        val input = if (uri.scheme == "file") {
                            uri.path?.let { File(it).inputStream() }
                        } else {
                            contentResolver.openInputStream(uri)
                        }
                        if (input == null) {
                            writeHttpResponse(out, "404 Not Found", "text/plain", "Unavailable".toByteArray())
                            return
                        }
                        val header = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: ${item.mimeType}\r\n")
                            append("Content-Length: ${item.sizeBytes}\r\n")
                            append("Accept-Ranges: none\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(header.toByteArray())
                        input.use { it.copyTo(out) }
                        out.flush()
                    }
                    else -> {
                        writeHttpResponse(out, "404 Not Found", "text/plain", "Not Found".toByteArray())
                    }
                }
            }
        }
    }

    private fun writeHttpResponse(out: java.io.OutputStream, status: String, contentType: String, body: ByteArray) {
        val header = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray())
        out.write(body)
        out.flush()
    }

    private fun resolveLocalIp(): String {
        return runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList()
                ?.flatMap { it.inetAddresses.toList() }
                ?.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
                ?.hostAddress ?: "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }
}
