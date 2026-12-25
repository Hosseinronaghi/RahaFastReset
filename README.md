# Raha Fast Reset 1.1.0

Local Kotlin utility for Android with an English and Persian UI, dark and light themes and a single universal APK. Evaluate on an empty test device first. Factory reset permanently destroys local data. Do not try it on any device containing important data.

[GitHub release](https://github.com/Hosseinronaghi/RahaFastReset/releases/tag/v1.1.0) · [Download signed APK](https://github.com/Hosseinronaghi/RahaFastReset/releases/download/v1.1.0/RahaFastReset-1.1.0.apk)

## رفتار برنامه

- دکمهٔ اصلی در حالت عادی ابتدا تأیید نهایی می‌گیرد. تأیید فعال‌سازی مدیریت به‌تنهایی هیچ درخواستی برای پاک‌کردن صادر نمی‌کند.
- تک‌لمسی فقط پس از بررسی مجوز و رضایت صریح، حداکثر ۶۰ ثانیه در همان صفحه معتبر است. لمس دکمهٔ قرمز در این حالت درخواست واقعی و برگشت‌ناپذیر می‌فرستد. ترک صفحه، تغییر نقش یا وقفه در برنامه این حالت را پایان می‌دهد.
- روی کاربر ثانویه، نمایهٔ کاری، وضعیت ناشناخته و محدودیت مدیریتی درخواست مستقیم غیرفعال است. در اندروید ۵ و ۵٫۱ مسیر تنظیمات دستی در دسترس است.
- صفحهٔ «درخواست قفل شده است» تأیید پاک‌شدن گوشی نیست. برداشتن قفل محلی درخواست قبلی اندروید را لغو نمی‌کند.
- برای لغو مجوز، از گزینهٔ لغو مدیریت در برنامه یا بخش سرپرست‌های دستگاه اندروید استفاده کنید. نقش مالک مدیریتی از داخل برنامه حذف نمی‌شود.

## Limits

Installing the APK does not grant an administrator or owner role. The system decides whether to grant or honor a request. The app does not remove factory reset protection, promise erasure of external or cloud storage, accept network commands or run a background reset service. Android can require the previously enrolled account after a reset.

Package ir.raha.fastreset, version code 3, min SDK 21, compile SDK 36, target SDK 33. This GitHub distribution keeps support for the documented legacy administrator path when Android permits it. On Android 14+ a provisioned device owner uses the device-wide API. With target SDK 34+ on that platform the legacy system-user route is explicitly disabled. This configuration is not intended for a new Play Store submission.

The original 1.0.1 CI debug artifact has a different certificate. Back up your data and review the admin role before any migration. A device owner cannot simply uninstall this application. Future release builds must match signing-cert.sha256 and increment versionCode. Never share a private keystore or its password.

See [BUILD.md](BUILD.md), [RELEASE.md](RELEASE.md) and [QA.md](QA.md). Font attribution and license are provided in [Vazirmatn-OFL.txt](app/src/main/assets/Vazirmatn-OFL.txt).
