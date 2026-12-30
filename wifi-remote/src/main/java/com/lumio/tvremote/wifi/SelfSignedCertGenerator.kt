package com.lumio.tvremote.wifi

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import java.nio.charset.StandardCharsets

/**
 * Generates and persists an RSA-2048 self-signed X.509 v3 client certificate
 * using pure JDK/Android APIs (zero BouncyCastle dependency).
 *
 * Also computes the Android TV Remote Protocol V2 SHA-256 pairing secret.
 */
object SelfSignedCertHelper {

    private const val KEY_FILE = "lumio_atv_client.pk8"
    private const val ENC_KEY_FILE = "lumio_atv_client.pk8.enc"
    private const val CERT_FILE = "lumio_atv_client.der"

    data class ClientIdentity(
        val privateKey: PrivateKey,
        val certificate: X509Certificate,
    )

    fun loadOrCreateIdentity(context: Context): ClientIdentity {
        val dir = context.applicationContext.filesDir
        val encKeyFile = File(dir, ENC_KEY_FILE)
        val legacyKeyFile = File(dir, KEY_FILE)
        val certFile = File(dir, CERT_FILE)

        // 1. Load existing encrypted identity (preferred)
        if (encKeyFile.exists() && certFile.exists()) {
            try {
                val plainKeyBytes = CredentialVault.decrypt(encKeyFile.readBytes())
                if (plainKeyBytes != null) {
                    val kf = KeyFactory.getInstance("RSA")
                    val priv = kf.generatePrivate(PKCS8EncodedKeySpec(plainKeyBytes))
                    val cf = CertificateFactory.getInstance("X.509")
                    val cert = cf.generateCertificate(ByteArrayInputStream(certFile.readBytes())) as X509Certificate
                    return ClientIdentity(priv, cert)
                }
            } catch (_: Exception) {
                // Fall through to legacy migration before ever regenerating
            }
        }

        // 2. Seamless one-time migration from legacy plaintext key (preserves existing TV pairing!)
        if (legacyKeyFile.exists() && certFile.exists()) {
            try {
                val plainKeyBytes = legacyKeyFile.readBytes()
                val kf = KeyFactory.getInstance("RSA")
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(plainKeyBytes))
                val cf = CertificateFactory.getInstance("X.509")
                val cert = cf.generateCertificate(ByteArrayInputStream(certFile.readBytes())) as X509Certificate

                val encrypted = CredentialVault.encrypt(plainKeyBytes)
                if (encrypted != null) {
                    encKeyFile.writeBytes(encrypted)
                    legacyKeyFile.delete()
                }
                return ClientIdentity(priv, cert)
            } catch (_: Exception) {
                // Regenerate only if both encrypted and legacy files are unreadable/corrupt
            }
        }

        // 3. First-time identity generation
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val pair = kpg.generateKeyPair()
        val certDer = buildSelfSignedCertificateDer(pair, commonName = "atvremote")
        val cf = CertificateFactory.getInstance("X.509")
        val cert = cf.generateCertificate(ByteArrayInputStream(certDer)) as X509Certificate

        val encrypted = CredentialVault.encrypt(pair.private.encoded)
        if (encrypted != null) {
            encKeyFile.writeBytes(encrypted)
            if (legacyKeyFile.exists()) legacyKeyFile.delete()
        } else {
            legacyKeyFile.writeBytes(pair.private.encoded)
        }
        certFile.writeBytes(certDer)
        return ClientIdentity(pair.private, cert)
    }

    /**
     * Builds an SSLContext presenting [identity] for mutual TLS.
     * Note: TVs use self-signed certificates verified by the pairing code secret exchange.
     */
    fun createMutualTlsContext(
        identity: ClientIdentity,
        pinnedServerSha256Hex: String? = null,
    ): SSLContext {
        val ks = KeyStore.getInstance(KeyStore.getDefaultType())
        ks.load(null, null)
        val password = charArrayOf()
        ks.setKeyEntry("client", identity.privateKey, password, arrayOf(identity.certificate))

        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(ks, password)

        val trustAllOrPin = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                override fun checkClientTrusted(chain: Array<X509Certificate>?, authType: String?) = Unit
                override fun checkServerTrusted(chain: Array<X509Certificate>?, authType: String?) {
                    if (!pinnedServerSha256Hex.isNullOrBlank()) {
                        val cert = chain?.firstOrNull()
                            ?: throw java.security.cert.CertificateException("TV presented no certificate")
                        val actual = sha256Hex(cert.encoded)
                        if (!actual.equals(pinnedServerSha256Hex, ignoreCase = true)) {
                            throw java.security.cert.CertificateException(
                                "TV certificate changed. Please re-pair with Lumio Vision 9.",
                            )
                        }
                    }
                }
            },
        )

        val ctx = SSLContext.getInstance("TLSv1.2")
        ctx.init(kmf.keyManagers, trustAllOrPin, SecureRandom())
        return ctx
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Computes Android TV Remote Protocol V2 pairing secret:
     *   SHA-256(clientModulus || clientExponent || serverModulus || serverExponent || pinBytes[1..2])
     *
     * Validates that secret[0] == pinBytes[0] locally before sending to the TV.
     */
    fun computePairingSecret(
        clientCert: X509Certificate,
        serverCert: X509Certificate,
        hexPin: String,
    ): Result<ByteArray> {
        val clean = hexPin.trim().uppercase(Locale.US)
        if (!clean.matches(Regex("^[0-9A-F]{6}$"))) {
            return Result.failure(IllegalArgumentException("Pairing code must be exactly 6 hex characters (0-9, A-F)."))
        }
        val clientRsa = clientCert.publicKey as? RSAPublicKey
            ?: return Result.failure(IllegalStateException("Client certificate is not RSA."))
        val serverRsa = serverCert.publicKey as? RSAPublicKey
            ?: return Result.failure(IllegalStateException("TV certificate is not RSA."))

        val pinBytes = ByteArray(3) { idx ->
            clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }

        val md = MessageDigest.getInstance("SHA-256")
        md.update(unsignedBigEndian(clientRsa.modulus))
        md.update(unsignedBigEndian(clientRsa.publicExponent))
        md.update(unsignedBigEndian(serverRsa.modulus))
        md.update(unsignedBigEndian(serverRsa.publicExponent))
        md.update(pinBytes, 1, 2)
        val secret = md.digest()

        if (secret[0] != pinBytes[0]) {
            return Result.failure(
                IllegalArgumentException(
                    "Pairing code mismatch (check digits on TV screen and try again).",
                ),
            )
        }
        return Result.success(secret)
    }

    private fun unsignedBigEndian(value: BigInteger): ByteArray {
        val raw = value.toByteArray()
        return if (raw.size > 1 && raw[0].toInt() == 0) raw.copyOfRange(1, raw.size) else raw
    }

    /**
     * Minimal DER encoder producing a valid X.509 v3 self-signed SHA256withRSA certificate.
     */
    private fun buildSelfSignedCertificateDer(pair: KeyPair, commonName: String): ByteArray {
        val sha256WithRsaAlgId = derSeq(
            derOid(byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)),
            byteArrayOf(0x05, 0x00), // NULL
        )
        val cnAttr = derSet(
            derSeq(
                derOid(byteArrayOf(0x55, 0x04, 0x03)), // commonName
                derUtf8String(commonName),
            ),
        )
        val name = derSeq(cnAttr)

        val now = System.currentTimeMillis()
        val notBefore = Date(now - 24L * 60 * 60 * 1000)
        val notAfter = Date(now + 10L * 365 * 24 * 60 * 60 * 1000)
        val serial = BigInteger(63, SecureRandom()).add(BigInteger.ONE)

        val tbs = derSeq(
            derTag(0xA0, derInt(BigInteger.valueOf(2))), // version v3 (2)
            derInt(serial),
            sha256WithRsaAlgId,
            name, // issuer
            derSeq(derGeneralizedTime(notBefore), derGeneralizedTime(notAfter)),
            name, // subject
            pair.public.encoded, // SubjectPublicKeyInfo (already DER)
        )

        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(pair.private)
        signer.update(tbs)
        val sigBytes = signer.sign()

        return derSeq(
            tbs,
            sha256WithRsaAlgId,
            derBitString(sigBytes),
        )
    }

    private fun derTag(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        writeDerLength(out, content.size)
        out.write(content)
        return out.toByteArray()
    }

    private fun derSeq(vararg items: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        items.forEach { body.write(it) }
        return derTag(0x30, body.toByteArray())
    }

    private fun derSet(vararg items: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        items.forEach { body.write(it) }
        return derTag(0x31, body.toByteArray())
    }

    private fun derOid(bytes: ByteArray): ByteArray = derTag(0x06, bytes)

    private fun derInt(value: BigInteger): ByteArray = derTag(0x02, value.toByteArray())

    private fun derUtf8String(text: String): ByteArray =
        derTag(0x0C, text.toByteArray(StandardCharsets.UTF_8))

    private fun derBitString(bytes: ByteArray): ByteArray {
        val content = ByteArray(bytes.size + 1)
        content[0] = 0x00 // 0 unused bits
        System.arraycopy(bytes, 0, content, 1, bytes.size)
        return derTag(0x03, content)
    }

    private fun derGeneralizedTime(date: Date): ByteArray {
        val fmt = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return derTag(0x18, fmt.format(date).toByteArray(StandardCharsets.US_ASCII))
    }

    private fun writeDerLength(out: ByteArrayOutputStream, len: Int) {
        if (len < 128) {
            out.write(len)
        } else {
            val bytes = mutableListOf<Int>()
            var rem = len
            while (rem > 0) {
                bytes.add(rem and 0xFF)
                rem = rem ushr 8
            }
            out.write(0x80 or bytes.size)
            bytes.reversed().forEach { out.write(it) }
        }
    }
}
