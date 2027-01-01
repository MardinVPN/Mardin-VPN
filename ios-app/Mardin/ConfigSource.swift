import Foundation

/// Silent config source, identical format to Android/Windows:
/// point the URL in AppConstants at a config.txt you host yourself,
/// grouped by country headers
///   # 🇩🇪 آلمان | Germany
///   vless://...
/// Any country added there appears in the app after refresh.
/// Premium marker: ⭐ / 👑 / "premium" / «ویژه» in the header,
/// or a standalone "#premium" line before the header.
enum ConfigSource {

    private static var cacheURL: URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("config-cache.txt")
    }
    private static var aboutCacheURL: URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("about-cache.txt")
    }

    /// Fresh first (primary, then mirror), cache only as offline fallback.
    static func load() async -> [CountryGroup] {
        for candidate in [AppConstants.configURL, AppConstants.configMirrorURL] {
            if let fresh = await fetch(candidate) {
                let groups = parse(fresh)
                if !groups.isEmpty {
                    try? fresh.write(to: cacheURL, atomically: true, encoding: .utf8)
                    return groups
                }
            }
        }
        return loadCached()
    }

    static func loadCached() -> [CountryGroup] {
        guard let cached = try? String(contentsOf: cacheURL, encoding: .utf8),
              !cached.isEmpty else { return [] }
        return parse(cached)
    }

    /// Telegram channel URL from config/about.txt (first non-comment line),
    /// so About and the disconnect promo always point at the same channel.
    static func loadChannelURL() async -> URL {
        for candidate in [AppConstants.aboutURL, AppConstants.aboutMirrorURL] {
            if let fresh = await fetch(candidate), let url = parseAboutURL(fresh) {
                try? fresh.write(to: aboutCacheURL, atomically: true, encoding: .utf8)
                return url
            }
        }
        if let cached = try? String(contentsOf: aboutCacheURL, encoding: .utf8),
           let url = parseAboutURL(cached) {
            return url
        }
        return URL(string: AppConstants.fallbackChannelURL)!
    }

    static func parseAboutURL(_ text: String) -> URL? {
        for line in text.split(separator: "\n") {
            let trimmed = line.trimmingCharacters(in: .whitespaces)
            if trimmed.isEmpty || trimmed.hasPrefix("#") { continue }
            // Only https://t.me/<channel>: a compromised list host
            // cannot point the channel button anywhere else.
            if let url = URL(string: trimmed), url.scheme == "https",
               url.host == "t.me" || url.host == "telegram.me" {
                return url
            }
            return nil
        }
        return nil
    }

    private static func fetch(_ urlString: String) async -> String? {
        // Cache-busting query so CDNs never serve a stale country list.
        guard let url = URL(string: "\(urlString)?t=\(Int(Date().timeIntervalSince1970))")
        else { return nil }
        var request = URLRequest(url: url, timeoutInterval: 8)
        request.cachePolicy = .reloadIgnoringLocalAndRemoteCacheData
        request.setValue("Mardin-iOS/1.0", forHTTPHeaderField: "User-Agent")
        request.setValue("no-cache, no-store", forHTTPHeaderField: "Cache-Control")
        guard let (data, response) = try? await URLSession.shared.data(for: request),
              (response as? HTTPURLResponse)?.statusCode == 200,
              data.count <= 1_000_000 else { return nil }
        return String(data: data, encoding: .utf8)
    }

    static func parse(_ text: String) -> [CountryGroup] {
        var body = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if !body.contains("://"),
           let decoded = Data(base64Encoded: body.filter { !$0.isWhitespace }),
           let decodedText = String(data: decoded, encoding: .utf8) {
            body = decodedText
        }
        var servers: [ServerEntry] = []
        var currentCode = ""
        var currentLabel = ""
        var currentPremium = false
        var pendingPremium = false
        for rawLine in body.split(separator: "\n", omittingEmptySubsequences: false) {
            let line = rawLine.trimmingCharacters(in: .whitespaces)
            if line.isEmpty { continue }
            if line.hasPrefix("#") {
                let header = String(line.drop(while: { $0 == "#" }))
                    .trimmingCharacters(in: .whitespaces)
                if header.lowercased() == "premium" || header == "⭐" || header == "👑" {
                    pendingPremium = true
                    continue
                }
                let headerPremium = pendingPremium || header.contains("⭐")
                    || header.contains("👑")
                    || header.lowercased().contains("premium")
                    || header.contains("ویژه")
                if let code = codeFromFlag(header) ?? codeFromName(header),
                   codeFromFlag(header) != nil || header.contains("|")
                    || countryNames[code].map({
                        header.caseInsensitiveCompare($0.fa) == .orderedSame
                            || header.caseInsensitiveCompare($0.en) == .orderedSame
                            || header.caseInsensitiveCompare($0.ru) == .orderedSame
                    }) == true {
                    currentCode = code
                    currentPremium = headerPremium
                    pendingPremium = false
                    currentLabel = header
                        .replacingOccurrences(of: "⭐", with: "")
                        .replacingOccurrences(of: "👑", with: "")
                        .trimmingCharacters(in: CharacterSet(charactersIn: " |"))
                }
                continue
            }
            if let entry = parseLink(line, groupCode: currentCode,
                                     groupLabel: currentLabel, premium: currentPremium) {
                servers.append(entry)
            }
        }
        return Dictionary(grouping: servers, by: { $0.countryCode })
            .map { code, list in
                CountryGroup(code: code, label: list.first?.countryLabel ?? "", servers: list)
            }
            .sorted { $0.code < $1.code }
    }

    private static func parseLink(_ link: String, groupCode: String,
                                  groupLabel: String, premium: Bool) -> ServerEntry? {
        guard let schemeEnd = link.range(of: "://") else { return nil }
        let scheme = link[..<schemeEnd.lowerBound].lowercased()
        guard ["vless", "vmess", "trojan", "ss", "hysteria2", "hy2"].contains(scheme)
        else { return nil }
        guard let components = URLComponents(string: link) else { return nil }
        var host = components.host ?? ""
        var port = components.port ?? 443
        if scheme == "vmess", host.isEmpty {
            let payload = String(link.dropFirst("vmess://".count))
            if let data = Data(base64Encoded: payload),
               let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                host = json["add"] as? String ?? ""
                port = Int("\(json["port"] ?? "")") ?? 443
            }
        }
        guard !host.isEmpty else { return nil }
        let fragment = components.fragment?.removingPercentEncoding ?? ""
        let code = groupCode.isEmpty
            ? (codeFromFlag(fragment) ?? codeFromName(fragment) ?? "")
            : groupCode
        return ServerEntry(countryCode: code, countryLabel: groupLabel,
                           protocol: scheme, host: host, port: port,
                           raw: link, premium: premium)
    }
}
