import Foundation
import Libbox
import Network
import NetworkExtension
import UserNotifications

/// Bridge between libbox (Go core) and Apple's NetworkExtension APIs.
/// Implements the platform interface libbox requires on iOS: openTun
/// (apply NEPacketTunnelNetworkSettings, hand back the utun fd),
/// default-interface monitoring, DNS cache clearing, Wi-Fi state,
/// notifications, and honest "not supported" answers for the
/// desktop/SSH/bridge features that do not exist on iOS.
///
/// NOTE: method set matches current sing-box libbox (1.14.x, as used by
/// sing-box-for-apple). If you build libbox from a different sing-box
/// version and the compiler reports missing/extra protocol methods,
/// adjust this file to that version's LibboxPlatformInterfaceProtocol.
final class PlatformInterface: NSObject,
    LibboxPlatformInterfaceProtocol, LibboxCommandServerHandlerProtocol {

    private weak var tunnel: PacketTunnelProvider?
    private var networkSettings: NEPacketTunnelNetworkSettings?
    private var pathMonitor: NWPathMonitor?
    private var lastNetworkPath: String?

    init(_ tunnel: PacketTunnelProvider) {
        self.tunnel = tunnel
    }

    func reset() {
        networkSettings = nil
        pathMonitor?.cancel()
        pathMonitor = nil
        lastNetworkPath = nil
    }

    private func unsupported(_ what: String) -> NSError {
        NSError(domain: "MardinPlatformInterface", code: -1,
                userInfo: [NSLocalizedDescriptionKey: "\(what) is not supported on iOS"])
    }

    // MARK: - TUN

    func openTun(_ options: LibboxTunOptionsProtocol?,
                 ret0_: UnsafeMutablePointer<Int32>?) throws {
        guard let options, let ret0_ else { throw unsupported("openTun(nil)") }
        guard let tunnel else { throw unsupported("openTun(no tunnel)") }
        try runBlocking { [self] in
            let settings = NEPacketTunnelNetworkSettings(tunnelRemoteAddress: "127.0.0.1")
            if options.getAutoRoute() {
                settings.mtu = NSNumber(value: options.getMTU())

                if options.getDNSMode()?.value != LibboxDNSModeDisabled {
                    let iterator = try options.getDNSServerAddress()
                    var dnsServers: [String] = []
                    while iterator.hasNext() { dnsServers.append(iterator.next()) }
                    if !dnsServers.isEmpty {
                        settings.dnsSettings = NEDNSSettings(servers: dnsServers)
                    }
                }

                var ipv4Addresses: [String] = []
                var ipv4Masks: [String] = []
                let ipv4Iterator = options.getInet4Address()!
                while ipv4Iterator.hasNext() {
                    let prefix = ipv4Iterator.next()!
                    ipv4Addresses.append(prefix.address())
                    ipv4Masks.append(prefix.mask())
                }
                if !ipv4Addresses.isEmpty {
                    let ipv4 = NEIPv4Settings(addresses: ipv4Addresses,
                                              subnetMasks: ipv4Masks)
                    var included: [NEIPv4Route] = []
                    let routeIterator = options.getInet4RouteAddress()!
                    while routeIterator.hasNext() {
                        let prefix = routeIterator.next()!
                        included.append(NEIPv4Route(
                            destinationAddress: prefix.address(),
                            subnetMask: prefix.mask()))
                    }
                    ipv4.includedRoutes = included.isEmpty ? [NEIPv4Route.default()] : included
                    var excluded: [NEIPv4Route] = []
                    let excludeIterator = options.getInet4RouteExcludeAddress()!
                    while excludeIterator.hasNext() {
                        let prefix = excludeIterator.next()!
                        excluded.append(NEIPv4Route(
                            destinationAddress: prefix.address(),
                            subnetMask: prefix.mask()))
                    }
                    ipv4.excludedRoutes = excluded
                    settings.ipv4Settings = ipv4
                }

                var ipv6Addresses: [String] = []
                var ipv6Prefixes: [NSNumber] = []
                let ipv6Iterator = options.getInet6Address()!
                while ipv6Iterator.hasNext() {
                    let prefix = ipv6Iterator.next()!
                    ipv6Addresses.append(prefix.address())
                    ipv6Prefixes.append(NSNumber(value: prefix.prefix()))
                }
                if !ipv6Addresses.isEmpty {
                    let ipv6 = NEIPv6Settings(addresses: ipv6Addresses,
                                              networkPrefixLengths: ipv6Prefixes)
                    var included: [NEIPv6Route] = []
                    let routeIterator = options.getInet6RouteAddress()!
                    while routeIterator.hasNext() {
                        let prefix = routeIterator.next()!
                        included.append(NEIPv6Route(
                            destinationAddress: prefix.address(),
                            networkPrefixLength: NSNumber(value: prefix.prefix())))
                    }
                    ipv6.includedRoutes = included.isEmpty ? [NEIPv6Route.default()] : included
                    var excluded: [NEIPv6Route] = []
                    let excludeIterator = options.getInet6RouteExcludeAddress()!
                    while excludeIterator.hasNext() {
                        let prefix = excludeIterator.next()!
                        excluded.append(NEIPv6Route(
                            destinationAddress: prefix.address(),
                            networkPrefixLength: NSNumber(value: prefix.prefix())))
                    }
                    ipv6.excludedRoutes = excluded
                    settings.ipv6Settings = ipv6
                }
            }

            if options.isHTTPProxyEnabled() {
                let proxy = NEProxySettings()
                let server = NEProxyServer(
                    address: options.getHTTPProxyServer(),
                    port: Int(options.getHTTPProxyServerPort()))
                proxy.httpServer = server
                proxy.httpsServer = server
                proxy.httpEnabled = true
                proxy.httpsEnabled = true
                var bypass: [String] = []
                let bypassIterator = options.getHTTPProxyBypassDomain()!
                while bypassIterator.hasNext() { bypass.append(bypassIterator.next()) }
                if !bypass.isEmpty { proxy.exceptionList = bypass }
                var match: [String] = []
                let matchIterator = options.getHTTPProxyMatchDomain()!
                while matchIterator.hasNext() { match.append(matchIterator.next()) }
                if !match.isEmpty { proxy.matchDomains = match }
                settings.proxySettings = proxy
            }

            networkSettings = settings
            try await tunnel.setTunnelNetworkSettings(settings)

            if let fd = tunnel.packetFlow.value(forKeyPath: "socket.fileDescriptor") as? Int32 {
                ret0_.pointee = fd
                return
            }
            let fd = LibboxGetTunnelFileDescriptor()
            if fd != -1 {
                ret0_.pointee = fd
            } else {
                throw NSError(domain: "MardinPlatformInterface", code: 0,
                              userInfo: [NSLocalizedDescriptionKey: "Missing tunnel file descriptor"])
            }
        }
    }

    func usePlatformAutoDetectControl() -> Bool { false }
    func autoDetectControl(_: Int32) throws {}

    func findConnectionOwner(_ ipProtocol: Int32, sourceAddress: String?,
                             sourcePort: Int32, destinationAddress: String?,
                             destinationPort: Int32) throws -> LibboxConnectionOwner {
        throw unsupported("findConnectionOwner")
    }

    func useProcFS() -> Bool { false }

    func writeLog(_ message: String?) {
        guard let message else { return }
        tunnel?.writeLogMessage(message)
    }

    // MARK: - Default interface monitoring

    func startDefaultInterfaceMonitor(
        _ listener: LibboxInterfaceUpdateListenerProtocol?) throws {
        guard let listener else { return }
        let monitor = NWPathMonitor()
        pathMonitor = monitor
        let semaphore = DispatchSemaphore(value: 0)
        monitor.pathUpdateHandler = { [weak self] path in
            self?.onUpdateDefaultInterface(listener, path)
            semaphore.signal()
            monitor.pathUpdateHandler = { [weak self] path in
                self?.onUpdateDefaultInterface(listener, path)
            }
        }
        monitor.start(queue: .global())
        semaphore.wait()
    }

    private func onUpdateDefaultInterface(
        _ listener: LibboxInterfaceUpdateListenerProtocol, _ path: NWPath) {
        let description = path.availableInterfaces
            .map { "\($0.name)#\($0.index)/\($0.type)" }
            .joined(separator: ",")
        listener.updateNetworkPath(description)
        if description == lastNetworkPath { return }
        lastNetworkPath = description
        guard path.status != .unsatisfied,
              let first = path.availableInterfaces.first else {
            listener.updateDefaultInterface("", interfaceIndex: -1,
                                            isExpensive: false, isConstrained: false)
            return
        }
        listener.updateDefaultInterface(
            first.name, interfaceIndex: Int32(first.index),
            isExpensive: path.isExpensive, isConstrained: path.isConstrained)
    }

    func closeDefaultInterfaceMonitor(
        _: LibboxInterfaceUpdateListenerProtocol?) throws {
        pathMonitor?.cancel()
        pathMonitor = nil
        lastNetworkPath = nil
    }

    func getInterfaces() throws -> LibboxNetworkInterfaceIteratorProtocol {
        guard let pathMonitor else { throw unsupported("getInterfaces before monitor") }
        let path = pathMonitor.currentPath
        guard path.status != .unsatisfied else {
            return NetworkInterfaceArray([])
        }
        let interfaces = path.availableInterfaces.map { iface -> LibboxNetworkInterface in
            let result = LibboxNetworkInterface()
            result.name = iface.name
            result.index = Int32(iface.index)
            switch iface.type {
            case .wifi: result.type = LibboxInterfaceTypeWIFI
            case .cellular: result.type = LibboxInterfaceTypeCellular
            case .wiredEthernet: result.type = LibboxInterfaceTypeEthernet
            default: result.type = LibboxInterfaceTypeOther
            }
            return result
        }
        return NetworkInterfaceArray(interfaces)
    }

    func underNetworkExtension() -> Bool { true }
    func includeAllNetworks() -> Bool {
        tunnel?.protocolConfiguration.includeAllNetworks ?? false
    }

    func clearDNSCache() {
        guard let networkSettings, let tunnel else { return }
        try? runBlocking {
            tunnel.reasserting = true
            defer { tunnel.reasserting = false }
            await withCheckedContinuation { continuation in
                tunnel.setTunnelNetworkSettings(nil) { _ in continuation.resume() }
            }
            await withCheckedContinuation { continuation in
                tunnel.setTunnelNetworkSettings(networkSettings) { _ in
                    continuation.resume()
                }
            }
        }
    }

    func readWIFIState() -> LibboxWIFIState? {
        guard let network = try? runBlocking({ await NEHotspotNetwork.fetchCurrent() })
        else { return nil }
        return LibboxWIFIState(network.ssid, wifiBSSID: network.bssid)
    }

    func readWIFISSID() -> String? {
        guard let ssid = try? runBlocking({ await NEHotspotNetwork.fetchCurrent()?.ssid })
        else { return nil }
        return ssid
    }

    // MARK: - Command server handler

    func serviceStop() throws {
        tunnel?.stopService()
    }

    func serviceReload() throws {
        guard let tunnel else { throw unsupported("serviceReload") }
        try runBlocking { try await tunnel.reloadService() }
    }

    func getSystemProxyStatus() throws -> LibboxSystemProxyStatus {
        let status = LibboxSystemProxyStatus()
        if let proxy = networkSettings?.proxySettings, proxy.httpServer != nil {
            status.available = true
            status.enabled = proxy.httpEnabled
        }
        return status
    }

    func setSystemProxyEnabled(_ isEnabled: Bool) throws {
        guard let networkSettings, let tunnel,
              let proxy = networkSettings.proxySettings,
              proxy.httpServer != nil else { return }
        proxy.httpEnabled = isEnabled
        proxy.httpsEnabled = isEnabled
        networkSettings.proxySettings = proxy
        try runBlocking {
            try await tunnel.setTunnelNetworkSettings(networkSettings)
        }
    }

    func triggerNativeCrash() throws {
        DispatchQueue.global().asyncAfter(deadline: .now() + .milliseconds(200)) {
            fatalError("debug native crash")
        }
    }

    func writeDebugMessage(_ message: String?) {}

    func send(_ notification: LibboxNotification?) throws {
        guard let notification else { return }
        let content = UNMutableNotificationContent()
        content.title = notification.title
        content.subtitle = notification.subtitle
        content.body = notification.body
        if !notification.openURL.isEmpty {
            content.userInfo["OPEN_URL"] = notification.openURL
        }
        let request = UNNotificationRequest(
            identifier: notification.identifier, content: content, trigger: nil)
        try runBlocking {
            let center = UNUserNotificationCenter.current()
            _ = try? await center.requestAuthorization(options: [.alert])
            try await center.add(request)
        }
    }

    func cancelNotification(_ identifier: String?, typeID _: Int32) throws {
        guard let identifier else { return }
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: [identifier])
        center.removeDeliveredNotifications(withIdentifiers: [identifier])
    }

    // MARK: - Desktop-only features: honestly unsupported on iOS

    func connectSSHAgent(_ ret0_: UnsafeMutablePointer<Int32>?) throws {
        throw unsupported("SSH agent")
    }
    func startNeighborMonitor(_ listener: LibboxNeighborUpdateListenerProtocol?) throws {}
    func closeNeighborMonitor(_: LibboxNeighborUpdateListenerProtocol?) throws {}
    func localDNSTransport() -> (any LibboxLocalDNSTransportProtocol)? { nil }
    func systemCertificates() -> (any LibboxStringIteratorProtocol)? { nil }
    func usePlatformShell() -> Bool { false }
    func checkPlatformShell() throws { throw unsupported("platform shell") }
    func openShellSession(_ user: LibboxPlatformUser?, command: String?,
                          environ: (any LibboxStringIteratorProtocol)?, term: String?,
                          rows: Int32, cols: Int32) throws -> any LibboxShellSessionProtocol {
        throw unsupported("shell session")
    }
    func readSystemSSHHostKey(_ error: NSErrorPointer) -> String {
        error?.pointee = unsupported("SSH host key")
        return ""
    }
    func lookupSFTPServer(_ error: NSErrorPointer) -> String {
        error?.pointee = unsupported("SFTP server")
        return ""
    }
    func tailscaleHostname() -> String { "Mardin" }
    func usePlatformBridge() -> Bool { false }
    func createBridge(_ options: LibboxBridgeOptions?) throws -> any LibboxBridgeSessionProtocol {
        throw unsupported("bridge")
    }
    func usePlatformAutoRedirect() -> Bool { false }
    func createAutoRedirect(
        _: Data?, handler _: (any LibboxAutoRedirectHandlerProtocol)?
    ) throws -> any LibboxAutoRedirectSessionProtocol {
        throw unsupported("auto redirect")
    }
    func lookupUser(_ username: String?) throws -> LibboxPlatformUser {
        throw unsupported("lookupUser")
    }
}

private final class NetworkInterfaceArray: NSObject,
    LibboxNetworkInterfaceIteratorProtocol {
    private var iterator: IndexingIterator<[LibboxNetworkInterface]>
    private var nextValue: LibboxNetworkInterface?

    init(_ array: [LibboxNetworkInterface]) {
        iterator = array.makeIterator()
    }
    func hasNext() -> Bool {
        nextValue = iterator.next()
        return nextValue != nil
    }
    func next() -> LibboxNetworkInterface? { nextValue }
}
