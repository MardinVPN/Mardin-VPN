package ir.mardin.vpn

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder

/**
 * Builds a sing-box JSON config from share links.
 * Network notes (see PRIVACY.md): when several servers exist, the core
 * urltests https://www.gstatic.com/generate_204 through the tunnel to
 * pick a live/fast one, and DNS goes to Cloudflare DoH (1.1.1.1) with
 * detour through the tunnel. A share link that explicitly contains
 * A share link with allowInsecure=1/insecure=1 is REJECTED: TLS
 * certificate verification is never disabled silently. Use a server
 * with a valid certificate (or Reality) instead.
 */
object SingBoxConfig {

    fun build(servers: List<ServerEntry>): String? {
        val outbounds = JSONArray()
        val tags = mutableListOf<String>()
        servers.forEachIndexed { index, server ->
            val outbound = runCatching { outbound(server, "proxy-$index") }.getOrNull() ?: return@forEachIndexed
            outbounds.put(outbound)
            tags.add("proxy-$index")
        }
        if (tags.isEmpty()) return null
        val finalTag: String
        if (tags.size > 1) {
            outbounds.put(
                JSONObject().put("type", "urltest").put("tag", "auto")
                    .put("outbounds", JSONArray(tags))
                    .put("url", "https://www.gstatic.com/generate_204")
                    .put("interval", "3m").put("tolerance", 50)
            )
            finalTag = "auto"
        } else {
            finalTag = tags.first()
        }
        outbounds.put(JSONObject().put("type", "direct").put("tag", "direct"))

        val config = JSONObject()
            .put("log", JSONObject().put("level", "warn").put("timestamp", true))
            .put(
                "dns", JSONObject()
                    .put(
                        "servers", JSONArray()
                            .put(
                                JSONObject().put("type", "https").put("tag", "remote")
                                    .put("server", "1.1.1.1").put("detour", finalTag)
                                    .put("tls", JSONObject().put("server_name", "cloudflare-dns.com"))
                            )
                            .put(JSONObject().put("type", "local").put("tag", "local"))
                    )
                    .put("final", "remote")
                    .put("strategy", "prefer_ipv4")
            )
            .put(
                "inbounds", JSONArray().put(
                    JSONObject().put("type", "tun").put("tag", "tun-in")
                        .put("address", JSONArray(listOf("172.19.0.1/30")))
                        .put("mtu", 1500)
                        .put("auto_route", true)
                        .put("strict_route", true)
                        .put("stack", "gvisor")
                )
            )
            .put("outbounds", outbounds)
            .put(
                "route", JSONObject()
                    .put(
                        "rules", JSONArray()
                            .put(JSONObject().put("action", "sniff"))
                            .put(JSONObject().put("protocol", "dns").put("action", "hijack-dns"))
                            .put(JSONObject().put("ip_is_private", true).put("outbound", "direct"))
                    )
                    .put("final", finalTag)
                    .put("auto_detect_interface", true)
                    .put("default_domain_resolver", "local")
            )
            .put(
                "experimental", JSONObject().put(
                    "cache_file", JSONObject().put("enabled", true)
                )
            )
        return config.toString()
    }

    private fun query(uri: URI): Map<String, String> =
        (uri.rawQuery ?: "").split("&").filter { it.contains("=") }
            .associate {
                it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8")
            }

    private fun tls(q: Map<String, String>, host: String, defaultSni: String = host): JSONObject? {
        val security = q["security"] ?: return null
        if (security == "none") return null
        val tls = JSONObject().put("enabled", true)
            .put("server_name", q["sni"] ?: q["peer"] ?: defaultSni)
        require(q["allowInsecure"] != "1" && q["insecure"] != "1") { "insecure TLS config rejected" }
        q["fp"]?.let {
            tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", it))
        }
        if (security == "reality") {
            tls.put(
                "reality", JSONObject().put("enabled", true)
                    .put("public_key", q["pbk"] ?: "")
                    .put("short_id", q["sid"] ?: "")
            )
        }
        q["alpn"]?.let { tls.put("alpn", JSONArray(it.split(","))) }
        return tls
    }

    private fun transport(q: Map<String, String>, host: String): JSONObject? {
        return when (q["type"] ?: "tcp") {
            "tcp", "raw", "none" -> null
            "ws" -> JSONObject().put("type", "ws")
                .put("path", q["path"] ?: "/")
                .put("headers", JSONObject().put("Host", q["host"] ?: host))
            "grpc" -> JSONObject().put("type", "grpc")
                .put("service_name", q["serviceName"] ?: q["path"]?.trim('/') ?: "")
            "httpupgrade" -> JSONObject().put("type", "httpupgrade")
                .put("host", q["host"] ?: host).put("path", q["path"] ?: "/")
            "http", "h2" -> JSONObject().put("type", "http")
                .put("host", JSONArray(listOf(q["host"] ?: host)))
                .put("path", q["path"] ?: "/")
            "quic" -> JSONObject().put("type", "quic")
            else -> throw IllegalArgumentException("unsupported transport ${q["type"]}")
        }
    }

    private fun outbound(server: ServerEntry, tag: String): JSONObject {
        val uri = URI(server.raw)
        val q = query(uri)
        val out = JSONObject().put("tag", tag)
            .put("server", server.host).put("server_port", server.port)
        when (server.protocol) {
            "vless" -> {
                out.put("type", "vless").put("uuid", uri.userInfo ?: "")
                q["flow"]?.takeIf { it.isNotBlank() }?.let { out.put("flow", it) }
                tls(q, server.host)?.let { out.put("tls", it) }
                transport(q, server.host)?.let { out.put("transport", it) }
            }
            "trojan" -> {
                out.put("type", "trojan").put("password", uri.userInfo ?: "")
                val t = tls(q + ("security" to (q["security"] ?: "tls")), server.host)
                t?.let { out.put("tls", it) }
                transport(q, server.host)?.let { out.put("transport", it) }
            }
            "ss" -> {
                var userInfo = uri.userInfo ?: ""
                if (!userInfo.contains(":")) {
                    userInfo = String(Base64.decode(userInfo, Base64.URL_SAFE or Base64.NO_PADDING))
                }
                out.put("type", "shadowsocks")
                    .put("method", userInfo.substringBefore(":"))
                    .put("password", userInfo.substringAfter(":"))
                q["plugin"]?.let { plugin ->
                    val parts = plugin.split(";")
                    out.put("plugin", parts.first())
                    if (parts.size > 1) out.put("plugin_opts", parts.drop(1).joinToString(";"))
                }
            }
            "hysteria2", "hy2" -> {
                out.put("type", "hysteria2").put("password", uri.userInfo ?: "")
                q["up"]?.toIntOrNull()?.let { out.put("up_mbps", it) }
                q["down"]?.toIntOrNull()?.let { out.put("down_mbps", it) }
                q["mport"]?.let { ports ->
                    out.put("server_ports", JSONArray(ports.split(",").map { it.trim() }))
                }
                val obfs = q["obfs"]
                if (!obfs.isNullOrBlank()) {
                    out.put(
                        "obfs", JSONObject().put("type", obfs)
                            .put("password", q["obfs-password"] ?: "")
                    )
                }
                val t = tls(q + ("security" to "tls"), server.host)
                t?.put("alpn", JSONArray(listOf("h3")))
                t?.let { out.put("tls", it) }
            }
            "vmess" -> {
                val json = JSONObject(
                    String(Base64.decode(server.raw.removePrefix("vmess://"), Base64.DEFAULT))
                )
                out.put("type", "vmess")
                    .put("server", json.optString("add"))
                    .put("server_port", json.optString("port").toIntOrNull() ?: 443)
                    .put("uuid", json.optString("id"))
                    .put("security", json.optString("scy", "auto").ifBlank { "auto" })
                    .put("alter_id", json.optString("aid").toIntOrNull() ?: 0)
                val vq = mutableMapOf<String, String>()
                vq["type"] = json.optString("net", "tcp")
                json.optString("host").takeIf { it.isNotBlank() }?.let { vq["host"] = it }
                json.optString("path").takeIf { it.isNotBlank() }?.let { vq["path"] = it }
                if (json.optString("tls") == "tls") {
                    vq["security"] = "tls"
                    json.optString("sni").takeIf { it.isNotBlank() }?.let { vq["sni"] = it }
                }
                tls(vq, server.host)?.let { out.put("tls", it) }
                transport(vq, server.host)?.let { out.put("transport", it) }
            }
            else -> throw IllegalArgumentException("unsupported protocol ${server.protocol}")
        }
        return out
    }
}
