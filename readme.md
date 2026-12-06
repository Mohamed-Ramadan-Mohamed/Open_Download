&lt;div align=&quot;center&quot;&gt;
  &lt;img src=&quot;docs/logo.svg&quot; alt=&quot;Open Download Logo&quot; width=&quot;112&quot; height=&quot;112&quot; /&gt;
  &lt;h1&gt;Open Download&lt;/h1&gt;
  &lt;p&gt;&lt;strong&gt;تطبيق أندرويد حر ومفتوح المصدر لتنزيل الفيديوهات والصوتيات بأعلى جودة ودمجها تلقائيًا&lt;/strong&gt;&lt;/p&gt;

  &lt;p&gt;
    &lt;a href=&quot;https://github.com/Mohamed-Ramadan-Mohamed/Open_Download/releases&quot;&gt;
      &lt;img src=&quot;https://img.shields.io/badge/الإصدار-v3.0.0-2563EB?style=for-the-badge&amp;logo=github&amp;logoColor=white&quot; alt=&quot;Version 3.0.0&quot; /&gt;
    &lt;/a&gt;
    &lt;a href=&quot;LICENSE&quot;&gt;
      &lt;img src=&quot;https://img.shields.io/badge/الترخيص-GPL--3.0-16A34A?style=for-the-badge&amp;logo=gnu&amp;logoColor=white&quot; alt=&quot;License GPL-3.0&quot; /&gt;
    &lt;/a&gt;
    &lt;img src=&quot;https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84?style=for-the-badge&amp;logo=android&amp;logoColor=white&quot; alt=&quot;Android 7.0+&quot; /&gt;
    &lt;img src=&quot;https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&amp;logo=kotlin&amp;logoColor=white&quot; alt=&quot;Kotlin&quot; /&gt;
    &lt;img src=&quot;https://www.google.com/search?q=https://img.shields.io/badge/%D8%A7%D9%84%D9%84%D8%BA%D8%A7%D8%AA-50%2520%D9%84%D8%BA%D8%A9-EA580C%3Fstyle%3Dfor-the-badge&quot; alt=&quot;50 Languages&quot; /&gt;
  &lt;/p&gt;

  &lt;p&gt;
    &lt;a href=&quot;#-عن-التطبيق&quot;&gt;عن التطبيق&lt;/a&gt; •
    &lt;a href=&quot;#-مميزات-الإصدار-300&quot;&gt;المميزات&lt;/a&gt; •
    &lt;a href=&quot;#-لقطة-من-الواجهة&quot;&gt;الواجهة&lt;/a&gt; •
    &lt;a href=&quot;#-البنية-التقنية&quot;&gt;البنية التقنية&lt;/a&gt; •
    &lt;a href=&quot;#-التحميل-والتثبيت&quot;&gt;التحميل&lt;/a&gt; •
    &lt;a href=&quot;#-البناء-من-المصدر&quot;&gt;البناء المحلي&lt;/a&gt;
  &lt;/p&gt;
&lt;/div&gt;

---

## 🌟 عن التطبيق

**Open Download** هو تطبيق أندرويد عصري مبني بلغة **Kotlin** وواجهة **Material Design 3**، يجمع بين البساطة والقوة عبر محرك **`yt-dlp`** وأداة المعالجة **`FFmpeg`** لتنزيل الفيديوهات والصوتيات من مختلف المنصات ودمجها بسلاسة في الخلفية.

صُمّم التطبيق ليكون أداة موثوقة تحترم المستخدم بالكامل:

* **حر ومفتوح المصدر 100%** تحت رخصة **GNU GPL-3.0**.
* **خالي تمامًا من الإعلانات** وأي نوافذ منبثقة أو مزعجة.
* **خالي من أكواد التتبع والتجسس** ولا يجمع أو يرسل أي بيانات إلى جهات خارجية.
* **يعمل بكفاءة في الخلفية** عبر Foreground Service حتى عند إغلاق الواجهة أو مسحها من التطبيقات الحديثة.

---

## 🚀 مميزات الإصدار 3.0.0

### 🎧 ذكاء تلقائي في الصوت وجودة فائقة
* **اختيار لغة الصوت تلقائيًا:** عند تنزيل فيديو أو مقطع صوتي يحتوي على مسارات صوتية بلغات متعددة، يختار التطبيق تلقائيًا المسار المطابق للغة واجهة التطبيق، ويرجع تلقائيًا إلى الصوت الأصلي عند عدم توفرها.
* **أعلى جودة صوت مع الفيديو:** يسحب التطبيق أعلى جودة صوت متاحة تلقائيًا عندما تكون مسارات الفيديو والصوت منفصلة (كما في يوتيوب)، بينما يحتفظ بالمسار المدمج كما هو إذا كان الفيديو مدمجًا بالصوت مسبقًا.
* **جودات متعددة تلبي كل الاحتياجات:** دعم كامل لاختيار **أفضل جودة** أو الدقة المحددة من **4K (2160p)** و**2K (1440p)** و**1080p** و**720p** و**480p** و**360p** و**240p** و**144p**، بالإضافة إلى الصوت المنفرد **MP3** و**M4A** بأعلى جودة متاحة (`--audio-quality 0`).

### 📊 متابعة دقيقة وتنظيم ذكي للملفات
* **فصل مراحل التحميل بوضوح:** يعرض شريط الحالة والإشعارات المرحلة الفعلية بدقة (**جاري تحميل الفيديو** ← **جاري تحميل الصوت** ← **جاري الدمج عبر FFmpeg**) مع النسبة المئوية والوقت المتبقي التقريبي.
* **مجلدات تلقائية لقوائم التشغيل:** عند تحميل قائمة تشغيل، يُنشئ التطبيق مجلدًا باسمها داخل `Downloads/OpenDownload/` ويضع جميع مقاطعها بداخله، بينما تُحفظ الفيديوهات الفردية مباشرة في `Downloads/OpenDownload/`.

### 🔔 تجربة إشعارات متكاملة وتحديثات صامتة
* **شريط تقدم قياسي مع زر إلغاء:** تظهر نسبة التقدم في أعلى الإشعار بجانب اسم التطبيق، مع زر **إلغاء** فوري لإيقاف التحميل من مركز الإشعارات مباشرة.
* **فتح مباشر للفيديو المحمّل:** الضغط على إشعار اكتمال التنزيل ينقلك مباشرةً إلى الملف في التنزيلات لتشغيله فورًا بدلًا من فتح التطبيق.
* **تحقق صامت من التحديثات:** عند فتح التطبيق، يفحص في الخلفية وجود إصدار أحدث على GitHub Releases، وعند توفره يرسل إشعارًا برقم الإصدار يبدأ تنزيل ملف الـ **APK** تلقائيًا عند الضغط عليه.

### 🌍 دعم عالمي لـ 50 لغة
* واجهة مترجمة بالكامل إلى **50 لغة** حول العالم، مع دعم أصيل للاتجاه من اليمين إلى اليسار (**RTL**) وتحديث تلقائي للغة الواجهة حسب لغة النظام.

---

## 📱 لقطة من الواجهة

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;docs/screenshot.png&quot; alt=&quot;Open Download UI Screenshot&quot; width=&quot;290&quot; /&gt;
&lt;/p&gt;

---

## 🛠️ البنية التقنية

| الطبقة / المكون | التقنية المستخدمة |
| :--- | :--- |
| **لغة البرمجة** | Kotlin |
| **واجهة المستخدم** | Jetpack Compose + Material Design 3 |
| **محرك التنزيل والدمج** | `youtubedl-android` (`yt-dlp` + `FFmpeg`) |
| **تنفيذ المهام بالخلفية** | Foreground Service (`FOREGROUND_SERVICE_DATA_SYNC`) + Coroutines |
| **مشاركة وفتح الملفات** | Android `FileProvider` + `MediaScannerConnection` |
| **التحديثات التلقائية** | GitHub Releases REST API + Android `DownloadManager` |
| **التوافق** | Android 7.0+ (`minSdk 24` — `targetSdk 35`) |

---

## 🔐 شفافية الصلاحيات

| الصلاحية | الغرض من استخدامها |
| :--- | :--- |
| `INTERNET` / `ACCESS_NETWORK_STATE` | تنزيل الوسائط، تثبيت/تحديث المحرك، والتحقق من تحديثات التطبيق. |
| `FOREGROUND_SERVICE` / `DATA_SYNC` | استمرار التحميل والدمج بأمان في الخلفية دون توقف. |
| `POST_NOTIFICATIONS` | عرض تقدم التحميل، زر الإلغاء، وإشعارات الاكتمال والتحديثات. |
| `WRITE_EXTERNAL_STORAGE` *(API ≤ 28)* | حفظ الملفات في مجلد `Downloads/OpenDownload` على الأجهزة الأقدم. |

---

## 📦 التحميل والتثبيت

يمكنك تحميل أحدث إصدار رسمي بصيغة **APK** مباشرة من صفحة الإصدارات:

👉 **[صفحة الإصدارات الرسمية (Releases)](https://github.com/Mohamed-Ramadan-Mohamed/Open_Download/releases)**

---

## 💻 البناء من المصدر

```bash
git clone https://github.com/Mohamed-Ramadan-Mohamed/Open_Download.git
cd Open_Download
./gradlew assembleDebug
```

> كما أن المستودع مهيأ للبناء التلقائي عبر **GitHub Actions** لإنتاج ملف الـ APK تلقائيًا مع كل تحديث.

---

## 🤍 كلمة شكر ودعاء

> **هذا العمل خالصٌ لوجه الله الكريم، مجاني ومفتوح المصدر للجميع.**  
> إن وجدتَ فيه نفعًا أو فائدة، فلا تنسَنا من صالح دعائك بظهر الغيب.

---

## 👨‍💻 المطور والترخيص

&lt;div align=&quot;center&quot;&gt;
  &lt;strong&gt;تطوير:&lt;/strong&gt; محمد رمضان محمد (Mohamed Ramadan Mohamed)&lt;br/&gt;
  &lt;sub&gt;مرخّص بموجب رخصة البرمجيات الحرة &lt;strong&gt;GNU GPL-3.0&lt;/strong&gt; — متاح للاستخدام والتطوير مع حفظ حقوق المطور والمصدر.&lt;/sub&gt;
&lt;/div&gt;
