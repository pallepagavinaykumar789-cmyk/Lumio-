package com.lumio.tvremote.wifi

import android.net.Network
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
import java.net.Socket
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLSocket

/**
 * Full Android TV Remote Protocol V2 mutual-TLS client:
 * - Pairing service on port 6467 (Protobuf over TLSv1.2, 6-char hex PIN challenge)
 * - Control service on port 6466 (Protobuf over TLSv1.2, keepalive ping/pong,
 *   key inject, live IME text input, app links, and live TV telemetry).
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
    @Volatile private var controlSocket: SSLSocket? = null
    @Volatile private var controlOut: OutputStream? = null
    private var controlReaderJob: Job? = null
    private val controlSessionSeq = AtomicLong(0L)
    @Volatile private var lastControlFrameMs: Long = 0L

    private val pairingInProgress = AtomicBoolean(false)
    private val controlConnecting = AtomicBoolean(false)

    // Live IME counters maintained strictly from RemoteImeKeyInject / RemoteImeShowRequest
    // (never overwritten by RemoteImeBatchEdit once seen, matching androidtvremote2 #51).
    @Volatile private var lastImeCounter: Long = 0L
    @Volatile private var lastFieldCounter: Long = 0L
    @Volatile private var lastFieldValue: String = ""
    @Volatile private var hasImeCounter: Boolean = false
    @Volatile private var hasAppImeCounter: Boolean = false
    @Volatile private var hasStatusFieldCounter: Boolean = false
    @Volatile private var hasFocusedImeField: Boolean = false
    @Volatile private var imeShowRequestCount: Int = 0
    @Volatile private var lastKeyInjectedCount: Int = 0
    @Volatile private var lastAppPackage: String = ""
    @Volatile private var lastAppLabel: String = ""
    @Volatile private var tvSystemInfo: TvSystemInfo = TvSystemInfo()

    data class PairingStartResult(
        val host: String,
        val serverName: String,
        val serverCertSha256: String,
    )

    data class TvSystemInfo(
        val model: String = "",
        val vendor: String = "",
        val packageName: String = "",
        val appVersion: String = "",
        val rawFeatures: Long = 0L,
        val configured: Boolean = false,
        val isTvOn: Boolean? = null,
        val supportsKey: Boolean = false,
        val supportsIme: Boolean = false,
        val supportsVoice: Boolean = false,
        val supportsPower: Boolean = false,
        val supportsVolume: Boolean = false,
        val supportsAppLink: Boolean = false,
        val supportsPing: Boolean = false,
        val activeAppPackage: String = "",
        val activeAppLabel: String = "",
    ) {
        fun displayName(): String = listOf(vendor, model)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .ifBlank { "Android TV / Google TV" }

        fun featureSummary(): String {
            if (!configured) return "Awaiting TV handshake…"
            val items = mutableListOf<String>()
            if (supportsKey) items.add("KEY")
            if (supportsIme) items.add("IME")
            if (supportsVoice) items.add("VOICE")
            if (supportsVolume) items.add("VOL")
            if (supportsPower) items.add("PWR")
            if (supportsAppLink) items.add("LINKS")
            if (supportsPing) items.add("PING")
            return if (items.isEmpty()) "None advertised (0x0)" else items.joinToString(" • ")
        }
    }

    data class VolumeState(
        val level: Int,
        val max: Int,
        val muted: Boolean,
    )

    data class ImeState(
        val focused: Boolean,
        val label: String = "",
        val value: String = "",
        val imeCounter: Long = 0L,
        val fieldCounter: Long = 0L,
        val showRequestCount: Int = 0,
    )

    data class ControlCallbacks(
        val onConnected: (host: String) -> Unit,
        val onReady: (host: String) -> Unit = {},
        val onDisconnected: (reason: String) -> Unit,
        val onEvent: (message: String) -> Unit,
        val onCurrentApp: (packageName: String) -> Unit = {},
        val onTvSystemInfoChanged: (TvSystemInfo) -> Unit = {},
        val onVolumeChanged: (VolumeState) -> Unit = {},
        val onImeStateChanged: (ImeState) -> Unit = {},
        val onRemoteError: (detail: String) -> Unit = {},
        val onVoiceBegin: (sessionId: Int) -> Unit = {},
        val onVoiceEnd: (sessionId: Int) -> Unit = {},
        val onVoiceSupported: (supported: Boolean) -> Unit = {},
    )

    private fun openBoundTlsSocket(
        sslCtx: javax.net.ssl.SSLContext,
        host: String,
        port: Int,
        readTimeout: Int,
        wifiNetwork: Network?,
    ): SSLSocket {
        val targetAddr = AndroidTvProtocolV2.resolvePreferredIpv4(host)
        val rawSocket = Socket()
        try {
            rawSocket.tcpNoDelay = true
            rawSocket.keepAlive = true
            rawSocket.soTimeout = readTimeout
            wifiNetwork?.bindSocket(rawSocket)
            rawSocket.connect(InetSocketAddress(targetAddr, port), connectTimeoutMs)
            val sslSocket = sslCtx.socketFactory.createSocket(rawSocket, targetAddr.hostAddress, port, true) as SSLSocket
            sslSocket.soTimeout = readTimeout
            sslSocket.enabledProtocols = arrayOf("TLSv1.2")
            sslSocket.startHandshake()
            return sslSocket
        } catch (e: Exception) {
            try {
                rawSocket.close()
            } catch (_: Exception) {
            }
            throw e
        }
    }

    private fun classifyConnectionError(e: Throwable, host: String, port: Int): String = when (e) {
        is SSLHandshakeException ->
            "TLS handshake failed on $host:$port (${e.message ?: "certificate/protocol mismatch"}). Try unpairing and re-pairing."
        is CertificateException ->
            "TV certificate check failed on $host:$port (${e.message ?: "certificate changed"}). The TV may have been reset; try re-pairing."
        else -> AndroidTvProtocolV2.classifySocketError(e, host, port)
    }

    suspend fun startPairing(
        host: String,
        wifiNetwork: Network? = null,
    ): Result<PairingStartResult> = withContext(Dispatchers.IO) {
        if (!pairingInProgress.compareAndSet(false, true)) {
            return@withContext Result.failure(IllegalStateException("Pairing handshake already in progress."))
        }
        try {
            closePairing()
            val cleanHost = host.trim()
            val sslCtx = SelfSignedCertHelper.createMutualTlsContext(identity)
            val socket = openBoundTlsSocket(
                sslCtx = sslCtx,
                host = cleanHost,
                port = AndroidTvProtocolV2.PAIRING_PORT,
                readTimeout = readTimeoutMs,
                wifiNetwork = wifiNetwork,
            )

            val serverCert = socket.session.peerCertificates.firstOrNull() as? X509Certificate
                ?: run {
                    socket.close()
                    return@withContext Result.failure(IllegalStateException("TV did not present an X.509 certificate."))
                }

            val out = socket.outputStream
            val input = socket.inputStream

            out.write(buildPairingRequest(serviceName, clientName))
            out.flush()
            val reqAckFrame = ProtobufLite.readDelimitedFrame(input)
                ?: return@withContext failPairing(socket, "TV closed connection after pairing request.")
            val reqAck = parsePairing(reqAckFrame)
            if (reqAck.status != STATUS_OK || !reqAck.hasRequestAck) {
                return@withContext failPairing(socket, "Pairing request rejected (${statusText(reqAck.status)}).")
            }

            out.write(buildPairingOption())
            out.flush()
            val optFrame = ProtobufLite.readDelimitedFrame(input)
                ?: return@withContext failPairing(socket, "TV closed connection after pairing option.")
            val optMsg = parsePairing(optFrame)
            if (optMsg.status != STATUS_OK || !optMsg.hasOption) {
                return@withContext failPairing(socket, "Pairing option rejected (${statusText(optMsg.status)}).")
            }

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
            Result.failure(Exception(classifyConnectionError(e, host.trim(), AndroidTvProtocolV2.PAIRING_PORT), e))
        } finally {
            pairingInProgress.set(false)
        }
    }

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
            out.write(buildPairingSecret(secretResult.getOrThrow()))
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
            Result.failure(Exception(classifyConnectionError(e, host, AndroidTvProtocolV2.PAIRING_PORT), e))
        }
    }

    suspend fun connectControl(
        host: String,
        pinnedServerSha256Hex: String?,
        callbacks: ControlCallbacks,
        wifiNetwork: Network? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!controlConnecting.compareAndSet(false, true)) {
            return@withContext Result.failure(IllegalStateException("Control connection already in progress."))
        }
        try {
            closeControl()
            val cleanHost = host.trim()
            val sslCtx = SelfSignedCertHelper.createMutualTlsContext(identity, pinnedServerSha256Hex)
            val socket = openBoundTlsSocket(
                sslCtx = sslCtx,
                host = cleanHost,
                port = AndroidTvProtocolV2.REMOTE_CONTROL_PORT,
                readTimeout = CONTROL_READ_TIMEOUT_MS,
                wifiNetwork = wifiNetwork,
            )

            val out = socket.outputStream
            val input = socket.inputStream
            val mySession = controlSessionSeq.incrementAndGet()
            controlSocket = socket
            controlOut = out
            lastControlFrameMs = System.currentTimeMillis()
            hasFocusedImeField = false

            callbacks.onConnected(cleanHost)

            controlReaderJob = scope.launch {
                var readyNotified = false
                var configureSent = false
                fun notifyReadyOnce() {
                    if (!readyNotified && controlSessionSeq.get() == mySession) {
                        readyNotified = true
                        callbacks.onReady(cleanHost)
                    }
                }
                try {
                    while (isActive && !socket.isClosed && controlSessionSeq.get() == mySession) {
                        val frame = ProtobufLite.readDelimitedFrame(input) ?: break
                        lastControlFrameMs = System.currentTimeMillis()
                        val msg = ProtobufLite.decode(frame)
                        when {
                            ProtobufLite.has(msg, RM_CONFIGURE) -> {
                                val cfg = ProtobufLite.getMessage(msg, RM_CONFIGURE) ?: emptyMap()
                                val parsedInfo = parseTvConfigureInfo(cfg)
                                tvSystemInfo = parsedInfo.copy(
                                    isTvOn = tvSystemInfo.isTvOn,
                                    activeAppPackage = lastAppPackage,
                                    activeAppLabel = lastAppLabel,
                                )
                                callbacks.onTvSystemInfoChanged(tvSystemInfo)
                                callbacks.onVoiceSupported(parsedInfo.supportsVoice)
                                sendControlRaw(
                                    buildRemoteConfigure(
                                        model = android.os.Build.MODEL ?: "OnePlus 12",
                                        vendor = android.os.Build.MANUFACTURER ?: "OnePlus",
                                        packageName = "com.lumio.tvremote",
                                        appVersion = "0.14.0",
                                    ),
                                )
                                configureSent = true
                                callbacks.onEvent(
                                    "TV: ${tvSystemInfo.displayName()} [${tvSystemInfo.featureSummary()}]",
                                )
                            }
                            ProtobufLite.has(msg, RM_SET_ACTIVE) -> {
                                sendControlRaw(buildRemoteSetActive())
                                callbacks.onEvent("TV remote session active")
                                notifyReadyOnce()
                            }
                            ProtobufLite.has(msg, RM_START) -> {
                                val startMsg = ProtobufLite.getMessage(msg, RM_START) ?: emptyMap()
                                val started = ProtobufLite.getVarint(startMsg, 1) != 0L
                                tvSystemInfo = tvSystemInfo.copy(isTvOn = started)
                                callbacks.onTvSystemInfoChanged(tvSystemInfo)
                                if (configureSent) notifyReadyOnce()
                            }
                            ProtobufLite.has(msg, RM_VOICE_BEGIN) -> {
                                val vb = ProtobufLite.getMessage(msg, RM_VOICE_BEGIN) ?: emptyMap()
                                val sid = ProtobufLite.getVarint(vb, 1).toInt()
                                callbacks.onEvent("TV opened voice session #$sid")
                                callbacks.onVoiceBegin(sid)
                            }
                            ProtobufLite.has(msg, RM_VOICE_END) -> {
                                val ve = ProtobufLite.getMessage(msg, RM_VOICE_END) ?: emptyMap()
                                val sid = ProtobufLite.getVarint(ve, 1).toInt()
                                callbacks.onEvent("TV closed voice session #$sid")
                                callbacks.onVoiceEnd(sid)
                            }
                            ProtobufLite.has(msg, RM_PING_REQUEST) -> {
                                val ping = ProtobufLite.getMessage(msg, RM_PING_REQUEST) ?: emptyMap()
                                sendControlRaw(buildRemotePingResponse(ProtobufLite.getVarint(ping, 1)))
                                if (configureSent) notifyReadyOnce()
                            }
                            ProtobufLite.has(msg, RM_SET_VOLUME_LEVEL) -> {
                                val vol = ProtobufLite.getMessage(msg, RM_SET_VOLUME_LEVEL) ?: emptyMap()
                                callbacks.onVolumeChanged(
                                    VolumeState(
                                        level = ProtobufLite.getVarint(vol, 7).toInt(),
                                        max = ProtobufLite.getVarint(vol, 6).toInt(),
                                        muted = ProtobufLite.getVarint(vol, 8) != 0L,
                                    ),
                                )
                            }
                            ProtobufLite.has(msg, RM_ERROR) -> {
                                val detail = "TV rejected the last command (RemoteError). App or action may not be installed/supported."
                                callbacks.onRemoteError(detail)
                                callbacks.onEvent(detail)
                            }
                        }
                        // Decode IME fields (20, 21, 22) independently because a single RemoteMessage
                        // envelope can carry more than one IME payload.
                        if (ProtobufLite.has(msg, RM_IME_KEY_INJECT)) {
                            val ime = ProtobufLite.getMessage(msg, RM_IME_KEY_INJECT) ?: emptyMap()
                            val appInfo = ProtobufLite.getMessage(ime, 1)
                            val field = ProtobufLite.getMessage(ime, 2)
                            if (appInfo != null) {
                                // RemoteAppInfo.counter (field 1) is the authoritative ime_counter!
                                if (ProtobufLite.has(appInfo, 1)) {
                                    lastImeCounter = ProtobufLite.getVarint(appInfo, 1)
                                    hasImeCounter = true
                                    hasAppImeCounter = true
                                }
                                val appLabel = ProtobufLite.getString(appInfo, 10)
                                val pkg = ProtobufLite.getString(appInfo, 12)
                                if (pkg.isNotBlank() || appLabel.isNotBlank()) {
                                    val appChanged = pkg.isNotBlank() && lastAppPackage.isNotBlank() && pkg != lastAppPackage
                                    if (pkg.isNotBlank()) {
                                        lastAppPackage = pkg
                                        callbacks.onCurrentApp(pkg)
                                    }
                                    if (appChanged) {
                                        lastKeyInjectedCount = 0
                                    }
                                    if (appLabel.isNotBlank() || appChanged) {
                                        lastAppLabel = appLabel
                                    }
                                    tvSystemInfo = tvSystemInfo.copy(
                                        activeAppPackage = lastAppPackage,
                                        activeAppLabel = lastAppLabel,
                                    )
                                    callbacks.onTvSystemInfoChanged(tvSystemInfo)
                                    // Keep IME focus alive if the TV briefly reports a search/keyboard overlay.
                                    if (appChanged && field == null && !isImeOrSearchOverlay(pkg)) {
                                        hasFocusedImeField = false
                                        lastFieldValue = ""
                                        lastFieldCounter = 0L
                                        callbacks.onImeStateChanged(
                                            ImeState(
                                                focused = false,
                                                imeCounter = lastImeCounter,
                                                fieldCounter = lastFieldCounter,
                                                showRequestCount = imeShowRequestCount,
                                            ),
                                        )
                                    }
                                }
                            }
                            if (field != null) {
                                if (ProtobufLite.has(field, 1)) {
                                    lastFieldCounter = ProtobufLite.getVarint(field, 1)
                                    hasStatusFieldCounter = true
                                } else if (!hasStatusFieldCounter) {
                                    lastFieldCounter = 0L
                                }
                                val fieldValue = ProtobufLite.getString(field, 2)
                                lastFieldValue = fieldValue
                                hasFocusedImeField = true
                                callbacks.onImeStateChanged(
                                    ImeState(
                                        focused = true,
                                        label = ProtobufLite.getString(field, 6),
                                        value = fieldValue,
                                        imeCounter = lastImeCounter,
                                        fieldCounter = lastFieldCounter,
                                        showRequestCount = imeShowRequestCount,
                                    ),
                                )
                            }
                        }
                        if (ProtobufLite.has(msg, RM_IME_BATCH_EDIT)) {
                            val edit = ProtobufLite.getMessage(msg, RM_IME_BATCH_EDIT) ?: emptyMap()
                            // Match tronikos/androidtvremote2 #51: never let remote_ime_batch_edit
                            // overwrite authoritative counters received from app_info / text_field_status.
                            if (!hasAppImeCounter && ProtobufLite.has(edit, 1)) {
                                lastImeCounter = ProtobufLite.getVarint(edit, 1)
                                hasImeCounter = true
                            }
                            if (!hasStatusFieldCounter && ProtobufLite.has(edit, 2)) {
                                lastFieldCounter = ProtobufLite.getVarint(edit, 2)
                            }
                        }
                        if (ProtobufLite.has(msg, RM_IME_SHOW_REQUEST)) {
                            imeShowRequestCount += 1
                            val show = ProtobufLite.getMessage(msg, RM_IME_SHOW_REQUEST) ?: emptyMap()
                            val field = ProtobufLite.getMessage(show, 2)
                            // RemoteImeShowRequest always means the TV wants keyboard input —
                            // even when proto3 omits an empty/default field 2 submessage.
                            hasFocusedImeField = true
                            if (field != null) {
                                if (ProtobufLite.has(field, 1)) {
                                    lastFieldCounter = ProtobufLite.getVarint(field, 1)
                                    hasStatusFieldCounter = true
                                }
                                val fieldValue = ProtobufLite.getString(field, 2)
                                lastFieldValue = fieldValue
                                callbacks.onImeStateChanged(
                                    ImeState(
                                        focused = true,
                                        label = ProtobufLite.getString(field, 6),
                                        value = fieldValue,
                                        imeCounter = lastImeCounter,
                                        fieldCounter = lastFieldCounter,
                                        showRequestCount = imeShowRequestCount,
                                    ),
                                )
                            } else {
                                callbacks.onImeStateChanged(
                                    ImeState(
                                        focused = true,
                                        value = lastFieldValue,
                                        imeCounter = lastImeCounter,
                                        fieldCounter = lastFieldCounter,
                                        showRequestCount = imeShowRequestCount,
                                    ),
                                )
                            }
                        }
                    }
                    if (controlSessionSeq.get() == mySession) {
                        callbacks.onDisconnected("TV closed control connection")
                    }
                } catch (e: Exception) {
                    if (isActive && controlSessionSeq.get() == mySession) {
                        callbacks.onDisconnected(e.message ?: e::class.java.simpleName)
                    }
                } finally {
                    try { socket.close() } catch (_: Exception) {}
                    closeControlIfSession(mySession)
                }
            }

            Result.success(Unit)
        } catch (e: Exception) {
            closeControl()
            Result.failure(Exception(classifyConnectionError(e, host.trim(), AndroidTvProtocolV2.REMOTE_CONTROL_PORT), e))
        } finally {
            controlConnecting.set(false)
        }
    }

    suspend fun sendKey(keyCode: Int, direction: Int = DIRECTION_SHORT): Result<Unit> =
        sendControlFrame(buildRemoteKeyInject(keyCode, direction))

    suspend fun launchAppLink(appLink: String): Result<Unit> =
        sendControlFrame(buildRemoteAppLinkLaunch(appLink))

    suspend fun sendVoiceBegin(sessionId: Int): Result<Unit> =
        sendControlFrame(buildRemoteVoiceBegin(sessionId))

    suspend fun sendVoicePayload(sessionId: Int, samples: ByteArray): Result<Unit> =
        sendControlFrame(buildRemoteVoicePayload(sessionId, samples))

    suspend fun sendVoiceEnd(sessionId: Int): Result<Unit> =
        sendControlFrame(buildRemoteVoiceEnd(sessionId))

    data class TextDeliveryResult(
        val method: String,
        val sentCharacters: Int,
        val unsupportedChars: List<Char> = emptyList(),
    )

    /**
     * Inserts or replaces [text] inside the currently focused TV input field using
     * valid non-negative [start, end) ranges in RemoteImeBatchEdit.
     * Supports full Unicode (including Telugu) when the TV exposes an active IME field.
     */
    suspend fun sendText(text: String, replaceExisting: Boolean = false): Result<TextDeliveryResult> {
        if (!hasFocusedImeField) {
            return Result.failure(
                IllegalStateException("No text field is currently focused on the TV."),
            )
        }
        val currentVal = lastFieldValue
        if (replaceExisting && text == currentVal) {
            return Result.success(
                TextDeliveryResult(
                    method = "TV IME (already synced)",
                    sentCharacters = 0,
                ),
            )
        }
        val currentLen = currentVal.length
        val start = if (replaceExisting) 0 else currentLen
        val end = currentLen.coerceAtLeast(start)
        val result = sendControlFrame(
            buildRemoteImeBatchEdit(
                imeCounter = lastImeCounter,
                fieldCounter = lastFieldCounter,
                text = text,
                start = start,
                end = end,
            ),
        )
        return if (result.isSuccess) {
            lastFieldValue = if (replaceExisting) text else (currentVal + text)
            Result.success(
                TextDeliveryResult(
                    method = if (hasImeCounter) "TV IME (batch edit)" else "TV IME (default counter)",
                    sentCharacters = text.length,
                ),
            )
        } else {
            Result.failure(result.exceptionOrNull()!!)
        }
    }

    /**
     * Clears the focused text field on the TV using RemoteImeBatchEdit [0, len) -> "".
     * When the TV app uses a custom keyboard without exposing Android IME, sends a
     * smart length-matched sequence of Backspace keys so longer searches actually clear.
     */
    suspend fun clearFocusedText(knownTextLengthHint: Int = 0): Result<String> {
        if (hasFocusedImeField) {
            val len = maxOf(lastFieldValue.length, knownTextLengthHint)
            val res = sendControlFrame(
                buildRemoteImeBatchEdit(
                    imeCounter = lastImeCounter,
                    fieldCounter = lastFieldCounter,
                    text = "",
                    start = 0,
                    end = len,
                ),
            )
            return if (res.isSuccess) {
                lastFieldValue = ""
                lastKeyInjectedCount = 0
                Result.success("Cleared TV search box")
            } else {
                Result.failure(res.exceptionOrNull()!!)
            }
        }
        val deleteCount = computeClearBackspaceCount(lastKeyInjectedCount, knownTextLengthHint)
        return try {
            withContext(Dispatchers.IO) {
                repeat(deleteCount) {
                    sendControlRaw(buildRemoteKeyInject(TvKeyCode.DEL.keyCode, DIRECTION_SHORT))
                    kotlinx.coroutines.delay(25L)
                }
            }
            lastKeyInjectedCount = 0
            Result.success("Cleared TV box ($deleteCount backspaces)")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Safe character-by-character ASCII fallback using RemoteKeyInject with 45ms pacing
     * so characters arrive in order without dropping. Honestly reports unsupported Unicode chars.
     */
    suspend fun sendTextViaKeyFallback(text: String): Result<TextDeliveryResult> = withContext(Dispatchers.IO) {
        val plan = KeyCodeMapper.plan(text)
        if (plan.keyCodes.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException(
                    "None of the characters can be sent via key fallback (Unicode like Telugu requires an active TV IME text box).",
                ),
            )
        }
        try {
            for (code in plan.keyCodes) {
                sendControlRaw(buildRemoteKeyInject(code, DIRECTION_SHORT))
                kotlinx.coroutines.delay(45L)
            }
            lastKeyInjectedCount = maxOf(lastKeyInjectedCount, plan.keyCodes.size)
            Result.success(
                TextDeliveryResult(
                    method = "Key Injection fallback",
                    sentCharacters = plan.keyCodes.size,
                    unsupportedChars = plan.unsupportedChars,
                ),
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun isImeFieldFocused(): Boolean = hasFocusedImeField
    fun hasImeCounter(): Boolean = hasImeCounter

    fun isControlConnected(): Boolean =
        controlSocket?.let { it.isConnected && !it.isClosed && !it.isInputShutdown && !it.isOutputShutdown } == true

    /**
     * Checks real socket liveness and frame freshness (Android TV V2 sends ping requests ~every 5s).
     * Returns false after phone sleep/lock if the socket went silent or half-open.
     */
    fun isControlHealthy(maxIdleMs: Long = CONTROL_IDLE_HEALTH_MS): Boolean {
        if (!isControlConnected()) return false
        val last = lastControlFrameMs
        if (last <= 0L) return false
        return (System.currentTimeMillis() - last) <= maxIdleMs
    }

    fun closePairing() {
        try { pairingSocket?.close() } catch (_: Exception) {}
        pairingSocket = null
        pairingOut = null
        pairingIn = null
        pairingServerCert = null
        pairingHost = null
    }

    @Synchronized
    fun closeControl() {
        controlSessionSeq.incrementAndGet()
        controlReaderJob?.cancel()
        controlReaderJob = null
        try { controlSocket?.close() } catch (_: Exception) {}
        resetControlState()
    }

    @Synchronized
    private fun closeControlIfSession(session: Long) {
        if (controlSessionSeq.get() != session) return
        controlReaderJob = null
        try { controlSocket?.close() } catch (_: Exception) {}
        resetControlState()
    }

    private fun resetControlState() {
        controlSocket = null
        controlOut = null
        lastControlFrameMs = 0L
        hasFocusedImeField = false
        hasImeCounter = false
        hasAppImeCounter = false
        hasStatusFieldCounter = false
        lastImeCounter = 0L
        lastFieldCounter = 0L
        imeShowRequestCount = 0
        lastKeyInjectedCount = 0
        lastFieldValue = ""
        lastAppPackage = ""
        lastAppLabel = ""
        tvSystemInfo = TvSystemInfo()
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
        try { socket.close() } catch (_: Exception) {}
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

        const val DIRECTION_START_LONG = 1
        const val DIRECTION_END_LONG = 2
        const val DIRECTION_SHORT = 3
        private const val CONTROL_READ_TIMEOUT_MS = 30_000
        private const val CONTROL_IDLE_HEALTH_MS = 12_000L

        private const val PM_PROTOCOL_VERSION = 1
        private const val PM_STATUS = 2
        private const val PM_PAIRING_REQUEST = 10
        private const val PM_PAIRING_REQUEST_ACK = 11
        private const val PM_PAIRING_OPTION = 20
        private const val PM_PAIRING_CONFIGURATION = 30
        private const val PM_PAIRING_CONFIGURATION_ACK = 31
        private const val PM_PAIRING_SECRET = 40
        private const val PM_PAIRING_SECRET_ACK = 41

        internal const val FEATURE_PING = 1L shl 0
        internal const val FEATURE_KEY = 1L shl 1
        internal const val FEATURE_IME = 1L shl 2
        internal const val FEATURE_VOICE = 1L shl 3
        internal const val FEATURE_POWER = 1L shl 5
        internal const val FEATURE_VOLUME = 1L shl 6
        internal const val FEATURE_APP_LINK = 1L shl 9

        // 622 = KEY | IME | VOICE | POWER | VOLUME | APP_LINK
        private const val CONFIGURE_CODE = (
            FEATURE_KEY or FEATURE_IME or FEATURE_VOICE or FEATURE_POWER or FEATURE_VOLUME or FEATURE_APP_LINK
        ).toInt()

        private const val RM_CONFIGURE = 1
        private const val RM_SET_ACTIVE = 2
        private const val RM_ERROR = 3
        private const val RM_PING_REQUEST = 8
        private const val RM_PING_RESPONSE = 9
        private const val RM_KEY_INJECT = 10
        private const val RM_IME_KEY_INJECT = 20
        private const val RM_IME_BATCH_EDIT = 21
        private const val RM_IME_SHOW_REQUEST = 22
        private const val RM_VOICE_BEGIN = 30
        private const val RM_VOICE_PAYLOAD = 31
        private const val RM_VOICE_END = 32
        private const val RM_START = 40
        private const val RM_SET_VOLUME_LEVEL = 50
        private const val RM_APP_LINK_LAUNCH_REQUEST = 90

        internal fun isImeOrSearchOverlay(packageName: String): Boolean {
            val lower = packageName.lowercase()
            return lower.contains("katniss") ||
                lower.contains("inputmethod") ||
                lower.contains("gboard") ||
                lower.contains("keyboard") ||
                lower.contains("tv.remote") ||
                lower.endsWith(".ime")
        }

        internal fun computeClearBackspaceCount(lastKeyCount: Int, knownTextLengthHint: Int): Int =
            maxOf(lastKeyCount, knownTextLengthHint, 12).coerceIn(12, 40)

        internal fun parseTvConfigureInfo(cfg: Map<Int, List<ProtobufLite.FieldValue>>): TvSystemInfo {
            val features = ProtobufLite.getVarint(cfg, 1)
            val dev = ProtobufLite.getMessage(cfg, 2) ?: emptyMap()
            return TvSystemInfo(
                model = ProtobufLite.getString(dev, 1),
                vendor = ProtobufLite.getString(dev, 2),
                packageName = ProtobufLite.getString(dev, 5),
                appVersion = ProtobufLite.getString(dev, 6).ifBlank { ProtobufLite.getString(dev, 4) },
                rawFeatures = features,
                configured = true,
                supportsPing = (features and FEATURE_PING) != 0L,
                supportsKey = (features and FEATURE_KEY) != 0L,
                supportsIme = (features and FEATURE_IME) != 0L,
                supportsVoice = (features and FEATURE_VOICE) != 0L,
                supportsPower = (features and FEATURE_POWER) != 0L,
                supportsVolume = (features and FEATURE_VOLUME) != 0L,
                supportsAppLink = (features and FEATURE_APP_LINK) != 0L,
            )
        }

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
            ProtobufLite.Writer().varint(1, ENCODING_HEXADECIMAL).varint(2, CODE_LENGTH)

        internal fun buildPairingRequest(serviceName: String, clientName: String): ByteArray =
            pairingEnvelope(PM_PAIRING_REQUEST, ProtobufLite.Writer().string(1, serviceName).string(2, clientName))

        internal fun buildPairingOption(): ByteArray =
            pairingEnvelope(PM_PAIRING_OPTION, ProtobufLite.Writer().message(1, encodingMessage()).varint(3, ROLE_TYPE_INPUT))

        internal fun buildPairingConfiguration(): ByteArray =
            pairingEnvelope(PM_PAIRING_CONFIGURATION, ProtobufLite.Writer().message(1, encodingMessage()).varint(2, ROLE_TYPE_INPUT))

        internal fun buildPairingSecret(secret: ByteArray): ByteArray =
            pairingEnvelope(PM_PAIRING_SECRET, ProtobufLite.Writer().bytes(1, secret))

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
            ProtobufLite.Writer().message(RM_SET_ACTIVE, ProtobufLite.Writer().varint(1, active)).toDelimitedByteArray()

        internal fun buildRemotePingResponse(val1: Long): ByteArray =
            ProtobufLite.Writer().message(RM_PING_RESPONSE, ProtobufLite.Writer().varint(1, val1)).toDelimitedByteArray()

        internal fun buildRemoteKeyInject(keyCode: Int, direction: Int = DIRECTION_SHORT): ByteArray =
            ProtobufLite.Writer().message(RM_KEY_INJECT, ProtobufLite.Writer().varint(1, keyCode).varint(2, direction)).toDelimitedByteArray()

        internal fun buildRemoteAppLinkLaunch(appLink: String): ByteArray =
            ProtobufLite.Writer().message(RM_APP_LINK_LAUNCH_REQUEST, ProtobufLite.Writer().string(1, appLink)).toDelimitedByteArray()

        internal fun buildRemoteVoiceBegin(sessionId: Int): ByteArray =
            ProtobufLite.Writer().message(RM_VOICE_BEGIN, ProtobufLite.Writer().varint(1, sessionId.toLong())).toDelimitedByteArray()

        internal fun buildRemoteVoicePayload(sessionId: Int, samples: ByteArray): ByteArray =
            ProtobufLite.Writer().message(
                RM_VOICE_PAYLOAD,
                ProtobufLite.Writer().varint(1, sessionId.toLong()).bytes(2, samples),
            ).toDelimitedByteArray()

        internal fun buildRemoteVoiceEnd(sessionId: Int): ByteArray =
            ProtobufLite.Writer().message(RM_VOICE_END, ProtobufLite.Writer().varint(1, sessionId.toLong())).toDelimitedByteArray()

        internal fun buildRemoteImeBatchEdit(
            imeCounter: Long,
            fieldCounter: Long,
            text: String,
            start: Int = -1,
            end: Int = -1,
        ): ByteArray {
            val imeObject = ProtobufLite.Writer()
                .varint(1, start.toLong())
                .varint(2, end.toLong())
                .string(3, text)
            val edit = ProtobufLite.Writer()
                .varint(1, 1L) // insert = 1
                .message(2, imeObject)
            val body = ProtobufLite.Writer()
                .varint(1, imeCounter)
                .varint(2, fieldCounter)
                .message(3, edit)
            return ProtobufLite.Writer().message(RM_IME_BATCH_EDIT, body).toDelimitedByteArray()
        }
    }
}
