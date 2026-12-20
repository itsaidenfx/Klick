package com.unimoteclone.data.network

import android.util.Base64
import com.unimoteclone.domain.model.DiscoveredTv
import com.unimoteclone.domain.model.RemoteCommand
import com.unimoteclone.domain.model.SavedTv
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.URLEncoder
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class TvPairingTimeoutException(message: String) : Exception(message)
class TvPairingRejectedException(message: String) : Exception(message)
class TvConnectionException(message: String, cause: Throwable? = null) : Exception(message, cause)

private interface TvSession {
    suspend fun connect()
    suspend fun send(command: RemoteCommand)
    fun deviceIdentity(): Pair<String, String>? = null
}

/**
 * Talks to TVs on the local network. Four protocols are supported:
 *
 *  - Samsung Tizen (2016+): secure WebSocket remote API on port 8002.
 *  - LG webOS: SSAP WebSocket on port 3000 plus a pointer-input socket for buttons.
 *  - Roku / Roku TV: ECP HTTP API on port 8060.
 *  - Android TV / Google TV: TLS protobuf remote on port 6466 (pairing on 6467).
 *
 * Connections are kept open per TV so key presses are instant. If a socket
 * drops (TV standby, Wi-Fi hiccup) the next call reconnects once automatically.
 */
@Singleton
class TvRemoteClient @Inject constructor(
    private val androidTv: AndroidTvProtocol
) {

    private val trustAll: X509TrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    // Samsung TVs serve a self-signed certificate, so checks are skipped for
    // the LAN-only WebSocket client (no cloud traffic goes through this).
    private val wsClient: OkHttpClient = run {
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, arrayOf<TrustManager>(trustAll), SecureRandom())
        val factory: SSLSocketFactory = sslContext.socketFactory
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .sslSocketFactory(factory, trustAll)
            .hostnameVerifier { _, _ -> true }
            .build()
    }

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .callTimeout(3, TimeUnit.SECONDS)
        .build()

    private val sessions = ConcurrentHashMap<String, TvSession>()

    // ---------------------------------------------------------------------
    // Public API
    // ---------------------------------------------------------------------

    suspend fun connect(tv: SavedTv): Unit = withContext(Dispatchers.IO) {
        sessionFor(tv).connect()
    }

    suspend fun send(tv: SavedTv, command: RemoteCommand): Unit = withContext(Dispatchers.IO) {
        sessionFor(tv).send(command)
    }

    /**
     * Performs the one-step pairing handshake with the TV (Samsung, LG, Roku).
     * Returns the token/client-key to persist, or null for protocols that
     * don't need one (Roku). Android TV needs the two-step flow below because
     * the user has to type the code shown on the TV.
     */
    suspend fun pair(tv: DiscoveredTv): String? = withContext(Dispatchers.IO) {
        when (protocolForBrand(tv.brand)) {
            TvProtocol.SAMSUNG -> pairSamsung(tv.ipAddress, tv.port)
            TvProtocol.LG -> pairLg(tv.ipAddress, tv.port)
            TvProtocol.ROKU -> {
                RokuSession(tv.ipAddress, tv.port, httpClient).connect()
                null
            }
            TvProtocol.ANDROID_TV ->
                throw TvConnectionException("Pairing with this TV needs the code shown on its screen.")
        }
    }

    // ---------------------------------------------------------------------
    // Android TV pairing (code appears on the TV, then the user types it in)
    // ---------------------------------------------------------------------

    private val pendingAndroidTv = ConcurrentHashMap<String, AndroidTvProtocol.PendingPairing>()

    /** Opens the pairing handshake; the TV now displays its 6-character code. */
    suspend fun beginAndroidTvPairing(tv: DiscoveredTv): Unit = withContext(Dispatchers.IO) {
        cancelAndroidTvPairing()
        pendingAndroidTv[tv.ipAddress] = androidTv.beginPairing(tv.ipAddress)
    }

    /** Sends the code the user read on the TV and waits for confirmation. */
    suspend fun completeAndroidTvPairing(tv: DiscoveredTv, pairingCode: String): Unit =
        withContext(Dispatchers.IO) {
            val pending = pendingAndroidTv.remove(tv.ipAddress)
                ?: throw TvConnectionException("Pairing timed out. Go back and start again.")
            try {
                pending.finish(pairingCode)
            } finally {
                pending.close()
            }
        }

    fun cancelAndroidTvPairing() {
        pendingAndroidTv.values.forEach { it.close() }
        pendingAndroidTv.clear()
    }

    /** Manufacturer/model the TV reported on its live connection, if connected. */
    fun deviceIdentity(tv: SavedTv): Pair<String, String>? {
        val ip = tv.ipAddress ?: return null
        return sessions[sessionKey(tv, ip)]?.deviceIdentity()
    }

    /**
     * The friendly name an Android TV / Google TV advertises over DIAL on the
     * local network (the name the user gave the TV, e.g. "Living room TV").
     */
    suspend fun dialInfo(tv: SavedTv): AndroidTvDialInfo? = withContext(Dispatchers.IO) {
        if (protocolForBrand(tv.brand) != TvProtocol.ANDROID_TV) return@withContext null
        val ip = tv.ipAddress?.takeIf { it.isNotBlank() } ?: return@withContext null
        androidTv.dialInfo(ip)
    }

    private fun sessionKey(tv: SavedTv, ip: String): String =
        "${tv.id}:$ip:${tv.port}:${tv.pairingToken.orEmpty()}"

    private fun sessionFor(tv: SavedTv): TvSession {
        val ip = tv.ipAddress?.takeIf { it.isNotBlank() }
            ?: throw TvConnectionException("This TV has no network address.")
        val key = sessionKey(tv, ip)
        return sessions.getOrPut(key) {
            when (protocolForBrand(tv.brand)) {
                TvProtocol.SAMSUNG -> SamsungSession(ip, tv.port, tv.pairingToken)
                TvProtocol.LG -> LgSession(ip, tv.port, tv.pairingToken)
                TvProtocol.ROKU -> RokuSession(ip, tv.port, httpClient)
                TvProtocol.ANDROID_TV -> AndroidTvSession(ip, tv.port)
            }
        }
    }

    // ---------------------------------------------------------------------
    // WebSocket plumbing
    // ---------------------------------------------------------------------

    private suspend fun openSocket(url: String): WsConnection {
        val incoming = Channel<JSONObject>(Channel.UNLIMITED)
        val opened = CompletableDeferred<Unit>()
        val closed = CompletableDeferred<String?>()

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                opened.complete(Unit)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    incoming.trySend(JSONObject(text))
                } catch (_: Exception) {
                    // Some TVs send non-JSON keepalives; ignore them.
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                if (!closed.isCompleted) closed.complete(reason.ifBlank { null })
                incoming.close()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!closed.isCompleted) closed.complete(reason.ifBlank { null })
                incoming.close()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!opened.isCompleted) {
                    opened.completeExceptionally(
                        TvConnectionException("Could not reach the TV at this address.", t)
                    )
                }
                if (!closed.isCompleted) closed.complete(t.message ?: "Connection failed")
                incoming.close()
            }
        }

        val socket = wsClient.newWebSocket(Request.Builder().url(url).build(), listener)
        val connection = WsConnection(socket, incoming, opened, closed)
        try {
            withTimeout(6000) { opened.await() }
        } catch (e: Exception) {
            connection.close()
            throw if (e is TvConnectionException) e else TvConnectionException("Could not reach the TV at this address.", e)
        }
        return connection
    }

    private class WsConnection(
        private val socket: WebSocket,
        private val incoming: Channel<JSONObject>,
        private val opened: CompletableDeferred<Unit>,
        private val closed: CompletableDeferred<String?>
    ) {
        val isClosed: Boolean get() = closed.isCompleted

        fun send(text: String): Boolean = socket.send(text)

        suspend fun receive(timeoutMs: Long): JSONObject? =
            kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
                try {
                    incoming.receiveCatching().getOrNull()
                } catch (_: Exception) {
                    null
                }
            }

        fun close() {
            try {
                socket.close(1000, null)
            } catch (_: Exception) {
            }
            incoming.close()
        }
    }

    // ---------------------------------------------------------------------
    // Samsung Tizen
    // ---------------------------------------------------------------------

    private fun samsungUrl(ip: String, port: Int, token: String?): String {
        val name = Base64.encodeToString(APP_NAME.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val secure = port == 8002
        val scheme = if (secure) "wss" else "ws"
        val tokenPart = if (secure && !token.isNullOrBlank()) "&token=$token" else ""
        return "$scheme://$ip:$port/api/v2/channels/samsung.remote.control?name=$name$tokenPart"
    }

    private suspend fun pairSamsung(ip: String, port: Int): String {
        val conn = openSocket(samsungUrl(ip, port, null))
        try {
            val deadline = System.currentTimeMillis() + PAIR_TIMEOUT_MS
            while (System.currentTimeMillis() < deadline) {
                val msg = conn.receive(600)
                if (msg == null) {
                    if (conn.isClosed) {
                        throw TvPairingRejectedException("The connection was declined on your TV. Try again when you're ready.")
                    }
                    continue
                }
                when (msg.optString("event")) {
                    "ms.channel.connect" -> {
                        val token = msg.optJSONObject("data")?.optString("token").orEmpty()
                        if (token.isNotBlank()) {
                            // Leave the accept animation a beat before closing.
                            kotlinx.coroutines.delay(150)
                            return token
                        }
                        throw TvConnectionException("The TV connected but didn't return an access token. Remove Klick from the TV's device list and pair again.")
                    }
                    "ms.channel.unauthorized" -> {
                        // The prompt is on screen; keep waiting for Allow/Deny.
                    }
                    "ms.error" -> {
                        val message = msg.optJSONObject("data")?.optString("message").orEmpty()
                        throw TvPairingRejectedException(message.ifBlank { "The TV rejected the pairing request." })
                    }
                }
            }
            throw TvPairingTimeoutException("The TV didn't respond in time. Make sure it's on and on the same Wi-Fi, then try again.")
        } finally {
            conn.close()
        }
    }

    private inner class SamsungSession(
        private val ip: String,
        private val port: Int,
        private var token: String?
    ) : TvSession {
        private val mutex = Mutex()
        private var connection: WsConnection? = null

        override suspend fun connect() {
            mutex.withLock { connectLocked() }
        }

        private suspend fun connectLocked() {
            val current = connection
            if (current != null && !current.isClosed) return
            closeLocked()

            val conn = openSocket(samsungUrl(ip, port, token))
            try {
                val deadline = System.currentTimeMillis() + 6500
                var connected = false
                while (System.currentTimeMillis() < deadline) {
                    val msg = conn.receive(500)
                    if (msg == null) {
                        if (conn.isClosed) {
                            throw TvConnectionException("The TV refused the connection. Pair it again to get a fresh token.")
                        }
                        continue
                    }
                    when (msg.optString("event")) {
                        "ms.channel.connect" -> {
                            val fresh = msg.optJSONObject("data")?.optString("token").orEmpty()
                            if (fresh.isNotBlank()) token = fresh
                            connected = true
                        }
                        "ms.channel.unauthorized" -> {
                            throw TvConnectionException("This remote isn't authorised on the TV anymore. Pair it again.")
                        }
                        "ms.error" -> {
                            val message = msg.optJSONObject("data")?.optString("message").orEmpty()
                            throw TvConnectionException(message.ifBlank { "The TV rejected the connection." })
                        }
                    }
                    if (connected) break
                }
                if (!connected) throw TvConnectionException("The TV didn't confirm the remote connection.")
                connection = conn
            } catch (e: Exception) {
                conn.close()
                throw e
            }
        }

        override suspend fun send(command: RemoteCommand) {
            mutex.withLock {
                var attempt = 0
                while (true) {
                    try {
                        connectLocked()
                        val conn = connection ?: throw TvConnectionException("The TV is not connected.")
                        val messages = samsungMessages(command)
                        for (message in messages) {
                            if (!conn.send(message.toString())) {
                                throw TvConnectionException("The connection to the TV dropped.")
                            }
                        }
                        return@withLock
                    } catch (e: Exception) {
                        closeLocked()
                        // One silent reconnect for a dropped socket; genuine
                        // remote errors (wrong token, unreachable TV) surface.
                        if (attempt >= 1 || e is TvPairingRejectedException) throw e
                        attempt++
                    }
                }
            }
        }

        private fun closeLocked() {
            connection?.close()
            connection = null
        }
    }

    private fun samsungKeyMessage(keyCode: String): JSONObject {
        return JSONObject()
            .put("method", "ms.remote.control")
            .put(
                "params",
                JSONObject()
                    .put("Cmd", "Click")
                    .put("DataOfCmd", keyCode)
                    .put("Option", "false")
                    .put("TypeOfRemote", "SendRemoteKey")
            )
    }

    private fun samsungLaunchApp(appId: String): JSONObject {
        return JSONObject()
            .put("method", "ms.channel.emit")
            .put(
                "params",
                JSONObject()
                    .put("event", "ed.apps.launch")
                    .put("to", "host")
                    .put(
                        "data",
                        JSONObject()
                            .put("action_type", "DEEP_LINK")
                            .put("appId", appId)
                            .put("metaTag", "")
                    )
            )
    }

    private fun samsungMessages(command: RemoteCommand): List<JSONObject> {
        return when (command) {
            is RemoteCommand.KeyPress -> {
                val appId = SAMSUNG_APPS[command.key]
                if (appId != null) {
                    listOf(samsungLaunchApp(appId))
                } else {
                    val code = SAMSUNG_KEYS[command.key]
                        ?: throw TvConnectionException("This key isn't supported on Samsung TVs.")
                    listOf(samsungKeyMessage(code))
                }
            }

            is RemoteCommand.Volume -> listOf(
                samsungKeyMessage(
                    when (command.direction) {
                        RemoteCommand.VolumeDirection.UP -> "KEY_VOLUP"
                        RemoteCommand.VolumeDirection.DOWN -> "KEY_VOLDOWN"
                        RemoteCommand.VolumeDirection.MUTE -> "KEY_MUTE"
                    }
                )
            )

            is RemoteCommand.Channel -> listOf(
                samsungKeyMessage(
                    when (command.direction) {
                        RemoteCommand.ChannelDirection.UP -> "KEY_CHUP"
                        RemoteCommand.ChannelDirection.DOWN -> "KEY_CHDOWN"
                    }
                )
            )

            is RemoteCommand.TextInput -> {
                if (command.text.isEmpty()) return emptyList()
                val encoded = Base64.encodeToString(command.text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                listOf(
                    JSONObject()
                        .put("method", "ms.channel.emit")
                        .put(
                            "params",
                            JSONObject()
                                .put("event", "custom.remote.textReceived")
                                .put("to", "broadcast")
                        ),
                    JSONObject()
                        .put("method", "ms.remote.control")
                        .put(
                            "params",
                            JSONObject()
                                .put("Cmd", encoded)
                                .put("DataOfCmd", "base64")
                                .put("TypeOfRemote", "SendInputString")
                        )
                )
            }
        }
    }

    // ---------------------------------------------------------------------
    // LG webOS (SSAP)
    // ---------------------------------------------------------------------

    private fun lgUrl(ip: String, port: Int): String {
        val scheme = if (port == 3001) "wss" else "ws"
        return "$scheme://$ip:$port/"
    }

    private fun lgRegisterMessage(clientKey: String?): JSONObject {
        val manifest = JSONObject(LG_MANIFEST_JSON)
        val payload = JSONObject()
            .put("forcePairing", false)
            .put("pairingType", "PROMPT")
            .put("manifest", manifest)
        if (!clientKey.isNullOrBlank()) payload.put("client-key", clientKey)
        return JSONObject()
            .put("id", "register_0")
            .put("type", "register")
            .put("payload", payload)
    }

    private fun lgResponseClientKey(msg: JSONObject): String? {
        val payload = msg.optJSONObject("payload") ?: return null
        return payload.optString("client-key").takeIf { it.isNotBlank() }
    }

    private fun lgResponseError(msg: JSONObject): String? {
        if (msg.optString("type") == "error") {
            val payload = msg.optJSONObject("payload")
            return payload?.optString("errorText").orEmpty()
                .ifBlank { payload?.optString("message").orEmpty() }
                .ifBlank { "The TV rejected the registration." }
        }
        val payload = msg.optJSONObject("payload")
        if (payload != null && payload.optString("errorText").isNotBlank()) {
            return payload.optString("errorText")
        }
        return null
    }

    private suspend fun pairLg(ip: String, port: Int): String {
        val conn = openSocket(lgUrl(ip, port))
        try {
            if (!conn.send(lgRegisterMessage(null).toString())) {
                throw TvConnectionException("The TV closed the connection.")
            }
            val deadline = System.currentTimeMillis() + PAIR_TIMEOUT_MS
            while (System.currentTimeMillis() < deadline) {
                val msg = conn.receive(600)
                if (msg == null) {
                    if (conn.isClosed) {
                        throw TvPairingRejectedException("The connection was declined on your TV. Try again when you're ready.")
                    }
                    continue
                }
                lgResponseError(msg)?.let { throw TvPairingRejectedException(it) }
                val key = lgResponseClientKey(msg)
                if (key != null) {
                    kotlinx.coroutines.delay(150)
                    return key
                }
            }
            throw TvPairingTimeoutException("The TV didn't respond in time. Make sure it's on and on the same Wi-Fi, then try again.")
        } finally {
            conn.close()
        }
    }

    private inner class LgSession(
        private val ip: String,
        private val port: Int,
        private val clientKey: String?
    ) : TvSession {
        private val mutex = Mutex()
        private var connection: WsConnection? = null
        private var pointer: WsConnection? = null
        private var messageId = 0

        override suspend fun connect() {
            mutex.withLock { connectLocked() }
        }

        private suspend fun connectLocked() {
            val current = connection
            if (current != null && !current.isClosed) return
            closeLocked()

            if (clientKey.isNullOrBlank()) {
                throw TvConnectionException("This TV needs to be paired again.")
            }

            val conn = openSocket(lgUrl(ip, port))
            try {
                if (!conn.send(lgRegisterMessage(clientKey).toString())) {
                    throw TvConnectionException("The TV closed the connection.")
                }
                val deadline = System.currentTimeMillis() + 6500
                var registered = false
                while (System.currentTimeMillis() < deadline) {
                    val msg = conn.receive(500)
                    if (msg == null) {
                        if (conn.isClosed) {
                            throw TvConnectionException("The TV refused the connection. Pair it again.")
                        }
                        continue
                    }
                    lgResponseError(msg)?.let { throw TvConnectionException(it) }
                    if (lgResponseClientKey(msg) != null) {
                        registered = true
                        break
                    }
                }
                if (!registered) throw TvConnectionException("The TV didn't confirm the connection.")
                connection = conn
                pointer = null
            } catch (e: Exception) {
                conn.close()
                throw e
            }
        }

        override suspend fun send(command: RemoteCommand) {
            mutex.withLock {
                var attempt = 0
                while (true) {
                    try {
                        connectLocked()
                        dispatchLocked(command)
                        return@withLock
                    } catch (e: Exception) {
                        closeLocked()
                        if (attempt >= 1) throw e
                        attempt++
                    }
                }
            }
        }

        private suspend fun dispatchLocked(command: RemoteCommand) {
            when (command) {
                is RemoteCommand.KeyPress -> when (command.key) {
                    RemoteCommand.Key.POWER -> sendRequest("ssap://system/turnOff")
                    RemoteCommand.Key.SETTINGS -> launchLgApp("com.palm.app.settings")
                    RemoteCommand.Key.NETFLIX -> launchLgApp("netflix")
                    RemoteCommand.Key.YOUTUBE -> launchLgApp("youtube.leanback.v4")
                    RemoteCommand.Key.PRIME -> launchLgApp("amazon")
                    RemoteCommand.Key.DISNEY -> launchLgApp("com.disney.disneyplus-prod")
                    else -> pressButton(lgButtonName(command.key))
                }

                is RemoteCommand.Volume -> when (command.direction) {
                    RemoteCommand.VolumeDirection.UP -> sendRequest("ssap://audio/volumeUp")
                    RemoteCommand.VolumeDirection.DOWN -> sendRequest("ssap://audio/volumeDown")
                    RemoteCommand.VolumeDirection.MUTE -> pressButton("MUTE")
                }

                is RemoteCommand.Channel -> when (command.direction) {
                    RemoteCommand.ChannelDirection.UP -> sendRequest("ssap://tv/channelUp")
                    RemoteCommand.ChannelDirection.DOWN -> sendRequest("ssap://tv/channelDown")
                }

                is RemoteCommand.TextInput -> {
                    if (command.text.isNotBlank()) {
                        sendRequest(
                            "ssap://com.webos.service.ime/insertText",
                            JSONObject().put("text", command.text).put("replace", 0)
                        )
                    }
                }
            }
        }

        private fun lgButtonName(key: RemoteCommand.Key): String = when (key) {
            RemoteCommand.Key.HOME -> "HOME"
            RemoteCommand.Key.BACK -> "BACK"
            RemoteCommand.Key.MENU -> "MENU"
            RemoteCommand.Key.INPUT -> "INPUT"
            RemoteCommand.Key.UP -> "UP"
            RemoteCommand.Key.DOWN -> "DOWN"
            RemoteCommand.Key.LEFT -> "LEFT"
            RemoteCommand.Key.RIGHT -> "RIGHT"
            RemoteCommand.Key.OK -> "ENTER"
            RemoteCommand.Key.PLAY -> "PLAY"
            RemoteCommand.Key.PAUSE -> "PAUSE"
            RemoteCommand.Key.STOP -> "STOP"
            RemoteCommand.Key.REWIND -> "REWIND"
            RemoteCommand.Key.FAST_FORWARD -> "FASTFORWARD"
            else -> throw TvConnectionException("This key isn't supported on LG TVs.")
        }

        private suspend fun sendRequest(uri: String, payload: JSONObject? = null) {
            val conn = connection ?: throw TvConnectionException("The TV is not connected.")
            val message = JSONObject()
                .put("id", "cmd_${messageId++}")
                .put("type", "request")
                .put("uri", uri)
            if (payload != null) message.put("payload", payload)
            if (!conn.send(message.toString())) {
                throw TvConnectionException("The connection to the TV dropped.")
            }
        }

        private suspend fun launchLgApp(appId: String) {
            sendRequest("ssap://system.launcher/launch", JSONObject().put("id", appId))
        }

        private suspend fun pressButton(name: String) {
            val target = ensurePointerLocked()
            val message = JSONObject().put("type", "button").put("name", name).toString()
            if (!target.send(message)) {
                throw TvConnectionException("The TV's input channel closed.")
            }
        }

        private suspend fun ensurePointerLocked(): WsConnection {
            val existing = pointer
            if (existing != null && !existing.isClosed) return existing

            val conn = connection ?: throw TvConnectionException("The TV is not connected.")
            val requestId = "pointer_${messageId++}"
            val request = JSONObject()
                .put("id", requestId)
                .put("type", "request")
                .put("uri", "ssap://com.webos.service.networkinput/getPointerInputSocket")
            if (!conn.send(request.toString())) {
                throw TvConnectionException("The connection to the TV dropped.")
            }

            var path: String? = null
            val deadline = System.currentTimeMillis() + 5000
            while (System.currentTimeMillis() < deadline && path == null) {
                val msg = conn.receive(500)
                if (msg == null) {
                    if (conn.isClosed) break
                    continue
                }
                val payload = msg.optJSONObject("payload")
                val socketPath = payload?.optString("socketPath").orEmpty()
                if (socketPath.isNotBlank()) {
                    path = socketPath
                } else if (msg.optString("id") == requestId && msg.optString("type") == "error") {
                    break
                }
            }

            val socketPath = path ?: throw TvConnectionException("The TV didn't open its remote input channel.")
            val socket = openSocket(socketPath)
            pointer = socket
            return socket
        }

        private fun closeLocked() {
            pointer?.close()
            pointer = null
            connection?.close()
            connection = null
        }
    }

    // ---------------------------------------------------------------------
    // Android TV / Google TV
    // ---------------------------------------------------------------------

    private inner class AndroidTvSession(
        private val ip: String,
        private val port: Int
    ) : TvSession {
        private val mutex = Mutex()
        private var connection: AndroidTvConnection? = null

        override suspend fun connect() {
            mutex.withLock { connectLocked() }
        }

        private suspend fun connectLocked() {
            val current = connection
            if (current != null && current.isAlive()) return
            closeLocked()
            connection = androidTv.openConnection(ip, port)
        }

        override suspend fun send(command: RemoteCommand) {
            mutex.withLock {
                var attempt = 0
                while (true) {
                    try {
                        connectLocked()
                        val conn = connection ?: throw TvConnectionException("The TV is not connected.")
                        conn.send(command)
                        return@withLock
                    } catch (e: Exception) {
                        closeLocked()
                        // One silent reconnect for a dropped socket; real errors surface.
                        if (attempt >= 1) throw e
                        attempt++
                    }
                }
            }
        }

        override fun deviceIdentity(): Pair<String, String>? =
            connection?.takeIf { it.isAlive() }?.deviceIdentity()

        private fun closeLocked() {
            try {
                connection?.close()
            } catch (_: Exception) {
            }
            connection = null
        }
    }

    // ---------------------------------------------------------------------
    // Roku ECP
    // ---------------------------------------------------------------------

    private class RokuSession(
        private val ip: String,
        private val port: Int,
        private val http: OkHttpClient
    ) : TvSession {

        override suspend fun connect() {
            val body = request("GET", "/query/device-info")
            if (body == null || !body.contains("<device-info", ignoreCase = true)) {
                throw TvConnectionException("Could not reach the Roku at this address.")
            }
        }

        override suspend fun send(command: RemoteCommand) {
            when (command) {
                is RemoteCommand.KeyPress -> {
                    val appId = ROKU_APPS[command.key]
                    if (appId != null) {
                        request("POST", "/launch/$appId")
                    } else {
                        request("POST", "/keypress/${rokuKeyName(command.key)}")
                    }
                }

                is RemoteCommand.Volume -> request(
                    "POST",
                    "/keypress/" + when (command.direction) {
                        RemoteCommand.VolumeDirection.UP -> "VolumeUp"
                        RemoteCommand.VolumeDirection.DOWN -> "VolumeDown"
                        RemoteCommand.VolumeDirection.MUTE -> "VolumeMute"
                    }
                )

                is RemoteCommand.Channel -> request(
                    "POST",
                    "/keypress/" + when (command.direction) {
                        RemoteCommand.ChannelDirection.UP -> "ChannelUp"
                        RemoteCommand.ChannelDirection.DOWN -> "ChannelDown"
                    }
                )

                is RemoteCommand.TextInput -> {
                    // ECP types text one literal character at a time.
                    command.text.forEach { ch ->
                        val encoded = URLEncoder.encode(ch.toString(), "UTF-8").replace("+", "%20")
                        request("POST", "/keypress/Lit_$encoded")
                    }
                }
            }
        }

        private fun rokuKeyName(key: RemoteCommand.Key): String = when (key) {
            RemoteCommand.Key.POWER -> "Power"
            RemoteCommand.Key.HOME -> "Home"
            RemoteCommand.Key.BACK -> "Back"
            RemoteCommand.Key.MENU -> "Info"
            RemoteCommand.Key.SETTINGS -> "Info"
            RemoteCommand.Key.INPUT -> "InputHDMI1"
            RemoteCommand.Key.UP -> "Up"
            RemoteCommand.Key.DOWN -> "Down"
            RemoteCommand.Key.LEFT -> "Left"
            RemoteCommand.Key.RIGHT -> "Right"
            RemoteCommand.Key.OK -> "Select"
            RemoteCommand.Key.PLAY -> "Play"
            RemoteCommand.Key.PAUSE -> "Play"
            RemoteCommand.Key.STOP -> "Back"
            RemoteCommand.Key.REWIND -> "Rev"
            RemoteCommand.Key.FAST_FORWARD -> "Fwd"
            else -> throw TvConnectionException("This key isn't supported on Roku.")
        }

        /** Returns the response body, or null when the call failed. */
        private fun request(method: String, path: String): String? {
            val builder = Request.Builder().url("http://$ip:$port$path")
            if (method == "POST") {
                builder.post("".toRequestBody(null))
            } else {
                builder.get()
            }
            val response = try {
                http.newCall(builder.build()).execute()
            } catch (e: java.io.IOException) {
                throw TvConnectionException("Could not reach the Roku. Check that it's on and on the same Wi-Fi.", e)
            }
            response.use {
                if (!it.isSuccessful) {
                    throw TvConnectionException("The Roku responded with HTTP ${it.code}.")
                }
                return it.body?.string().orEmpty()
            }
        }
    }

    private companion object {
        const val APP_NAME = "Klick Remote"
        const val PAIR_TIMEOUT_MS = 35_000L

        val SAMSUNG_KEYS = mapOf(
            RemoteCommand.Key.POWER to "KEY_POWER",
            RemoteCommand.Key.HOME to "KEY_HOME",
            RemoteCommand.Key.BACK to "KEY_RETURN",
            RemoteCommand.Key.MENU to "KEY_MENU",
            RemoteCommand.Key.SETTINGS to "KEY_TOOLS",
            RemoteCommand.Key.INPUT to "KEY_SOURCE",
            RemoteCommand.Key.UP to "KEY_UP",
            RemoteCommand.Key.DOWN to "KEY_DOWN",
            RemoteCommand.Key.LEFT to "KEY_LEFT",
            RemoteCommand.Key.RIGHT to "KEY_RIGHT",
            RemoteCommand.Key.OK to "KEY_ENTER",
            RemoteCommand.Key.PLAY to "KEY_PLAY",
            RemoteCommand.Key.PAUSE to "KEY_PAUSE",
            RemoteCommand.Key.STOP to "KEY_STOP",
            RemoteCommand.Key.REWIND to "KEY_REWIND",
            RemoteCommand.Key.FAST_FORWARD to "KEY_FF"
        )

        val SAMSUNG_APPS = mapOf(
            RemoteCommand.Key.NETFLIX to "3201907018807",
            RemoteCommand.Key.YOUTUBE to "111299001912",
            RemoteCommand.Key.PRIME to "3201512006785",
            RemoteCommand.Key.DISNEY to "3201901017640"
        )

        val ROKU_APPS = mapOf(
            RemoteCommand.Key.NETFLIX to "12",
            RemoteCommand.Key.YOUTUBE to "837",
            RemoteCommand.Key.PRIME to "13",
            RemoteCommand.Key.DISNEY to "291097"
        )

        // The registration manifest webOS expects from a second-screen remote.
        // The "signed" block is LG's public test manifest used by open-source
        // remotes; it lets the TV show the Allow prompt and issue a client key.
        const val LG_MANIFEST_JSON = """
{
  "appVersion": "1.1",
  "manifestVersion": 1,
  "permissions": [
    "LAUNCH", "LAUNCH_WEBAPP", "APP_TO_APP", "CONTROL_AUDIO", "CONTROL_DISPLAY",
    "CONTROL_INPUT_JOYSTICK", "CONTROL_INPUT_MEDIA_RECORDING", "CONTROL_INPUT_MEDIA_PLAYBACK",
    "CONTROL_INPUT_TV", "CONTROL_POWER", "READ_APP_STATUS", "READ_CURRENT_CHANNEL",
    "READ_INPUT_DEVICE_LIST", "READ_NETWORK_STATE", "READ_RUNNING_APPS", "READ_TV_CHANNEL_LIST",
    "WRITE_NOTIFICATION_TOAST", "READ_POWER_STATE", "READ_COUNTRY_INFO", "READ_SETTINGS",
    "CONTROL_TV_SCREEN", "CONTROL_TV_STANBY", "CONTROL_FAVORITE_GROUP", "CONTROL_USER_INFO",
    "CHECK_BLUETOOTH_DEVICE", "CONTROL_BLUETOOTH", "CONTROL_TIMER_INFO", "STB_INTERNAL_CONNECTION",
    "CONTROL_RECORDING", "READ_RECORDING_STATE", "WRITE_RECORDING_LIST", "READ_RECORDING_LIST",
    "READ_RECORDING_SCHEDULE", "WRITE_RECORDING_SCHEDULE", "READ_STORAGE_DEVICE_LIST",
    "READ_TV_PROGRAM_INFO", "CONTROL_BOX_CHANNEL", "READ_TV_ACR_AUTH_TOKEN", "READ_TV_CONTENT_STATE",
    "READ_TV_CURRENT_TIME", "ADD_LAUNCHER_CHANNEL", "SET_CHANNEL_SKIP", "RELEASE_CHANNEL_SKIP",
    "CONTROL_CHANNEL_BLOCK", "DELETE_SELECT_CHANNEL", "CONTROL_CHANNEL_GROUP", "SCAN_TV_CHANNELS",
    "CONTROL_TV_POWER", "CONTROL_WOL"
  ],
  "signatures": [
    {
      "signature": "eyJhbGdvcml0aG0iOiJSU0EtU0hBMjU2Iiwia2V5SWQiOiJ0ZXN0LXNpZ25pbmctY2VydCIsInNpZ25hdHVyZVZlcnNpb24iOjF9.hrVRgjCwXVvE2OOSpDZ58hR+59aFNwYDyjQgKk3auukd7pcegmE2CzPCa0bJ0ZsRAcKkCTJrWo5iDzNhMBWRyaMOv5zWSrthlf7G128qvIlpMT0YNY+n/FaOHE73uLrS/g7swl3/qH/BGFG2Hu4RlL48eb3lLKqTt2xKHdCs6Cd4RMfJPYnzgvI4BNrFUKsjkcu+WD4OO2A27Pq1n50cMchmcaXadJhGrOqH5YmHdOCj5NSHzJYrsW0HPlpuAx/ECMeIZYDh6RMqaFM2DXzdKX9NmmyqzJ3o/0lkk/N97gfVRLW5hA29yeAwaCViZNCP8iC9aO0q9fQojoa7NQnAtw==",
      "signatureVersion": 1
    }
  ],
  "signed": {
    "appId": "com.lge.test",
    "created": "20140509",
    "localizedAppNames": {
      "": "LG Remote App",
      "ko-KR": "LG Remote App"
    },
    "localizedVendorNames": {
      "": "LG Electronics"
    },
    "permissions": [
      "TEST_SECURE", "CONTROL_INPUT_TEXT", "CONTROL_MOUSE_AND_KEYBOARD", "READ_INSTALLED_APPS",
      "READ_LGE_SDX", "READ_NOTIFICATIONS", "SEARCH", "WRITE_SETTINGS", "WRITE_NOTIFICATION_ALERT",
      "CONTROL_POWER", "READ_CURRENT_CHANNEL", "READ_RUNNING_APPS", "READ_UPDATE_INFO",
      "UPDATE_FROM_REMOTE_APP", "READ_LGE_TV_INPUT_EVENTS", "READ_TV_CURRENT_TIME"
    ],
    "serial": "2f930e2d2cfe083771f68e4fe7bb07",
    "vendorId": "com.lge"
  }
}
"""
    }
}
