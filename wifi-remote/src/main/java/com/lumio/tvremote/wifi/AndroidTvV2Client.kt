package com.lumio.tvremote.wifi

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.security.cert.X509Certificate
import javax.net.ssl.SSLSocket

/**
 * Full Android TV Remote Protocol V2 mutual-TLS client:
 * - Pairing service on port 6467 (Protobuf over TLSv1.2, 6-char hex PIN challenge)
 * - Control service on port 6466 (Protobuf over TLSv1.2, keepalive ping/pong, key inject, app links)
 */
class AndroidTvV2Client(
    private val identity: SelfSignedCertHelper.ClientIdentity,
    private val clientName: String = "Lumio TV Remote",
    private val serviceName: String = "atvremote",
    private val connectTimeoutMs: Int = 5_000,
    private val readTimeoutMs: Int = 15_000,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Active pairing session (port 6467)
    private var pairingSocket: SSLSocket? = null
    private var pairingOut: OutputStream? = null
    private var pairingIn: InputStream? = null
    private var pairingServerCert: X509Certificate? = null
    private var pairingHost: String? = null

    // Active control session (port 6466)
    private var controlSocket: SSLSocket? = null
    private var controlOut: OutputStream? = null
    private var controlReaderJob: Job? = null

    data class PairingStartResult(
        val host: String,
        val serverName: String,
        val serverCertSha256: String,
    )

    data class ControlCallbacks(
        val onConnected: (host: String) -> Unit,
        val onDisconnected: (reason: String) -> Unit,
        val onEvent: (message: String) -> Unit,
    )

    /**
     * Step 1: Connect to TCP 6467 via mutual TLS, send pairing_request → options → configuration,
     * and wait for configuration_ack so the TV displays the 6-character hex PIN.
     */
    suspend fun startPairing(host: String): Result<PairingStartResult> = withContext(Dispatchers.IO) {
        closePairing()
        val cleanHost = host.trim()
        try {
            val sslCtx = SelfSignedCertHelper.createMutualTlsContext(identity)
            val socket = (sslCtx.socketFactory.createSocket() as SSLSocket).apply {
                soTimeout = readTimeoutMs
                enabledProtocols = arrayOf("TLSv1.2")
            }
            socket.connect(InetSocketAddress(cleanHost, AndroidTvProtocolV2.PAIRING_PORT), connectTimeoutMs)
            socket.startHandshake()

            val serverCert = socket.session.peerCertificates.firstOrNull() as? X509Certificate
                ?: run {
                    socket.close()
                    return@withContext Result.failure(IllegalStateException("TV did not present an X.509 certificate."))
                }

            val out = socket.outputStream
            val input = socket.inputStream

            // 1) Pairing Request
            out.write(buildPairingRequest(serviceName, clientName))
            out.flush()
            val reqAckFrame = ProtobufLite.readDelimitedFrame(input)
                ?: return@withContext failPairing(socket, "TV closed connection after pairing request.")
            val reqAck = parsePairing(reqAckFrame)
            if (reqAck.status != STATUS_OK || !reqAck.hasRequestAck) {
                return@withContext failPairing(socket, "Pairing request rejected (${statusText(reqAck.status)}).")
            }

            // 2) Pairing Option
            out.write(buildPairingOption())
            out.flush()
            val optFrame = ProtobufLite.readDelimitedFrame(input)
                ?: return@withContext failPairing(socket, "TV closed connection after pairing option.")
            val optMsg = parsePairing(optFrame)
            if (optMsg.status != STATUS_OK || !optMsg.hasOption) {
                return@withContext failPairing(socket, "Pairing option rejected (${statusText(optMsg.status)}).")
            }

            // 3) Pairing Configuration -> TV pops up 6-char hex PIN on screen!
            out.write(buildPairingConfiguration())
            out.flush()
            val cfgAckFrame = ProtobufLite.readDelimitedFrame(input)
                ?: return@withContext failPairing(socket, "TV closed connection after pairing configuration.")
            val cfgAck = parsePairing(cfgAckFrame)
            if (cfgAck.status != STATUS_OK || !cfgAck.hasConfigurationAck) {
                return@withContext failPairing(socket, "Pairing configuration rejected (${statusText(cfgAck.status)}).")
            }

            pairingSocket = socket
            pairingOut = out
            pairingIn = input
            pairingServerCert = serverCert
            pairingHost = cleanHost

            Result.success(
                PairingStartResult(
                    host = cleanHost,
                    serverName = reqAck.serverName.ifBlank { cleanHost },
                    serverCertSha256 = SelfSignedCertHelper.sha256Hex(serverCert.encoded),
                ),
            )
        } catch (e: Exception) {
            closePairing()
            Result.failure(Exception("TLS pairing failed on $cleanHost:6467 — ${e.message ?: e::class.java.simpleName}", e))
        }
    }

    /**
     * Step 2: Verify the 6-character hex PIN entered by the user, compute SHA-256 secret,
     * send pairing_secret, and require pairing_secret_ack (status 200).
     */
    suspend fun submitPairingPin(pin: String): Result<String> = withContext(Dispatchers.IO) {
        val socket = pairingSocket
        val out = pairingOut
        val input = pairingIn
        val serverCert = pairingServerCert
        val host = pairingHost

        if (socket == null || out == null || input == null || serverCert == null || host == null || socket.isClosed) {
            return@withContext Result.failure(
                IllegalStateException("No active pairing session. Tap 'Start Pairing' to display a PIN on the TV first."),
            )
        }

        val secretResult = SelfSignedCertHelper.computePairingSecret(
            clientCert = identity.certificate,
            serverCert = serverCert,
            hexPin = pin,
        )
        if (secretResult.isFailure) {
            return@withContext Result.failure(secretResult.exceptionOrNull()!!)
        }

        try {
            val secretBytes = secretResult.getOrThrow()
            out.write(buildPairingSecret(secretBytes))
            out.flush()

            val ackFrame = ProtobufLite.readDelimitedFrame(input)
                ?: return@withContext Result.failure(IllegalStateException("TV closed connection before confirming PIN."))
            val ack = parsePairing(ackFrame)
            if (ack.status != STATUS_OK || !ack.hasSecretAck) {
                return@withContext Result.failure(IllegalStateException("TV rejected PIN (${statusText(ack.status)})."))
            }

            val fingerprint = SelfSignedCertHelper.sha256Hex(serverCert.encoded)
            closePairing()
            Result.success(fingerprint)
        } catch (e: Exception) {
            closePairing()
            Result.failure(Exception("PIN verification failed — ${e.message ?: e::class.java.simpleName}", e))
        }
    }

    /**
     * Step 3: Establish persistent mutual-TLS control channel on port 6466 with pinned TV cert.
     */
    suspend fun connectControl(
        host: String,
        pinnedServerSha256Hex: String?,
        callbacks: ControlCallbacks,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        closeControl()
        val cleanHost = host.trim()
        try {
            val sslCtx = SelfSignedCertHelper.createMutualTlsContext(identity, pinnedServerSha256Hex)
            val socket = (sslCtx.socketFactory.createSocket() as SSLSocket).apply {
                soTimeout = 0 // persistent reader thread
                enabledProtocols = arrayOf("TLSv1.2")
            }
            socket.connect(InetSocketAddress(cleanHost, AndroidTvProtocolV2.REMOTE_CONTROL_PORT), connectTimeoutMs)
            socket.startHandshake()

            val out = socket.outputStream
            val input = socket.inputStream
            controlSocket = socket
            controlOut = out

            // Send initial configure proactively (some Google TVs expect TV->phone first; reader also responds)
            callbacks.onConnected(cleanHost)

            controlReaderJob = scope.launch {
                try {
                    while (isActive && !socket.isClosed) {
                        val frame = ProtobufLite.readDelimitedFrame(input) ?: break
                        val msg = ProtobufLite.decode(frame)
                        when {
                            ProtobufLite.has(msg, RM_CONFIGURE) -> {
                                sendControlRaw(
                                    buildRemoteConfigure(
                                        model = android.os.Build.MODEL ?: "OnePlus 12",
                                        vendor = android.os.Build.MANUFACTURER ?: "OnePlus",
                                        packageName = "com.lumio.tvremote",
                                        appVersion = "0.2.0",
                                    ),
                                )
                                callbacks.onEvent("TV configure handshake acknowledged")
                            }
                            ProtobufLite.has(msg, RM_SET_ACTIVE) -> {
                                sendControlRaw(buildRemoteSetActive())
                                callbacks.onEvent("TV remote session active")
                            }
                            ProtobufLite.has(msg, RM_PING_REQUEST) -> {
                                val ping = ProtobufLite.getMessage(msg, RM_PING_REQUEST) ?: emptyMap()
                                val val1 = ProtobufLite.getVarint(ping, 1)
                                sendControlRaw(buildRemotePingResponse(val1))
                            }
                            ProtobufLite.has(msg, RM_ERROR) -> {
                                callbacks.onEvent("TV reported remote protocol error frame")
                            }
                        }
                    }
                    callbacks.onDisconnected("TV closed control connection")
                } catch (e: Exception) {
                    if (isActive) {
                        callbacks.onDisconnected(e.message ?: e::class.java.simpleName)
                    }
                } finally {
                    closeControl()
                }
            }

            Result.success(Unit)
        } catch (e: Exception) {
            closeControl()
            Result.failure(
                Exception("Control connection failed on $cleanHost:6466 — ${e.message ?: e::class.java.simpleName}", e),
            )
        }
    }

    suspend fun sendKey(keyCode: Int, direction: Int = DIRECTION_SHORT): Result<Unit> =
        sendControlFrame(buildRemoteKeyInject(keyCode, direction))

    suspend fun launchAppLink(appLink: String): Result<Unit> =
        sendControlFrame(buildRemoteAppLinkLaunch(appLink))

    fun isControlConnected(): Boolean = controlSocket?.let { it.isConnected && !it.isClosed } == true

    fun closePairing() {
        try {
            pairingSocket?.close()
        } catch (_: Exception) {
        }
        pairingSocket = null
        pairingOut = null
        pairingIn = null
        pairingServerCert = null
        pairingHost = null
    }

    fun closeControl() {
        controlReaderJob?.cancel()
        controlReaderJob = null
        try {
            controlSocket?.close()
        } catch (_: Exception) {
        }
        controlSocket = null
        controlOut = null
    }

    fun closeAll() {
        closePairing()
        closeControl()
    }

    private suspend fun sendControlFrame(bytes: ByteArray): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            sendControlRaw(bytes)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @Synchronized
    private fun sendControlRaw(bytes: ByteArray) {
        val out = controlOut ?: throw IllegalStateException("Not connected to TV control port 6466.")
        out.write(bytes)
        out.flush()
    }

    private fun failPairing(socket: SSLSocket, msg: String): Result<PairingStartResult> {
        try {
            socket.close()
        } catch (_: Exception) {
        }
        return Result.failure(IllegalStateException(msg))
    }

    private data class ParsedPairing(
        val status: Int,
        val hasRequestAck: Boolean,
        val hasOption: Boolean,
        val hasConfigurationAck: Boolean,
        val hasSecretAck: Boolean,
        val serverName: String,
    )

    companion object {
        private const val PROTOCOL_VERSION = 2
        private const val STATUS_OK = 200
        private const val STATUS_BAD_CONFIGURATION = 401
        private const val STATUS_BAD_SECRET = 402
        private const val ROLE_TYPE_INPUT = 1
        private const val ENCODING_HEXADECIMAL = 3
        private const val CODE_LENGTH = 6
        private const val CONFIGURE_CODE = 622

        const val DIRECTION_START_LONG = 1
        const val DIRECTION_END_LONG = 2
        const val DIRECTION_SHORT = 3

        private const val PM_PROTOCOL_VERSION = 1
        private const val PM_STATUS = 2
        private const val PM_PAIRING_REQUEST = 10
        private const val PM_PAIRING_REQUEST_ACK = 11
        private const val PM_PAIRING_OPTION = 20
        private const val PM_PAIRING_CONFIGURATION = 30
        private const val PM_PAIRING_CONFIGURATION_ACK = 31
        private const val PM_PAIRING_SECRET = 40
        private const val PM_PAIRING_SECRET_ACK = 41

        private const val RM_CONFIGURE = 1
        private const val RM_SET_ACTIVE = 2
        private const val RM_ERROR = 3
        private const val RM_PING_REQUEST = 8
        private const val RM_PING_RESPONSE = 9
        private const val RM_KEY_INJECT = 10
        private const val RM_APP_LINK_LAUNCH_REQUEST = 90

        private fun statusText(status: Int): String = when (status) {
            STATUS_OK -> "OK"
            STATUS_BAD_CONFIGURATION -> "bad configuration (401)"
            STATUS_BAD_SECRET -> "wrong pairing code (402)"
            else -> "status $status"
        }

        private fun pairingEnvelope(field: Int, body: ProtobufLite.Writer): ByteArray =
            ProtobufLite.Writer()
                .varint(PM_PROTOCOL_VERSION, PROTOCOL_VERSION)
                .varint(PM_STATUS, STATUS_OK)
                .message(field, body)
                .toDelimitedByteArray()

        private fun encodingMessage(): ProtobufLite.Writer =
            ProtobufLite.Writer()
                .varint(1, ENCODING_HEXADECIMAL)
                .varint(2, CODE_LENGTH)

        internal fun buildPairingRequest(serviceName: String, clientName: String): ByteArray =
            pairingEnvelope(
                PM_PAIRING_REQUEST,
                ProtobufLite.Writer().string(1, serviceName).string(2, clientName),
            )

        internal fun buildPairingOption(): ByteArray =
            pairingEnvelope(
                PM_PAIRING_OPTION,
                ProtobufLite.Writer().message(1, encodingMessage()).varint(3, ROLE_TYPE_INPUT),
            )

        internal fun buildPairingConfiguration(): ByteArray =
            pairingEnvelope(
                PM_PAIRING_CONFIGURATION,
                ProtobufLite.Writer().message(1, encodingMessage()).varint(2, ROLE_TYPE_INPUT),
            )

        internal fun buildPairingSecret(secret: ByteArray): ByteArray =
            pairingEnvelope(
                PM_PAIRING_SECRET,
                ProtobufLite.Writer().bytes(1, secret),
            )

        private fun parsePairing(raw: ByteArray): ParsedPairing {
            val msg = ProtobufLite.decode(raw)
            val reqAck = ProtobufLite.getMessage(msg, PM_PAIRING_REQUEST_ACK) ?: emptyMap()
            return ParsedPairing(
                status = ProtobufLite.getVarint(msg, PM_STATUS).toInt(),
                hasRequestAck = ProtobufLite.has(msg, PM_PAIRING_REQUEST_ACK),
                hasOption = ProtobufLite.has(msg, PM_PAIRING_OPTION),
                hasConfigurationAck = ProtobufLite.has(msg, PM_PAIRING_CONFIGURATION_ACK),
                hasSecretAck = ProtobufLite.has(msg, PM_PAIRING_SECRET_ACK),
                serverName = ProtobufLite.getString(reqAck, 1),
            )
        }

        internal fun buildRemoteConfigure(
            model: String,
            vendor: String,
            packageName: String,
            appVersion: String,
        ): ByteArray {
            val info = ProtobufLite.Writer()
                .string(1, model)
                .string(2, vendor)
                .varint(3, 1)
                .string(4, "1")
                .string(5, packageName)
                .string(6, appVersion)
            val body = ProtobufLite.Writer().varint(1, CONFIGURE_CODE).message(2, info)
            return ProtobufLite.Writer().message(RM_CONFIGURE, body).toDelimitedByteArray()
        }

        internal fun buildRemoteSetActive(active: Int = CONFIGURE_CODE): ByteArray =
            ProtobufLite.Writer()
                .message(RM_SET_ACTIVE, ProtobufLite.Writer().varint(1, active))
                .toDelimitedByteArray()

        internal fun buildRemotePingResponse(val1: Long): ByteArray =
            ProtobufLite.Writer()
                .message(RM_PING_RESPONSE, ProtobufLite.Writer().varint(1, val1))
                .toDelimitedByteArray()

        internal fun buildRemoteKeyInject(keyCode: Int, direction: Int = DIRECTION_SHORT): ByteArray =
            ProtobufLite.Writer()
                .message(RM_KEY_INJECT, ProtobufLite.Writer().varint(1, keyCode).varint(2, direction))
                .toDelimitedByteArray()

        internal fun buildRemoteAppLinkLaunch(appLink: String): ByteArray =
            ProtobufLite.Writer()
                .message(RM_APP_LINK_LAUNCH_REQUEST, ProtobufLite.Writer().string(1, appLink))
                .toDelimitedByteArray()
    }
}
