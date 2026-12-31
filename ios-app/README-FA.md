# Mardin برای آیفون (iOS)

نسخه آیفون برنامه Mardin با SwiftUI و هسته sing-box (libbox) — همان
طرح اندروید: صفحه اصلی تک‌صفحه‌ای بدون اسکرول، حلقه ذره‌ای دور دکمه
بزرگ اتصال، تایمر، سرعت دانلود/آپلود، انتخاب کشور و پینگ
(بدون نمایش IP)، سرورهای ویژه قفل‌دار، سه زبان فارسی/انگلیسی/روسی
با راست‌چین فارسی، و تبلیغ کانال تلگرام موقع قطع دستی
(روزی حداکثر ۲ بار، با فاصله حداقل ۶ ساعت، بعد از «عضویت» تا ۷ روز سکوت).

سرورها مثل اندروید و ویندوز از فایل `config.txt` خوانده می‌شوند؛
آدرس فایل سرورهای خودت را در `AppConstants.swift` جایگزین نمونه کن.
هر کشوری که به فایلت اضافه کنی، بعد از رفرش داخل برنامه آیفون هم می‌آید.
آدرس کانال هم از `about.txt` خوانده می‌شود تا «درباره» و تبلیغ
موقع قطع همیشه یک آدرس باشند و مستقیم در اپ تلگرام باز شوند.

## ⚠️ حقیقت مهم قبل از شروع

اپل اجازه نمی‌دهد برنامه VPN مثل اندروید با یک فایل مستقیم نصب شود.
برای اینکه Mardin روی آیفون‌ها «راحت مثل v2box» نصب شود، فقط دو راه هست:

1. **TestFlight** — برای تست خودت و حداکثر ۱۰٬۰۰۰ تستر با لینک دعوت.
2. **App Store** — انتشار عمومی برای همه.

هر دو راه به این‌ها نیاز دارند و هیچ‌کدام بدون این‌ها ممکن نیست:

- **حساب Apple Developer Program: سالانه ۹۹ دلار** (بدون آن، برنامه
  VPN اصلاً امضا نمی‌شود؛ حساب رایگان اپل قابلیت Network Extension ندارد)
- **یک مک** با Xcode، **یا** GitHub Actions با رانر macOS (در این پوشه
  گردش‌کارش آماده است؛ مک لازم نیست، ولی امضا و حساب اپل همچنان لازم است)
- تأیید اپل برای قابلیت **Network Extension** (قابلیت Packet Tunnel)

برای همین در این پوشه فایل IPA نیست و IPA الکی هم ساخته نشده؛ کد کامل
آماده است تا به محض داشتن حساب اپل، بیلد و امضا شود.

## ساختار پروژه

```
ios-app/
├── project.yml                  مشخصات پروژه (XcodeGen)
├── Mardin/                      اپ اصلی (SwiftUI)
│   ├── ContentView.swift        صفحه اصلی + سرورها + تنظیمات
│   ├── ParticleRing.swift       حلقه ذره‌ای دور دکمه اتصال
│   ├── ConfigSource.swift       خواندن config.txt / about.txt از گیت‌هاب
│   ├── SingBoxConfig.swift      ساخت کانفیگ sing-box از لینک‌ها
│   ├── VPNManager.swift         پروفایل VPN آیفون + وضعیت/تایمر/سرعت
│   ├── ChannelPromo.swift       قانون تبلیغ کانال (روزی ۲ بار / ۶ ساعت)
│   ├── Strings.swift            متن‌های فارسی/انگلیسی/روسی
│   └── Mardin.entitlements      مجوزهای اپ
├── PacketTunnel/                اکستنشن تونل (قلب VPN)
│   ├── PacketTunnelProvider.swift   اجرای هسته libbox
│   ├── PlatformInterface.swift      پل بین libbox و آیفون (TUN/DNS/روت)
│   └── PacketTunnel.entitlements
├── Shared/AppConstants.swift    شناسه‌ها و آدرس‌های مشترک
├── Frameworks/                  اینجا Libbox.xcframework قرار می‌گیرد
├── scripts/build-libbox.sh      ساخت هسته sing-box برای آیفون (روی مک)
└── .github/workflows/ios.yml    بیلد خودکار روی GitHub (رانر macOS)
```

شناسه‌ها (اگر عوضشان کردی، همه‌جا با هم عوض کن):
- اپ: `ir.mardin.vpn`
- اکستنشن تونل: `ir.mardin.vpn.PacketTunnel`
- App Group: `group.ir.mardin.vpn`

## مجوزها (Entitlements) لازم

هر دو تارگت (اپ و اکستنشن) این دو مجوز را دارند و در فایل‌های
`.entitlements` آماده‌اند:

- `com.apple.developer.networking.networkextension` با مقدار
  `packet-tunnel-provider`
- `com.apple.security.application-groups` با مقدار `group.ir.mardin.vpn`

در پنل Apple Developer برای هر دو App ID باید قابلیت‌های
**Network Extensions** و **App Groups** فعال شوند، وگرنه امضا خطا می‌دهد.

## قدم‌به‌قدم: از صفر تا نصب روی آیفون

### قدم ۱ — حساب توسعه‌دهنده اپل (۹۹ دلار/سال)

1. با Apple ID خودت برو به developer.apple.com و در
   **Apple Developer Program** ثبت‌نام کن (۹۹ دلار سالانه).
2. بعد از فعال شدن، در بخش **Certificates, Identifiers & Profiles**:
   - دو App ID بساز: `ir.mardin.vpn` و `ir.mardin.vpn.PacketTunnel`
     و برای هر دو، Network Extensions و App Groups را فعال کن.
   - یک App Group بساز: `group.ir.mardin.vpn` و به هر دو App ID وصلش کن.
   - یک گواهی **Apple Distribution** بساز و دانلود کن.
   - دو Provisioning Profile از نوع **App Store** بساز:
     یکی برای اپ (اسمش را بگذار `Mardin App`) و یکی برای اکستنشن
     (اسمش را بگذار `Mardin Tunnel`).

### قدم ۲ — ساخت هسته sing-box (Libbox.xcframework)

هسته فقط روی مک ساخته می‌شود (gomobile به SDK اپل نیاز دارد):

```sh
cd ios-app
./scripts/build-libbox.sh          # پیش‌فرض sing-box v1.14.7 مثل اندروید
```

این اسکریپت Go و gomobile رسمی SagerNet را می‌گیرد، sing-box را
کلون می‌کند و `Frameworks/Libbox.xcframework` را می‌سازد
(با تگ‌های gvisor/quic/utls/clash_api/low_memory؛ آخری برای سقف
حافظه حدود ۵۰ مگابایتی اکستنشن آیفون مهم است).

اگر مک نداری، قدم ۲ و ۳ را GitHub Actions انجام می‌دهد (پایین‌تر).

### قدم ۳ — ساخت پروژه Xcode و بیلد

```sh
brew install xcodegen
xcodegen generate
open Mardin.xcodeproj
```

در Xcode:
1. برای هر دو تارگت (Mardin و PacketTunnel) در
   **Signing & Capabilities** تیم خودت (Team) را انتخاب کن.
2. آیفون را با کابل وصل کن، دستگاه را انتخاب کن و Run بزن.
3. بار اول آیفون اجازه ساخت «پیکربندی VPN» می‌خواهد؛ تأیید کن.
4. داخل برنامه کشور را انتخاب کن و دکمه اتصال را بزن.

### قدم ۴ — TestFlight (نصب راحت برای تسترها)

1. در App Store Connect یک اپ جدید با Bundle ID ‏`ir.mardin.vpn` بساز.
2. در Xcode: ‏Product ← Archive، بعد Distribute App ← App Store Connect.
3. در App Store Connect بخش TestFlight، بیلد را انتخاب و تستر اضافه کن
   یا لینک عمومی TestFlight بساز و در کانال تلگرام بگذار.
   کاربر با نصب اپ TestFlight و زدن لینک، Mardin را نصب می‌کند.

### قدم ۵ — App Store (انتشار عمومی)

1. اسکرین‌شات، توضیحات و آیکون ۱۰۲۴ را در App Store Connect کامل کن.
   (آیکون فعلی از نسخه ۵۱۲ اندروید بزرگ شده؛ قبل از انتشار، نسخه
   اصلی ۱۰۲۴×۱۰۲۴ را جایگزین `Mardin/Assets.xcassets/AppIcon.appiconset/icon-1024.png` کن.)
2. برای ریویو اپل آماده باش: برنامه‌های VPN دقیق بررسی می‌شوند.
   توضیح بده برنامه سرورهای خودش را از فایل کانفیگ می‌گیرد و کاربر
   کانفیگ دستی وارد نمی‌کند. سیاست حریم خصوصی (Privacy Policy URL) لازم است.
3. بعد از تأیید، برنامه مثل v2box مستقیم از اپ‌استور نصب می‌شود.

## بیلد با GitHub Actions (بدون مک)

فایل `.github/workflows/ios.yml` آماده است. نکته مهم: گیت‌هاب فقط
گردش‌کارهای داخل `.github/workflows` در **ریشه ریپو** را اجرا می‌کند؛
اگر پوشه ios-app داخل ریپوی mardin-vpn است، فایل را به ریشه ریپو
کپی کن و مسیرها را با پیشوند `ios-app/` اصلاح کن.

- **حالت پیش‌فرض (بدون هیچ سیکرتی):** روی رانر macOS هسته libbox
  ساخته و کد Swift کامپایل می‌شود تا مطمئن شویم خطای کامپایل نیست.
  خروجی این حالت روی آیفون واقعی نصب نمی‌شود (امضا ندارد).
- **حالت امضاشده:** متغیر ریپو `IOS_SIGN=true` را بگذار و این
  سیکرت‌ها را در Settings ← Secrets and variables ← Actions اضافه کن:
  `APPLE_TEAM_ID`، `IOS_DIST_CERT_P12_BASE64`، `IOS_DIST_CERT_PASSWORD`،
  `IOS_APP_PROFILE_BASE64`، `IOS_TUNNEL_PROFILE_BASE64`.
  خروجی، فایل IPA امضاشده به‌صورت Artifact است.
- **آپلود خودکار TestFlight:** علاوه بر بالا `IOS_TESTFLIGHT=true` و
  سیکرت‌های `ASC_KEY_ID`، `ASC_ISSUER_ID`، `ASC_KEY_P8_BASE64`
  (کلید API از App Store Connect ← Users and Access ← Integrations).

## نکات فنی و محدودیت‌ها

- پروتکل‌ها: Hysteria2 (با obfs و mport)، VLESS (Reality/uTLS/flow)،
  Trojan، Shadowsocks، VMess و ترنسپورت‌های ws/grpc/httpupgrade/http/quic
  — دقیقاً مثل اندروید، چون `SingBoxConfig.swift` پورت همان منطق است.
- سرعت زنده از Clash API داخلی sing-box روی `127.0.0.1:9090` خوانده
  می‌شود (فقط لوکال). اگر libbox بدون تگ `with_clash_api` ساخته شود،
  سرعت صفر می‌ماند ولی اتصال کار می‌کند.
- پینگ TCP است؛ سرور Hysteria2 (UDP) ممکن است پینگ نشان ندهد،
  مثل اندروید.
- سرورهای ویژه (⭐/👑) قفل‌اند و فقط پیام «ویژه» نشان داده می‌شود؛
  سیستم پرداخت ندارد، مثل اندروید.
- متدهای `PlatformInterface.swift` با libbox نسخه 1.14.x هماهنگ‌اند.
  اگر هسته را با نسخه دیگری از sing-box بسازی و کامپایلر از کم/زیاد
  بودن متدهای پروتکل ایراد گرفت، همان فایل را با نسخه جدید تطبیق بده.
- این کد روی لینوکس نوشته شده و **هنوز روی مک/آیفون واقعی کامپایل و
  تست نشده**؛ اولین بیلد روی مک یا GitHub Actions ممکن است چند خطای
  کوچک نشان بدهد که باید همان‌جا رفع شوند. تست واقعی اتصال فقط با
  حساب اپل و آیفون ممکن است.

## لایسنس

هسته sing-box تحت GPL-3.0 است. اگر برنامه را منتشر می‌کنی
(اپ‌استور یا عمومی)، به تعهدات GPL توجه کن؛ ساده‌ترین راه،
متن‌باز کردن کد برنامه است.
