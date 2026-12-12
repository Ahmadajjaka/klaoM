# مُعلِّم PRO (MOALLEM AI)

تطبيق أندرويد متكامل للمعلمين يعمل بالذكاء الاصطناعي مباشرةً داخل الـ APK عبر **Firebase AI Logic**، مع بقاء قاعدة بيانات الصفوف والطلاب والعلامات والامتحانات **محلية 100% على جهاز كل مستخدم**.

## بناء وتثبيت APK تلقائياً عبر GitHub
1. ارفع المشروع إلى مستودع GitHub على فرع `main` أو `master` (أو شغّل البناء يدوياً من تبويب **Actions**).
2. يتم فك تشفير `debug.keystore.base64` تلقائياً وبناء ملف جاهز للتثبيت باسم **`MoallemPro-Debug.apk`** في قسم **Artifacts** ضمن نتائج GitHub Actions.
3. لإنتاج نسخة **Release APK** موقّعة بمفتاحك الخاص، أضف الأسرار التالية في مستودع GitHub (`Settings -> Secrets and variables -> Actions`):
   - `RELEASE_KEYSTORE_BASE64`: محتوى ملف `.jks` (مع alias باسم `upload`) مشفّراً بصيغة Base64.
   - `STORE_PASSWORD`: كلمة مرور مخزن المفاتيح.
   - `KEY_PASSWORD`: كلمة مرور المفتاح.

## بصمات التطبيق والجهاز لـ Firebase (للأدمن)
- عند تسجيل الدخول داخل التطبيق بحساب الأدمن (`bebbsjs587@gmail.com`)، تظهر لك نافذة تلقائية تحتوي على:
  - **SHA-1** و **SHA-256** لتوقيع التطبيق المثبّت.
  - **Package Name (`com.aistudio.moallempro.k7v4qx`)** و **Firebase Project / App ID**.
  - **App Check Debug Token** (في نسخ Debug).
- يمكنك نسخ البصمات بضغطة واحدة أو مشاركتها لإضافتها في **Firebase Console -> Project Settings -> Android App**، كما تتوفر دائماً داخل **لوحة تحكم الأدمن -> تبويب البصمات (SHA)**.
