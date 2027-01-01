import Foundation

/// Builds a sing-box JSON config from share links.
/// Network notes (see PRIVACY.md): DNS uses Cloudflare DoH (1.1.1.1)
/// through the tunnel, the core urltests generate_204 through the
/// tunnel, and clash_api listens on 127.0.0.1 only for live speed.
/// A share link with allowInsecure=1/insecure=1 is rejected; TLS
/// verification for that server only.
/// Direct port of Android SingBoxConfig.kt (same protocols/transports),
/// with iOS TUN settings: the PacketTunnel extension applies the actual
/// NEPacketTunnelNetworkSettings from libbox's TunOptions in openTun.
enum SingBoxConfig {

    static func build(servers: [ServerEntry]) -> String? {
        var outbounds: [[String: Any]] = []
        var tags: [String] = []
        for (index, server) in servers.enumerated() {
            guard let outbound = outbound(server, tag: "proxy-\(index)") else { continue }
            outbounds.append(outbound)
            tags.append("proxy-\(index)")
        }
        guard !tags.isEmpty else { return nil }
        let finalTag: String
        if tags.count > 1 {
            outbounds.append([
                "type": "urltest", "tag": "auto", "outbounds": tags,
                "url": "https://www.gstatic.com/generate_204",
                "interval": "3m", "tolerance": 50,
            ])
            finalTag = "auto"
        } else {
            finalTag = tags[0]
        }
        outbounds.append(["type": "direct", "tag": "direct"])

        let config: [String: Any] = [
            "log": ["level": "warn", "timestamp": true],
            "dns": [
                "servers": [
                    ["type": "https", "tag": "remote", "server": "1.1.1.1",
                     "detour": finalTag, "tls": ["server_name": "cloudflare-dns.com"]],
                    ["type": "local", "tag": "local"],
                ],
                "final": "remote",
                "strategy": "prefer_ipv4",
            ],
            "inbounds": [[
                "type": "tun", "tag": "tun-in",
                "address": ["172.19.0.1/30", "fdfe:dcba:9876::1/126"],
                "mtu": 4064,
                "auto_route": true,
                "strict_route": true,
                "stack": "gvisor",
            ]],
            "outbounds": outbounds,
            "route": [
                "rules": [
                    ["action": "sniff"],
                    ["protocol": "dns", "action": "hijack-dns"],
                    ["ip_is_private": true, "outbound": "direct"],
                ],
                "final": finalTag,
                "auto_detect_interface": true,
                "default_domain_resolver": "local",
            ],
            "experimental": [
                "cache_file": ["enabled": true],
                // Local-only stats endpoint the app polls for live speed.
                // Requires libbox built with the with_clash_api tag
                // (scripts/build-libbox.sh includes it).
                "clash_api": ["external_controller": "127.0.0.1:9090"],
            ],
        ]
        guard let data = try? JSONSerialization.data(withJSONObject: config),
              let text = String(data: data, encoding: .utf8) else { return nil }
        return text
    }

    private static func query(_ components: URLComponents) -> [String: String] {
        var result: [String: String] = [:]
        for item in components.queryItems ?? [] {
            result[item.name] = item.value ?? ""
        }
        return result
    }

    private static func tls(_ q: [String: String], host: String) -> [String: Any]? {
        guard let security = q["security"], security != "none" else { return nil }
        var tls: [String: Any] = [
            "enabled": true,
            "server_name": q["sni"] ?? q["peer"] ?? host,
        ]
        if let fp = q["fp"] {
            tls["utls"] = ["enabled": true, "fingerprint": fp]
        }
        if security == "reality" {
            tls["reality"] = [
                "enabled": true,
                "public_key": q["pbk"] ?? "",
                "short_id": q["sid"] ?? "",
            ]
        }
        if let alpn = q["alpn"] {
            tls["alpn"] = alpn.split(separator: ",").map(String.init)
        }
        return tls
    }

    private static func transport(_ q: [String: String], host: String) -> [String: Any]?? {
        // Outer nil = unsupported transport (drop server); inner nil = plain TCP.
        switch q["type"] ?? "tcp" {
        case "tcp", "raw", "none":
            return .some(nil)
        case "ws":
            return ["type": "ws", "path": q["path"] ?? "/",
                    "headers": ["Host": q["host"] ?? host]]
        case "grpc":
            return ["type": "grpc",
                    "service_name": q["serviceName"] ?? (q["path"] ?? "").trimmingCharacters(in: CharacterSet(charactersIn: "/"))]
        case "httpupgrade":
            return ["type": "httpupgrade", "host": q["host"] ?? host, "path": q["path"] ?? "/"]
        case "http", "h2":
            return ["type": "http", "host": [q["host"] ?? host], "path": q["path"] ?? "/"]
        case "quic":
            return ["type": "quic"]
        default:
            return nil
        }
    }

    private static func base64URLDecode(_ text: String) -> String? {
        var padded = text.replacingOccurrences(of: "-", with: "+")
            .replacingOccurrences(of: "_", with: "/")
        while padded.count % 4 != 0 { padded += "=" }
        guard let data = Data(base64Encoded: padded) else { return nil }
        return String(data: data, encoding: .utf8)
    }

    private static func outbound(_ server: ServerEntry, tag: String) -> [String: Any]? {
        guard let components = URLComponents(string: server.raw) else { return nil }
        let q = query(components)
        // Rejected outright: TLS verification is never disabled.
        if q["allowInsecure"] == "1" || q["insecure"] == "1" { return nil }
        var out: [String: Any] = [
            "tag": tag, "server": server.host, "server_port": server.port,
        ]
        let userInfo = components.user?.removingPercentEncoding ?? components.user ?? ""
        switch server.protocol {
        case "vless":
            out["type"] = "vless"
            out["uuid"] = userInfo
            if let flow = q["flow"], !flow.isEmpty { out["flow"] = flow }
            if let tls = tls(q, host: server.host) { out["tls"] = tls }
            guard let transport = transport(q, host: server.host) else { return nil }
            if let transport { out["transport"] = transport }
        case "trojan":
            out["type"] = "trojan"
            out["password"] = userInfo
            var tq = q
            if tq["security"] == nil { tq["security"] = "tls" }
            if let tls = tls(tq, host: server.host) { out["tls"] = tls }
            guard let transport = transport(q, host: server.host) else { return nil }
            if let transport { out["transport"] = transport }
        case "ss":
            var credentials = userInfo
            if !credentials.contains(":") {
                guard let decoded = base64URLDecode(credentials) else { return nil }
                credentials = decoded
            }
            out["type"] = "shadowsocks"
            out["method"] = String(credentials.split(separator: ":", maxSplits: 1).first ?? "")
            out["password"] = credentials.contains(":")
                ? String(credentials.drop(while: { $0 != ":" }).dropFirst()) : ""
            if let plugin = q["plugin"] {
                let parts = plugin.split(separator: ";").map(String.init)
                out["plugin"] = parts.first ?? ""
                if parts.count > 1 {
                    out["plugin_opts"] = parts.dropFirst().joined(separator: ";")
                }
            }
        case "hysteria2", "hy2":
            out["type"] = "hysteria2"
            out["password"] = userInfo
            if let up = q["up"], let value = Int(up) { out["up_mbps"] = value }
            if let down = q["down"], let value = Int(down) { out["down_mbps"] = value }
            if let mport = q["mport"] {
                out["server_ports"] = mport.split(separator: ",")
                    .map { $0.trimmingCharacters(in: .whitespaces) }
            }
            if let obfs = q["obfs"], !obfs.isEmpty {
                out["obfs"] = ["type": obfs, "password": q["obfs-password"] ?? ""]
            }
            var tq = q
            tq["security"] = "tls"
            if var tls = tls(tq, host: server.host) {
                tls["alpn"] = ["h3"]
                out["tls"] = tls
            }
        case "vmess":
            let payload = String(server.raw.dropFirst("vmess://".count))
            guard let data = Data(base64Encoded: payload),
                  let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
            else { return nil }
            out["type"] = "vmess"
            out["server"] = json["add"] as? String ?? server.host
            out["server_port"] = Int("\(json["port"] ?? "")") ?? 443
            out["uuid"] = json["id"] as? String ?? ""
            let security = json["scy"] as? String ?? "auto"
            out["security"] = security.isEmpty ? "auto" : security
            out["alter_id"] = Int("\(json["aid"] ?? "")") ?? 0
            var vq: [String: String] = ["type": json["net"] as? String ?? "tcp"]
            if let host = json["host"] as? String, !host.isEmpty { vq["host"] = host }
            if let path = json["path"] as? String, !path.isEmpty { vq["path"] = path }
            if json["tls"] as? String == "tls" {
                vq["security"] = "tls"
                if let sni = json["sni"] as? String, !sni.isEmpty { vq["sni"] = sni }
            }
            if let tls = tls(vq, host: server.host) { out["tls"] = tls }
            guard let transport = transport(vq, host: server.host) else { return nil }
            if let transport { out["transport"] = transport }
        default:
            return nil
        }
        return out
    }
}
