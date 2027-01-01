# اجزای متن‌باز و مجوزها — Third-party notices

Mardin روی شانهٔ پروژه‌های متن‌باز بزرگ ایستاده است و با احترام از
آن‌ها استفاده می‌کند. کد خود Mardin تحت مجوز [GPL-3.0](LICENSE)
منتشر شده است. اجزای زیر مجوز خودشان را دارند و متن کامل مجوزشان
در مخزن رسمی خودشان است؛ هنگام انتشار باینری، همان مجوزها باید
همراه فایل انتشار رعایت شوند.

| جزء | کجا استفاده می‌شود | منبع رسمی |
|---|---|---|
| sing-box / libbox v1.14.7 (هستهٔ VPN) | اندروید (`libbox.aar`)، ویندوز (`sing-box.exe`) و آیفون | https://github.com/SagerNet/sing-box |
| Xray core | هستهٔ دوم در فایل‌های انتشار (سورس این مخزن sing-box است) | https://github.com/XTLS/Xray-core |
| Wintun (`wintun.dll`) | آداپتور TUN در ویندوز | https://www.wintun.net |
| Cronet (`libcronet.dll`) | کتابخانهٔ شبکهٔ همراه هسته در ویندوز | https://chromium.googlesource.com/chromium/src/+/HEAD/components/cronet |
| Microsoft Edge WebView2 | پنجرهٔ داخلی برنامهٔ ویندوز | https://developer.microsoft.com/en-us/microsoft-edge/webview2/ |
| go-webview2 | پل Go به WebView2 در ویندوز | https://github.com/jchv/go-webview2 |
| AndroidX / Jetpack Compose / Kotlin | رابط کاربری اندروید | https://developer.android.com/jetpack و https://kotlinlang.org |

نکتهٔ شفاف: فایل‌های انتشار ممکن است هسته‌ها و کتابخانه‌های بالا
را به‌صورت باینری آماده کنار برنامه داشته باشند و سورس آن‌ها داخل
این مخزن نیست. برای بررسی آن‌ها به منبع رسمی هر جزء مراجعه کنید و
نسخهٔ همراه انتشار را با انتشار رسمی همان پروژه مقایسه کنید.

هش SHA-256 فایل `libbox.aar` استفاده‌شده در ساخت انتشار اندروید:
`7c98aae94b7799a5bb0ec77ac204ae5a62c83bd5c51ebaa3c964209fd1dafde2`
این فایل داخل مخزن نیست؛ از سورس رسمی sing-box نسخهٔ v1.14.7
ساخته می‌شود (راهنما: `android-app/README-ANDROID.md`).
