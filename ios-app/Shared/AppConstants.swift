import Foundation

/// Shared between the app and the PacketTunnel extension.
/// If you change the bundle IDs in project.yml, change them here too.
enum AppConstants {
    static let appBundleID = "ir.mardin.vpn"
    static let tunnelBundleID = "ir.mardin.vpn.PacketTunnel"
    static let appGroupID = "group.ir.mardin.vpn"

    /// Placeholder addresses in the public code: they do not connect.
    /// Replace them with the address of your own server list (PRIVACY.md).
    static let configURL = "https://example.com/config.txt"
    static let configMirrorURL = "https://example.com/config.txt"
    static let aboutURL = "https://example.com/about.txt"
    static let aboutMirrorURL = "https://example.com/about.txt"
    /// Only used if about.txt cannot be fetched and nothing is cached.
    static let fallbackChannelURL = "https://t.me/MardinVPN_Official"

    /// sing-box JSON written by the app, read by the extension.
    /// Passing it through the App Group (instead of only start options)
    /// also lets iOS restart the tunnel on its own (On Demand / reboot).
    static var sharedContainerURL: URL? {
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: appGroupID)
    }
    static var sharedConfigURL: URL? {
        sharedContainerURL?.appendingPathComponent("sing-box-config.json")
    }
}
