package com.unimoteclone.data.network

import android.content.Context
import android.util.Base64
import com.unimoteclone.domain.model.RemoteCommand
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Principal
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
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509KeyManager
import javax.net.ssl.X509TrustManager
import javax.security.auth.x500.X500Principal

/** The code typed for Android TV didn't match the one shown on the TV. */
class TvPairingCodeException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** What an Android TV's TLS certificate reveals: model name and Wi-Fi MAC. */
data class AndroidTvCertInfo(val model: String, val mac: String)

/** Friendly name and maker from the TV's DIAL description (port 8008). */
data class AndroidTvDialInfo(val name: String, val manufacturer: String, val model: String)

/**
 * Android TV / Google TV Remote v2 protocol (works on TCL, Sony, Hisense,
 * Philips, Xiaomi, NVIDIA Shield, Chromecast with Google TV, ...).
 *
 * Two TLS ports are used:
 *  - 6467: pairing. A 6-character hex code appears on the TV; the client proves
 *    it knows the code with a SHA-256 hash of both certificates' public keys.
 *  - 6466: remote control. Protobuf messages framed with a varint length.
 *
 * The TV authenticates the phone by its TLS client certificate, which is
 * generated once and kept in private SharedPreferences; the TV remembers it
 * after pairing.
 */
@Singleton
class AndroidTvProtocol @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val clientCert: X509Certificate
    private val clientKey: PrivateKey
    private val sslContext: SSLContext

    init {
        val identity = loadOrCreateIdentity()
        clientCert = identity.first
        clientKey = identity.second

        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        // The phone identifies itself with this certificate; the TV checks it
        // against the one it stored during pairing.
        val keyManager = object : X509KeyManager {
            override fun chooseClientAlias(keyType: Array<out String>?, issuers: Array<out Principal>?, socket: java.net.Socket?): String = CLIENT_ALIAS
            override fun getCertificateChain(alias: String?): Array<X509Certificate> = arrayOf(clientCert)
            override fun getPrivateKey(alias: String?): PrivateKey = clientKey
            override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?): Array<String> = arrayOf(CLIENT_ALIAS)
            override fun chooseServerAlias(keyType: String?, issuers: Array<out Principal>?, socket: java.net.Socket?): String? = null
            override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?): Array<String> = emptyArray()
        }
        sslContext = SSLContext.getInstance("TLS")
        sslContext.init(arrayOf<KeyManager>(keyManager), arrayOf<TrustManager>(trustAll), SecureRandom())
    }

    // ---------------------------------------------------------------------
    // Discovery probe
    // ---------------------------------------------------------------------

    /**
     * Returns the model and Wi-Fi MAC when an Android TV remote service answers
     * the TLS handshake on the pairing port, or null when this isn't one.
     * The certificate doesn't carry the friendly name ("Living room TV"); that
     * comes from [dialInfo].
     */
    suspend fun probe(ip: String): AndroidTvCertInfo? = withContext(Dispatchers.IO) {
        try {
            openTls(ip, PAIR_PORT, PROBE_TIMEOUT_MS).use { socket ->
                val cert = socket.session.peerCertificates.firstOrNull() as? X509Certificate
                    ?: return@use null
                parseCert(cert)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Reads the TV's DIAL description on port 8008 (the same endpoint Cast
     * uses). It is the authoritative source for the friendly name the user
     * gave the TV, the manufacturer (TCL, Skyworth, ...) and the model.
     */
    suspend fun dialInfo(ip: String): AndroidTvDialInfo? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL("http://$ip:8008/ssdp/device-desc.xml").openConnection() as HttpURLConnection).apply {
                connectTimeout = 600
                readTimeout = 900
                requestMethod = "GET"
            }
            if (connection.responseCode !in 200..299) return@withContext null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (!body.contains("dial", ignoreCase = true)) return@withContext null
            val info = AndroidTvDialInfo(
                name = xmlTag(body, "friendlyName")?.let(::decodeXml)?.trim().orEmpty(),
                manufacturer = xmlTag(body, "manufacturer")?.let(::decodeXml)?.trim().orEmpty(),
                model = xmlTag(body, "modelName")?.let(::decodeXml)?.trim().orEmpty()
            )
            if (info.name.isBlank() && info.manufacturer.isBlank() && info.model.isBlank()) null else info
        } catch (_: Exception) {
            null
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    // ---------------------------------------------------------------------
    // Pairing (two steps)
    // ---------------------------------------------------------------------

    /**
     * Connects to the TV and walks the handshake up to the point where the TV
     * displays its 6-character code. The returned session waits for [finish].
     */
    suspend fun beginPairing(ip: String): PendingPairing = withContext(Dispatchers.IO) {
        val socket = try {
            openTls(ip, PAIR_PORT, CONNECT_TIMEOUT_MS)
        } catch (e: Exception) {
            throw TvConnectionException("Could not reach the TV. Make sure it's on and on the same Wi-Fi.", e)
        }
        val channel = TlsChannel(socket)
        try {
            val serverCert = channel.peerCertificate

            // 1. Introduce ourselves.
            val request = Proto.fieldString(1, "atvremote") + Proto.fieldString(2, CLIENT_NAME)
            channel.send(outerMessage(10, request))
            waitForOuter(channel, setOf(11), 6000)

            // 2. Accept a 6-symbol hexadecimal code as the input device.
            val encoding = Proto.fieldVarint(1, 3) + Proto.fieldVarint(2, 6)
            val options = Proto.fieldBytes(1, encoding) + Proto.fieldVarint(3, 1)
            channel.send(outerMessage(20, options))
            waitForOuter(channel, setOf(20), 6000)

            // 3. Confirm the chosen encoding. The TV now shows the code.
            val configuration = Proto.fieldBytes(1, encoding) + Proto.fieldVarint(2, 1)
            channel.send(outerMessage(30, configuration))
            waitForOuter(channel, setOf(31), 6000)

            PendingPairing(channel, clientCert, serverCert)
        } catch (e: Exception) {
            channel.close()
            throw when (e) {
                is TvPairingTimeoutException, is TvPairingRejectedException, is TvConnectionException -> e
                else -> TvConnectionException("Pairing couldn't start. Make sure the TV is on and try again.", e)
            }
        }
    }

    /** A pairing attempt that has reached the code prompt on the TV. */
    inner class PendingPairing internal constructor(
        private val channel: TlsChannel,
        private val clientCert: X509Certificate,
        private val serverCert: X509Certificate
    ) {
        @Volatile
        private var closed = false

        /** Sends the code the user read on the TV and waits for confirmation. */
        suspend fun finish(code: String): Unit = withContext(Dispatchers.IO) {
            val normalized = code.trim().uppercase(Locale.US).replace(" ", "")
            if (normalized.length != 6 || normalized.any { it !in HEX_DIGITS }) {
                throw TvPairingCodeException("Enter the 6-character code shown on your TV.")
            }
            val secret = computeSecret(normalized, clientCert, serverCert)

            // The first two characters are a checksum of the secret, so a typo
            // is caught here without disturbing the pairing on the TV.
            if ((secret[0].toInt() and 0xFF) != normalized.substring(0, 2).toInt(16)) {
                throw TvPairingCodeException("That code didn't match. Check the code on your TV and try again.")
            }
            try {
                channel.send(outerMessage(40, Proto.fieldBytes(1, secret)))
                waitForOuter(channel, setOf(41), 10_000)
            } catch (e: TvPairingRejectedException) {
                throw TvPairingCodeException("That code didn't match. Check the code on your TV and try again.", e)
            } catch (e: IOException) {
                throw TvPairingCodeException("That code didn't match. Check the code on your TV and try again.", e)
            } catch (e: TvPairingTimeoutException) {
                throw TvPairingTimeoutException("The TV didn't confirm in time. Make sure it's on and try again.")
            }
        }

        fun close() {
            if (closed) return
            closed = true
            channel.close()
        }
    }

    // ---------------------------------------------------------------------
    // Remote control connection
    // ---------------------------------------------------------------------

    /** Opens the control connection and waits until the TV is ready for keys. */
    suspend fun openConnection(ip: String, port: Int): AndroidTvConnection = withContext(Dispatchers.IO) {
        val socket = try {
            openTls(ip, port, CONNECT_TIMEOUT_MS)
        } catch (e: Exception) {
            throw TvConnectionException("Could not reach the TV. Make sure it's on and on the same Wi-Fi.", e)
        }
        val connection = AndroidTvConnection(TlsChannel(socket))
        try {
            val ready = withTimeoutOrNull(READY_TIMEOUT_MS) { connection.awaitReady() }
            if (ready == null) {
                connection.close()
                throw TvConnectionException("The TV didn't respond. Make sure it's on and on the same Wi-Fi.")
            }
            connection
        } catch (e: Exception) {
            connection.close()
            if (e is TvConnectionException) throw e
            throw TvConnectionException("The TV refused the remote connection. Pair it again if this keeps happening.", e)
        }
    }

    private fun openTls(ip: String, port: Int, timeoutMs: Int): SSLSocket {
        val socket = sslContext.socketFactory.createSocket() as SSLSocket
        socket.soTimeout = timeoutMs
        try {
            socket.connect(InetSocketAddress(ip, port), timeoutMs)
            socket.startHandshake()
            return socket
        } catch (e: Exception) {
            try {
                socket.close()
            } catch (_: Exception) {
            }
            throw e
        }
    }

    // ---------------------------------------------------------------------
    // Identity (client certificate) management
    // ---------------------------------------------------------------------

    private fun loadOrCreateIdentity(): Pair<X509Certificate, PrivateKey> {
        try {
            val certB64 = prefs.getString(KEY_CERT, null)
            val keyB64 = prefs.getString(KEY_PRIVATE, null)
            if (certB64 != null && keyB64 != null) {
                val certBytes = Base64.decode(certB64, Base64.NO_WRAP)
                val keyBytes = Base64.decode(keyB64, Base64.NO_WRAP)
                val cert = CertificateFactory.getInstance("X.509")
                    .generateCertificate(ByteArrayInputStream(certBytes)) as X509Certificate
                val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyBytes))
                return cert to key
            }
        } catch (_: Exception) {
            // A damaged stored identity is replaced with a fresh one below.
        }

        val generator = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }
        val pair = generator.generateKeyPair()
        val cert = createSelfSignedCert(pair)
        prefs.edit()
            .putString(KEY_CERT, Base64.encodeToString(cert.encoded, Base64.NO_WRAP))
            .putString(KEY_PRIVATE, Base64.encodeToString(pair.private.encoded, Base64.NO_WRAP))
            .commit()
        return cert to pair.private
    }

    /** Builds a minimal self-signed X.509 v3 certificate with the public key. */
    private fun createSelfSignedCert(pair: KeyPair): X509Certificate {
        val signatureAlgorithm = Der.sequence(Der.oid(OID_SHA256_RSA), Der.encode(0x05, ByteArray(0)))
        val name = Der.sequence(
            Der.set(Der.sequence(Der.oid(OID_CN), Der.utf8("atvremote"))),
            Der.set(Der.sequence(Der.oid(OID_DN_QUALIFIER), Der.utf8(CLIENT_ALIAS)))
        )
        val now = System.currentTimeMillis()
        val validity = Der.sequence(
            Der.utcTime(Date(now - DAY_MS)),
            Der.utcTime(Date(now + 10L * 365 * DAY_MS))
        )
        val basicConstraints = Der.sequence(
            Der.oid(OID_BASIC_CONSTRAINTS),
            Der.bool(true),
            Der.octetString(Der.sequence(Der.bool(true)))
        )
        val tbs = Der.sequence(
            Der.explicit(0, Der.integer(2)), // version v3
            Der.integer(BigInteger(63, SecureRandom())), // serial number
            signatureAlgorithm,
            name, // issuer
            validity,
            name, // subject
            pair.public.encoded, // SubjectPublicKeyInfo (already DER)
            Der.explicit(3, Der.sequence(basicConstraints)) // extensions
        )
        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(pair.private)
        signer.update(tbs)
        val certificate = Der.sequence(tbs, signatureAlgorithm, Der.bitString(signer.sign()))
        return CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(certificate)) as X509Certificate
    }

    // ---------------------------------------------------------------------
    // Pairing message helpers
    // ---------------------------------------------------------------------

    private fun outerMessage(field: Int, payload: ByteArray): ByteArray =
        Proto.concat(
            Proto.fieldVarint(1, 2), // protocol_version
            Proto.fieldVarint(2, 200), // STATUS_OK
            Proto.fieldBytes(field, payload)
        )

    /**
     * Reads OuterMessages until one of [targets] arrives. Server errors and
     * closed connections surface as [TvPairingRejectedException].
     */
    private fun waitForOuter(channel: TlsChannel, targets: Set<Int>, timeoutMs: Int) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1L)
            val message = try {
                channel.readMessage(remaining.coerceAtMost(500L).toInt())
            } catch (e: IOException) {
                throw TvPairingRejectedException("The connection was declined on your TV. Try again when you're ready.")
            } ?: continue

            val reader = ProtoReader(message)
            val fields = mutableSetOf<Int>()
            var status = 200
            while (reader.hasRemaining()) {
                val tag = reader.readTag()
                val field = tag ushr 3
                val wire = tag and 7
                fields.add(field)
                if (field == 2 && wire == 0) {
                    status = reader.readVarint().toInt()
                } else {
                    reader.skip(wire)
                }
            }
            if (status != 200) {
                throw TvPairingRejectedException("The TV rejected the pairing request.")
            }
            if (fields.any { it in targets }) return
        }
        throw TvPairingTimeoutException("The TV didn't respond in time. Make sure it's on and on the same Wi-Fi, then try again.")
    }

    private fun computeSecret(code: String, clientCert: X509Certificate, serverCert: X509Certificate): ByteArray {
        val clientPublic = clientCert.publicKey as? RSAPublicKey
            ?: throw TvConnectionException("This phone's security key isn't supported.")
        val serverPublic = serverCert.publicKey as? RSAPublicKey
            ?: throw TvConnectionException("The TV presented an unsupported certificate.")
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(unsignedBytes(clientPublic.modulus))
        digest.update(unsignedBytes(clientPublic.publicExponent))
        digest.update(unsignedBytes(serverPublic.modulus))
        digest.update(unsignedBytes(serverPublic.publicExponent))
        digest.update(hexToBytes(code.substring(2)))
        return digest.digest()
    }

    private fun hexToBytes(hex: String): ByteArray {
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            out[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    private fun parseCert(cert: X509Certificate): AndroidTvCertInfo {
        val dn = try {
            cert.subjectX500Principal.getName(X500Principal.RFC2253)
        } catch (_: Exception) {
            ""
        }
        val attrs = mutableMapOf<String, String>()
        dn.split(Regex("(?<!\\\\),")).forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val key = part.substring(0, idx).trim().uppercase(Locale.US)
                attrs[key] = part.substring(idx + 1).trim().replace("\\,", ",")
            }
        }
        val cn = attrs["CN"].orEmpty()
        val dnQualifier = attrs["DNQUALIFIER"].orEmpty()
        val cnParts = cn.split("/").map { it.trim() }.filter { it.isNotBlank() }
        val dnQualifierParts = dnQualifier.split("/").map { it.trim() }.filter { it.isNotBlank() }

        // Real certificates from Android TV / Google TV look like:
        //   CN=atvremote/14:14:16:47:8B:1B, dnQualifier=G10_4K_GB/G10/Smart TV Pro
        // The last dnQualifier part is the model name; the friendly name is not
        // in the certificate (DIAL on port 8008 provides it).
        val model = dnQualifierParts.lastOrNull()
            ?: cnParts.drop(1).lastOrNull { !looksLikeMac(it) }
            ?: ""
        val macCandidate = (cnParts + dnQualifierParts).firstOrNull { looksLikeMac(it) }.orEmpty()
        return AndroidTvCertInfo(
            model = model.ifBlank { "Android TV" },
            mac = normalizeMac(macCandidate)
        )
    }

    private fun xmlTag(xml: String, tag: String): String? =
        Regex("<$tag>(.*?)</$tag>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .find(xml)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

    private fun decodeXml(value: String): String = value
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")

    private fun looksLikeMac(value: String): Boolean =
        value.count { it == ':' } >= 5 || Regex("^[0-9A-Fa-f]{12}$").matches(value)

    private fun normalizeMac(raw: String): String {
        val hex = raw.filter { it.isLetterOrDigit() }.uppercase(Locale.US)
        if (hex.length != 12) return raw.uppercase(Locale.US)
        return hex.chunked(2).joinToString(":")
    }

    // ---------------------------------------------------------------------
    // Minimal DER encoder for the self-signed certificate
    // ---------------------------------------------------------------------

    private object Der {
        fun concat(vararg parts: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            parts.forEach { out.write(it) }
            return out.toByteArray()
        }

        fun encode(tag: Int, content: ByteArray): ByteArray {
            val out = ByteArrayOutputStream()
            out.write(tag)
            val len = content.size
            if (len < 128) {
                out.write(len)
            } else {
                val lenBytes = unsignedBytes(BigInteger.valueOf(len.toLong()))
                out.write(0x80 or lenBytes.size)
                out.write(lenBytes)
            }
            out.write(content)
            return out.toByteArray()
        }

        fun sequence(vararg parts: ByteArray): ByteArray = encode(0x30, concat(*parts))
        fun set(vararg parts: ByteArray): ByteArray = encode(0x31, concat(*parts))
        fun integer(value: BigInteger): ByteArray = encode(0x02, unsignedBytes(value))
        fun integer(value: Int): ByteArray = integer(BigInteger.valueOf(value.toLong()))
        fun bool(value: Boolean): ByteArray = encode(0x01, byteArrayOf(if (value) 0xFF.toByte() else 0))
        fun octetString(bytes: ByteArray): ByteArray = encode(0x04, bytes)
        fun bitString(bytes: ByteArray): ByteArray = encode(0x03, concat(byteArrayOf(0), bytes))
        fun utf8(value: String): ByteArray = encode(0x0C, value.toByteArray(Charsets.UTF_8))
        fun explicit(tagNumber: Int, content: ByteArray): ByteArray = encode(0xA0 or tagNumber, content)

        fun utcTime(date: Date): ByteArray {
            val format = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return encode(0x17, format.format(date).toByteArray(Charsets.US_ASCII))
        }

        fun oid(oid: String): ByteArray {
            val parts = oid.split(".").map { it.toLong() }
            val out = ByteArrayOutputStream()
            out.write((parts[0] * 40 + parts[1]).toInt())
            for (part in parts.drop(2)) {
                var value = part
                val stack = ArrayDeque<Int>()
                stack.addFirst((value and 0x7F).toInt())
                value = value ushr 7
                while (value > 0) {
                    stack.addFirst(((value and 0x7F) or 0x80).toInt())
                    value = value ushr 7
                }
                stack.forEach { out.write(it) }
            }
            return encode(0x06, out.toByteArray())
        }
    }

    companion object {
        const val PAIR_PORT = 6467
        const val REMOTE_PORT = 6466

        private const val PREFS = "klick_android_tv"
        private const val KEY_CERT = "client_cert_der"
        private const val KEY_PRIVATE = "client_key_pkcs8"
        private const val CLIENT_ALIAS = "klick-remote"
        private const val CLIENT_NAME = "Klick Remote"

        private const val PROBE_TIMEOUT_MS = 900
        private const val CONNECT_TIMEOUT_MS = 5000
        private const val READY_TIMEOUT_MS = 8000L
        private const val DAY_MS = 24L * 3600 * 1000

        private const val OID_SHA256_RSA = "1.2.840.113549.1.1.11"
        private const val OID_CN = "2.5.4.3"
        private const val OID_DN_QUALIFIER = "2.5.4.46"
        private const val OID_BASIC_CONSTRAINTS = "2.5.29.19"

        private val HEX_DIGITS = "0123456789ABCDEF"
    }
}

/**
 * One live Android TV remote-control connection.
 *
 * The TV pushes its configuration and periodic pings; a daemon reader thread
 * answers them so the connection stays alive while the user presses keys.
 */
class AndroidTvConnection internal constructor(private val channel: TlsChannel) {
    private val ready = CompletableDeferred<Unit>()
    private val imeCounter = AtomicInteger(0)
    private val fieldCounter = AtomicInteger(0)

    @Volatile
    private var closed = false

    @Volatile
    private var activeFeatures = REQUESTED_FEATURES

    @Volatile
    private var vendor: String = ""

    @Volatile
    private var model: String = ""

    private val readerThread = Thread({ readLoop() }, "klick-androidtv-reader").apply {
        isDaemon = true
        start()
    }

    internal suspend fun awaitReady() {
        ready.await()
    }

    fun isAlive(): Boolean = !closed

    /** (manufacturer, model) reported by the TV during the handshake, if any. */
    fun deviceIdentity(): Pair<String, String>? =
        if (vendor.isNotBlank() || model.isNotBlank()) vendor to model else null

    fun send(command: RemoteCommand) {
        if (closed) throw TvConnectionException("The connection to the TV dropped.")
        val message: ByteArray = when (command) {
            is RemoteCommand.KeyPress -> {
                val appPackage = ANDROID_TV_APPS[command.key]
                if (appPackage != null) {
                    // Android TV launches apps through an app link.
                    Proto.fieldBytes(90, Proto.fieldString(1, "market://launch?id=$appPackage"))
                } else {
                    keyMessage(androidKeyCode(command.key))
                }
            }

            is RemoteCommand.Volume -> keyMessage(
                when (command.direction) {
                    RemoteCommand.VolumeDirection.UP -> KEYCODE_VOLUME_UP
                    RemoteCommand.VolumeDirection.DOWN -> KEYCODE_VOLUME_DOWN
                    RemoteCommand.VolumeDirection.MUTE -> KEYCODE_VOLUME_MUTE
                }
            )

            is RemoteCommand.Channel -> keyMessage(
                when (command.direction) {
                    RemoteCommand.ChannelDirection.UP -> KEYCODE_CHANNEL_UP
                    RemoteCommand.ChannelDirection.DOWN -> KEYCODE_CHANNEL_DOWN
                }
            )

            is RemoteCommand.TextInput -> {
                if (command.text.isEmpty()) return
                textMessage(command.text)
            }
        }
        try {
            channel.send(message)
        } catch (e: Exception) {
            close()
            throw TvConnectionException("The connection to the TV dropped.", e)
        }
    }

    fun close() {
        if (closed) return
        closed = true
        channel.close()
        if (!ready.isCompleted) {
            ready.completeExceptionally(TvConnectionException("The connection to the TV closed."))
        }
        readerThread.interrupt()
    }

    // ---------------------------------------------------------------------
    // Reader loop and incoming messages
    // ---------------------------------------------------------------------

    private fun readLoop() {
        try {
            while (!closed) {
                val message = channel.readMessage(0) ?: continue
                handleMessage(message)
            }
        } catch (e: Exception) {
            val wasClosed = closed
            closed = true
            if (!wasClosed) channel.close()
            if (!ready.isCompleted) {
                ready.completeExceptionally(
                    TvConnectionException(
                        "The TV closed the connection. Pair it again if this keeps happening.",
                        e
                    )
                )
            }
        }
    }

    private fun handleMessage(message: ByteArray) {
        try {
            val reader = ProtoReader(message)
            while (reader.hasRemaining()) {
                val tag = reader.readTag()
                val field = tag ushr 3
                val wire = tag and 7
                when (field) {
                    1 -> if (wire == 2) handleConfigure(reader.readBytes()) else reader.skip(wire)
                    2 -> if (wire == 2) {
                        // remote_set_active: acknowledge with our active feature set.
                        reader.readBytes()
                        respond(Proto.fieldBytes(2, Proto.fieldVarint(1, activeFeatures)))
                    } else {
                        reader.skip(wire)
                    }
                    3 -> if (wire == 2) reader.skip(2) else reader.skip(wire) // remote_error
                    8 -> if (wire == 2) handlePing(reader.readBytes()) else reader.skip(wire)
                    20 -> if (wire == 2) handleImeKeyInject(reader.readBytes()) else reader.skip(wire)
                    21 -> if (wire == 2) handleImeBatchEdit(reader.readBytes()) else reader.skip(wire)
                    22 -> if (wire == 2) handleImeShowRequest(reader.readBytes()) else reader.skip(wire)
                    40 -> if (wire == 2) {
                        // remote_start: the TV is ready for keys.
                        reader.readBytes()
                        if (!ready.isCompleted) ready.complete(Unit)
                    } else {
                        reader.skip(wire)
                    }
                    else -> reader.skip(wire)
                }
            }
        } catch (_: Exception) {
            // A single malformed message shouldn't kill the connection.
        }
    }

    private fun handleConfigure(raw: ByteArray) {
        var supported = REQUESTED_FEATURES
        val reader = ProtoReader(raw)
        while (reader.hasRemaining()) {
            val tag = reader.readTag()
            val field = tag ushr 3
            val wire = tag and 7
            when {
                field == 1 && wire == 0 -> supported = reader.readVarint().toInt()
                field == 2 && wire == 2 -> parseDeviceInfo(reader.readBytes())
                else -> reader.skip(wire)
            }
        }
        activeFeatures = REQUESTED_FEATURES and supported

        // RemoteDeviceInfo: model=1, vendor=2, unknown1=3, unknown2=4,
        // package_name=5, app_version=6.
        val deviceInfo = Proto.concat(
            Proto.fieldVarint(3, 1),
            Proto.fieldString(4, "1"),
            Proto.fieldString(5, "atvremote"),
            Proto.fieldString(6, "1.0.0")
        )
        val configure = Proto.concat(
            Proto.fieldVarint(1, activeFeatures),
            Proto.fieldBytes(2, deviceInfo)
        )
        respond(Proto.fieldBytes(1, configure))
    }

    private fun parseDeviceInfo(raw: ByteArray) {
        val reader = ProtoReader(raw)
        while (reader.hasRemaining()) {
            val tag = reader.readTag()
            val field = tag ushr 3
            val wire = tag and 7
            when {
                field == 1 && wire == 2 -> model = reader.readString()
                field == 2 && wire == 2 -> vendor = reader.readString()
                else -> reader.skip(wire)
            }
        }
    }

    private fun handlePing(raw: ByteArray) {
        var val1 = 0
        val reader = ProtoReader(raw)
        while (reader.hasRemaining()) {
            val tag = reader.readTag()
            val field = tag ushr 3
            val wire = tag and 7
            if (field == 1 && wire == 0) val1 = reader.readVarint().toInt() else reader.skip(wire)
        }
        respond(Proto.fieldBytes(9, Proto.fieldVarint(1, val1)))
    }

    private fun handleImeKeyInject(raw: ByteArray) {
        // RemoteImeKeyInject: app_info=1 (counter=1), text_field_status=2 (counter_field=1).
        val reader = ProtoReader(raw)
        while (reader.hasRemaining()) {
            val tag = reader.readTag()
            val field = tag ushr 3
            val wire = tag and 7
            when {
                field == 1 && wire == 2 -> readFirstVarintField(reader.readBytes(), 1)?.let {
                    if (it > 0) imeCounter.set(it)
                }
                field == 2 && wire == 2 -> readFirstVarintField(reader.readBytes(), 1)?.let {
                    if (it > 0) fieldCounter.set(it)
                }
                else -> reader.skip(wire)
            }
        }
    }

    private fun handleImeShowRequest(raw: ByteArray) {
        // RemoteImeShowRequest: remote_text_field_status=2 (counter_field=1).
        val reader = ProtoReader(raw)
        while (reader.hasRemaining()) {
            val tag = reader.readTag()
            val field = tag ushr 3
            val wire = tag and 7
            if (field == 2 && wire == 2) {
                readFirstVarintField(reader.readBytes(), 1)?.let { if (it > 0) fieldCounter.set(it) }
            } else {
                reader.skip(wire)
            }
        }
    }

    private fun handleImeBatchEdit(raw: ByteArray) {
        // RemoteImeBatchEdit: ime_counter=1, field_counter=2. Used as a
        // fallback only; the key-inject message carries the authoritative ids.
        val reader = ProtoReader(raw)
        while (reader.hasRemaining()) {
            val tag = reader.readTag()
            val field = tag ushr 3
            val wire = tag and 7
            when {
                field == 1 && wire == 0 -> {
                    val value = reader.readVarint().toInt()
                    if (imeCounter.get() == 0 && value > 0) imeCounter.set(value)
                }
                field == 2 && wire == 0 -> {
                    val value = reader.readVarint().toInt()
                    if (fieldCounter.get() == 0 && value > 0) fieldCounter.set(value)
                }
                else -> reader.skip(wire)
            }
        }
    }

    private fun readFirstVarintField(raw: ByteArray, wantedField: Int): Int? {
        val reader = ProtoReader(raw)
        while (reader.hasRemaining()) {
            val tag = reader.readTag()
            val field = tag ushr 3
            val wire = tag and 7
            if (field == wantedField && wire == 0) return reader.readVarint().toInt()
            reader.skip(wire)
        }
        return null
    }

    private fun respond(payload: ByteArray) {
        try {
            channel.send(payload)
        } catch (_: Exception) {
            // The reader loop notices a dead connection on its next read.
        }
    }

    // ---------------------------------------------------------------------
    // Outgoing messages
    // ---------------------------------------------------------------------

    private fun keyMessage(keyCode: Int): ByteArray =
        // RemoteMessage.remote_key_inject (field 10) -> RemoteKeyInject { key_code=1, direction=2 }
        Proto.fieldBytes(10, Proto.concat(Proto.fieldVarint(1, keyCode), Proto.fieldVarint(2, DIRECTION_SHORT)))

    private fun textMessage(text: String): ByteArray {
        val length = text.length
        val imeObject = Proto.concat(
            Proto.fieldVarint(1, length), // start
            Proto.fieldVarint(2, length), // end
            Proto.fieldString(3, text) // value
        )
        val editInfo = Proto.concat(
            Proto.fieldVarint(1, 1), // insert
            Proto.fieldBytes(2, imeObject) // text_field_status
        )
        val batchEdit = Proto.concat(
            Proto.fieldVarint(1, imeCounter.get()),
            Proto.fieldVarint(2, fieldCounter.get()),
            Proto.fieldBytes(3, editInfo)
        )
        // RemoteMessage.remote_ime_batch_edit (field 21)
        return Proto.fieldBytes(21, batchEdit)
    }

    private fun androidKeyCode(key: RemoteCommand.Key): Int = when (key) {
        RemoteCommand.Key.POWER -> KEYCODE_POWER
        RemoteCommand.Key.HOME -> KEYCODE_HOME
        RemoteCommand.Key.BACK -> KEYCODE_BACK
        RemoteCommand.Key.MENU -> KEYCODE_MENU
        RemoteCommand.Key.SETTINGS -> KEYCODE_SETTINGS
        RemoteCommand.Key.INPUT -> KEYCODE_TV_INPUT
        RemoteCommand.Key.UP -> KEYCODE_DPAD_UP
        RemoteCommand.Key.DOWN -> KEYCODE_DPAD_DOWN
        RemoteCommand.Key.LEFT -> KEYCODE_DPAD_LEFT
        RemoteCommand.Key.RIGHT -> KEYCODE_DPAD_RIGHT
        RemoteCommand.Key.OK -> KEYCODE_DPAD_CENTER
        RemoteCommand.Key.PLAY -> KEYCODE_MEDIA_PLAY
        RemoteCommand.Key.PAUSE -> KEYCODE_MEDIA_PAUSE
        RemoteCommand.Key.STOP -> KEYCODE_MEDIA_STOP
        RemoteCommand.Key.REWIND -> KEYCODE_MEDIA_REWIND
        RemoteCommand.Key.FAST_FORWARD -> KEYCODE_MEDIA_FAST_FORWARD
        else -> throw TvConnectionException("This key isn't supported on Android TV.")
    }

    private companion object {
        // Features we ask for: ping, keys, text input (IME), power, volume and app links.
        const val PING = 1 shl 0
        const val KEY = 1 shl 1
        const val IME = 1 shl 2
        const val POWER = 1 shl 5
        const val VOLUME = 1 shl 6
        const val APP_LINK = 1 shl 9
        const val REQUESTED_FEATURES = PING or KEY or IME or POWER or VOLUME or APP_LINK

        const val DIRECTION_SHORT = 3

        const val KEYCODE_HOME = 3
        const val KEYCODE_BACK = 4
        const val KEYCODE_DPAD_UP = 19
        const val KEYCODE_DPAD_DOWN = 20
        const val KEYCODE_DPAD_LEFT = 21
        const val KEYCODE_DPAD_RIGHT = 22
        const val KEYCODE_DPAD_CENTER = 23
        const val KEYCODE_VOLUME_UP = 24
        const val KEYCODE_VOLUME_DOWN = 25
        const val KEYCODE_POWER = 26
        const val KEYCODE_MENU = 82
        const val KEYCODE_MEDIA_STOP = 86
        const val KEYCODE_MEDIA_REWIND = 89
        const val KEYCODE_MEDIA_FAST_FORWARD = 90
        const val KEYCODE_MEDIA_PLAY = 126
        const val KEYCODE_MEDIA_PAUSE = 127
        const val KEYCODE_VOLUME_MUTE = 164
        const val KEYCODE_CHANNEL_UP = 166
        const val KEYCODE_CHANNEL_DOWN = 167
        const val KEYCODE_SETTINGS = 176
        const val KEYCODE_TV_INPUT = 178

        val ANDROID_TV_APPS = mapOf(
            RemoteCommand.Key.NETFLIX to "com.netflix.ninja",
            RemoteCommand.Key.YOUTUBE to "com.google.android.youtube.tv",
            RemoteCommand.Key.PRIME to "com.amazon.amazonvideo.livingroom",
            RemoteCommand.Key.DISNEY to "com.disney.disneyplus"
        )
    }
}

// -------------------------------------------------------------------------
// TLS channel, protobuf wire format, and small helpers
// -------------------------------------------------------------------------

/** Length-prefixed (varint) protobuf messages over a TLS socket. */
internal class TlsChannel(private val socket: SSLSocket) {
    private val input = socket.getInputStream().buffered()
    private val output = socket.getOutputStream()
    private val writeLock = Any()

    @Volatile
    private var closed = false

    val peerCertificate: X509Certificate
        get() = try {
            socket.session.peerCertificates.firstOrNull() as? X509Certificate
                ?: throw TvConnectionException("The TV didn't present a valid certificate.")
        } catch (e: TvConnectionException) {
            throw e
        } catch (e: Exception) {
            throw TvConnectionException("The TV didn't present a valid certificate.", e)
        }

    fun send(payload: ByteArray) {
        synchronized(writeLock) {
            if (closed) throw IOException("Channel closed")
            output.write(Proto.varint(payload.size))
            output.write(payload)
            output.flush()
        }
    }

    /**
     * Reads one message. Returns null when [timeoutMs] passes before a message
     * starts (0 waits indefinitely). Throws on a closed or broken connection.
     */
    fun readMessage(timeoutMs: Int): ByteArray? {
        socket.soTimeout = timeoutMs
        val first = try {
            input.read()
        } catch (e: SocketTimeoutException) {
            return null
        }
        if (first < 0) throw EOFException("Connection closed")

        var length = (first and 0x7F).toLong()
        var shift = 7
        var current = first
        socket.soTimeout = BODY_TIMEOUT_MS
        while (current and 0x80 != 0) {
            current = input.read()
            if (current < 0) throw EOFException("Connection closed")
            length = length or ((current and 0x7F).toLong() shl shift)
            shift += 7
            if (shift > 35) throw IOException("Malformed message length")
        }
        if (length < 0 || length > MAX_MESSAGE_BYTES) throw IOException("Message too large")

        val body = ByteArray(length.toInt())
        var offset = 0
        while (offset < body.size) {
            val read = input.read(body, offset, body.size - offset)
            if (read < 0) throw EOFException("Connection closed")
            offset += read
        }
        return body
    }

    fun close() {
        closed = true
        try {
            socket.close()
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val BODY_TIMEOUT_MS = 5000
        const val MAX_MESSAGE_BYTES = 1_048_576L
    }
}

/** Protobuf wire-format encoding helpers (proto2/proto3 compatible). */
internal object Proto {
    fun concat(vararg parts: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        parts.forEach { out.write(it) }
        return out.toByteArray()
    }

    fun varint(value: Int): ByteArray {
        var v = value.toLong() and 0xFFFFFFFFL
        val out = ByteArrayOutputStream()
        while (true) {
            if (v and 0x7FL.inv() == 0L) {
                out.write(v.toInt())
                break
            }
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
        return out.toByteArray()
    }

    fun fieldVarint(field: Int, value: Int): ByteArray =
        concat(varint(field shl 3), varint(value))

    fun fieldBytes(field: Int, bytes: ByteArray): ByteArray =
        concat(varint((field shl 3) or 2), varint(bytes.size), bytes)

    fun fieldString(field: Int, value: String): ByteArray =
        fieldBytes(field, value.toByteArray(Charsets.UTF_8))
}

/** Sequential reader for protobuf wire data. */
internal class ProtoReader(private val data: ByteArray) {
    private var pos = 0

    fun hasRemaining(): Boolean = pos < data.size

    fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            if (pos >= data.size) throw IOException("Truncated varint")
            val b = data[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 63) throw IOException("Malformed varint")
        }
    }

    fun readTag(): Int = readVarint().toInt()

    fun readBytes(): ByteArray {
        val length = readVarint()
        if (length < 0 || length > data.size - pos) throw IOException("Truncated field")
        val out = data.copyOfRange(pos, pos + length.toInt())
        pos += length.toInt()
        return out
    }

    fun readString(): String = String(readBytes(), Charsets.UTF_8)

    fun skip(wireType: Int) {
        when (wireType) {
            0 -> readVarint()
            1 -> pos += 8
            2 -> {
                val length = readVarint()
                if (length < 0 || length > data.size - pos) throw IOException("Truncated field")
                pos += length.toInt()
            }
            5 -> pos += 4
            else -> throw IOException("Unsupported wire type $wireType")
        }
        if (pos > data.size) throw IOException("Truncated message")
    }
}

/** Unsigned big-endian bytes of a positive BigInteger (no leading zero). */
internal fun unsignedBytes(value: BigInteger): ByteArray {
    val raw = value.toByteArray()
    return if (raw.size > 1 && raw[0] == 0.toByte()) raw.copyOfRange(1, raw.size) else raw
}
