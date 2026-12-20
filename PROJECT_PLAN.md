# 🏋️‍♂️ FitTrack AI — الخطة الهندسية الكاملة للمشروع (Master Project Plan)

> **الإصدار:** 1.0  
> **تاريخ الاعتماد:** 2026-12-20  
> **الوثيقة المرجعية للتصميم:** [2026-12-20-fittracking-design.md](docs/superpowers/specs/2026-12-20-fittracking-design.md)  
> **ستاك التطوير:** Native Android (**Java 17**) + Backend (**Node.js + TypeScript + Express 5**) + Database (**MongoDB + Mongoose**) + Cache (**Upstash Redis**)

---

## 1. الرؤية ونطاق المشروع (Vision & Scope)

**FitTrack AI** هو تطبيق لياقة وتغذية ذكي موجّه للجمهور المهتم بالجيم والصحة العامة (دعم كامل للعربية **RTL** والإنجليزية **LTR**). يجمع في تطبيق واحد سريع يعمل **أوفلاين داخل الجيم**:
- حاسبة ومتتبع يومي للسعرات والبروتين والكارب والدهون والمياه والوزن.
- مكتبة تمارين أوبن سورس ضخمة (+800 تمرين من `free-exercise-db` بصور متحركة أوفلاين + فيديوهات `wger` المجتمعية + فيديوهات يوتيوب تعليمية اختيارية).
- **نظام الـ Playlists الموحد (YouTube-Style Bundles):** كل خطة تمارين أو خطة وجبات أو قائمة مطاعم صحية تُحفظ وتُشغّل كـ Playlist تفاعلية، مع **Active Workout Player** (مشغل تمرين حي، تايمر راحة يعمل في الخلفية، تسجيل الأوزان والعدّات، ومتابعة **Progressive Overload**).
- **مدرب وخبير تغذية AI مجاني ومستقر:** بوابة ذكاء اصطناعي في Node.js تدير **5 مفاتيح OpenRouter مجانية** بالتناوب التلقائي (عند انتهاء كوتا أي مفتاح ينتقل تلقائياً للتالي) مع تحويل تلقائي على **Groq**، ومحمية بـ **Smart Quota Shield** (كاش ذكي + حدود عادلة لكل مستخدم + فلتر أمان للإصابات والحساسية).
- **اكتشاف الوجبات والمطاعم الصحية:** تسجيل أكل من قاعدة أكل عربي/مصري جاهزة، أو بالباركود (`Open Food Facts`)، أو البحث العالمي (`USDA`)، أو وصف الوجبة بالعامية للـ AI، بالإضافة للبحث عن مطاعم أكل صحي وترشيح أكلات من المنيو وإضافتها إلى **Restaurant Playlist**.
- **كالندر وتنبيهات دقيقة + Widget على الشاشة الرئيسية للهاتف:** تقويم يومي/أسبوعي لمواعيد الأكل والتمرين وشرب المياه، وويدجت أصلية على شاشة الأندرويد تعرض جدول اليوم والسعرات/البروتين المتبقي مع تشغيل مباشر للتمرين أو تسجيل الوجبة بضغطة واحدة.
- **مشاركة الـ Playlists:** كود مشاركة ثابت (`FT-XXXXXX`) ورابط معاينة يعمل على واتساب لاستيراد خطط التمارين أو المطاعم بين المستخدمين.

---

## 2. المعمارية العامة (System Architecture)

```mermaid
flowchart TB
    subgraph Mobile["Android App (Java 17 — MVVM — Offline-First)"]
        M_UI["Material 3 UI (AR RTL / EN LTR)"]
        M_Player["Active Workout Player\n(2-Frame Loop + Media3 + YouTube)"]
        M_Scan["Barcode Scanner (CameraX + ML Kit)"]
        M_Widget["Home Screen Widget\n(AppWidgetProvider + RemoteViewsService)"]
        M_Alarm["Exact Reminders (AlarmManager + BootReceiver)"]
        M_Room[("Room SQLite 2.8.5\n(Local Source of Truth)")]
        M_Tink["Google Tink + Android Keystore\n(Encrypted JWT Store)"]
        M_Sync["WorkManager Sync & Media Prefetcher"]

        M_UI --> M_Room
        M_Player --> M_Room
        M_Widget --> M_Room
        M_Alarm --> M_Room
        M_Scan --> M_Sync
        M_Sync <--> M_Room
        M_Sync --> M_Tink
    end

    subgraph Server["Node.js Backend (TypeScript + Express 5)"]
        S_GW["REST API Gateway\n(Helmet, Zod, JWT, NoSQL Sanitize)"]
        S_Auth["Auth & Lifecycle\n(Argon2id, OTP, Google OAuth, Play Account Deletion)"]
        S_Sync["Delta Sync Engine (UUID + LWW)"]
        S_Cat["Exercise & Food/Restaurant Aggregator"]
        S_Share["Immutable Playlist Share & HTML Preview"]
        S_Shield["Smart AI Quota Shield\n(Safety-Aware Cache + Per-User Budget)"]
        S_AI["AI Multi-Key Rotation Engine\n(5 OpenRouter Keys -> Groq Multi-Model -> Fallback)"]
        S_Mongo[("MongoDB + Mongoose\n(Atlas M0 Free Tier)")]
        S_Redis[("Upstash Redis\n(Cache, Circuit Breaker, Quotas)")]

        S_GW --> S_Auth --> S_Mongo
        S_GW --> S_Sync --> S_Mongo
        S_GW --> S_Cat --> S_Mongo
        S_GW --> S_Share --> S_Mongo
        S_GW --> S_Shield --> S_AI
        S_Shield --> S_Redis
        S_AI --> S_Redis
    end

    subgraph External["Free APIs & Open-Source Data"]
        E_OR["OpenRouter API (5 Keys, :free only)"]
        E_Groq["Groq API (Per-Model Free Buckets)"]
        E_OFF["Open Food Facts v2"]
        E_USDA["USDA FoodData Central"]
        E_OSM["OpenStreetMap Overpass"]
        E_Ex["free-exercise-db + wger"]
    end

    M_Sync <==>|HTTPS JSON| S_GW
    S_AI --> E_OR
    S_AI --> E_Groq
    S_Cat --> E_OFF
    S_Cat --> E_USDA
    S_Cat --> E_OSM
    S_Mongo -. Seed .-> E_Ex
```

---

## 3. بوابة الـ AI وتدوير الـ 5 مفاتيح (AI Rotation Engine)

```mermaid
sequenceDiagram
    participant App as Android App
    participant Shield as Quota Shield (Redis)
    participant Router as AI Rotation Engine
    participant OR as OpenRouter Pool (Keys 1..5)
    participant Groq as Groq Multi-Model Pool
    participant Safe as Zod + Safety Filter

    App->>Shield: POST /api/v1/ai/generate-workout-playlist
    Shield->>Shield: Check verified user + daily budget (2/day)
    alt Safe Cache Hit (no injuries/allergies & variation=0)
        Shield-->>App: Return cached plan (0 AI quota used!)
    else Cache Miss or Personalized Safety Required
        Shield->>Router: Dispatch task (HEAVY_PLAN)
        loop OpenRouter Key 1..5 (skip keys in Redis cooldown)
            Router->>OR: POST /chat/completions (:free model only)
            alt 200 OK
                OR-->>Router: Structured JSON
            else 429 / 402 / 5xx
                Router->>Router: Mark key slot COOLDOWN in Redis, rotate next key
            end
        end
        alt All 5 OpenRouter keys exhausted/cooled down
            Router->>Groq: Fallback across Groq model families
        end
        Router->>Safe: Validate JSON (Zod) + validate exercise IDs + filter injuries
        Safe-->>App: Validated Workout Program Playlists + X-AI-Remaining-Daily
    end
```

### قواعد التوجيه الذكي (Task-Based Routing):
- **المهام السريعة (Groq أولاً -> OpenRouter 1..5):**
  - حساب سعرات الأكل الموصوف بالعامية (`parse-meal`)
  - الاستبدال الفوري لتمرين أو وجبة (`swap-exercise`, `swap-meal`)
  - أسئلة المدرب السريعة (`coach-ask`)
- **المهام الثقيلة (OpenRouter 1..5 بالتناوب -> Groq -> قالب أوفلاين احتياطي):**
  - توليد برنامج التمارين الأسبوعي (`generate-workout-playlist`) — طلب واحد يولّد كل أيام الأسبوع بـ JSON مضغوط
  - توليد خطة وجبات يومية (`generate-meal-playlist`)
  - ترشيح المطاعم الصحية والطلبات (`discover-restaurants`)
  - المراجعة الأسبوعية الذكية للوزن (`weekly-checkin`)

---

## 4. تصميم قاعدة البيانات — MongoDB Collections & Indexes

كل المستندات القابلة للمزامنة تستخدم `UUIDv4` كنص في `_id` لتطابق مباشرةً مفاتيح Android Room بدون تعارضات ID:

| Collection | أهم الحقول | الـ Indexes الأساسية |
| :--- | :--- | :--- |
| `users` | `_id`, `email`, `emailVerifiedAt`, `passwordHash`, `googleSub`, `refreshTokenHash`, `role` | `email` (unique), `googleSub` (unique sparse) |
| `auth_otps` | `email`, `purpose`, `codeHash`, `expiresAt`, `attempts` | `expiresAt` (**TTL Index** auto-delete), `(email, purpose)` |
| `user_profiles` | `_id (=userId)`, `gender`, `birthYear`, `heightCm`, `weightKg`, `activityLevel`, `goal`, `splitPreference`, `equipment[]`, `injuries[]`, `allergies[]`, `dietType`, `dailyCalories/Protein/Carbs/Fat/Water`, `waterReminder{}`, `language` | `_id` |
| `exercises` | `_id (slug)`, `nameEn`, `nameAr`, `primaryMuscles[]`, `secondaryMuscles[]`, `equipment`, `level`, `category`, `instructionsEn[]`, `instructionsAr[]`, `imageUrls[]`, `wgerVideoUrl`, `youtubeVideoId`, `attribution` | `primaryMuscles`, `equipment`, text index (`nameEn`, `nameAr`) |
| `playlists` | `_id`, `userId`, `type`, `programGroupId`, `dayIndex`, `title`, `description`, `source`, `metadata{}`, `updatedAt`, `deletedAt` | `(userId, updatedAt)`, `(userId, type)` |
| `playlist_items` | `_id`, `userId`, `playlistId`, `position`, `itemType`, `exerciseId`, `title`, `payload{}`, `updatedAt`, `deletedAt` | `(playlistId, position)`, `(userId, updatedAt)` |
| `shared_playlist_snapshots` | `_id (=shareCode)`, `type`, `title`, `description`, `itemsSnapshot[]`, `ownerUserId`, `createdAt` | `_id` |
| `workout_sessions` | `_id`, `userId`, `playlistId`, `startedAt`, `endedAt`, `totalVolumeKg`, `notes`, `updatedAt`, `deletedAt` | `(userId, startedAt desc)`, `(userId, updatedAt)` |
| `workout_set_logs` | `_id`, `userId`, `sessionId`, `exerciseId`, `setNumber`, `weightKg`, `reps`, `completed`, `updatedAt`, `deletedAt` | `(userId, exerciseId, updatedAt desc)`, `(sessionId)` |
| `food_items` | `_id`, `userId (null=global)`, `barcode`, `nameEn`, `nameAr`, `source`, `servingSizeG`, `calories/protein/carbs/fatPer100g`, `updatedAt`, `deletedAt` | `barcode` (sparse), `(userId, updatedAt)`, text (`nameEn`, `nameAr`) |
| `food_logs` | `_id`, `userId`, `logDate`, `mealSlot`, `foodName`, `foodItemId`, `grams`, `calories`, `proteinG`, `carbsG`, `fatG`, `isAiEstimated`, `updatedAt`, `deletedAt` | `(userId, logDate)`, `(userId, updatedAt)` |
| `water_logs` | `_id`, `userId`, `logDate`, `amountMl`, `loggedAt`, `updatedAt`, `deletedAt` | `(userId, logDate)`, `(userId, updatedAt)` |
| `body_metrics_logs` | `_id`, `userId`, `logDate`, `weightKg`, `waistCm`, `chestCm`, `armCm`, `updatedAt`, `deletedAt` | `(userId, logDate desc)`, `(userId, updatedAt)` |
| `schedule_rules` | `_id`, `userId`, `eventType`, `title`, `playlistId`, `playlistItemId`, `mealSlot`, `macroSnapshot{}`, `startDate`, `scheduledTime`, `recurrenceDaysMask`, `reminderEnabled`, `updatedAt`, `deletedAt` | `(userId, updatedAt)` |
| `schedule_occurrences` | `_id`, `userId`, `ruleId`, `occurrenceDate`, `status`, `rescheduledTime`, `linkedLogId`, `updatedAt`, `deletedAt` | `(userId, occurrenceDate)`, `(ruleId, occurrenceDate)` unique |

---

## 5. خريطة مراحل التنفيذ الـ 5 (5-Milestone Roadmap)

### 🔹 Milestone 1 — Node.js Backend Core, MongoDB & AI 5-Key Gateway *(قيد التنفيذ الآن)*
> الخطة التفصيلية (TDD): [2026-12-20-milestone-1-backend-core.md](docs/superpowers/plans/2026-12-20-milestone-1-backend-core.md)
- [ ] تهيئة مشروع `backend/` (TypeScript + Express 5 + Mongoose + Zod + Vitest + `mongodb-memory-server`)
- [ ] بناء الـ 15 MongoDB Models بالـ Indexes والـ TTL
- [ ] نظام المصادقة الكامل (Argon2id + Email OTP + JWT Access/Refresh Rotation + Google OAuth + صفحة حذف الحساب لـ Google Play)
- [ ] سكربت Seed مكتبة التمارين (`free-exercise-db` + `wger`) + قاعدة الأكل المصري/العربي + بحث `Open Food Facts` و`USDA`
- [ ] محرك المزامنة الأوفلاين (`POST /sync/push` و`GET /sync/pull`) + حاسبة الماكروز
- [ ] محرك تدوير الـ 5 مفاتيح OpenRouter + Groq Failover + Circuit Breaker + Smart Quota Shield + Safety Filter
- [ ] جميع Endpoints الـ AI (برامج التمارين، خطط الأكل، تحليل الأكل العامي، الاستبدال الفوري، المطاعم الصحية بـ Overpass، سؤال المدرب، المراجعة الأسبوعية) + مشاركة الـ Playlists (`GET /p/:code` + `assetlinks.json`)

### 🔹 Milestone 2 — Android Java Foundation, Offline Room DB & Sync Engine
- [ ] تهيئة مشروع `android/` بـ Java 17 (`compileSdk 35`, `minSdk 24`, Room `2.8.5`, Retrofit `3.0.0`, WorkManager `2.12.0`, Google Tink, Material 3 RTL/LTR)
- [ ] وضع الزائر (Guest Mode) + Onboarding + حاسبة السعرات/البروتين + إدخال الإصابات والحساسية
- [ ] شاشات التسجيل/OTP/Google Sign-In + دمج بيانات الزائر مع الحساب عند الدخول
- [ ] متصفح مكتبة التمارين الأوفلاين (بحث عربي/إنجليزي، فلترة بالعضلة والأدوات، عرض 2-frame animation)
- [ ] Background Sync Worker (`WorkManager`)

### 🔹 Milestone 3 — Nutrition Tracker, Barcode Scanner & Colloquial AI Logger
- [ ] لوحة اليوم الرئيسية (الدوائر التفاعلية للسعرات والبروتين والكارب والدهون والمياه)
- [ ] البحث السريع في قاعدة الأكل المصري/العربي + Open Food Facts + USDA + إضافة أكلات خاصة بالمستخدم
- [ ] ماسح الباركود بالكاميرا (`CameraX 1.4.1` + `ML Kit Barcode 17.3.0`)
- [ ] تسجيل الوجبة بالكلام العامي عبر الـ AI مع إمكانية تعديل الكمية قبل الحفظ
- [ ] شاشة متابعة المياه والوزن والقياسات + رسوم بيانية (`MPAndroidChart`)

### 🔹 Milestone 4 — AI Plan Builder, YouTube-Style Playlists & Active Workout Player
- [ ] شاشة إنشاء خطة تمارين أسبوعية أو خطة أكل بالـ AI (مع زر "خطة بديلة" يتجاوز الكاش)
- [ ] شاشة الـ Playlists الموحدة + تحميل مسبق لصور التمارين (`WorkManager Media Prefetcher`) للعمل 100% أوفلاين في الجيم
- [ ] **Active Workout Player:** عرض الصور المتحركة / فيديو `wger` (ExoPlayer) / فيديو يوتيوب (`android-youtube-player`) + جدول المجموعات والأوزان + **Progressive Overload Badge** + تايمر راحة يعمل كـ **Foreground Service**
- [ ] زر الاستبدال الفوري (`Instant Swap`) + التمرين الحر (Freestyle) + شاشة سؤال المدرب (`coach-ask`)
- [ ] مشاركة واستيراد البلاي ليستس بكود `FT-XXXXXX` والروابط العميقة

### 🔹 Milestone 5 — Healthy Restaurants, Calendar, Reminders & Home Screen Widget
- [ ] شاشة اكتشاف المطاعم الصحية (GPS أو اسم المنطقة) + عرض الطلبات المقترحة + إضافة لـ **Restaurant Playlist** + فتح على Google Maps
- [ ] شاشة الكالندر الشهري/الأسبوعي + جدولة البرامج والوجبات بضغطة واحدة
- [ ] نظام التنبيهات المتوافق مع Google Play (`SCHEDULE_EXACT_ALARM` + `setWindow()` fallback + `BootCompletedReceiver` + أزرار `"تم الأكل ✓"` و`"+250 ml 💧"` و`"ابدأ التمرين ▶"`)
- [ ] **Android Home Screen Widget (`TodayScheduleWidgetProvider`):** `RemoteViews` + `RemoteViewsService` تعرض جدول اليوم والسعرات/البروتين المتبقي وتعمل أوفلاين فوراً
- [ ] شاشة المراجعة الأسبوعية الذكية للوزن (`weekly-checkin`)

---

## 6. متغيرات البيئة والاستضافة المجانية (Deployment & `.env`)

| الخدمة | الباقة المجانية الموصى بها |
| :--- | :--- |
| **Node.js Backend** | Render Free / Railway / Fly.io |
| **MongoDB** | MongoDB Atlas **M0 Free Tier** (512 MB) |
| **Redis Cache & Limits** | Upstash Redis Free Tier (HTTP REST) |
| **Transactional Email (OTP)** | Resend / Brevo Free Tier (300 email/day) |
| **Exercise Images CDN** | jsDelivr (mirroring public-domain `yuhonas/free-exercise-db`) |

### قالب ملف `backend/.env.example`:
```env
NODE_ENV=development
PORT=4000
APP_BASE_URL=http://localhost:4000
MONGODB_URI=mongodb://127.0.0.1:27017/fittrack_ai
JWT_ACCESS_SECRET=<32+ chars random secret>
JWT_REFRESH_SECRET=<32+ chars random secret>

# OpenRouter 5-Key Rotation Pool (from separate accounts, :free models only)
OPENROUTER_API_KEY_1=
OPENROUTER_API_KEY_2=
OPENROUTER_API_KEY_3=
OPENROUTER_API_KEY_4=
OPENROUTER_API_KEY_5=
OPENROUTER_FREE_MODELS=meta-llama/llama-3.3-70b-instruct:free,deepseek/deepseek-chat-v3-0324:free,qwen/qwen-2.5-72b-instruct:free,openrouter/free

# Groq Multi-Model Free Pool
GROQ_API_KEY_1=
GROQ_API_KEY_2=
GROQ_MODELS=llama-3.3-70b-versatile,llama-3.1-8b-instant

# Optional Upstash Redis (falls back to in-memory store in local dev)
UPSTASH_REDIS_REST_URL=
UPSTASH_REDIS_REST_TOKEN=

# Optional External APIs
USDA_API_KEY=DEMO_KEY
GOOGLE_CLIENT_ID=
EMAIL_PROVIDER=console
ANDROID_APP_PACKAGE=com.fittrack.ai
ANDROID_SHA256_CERT=
```

---

## 7. قائمة التحقق للأمان وسياسات Google Play (Pre-Launch Checklist)
- [ ] عدم وجود أي مفتاح API داخل تطبيق الأندرويد (`android/`).
- [ ] تشفير كلمات المرور بـ `argon2id` وحماية MongoDB من NoSQL Operator Injection بـ Zod + `sanitizeFilter`.
- [ ] تشفير التوكنات على الأندرويد بـ **Google Tink + Android Keystore**.
- [ ] تفعيل صفحة حذف الحساب العامة (`/account-deletion`) وداخل التطبيق.
- [ ] استخدام `SCHEDULE_EXACT_ALARM` فقط (والتأكد من خلو `Merged Manifest` من `USE_EXACT_ALARM`).
- [ ] عرض تنويه إرشادي غير طبي واضح عند التسجيل ومخرجات الـ AI.
- [ ] فحص `npm audit` وخلو الاعتماديات من ثغرات عالية الخطورة قبل الإطلاق.
