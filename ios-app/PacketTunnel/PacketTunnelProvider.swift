import Foundation
import Libbox
import NetworkExtension
import os.log

/// Packet Tunnel extension: runs the sing-box core (libbox) inside the
/// Network Extension, exactly like sing-box-for-apple / v2box do.
/// The app passes the sing-box JSON as the "configContent" start option
/// and also writes it to the App Group so iOS can restart the tunnel
/// on its own (On Demand, reboot, network change).
final class PacketTunnelProvider: NEPacketTunnelProvider {
    private static let logger = Logger(category: "MardinTunnel")

    private var commandServer: LibboxCommandServer?
    private lazy var platformInterface = PlatformInterface(self)

    override func startTunnel(options: [String: NSObject]?) async throws {
        guard let container = AppConstants.sharedContainerURL else {
            throw tunnelError("App Group container unavailable (check entitlements)")
        }
        let basePath = container.path
        let workingPath = container.appendingPathComponent("Working").path
        let tempPath = container.appendingPathComponent("Temp").path
        for path in [workingPath, tempPath] {
            try? FileManager.default.createDirectory(
                atPath: path, withIntermediateDirectories: true)
        }

        let configContent: String
        if let fromOptions = options?["configContent"] as? String, !fromOptions.isEmpty {
            configContent = fromOptions
        } else if let url = AppConstants.sharedConfigURL,
                  let fromFile = try? String(contentsOf: url, encoding: .utf8),
                  !fromFile.isEmpty {
            configContent = fromFile
        } else {
            throw tunnelError("missing sing-box config")
        }

        let setupOptions = LibboxSetupOptions()
        setupOptions.basePath = basePath
        setupOptions.workingPath = workingPath
        setupOptions.tempPath = tempPath
        setupOptions.logMaxLines = 3000
        setupOptions.debug = false
        // iOS kills Network Extensions around ~50 MB; libbox's OOM killer
        // keeps the Go runtime under the limit instead of being jetsammed.
        setupOptions.oomKillerEnabled = true
        var setupError: NSError?
        LibboxSetup(setupOptions, &setupError)
        if let setupError {
            throw tunnelError("libbox setup: \(setupError.localizedDescription)")
        }

        var serverError: NSError?
        commandServer = LibboxNewCommandServer(
            platformInterface, platformInterface, &serverError)
        if let serverError {
            throw tunnelError("command server: \(serverError.localizedDescription)")
        }
        guard let commandServer else {
            throw tunnelError("command server is nil")
        }
        do {
            try commandServer.start()
            try commandServer.startOrReloadService(
                configContent, options: LibboxOverrideOptions())
        } catch {
            throw tunnelError("start service: \(error.localizedDescription)")
        }
        Self.logger.info("Mardin tunnel started")
    }

    override func stopTunnel(with reason: NEProviderStopReason) async {
        stopService()
        if let commandServer {
            try? await Task.sleep(nanoseconds: 100_000_000)
            commandServer.close()
            self.commandServer = nil
        }
    }

    func stopService() {
        try? commandServer?.closeService()
        platformInterface.reset()
    }

    func reloadService() async throws {
        guard let url = AppConstants.sharedConfigURL,
              let config = try? String(contentsOf: url, encoding: .utf8) else {
            throw tunnelError("missing sing-box config for reload")
        }
        reasserting = true
        defer { reasserting = false }
        try commandServer?.startOrReloadService(
            config, options: LibboxOverrideOptions())
    }

    func writeLogMessage(_ message: String) {
        commandServer?.writeMessage(0, message: message)
    }

    private func tunnelError(_ message: String) -> NSError {
        NSError(domain: "ir.mardin.vpn.PacketTunnel", code: -1,
                userInfo: [NSLocalizedDescriptionKey: message])
    }
}

/// Run an async block synchronously (libbox platform callbacks are sync).
func runBlocking<T>(_ block: @escaping () async throws -> T) throws -> T {
    let semaphore = DispatchSemaphore(value: 0)
    var result: Result<T, Error>!
    Task {
        do { result = .success(try await block()) }
        catch { result = .failure(error) }
        semaphore.signal()
    }
    semaphore.wait()
    return try result.get()
}
