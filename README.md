# Mardin VPN — اتصال راحت و امن

به دنیای Mardin خوش آمدید؛ جایی که اتصال امن، سریع و بدون دردسر، فقط با یک کلیک ممکن است.

Mardin یک برنامه VPN مدرن و سبک برای اندروید، ویندوز و آیفون است که با هدف ساده‌کردن اتصال امن برای همه ساخته شده. هر کسی با سرورهای خارجی خودش وصل می‌شود: فهرست سرورهایتان را یک بار در یک فایل ساده می‌گذارید و آدرسش را در برنامه قرار می‌دهید؛ بعد از آن دیگر خبری از وارد کردن کانفیگ و تنظیمات پیچیده نیست و فقط کشور موردنظرتان را انتخاب می‌کنید و وصل می‌شوید.

## چرا Mardin؟

- **اتصال با یک کلیک:** سریع، ساده و بدون تنظیمات اضافه
- **سرعت و پایداری:** اتصال پایدار برای وب‌گردی، پیام‌رسان‌ها، ویدیو و بازی
- **حالت بازی:** انتخاب خودکار سریع‌ترین سرور برای کمترین پینگ
- **نمایش زنده اتصال:** پینگ، سرعت دانلود و آپلود، زمان اتصال و حجم مصرفی
- **تست سرعت و پینگ:** پیدا کردن بهترین سرور در چند ثانیه
- **سرورهای موردعلاقه:** دسترسی سریع به سرورهای همیشگی شما
- **به‌روزرسانی خودکار:** هر سروری به فهرست خودتان اضافه کنید، بدون نیاز به نصب نسخه تازه در برنامه ظاهر می‌شود
- **طراحی زیبا و مدرن:** رابط کاربری تمیز با تم روشن و تیره
- **سه زبان:** فارسی، انگلیسی و روسی با پشتیبانی کامل از راست‌چین
- **امکانات اندروید:** دکمه اتصال سریع از پنل بالای گوشی، انتخاب برنامه‌هایی که از VPN استفاده کنند و صدای اتصال
- **حریم خصوصی:** بدون نمایش IP، بدون شلوغی و بدون مزاحمت

## دانلود

آخرین نسخه اندروید و ویندوز از بخش Releases همین صفحه قابل دانلود است. نسخه آیفون نیز در راه است.

## کانال تلگرام

[@MardinVPN_Official](https://t.me/MardinVPN_Official)

برای اطلاع از اخبار، سرورهای جدید و آپدیت‌ها عضو کانال شوید.

**Mardin؛ اتصال راحت و امن، برای همه.**

---

## English

Mardin is a modern, lightweight VPN app for Android, Windows and iOS, built to make a secure connection simple for everyone. Everyone connects through their own foreign servers: put your server list in one simple file, point the app at it once, and from then on there are no config files or complicated settings — you just pick a country and connect.

- One-tap connection, fast and stable
- Gaming mode that picks the lowest-ping server automatically
- Live ping, download/upload speed, session time and usage
- Speed test, ping test and favorite servers
- Light and dark themes; Persian, English and Russian with full RTL support
- Android extras: Quick Settings tile, per-app routing and connection sounds

Download the latest Android and Windows builds from the Releases page. The iOS version is on its way.

Telegram channel: [@MardinVPN_Official](https://t.me/MardinVPN_Official)

## راه‌اندازی با سرورهای خودتان

Mardin به سرورهای خارجی خودتان وصل می‌شود. یک فایل متنی با این قالب
روی هاست خودتان بگذارید:

```
# 🇩🇪 آلمان | Germany
vless://...
# 🇳🇱 هلند | Netherlands
trojan://...
```

بعد آدرس فایل را به‌جای `https://example.com/config.txt` در کد قرار دهید
(اندروید: `ConfigSource.kt`، ویندوز: `main.go`، آیفون: `AppConstants.swift`).
پروتکل‌های پشتیبانی‌شده: Hysteria2، VLESS، Trojan، Shadowsocks و VMess
با هسته sing-box.

## ساختار پروژه

- `android-app/` — برنامه اندروید (Kotlin + Jetpack Compose)
- `windows-app/` — برنامه ویندوز (Go)
- `ios-app/` — برنامه آیفون (SwiftUI)

## مجوز

این پروژه تحت مجوز [GPL-3.0](LICENSE) منتشر شده است.

## حمایت از Mardin

Mardin با عشق و برای دسترسی آزاد و امن همه ساخته شده و رایگان در اختیار شما قرار گرفته است. اگر از برنامه راضی هستید، با عضویت در کانال تلگرام [@MardinVPN_Official](https://t.me/MardinVPN_Official)، معرفی آن به دوستان و دادن ستاره (Star) در گیت‌هاب از ما حمایت کنید. حمایت شما دلگرمی بزرگی برای ادامه مسیر، اضافه‌کردن سرورهای جدید و بهترشدن هرچه بیشتر Mardin است. ممنون که همراه ما هستید. ❤️
