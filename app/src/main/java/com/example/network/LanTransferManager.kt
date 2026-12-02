package com.example.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.example.data.db.AetherDao
import com.example.data.db.TransferRecordEntity
import com.example.security.CryptoManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

data class LanPeer(
    val serviceName: String,
    val host: String,
    val port: Int
)

data class LanTransferState(
    val isServerRunning: Boolean = false,
    val localIp: String = "0.0.0.0",
    val listenPort: Int = 0,
    val pairingPin: String = "482910",
    val discoveredPeers: List<LanPeer> = emptyList(),
    val statusMessage: String = "LAN E2EE Receiver Offline"
)

/**
 * End-to-end encrypted LAN P2P file transfer using NsdManager mDNS discovery
 * and chunked AES-256-GCM encrypted TCP streams authenticated by pairing PIN.
 */
class LanTransferManager(
    private val context: Context,
    private val dao: AetherDao,
    private val inboxDir: File
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val serviceType = "_aetherfiles._tcp."

    private var serverSocket: ServerSocket? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    private val _state = MutableStateFlow(
        LanTransferState(
            localIp = resolveLocalIp(),
            pairingPin = (100000 + SecureRandom().nextInt(900000)).toString()
        )
    )
    val state: StateFlow<LanTransferState> = _state.asStateFlow()

    fun regeneratePin() {
        val nextPin = (100000 + SecureRandom().nextInt(900000)).toString()
        _state.value = _state.value.copy(pairingPin = nextPin)
    }

    fun startLanNode() {
        if (_state.value.isServerRunning) return
        scope.launch {
            runCatching {
                val socket = ServerSocket(0)
                serverSocket = socket
                val port = socket.localPort
                val ip = resolveLocalIp()
                _state.value = _state.value.copy(
                    isServerRunning = true,
                    localIp = ip,
                    listenPort = port,
                    statusMessage = "Listening E2EE on $ip:$port"
                )
                registerNsdService(port)
                startNsdDiscovery()

                while (!socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handleIncomingClient(client) }
                }
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    isServerRunning = false,
                    statusMessage = "LAN error: ${err.message}"
                )
            }
        }
    }

    fun stopLanNode() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { registrationListener?.let { nsdManager?.unregisterService(it) } }
        runCatching { discoveryListener?.let { nsdManager?.stopServiceDiscovery(it) } }
        registrationListener = null
        discoveryListener = null
        _state.value = _state.value.copy(
            isServerRunning = false,
            listenPort = 0,
            discoveredPeers = emptyList(),
            statusMessage = "LAN E2EE Receiver Offline"
        )
    }

    suspend fun sendEncryptedFile(
        host: String,
        port: Int,
        pin: String,
        file: File,
        displayName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val sessionKey = CryptoManager.deriveSessionKeyFromPin(pin, salt)
            Socket(host.trim(), port).use { socket ->
                socket.soTimeout = 20_000
                DataOutputStream(socket.getOutputStream().buffered()).use { out ->
                    out.writeUTF("AETHER_E2EE_V1")
                    out.write(salt)
                    val encryptedName = CryptoManager.encryptBytes(displayName.toByteArray(Charsets.UTF_8), sessionKey)
                    out.writeInt(encryptedName.size)
                    out.write(encryptedName)
                    out.writeLong(file.length())

                    val buf = ByteArray(64 * 1024)
                    file.inputStream().use { input ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
                            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                            cipher.init(Cipher.ENCRYPT_MODE, sessionKey, GCMParameterSpec(128, iv))
                            val enc = cipher.doFinal(buf, 0, read)
                            out.writeInt(enc.size + 12)
                            out.write(iv)
                            out.write(enc)
                        }
                    }
                    out.writeInt(0)
                    out.flush()
                }
            }
            dao.insertTransferRecord(
                TransferRecordEntity(
                    direction = "LAN_SEND",
                    fileName = displayName,
                    sizeBytes = file.length(),
                    peerOrProvider = "$host:$port",
                    isEncrypted = true,
                    status = "Verified E2EE"
                )
            )
        }
    }

    private suspend fun handleIncomingClient(socket: Socket) {
        runCatching {
            socket.use { s ->
                s.soTimeout = 25_000
                DataInputStream(s.getInputStream().buffered()).use { input ->
                    val magic = input.readUTF()
                    require(magic == "AETHER_E2EE_V1") { "Invalid protocol" }
                    val salt = ByteArray(16)
                    input.readFully(salt)
                    val sessionKey = CryptoManager.deriveSessionKeyFromPin(_state.value.pairingPin, salt)

                    val nameLen = input.readInt()
                    require(nameLen in 16..4096) { "Invalid filename payload" }
                    val encName = ByteArray(nameLen)
                    input.readFully(encName)
                    val rawName = String(CryptoManager.decryptBytes(encName, sessionKey), Charsets.UTF_8)
                    val safeName = rawName.substringAfterLast('/').replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                    val expectedSize = input.readLong()

                    inboxDir.mkdirs()
                    val destFile = File(inboxDir, "LAN_$safeName")
                    var receivedBytes = 0L
                    destFile.outputStream().buffered().use { out ->
                        while (true) {
                            val chunkLen = input.readInt()
                            if (chunkLen <= 0) break
                            require(chunkLen in 29..(64 * 1024 + 64)) { "Invalid encrypted chunk" }
                            val payload = ByteArray(chunkLen)
                            input.readFully(payload)
                            val plain = CryptoManager.decryptBytes(payload, sessionKey)
                            out.write(plain)
                            receivedBytes += plain.size
                        }
                    }
                    dao.insertTransferRecord(
                        TransferRecordEntity(
                            direction = "LAN_RECEIVE",
                            fileName = destFile.name,
                            sizeBytes = if (receivedBytes > 0) receivedBytes else expectedSize,
                            peerOrProvider = s.inetAddress.hostAddress ?: "LAN Peer",
                            isEncrypted = true,
                            status = "Verified E2EE"
                        )
                    )
                    _state.value = _state.value.copy(
                        statusMessage = "Received encrypted file: ${destFile.name}"
                    )
                }
            }
        }.onFailure { err ->
            _state.value = _state.value.copy(
                statusMessage = "Incoming transfer rejected (PIN mismatch or error): ${err.message}"
            )
        }
    }

    private fun registerNsdService(port: Int) {
        val info = NsdServiceInfo().apply {
            serviceName = "AetherFiles-${Build.MODEL.take(12)}"
            serviceType = this@LanTransferManager.serviceType
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        runCatching { nsdManager?.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private fun startNsdDiscovery() {
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                nsdManager?.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val hostAddr = resolved.host?.hostAddress ?: return
                        if (hostAddr == _state.value.localIp && resolved.port == _state.value.listenPort) return
                        val peer = LanPeer(resolved.serviceName, hostAddr, resolved.port)
                        val current = _state.value.discoveredPeers.filterNot {
                            it.host == peer.host && it.port == peer.port
                        }
                        _state.value = _state.value.copy(discoveredPeers = current + peer)
                    }
                })
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                _state.value = _state.value.copy(
                    discoveredPeers = _state.value.discoveredPeers.filterNot {
                        it.serviceName == serviceInfo.serviceName
                    }
                )
            }

            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        discoveryListener = listener
        runCatching { nsdManager?.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener) }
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
