# Q99 for Android

[English](#english) | [فارسی](#فارسی)

---

<img width="1200" height="896" alt="Q99_Android_VPN_App_Overview_eae5c0ce" src="https://github.com/user-attachments/assets/9d77a2ed-b227-4e88-8a8f-10e925264776" />


## English

**Q99** is a simple, open-source Android VPN app that brings **Aether**, **Tor**, and **Psiphon** together in one clean interface, with built-in DNS and IPv6 leak protection.

### Features
- **5 Connection Modes:**
  - Aether Only (MASQUE HTTP/3 & HTTP/2, WireGuard, Gool, Nested MASQUE)
  - Aether → Psiphon
  - Tor (Official Core with Direct, Built-in Snowflake, Built-in Obfs4, or Custom Bridges)
  - Aether → Tor
  - Tor → Psiphon
- **Leak Protection:** Tunnel-enforced DNS and optional IPv6 blocking.
- **Quick Settings Tile:** Connect or disconnect directly from Android's quick settings panel.
- **Live Stats:** View download/upload speed, data used, ping, timer, and exit IP.
- **Themes:** Light and Dark modes with multiple color palettes.

### Requirements
- Android 10 (API 29) or higher.

### Installation
1. Open the [**Releases**](https://github.com/opcxcj/Q99-Android/releases) page.
2. Download the APK for your phone:
   - **`arm64-v8a`** — Best for almost all modern Android phones (smaller file size).
   - **`armeabi-v7a`** — For older 32-bit Android phones.
   - **`universal`** — Works on any phone if you are not sure which one to pick.
3. Install the APK, open **Q99**, tap **CONNECT**, and allow the VPN permission.

### Powered By
- [Aether](https://github.com/CluvexStudio/Aether)
- [Tor Project](https://www.torproject.org) & [Guardian Project](https://guardianproject.info)
- [Psiphon Tunnel Core](https://github.com/Psiphon-Labs/psiphon-tunnel-core)
- [hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel)

### License
Released under the **GNU General Public License v3.0** (`LICENSE`).

---

## فارسی

**Q99** یک اپلیکیشن متن‌باز و ساده برای اندروید است که **Aether**، **Tor** و **Psiphon** را در یک محیط کاربری منظم و همراه با محافظت در برابر نشت DNS و IPv6 یکجا در اختیارتان می‌گذارد.

> کلاینت غیررسمی و متن‌باز است و وابستگی به CluvexStudio یا Psiphon Inc ندارد.

### امکانات
- **۵ حالت اتصال مختلف:**
  - فقط Aether (پشتیبانی از MASQUE H3/H2، WireGuard، Gool و MIM)
  - زنجیره‌ای Aether ← Psiphon
  - هسته رسمی Tor (حالت مستقیم، Snowflake، Obfs4 و پل‌های دستی/کاستوم)
  - زنجیره‌ای Aether ← Tor
  - زنجیره‌ای Tor ← Psiphon
- **محافظت از نشت اطلاعات:** هدایت اجباری DNS از داخل تونل و مسدودسازی اختیاری ترافیک IPv6.
- **کاشی دسترسی سریع (Quick Settings Tile):** قطع و وصل سریع مستقیم از نوار اعلان گوشی.
- **آمار زنده:** نمایش سرعت دانلود و آپلود، حجم مصرفی، پینگ، زمان اتصال و IP خروجی.
- **ظاهر و تم‌ها:** حالت روشن و تاریک همراه با پالت‌های رنگی متنوع.

### پیش‌نیاز
- اندروید ۱۰ به بالا.

### راهنمای نصب
1. وارد بخش [**Releases**](https://github.com/opcxcj/Q99-Android/releases) شوید.
2. فایل مناسب گوشی خود را دانلود کنید:
   - **`arm64-v8a`** — مناسب برای تقریباً تمام گوشی‌های جدید اندرویدی (حجم کمتر).
   - **`armeabi-v7a`** — مناسب برای گوشی‌های قدیمی‌تر ۳۲ بیتی.
   - **`universal`** — اگر مطمئن نیستید کدام نسخه به گوشی شما می‌خورد، این فایل را نصب کنید.
3. فایل APK را نصب کنید، برنامه **Q99** را باز کنید، روی **CONNECT** بزنید و دسترسی VPN را تایید کنید.

### هسته‌های استفاده‌شده
- [Aether](https://github.com/CluvexStudio/Aether)
- [Tor Project](https://www.torproject.org) و [Guardian Project](https://guardianproject.info)
- [Psiphon Tunnel Core](https://github.com/Psiphon-Labs/psiphon-tunnel-core)
- [hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel)

### لایسنس
منتشر شده تحت مجوز **GNU General Public License v3.0** (`LICENSE`).
