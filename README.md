<div align="center">
  <img src="docs/logo.svg" alt="Open Download Logo" width="96" height="96" />
  <h1>Open Download</h1>
  <p>تطبيق أندرويد بسيط وأنيق بواجهة Material Design 3 لتنزيل الفيديوهات والصوتيات عبر <strong>yt-dlp</strong> ودمجها عبر <strong>FFmpeg</strong> في الخلفية.</p>
</div>

## المميزات الأساسية
- **واجهة واحدة مركّزة:** لصق سريع للرابط، اختيار الجودة الأساسية (أفضل جودة، 720p، 480p، أو صوت فقط)، وبدء التحميل مباشرة.
- **إدارة تلقائية للأداتين:** فحص تلقائي عند التشغيل الأول لجاهزية `yt-dlp` و`FFmpeg` مع شريط تقدم واضح للتثبيت والتحديث.
- **تحديث بنقرة واحدة:** زر **تحديث الأداتين** لجلب أحدث إصدار من `yt-dlp` في الخلفية والتحقق من جاهزية `FFmpeg`.
- **توافق كامل مع أندرويد الحديث:** حفظ مباشر في مجلد `Downloads/OpenDownload` مع دعم Scoped Storage (Android 10+) وطلب الصلاحية تلقائيًا للإصدارات الأقدم
- .


## صورة من التطبيق
<p align="center">
  <img src="docs/screenshot.png" alt="Open Download Screenshot" width="280" />
</p>
---
## 🤍 كلمة شكر ودعاء
> **هذا العمل خالصٌ لوجه الله الكريم، مجاني ومفتوح المصدر للجميع.**  
> إن وجدتَ فيه نفعًا أو فائدة، فلا تنسَنا من صالح دعائك بظهر الغيب.

---

## 👨‍💻 المطور والحقوق
<p align="center">
  <strong>تطوير:</strong> محمد رمضان محمد<br/>
  <sub>مرخّص بموجب رخصة البرمجيات الحرة <strong>GPL-3.0</strong> — متاح للاستخدام والتطوير مع حفظ حقوق المطور والمصدر.</sub>
</p>

## البناء التلقائي (GitHub Actions)
المشروع مهيأ بالكامل للبناء التلقائي عبر `.github/workflows/build-apk.yml`.
عند كل `push` على فرع `main` أو تشغيل يدوي (`workflow_dispatch`)، يقوم GitHub ببناء ملف `app-debug.apk` ورفعه ضمن **Artifacts**.

## البناء المحلي
```bash
git clone https://github.com/<your-username>/Open-Download.git
cd Open-Download
gradle assembleDebug
```
