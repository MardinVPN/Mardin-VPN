import SwiftUI
import Network

/// Single non-scrollable home screen like Android 0.7.x:
/// status, timer, upload/download, particle ring + big power button,
/// country pill (flag + name + ping, no IP), compact speed values.
/// Bottom tabs: Home / Servers / Settings. Dark navy + cyan theme.
struct ContentView: View {
    @StateObject private var vpn = VPNManager()
    @AppStorage("lang") private var langRaw = Lang.systemDefault.rawValue
    @AppStorage("selectedCountry") private var selectedCountry = ""
    @State private var countries: [CountryGroup] = []
    @State private var loading = true
    @State private var channelURL = URL(string: AppConstants.fallbackChannelURL)!
    @State private var pings: [String: Int] = [:]
    @State private var showCountryPicker = false
    @State private var showPremium = false
    @State private var showPromo = false
    @State private var toast: String?
    @Environment(\.openURL) private var openURL

    private var lang: Lang { Lang(rawValue: langRaw) ?? .en }
    private var s: Strings { stringsFor(lang) }
    private var selectedGroup: CountryGroup? {
        countries.first { $0.code == selectedCountry } ?? countries.first
    }
    private var accent: Color {
        vpn.isConnected ? Color(red: 0.13, green: 0.83, blue: 0.93) : Color.gray
    }

    var body: some View {
        TabView {
            homeTab
                .tabItem { Label(s.home, systemImage: "house.fill") }
            serversTab
                .tabItem { Label(s.servers, systemImage: "server.rack") }
            settingsTab
                .tabItem { Label(s.settings, systemImage: "gearshape.fill") }
        }
        .tint(Color(red: 0.13, green: 0.83, blue: 0.93))
        .environment(\.layoutDirection, lang.isRTL ? .rightToLeft : .leftToRight)
        .task { await initialLoad() }
        .alert(s.channelPromoTitle, isPresented: $showPromo) {
            Button(s.channelJoin) {
                ChannelPromo.recordJoin()
                openTelegram(channelURL)
            }
            Button(s.later, role: .cancel) {}
        } message: {
            Text(s.channelPromoBody)
        }
        .alert(s.premiumTitle, isPresented: $showPremium) {
            Button(s.ok, role: .cancel) {}
        } message: {
            Text(s.premiumBody)
        }
    }

    // MARK: - Home

    private var homeTab: some View {
        ZStack {
            LinearGradient(
                colors: [Color(red: 0.02, green: 0.05, blue: 0.13),
                         Color(red: 0.03, green: 0.10, blue: 0.22)],
                startPoint: .top, endPoint: .bottom)
                .ignoresSafeArea()
            VStack(spacing: 18) {
                HStack {
                    Text("Mardin")
                        .font(.title2.bold())
                        .foregroundStyle(.white)
                    Spacer()
                    Button {
                        Task { await refresh(showToast: true) }
                    } label: {
                        Image(systemName: "arrow.clockwise.circle.fill")
                            .font(.title2)
                            .foregroundStyle(Color(red: 0.13, green: 0.83, blue: 0.93))
                    }
                }
                Text(statusText)
                    .font(.headline)
                    .foregroundStyle(vpn.isConnected ? accent : .white.opacity(0.7))
                timerText
                    .font(.system(size: 44, weight: .bold, design: .rounded))
                    .monospacedDigit()
                    .foregroundStyle(.white)
                HStack(spacing: 28) {
                    speedItem(icon: "arrow.down", title: s.download,
                              value: formatSpeed(vpn.downloadSpeed))
                    speedItem(icon: "arrow.up", title: s.upload,
                              value: formatSpeed(vpn.uploadSpeed))
                }
                ZStack {
                    ParticleRing(active: vpn.isConnected,
                                 connecting: vpn.isConnecting, color: accent)
                        .frame(width: 280, height: 280)
                    Button(action: toggleConnect) {
                        ZStack {
                            Circle()
                                .fill(vpn.isConnected
                                      ? Color(red: 0.05, green: 0.35, blue: 0.45)
                                      : Color.white.opacity(0.08))
                                .frame(width: 150, height: 150)
                                .overlay(Circle().stroke(accent, lineWidth: 3))
                                .shadow(color: accent.opacity(vpn.isConnected ? 0.8 : 0.2),
                                        radius: 24)
                            Image(systemName: "power")
                                .font(.system(size: 58, weight: .semibold))
                                .foregroundStyle(vpn.isConnected ? .white : accent)
                        }
                    }
                    .buttonStyle(.plain)
                    .disabled(vpn.isBusy && !vpn.isConnecting)
                }
                countryPill
                if let toast {
                    Text(toast).font(.footnote).foregroundStyle(.white.opacity(0.8))
                }
                if let error = vpn.lastError {
                    Text(error).font(.footnote).foregroundStyle(.red.opacity(0.9))
                        .multilineTextAlignment(.center)
                }
                Spacer(minLength: 0)
            }
            .padding(24)
        }
        .sheet(isPresented: $showCountryPicker) { countryPicker }
    }

    private var statusText: String {
        if vpn.isConnecting { return s.connecting }
        return vpn.isConnected ? s.connected : s.disconnected
    }

    private var timerText: Text {
        if let since = vpn.connectedSince, vpn.isConnected {
            return Text(timerInterval: since...Date.distantFuture,
                        countsDown: false, showsHours: true)
        }
        return Text("00:00:00")
    }

    private func speedItem(icon: String, title: String, value: String) -> some View {
        VStack(spacing: 4) {
            Label(title, systemImage: icon)
                .font(.caption)
                .foregroundStyle(.white.opacity(0.65))
            Text(value)
                .font(.callout.bold())
                .monospacedDigit()
                .foregroundStyle(.white)
        }
    }

    private var countryPill: some View {
        Button {
            showCountryPicker = true
        } label: {
            HStack(spacing: 10) {
                if loading {
                    ProgressView().tint(.white)
                    Text(s.loadingCountries)
                } else if let group = selectedGroup {
                    Text(group.flag).font(.title3)
                    Text(countryName(group.code, lang: lang, fallback: group.label))
                        .font(.headline)
                    if group.premium {
                        Image(systemName: "crown.fill").foregroundStyle(.yellow)
                    }
                    if let ping = pings[group.code] {
                        Text("\(ping) ms")
                            .font(.subheadline)
                            .foregroundStyle(.white.opacity(0.75))
                    }
                    Image(systemName: "chevron.up.chevron.down")
                        .font(.caption)
                        .foregroundStyle(.white.opacity(0.6))
                } else {
                    Text(s.noCountries)
                }
            }
            .foregroundStyle(.white)
            .padding(.horizontal, 22)
            .padding(.vertical, 14)
            .background(Color.white.opacity(0.09), in: Capsule())
            .overlay(Capsule().stroke(Color.white.opacity(0.18)))
        }
        .buttonStyle(.plain)
    }

    private var countryPicker: some View {
        NavigationStack {
            List(countries) { group in
                Button {
                    select(group)
                    showCountryPicker = false
                } label: {
                    countryRow(group)
                }
            }
            .navigationTitle(s.chooseCountry)
        }
        .presentationDetents([.medium, .large])
    }

    private func countryRow(_ group: CountryGroup) -> some View {
        HStack(spacing: 12) {
            Text(group.flag).font(.title2)
            VStack(alignment: .leading) {
                Text(countryName(group.code, lang: lang, fallback: group.label))
                Text("\(group.servers.count) \(s.serverCount)")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            Spacer()
            if group.premium {
                Label(s.premium, systemImage: "crown.fill")
                    .font(.caption)
                    .foregroundStyle(.yellow)
            }
            if let ping = pings[group.code] {
                Text("\(ping) ms").font(.subheadline).foregroundStyle(.secondary)
            }
            if group.code == selectedGroup?.code {
                Image(systemName: "checkmark.circle.fill")
                    .foregroundStyle(Color(red: 0.13, green: 0.83, blue: 0.93))
            }
        }
    }

    // MARK: - Servers / Settings

    private var serversTab: some View {
        NavigationStack {
            List(countries) { group in
                Button { select(group) } label: { countryRow(group) }
            }
            .navigationTitle(s.servers)
            .refreshable { await refresh(showToast: false) }
        }
    }

    private var settingsTab: some View {
        NavigationStack {
            Form {
                Section(s.language) {
                    Picker(s.language, selection: $langRaw) {
                        ForEach(Lang.allCases) { option in
                            Text(option.title).tag(option.rawValue)
                        }
                    }
                    .pickerStyle(.segmented)
                }
                Section(s.about) {
                    Text(s.aboutBody)
                    Button {
                        openTelegram(channelURL)
                    } label: {
                        Label(s.telegramChannel, systemImage: "paperplane.fill")
                    }
                    HStack {
                        Text(s.version)
                        Spacer()
                        Text(Bundle.main.infoDictionary?["CFBundleShortVersionString"]
                             as? String ?? "1.0.0")
                            .foregroundStyle(.secondary)
                    }
                }
            }
            .navigationTitle(s.settings)
        }
    }

    // MARK: - Actions

    private func initialLoad() async {
        countries = ConfigSource.loadCached()
        if selectedCountry.isEmpty {
            selectedCountry = countries.first?.code ?? ""
        }
        loading = countries.isEmpty
        channelURL = await ConfigSource.loadChannelURL()
        await refresh(showToast: false)
    }

    private func refresh(showToast: Bool) async {
        let fresh = await ConfigSource.load()
        loading = false
        if !fresh.isEmpty {
            countries = fresh
            if !countries.contains(where: { $0.code == selectedCountry }) {
                selectedCountry = countries.first?.code ?? ""
            }
            if showToast { showToastMessage(s.updated) }
            Task { await pingAll() }
        } else if showToast {
            showToastMessage(s.updateFailed)
        }
    }

    private func showToastMessage(_ message: String) {
        toast = message
        Task {
            try? await Task.sleep(nanoseconds: 2_500_000_000)
            if toast == message { toast = nil }
        }
    }

    private func select(_ group: CountryGroup) {
        if group.premium {
            showPremium = true
            return
        }
        selectedCountry = group.code
    }

    private func toggleConnect() {
        if vpn.isConnected || vpn.isConnecting {
            let wasConnected = vpn.isConnected
            vpn.disconnect()
            // Only a manual disconnect from a live connection prompts.
            if wasConnected, ChannelPromo.shouldShow() {
                Task {
                    try? await Task.sleep(nanoseconds: 650_000_000)
                    showPromo = true
                }
            }
            return
        }
        guard let group = selectedGroup else {
            showToastMessage(s.errNoServers)
            return
        }
        if group.premium {
            showPremium = true
            return
        }
        guard let config = SingBoxConfig.build(servers: group.servers) else {
            showToastMessage(s.errGeneric)
            return
        }
        Task { await vpn.connect(configJSON: config) }
    }

    /// Open the channel directly in the Telegram app when installed.
    private func openTelegram(_ url: URL) {
        if let host = url.host, host == "t.me" {
            let username = url.path.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
            if !username.isEmpty,
               let tgURL = URL(string: "tg://resolve?domain=\(username)") {
                openURL(tgURL) { accepted in
                    if !accepted { openURL(url) }
                }
                return
            }
        }
        openURL(url)
    }

    // MARK: - Ping (TCP connect time; UDP Hysteria2 may show nothing)

    private func pingAll() async {
        for group in countries {
            guard let server = group.servers.first else { continue }
            if let ms = await tcpPing(host: server.host, port: server.port) {
                pings[group.code] = ms
            }
        }
    }

    private func tcpPing(host: String, port: Int) async -> Int? {
        await withCheckedContinuation { continuation in
            let connection = NWConnection(
                host: NWEndpoint.Host(host),
                port: NWEndpoint.Port(rawValue: UInt16(port)) ?? 443,
                using: .tcp)
            let start = Date()
            let lock = NSLock()
            var finished = false
            let finish: (Int?) -> Void = { value in
                lock.lock()
                let alreadyFinished = finished
                finished = true
                lock.unlock()
                guard !alreadyFinished else { return }
                connection.cancel()
                continuation.resume(returning: value)
            }
            connection.stateUpdateHandler = { state in
                switch state {
                case .ready:
                    finish(Int(Date().timeIntervalSince(start) * 1000))
                case .failed, .cancelled:
                    finish(nil)
                default:
                    break
                }
            }
            connection.start(queue: .global(qos: .utility))
            DispatchQueue.global().asyncAfter(deadline: .now() + 3) { finish(nil) }
        }
    }

    private func formatSpeed(_ bytesPerSecond: Int64) -> String {
        let units = ["B/s", "KB/s", "MB/s", "GB/s"]
        var value = Double(bytesPerSecond)
        var unit = 0
        while value >= 1024, unit < units.count - 1 {
            value /= 1024
            unit += 1
        }
        return unit == 0
            ? "\(Int(value)) \(units[unit])"
            : String(format: "%.1f %@", value, units[unit])
    }
}
