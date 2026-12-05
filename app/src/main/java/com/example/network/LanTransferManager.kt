package com.example.network

import android.content.Context
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Base64
import com.example.data.db.AetherDao
import com.example.data.db.TransferRecordEntity
import com.example.security.CryptoManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyPair
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

data class LanPeer(
    val serviceName: String,
    val host: String,
    val port: Int,
    val fingerprint: String = ""
)

data class LanQrPayload(
    val host: String,
    val port: Int,
    val pubKeyB64: String,
    val qrToken: String,
    val deviceName: String,
    val fingerprint: String
)

data class LanSendItem(
    val file: File,
    val displayName: String
)

data class IncomingLanTransferRequest(
    val requestId: String,
    val senderName: String,
    val senderIp: String,
    val peerFingerprint: String,
    val fileNames: List<String>,
    val totalBytes: Long,
    val matchCode4Digits: String,
    val isTrustedPeer: Boolean = false
)

data class LanTransferProgress(
    val isSending: Boolean,
    val peerName: String,
    val currentFileName: String,
    val currentFileIndex: Int,
    val totalFiles: Int,
    val bytesTransferred: Long,
    val totalBytes: Long,
    val bytesPerSecond: Long = 0L,
    val phase: String,
    val matchCode: String? = null
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class LanTransferState(
    val isServerRunning: Boolean = false,
    val localIp: String = "0.0.0.0",
    val listenPort: Int = 0,
    val deviceName: String = defaultDeviceLabel(),
    val deviceFingerprint: String = "",
    val pairingPin: String = "482910",
    val qrPairingUri: String = "",
    val discoveredPeers: List<LanPeer> = emptyList(),
    val incomingRequest: IncomingLanTransferRequest? = null,
    val activeTransfer: LanTransferProgress? = null,
    val statusMessage: String = "LAN E2EE Receiver Offline"
)

private fun defaultDeviceLabel(): String {
    val model = Build.MODEL?.trim().orEmpty().ifBlank { "Android" }
    return "AetherFiles-${model.take(14)}"
}

/**
 * Plug-and-play End-to-End Encrypted (E2EE) LAN P2P file transfer engine.
 *
 * Security & Protocol (`AETHER_E2EE_V2`):
 * - Ephemeral ECDH (secp256r1) key exchange with HKDF-SHA256 session keys for Perfect Forward Secrecy.
 * - Mode 1 (One-Tap Peer + Accept Prompt): Displays matching 4-digit SAS code on both devices and waits
 *   for explicit receiver approval before streaming AES-256-GCM encrypted 64 KB chunks + SHA-256 EOF check.
 * - Mode 2 (QR Pairing): Receiver advertises a one-time QR session token + ephemeral EC public key inside
 *   `aetherlan://v2?...` so scanning the receiver QR code pairs and encrypts automatically with zero typing.
 * - Also preserves `AETHER_E2EE_V1` legacy PIN fallback for restricted environments.
 */
class LanTransferManager(
    private val context: Context,
    private val dao: AetherDao,
    private val inboxDir: File,
    private val onFilesReceived: (() -> Unit)? = null
) {
    companion object {
        private const val PROTOCOL_V1 = "AETHER_E2EE_V1"
        private const val PROTOCOL_V2 = "AETHER_E2EE_V2"
        private const val MODE_INTERACTIVE = 1
        private const val MODE_QR = 2
        private const val CHUNK_SIZE = 64 * 1024

        fun parseQrPairingUri(raw: String): LanQrPayload? {
            val trimmed = raw.trim()
            if (!trimmed.startsWith("aetherlan://v2", ignoreCase = true)) return null
            return runCatching {
                val uri = Uri.parse(trimmed)
                val host = uri.getQueryParameter("host")?.takeIf { it.isNotBlank() } ?: return null
                val port = uri.getQueryParameter("port")?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
                val pub = uri.getQueryParameter("pub")?.takeIf { it.isNotBlank() } ?: return null
                val tok = uri.getQueryParameter("tok")?.takeIf { it.isNotBlank() } ?: return null
                val name = uri.getQueryParameter("name")?.takeIf { it.isNotBlank() } ?: "LAN Peer"
                val fp = uri.getQueryParameter("fp").orEmpty()
                // Validate EC key parses cleanly
                CryptoManager.decodeEcPublicKeyBase64(pub)
                LanQrPayload(
                    host = host,
                    port = port,
                    pubKeyB64 = pub,
                    qrToken = tok,
                    deviceName = name,
                    fingerprint = fp
                )
            }.getOrNull()
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val serviceType = "_aetherfiles._tcp."
    private val random = SecureRandom()

    private var serverSocket: ServerSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    @Volatile
    var onFilesReceivedListener: (() -> Unit)? = null

    private var qrKeyPair: KeyPair = CryptoManager.generateEphemeralEcKeyPair()
    private var qrToken: String = randomTokenHex()

    private val pendingDecisions = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    @Volatile
    private var activeClientSocket: Socket? = null
    private var activeTransferJob: Job? = null

    @Volatile
    private var trustedFingerprints: Set<String> = emptySet()

    private val _state = MutableStateFlow(
        LanTransferState(
            localIp = resolveLocalIp(),
            deviceFingerprint = CryptoManager.computePublicKeyFingerprint(qrKeyPair.public.encoded),
            pairingPin = (100000 + random.nextInt(900000)).toString()
        )
    )
    val state: StateFlow<LanTransferState> = _state.asStateFlow()

    fun updateTrustedFingerprints(fingerprints: Set<String>) {
        trustedFingerprints = fingerprints
    }

    fun regeneratePin() {
        val nextPin = (100000 + random.nextInt(900000)).toString()
        _state.value = _state.value.copy(pairingPin = nextPin)
    }

    fun regenerateQrSession() {
        qrKeyPair = CryptoManager.generateEphemeralEcKeyPair()
        qrToken = randomTokenHex()
        val current = _state.value
        val uri = if (current.isServerRunning && current.listenPort > 0) {
            buildQrPairingUri(current.localIp, current.listenPort)
        } else {
            ""
        }
        _state.value = current.copy(
            qrPairingUri = uri,
            deviceFingerprint = CryptoManager.computePublicKeyFingerprint(qrKeyPair.public.encoded)
        )
    }

    fun startLanNode() {
        if (_state.value.isServerRunning) return
        scope.launch {
            runCatching {
                acquireMulticastLock()
                val socket = ServerSocket(0)
                serverSocket = socket
                val port = socket.localPort
                val ip = resolveLocalIp()
                qrKeyPair = CryptoManager.generateEphemeralEcKeyPair()
                qrToken = randomTokenHex()
                val fp = CryptoManager.computePublicKeyFingerprint(qrKeyPair.public.encoded)
                _state.value = _state.value.copy(
                    isServerRunning = true,
                    localIp = ip,
                    listenPort = port,
                    deviceFingerprint = fp,
                    qrPairingUri = buildQrPairingUri(ip, port),
                    statusMessage = "Ready on Wi-Fi ($ip:$port) • Show QR or tap a peer"
                )
                registerNsdService(port)
                startNsdDiscovery()

                while (!socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handleIncomingClient(client) }
                }
            }.onFailure { err ->
                releaseMulticastLock()
                _state.value = _state.value.copy(
                    isServerRunning = false,
                    qrPairingUri = "",
                    statusMessage = "LAN error: ${err.message}"
                )
            }
        }
    }

    fun stopLanNode() {
        pendingDecisions.values.forEach { it.complete(false) }
        pendingDecisions.clear()
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { registrationListener?.let { nsdManager?.unregisterService(it) } }
        runCatching { discoveryListener?.let { nsdManager?.stopServiceDiscovery(it) } }
        registrationListener = null
        discoveryListener = null
        releaseMulticastLock()
        _state.value = _state.value.copy(
            isServerRunning = false,
            listenPort = 0,
            qrPairingUri = "",
            discoveredPeers = emptyList(),
            incomingRequest = null,
            activeTransfer = null,
            statusMessage = "LAN E2EE Receiver Offline"
        )
    }

    fun respondToIncomingTransfer(requestId: String, accepted: Boolean) {
        val deferred = pendingDecisions.remove(requestId)
        deferred?.complete(accepted)
        if (_state.value.incomingRequest?.requestId == requestId) {
            _state.value = _state.value.copy(incomingRequest = null)
        }
    }

    fun cancelActiveTransfer() {
        activeTransferJob?.cancel()
        runCatching { activeClientSocket?.close() }
        activeClientSocket = null
        _state.value = _state.value.copy(
            activeTransfer = null,
            statusMessage = if (_state.value.isServerRunning) "Transfer cancelled — Ready on Wi-Fi" else "Transfer cancelled"
        )
    }

    /**
     * Plug-and-play Mode 1: Connects to peer via ECDH P-256, shows 4-digit SAS match code,
     * awaits receiver's one-tap Accept prompt, and streams encrypted batch with SHA-256 verification.
     */
    suspend fun sendEncryptedBatchInteractive(
        host: String,
        port: Int,
        peerDisplayName: String,
        items: List<LanSendItem>
    ): Result<String> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Select at least one file"))
        runCatching {
            val myKeyPair = CryptoManager.generateEphemeralEcKeyPair()
            val myPubBytes = myKeyPair.public.encoded
            val myName = _state.value.deviceName
            val myFingerprint = CryptoManager.computePublicKeyFingerprint(myPubBytes)
            val totalBytes = items.sumOf { it.file.length() }

            Socket().use { socket ->
                activeClientSocket = socket
                socket.connect(InetSocketAddress(host.trim(), port), 8_000)
                socket.soTimeout = 75_000
                val out = DataOutputStream(socket.getOutputStream().buffered())
                val input = DataInputStream(socket.getInputStream().buffered())

                // 1. ClientHello
                out.writeUTF(PROTOCOL_V2)
                out.writeByte(MODE_INTERACTIVE)
                out.writeUTF(myName)
                out.writeUTF(myFingerprint)
                out.writeInt(myPubBytes.size)
                out.write(myPubBytes)
                out.writeInt(items.size)
                out.writeLong(totalBytes)
                items.forEach { item ->
                    out.writeUTF(item.displayName)
                    out.writeLong(item.file.length())
                }
                out.flush()

                // 2. ServerHello
                val serverName = input.readUTF()
                val serverFingerprint = input.readUTF()
                val serverPubLen = input.readInt()
                require(serverPubLen in 32..512) { "Invalid peer public key" }
                val serverPubBytes = ByteArray(serverPubLen)
                input.readFully(serverPubBytes)
                val serverPubKey = CryptoManager.decodeEcPublicKeyBytes(serverPubBytes)

                val transcript = buildInteractiveTranscript(
                    senderPub = myPubBytes,
                    serverPub = serverPubBytes,
                    fileCount = items.size,
                    totalBytes = totalBytes,
                    senderName = myName,
                    serverName = serverName
                )
                val sharedSecret = CryptoManager.deriveEcdhSharedSecret(myKeyPair.private, serverPubKey)
                val sasCode = CryptoManager.computeSasMatchCode4(sharedSecret, transcript)
                val sessionKey = CryptoManager.deriveLanSessionKey(sharedSecret, transcript)

                _state.value = _state.value.copy(
                    activeTransfer = LanTransferProgress(
                        isSending = true,
                        peerName = serverName,
                        currentFileName = items.first().displayName,
                        currentFileIndex = 0,
                        totalFiles = items.size,
                        bytesTransferred = 0L,
                        totalBytes = totalBytes,
                        phase = "Waiting for $serverName to tap Accept...",
                        matchCode = sasCode
                    ),
                    statusMessage = "Waiting for $serverName to confirm code $sasCode"
                )

                // 3. Authenticated decision from receiver
                val decLen = input.readInt()
                require(decLen in 17..256) { "Invalid receiver confirmation" }
                val decPayload = ByteArray(decLen)
                input.readFully(decPayload)
                val decisionBytes = CryptoManager.decryptBytes(decPayload, sessionKey)
                val accepted = decisionBytes.isNotEmpty() && decisionBytes[0] == 1.toByte()
                require(accepted) { "$serverName declined the transfer" }

                // 4. Stream encrypted chunks for all files
                streamBatchEncrypted(
                    items = items,
                    sessionKey = sessionKey,
                    out = out,
                    peerLabel = serverName,
                    matchCode = sasCode,
                    totalBytes = totalBytes
                )

                // 5. Wait for final authenticated integrity receipt
                val receiptLen = input.readInt()
                require(receiptLen in 17..512) { "Missing transfer receipt" }
                val receiptEnc = ByteArray(receiptLen)
                input.readFully(receiptEnc)
                val receipt = String(CryptoManager.decryptBytes(receiptEnc, sessionKey), Charsets.UTF_8)
                require(receipt == "OK_VERIFIED") { "Peer integrity check failed: $receipt" }

                items.forEach { item ->
                    dao.insertTransferRecord(
                        TransferRecordEntity(
                            direction = "LAN_SEND",
                            fileName = item.displayName,
                            sizeBytes = item.file.length(),
                            peerOrProvider = "$serverName ($host)",
                            isEncrypted = true,
                            status = "E2EE ECDH ($sasCode)"
                        )
                    )
                }
                _state.value = _state.value.copy(
                    activeTransfer = null,
                    statusMessage = "Sent ${items.size} file(s) to $serverName (Verified E2EE)"
                )
                serverFingerprint.ifBlank { peerDisplayName }
            }
        }.also {
            activeClientSocket = null
            it.onFailure { err ->
                _state.value = _state.value.copy(
                    activeTransfer = null,
                    statusMessage = "LAN transfer stopped: ${err.message}"
                )
            }
        }
    }

    /**
     * Plug-and-play Mode 2: Connects using a scanned receiver QR (`LanQrPayload`), authenticates
     * with the QR one-time token + ECDH P-256, and streams encrypted files immediately with zero prompts.
     */
    suspend fun sendEncryptedBatchViaQr(
        qrPayload: LanQrPayload,
        items: List<LanSendItem>
    ): Result<String> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Select at least one file"))
        runCatching {
            val myKeyPair = CryptoManager.generateEphemeralEcKeyPair()
            val myPubBytes = myKeyPair.public.encoded
            val myName = _state.value.deviceName
            val myFingerprint = CryptoManager.computePublicKeyFingerprint(myPubBytes)
            val receiverPub = CryptoManager.decodeEcPublicKeyBase64(qrPayload.pubKeyB64)
            val receiverPubBytes = receiverPub.encoded
            val totalBytes = items.sumOf { it.file.length() }

            Socket().use { socket ->
                activeClientSocket = socket
                socket.connect(InetSocketAddress(qrPayload.host, qrPayload.port), 8_000)
                socket.soTimeout = 45_000
                val out = DataOutputStream(socket.getOutputStream().buffered())
                val input = DataInputStream(socket.getInputStream().buffered())

                out.writeUTF(PROTOCOL_V2)
                out.writeByte(MODE_QR)
                out.writeUTF(qrPayload.qrToken)
                out.writeUTF(myName)
                out.writeUTF(myFingerprint)
                out.writeInt(myPubBytes.size)
                out.write(myPubBytes)
                out.writeInt(items.size)
                out.writeLong(totalBytes)
                items.forEach { item ->
                    out.writeUTF(item.displayName)
                    out.writeLong(item.file.length())
                }
                out.flush()

                val transcript = buildQrTranscript(
                    qrToken = qrPayload.qrToken,
                    senderPub = myPubBytes,
                    receiverPub = receiverPubBytes,
                    fileCount = items.size,
                    totalBytes = totalBytes
                )
                val sharedSecret = CryptoManager.deriveEcdhSharedSecret(myKeyPair.private, receiverPub)
                val sessionKey = CryptoManager.deriveLanSessionKey(sharedSecret, transcript)

                val ackLen = input.readInt()
                require(ackLen in 17..256) { "QR session rejected or expired — refresh QR on receiver" }
                val ackEnc = ByteArray(ackLen)
                input.readFully(ackEnc)
                val ack = String(CryptoManager.decryptBytes(ackEnc, sessionKey), Charsets.UTF_8)
                require(ack == "ACCEPT_QR") { "QR token authentication failed" }

                streamBatchEncrypted(
                    items = items,
                    sessionKey = sessionKey,
                    out = out,
                    peerLabel = qrPayload.deviceName,
                    matchCode = "QR",
                    totalBytes = totalBytes
                )

                val receiptLen = input.readInt()
                require(receiptLen in 17..512) { "Missing transfer receipt" }
                val receiptEnc = ByteArray(receiptLen)
                input.readFully(receiptEnc)
                val receipt = String(CryptoManager.decryptBytes(receiptEnc, sessionKey), Charsets.UTF_8)
                require(receipt == "OK_VERIFIED") { "Peer integrity check failed" }

                items.forEach { item ->
                    dao.insertTransferRecord(
                        TransferRecordEntity(
                            direction = "LAN_SEND",
                            fileName = item.displayName,
                            sizeBytes = item.file.length(),
                            peerOrProvider = "${qrPayload.deviceName} (QR)",
                            isEncrypted = true,
                            status = "E2EE QR Verified"
                        )
                    )
                }
                _state.value = _state.value.copy(
                    activeTransfer = null,
                    statusMessage = "Sent ${items.size} file(s) via QR E2EE to ${qrPayload.deviceName}"
                )
                qrPayload.fingerprint
            }
        }.also {
            activeClientSocket = null
            it.onFailure { err ->
                _state.value = _state.value.copy(
                    activeTransfer = null,
                    statusMessage = "QR transfer error: ${err.message}"
                )
            }
        }
    }

    /**
     * Legacy V1 PIN-authenticated transfer preserved for backward-compatible manual IP/PIN transfers.
     */
    suspend fun sendEncryptedFile(
        host: String,
        port: Int,
        pin: String,
        file: File,
        displayName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val salt = ByteArray(16).also { random.nextBytes(it) }
            val sessionKey = CryptoManager.deriveSessionKeyFromPin(pin, salt)
            Socket(host.trim(), port).use { socket ->
                socket.soTimeout = 20_000
                DataOutputStream(socket.getOutputStream().buffered()).use { out ->
                    out.writeUTF(PROTOCOL_V1)
                    out.write(salt)
                    val encryptedName = CryptoManager.encryptBytes(displayName.toByteArray(Charsets.UTF_8), sessionKey)
                    out.writeInt(encryptedName.size)
                    out.write(encryptedName)
                    out.writeLong(file.length())

                    val buf = ByteArray(CHUNK_SIZE)
                    file.inputStream().use { input ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            val iv = ByteArray(12).also { random.nextBytes(it) }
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
                    status = "Legacy PIN E2EE"
                )
            )
        }
    }

    private fun streamBatchEncrypted(
        items: List<LanSendItem>,
        sessionKey: javax.crypto.SecretKey,
        out: DataOutputStream,
        peerLabel: String,
        matchCode: String,
        totalBytes: Long
    ) {
        val startedAtMs = System.currentTimeMillis()
        var totalSent = 0L
        val buf = ByteArray(CHUNK_SIZE)

        items.forEachIndexed { index, item ->
            val sha = MessageDigest.getInstance("SHA-256")
            val encMeta = CryptoManager.encryptBytes(item.displayName.toByteArray(Charsets.UTF_8), sessionKey)
            out.writeInt(encMeta.size)
            out.write(encMeta)
            out.writeLong(item.file.length())

            item.file.inputStream().use { fileIn ->
                while (true) {
                    val read = fileIn.read(buf)
                    if (read <= 0) break
                    sha.update(buf, 0, read)
                    val iv = ByteArray(12).also { random.nextBytes(it) }
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.ENCRYPT_MODE, sessionKey, GCMParameterSpec(128, iv))
                    val enc = cipher.doFinal(buf, 0, read)
                    out.writeInt(enc.size + 12)
                    out.write(iv)
                    out.write(enc)
                    totalSent += read

                    val elapsedMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
                    val bps = (totalSent * 1000L) / elapsedMs
                    _state.value = _state.value.copy(
                        activeTransfer = LanTransferProgress(
                            isSending = true,
                            peerName = peerLabel,
                            currentFileName = item.displayName,
                            currentFileIndex = index + 1,
                            totalFiles = items.size,
                            bytesTransferred = totalSent,
                            totalBytes = totalBytes,
                            bytesPerSecond = bps,
                            phase = "Encrypting & sending...",
                            matchCode = matchCode
                        )
                    )
                }
            }
            out.writeInt(0) // End of this file's chunks
            val encDigest = CryptoManager.encryptBytes(sha.digest(), sessionKey)
            out.writeInt(encDigest.size)
            out.write(encDigest)
        }
        out.flush()
    }

    private suspend fun handleIncomingClient(socket: Socket) {
        runCatching {
            socket.use { s ->
                s.soTimeout = 75_000
                val input = DataInputStream(s.getInputStream().buffered())
                val out = DataOutputStream(s.getOutputStream().buffered())
                val magic = input.readUTF()
                when (magic) {
                    PROTOCOL_V1 -> handleIncomingV1(s, input)
                    PROTOCOL_V2 -> handleIncomingV2(s, input, out)
                    else -> throw IllegalArgumentException("Unsupported protocol: $magic")
                }
            }
        }.onFailure { err ->
            _state.value = _state.value.copy(
                activeTransfer = null,
                statusMessage = "Incoming transfer rejected: ${err.message}"
            )
        }
    }

    private suspend fun handleIncomingV2(
        socket: Socket,
        input: DataInputStream,
        out: DataOutputStream
    ) {
        val mode = input.readByte().toInt()
        when (mode) {
            MODE_INTERACTIVE -> {
                val senderName = input.readUTF()
                val senderFingerprint = input.readUTF()
                val senderPubLen = input.readInt()
                require(senderPubLen in 32..512) { "Invalid peer public key" }
                val senderPubBytes = ByteArray(senderPubLen)
                input.readFully(senderPubBytes)
                val senderPub = CryptoManager.decodeEcPublicKeyBytes(senderPubBytes)

                val fileCount = input.readInt()
                require(fileCount in 1..200) { "Invalid file batch size" }
                val totalBytes = input.readLong()
                val fileNames = List(fileCount) {
                    val name = input.readUTF()
                    input.readLong()
                    name
                }

                val myKeyPair = CryptoManager.generateEphemeralEcKeyPair()
                val myPubBytes = myKeyPair.public.encoded
                val myName = _state.value.deviceName
                val myFingerprint = CryptoManager.computePublicKeyFingerprint(myPubBytes)

                out.writeUTF(myName)
                out.writeUTF(myFingerprint)
                out.writeInt(myPubBytes.size)
                out.write(myPubBytes)
                out.flush()

                val transcript = buildInteractiveTranscript(
                    senderPub = senderPubBytes,
                    serverPub = myPubBytes,
                    fileCount = fileCount,
                    totalBytes = totalBytes,
                    senderName = senderName,
                    serverName = myName
                )
                val sharedSecret = CryptoManager.deriveEcdhSharedSecret(myKeyPair.private, senderPub)
                val sasCode = CryptoManager.computeSasMatchCode4(sharedSecret, transcript)
                val sessionKey = CryptoManager.deriveLanSessionKey(sharedSecret, transcript)

                val reqId = UUID.randomUUID().toString()
                val decisionDeferred = CompletableDeferred<Boolean>()
                pendingDecisions[reqId] = decisionDeferred

                _state.value = _state.value.copy(
                    incomingRequest = IncomingLanTransferRequest(
                        requestId = reqId,
                        senderName = senderName,
                        senderIp = socket.inetAddress.hostAddress ?: "Wi-Fi Peer",
                        peerFingerprint = senderFingerprint,
                        fileNames = fileNames,
                        totalBytes = totalBytes,
                        matchCode4Digits = sasCode,
                        isTrustedPeer = senderFingerprint in trustedFingerprints
                    ),
                    statusMessage = "$senderName wants to send ${fileNames.size} file(s) • Code $sasCode"
                )

                val accepted = withTimeoutOrNull(65_000L) { decisionDeferred.await() } ?: false
                pendingDecisions.remove(reqId)
                if (_state.value.incomingRequest?.requestId == reqId) {
                    _state.value = _state.value.copy(incomingRequest = null)
                }

                val decisionEnc = CryptoManager.encryptBytes(
                    byteArrayOf(if (accepted) 1 else 0),
                    sessionKey
                )
                out.writeInt(decisionEnc.size)
                out.write(decisionEnc)
                out.flush()
                if (!accepted) {
                    _state.value = _state.value.copy(statusMessage = "Declined transfer from $senderName")
                    return
                }

                receiveEncryptedBatch(
                    socket = socket,
                    input = input,
                    out = out,
                    sessionKey = sessionKey,
                    fileCount = fileCount,
                    totalBytes = totalBytes,
                    peerLabel = senderName,
                    matchCode = sasCode,
                    statusTag = "Verified E2EE ($sasCode)"
                )
            }

            MODE_QR -> {
                val presentedToken = input.readUTF()
                val senderName = input.readUTF()
                val senderFingerprint = input.readUTF()
                val senderPubLen = input.readInt()
                require(senderPubLen in 32..512) { "Invalid peer public key" }
                val senderPubBytes = ByteArray(senderPubLen)
                input.readFully(senderPubBytes)
                val senderPub = CryptoManager.decodeEcPublicKeyBytes(senderPubBytes)

                val fileCount = input.readInt()
                require(fileCount in 1..200) { "Invalid file batch size" }
                val totalBytes = input.readLong()
                repeat(fileCount) {
                    input.readUTF()
                    input.readLong()
                }

                if (presentedToken != qrToken) {
                    out.writeInt(0)
                    out.flush()
                    throw IllegalStateException("Expired or mismatched QR pairing token")
                }

                val activeKeyPair = qrKeyPair
                val transcript = buildQrTranscript(
                    qrToken = qrToken,
                    senderPub = senderPubBytes,
                    receiverPub = activeKeyPair.public.encoded,
                    fileCount = fileCount,
                    totalBytes = totalBytes
                )
                val sharedSecret = CryptoManager.deriveEcdhSharedSecret(activeKeyPair.private, senderPub)
                val sessionKey = CryptoManager.deriveLanSessionKey(sharedSecret, transcript)

                val ackEnc = CryptoManager.encryptBytes("ACCEPT_QR".toByteArray(Charsets.UTF_8), sessionKey)
                out.writeInt(ackEnc.size)
                out.write(ackEnc)
                out.flush()

                receiveEncryptedBatch(
                    socket = socket,
                    input = input,
                    out = out,
                    sessionKey = sessionKey,
                    fileCount = fileCount,
                    totalBytes = totalBytes,
                    peerLabel = "$senderName ($senderFingerprint)",
                    matchCode = "QR",
                    statusTag = "E2EE QR Verified"
                )
            }

            else -> throw IllegalArgumentException("Unknown V2 transfer mode: $mode")
        }
    }

    private suspend fun receiveEncryptedBatch(
        socket: Socket,
        input: DataInputStream,
        out: DataOutputStream,
        sessionKey: javax.crypto.SecretKey,
        fileCount: Int,
        totalBytes: Long,
        peerLabel: String,
        matchCode: String,
        statusTag: String
    ) {
        inboxDir.mkdirs()
        val startedAtMs = System.currentTimeMillis()
        var totalReceived = 0L
        val savedNames = mutableListOf<String>()

        for (index in 0 until fileCount) {
            val metaLen = input.readInt()
            require(metaLen in 17..4096) { "Invalid filename metadata" }
            val encMeta = ByteArray(metaLen)
            input.readFully(encMeta)
            val rawName = String(CryptoManager.decryptBytes(encMeta, sessionKey), Charsets.UTF_8)
            val safeName = rawName.substringAfterLast('/').substringAfterLast('\\')
                .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
                .ifBlank { "received_${System.currentTimeMillis()}" }
            input.readLong() // declared file length

            var destFile = File(inboxDir, "LAN_$safeName")
            if (destFile.exists()) {
                val base = destFile.nameWithoutExtension
                val ext = destFile.extension.let { if (it.isNotEmpty()) ".$it" else "" }
                destFile = File(inboxDir, "${base}_${System.currentTimeMillis() % 10_000}$ext")
            }

            val sha = MessageDigest.getInstance("SHA-256")
            var fileBytes = 0L
            destFile.outputStream().buffered().use { fileOut ->
                while (true) {
                    val chunkLen = input.readInt()
                    if (chunkLen <= 0) break
                    require(chunkLen in 29..(CHUNK_SIZE + 64)) { "Invalid encrypted chunk" }
                    val payload = ByteArray(chunkLen)
                    input.readFully(payload)
                    val plain = CryptoManager.decryptBytes(payload, sessionKey)
                    sha.update(plain)
                    fileOut.write(plain)
                    fileBytes += plain.size
                    totalReceived += plain.size

                    val elapsedMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
                    val bps = (totalReceived * 1000L) / elapsedMs
                    _state.value = _state.value.copy(
                        activeTransfer = LanTransferProgress(
                            isSending = false,
                            peerName = peerLabel,
                            currentFileName = destFile.name,
                            currentFileIndex = index + 1,
                            totalFiles = fileCount,
                            bytesTransferred = totalReceived,
                            totalBytes = totalBytes,
                            bytesPerSecond = bps,
                            phase = "Decrypting stream...",
                            matchCode = matchCode
                        )
                    )
                }
            }

            val digestLen = input.readInt()
            require(digestLen in 17..256) { "Missing file SHA-256 tag" }
            val encDigest = ByteArray(digestLen)
            input.readFully(encDigest)
            val expectedDigest = CryptoManager.decryptBytes(encDigest, sessionKey)
            if (!MessageDigest.isEqual(sha.digest(), expectedDigest)) {
                destFile.delete()
                throw IllegalStateException("SHA-256 integrity mismatch for ${destFile.name}")
            }

            savedNames += destFile.name
            dao.insertTransferRecord(
                TransferRecordEntity(
                    direction = "LAN_RECEIVE",
                    fileName = destFile.name,
                    sizeBytes = fileBytes,
                    peerOrProvider = socket.inetAddress.hostAddress ?: peerLabel,
                    isEncrypted = true,
                    status = statusTag
                )
            )
        }

        val receiptEnc = CryptoManager.encryptBytes("OK_VERIFIED".toByteArray(Charsets.UTF_8), sessionKey)
        out.writeInt(receiptEnc.size)
        out.write(receiptEnc)
        out.flush()

        onFilesReceived?.invoke()
        onFilesReceivedListener?.invoke()
        _state.value = _state.value.copy(
            activeTransfer = null,
            statusMessage = "Received & verified: ${savedNames.joinToString(", ")}"
        )
    }

    private suspend fun handleIncomingV1(socket: Socket, input: DataInputStream) {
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
                require(chunkLen in 29..(CHUNK_SIZE + 64)) { "Invalid encrypted chunk" }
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
                peerOrProvider = socket.inetAddress.hostAddress ?: "LAN Peer",
                isEncrypted = true,
                status = "Verified Legacy PIN"
            )
        )
        onFilesReceived?.invoke()
        onFilesReceivedListener?.invoke()
        _state.value = _state.value.copy(
            statusMessage = "Received encrypted file: ${destFile.name}"
        )
    }

    private fun buildQrPairingUri(ip: String, port: Int): String {
        val pubB64 = CryptoManager.encodePublicKeyBase64(qrKeyPair.public)
        val fp = CryptoManager.computePublicKeyFingerprint(qrKeyPair.public.encoded)
        return Uri.Builder()
            .scheme("aetherlan")
            .authority("v2")
            .appendQueryParameter("host", ip)
            .appendQueryParameter("port", port.toString())
            .appendQueryParameter("pub", pubB64)
            .appendQueryParameter("tok", qrToken)
            .appendQueryParameter("name", _state.value.deviceName)
            .appendQueryParameter("fp", fp)
            .build()
            .toString()
    }

    private fun buildInteractiveTranscript(
        senderPub: ByteArray,
        serverPub: ByteArray,
        fileCount: Int,
        totalBytes: Long,
        senderName: String,
        serverName: String
    ): ByteArray {
        val bos = ByteArrayOutputStream()
        DataOutputStream(bos).use { d ->
            d.writeByte(MODE_INTERACTIVE)
            d.write(senderPub)
            d.write(serverPub)
            d.writeInt(fileCount)
            d.writeLong(totalBytes)
            d.writeUTF(senderName)
            d.writeUTF(serverName)
        }
        return bos.toByteArray()
    }

    private fun buildQrTranscript(
        qrToken: String,
        senderPub: ByteArray,
        receiverPub: ByteArray,
        fileCount: Int,
        totalBytes: Long
    ): ByteArray {
        val bos = ByteArrayOutputStream()
        DataOutputStream(bos).use { d ->
            d.writeByte(MODE_QR)
            d.writeUTF(qrToken)
            d.write(senderPub)
            d.write(receiverPub)
            d.writeInt(fileCount)
            d.writeLong(totalBytes)
        }
        return bos.toByteArray()
    }

    private fun registerNsdService(port: Int) {
        val info = NsdServiceInfo().apply {
            serviceName = _state.value.deviceName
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

    private fun acquireMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) return
            multicastLock = wifiManager?.createMulticastLock("aetherfiles_lan_mdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
        multicastLock = null
    }

    private fun resolveLocalIp(): String {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
                .sortedByDescending { iface ->
                    val n = iface.name.lowercase()
                    when {
                        n.startsWith("wlan") -> 100
                        n.startsWith("ap") || n.startsWith("swlan") -> 90
                        n.startsWith("eth") -> 80
                        n.startsWith("tun") || n.startsWith("rmnet") || n.startsWith("ccmni") -> -50
                        else -> 10
                    }
                }
            val siteLocal = interfaces.flatMap { it.inetAddresses.toList() }
                .firstOrNull { addr -> !addr.isLoopbackAddress && addr is Inet4Address && addr.isSiteLocalAddress }
            val fallbackV4 = interfaces.flatMap { it.inetAddresses.toList() }
                .firstOrNull { addr -> !addr.isLoopbackAddress && addr is Inet4Address }
            (siteLocal ?: fallbackV4)?.hostAddress ?: "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }

    private fun randomTokenHex(): String {
        val bytes = ByteArray(12).also { random.nextBytes(it) }
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}
