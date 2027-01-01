package ir.mardin.vpn

import android.content.Context
import android.util.Base64
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder

data class ServerEntry(
    val countryCode: String,   // ISO code, or "" if unknown
    val countryLabel: String,  // label from the file header, if any
    val protocol: String,
    val host: String,
    val port: Int,
    val raw: String,
    val premium: Boolean = false,
)

data class CountryGroup(val code: String, val label: String, val servers: List<ServerEntry>) {
    val premium: Boolean get() = servers.any { it.premium }
    val flag: String get() = if (code.isBlank()) "" else flagEmoji(code)
}

/**
 * Server list source: point CONFIG_URL at a config.txt you host yourself,
 * grouped by
 * country with comment headers:
 *   # 🇩🇪 آلمان | Germany
 *   vless://...
 * Users never see the links.
 */
data class ConfigBundle(val owner: List<CountryGroup>, val ai: List<CountryGroup>) {
    /** Countries shown in the picker (owner configs only for now). */
    val countries: List<CountryGroup> get() = owner
}

object ConfigSource {
    // Placeholder addresses in the public code: they do not connect.
    // Point these at your own HTTPS-hosted files (see PRIVACY.md).
    const val CONFIG_URL =
        "https://example.com/config.txt"
    // Fallback mirror: the primary host is unreachable on some networks.
    const val CONFIG_URL_MIRROR =
        "https://example.com/config.txt"
    const val AI_COUNTRY = "AI"
    const val ABOUT_URL =
        "https://example.com/about.txt"
    const val ABOUT_URL_MIRROR =
        "https://example.com/about.txt"
    const val DEFAULT_CHANNEL_URL = "https://t.me/MardinVPN_Official"

    /** Telegram channel URL from config/about.txt (first non-comment line).
     *  Fresh first (raw, then mirror), cache fallback, then default. */
    fun loadAboutUrl(context: Context): String {
        for (candidate in listOf(ABOUT_URL, ABOUT_URL_MIRROR)) {
            val fresh = runCatching { fetch(candidate) }.getOrNull()
            val url = fresh?.let { parseAboutUrl(it) }
            if (url != null) {
                runCatching { cacheFile(context, "about-cache.txt").writeText(fresh) }
                return url
            }
        }
        val cached = runCatching { cacheFile(context, "about-cache.txt").readText() }.getOrNull()
        return cached?.let { parseAboutUrl(it) } ?: DEFAULT_CHANNEL_URL
    }

    // Only an https://t.me/<channel> link is accepted from the remote
    // file: a compromised list host cannot point the channel button at
    // an arbitrary site or scheme.
    fun parseAboutUrl(text: String): String? = text.lines()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
        ?.takeIf { candidate ->
            runCatching {
                val uri = URI(candidate)
                uri.scheme == "https" && uri.host?.lowercase() in setOf("t.me", "telegram.me") &&
                    uri.userInfo == null && uri.port == -1 &&
                    uri.path.orEmpty().matches(Regex("/[A-Za-z0-9_+./-]{1,128}"))
            }.getOrDefault(false)
        }

    private fun cacheFile(context: Context, name: String) = File(context.filesDir, name)

    /** True if the last load() got a fresh file from the network. */
    @Volatile var lastFetchOk: Boolean = false
        private set

    /** Fetch the owner's config file fresh; falls back to its cache. */
    fun load(context: Context): ConfigBundle = ConfigBundle(
        loadOne(context, CONFIG_URL, "config-cache.txt"),
        emptyList(),
    )

    private fun hashOf(text: String): String =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(text.trim().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    /** Hash of the cached config file, or null if nothing cached yet. */
    fun cachedHash(context: Context): String? {
        val cached = runCatching { cacheFile(context, "config-cache.txt").readText() }.getOrNull()
        return if (cached.isNullOrBlank()) null else hashOf(cached)
    }

    /**
     * Peek at the remote config WITHOUT applying it: returns true when the
     * remote file differs from the cached one (a config update is waiting),
     * false when identical, null when the network check failed.
     */
    fun configUpdateAvailable(context: Context): Boolean? {
        for (candidate in listOf(CONFIG_URL, CONFIG_URL_MIRROR)) {
            val fresh = runCatching { fetch(candidate) }.getOrNull()
            if (!fresh.isNullOrBlank() && parse(fresh).isNotEmpty()) {
                val cached = cachedHash(context) ?: return true
                return hashOf(fresh) != cached
            }
        }
        return null
    }

    /** Cached groups only (no network), for instant UI on start. */
    fun loadCached(context: Context): ConfigBundle = ConfigBundle(
        parseCached(context, "config-cache.txt"),
        emptyList(),
    )

    private fun loadOne(context: Context, url: String, cacheName: String): List<CountryGroup> {
        // Always try fresh first (primary, then mirror) so new countries
        // added to your list appear; cache is only an offline fallback.
        for (candidate in listOf(url, CONFIG_URL_MIRROR)) {
            val fresh = runCatching { fetch(candidate) }.getOrNull()
            if (!fresh.isNullOrBlank()) {
                val groups = parse(fresh)
                if (groups.isNotEmpty()) {
                    runCatching { cacheFile(context, cacheName).writeText(fresh) }
                    lastFetchOk = true
                    return groups
                }
            }
        }
        lastFetchOk = false
        return parseCached(context, cacheName)
    }

    private fun parseCached(context: Context, cacheName: String): List<CountryGroup> {
        val cached = runCatching { cacheFile(context, cacheName).readText() }.getOrNull()
        return if (cached.isNullOrBlank()) emptyList() else parse(cached)
    }

    private fun fetch(url: String): String {
        // Cache-busting query so CDNs never serve a stale country list.
        val conn = URL("$url?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.useCaches = false
        conn.setRequestProperty("User-Agent", "Mardin/0.3")
        conn.setRequestProperty("Cache-Control", "no-cache, no-store")
        conn.setRequestProperty("Pragma", "no-cache")
        conn.instanceFollowRedirects = false
        if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
        // Bounded read: a hostile/broken host cannot exhaust memory.
        val out = java.io.ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf); if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > 1_000_000) error("config file too large")
            }
        }
        val bytes = out.toByteArray()
        return bytes.toString(Charsets.UTF_8)
    }

    fun parse(text: String): List<CountryGroup> {
        var body = text.trim()
        if (!body.contains("://")) {
            runCatching {
                body = String(Base64.decode(body.replace("\\s".toRegex(), ""), Base64.DEFAULT))
            }
        }
        val servers = mutableListOf<ServerEntry>()
        var currentCode = ""
        var currentLabel = ""
        var currentPremium = false
        var pendingPremium = false
        for (rawLine in body.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                val header = line.trimStart('#').trim()
                // Premium marker: a standalone "#premium" line before a header,
                // or ⭐ / 👑 / "premium" inside the country header itself.
                if (header.equals("premium", true) || header == "⭐" || header == "👑") {
                    pendingPremium = true; continue
                }
                val headerPremium = pendingPremium || header.contains("⭐") ||
                    header.contains("👑") || header.contains("premium", true) ||
                    header.contains("ویژه")
                val code = codeFromFlag(header) ?: codeFromName(header)
                // A country header has a flag, a "|" separator, or is exactly a country name.
                if (code != null && (codeFromFlag(header) != null || header.contains("|") ||
                        COUNTRY_NAMES[code]?.let {
                            header.equals(it.first, true) || header.equals(it.second, true) ||
                                header.equals(it.third, true)
                        } == true)
                ) {
                    currentCode = code
                    currentPremium = headerPremium
                    pendingPremium = false
                    currentLabel = header.replace(Regex("""[\uD83C][\uDDE6-\uDDFF][\uD83C][\uDDE6-\uDDFF]"""), "")
                        .replace("⭐", "").replace("👑", "").trim().trim('|').trim()
                }
                continue
            }
            parseLink(line, currentCode, currentLabel, currentPremium)?.let { servers.add(it) }
        }
        return servers.groupBy { it.countryCode }.map { (code, list) ->
            CountryGroup(code, list.firstOrNull()?.countryLabel ?: "", list)
        }.sortedBy { it.code }
    }

    private fun parseLink(link: String, groupCode: String, groupLabel: String, premium: Boolean = false): ServerEntry? {
        val scheme = link.substringBefore("://", "").lowercase()
        if (scheme !in listOf("vless", "vmess", "trojan", "ss", "hysteria2", "hy2")) return null
        return runCatching {
            val uri = URI(link)
            val fragment = uri.fragment?.let { URLDecoder.decode(it, "UTF-8") } ?: ""
            var host = uri.host ?: ""
            var port = if (uri.port > 0) uri.port else 443
            if (scheme == "vmess" && host.isBlank()) {
                val json = org.json.JSONObject(
                    String(Base64.decode(link.removePrefix("vmess://"), Base64.DEFAULT))
                )
                host = json.optString("add")
                port = json.optString("port").toIntOrNull() ?: 443
            }
            if (host.isBlank()) return null
            val code = groupCode.ifBlank { codeFromFlag(fragment) ?: codeFromName(fragment) ?: "" }
            ServerEntry(code, groupLabel, scheme, host, port, link, premium)
        }.getOrNull()
    }
}
