# البناء والتثبيت

## تثبيت جاهز على الهاتف
1. افتح فرع `builds` في المستودع ونزّل `JewelReelsPro.apk`.
2. اضغط الملف على الهاتف واسمح لمتصفحك أو مدير الملفات بـ«تثبيت تطبيقات غير معروفة».
3. إن ظهر تحذير Play Protect فسببه أن التطبيق ليس من المتجر.

## التوقيع: خطوة تُنفَّذ مرة واحدة
يقبل أندرويد التحديث فوق النسخة المثبتة فقط إذا كان التوقيع نفسه. من دون مفتاح ثابت يوقّع كل بناء بمفتاح مؤقت مختلف، فيلزم حذف التطبيق (ومشاريعه) قبل كل تحديث.

المفتاح لا يوضع داخل المستودع أبداً. أنشئه على جهازك:

```
keytool -genkeypair -keystore personal.jks -alias jewelreels -keyalg RSA -keysize 3072 -validity 20000
base64 -w0 personal.jks
```

ثم في GitHub: Settings ← Secrets and variables ← Actions ← New repository secret:

| الاسم | القيمة |
|---|---|
| `SIGNING_KEYSTORE_BASE64` | ناتج أمر base64 |
| `SIGNING_STORE_PASSWORD` | كلمة مرور المفتاح |

احتفظ بنسخة من `personal.jks` في مكان آمن: ضياعه يعني إعادة التثبيت من الصفر.

## البناء على الكمبيوتر
يلزم Android Studio (Ladybug أو أحدث) مع JDK 17 وAndroid SDK 35. افتح مجلد المشروع، ثم Run، أو من الطرفية:

```
./gradlew :core:test :app:assembleRelease
```

الناتج في `app/build/outputs/apk/release/`.

## الاختبارات
- `./gradlew :core:test` اختبارات المنطق، بلا هاتف.
- `./gradlew :app:connectedDebugAndroidTest` الاختبارات الفعلية على هاتف موصول أو محاكٍ. **تحذير:** هذا الأمر يزيل التطبيق ومشاريعه من الهاتف بعد انتهائه.
- يشغّل GitHub الاثنين عند كل دفع، وينشر الدليل (لقطات وفيديو) في فرع `builds`.
