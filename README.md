# Raha Fast Reset 1.2.0

[Download the signed APK](https://github.com/Hosseinronaghi/RahaFastReset/releases/download/v1.2.0/RahaFastReset-1.2.0.apk) · [Release](https://github.com/Hosseinronaghi/RahaFastReset/releases/tag/v1.2.0) · [Verification](QA.md)

## راهنمای فارسی

این برنامه فقط روی همان دستگاه عمل می‌کند. ریست کارخانه‌ای اطلاعات محلی را برای همیشه حذف می‌کند. برای آزمایش از یک گوشی خالی استفاده کنید و پیش از ریست از اطلاعاتتان نسخهٔ پشتیبان بگیرید.

- از چرخ‌دنده، زبان دستگاه، فارسی یا انگلیسی و پوستهٔ سیستم، روشن یا تیره را انتخاب کنید.
- دایرهٔ قرمز در اولین اجرا صفحهٔ تأیید مجوز ریست را باز می‌کند. فعال‌سازی مجوز به‌تنهایی دستگاه را پاک نمی‌کند. در حالت عادی ریست تأیید نهایی دارد.
- پس از تأیید صریح، حالت تک‌لمسی تا ۶۰ ثانیه روی همان صفحه فعال است. لمس دکمهٔ «ریست فوری» بدون پرسش دوباره درخواست پاک‌سازی می‌فرستد. خروج از صفحه، بازکردن گزینه‌های دیگر یا تغییر دسترسی این حالت را لغو می‌کند.
- «حساب‌ها پیش از ریست» شما را به تنظیمات می‌برد. حذف حساب از دستگاه با تأیید خودتان انجام می‌شود. برنامه اطلاعات حساب را نمی‌خواند و بازگشت از تنظیمات باعث ریست نمی‌شود. ممکن است اندروید بعداً حساب قبلی را بخواهد.
- «منوی خاموشی» برای کسانی که استفاده از دکمه‌های فیزیکی برایشان دشوار است، به کمک سرویس اختیاری دسترس‌پذیری منوی سیستم را باز می‌کند. خاموشی و راه‌اندازی مجدد را خودتان در منو انتخاب کنید. راه‌اندازی مجدد مستقیم فقط با نقش مالک مدیریتی در اندروید ۷ به بالا و پس از تأیید امکان‌پذیر است.
- «قفل فوری» به قفل امن اندروید و مجوز جداگانهٔ قفل صفحه نیاز دارد. برای لغو این مجوز یا مدیریت سرویس منو از چرخ‌دنده استفاده کنید. لغو مدیریت ریست از پایین صفحه یا تنظیمات سرپرست‌های دستگاه انجام می‌شود.
- «درخواست قفل شده است» به معنی تأیید پاک‌سازی نیست. برداشتن قفل محلی نمی‌تواند درخواست قبلی اندروید را لغو کند.

## English

Use only on your own device. Factory reset permanently destroys local data. Back up first. A reset may not erase external storage, cloud data or eSIMs. Android may require the previous Google account afterwards. The app does not bypass factory reset protection.

The red button initially opens administrator enrollment. By default, a separate confirmation is required before requesting a reset. After explicit consent, one-tap mode allows an immediate reset request for up to 60 seconds while this screen stays active. Leaving or choosing another tool cancels this mode. A locked request is never automatically retried.

Settings offers Persian and English and light, dark or system appearance. Account review is manual in Android settings. Returning never triggers a reset. The separate screen lock administrator has only force-lock access. The optional accessibility service opens the system power menu for people who have difficulty using the hardware buttons. It requests no screen contents, event types or gestures. The user chooses the system action. Direct reboot needs a managed device owner on API 24+ and confirmation. No root or internet permission.

## Installation and compatibility

Package ir.raha.fastreset, version code 4, min SDK 21, compile SDK 36, target SDK 33. Install over the signed 1.1.0 release. The older 1.0.1 debug signing key is incompatible. Do not remove a managed device owner without administrator guidance. The two administrators are separate. Remove each active permission in Android before uninstalling.

Direct reset is unavailable on Android 5.x, secondary users, unknown roles or restricted configurations. Android decides whether to honor each request. This GitHub distribution intentionally retains target 33 for the legacy administrator path. It is not prepared for Google Play submission. See [BUILD.md](BUILD.md) for build and signing details and [Vazirmatn license](app/src/main/assets/Vazirmatn-OFL.txt).
