import Foundation
import NetworkExtension

/// Owns the NETunnelProviderManager profile (the iOS "VPN configuration"
/// the user approves once) and the live status / timer / speed state.
@MainActor
final class VPNManager: ObservableObject {
    @Published private(set) var status: NEVPNStatus = .disconnected
    @Published private(set) var connectedSince: Date?
    @Published private(set) var downloadSpeed: Int64 = 0  // bytes/sec
    @Published private(set) var uploadSpeed: Int64 = 0
    @Published private(set) var downloadedTotal: Int64 = 0
    @Published private(set) var uploadedTotal: Int64 = 0
    @Published var lastError: String?

    private var manager: NETunnelProviderManager?
    private var statusObserver: NSObjectProtocol?
    private var statsTask: Task<Void, Never>?
    private var lastTotals: (down: Int64, up: Int64, at: Date)?

    var isConnected: Bool { status == .connected }
    var isConnecting: Bool { status == .connecting || status == .reasserting }
    var isBusy: Bool { isConnecting || status == .disconnecting }

    init() {
        Task { await loadProfile() }
    }

    func loadProfile() async {
        do {
            let managers = try await NETunnelProviderManager.loadAllFromPreferences()
            manager = managers.first { $0.protocolConfiguration is NETunnelProviderProtocol }
            if let manager {
                status = manager.connection.status
                observeStatus(of: manager)
                if isConnected, connectedSince == nil {
                    connectedSince = Date()
                    startStatsPolling()
                }
            }
        } catch {
            lastError = error.localizedDescription
        }
    }

    private func observeStatus(of manager: NETunnelProviderManager) {
        if let statusObserver {
            NotificationCenter.default.removeObserver(statusObserver)
        }
        statusObserver = NotificationCenter.default.addObserver(
            forName: .NEVPNStatusDidChange, object: manager.connection, queue: .main
        ) { [weak self] _ in
            Task { @MainActor in self?.statusChanged() }
        }
    }

    private func statusChanged() {
        guard let manager else { return }
        status = manager.connection.status
        switch status {
        case .connected:
            if connectedSince == nil { connectedSince = Date() }
            startStatsPolling()
        case .disconnected, .invalid:
            connectedSince = nil
            stopStatsPolling()
        default:
            break
        }
    }

    /// Create/update the VPN profile and start the tunnel.
    /// First call triggers the system "Allow VPN configuration" prompt.
    func connect(configJSON: String) async {
        lastError = nil
        // Extension reads this file (also after a system-initiated restart).
        if let url = AppConstants.sharedConfigURL {
            try? configJSON.write(to: url, atomically: true, encoding: .utf8)
        }
        do {
            let manager = try await ensureProfile()
            manager.isEnabled = true
            try await manager.saveToPreferences()
            try await manager.loadFromPreferences()
            try manager.connection.startVPNTunnel(options: [
                "configContent": configJSON as NSString,
            ])
            status = manager.connection.status
        } catch {
            lastError = error.localizedDescription
        }
    }

    func disconnect() {
        manager?.connection.stopVPNTunnel()
    }

    private func ensureProfile() async throws -> NETunnelProviderManager {
        if let manager { return manager }
        let managers = try await NETunnelProviderManager.loadAllFromPreferences()
        if let existing = managers.first(where: {
            ($0.protocolConfiguration as? NETunnelProviderProtocol)?
                .providerBundleIdentifier == AppConstants.tunnelBundleID
        }) {
            manager = existing
            observeStatus(of: existing)
            return existing
        }
        let manager = NETunnelProviderManager()
        let proto = NETunnelProviderProtocol()
        proto.providerBundleIdentifier = AppConstants.tunnelBundleID
        proto.serverAddress = "Mardin"
        // Kill-switch style behaviour: keep traffic in the tunnel.
        proto.includeAllNetworks = true
        proto.excludeLocalNetworks = true
        proto.enforceRoutes = true
        manager.protocolConfiguration = proto
        manager.localizedDescription = "Mardin"
        manager.isEnabled = true
        // Reconnect automatically when the network changes / after reboot.
        let onDemand = NEOnDemandRuleConnect()
        onDemand.interfaceTypeMatch = .any
        manager.onDemandRules = [onDemand]
        manager.isOnDemandEnabled = false  // user turns VPN on manually
        try await manager.saveToPreferences()
        try await manager.loadFromPreferences()
        self.manager = manager
        observeStatus(of: manager)
        return manager
    }

    // MARK: - Live speed via sing-box Clash API (127.0.0.1:9090, local only)

    private func startStatsPolling() {
        guard statsTask == nil else { return }
        lastTotals = nil
        statsTask = Task { [weak self] in
            while !Task.isCancelled {
                await self?.pollStatsOnce()
                try? await Task.sleep(nanoseconds: 1_000_000_000)
            }
        }
    }

    private func stopStatsPolling() {
        statsTask?.cancel()
        statsTask = nil
        downloadSpeed = 0
        uploadSpeed = 0
        lastTotals = nil
    }

    private func pollStatsOnce() async {
        guard let url = URL(string: "http://127.0.0.1:9090/connections") else { return }
        var request = URLRequest(url: url, timeoutInterval: 2)
        request.cachePolicy = .reloadIgnoringLocalAndRemoteCacheData
        guard let (data, _) = try? await URLSession.shared.data(for: request),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any]
        else { return }
        let down = (json["downloadTotal"] as? NSNumber)?.int64Value ?? 0
        let up = (json["uploadTotal"] as? NSNumber)?.int64Value ?? 0
        let now = Date()
        if let last = lastTotals {
            let elapsed = max(now.timeIntervalSince(last.at), 0.001)
            downloadSpeed = max(0, Int64(Double(down - last.down) / elapsed))
            uploadSpeed = max(0, Int64(Double(up - last.up) / elapsed))
        }
        downloadedTotal = down
        uploadedTotal = up
        lastTotals = (down, up, now)
    }
}
