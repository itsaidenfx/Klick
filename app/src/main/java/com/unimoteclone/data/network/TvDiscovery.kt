package com.unimoteclone.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import com.unimoteclone.domain.model.DiscoveredTv
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finds TVs that expose a local, no-cloud control API on the same network.
 *
 * Strategy:
 *  1. SSDP M-SEARCH (UPnP) to pick up TVs that advertise themselves.
 *  2. Active probe of every address on the phone's /24 for the four
 *     protocols we can actually control:
 *       - Samsung Tizen: HTTP GET http://ip:8001/api/v2/
 *       - Roku / Roku TV: HTTP GET http://ip:8060/query/device-info
 *       - LG webOS: TCP 3000 (WebSocket SSAP)
 *       - Android TV / Google TV: TLS 6467 (remote service), with the name and
 *         maker read from DIAL http://ip:8008/ssdp/device-desc.xml
 *
 * Devices that are found but cannot be controlled (e.g. Chromecast) are not
 * returned, so every card on the discovery screen is a real, usable remote.
 */
@Singleton
class TvDiscovery @Inject constructor(
    @ApplicationContext private val context: Context,
    private val androidTv: AndroidTvProtocol
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(550, TimeUnit.MILLISECONDS)
        .readTimeout(900, TimeUnit.MILLISECONDS)
        .callTimeout(1400, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    suspend fun discover(timeoutMs: Long = 9000): List<DiscoveredTv> = coroutineScope {
        val (subnetHosts, ownIp) = localSubnet()
        val ssdpWindow = (timeoutMs / 4).coerceIn(600L, 1800L)

        val ssdpHosts = async(Dispatchers.IO) { ssdpSearch(ssdpWindow) }.await()
        val candidates = (subnetHosts + ssdpHosts)
            .filter { it.isNotBlank() && it != ownIp }
            .distinct()

        if (candidates.isEmpty()) return@coroutineScope emptyList()

        val found = ConcurrentHashMap<String, DiscoveredTv>()
        val gate = Semaphore(64)
        val probeBudget = (timeoutMs - ssdpWindow).coerceAtLeast(1500L)

        coroutineScope {
            val jobs = candidates.map { ip ->
                launch(Dispatchers.IO) {
                    gate.withPermit {
                        probeHost(ip)?.let { tv -> found[tv.ipAddress] = tv }
                    }
                }
            }
            withTimeoutOrNull(probeBudget) { jobs.joinAll() }
            jobs.forEach { it.cancel() }
        }

        // Stable, helpful order: known protocols first, then by name. Brand
        // and address break ties when two TVs share the same name (e.g. two
        // "Living room TV" entries on one network).
        found.values.sortedWith(
            compareBy<DiscoveredTv>(
                { brandRank(it.brand) },
                { it.name.lowercase() },
                { it.brand.lowercase() },
                { it.ipAddress }
            )
        )
    }

    private fun brandRank(brand: String): Int = when (protocolForBrand(brand)) {
        TvProtocol.SAMSUNG -> 0
        TvProtocol.LG -> 1
        TvProtocol.ROKU -> 2
        TvProtocol.ANDROID_TV -> 3
    }

    /** Returns every host address in the phone's /24 plus the phone's own IP. */
    private fun localSubnet(): Pair<List<String>, String?> {
        return try {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return emptyList<String>() to null
            val network = cm.activeNetwork ?: return emptyList<String>() to null
            val props = cm.getLinkProperties(network) ?: return emptyList<String>() to null
            val addr = props.linkAddresses
                .map { it.address }
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                ?: return emptyList<String>() to null

            val b = addr.address
            val a = b[0].toInt() and 0xFF
            val c = b[1].toInt() and 0xFF
            val d = b[2].toInt() and 0xFF
            val own = b[3].toInt() and 0xFF
            val hosts = (1..254).filter { it != own }.map { "$a.$c.$d.$it" }
            hosts to addr.hostAddress
        } catch (_: Exception) {
            emptyList<String>() to null
        }
    }

    /**
     * Sends a UPnP M-SEARCH and returns the source IPs that answered.
     * We only use the IPs as extra candidates; [probeHost] decides what,
     * if anything, the device actually is.
     */
    private fun ssdpSearch(windowMs: Long): Set<String> {
        val result = mutableSetOf<String>()
        var lock: WifiManager.MulticastLock? = null
        var socket: DatagramSocket? = null
        try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            lock = wifi?.createMulticastLock("klick-ssdp")?.apply {
                setReferenceCounted(false)
                acquire()
            }

            socket = DatagramSocket().apply { soTimeout = 250 }
            val group = InetAddress.getByName("239.255.255.250")
            val targets = listOf(
                "urn:dial-multiscreen-org:service:dial:1",
                "roku:ecp",
                "ssdp:all"
            )
            targets.forEach { st ->
                val message = buildString {
                    append("M-SEARCH * HTTP/1.1\r\n")
                    append("HOST: 239.255.255.250:1900\r\n")
                    append("MAN: \"ssdp:discover\"\r\n")
                    append("MX: 1\r\n")
                    append("ST: $st\r\n")
                    append("\r\n")
                }.toByteArray(Charsets.UTF_8)
                try {
                    socket.send(DatagramPacket(message, message.size, group, 1900))
                } catch (_: Exception) {
                    // A single failed send should not abort discovery.
                }
            }

            val deadline = System.currentTimeMillis() + windowMs
            val buffer = ByteArray(2048)
            while (System.currentTimeMillis() < deadline) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    packet.address?.hostAddress?.let { if (it.isNotBlank()) result.add(it) }
                } catch (_: SocketTimeoutException) {
                    // keep listening until the window closes
                } catch (_: Exception) {
                    break
                }
            }
        } catch (_: Exception) {
            // SSDP is best-effort; subnet probing still runs.
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
            try {
                lock?.release()
            } catch (_: Exception) {
            }
        }
        return result
    }

    private suspend fun probeHost(ip: String): DiscoveredTv? = coroutineScope {
        val samsung = async(Dispatchers.IO) { probeSamsung(ip) }
        val roku = async(Dispatchers.IO) { probeRoku(ip) }
        val lg = async(Dispatchers.IO) { probeLg(ip) }
        val atv = async(Dispatchers.IO) { probeAndroidTv(ip) }
        samsung.await() ?: roku.await() ?: lg.await() ?: atv.await()
    }

    private fun httpGet(url: String): String? {
        return try {
            val request = Request.Builder().url(url).get().build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                response.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Samsung Tizen (2016+) answers its device description on port 8001. */
    private fun probeSamsung(ip: String): DiscoveredTv? {
        val body = httpGet("http://$ip:8001/api/v2/") ?: return null
        return try {
            val root = JSONObject(body)
            val device = root.optJSONObject("device") ?: return null
            val type = device.optString("type")
            val isSamsung = type.contains("Samsung", ignoreCase = true) ||
                root.optString("type").contains("Samsung", ignoreCase = true) ||
                body.contains("Samsung SmartTV", ignoreCase = true)
            if (!isSamsung) return null

            val rawName = root.optString("name").ifBlank { device.optString("name") }.ifBlank { "Samsung TV" }
            val name = rawName.removePrefix("[TV] ").trim().ifBlank { "Samsung TV" }
            val model = device.optString("modelName").ifBlank { device.optString("model") }.ifBlank { "Samsung TV" }
            val mac = root.optString("wifiMac").ifBlank { device.optString("wifiMac") }

            DiscoveredTv(
                name = name,
                brand = "Samsung",
                ipAddress = ip,
                macAddress = mac,
                // The secure remote-control WebSocket lives on 8002.
                port = 8002,
                serviceType = model
            )
        } catch (_: Exception) {
            null
        }
    }

    /** Roku TVs and players expose ECP on port 8060. */
    private fun probeRoku(ip: String): DiscoveredTv? {
        val body = httpGet("http://$ip:8060/query/device-info") ?: return null
        if (!body.contains("<device-info", ignoreCase = true)) return null
        return try {
            val name = xmlTag(body, "user-device-name")
                ?: xmlTag(body, "friendly-device-name")
                ?: xmlTag(body, "default-device-name")
                ?: xmlTag(body, "model-name")
                ?: "Roku TV"
            val model = xmlTag(body, "model-name") ?: "Roku"
            val mac = xmlTag(body, "wifi-mac") ?: xmlTag(body, "ethernet-mac") ?: ""
            // Roku TVs made by TCL, Hisense, etc. report their maker in
            // vendor-name; players and Roku's own TVs report "Roku".
            val vendor = decodeXml(xmlTag(body, "vendor-name") ?: xmlTag(body, "vendor") ?: "").trim()
            val isTv = xmlTag(body, "is-tv")?.equals("true", ignoreCase = true) == true
            val brand = when {
                vendor.isNotBlank() && !vendor.equals("Roku", ignoreCase = true) -> "$vendor Roku TV"
                isTv -> "Roku TV"
                else -> "Roku"
            }
            DiscoveredTv(
                name = decodeXml(name),
                brand = brand,
                ipAddress = ip,
                macAddress = mac,
                port = 8060,
                serviceType = model
            )
        } catch (_: Exception) {
            null
        }
    }

    /** LG webOS listens for SSAP on plain WebSocket port 3000. */
    private fun probeLg(ip: String): DiscoveredTv? {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, 3000), 650)
            }
            DiscoveredTv(
                name = "LG webOS TV",
                brand = "LG",
                ipAddress = ip,
                macAddress = "",
                port = 3000,
                serviceType = "LG webOS"
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Android TV / Google TV: the remote service answers TLS on 6467 (that's
     * what makes the device controllable). The certificate gives the model and
     * MAC; the TV's own DIAL description on 8008 gives the friendly name the
     * user chose (e.g. "Living room TV") and the real manufacturer (TCL, ...).
     */
    private suspend fun probeAndroidTv(ip: String): DiscoveredTv? {
        val cert = androidTv.probe(ip) ?: return null
        val dial = androidTv.dialInfo(ip)

        val model = dial?.model?.takeIf { it.isNotBlank() } ?: cert.model
        val maker = dial?.manufacturer?.trim().orEmpty()
        val brand = when {
            maker.isBlank() -> "Android TV"
            maker.equals("Google", ignoreCase = true) -> "Google TV"
            else -> maker
        }
        val name = dial?.name?.trim()?.takeIf { it.isNotBlank() }
            ?: model.ifBlank { "Android TV" }

        return DiscoveredTv(
            name = name,
            brand = brand,
            ipAddress = ip,
            macAddress = cert.mac,
            port = AndroidTvProtocol.REMOTE_PORT,
            serviceType = model
        )
    }

    private fun xmlTag(xml: String, tag: String): String? {
        val match = Regex("<$tag>(.*?)</$tag>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .find(xml) ?: return null
        return match.groupValues.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun decodeXml(value: String): String = value
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
}
