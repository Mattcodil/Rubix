# کیوبیکس – پروژه‌ی اندروید (Capacitor 8)

این پوشه بازی را در یک برنامه‌ی اندروید بسته‌بندی می‌کند. بازی همان فایل تک‌صفحه‌ای است (`www/index.html`) و کاملاً آفلاین کار می‌کند.

## داخل پوشه چیست؟
| مسیر | کار |
|---|---|
| `www/index.html` | خود بازی (با three.js و فونت‌ها داخلش) |
| `make_www.py` | ساخت دوباره‌ی `www/index.html` از فایل بازی (اگر بازی عوض شد) |
| `capacitor.config.json` | نام برنامه و شناسه |
| `android/` | پروژه‌ی اندروید (target و compile روی API 36، حداقل Android 7.0) |
| `set_app_id.py` | عوض‌کردن شناسه‌ی برنامه (قبل از اولین انتشار) |
| `assets/` | آیکون و اسپلش اصلی؛ با `npm run icons` همه‌ی اندازه‌ها ساخته می‌شود |
| `store-assets/` | آیکون ۵۱۲، بنر ۱۰۲۴×۵۰۰ و ۷ اسکرین‌شات ۱۰۸۰×۱۹۲۰ برای استور |
| `docs/store-listing.md` | توضیح و کلمات کلیدی فارسی و انگلیسی |
| `docs/privacy-policy.md` | متن حریم خصوصی (تاریخ و ایمیل را پر کن) |
| `THIRD_PARTY_NOTICES.txt` | مجوزها: **حتماً** داخل برنامه یا صفحه‌ی استور در دسترس باشد |
| `.github/workflows/android.yml` | ساخت APK/AAB در GitHub بدون نصب Android Studio |

## قدم صفر: شناسه‌ی برنامه (مهم)
شناسه‌ی فعلی `app.cubix.game` فقط نمونه است. بعد از اولین آپلود در استور **هرگز قابل تغییر نیست**. اگر دامنه یا نام خودت را داری، الان بگذار:

```
python3 set_app_id.py com.yourname.cubix
```

## ساخت روی کامپیوتر خودت
پیش‌نیاز: Node 22 یا بالاتر، JDK 21، Android Studio نسخه‌ی Otter (2025.2.1) یا جدیدتر (برای SDK).

```
npm install
npx cap sync android
npm run apk:bazaar:debug   # فایل تست نسخه‌ی بازار: android/app/build/outputs/apk/bazaar/debug/
npm run apk:myket:debug    # فایل تست نسخه‌ی مایکت
```
**ساخت بدون نصب ابزار:** در گیت‌هاب، تب Actions ← «Build Android (test APKs)» ← Run workflow؛ بعد از پایان (حدود ۱۰ تا ۲۰ دقیقه) از پایین صفحه‌ی اجرا فایل `cubix-test-apks` را بگیر و داخلش دو APK هست (بازار و مایکت).

هر استور یک APK جدا دارد (فقط پرداخت درون‌برنامه فرق می‌کند). فایل debug را با `adb install` یا انتقال مستقیم روی گوشی نصب و تست کن (چک‌لیست پایین). برای تست خرید، برنامه‌ی همان استور باید نصب باشد؛ راه‌اندازی کلیدها و محصول‌ها در `docs/iap-setup.md` است.

## کلید امضا (فقط یک‌بار)
```
keytool -genkeypair -v -keystore cubix-release.jks -alias cubix -keyalg RSA -keysize 2048 -validity 10000
cp android/keystore.properties.example android/keystore.properties   # و رمزها را پر کن
```
فایل `.jks` و رمزها را در جای امن (بیش از یک نسخه) نگه دار. اگر گم شود، دیگر نمی‌توانی نسخه‌ی جدید با همان شناسه منتشر کنی (در گوگل‌پلی با Play App Signing این خطر کمتر است). این فایل‌ها داخل `.gitignore` هستند؛ آن‌ها را جایی آپلود نکن.

## ساخت نسخه‌ی انتشار
```
BAZAAR_RSA_KEY=... npm run apk:bazaar   # APK امضاشده برای کافه‌بازار
MYKET_RSA_KEY=...  npm run apk:myket    # APK امضاشده برای مایکت
```
خروجی‌ها: `android/app/build/outputs/apk/bazaar/release/` و `.../myket/release/`. کلید عمومی (RSA) هر استور را از پنل توسعه‌دهنده‌اش می‌گیری؛ بدون آن، امضای خریدها چک نمی‌شود (در `docs/iap-setup.md` توضیح داده شده).
برای هر آپلود جدید، شماره‌ی نسخه را بالا ببر: `cd android && ./gradlew assembleBazaarRelease assembleMyketRelease -Pvc=2`

## بدون Android Studio: ساخت در GitHub
۱. پوشه را در یک مخزن خصوصی GitHub بگذار. ۲. در Settings › Secrets این‌ها را بساز: `KEYSTORE_BASE64` (خروجی `base64 -w0 cubix-release.jks`)، `KEYSTORE_PASSWORD`، `KEY_ALIAS`، `KEY_PASSWORD`. ۳. دو Secret دیگر برای کلید عمومی استورها: `BAZAAR_RSA_KEY` و `MYKET_RSA_KEY`. ۴. از تب Actions گزینه‌ی «Build Android» را با شماره‌ی نسخه اجرا کن و دو APK (بازار و مایکت) را از Artifacts بردار.

## انتشار
- **گوگل‌پلی:** این پروژه فعلاً برای گوگل‌پلی ساخته نمی‌شود، چون پرداختش با بازار و مایکت فرق دارد.
- **کافه‌بازار و مایکت:** هرکدام پنل توسعه‌دهنده‌ی خودشان را دارند. هر استور APK خودش را می‌گیرد (`apk:bazaar` و `apk:myket`). مدارک، رده‌بندی و شرایط فعلی را از راهنمای همان پنل چک کن. متن‌ها و گرافیک‌ها آماده‌اند.
- گوگل در حال اجرای «تایید توسعه‌دهنده‌ی اندروید» (Android developer verification) است؛ جزئیات و زمان‌بندی کشورها: [developer.android.com/developer-verification](https://developer.android.com/developer-verification).

## چک‌لیست تست روی گوشی واقعی
- [ ] بازی بدون اینترنت باز می‌شود و فونت‌ها درست‌اند
- [ ] سوایپ روی مکعب روان است؛ روی ۵×۵ و ۷×۷ هم کند نمی‌شود (اگر شد «کیفیت پایین» را امتحان کن)
- [ ] دکمه‌ی برگشت گوشی: ابتدا پنجره‌ها را می‌بندد، بعد از برنامه خارج می‌شود
- [ ] صدا بعد از اولین لمس پخش می‌شود؛ لرزش کار می‌کند
- [ ] «کارت اشتراک» منوی اشتراک اندروید را باز می‌کند و عکس درست می‌رود
- [ ] پشتیبان پیشرفت: گرفتن کد و بازیابی
- [ ] بعد از بستن کامل برنامه و باز کردن دوباره، پیشرفت مانده است
- [ ] چرخش صفحه قفل (portrait) و نچ/نوار پایین روی دکمه‌ها نیفتاده

## وقتی بازی عوض شد
```
python3 make_www.py /مسیر/cubix.html
npx cap sync android
```
و شماره‌ی نسخه را بالا ببر.

## یادداشت فنی
- دکمه‌ی اشتراک در اپ از افزونه‌های Share و Filesystem استفاده می‌کند و در وب از Web Share.
- دکمه‌ی برگشت اندروید با افزونه‌ی App مدیریت می‌شود.
- مجوزها: INTERNET (پیش‌فرض Capacitor) و VIBRATE. اگر می‌خواهی INTERNET را هم برداری، از `AndroidManifest.xml` حذفش کن و تست کن.
