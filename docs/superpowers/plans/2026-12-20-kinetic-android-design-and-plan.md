# KINETIC (كينتيك) — Creative Brand Identity, Design System & Android Build Plan

> **الفلسفة الأساسية:** تطبيق رياضي احترافي يبدو وكأنه مصمم في استوديو **Nike / Strava / Whoop** — **صفر علامات ذكاء اصطناعي** (ممنوع كلمة `AI`، ممنوع أيقونات النجوم `✨`، ممنوع الروبوتات، ممنوع التدرجات البنفسجية أو النيون، ممنوع الكروت المتكررة المملة). كل شيء مكتوب بصوت **مدرب حقيقي محترف**.

---

## 1. الهوية البصرية (Brand Identity & Zero-AI Copy Rules)

- **اسم التطبيق:** **KINETIC** (بالعربي: **كينتيك**)
- **الشعار (Concept):** خطان متوازيان يرمزان لمسار التراك (Track Lanes) وأوزان الجيم المصفوفة، بسيط وقوي بدون أي زخرفة.
- **اللغة والنبرة (Voice & Tone — Zero AI Tells):**

| ❌ ممنوع يظهر للمستخدم | ✅ البديل في KINETIC |
| :--- | :--- |
| FitTrack AI | **KINETIC — كينتيك** |
| AI Coach / اسأل الـ AI | **المدرب الشخصي / اسأل الكابتن** |
| Generate Plan with AI | **صمّم جدولي** |
| تقدير تقريبي بالـ AI | **حساب سريع — عدّل الجرامات براحتك** |
| Instant AI Swap | **بدّل التمرين** |
| Weekly AI Check-in | **مراجعة الأسبوع** |
| Smart Quota Remaining | **طلبات التخصيص اليومية المتبقية** |
| ✨ أي أيقونة Sparkle أو Robot | أيقونات هندسية رياضية (Barbell, Flame, Timer, Fork, MapPin, Play) |

---

## 2. نظام الألوان (Chalk & Cast-Iron Palette)

اختارنا باليت مستوحاة من **طباشير الجيم الأبيض (Chalk)، حديد الأوزان (Cast Iron)، وبرتقالي مسار التراك (Olympic Signal Orange)** — مميزة جداً وملهاش أي علاقة بالثيم الأسود+الأخضر النيون أو البنفسجي التقليدي.

### Light Mode (الافتراضي — واضح تحت إضاءة النهار والجيم)
| Token | Hex | الدور |
| :--- | :--- | :--- |
| `color_chalk_bg` | `#F6F7F4` | خلفية الشاشات (أبيض طباشيري بارد ومريح للعين) |
| `color_plate_surface` | `#FFFFFF` | الأسطح المرتفعة (بحدود `1dp` `#E2E5E8` بدون ظلال ثقيلة) |
| `color_iron_ink` | `#14191F` | النص الأساسي والأرقام الكبيرة (حديد داكن بارد) |
| `color_slate_muted` | `#5B6570` | النص الثانوي والتوقيتات |
| `color_signal_orange` | `#E8541E` | اللون الأساسي للأفعال والتمرين الحي (Olympic Signal Orange) |
| `color_hairline` | `#E2E5E8` | خطوط الفصل الرفيعة |

### Dark Mode (وضع الجيم الليلي)
| Token | Hex | الدور |
| :--- | :--- | :--- |
| `color_chalk_bg` | `#101419` | خلفية Gunmetal Iron |
| `color_plate_surface` | `#181E26` | أسطح البطاقات |
| `color_iron_ink` | `#F2F5F8` | النص الأساسي |
| `color_slate_muted` | `#8F9AA6` | النص الثانوي |
| `color_signal_orange` | `#FF6A33` | اللون الأساسي (معدّل للتباين العالي على الداكن) |
| `color_hairline` | `#262F3A` | خطوط الفصل |

### ألوان الماكروز الوظيفية (هادئة وواضحة)
- **البروتين (Protein Cobalt):** `#1D63DC`
- **الكارب (Carbs Amber):** `#D98A16`
- **الدهون (Fats Forest):** `#2E7D5B`
- **المياه (Hydration Sky):** `#0E9AA7`

---

## 3. الخطوط والتايبوجرافي (Typography)
- **العربي (RTL):** `Cairo` (أوزان `400`, `600`, `700`, `800`) — هندسي حديث ومقروء جداً على الموبايل.
- **الأرقام واللاتيني:** `Plus Jakarta Sans` (مع `fontFeatureSettings="tnum"` لكل عدادات السعرات والأوزان والتايمر عشان الأرقام متتهزش وقت العد!).
- **ممنوع:** Labels بـ ALL-CAPS، ممنوع تلوين كلمة واحدة جوه عنوان بلون مختلف، ممنوع استخدام النقطة الوسطى (`·`) للزخرفة.

---

## 4. الفكرة الإبداعية الرئيسية: "شريط اليوم الحي — The Live Fuel & Session Tape"

بدلاً من تطبيقات الجيم التقليدية المليانة 6 كروت مربعة زي بعض:

### شاشة اليوم (`Today`)
```text
┌─────────────────────────────────────────────┐
│  كينتيك                         [🔥 12 يوم] │
│                                             │
│       متبقي لهدفك اليوم                     │
│             1,140                           │  ← رقم ضخم tabular numerals
│      ╱━━━━━━━━━━━━━━━━━━━╲                  │  ← قوس حديدي ناعم (Kinetic Arc)
│                                             │
│  بروتين   ▓▓▓▓▓▓░░░░  94 / 160 جم          │  ← أشرطة مسطحة رفيعة
│  كارب     ▓▓▓▓▓░░░░░  140 / 260 جم         │
│  دهون     ▓▓▓▓▓▓▓░░░  42 / 64 جم           │
│                                             │
│  ● 09:00  فطار — بيض وعيش بلدي       ✓ 520 │  ← Timeline Tape متصلة بخط
│  │                                          │
│  ● 14:30  غداء — فراخ ورز بسمتي      + سجّل │
│  │                                          │
│  ◉ 18:00  تمرين دفع (صدر وتراي)  [ابدأ ▶]  │  ← العنصر الحي بلون Signal Orange
│  │                                          │
│  ○ 21:00  عشاء — تونة وبطاطس               │
│                                             │
│  [+ وجبة سريعة]        [+ 250 مل مياه 💧]   │
├─────────────────────────────────────────────┤
│   اليوم    البرامج    المكتبة    المطاعم    │  ← Bottom Navigation هادئ
└─────────────────────────────────────────────┘
```

### مشغل التمرين الحي (`Active Workout Player` — YouTube Playlist Style)
- **شاشة مقسومة بوضوح:**
  - **أعلى (16:9 Stage):** تبديل سلس بين **`صور`** (أنيميشن 2-Frame من `free-exercise-db` شغال 100% أوفلاين) و **`فيديو`** (`wger` MP4 أو يوتيوب).
  - **وسط:** اسم التمرين + شريط خافت لآخر وزن شيلته (**"المرة اللي فاتت: 60 كجم × 10 — جرب 62.5"**) + جدول المجموعات بأزرار `+` و `-` ضخمة تناسب الإيد في الجيم!
  - **أسفل (Sticky Queue):** تايمر الراحة الذكي (Foreground Service + هزة خفيفة عند الانتهاء) + سحب لأعلى لفتح **"التالي في التمرينة"** (Up Next Playlist Queue) + زر **`بدّل`**.

### قواعد الحركة والتفاعل (`emil-design-eng`)
- **استجابة الضغط (Tactile Press):** كل زر وكارت قابل للضغط بينزل `scale(0.97)` في `120ms` بـ `DecelerateInterpolator(2.2f)` مع `HapticFeedbackConstants.VIRTUAL_KEY`.
- **تجنّب الحركات المزعجة:** مفيش `scale(0)`، مفيش fade-in متكرر لكل عنصر عند التمرير، وكل حركة UI أقل من `250ms`.
- **دعم Motion Reduced:** احترام إعداد `ANIMATOR_DURATION_SCALE` في النظام.

### ويدجت الشاشة الرئيسية (`TodayScheduleWidgetProvider`)
- تصميم `4×2` قابل للتكبير لـ `4×4`: خلفية Slate داكنة/فاتحة متوافقة مع النظام، تعرض السعرات/البروتين المتبقي + الحدث القادم (`18:00 تمرين دفع ▶`) + زر `+` لتسجيل المياه أو وجبة فوراً — **أوفلاين 100% من Room**.

---

## 5. خطة بناء تطبيق الأندرويد (Java 17 — بدون Android Studio)

### بيئة البناء المحلية (`D:\Android`)
- **JDK:** Eclipse Temurin OpenJDK 17 (`winget`).
- **Android SDK:** Command-Line Tools في `D:\Android\Sdk` مع `platform-tools`, `platforms;android-35`, `build-tools;35.0.0`.
- **البناء:** `.\gradlew.bat assembleDebug` (بدون حاجة لتثبيت Android Studio إطلاقاً!).

### هيكل الكود (`android/app/src/main/java/com/kinetic/app/`)
```text
android/
├── build.gradle / settings.gradle / gradle.properties
├── gradlew.bat / gradle/wrapper/
└── app/
    ├── build.gradle                  # Java 17, compileSdk 35, minSdk 24, ViewBinding, Room 2.8.5, Retrofit 3, WorkManager 2.12.0, Tink
    └── src/main/
        ├── AndroidManifest.xml       # RTL, SCHEDULE_EXACT_ALARM (NO USE_EXACT_ALARM!), POST_NOTIFICATIONS, Camera, Widget Receiver
        ├── assets/
        │   ├── exercises_seed.json   # Offline exercise catalog
        │   └── arabic_foods_seed.json
        ├── res/
        │   ├── values/colors.xml, themes.xml, strings.xml (EN)
        │   ├── values-ar/strings.xml (AR RTL — Zero AI terms!)
        │   ├── values-night/colors.xml, themes.xml
        │   ├── layout/               # Activity & Fragment XML layouts + Widget layouts
        │   ├── drawable/             # Custom vector icons, Track Logo, Arc gauge drawables
        │   └── xml/                  # today_widget_info.xml
        └── java/com/kinetic/app/
            ├── KineticApp.java       # Application class, notification channels, background init
            ├── data/
            │   ├── local/            # Room 2.8.5 AppDatabase, Entities, DAOs (offline source of truth)
            │   ├── prefs/            # Google Tink + Keystore encrypted token store
            │   ├── remote/           # Retrofit 3 KineticApiService + DTOs + AuthInterceptor
            │   └── sync/             # DeltaSyncWorker (WorkManager) + MediaPrefetchWorker
            ├── domain/
            │   └── MacroCalculator.java # Local Mifflin-St Jeor (Guest & Offline)
            ├── ui/
            │   ├── main/             # MainActivity (Bottom Nav: اليوم / البرامج / المكتبة / المطاعم)
            │   ├── today/            # TodayFragment (Kinetic Arc Gauge + Fuel & Session Tape)
            │   ├── playlists/        # PlaylistsFragment + PlaylistDetailActivity (YouTube-style bundle)
            │   ├── player/           # ActiveWorkoutActivity + RestTimerService (Foreground)
            │   ├── library/          # ExerciseLibraryFragment + ExerciseDetailSheet (2-frame loop)
            │   ├── nutrition/        # QuickLogSheet (Arabic search + Barcode + Free-text) + BarcodeScannerActivity
            │   ├── restaurants/      # RestaurantsFragment (Healthy spots -> Restaurant Playlist)
            │   ├── calendar/         # CalendarActivity (Rules + Occurrences + AlarmManager)
            │   ├── onboarding/       # Guest-first OnboardingActivity (Macros + Injuries/Allergies)
            │   ├── coach/            # CoachSheet (Build Plan / Ask Coach / Weekly Check-in)
            │   └── views/            # KineticArcView (Custom Canvas gauge) + TactileTouchListener
            ├── reminders/            # AlarmScheduler, ReminderReceiver, BootCompletedReceiver
            └── widget/               # TodayScheduleWidgetProvider + ScheduleWidgetService
```

### مراحل التنفيذ المتتابعة:
1. **Phase A (الآن):** تهيئة مشروع Android Java 17 كامل + الثيم الأسطوري (`KINETIC` Chalk & Cast-Iron RTL/LTR) + `KineticArcView` + `TactileTouchListener` + `Room 2.8.5` (مع Seed أوفلاين للتمارين والأكلات المصرية) + `MacroCalculator` + شاشة **اليوم (Today Fuel & Session Tape)** + **مكتبة التمارين الأوفلاين** + **البلاي ليستس** + **مشغل التمرين الحي** + **ويدجت الشاشة الرئيسية (`TodayScheduleWidgetProvider`)** + تجميع أول ملف **`.apk`** فعلي قابل للتثبيت!
2. **Phase B:** ماسح الباركود (`CameraX` + `ML Kit`) + ربط الشبكة (`Retrofit 3` + `Google Tink` + `DeltaSyncWorker` + `Guest-to-Cloud Migration`).
3. **Phase C:** الكالندر وتنبيهات `AlarmManager` المتوافقة مع Google Play + `BootCompletedReceiver` + أزرار `"تم الأكل ✓"` و `"+250 مل"` من الإشعار.
4. **Phase D:** شاشات **المدرب الشخصي** (`صمّم جدولي` / `اسأل الكابتن` / `مراجعة الأسبوع`) + اكتشاف **المطاعم الصحية** + مشاركة واستيراد الأكواد `FT-XXXXXX`.
