import Foundation

enum Lang: String, CaseIterable, Identifiable {
    case fa, en, ru
    var id: String { rawValue }
    var title: String {
        switch self {
        case .fa: return "فارسی"
        case .en: return "English"
        case .ru: return "Русский"
        }
    }
    var isRTL: Bool { self == .fa }
    static var systemDefault: Lang {
        let code = Locale.preferredLanguages.first?.prefix(2).lowercased() ?? "en"
        return Lang(rawValue: String(code)) ?? .en
    }
}

/// Same wording as Android (Strings.kt), trimmed to what iOS shows.
struct Strings {
    let connect, disconnect, connecting, connected, disconnected: String
    let chooseCountry, ping, download, upload, duration: String
    let loadingCountries, noCountries, updated, updateFailed: String
    let home, servers, settings, language, about, version: String
    let premium, premiumTitle, premiumBody, ok, later: String
    let aboutBody, telegramChannel: String
    let channelPromoTitle, channelPromoBody, channelJoin: String
    let errNoServers, errGeneric, serverCount, selected: String
}

func stringsFor(_ lang: Lang) -> Strings {
    switch lang {
    case .fa:
        return Strings(
            connect: "اتصال", disconnect: "قطع اتصال", connecting: "در حال اتصال…",
            connected: "متصل شدی", disconnected: "متصل نیستی",
            chooseCountry: "انتخاب کشور", ping: "پینگ", download: "سرعت دانلود",
            upload: "سرعت آپلود", duration: "مدت اتصال",
            loadingCountries: "در حال گرفتن کشورها…",
            noCountries: "کشوری پیدا نشد؛ دکمه به‌روزرسانی رو بزن",
            updated: "به‌روز شد", updateFailed: "به‌روزرسانی نشد، اینترنت رو چک کن",
            home: "خانه", servers: "سرورها", settings: "تنظیمات", language: "زبان",
            about: "درباره", version: "نسخه",
            premium: "ویژه", premiumTitle: "این سرور ویژه است",
            premiumBody: "این سرور سرعت خیلی بالایی داره و برای کاربران ویژه‌ست. به‌زودی می‌تونی فعالش کنی.",
            ok: "باشه", later: "بعداً",
            aboutBody: "اتصال راحت و امن Mardin", telegramChannel: "کانال تلگرام",
            channelPromoTitle: "کانال تلگرام Mardin",
            channelPromoBody: "برای اطلاع از اخبار، سرورهای جدید و آپدیت‌ها عضو کانال شوید",
            channelJoin: "عضویت",
            errNoServers: "فعلاً سروری در دسترس نیست. کمی بعد دوباره تلاش کن.",
            errGeneric: "یه مشکلی پیش اومد. دوباره تلاش کن.",
            serverCount: "سرور", selected: "انتخاب‌شده")
    case .en:
        return Strings(
            connect: "Connect", disconnect: "Disconnect", connecting: "Connecting…",
            connected: "Connected", disconnected: "Not connected",
            chooseCountry: "Choose country", ping: "Ping", download: "Download",
            upload: "Upload", duration: "Duration",
            loadingCountries: "Loading countries…",
            noCountries: "No countries found; tap refresh",
            updated: "Updated", updateFailed: "Update failed, check internet",
            home: "Home", servers: "Servers", settings: "Settings", language: "Language",
            about: "About", version: "Version",
            premium: "Premium", premiumTitle: "This is a premium server",
            premiumBody: "This high-speed server is for premium users. Activation is coming soon.",
            ok: "OK", later: "Later",
            aboutBody: "Easy and secure connection with Mardin", telegramChannel: "Telegram channel",
            channelPromoTitle: "Mardin Telegram Channel",
            channelPromoBody: "Join the channel for news, new servers and updates",
            channelJoin: "Join",
            errNoServers: "No servers available right now. Please try again later.",
            errGeneric: "Something went wrong. Please try again.",
            serverCount: "servers", selected: "Selected")
    case .ru:
        return Strings(
            connect: "Подключиться", disconnect: "Отключиться", connecting: "Подключение…",
            connected: "Подключено", disconnected: "Не подключено",
            chooseCountry: "Выбрать страну", ping: "Пинг", download: "Загрузка",
            upload: "Отдача", duration: "Время",
            loadingCountries: "Загрузка стран…",
            noCountries: "Страны не найдены; нажмите обновить",
            updated: "Обновлено", updateFailed: "Не удалось обновить, проверьте интернет",
            home: "Главная", servers: "Серверы", settings: "Настройки", language: "Язык",
            about: "О приложении", version: "Версия",
            premium: "Премиум", premiumTitle: "Это премиум-сервер",
            premiumBody: "Этот быстрый сервер для премиум-пользователей. Активация скоро появится.",
            ok: "OK", later: "Позже",
            aboutBody: "Лёгкое и безопасное подключение с Mardin", telegramChannel: "Telegram-канал",
            channelPromoTitle: "Telegram-канал Mardin",
            channelPromoBody: "Подпишитесь на канал, чтобы узнавать новости, о новых серверах и обновлениях",
            channelJoin: "Подписаться",
            errNoServers: "Серверы сейчас недоступны. Попробуйте позже.",
            errGeneric: "Что-то пошло не так. Попробуйте ещё раз.",
            serverCount: "серверов", selected: "Выбран")
    }
}
