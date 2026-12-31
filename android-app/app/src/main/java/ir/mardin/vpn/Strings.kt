package ir.mardin.vpn

enum class Lang(val code: String) { FA("fa"), EN("en"), RU("ru") }

data class Strings(
    val connect: String, val disconnect: String, val connecting: String,
    val connected: String, val disconnected: String, val auto: String,
    val autoHint: String, val chooseCountry: String, val ping: String,
    val speed: String, val usage: String, val country: String,
    val errNoServers: String, val errFetch: String, val errGeneric: String,
    val updating: String, val ai: String, val aiHint: String,
    val download: String, val upload: String, val duration: String,
    val downloaded: String, val uploaded: String, val total: String,
    val tapToChoose: String, val loadingCountries: String, val noCountries: String,
    val updated: String, val updateFailed: String,
    val home: String, val servers: String, val settings: String,
    val favorites: String, val fastest: String, val pingAll: String,
    val speedTest: String, val testing: String, val theme: String,
    val themeLight: String, val themeDark: String, val themeSystem: String,
    val language: String, val about: String, val version: String,
    val selected: String, val speedHint: String, val noPing: String,
    val secureConnection: String, val serverCount: String,
    val apps: String, val appsHint: String, val splitAll: String,
    val splitOnly: String, val splitExcept: String, val searchApps: String,
    val loadingApps: String, val premium: String, val premiumTitle: String,
    val premiumBody: String, val ok: String, val applyNote: String,
    val gaming: String, val gamingHint: String, val yourIp: String,
    val location: String, val liveSpeed: String, val ipLoading: String,
    val aboutBody: String, val telegramChannel: String,
    val sound: String, val soundHint: String,
    val checkUpdate: String, val updateTitle: String, val updateBody: String,
    val updateNow: String, val later: String, val upToDate: String,
    val updateCheckFailed: String, val checkingUpdate: String,
    val refreshTitle: String, val configUpdate: String, val appUpdate: String,
    val configUpdateHint: String, val appUpdateHint: String, val refreshNow: String,
    val noUpdates: String,
    val channelPromoTitle: String, val channelPromoBody: String, val channelJoin: String,
)

fun stringsFor(lang: Lang): Strings = when (lang) {
    Lang.FA -> Strings("اتصال", "قطع اتصال", "در حال اتصال…", "متصل شدی", "متصل نیستی",
        "خودکار", "بهترین سرور", "انتخاب کشور", "پینگ", "سرعت", "حجم مصرفی", "کشور",
        "فعلاً سروری در دسترس نیست. کمی بعد دوباره تلاش کن.",
        "اتصال به سرورها برقرار نشد. اینترنتت رو چک کن و دوباره بزن.",
        "یه مشکلی پیش اومد. دوباره تلاش کن.", "در حال آماده‌سازی…", "هوش مصنوعی", "اتصال با هوش مصنوعی",
        "سرعت دانلود", "سرعت آپلود", "مدت اتصال", "دانلود شده", "آپلود شده", "مجموع مصرف",
        "برای انتخاب کشور بزن", "در حال گرفتن کشورها…", "کشوری پیدا نشد؛ دکمه به‌روزرسانی رو بزن",
        "به‌روز شد", "به‌روزرسانی نشد، اینترنت رو چک کن",
        "خانه", "سرورها", "تنظیمات", "موردعلاقه‌ها", "سریع‌ترین سرور", "تست پینگ همه",
        "تست سرعت", "در حال تست…", "تم", "روشن", "تیره", "سیستم", "زبان", "درباره", "نسخه",
        "انتخاب‌شده", "برای تست سرعت اول وصل شو", "پینگ قابل اندازه‌گیری نیست", "اتصال امن", "سرور",
        "برنامه‌ها", "مشخص کردن وصل شدن برنامه",
        "همه برنامه‌ها", "فقط انتخاب‌شده‌ها از VPN", "همه به‌جز انتخاب‌شده‌ها", "جستجوی برنامه…",
        "در حال گرفتن برنامه‌ها…", "ویژه", "این سرور ویژه است",
        "این سرور سرعت خیلی بالایی داره و برای کاربران ویژه‌ست. به‌زودی می‌تونی فعالش کنی.",
        "باشه", "تغییرات از اتصال بعدی اعمال می‌شن",
        "حالت بازی", "خودکار سرور با کمترین پینگ رو انتخاب می‌کنه",
        "آی‌پی تو", "موقعیت فعلی", "نمودار سرعت زنده", "در حال گرفتن آی‌پی…",
        "اتصال راحت و امن Mardin",
        "کانال تلگرام", "صدای اتصال", "موقع وصل و قطع شدن صدای ملایم پخش بشه",
        "بررسی آپدیت", "آپدیت جدید Mardin", "نسخه جدید برنامه آماده است",
        "دانلود آپدیت", "بعداً", "برنامه به‌روز است", "بررسی آپدیت انجام نشد، اینترنت رو چک کن", "در حال بررسی آپدیت…",
        "به‌روزرسانی‌ها", "آپدیت کانفیگ‌ها", "آپدیت برنامه",
        "نقطه فیروزه‌ای یعنی سرورهای جدید آماده است", "نقطه نارنجی یعنی نسخه جدید برنامه آماده است",
        "به‌روزرسانی کانفیگ‌ها", "همه‌چیز به‌روز است",
        "کانال تلگرام Mardin", "برای اطلاع از اخبار، سرورهای جدید و آپدیت‌ها عضو کانال شوید", "عضویت")
    Lang.EN -> Strings("Connect", "Disconnect", "Connecting…", "Connected", "Not connected",
        "Auto", "Best server", "Choose country", "Ping", "Speed", "Data used", "Country",
        "No servers available right now. Please try again later.",
        "Could not reach the servers. Check your internet and try again.",
        "Something went wrong. Please try again.", "Preparing…", "AI", "AI Connect",
        "Download", "Upload", "Duration", "Downloaded", "Uploaded", "Total used",
        "Tap to choose country", "Loading countries…", "No countries found; tap refresh",
        "Updated", "Update failed, check internet",
        "Home", "Servers", "Settings", "Favorites", "Fastest server", "Ping all",
        "Speed test", "Testing…", "Theme", "Light", "Dark", "System", "Language", "About", "Version",
        "Selected", "Connect first to run a speed test", "Ping not measurable", "Secure connection", "servers",
        "Apps", "Choose which apps connect through the VPN",
        "All apps", "Only selected via VPN", "All except selected", "Search apps…",
        "Loading apps…", "Premium", "This is a premium server",
        "This high-speed server is for premium users. Activation is coming soon.",
        "OK", "Changes apply on next connection",
        "Gaming mode", "Automatically picks the lowest-ping server",
        "Your IP", "Current location", "Live speed graph", "Getting your IP…",
        "Easy and secure connection with Mardin",
        "Telegram channel", "Connection sound", "Play a soft chime when connecting and disconnecting",
        "Check for updates", "New Mardin update", "A new version of the app is ready",
        "Download update", "Later", "The app is up to date", "Update check failed, check your internet", "Checking for updates…",
        "Updates", "Config update", "App update",
        "Cyan dot means new servers are ready", "Orange dot means a new app version is ready",
        "Update configs", "Everything is up to date",
        "Mardin Telegram Channel", "Join the channel for news, new servers and updates", "Join")
    Lang.RU -> Strings("Подключиться", "Отключиться", "Подключение…", "Подключено", "Не подключено",
        "Авто", "Лучший сервер", "Выбрать страну", "Пинг", "Скорость", "Трафик", "Страна",
        "Серверы сейчас недоступны. Попробуйте позже.",
        "Не удалось связаться с серверами. Проверьте интернет и попробуйте снова.",
        "Что-то пошло не так. Попробуйте ещё раз.", "Подготовка…", "ИИ", "Подключение с ИИ",
        "Загрузка", "Отдача", "Время", "Скачано", "Отправлено", "Всего",
        "Нажмите, чтобы выбрать страну", "Загрузка стран…", "Страны не найдены; нажмите обновить",
        "Обновлено", "Не удалось обновить, проверьте интернет",
        "Главная", "Серверы", "Настройки", "Избранное", "Быстрейший сервер", "Пинг всех",
        "Тест скорости", "Тестирование…", "Тема", "Светлая", "Тёмная", "Системная", "Язык", "О приложении", "Версия",
        "Выбран", "Сначала подключитесь для теста скорости", "Пинг не измеряется", "Безопасное подключение", "серверов",
        "Приложения", "Выбор приложений для подключения через VPN",
        "Все приложения", "Только выбранные через VPN", "Все, кроме выбранных", "Поиск приложений…",
        "Загрузка приложений…", "Премиум", "Это премиум-сервер",
        "Этот быстрый сервер для премиум-пользователей. Активация скоро появится.",
        "OK", "Изменения применятся при следующем подключении",
        "Игровой режим", "Автоматически выбирает сервер с наименьшим пингом",
        "Ваш IP", "Текущее местоположение", "График скорости", "Получаем IP…",
        "Лёгкое и безопасное подключение с Mardin",
        "Telegram-канал", "Звук подключения", "Мягкий сигнал при подключении и отключении",
        "Проверить обновления", "Новое обновление Mardin", "Готова новая версия приложения",
        "Скачать обновление", "Позже", "Приложение обновлено", "Не удалось проверить обновления, проверьте интернет", "Проверка обновлений…",
        "Обновления", "Обновление конфигов", "Обновление приложения",
        "Голубая точка — готовы новые серверы", "Оранжевая точка — готова новая версия приложения",
        "Обновить конфиги", "Всё обновлено",
        "Telegram-канал Mardin", "Подпишитесь на канал, чтобы узнавать новости, о новых серверах и обновлениях", "Подписаться")
}

/** Country code -> names in fa/en/ru. */
val COUNTRY_NAMES: Map<String, Triple<String, String, String>> = mapOf(
    "DE" to Triple("آلمان", "Germany", "Германия"),
    "NL" to Triple("هلند", "Netherlands", "Нидерланды"),
    "FI" to Triple("فنلاند", "Finland", "Финляндия"),
    "FR" to Triple("فرانسه", "France", "Франция"),
    "GB" to Triple("انگلستان", "United Kingdom", "Великобритания"),
    "US" to Triple("آمریکا", "United States", "США"),
    "TR" to Triple("ترکیه", "Turkey", "Турция"),
    "AE" to Triple("امارات", "UAE", "ОАЭ"),
    "RU" to Triple("روسیه", "Russia", "Россия"),
    "PL" to Triple("لهستان", "Poland", "Польша"),
    "SE" to Triple("سوئد", "Sweden", "Швеция"),
    "CH" to Triple("سوئیس", "Switzerland", "Швейцария"),
    "AT" to Triple("اتریش", "Austria", "Австрия"),
    "ES" to Triple("اسپانیا", "Spain", "Испания"),
    "IT" to Triple("ایتالیا", "Italy", "Италия"),
    "CA" to Triple("کانادا", "Canada", "Канада"),
    "JP" to Triple("ژاپن", "Japan", "Япония"),
    "SG" to Triple("سنگاپور", "Singapore", "Сингапур"),
    "KR" to Triple("کره جنوبی", "South Korea", "Южная Корея"),
    "IN" to Triple("هند", "India", "Индия"),
    "IR" to Triple("ایران", "Iran", "Иран"),
    "CZ" to Triple("چک", "Czechia", "Чехия"),
    "RO" to Triple("رومانی", "Romania", "Румыния"),
    "BG" to Triple("بلغارستان", "Bulgaria", "Болгария"),
    "UA" to Triple("اوکراین", "Ukraine", "Украина"),
    "KZ" to Triple("قزاقستان", "Kazakhstan", "Казахстан"),
    "AM" to Triple("ارمنستان", "Armenia", "Армения"),
    "GE" to Triple("گرجستان", "Georgia", "Грузия"),
    "AZ" to Triple("آذربایجان", "Azerbaijan", "Азербайджан"),
    "IQ" to Triple("عراق", "Iraq", "Ирак"),
    "QA" to Triple("قطر", "Qatar", "Катар"),
    "OM" to Triple("عمان", "Oman", "Оман"),
    "HK" to Triple("هنگ‌کنگ", "Hong Kong", "Гонконг"),
    "AU" to Triple("استرالیا", "Australia", "Австралия"),
    "BR" to Triple("برزیل", "Brazil", "Бразилия"),
    "NO" to Triple("نروژ", "Norway", "Норвегия"),
    "DK" to Triple("دانمارک", "Denmark", "Дания"),
    "IE" to Triple("ایرلند", "Ireland", "Ирландия"),
    "BE" to Triple("بلژیک", "Belgium", "Бельгия"),
    "LU" to Triple("لوکزامبورگ", "Luxembourg", "Люксембург"),
    "HU" to Triple("مجارستان", "Hungary", "Венгрия"),
    "GR" to Triple("یونان", "Greece", "Греция"),
    "PT" to Triple("پرتغال", "Portugal", "Португалия"),
    "LV" to Triple("لتونی", "Latvia", "Латвия"),
    "LT" to Triple("لیتوانی", "Lithuania", "Литва"),
    "EE" to Triple("استونی", "Estonia", "Эстония"),
    "MD" to Triple("مولداوی", "Moldova", "Молдова"),
    "RS" to Triple("صربستان", "Serbia", "Сербия"),
    "HR" to Triple("کرواسی", "Croatia", "Хорватия"),
    "SK" to Triple("اسلواکی", "Slovakia", "Словакия"),
    "SI" to Triple("اسلوونی", "Slovenia", "Словения"),
    "IS" to Triple("ایسلند", "Iceland", "Исландия"),
    "CY" to Triple("قبرس", "Cyprus", "Кипр"),
    "IL" to Triple("اسرائیل", "Israel", "Израиль"),
    "EG" to Triple("مصر", "Egypt", "Египет"),
    "ZA" to Triple("آفریقای جنوبی", "South Africa", "ЮАР"),
    "MX" to Triple("مکزیک", "Mexico", "Мексика"),
    "AR" to Triple("آرژانتین", "Argentina", "Аргентина"),
    "CL" to Triple("شیلی", "Chile", "Чили"),
    "ID" to Triple("اندونزی", "Indonesia", "Индонезия"),
    "MY" to Triple("مالزی", "Malaysia", "Малайзия"),
    "TH" to Triple("تایلند", "Thailand", "Таиланд"),
    "VN" to Triple("ویتنام", "Vietnam", "Вьетнам"),
    "TW" to Triple("تایوان", "Taiwan", "Тайвань"),
)

fun countryName(code: String, lang: Lang, fallback: String = ""): String {
    val names = COUNTRY_NAMES[code.uppercase()] ?: return fallback.ifBlank { code }
    return when (lang) { Lang.FA -> names.first; Lang.EN -> names.second; Lang.RU -> names.third }
}

fun flagEmoji(code: String): String {
    if (code.length != 2) return ""
    val sb = StringBuilder()
    for (c in code.uppercase()) {
        if (c !in 'A'..'Z') return ""
        sb.appendCodePoint(0x1F1E6 + (c - 'A'))
    }
    return sb.toString()
}

/** Extract ISO code from a flag emoji in [text], or null. */
fun codeFromFlag(text: String): String? {
    val cps = text.codePoints().toArray()
    for (i in 0 until cps.size - 1) {
        val a = cps[i]; val b = cps[i + 1]
        if (a in 0x1F1E6..0x1F1FF && b in 0x1F1E6..0x1F1FF) {
            return "${('A' + (a - 0x1F1E6))}${('A' + (b - 0x1F1E6))}"
        }
    }
    return null
}

/** Find a country by matching fa/en/ru names or a standalone ISO code in [text]. */
fun codeFromName(text: String): String? {
    val lower = text.lowercase()
    for ((code, names) in COUNTRY_NAMES) {
        if (lower.contains(names.first.lowercase()) || lower.contains(names.second.lowercase()) ||
            lower.contains(names.third.lowercase())
        ) return code
    }
    val token = Regex("""(?<![A-Za-z])([A-Za-z]{2})(?![A-Za-z])""").findAll(text)
        .map { it.groupValues[1].uppercase() }.firstOrNull { it in COUNTRY_NAMES }
    return token
}
