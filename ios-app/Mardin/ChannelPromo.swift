import Foundation

/// Channel promo on manual disconnect, same rules as Android/Windows:
/// at most twice a day, at least 6 hours apart; after tapping Join,
/// stay quiet for 7 days.
enum ChannelPromo {
    private static let defaults = UserDefaults.standard
    private static let lastShownKey = "channel_promo_last_shown"
    private static let lastJoinKey = "channel_promo_last_join"
    private static let dayKey = "channel_promo_day"
    private static let countKey = "channel_promo_count_today"

    /// Returns true (and records the showing) if the promo may appear now.
    static func shouldShow(now: Date = Date()) -> Bool {
        let lastJoin = defaults.double(forKey: lastJoinKey)
        if now.timeIntervalSince1970 - lastJoin < 7 * 24 * 3600 { return false }
        let lastShown = defaults.double(forKey: lastShownKey)
        if now.timeIntervalSince1970 - lastShown < 6 * 3600 { return false }
        let today = Calendar.current.ordinality(of: .day, in: .era, for: now) ?? 0
        let storedDay = defaults.integer(forKey: dayKey)
        let countToday = storedDay == today ? defaults.integer(forKey: countKey) : 0
        if countToday >= 2 { return false }
        defaults.set(now.timeIntervalSince1970, forKey: lastShownKey)
        defaults.set(today, forKey: dayKey)
        defaults.set(countToday + 1, forKey: countKey)
        return true
    }

    static func recordJoin() {
        defaults.set(Date().timeIntervalSince1970, forKey: lastJoinKey)
    }
}
