<div dir="rtl" align="right">

<div align="center">

# صدى · Sada

**لكل مكالمة صدى.**

العربية · [English](README.md)

[![تنزيل التطبيق](https://img.shields.io/badge/Download-APK-2ea44f?style=for-the-badge&logo=android&logoColor=white)](https://github.com/yousef-aman/sada-call-recorder/releases/latest)

[![الرخصة](https://img.shields.io/github/license/yousef-aman/sada-call-recorder?color=blue)](LICENSE)
[![Android 13+](https://img.shields.io/badge/Android-13%2B-3DDC84?logo=android&logoColor=white)](#المتطلبات-والقيود)
[![آخر إصدار](https://img.shields.io/github/v/release/yousef-aman/sada-call-recorder?include_prereleases)](https://github.com/yousef-aman/sada-call-recorder/releases/latest)
[![التنزيلات](https://img.shields.io/github/downloads/yousef-aman/sada-call-recorder/total?color=2ea44f)](https://github.com/yousef-aman/sada-call-recorder/releases)
[![CI](https://github.com/yousef-aman/sada-call-recorder/actions/workflows/ci.yml/badge.svg)](https://github.com/yousef-aman/sada-call-recorder/actions/workflows/ci.yml)
[![Obtainium](https://img.shields.io/badge/Obtainium-add%20app-7b4fd0)](obtainium://add/https://github.com/yousef-aman/sada-call-recorder)
[![النجوم](https://img.shields.io/github/stars/yousef-aman/sada-call-recorder?style=social)](https://github.com/yousef-aman/sada-call-recorder/stargazers)

</div>

صدى تطبيق أندرويد (الإصدار 13 فأعلى) يسجّل **طرفَي** المكالمات الهاتفية العادية تلقائيًا. لا يحتاج روت ولا Shizuku ولا حاسوبًا بعد إعداد لمرة واحدة. كل شيء يبقى في جوالك: بلا حسابات ولا تحليلات ولا حاجة للإنترنت.

> **نسخة تجريبية (Beta).** الإصدار 1.0.0-beta.1 هو أول إصدار عام، وقد جُرّب على جهاز واحد فقط. راجع [التوافق](#التوافق).

## المميزات

- 🎙️ تسجيل تلقائي للمكالمات الواردة والصادرة
- ⚖️ موازنة صوت كل طرف بحيث يتقارب مستوى صوتك وصوت الطرف الآخر (في مكالمة حقيقية انخفض الفارق من 23 إلى 3 ديسيبل)
- 🎧 ملفات ستريو: صوتك في اليسار وصوتهم في اليمين، بصيغة AAC `.m4a`، نحو 0.5 ميجابايت للدقيقة
- 📅 قائمة مجمّعة حسب اليوم، بأسماء جهات الاتصال من سجل المكالمات، وبحث يفهم العربية
- ▶️ مشغّل بسرعات 1× و1.5× و2×
- 📊 خط زمني يبيّن من تكلّم ومتى، مع إمكانية الاستماع لطرف واحد فقط
- 🗣️ نسبة «من تكلّم أكثر» مع عبارة طريفة
- 🗓️ «صدى الشهر»: بطاقة تشارك بها شهرك بالأرقام (الساعات، وعدد المكالمات، وأطول مكالمة، وأكثر أيامك كلامًا)، بلا أسماء ولا أرقام هواتف
- 📥 استيراد التسجيلات السابقة من `Recordings/Sada`، مثلًا بعد إعادة التثبيت
- 💾 المساحة الحرّة معروضة بعدد ساعات المكالمات التي تتسع لها
- 🏃 شارة «مكالمة ماراثونية» للمكالمات التي تبلغ ساعة أو أكثر، واحتفال بمحطات كلما كبرت مكتبتك
- ✨ شاشة بداية متحركة
- 🔒 قفل اختياري ببصمة الإصبع (مع حماية الشاشة بـ`FLAG_SECURE`)
- ⚡ مربّع في الإعدادات السريعة لتشغيل التسجيل التلقائي وإيقافه
- 🎨 أيقونة متوافقة مع ألوان Material You
- 🌍 واجهة بالعربية والإنجليزية مع إعداد لغة لكل تطبيق
- 📴 يعمل دون اتصال بالكامل: الملفات تبقى على الجهاز في `Recordings/Sada`

## لقطات الشاشة

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/ar/list.png" width="220" alt="قائمة التسجيلات"><br>التسجيلات</td>
    <td align="center"><img src="docs/screenshots/ar/player.png" width="220" alt="المشغّل"><br>المشغّل</td>
    <td align="center"><img src="docs/screenshots/ar/settings.png" width="220" alt="الإعدادات"><br>الإعدادات</td>
    <td align="center"><img src="docs/screenshots/ar/setup.png" width="220" alt="الإعداد"><br>الإعداد</td>
  </tr>
</table>

## كيف يعمل

أندرويد لا يسمح بالتقاط صوت المكالمات إلا لتطبيقات النظام أو لهوية `shell`. وصدى يحصل على هوية `shell` بنفسه:

1. تقرن صدى **مرة واحدة** مع ميزة **Wireless debugging** المضمّنة في أندرويد، بكتابة رمز من 6 أرقام في إشعار صدى.
2. يتصل صدى بخدمة `adbd` في جوالك نفسه، ويشغّل **محرّك تسجيل** صغيرًا دائمًا بهوية `shell`. التقاط الصوت يتم بخادم scrcpy-server المرفق، وشيفرة اقتران ADB منقولة من Shizuku.
3. يبقى المحرّك حيًا حتى إعادة التشغيل التالية. بعد الإقلاع، أو حين يتصل الجوال بالـWi-Fi، يشغّل صدى Wireless debugging لثوانٍ، ويعيد تشغيل المحرّك، ثم يطفئه.
4. التطبيق والمحرّك يتخاطبان عبر Binder، فلا يستطيع تطبيق آخر أن يأمر المحرّك.

```mermaid
flowchart LR
    A[تطبيق صدى] -- "اقتران مرة واحدة (رمز 6 أرقام)" --> B[adbd في جوالك]
    A -- "تشغيل المحرّك" --> B
    B --> C["محرّك التسجيل (shell)"]
    C -- "صوت المكالمة عبر scrcpy-server" --> D[(Recordings/Sada)]
    A <-- "Binder" --> C
```

## التثبيت

- **GitHub Releases:** افتح [صفحة الإصدارات](https://github.com/yousef-aman/sada-call-recorder/releases) ونزّل ملف `sada-<version>.apk` من قسم **Assets** تحت أحدث إصدار. يُنشر بجانبه ملف `.sha256`.
- **Obtainium:** [أضف صدى إلى Obtainium](obtainium://add/https://github.com/yousef-aman/sada-call-recorder) لتصلك التحديثات مباشرة من GitHub Releases. إن لم يفتح الرابط، الصق `https://github.com/yousef-aman/sada-call-recorder` في Obtainium يدويًا.
- **IzzyOnDroid:** مخطّط له، وغير متوفر بعد.

قد يحذّرك Play Protect عند تثبيت APK من خارج Google Play. اختر **Install anyway** (التثبيت على أي حال) أو **Don't send** (عدم الإرسال).

## الإعداد

يقودك صدى خلال هذه الخطوات الخمس عند أول تشغيل.

1. **الأذونات.** امنح الأذونات التي يطلبها صدى (حالة الهاتف، وسجل المكالمات وجهات الاتصال للأسماء، والإشعارات).
2. **تحسين البطارية.** استثنِ صدى كي لا يوقفه أندرويد والتطبيق مغلق.
3. **خيارات المطوّر وUSB debugging.** افتح *Settings > About phone > Software information* واضغط **Build number** سبع مرات. ثم افتح *Settings > Developer options* وفعّل **USB debugging**. يجب أن يبقى مفعّلًا.
4. **الاقتران.** افتح *Settings > Developer options > Wireless debugging*، واضغط على الكلمتين نفسيهما (لا المفتاح فقط) لتدخل الصفحة، وفعّله، ثم اضغط **Pair device with pairing code**. يظهر رمز من 6 أرقام. في صدى اضغط **بدء الاقتران** واكتب الرمز في إشعار صدى.
5. **تشغيل المحرّك.** اضغط **تشغيل** في صدى. يشغّل المحرّك في نحو ثانيتين ويطفئ Wireless debugging. إن سألك أندرويد «Allow wireless debugging on this network?» فاختر **Always allow**.

نصيحة: فعّل في خيارات المطوّر **Disable adb authorization timeout**، وإلا قد ينتهي الاقتران بعد 7 أيام دون استخدام.

## المتطلبات والقيود

- أندرويد 13 أو أحدث (minSdk 33)، وأجهزة arm64 فقط.
- **يجب أن تبقى خيارات المطوّر وUSB debugging مفعّلة.** المحرّك يعمل داخل مجموعة عمليات adbd، فإذا توقف adbd توقف المحرّك. وحين يملك صدى الإذن `WRITE_SECURE_SETTINGS` يعيد تفعيل USB debugging بنفسه.
- يلزم Wi-Fi مرة واحدة بعد كل إعادة تشغيل لتشغيل المحرّك. ويمكن تعليم الشبكة بـ**Always allow** لـWireless debugging.
- المكالمات الهاتفية العادية فقط. لا تُسجَّل مكالمات واتساب ولا غيرها من مكالمات VoIP.
- قد تمنع بعض الشركات صوت المكالمات. نرجو [الإبلاغ عن جهازك](#التوافق).

> **تنبيه قانوني.** تختلف قوانين التسجيل من بلد إلى آخر، وكثير منها يشترط موافقة جميع أطراف المكالمة. أنت المسؤول عن استخدام صدى بصورة قانونية، ولا يتحمل المؤلف أي مسؤولية عن إساءة الاستخدام.

## أسئلة شائعة

**هل أحتاج روت؟**
لا.

**هل أحتاج Shizuku؟**
لا. صدى يقترن مع Wireless debugging بنفسه، ويعيد استخدام شيفرة اقتران ADB المفتوحة من Shizuku فقط.

**هل يستهلك البطارية؟**
المحرّك خامل بين المكالمات. لا يعمل صدى فعليًا إلا أثناء تسجيل مكالمة، وثوانٍ بعد الإقلاع أو الاتصال بالـWi-Fi لإعادة تشغيل المحرّك.

**هل إبقاء USB debugging مفعّلًا خطر أمني؟**
USB debugging وحده لا يدخل منه أحد: يحتاج الحاسوب أو التطبيق إلى مفتاح مفوَّض، وWireless debugging مطفأ إلا ثوانيَ يحتاجها صدى. ومحرّك صدى لا يقبل الأوامر إلا عبر Binder من صدى نفسه. ومع ذلك فإبقاء خيارات المطوّر مفعّلة مقايضة، فاستعمل قفل شاشة ولا تفوّض حواسيب لا تثق بها.

**لماذا أحتاج Wi-Fi بعد إعادة التشغيل؟**
أندرويد لا يسمح بتشغيل Wireless debugging إلا عند الاتصال بشبكة Wi-Fi. ويحتاجه صدى لحظات ليعيد تشغيل المحرّك.

**هل يسجّل مكالمات واتساب أو VoIP؟**
لا. المكالمات الهاتفية العادية فقط.

## الخصوصية

صدى يعمل دون اتصال بالكامل. التسجيلات تُخزَّن على جهازك في `Recordings/Sada` ولا يُرفع شيء إلى أي مكان.

يملك صدى إذن `INTERNET` فقط ليتخاطب مع خدمة `adbd` في جوالك نفسه: اتصال ADB عبر العنوان الداخلي للجوال (loopback)، ويُكتشف المنفذ عبر mDNS على شبكتك المحلية. لا اتصال بالإنترنت، ولا تحليلات، ولا حسابات.

## التوافق

| الجهاز | أندرويد | الواجهة | الحالة |
| --- | --- | --- | --- |
| Samsung Galaxy Note20 Ultra | 13 | One UI | يعمل، يُسجَّل الطرفان |

جرّبت صدى على جوال آخر؟ [أبلغ عن جهازك](https://github.com/yousef-aman/sada-call-recorder/issues/new?template=device_report.yml) سواء عمل أو لم يعمل.

## البناء من المصدر

تحتاج JDK 21 وAndroid SDK وNDK بالإصدار `27.0.12077973` وCMake بالإصدار `3.22.1`. ويجد Gradle مكان SDK عبر متغيّر البيئة `ANDROID_HOME` أو سطر `sdk.dir` في `local.properties`.

```bash
git clone https://github.com/yousef-aman/sada-call-recorder.git
cd sada-call-recorder
./gradlew testDebugUnitTest lintDebug assembleDebug
```

يُكتب ملف APK التجريبي في `app/build/outputs/apk/debug/`. التفاصيل في [CONTRIBUTING.md](CONTRIBUTING.md).

## المساهمة

نرحّب ببلاغات الأخطاء وتقارير الأجهزة والترجمات وطلبات الدمج. اقرأ [CONTRIBUTING.md](CONTRIBUTING.md) أولًا. أبلغ عن المشكلات الأمنية سرًّا كما في [SECURITY.md](SECURITY.md). ويُتوقع من كل مشارك الالتزام بـ[مدونة السلوك](CODE_OF_CONDUCT.md).

## الشكر والمصادر

يبني صدى على أعمال آخرين. نصوص الرخص الكاملة في `app/src/main/assets/licenses/` والإسنادات في [NOTICE](NOTICE).

- [scrcpy-server](https://github.com/Genymobile/scrcpy) 5.0.1 (Apache-2.0، Genymobile / Romain Vimont)
- [Shizuku](https://github.com/RikkaApps/Shizuku) 13.6.0 شيفرة اقتران ADB (Apache-2.0، RikkaApps)
- BoringSSL (OpenSSL / ISC)
- [Bouncy Castle](https://www.bouncycastle.org/) 1.70 (MIT)
- [HiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass) 6.1 (Apache-2.0، LSPosed)
- AndroidX وJetpack Compose وMedia3 (Apache-2.0)

## الرخصة

[Apache License 2.0](LICENSE).

## المؤلف

من تطوير [يوسف أمان](https://yousefaman.com).

</div>
