# FitTrack AI — Product & Architecture Design Specification

**Date:** 2026-12-20  
**Status:** Approved by User (Database switched to MongoDB + Mongoose)  
**Target Stack:** Native Android (Java 17) + Node.js Backend (TypeScript, Express 5, MongoDB/Mongoose, Redis)  
**Repository Layout:** Monorepo (`backend/`, `android/`, `docs/`)

---

## 1. Intent & Why

**FitTrack AI** هو تطبيق موبايل متكامل للصحة واللياقة والتغذية موجّه للمهتمين بالجيم والصحة العامة (بدايةً بالجمهور العربي/المصري والعالمي، مع دعم كامل للغتين العربية RTL والإنجليزية LTR).

المشكلة التي يحلها التطبيق هي التشتت بين 4–5 تطبيقات مختلفة (تطبيق لحساب السعرات، وتطبيق آخر لخطط التمارين، ويوتيوب لفيديوهات التمارين، وتطبيق منبهات لمواعيد الأكل والتمرين، وبحث يدوي عن وجبات ومطاعم صحية). **FitTrack AI** يجمع كل ذلك في تجربة واحدة سريعة تعمل **أوفلاين داخل الجيم**، ويديرها **مدرب وخبير تغذية بالذكاء الاصطناعي (AI)** يبني خططك ويحوّلها إلى **حزم تفاعلية بنظام الـ Playlists** مثل يوتيوب، مع **Widget** على الشاشة الرئيسية للهاتف تعرض جدول يومك بالكامل دون فتح التطبيق.

---

## 2. Goals, Non-Goals & Anti-Goals

### Goals (الأهداف الأساسية للنسخة الأولى V1)
1. **حساب وتتبع السعرات والماكروز بدقة:** حساب BMR/TDEE والأهداف اليومية (سعرات، بروتين، كارب، دهون، ماء) مع تسجيل الوجبات بـ 4 طرق: قاعدة أكل مصري/عربي جاهزة، بحث عالمي (`Open Food Facts` + `USDA`)، مسح الباركود بالكاميرا، أو كتابة الوجبة بالعامية العربية/الإنجليزية ليحسبها الـ AI.
2. **مكتبة تمارين ضخمة أوبن سورس:** دمج `yuhonas/free-exercise-db` (+800 تمرين بالصور والخطوات تعمل أوفلاين كأنيميشن Frame-Loop) + إثراء من `wger` API (فيديوهات مجتمعية بترخيص CC) + دعم تشغيل فيديوهات يوتيوب تعليمية اختيارية داخل المشغل.
3. **نظام الـ Playlists الموحد (YouTube-Style Bundles):** كل خطة تمارين أو خطة وجبات أو قائمة مطاعم صحية (سواء أنشأها الـ AI أو المستخدم) تُعرض كـ **Playlist** تفاعلية، مع **Active Workout Player** (مشغل تمرين حي مع تايمر راحة، تسجيل الوزن والعدّات، وتتبع Progressive Overload).
4. **مدرب وخبير تغذية AI مجاني ومستقر:** بوابة AI في Node.js تدير **Pool من 5 مفاتيح OpenRouter** (من حسابات مختلفة عبر متغيرات البيئة) مع تدوير تلقائي عند استنفاد أي مفتاح + تحويل تلقائي على **Groq**، محمية بـ **Smart Quota Shield** (Caching + Rate Limiting عادل لكل مستخدم + قوالب احتياطية).
5. **استبدال فوري (Instant AI Swap) وبحث مطاعم صحية:** زر تبديل فوري لأي تمرين (لو الجهاز مشغول) أو وجبة، وبحث ذكي عن وجبات ومطاعم أكل صحي (مع ترشيح أكلات محددة من المنيو وإضافتها لـ Restaurant Playlist).
6. **كالندر وتنبيهات ذكية + ويدجت الشاشة الرئيسية:** تقويم يومي/أسبوعي لمواعيد الأكل والتمرين وشرب الماء، إشعارات دقيقة متوافقة مع سياسات Google Play، و**Android Home Screen Widget** تعرض جدول اليوم والسعرات/البروتين المتبقي مع إطلاق مباشر للتمرين.
7. **متابعة التقدم ومشاركة البلاي ليستس:** تتبع الماء والوزن والقياسات والـ Streaks، مراجعة أسبوعية ذكية من الـ AI لتعديل السعرات عند ثبات الوزن، ومشاركة البلاي ليستس عبر كود قصير (`FT-XXXXXX`) أو رابط عميق (Deep Link).

### Non-Goals (خارج نطاق V1)
- نسخة iOS أو Flutter أو React Native (V1 مخصصة لـ Android Native بلغة Java فقط).
- نظام دفع أو اشتراكات مدفوعة (Google Play Billing / Stripe) في V1 — التطبيق مجاني بالكامل مع حدود يومية عادلة للـ AI، مع جاهزية قاعدة البيانات لإضافة باقة Pro لاحقاً.
- الربط المباشر بالساعات الذكية (Wear OS / Health Connect / Garmin) — مؤجل لـ V2.
- شبكة اجتماعية كاملة (دردشة، منشورات عامة، متابعة مستخدمين) — المشاركة تقتصر على روابط وأكواد الـ Playlists فقط.
- تشخيص طبي أو استشارات علاجية — يظهر تنويه واضح عند التسجيل وفي مخرجات الـ AI بأن التطبيق إرشادي رياضي وليس بديلاً عن الطبيب.

### Anti-Goals (ما يُعد فشلاً حتى لو اشتغل الكود تقنياً)
- توقف التطبيق أو الويدجت داخل الجيم عند انقطاع الإنترنت أو بطء السيرفر المجاني (Cold Start).
- استنزاف الـ 5 مفاتيح OpenRouter + Groq في أول ساعة من الاستخدام العام بسبب غياب الكاش أو غياب حد يومي لكل مستخدم.
- وجود أي API Key (`OPENROUTER_*`, `GROQ_*`, `USDA_*`) داخل كود Android أو ملف الـ APK.
- رفض التطبيق على Google Play بسبب استخدام صلاحية `USE_EXACT_ALARM` المحظورة لتطبيقات اللياقة، أو استخدام صور/فيديوهات مملوكة تجارياً مثل ExerciseDB.
- ردود AI كنصوص طويلة مملة بدلاً من كروت منظمة قابلة للضغط والتحويل الفوري إلى Playlist أو وجبة مسجلة.

---

## 3. Architectural Approaches Considered

| Approach | Description | Pros | Cons | Decision |
| :--- | :--- | :--- | :--- | :--- |
| **1. Offline-First Android (Room) + Node.js/MongoDB + Redis** | Android Java يحفظ التمارين والجداول والبلاي ليستس واللوجز محلياً في Room؛ الويدجت والتنبيهات تقرأ محلياً فوراً؛ Node.js يدير Auth والمزامنة والـ AI Gateway والبحث الخارجي مع MongoDB (Mongoose). | أداء فوري في الجيم بدون نت، ويدجت لا يتعطل أبداً، مرونة MongoDB مع بنية البلاي ليستس والخطط، تقليل استهلاك السيرفر المجاني، تحكم كامل بدون Vendor Lock-in. | يتطلب بناء طبقة Sync (Delta Sync + LWW) بين Room وMongoDB. | **Selected** |
| **2. Online-First Android (Retrofit) + Node.js/MongoDB** | كل شاشة والويدجت تطلب البيانات مباشرة من Node.js API وMongoDB. | أسرع في التطوير المبدئي بدون منطق مزامنة محلية. | تجربة سيئة عند ضعف النت في الجيم، والويدجت يتأثر بـ Cold Starts للسيرفرات المجانية. | Rejected |
| **3. Hybrid (Firebase Auth/Firestore + Node.js AI-Only)** | Firebase يدير الحسابات والمزامنة الأوفلاين، وNode.js يقتصر على بوابة الـ AI والبحث. | يختصر وقت بناء Auth والـ Sync على Android. | ارتباط قوي بـ Firebase وتكلفة قراءات Firestore عند توسع الجمهور، وتحكم أقل في Node.js. | Rejected |

**Reason for Selection:** المستخدم فوّض اختيار الأنسب لتطبيق عام للجمهور، والـ **Offline-First (Approach 1)** هو المعيار الذهبي لتطبيقات الجيم والويدجت، ويسمح بتشغيل الباك إند على باقات مجانية بكفاءة عالية.

---

## 4. High-Level System Architecture

```mermaid
flowchart LR
    subgraph Android["Android Native App (Java 17, MVVM)"]
        UI["Activities / Fragments\n(Material 3, RTL/LTR)"]
        Player["Active Workout Player\n(Frame Loop / ExoPlayer / YouTube)"]
        Scanner["Barcode Scanner\n(CameraX + ML Kit)"]
        Widget["Home Screen Widget\n(AppWidgetProvider + RemoteViews)"]
        Alarms["Reminders\n(AlarmManager + WorkManager)"]
        Room[("Room SQLite\n(Offline Source of Truth)")]
        Tink["Secure Token Store\n(Google Tink + Keystore)"]
        Sync["Background Sync Worker\n(WorkManager + Retrofit 3)"]

        UI --> Room
        Player --> Room
        Scanner --> Sync
        Widget --> Room
        Alarms --> Room
        Sync --> Room
        Sync --> Tink
    end

    subgraph Backend["Node.js Backend (TypeScript + Express 5)"]
        API["REST API Gateway\n(Helmet, CORS, Zod, JWT)"]
        SyncSvc["Delta Sync Service"]
        FoodSvc["Food & Restaurant Aggregator"]
        AIGateway["AI Router & Rotation Engine\n(5 OpenRouter Keys + Groq)"]
        Shield["Smart Quota Shield\n(Cache + Per-User Budget)"]
        DB[("MongoDB\n(Mongoose ODM)")]
        Redis[("Upstash Redis\n(Cache, Circuit Breaker, Limits)")]

        API --> SyncSvc --> DB
        API --> FoodSvc
        API --> Shield --> AIGateway
        Shield --> Redis
        AIGateway --> Redis
    end

    subgraph External["Free External APIs & Open Data"]
        OR["OpenRouter API\n(5 Keys Pool + :free models)"]
        Groq["Groq API\n(Multi-Model Free Pool)"]
        OFF["Open Food Facts API"]
        USDA["USDA FoodData Central"]
        OSM["OSM Overpass API"]
        ExDB["free-exercise-db + wger"]
    end

    Sync <-->|HTTPS JSON + JWT| API
    AIGateway --> OR
    AIGateway --> Groq
    FoodSvc --> OFF
    FoodSvc --> USDA
    FoodSvc --> OSM
    FoodSvc --> AIGateway
    DB -. Seed .-> ExDB
```

---

## 5. Technical Stack & Global Constraints

### Decided by User
- **Mobile Language:** Native Android using **Java** (not Kotlin, not React Native/Flutter).
- **Backend Runtime & Database:** **Node.js** + **MongoDB** (explicitly chosen by user).
- **AI Providers:** Free APIs from **OpenRouter** (5 separate API keys from separate accounts, rotating automatically when one is exhausted) + **Groq** free API.
- **Exercise Media:** Open-source libraries (`free-exercise-db` + `wger`) + optional YouTube embeds inside playlists.
- **All 6 extra features:** Barcode + colloquial Arabic AI food logging, Active Workout Player with rest timer & Progressive Overload, Instant AI Swap, Community Playlist Sharing, Water/Weight/Weekly AI Check-in, and Smart AI Quota Shield.

### Our Architectural Calls (Reviewable by User)
1. **Backend Language & Framework:** **Node.js 22+/24 LTS + TypeScript + Express 5 + Zod + Mongoose ODM (MongoDB)**. *(TypeScript guarantees strict API & AI JSON contracts while compiling to pure Node.js; `mongodb-memory-server` enables full real-MongoDB automated testing without external DB setup; MongoDB Atlas M0 free tier for production.)*
2. **Cache & Rate Limit Store:** **Upstash Redis** (HTTP/REST free tier, works cleanly without TCP pool leaks), with an automatic in-memory fallback adapter for local offline development/testing.
3. **Android Build & Library Floor (Java-compatible versions verified):**
   - `JavaVersion.VERSION_17`, `compileSdk 35`, `targetSdk 35`, `minSdk 24`.
   - **UI:** XML Layouts + ViewBinding + Material Components 3 (`com.google.android.material:material`), full RTL (`android:supportsRtl="true"`). *(Jetpack Compose and Jetpack Glance are Kotlin-only and excluded.)*
   - **Local DB:** **Room `2.8.5`** with Java `annotationProcessor` *(pinned to Room 2.x because Room 3.0+ is Kotlin/KSP-only)*.
   - **Networking:** **Retrofit `3.0.0`** + OkHttp 4 + Gson converter.
   - **Background Jobs:** **WorkManager `2.12.0`**.
   - **Barcode Scanning:** **CameraX `1.4.1`** + **ML Kit Barcode Scanning `17.3.0`**.
   - **Images & Video:** **Glide `4.16.0`** (disk-cached images + 2-frame exercise loop), **AndroidX Media3 ExoPlayer** (for `wger` MP4 videos), **`pierfrancescosoffritti/android-youtube-player` `12.1.1`** (MIT-licensed YouTube IFrame player).
   - **Secure Storage:** **Google Tink (`tink-android`) + Android Keystore** for encrypting JWT access/refresh tokens *(replacing deprecated `androidx.security:security-crypto` / `EncryptedSharedPreferences`)*.
   - **Home Screen Widget:** Native **`AppWidgetProvider` + `RemoteViews` + `RemoteViewsService`**.
   - **Charts:** **MPAndroidChart** (Java-native, lightweight weight/macro trend graphs).
4. **Play Store Compliance Constraint:** Use `SCHEDULE_EXACT_ALARM` (with `canScheduleExactAlarms()` runtime check + `setWindow()` / `WorkManager` graceful fallback) and `POST_NOTIFICATIONS` on Android 13+. **Never** declare `USE_EXACT_ALARM`.
5. **Security & Play Store Account Compliance Constraints:**
   - Zero third-party API keys in Android APK. Password hashing via `argon2id`. Short-lived JWT Access Token (15 min) + rotating Refresh Token (30 days, stored hashed in MongoDB).
   - **Guest Mode + Verified Accounts (Our Call):** Users can complete onboarding and use all local offline features (macro calculator, exercise library, manual workouts, food/water/weight logs, widget) in **Guest Mode** (stored locally with an anonymous UUID). Signing up / logging in is required only for AI Coach, Cloud Sync, and Playlist Sharing (with a 1-way local-to-cloud migration prompt on login).
   - **Public Auth & Anti-Abuse (Our Call):** Email + Password with **6-digit Email OTP verification** (via free-tier transactional email e.g. Resend/Brevo) + Forgot Password + optional **Google Sign-In (Android Credential Manager)**. Because Egypt/MENA mobile networks use CGNAT (many real users share one IP), AI daily limits are enforced strictly **per verified `user_id`** (unverified accounts cannot call AI endpoints) plus a soft device-signup cap (`X-Device-Id`, max 3 new accounts / 24h per device) instead of aggressive IP blocking.
   - **Google Play Mandatory Account Deletion (Our Call):** Provide both in-app permanent account deletion (`DELETE /api/v1/auth/account`) AND a public Express-hosted deletion page (`GET/POST /account-deletion`) as required by Google Play policy.

---

## 6. Core Subsystem Designs

### 6.1 AI Multi-Key Rotation Gateway & Smart Quota Shield (`backend/src/modules/ai`)

#### Provider Pool Configuration (via `.env` only)
- `OPENROUTER_API_KEYS`: Comma-separated list of up to 5 keys (`key1,key2,key3,key4,key5`) — or indexed `OPENROUTER_API_KEY_1..5`.
- `OPENROUTER_FREE_MODELS`: Ordered fallback list of `:free` model slugs (e.g., `meta-llama/llama-3.3-70b-instruct:free`, `deepseek/deepseek-chat-v3-0324:free`, `qwen/qwen-2.5-72b-instruct:free`, `openrouter/free`). **Hard Guard:** Code rejects any model slug that does not end with `:free` or equal `openrouter/free` so accidental billing is impossible.
- `GROQ_API_KEYS`: One or more Groq free keys.
- `GROQ_MODELS`: Ordered list of distinct Groq model families (`llama-3.3-70b-versatile`, `llama-3.1-8b-instant`, `qwen-qwq-32b`) — because Groq enforces RPD/TPM **per model**, rotating models multiplies free throughput cleanly.

#### Rotation & Circuit Breaker State Machine (Stored in Redis)
Each `(provider, keyIndex, model)` slot tracks state in Redis:
- `HEALTHY`: Eligible for requests.
- `COOLDOWN_MINUTE`: Triggered on HTTP `429` (RPM/TPM limit) — cools down for `Retry-After` seconds (default 65s).
- `COOLDOWN_DAILY`: Triggered when daily RPD is exhausted or HTTP `402` — cools down until `00:05 UTC` next day.
- `DISABLED`: Triggered on HTTP `401`/`403` (invalid/revoked key) — skipped and logged for operator attention.

#### Routing Order by Task Type
| Task Type | Latency & Token Need | Primary Route | Fallback Route |
| :--- | :--- | :--- | :--- |
| **Colloquial Food Macro Parse** | Fast (<1.5s), small JSON | Groq (`llama-3.1-8b-instant` -> `llama-3.3-70b-versatile`) | OpenRouter Keys 1→5 (`:free`) |
| **Instant Exercise / Meal Swap** | Fast (<2s), small JSON | Groq pool | OpenRouter Keys 1→5 (`:free`) |
| **Full Workout Playlist Generation** | Rich structured JSON | OpenRouter Keys 1→5 (Round-Robin across healthy keys + model fallback) | Groq (`llama-3.3-70b-versatile`) -> Offline Deterministic Template |
| **Meal Plan & Restaurant Discovery** | Rich structured JSON | OpenRouter Keys 1→5 | Groq pool -> Curated Local Fallback |
| **Weekly Adaptive Check-in** | Medium reasoning JSON | OpenRouter Keys 1→5 | Groq pool |

> **Operational Resilience Note:** Because OpenRouter may also enforce IP-level throttling across multiple free accounts from a single server IP, combining **5 key slots + Groq multi-model primary/fallback + Redis Caching + Per-User Daily Limits + Deterministic Offline Fallback** ensures the app stays responsive even under heavy public load.

#### Smart AI Quota Shield
1. **Response Caching & Personalization Safety (Redis) *(Our Call)*:**
   - **Safe Cross-User Plan Cache:** Workout/Meal plans are cached by normalized bucket hash `(goal, gender, level, daysPerWeek, splitPreference, equipmentSet, calorieBucket200kcal, dietType, lang)` — TTL **24 hours** — **ONLY when** the user has **no injuries**, **no allergies**, and `variationSeed === 0` (initial generation).
   - **Safety Bypass & Regeneration:** Whenever `injuries_json` or `allergies_json` is non-empty, OR the user taps **"Regenerate / خطة بديلة"** (`variationSeed` increments `1..3`), cross-user cache is bypassed (cached privately per user+variation for 24h) AND a deterministic post-AI safety filter removes contraindicated exercises/allergen ingredients before returning.
   - Colloquial food parsing keyed by normalized Arabic/English text — TTL **7 days**.
   - Restaurant search keyed by `(geohash-5 or normalizedCity, dietFilter, lang)` — TTL **24 hours**.
2. **Per-User Daily Fair Budget (Redis — verified accounts only):**
   - Full Plan Generations (Multi-day Workout Program or Daily Meal Plan): **2 / day** per user.
   - Quick AI Actions (Food Parse, Instant Swap, Restaurant Search, Structured Coach Ask): **15 / day** per user.
   - Weekly Adaptive Check-in: **1 / week** per user.
   - API returns `X-AI-Remaining-Daily` header so Android UI displays remaining daily AI credits transparently.
3. **Strict Structured JSON Contract & Free-Model Token Budget:**
   - Every AI call demands `response_format: { type: "json_object" }` and validates output against a strict **Zod schema**.
   - On malformed JSON, the gateway performs **at most 1 repair attempt** with the validation error before failing over or falling back.
   - Every AI exercise ID in a generated Workout Playlist is **validated against our real `exercises` table** (fuzzy-matched or substituted if the LLM hallucinates an exercise name) so every playlist item ALWAYS has valid images/instructions.
   - **Multi-Day Compact Schema *(Our Call)*:** `POST /ai/generate-workout-playlist` generates an entire multi-day weekly **Program** (e.g., 3–6 days linked by `program_group_id`) in **1 single AI call** (costing 1 daily plan credit) by returning compact exercise slugs + sets/reps/rest (~800–1,200 tokens, safely inside free model output limits) and hydrating instructions/images locally from our `exercises` DB. `POST /ai/generate-meal-playlist` generates a reusable **1-Day Meal Plan Playlist** (4–5 meal slots) per call to avoid 7-day token truncation, with 1-tap `Instant Swap` for daily variety.
4. **Structured Coach Ask (`POST /ai/coach-ask`) *(Our Call)*:**
   - Included in V1 under the 15/day Quick AI budget. Accepts a short question (≤300 chars) + optional last 4 in-memory turns (no synced chat DB table in V1) and ALWAYS returns a structured JSON response: a concise summary (≤120 words) + actionable UI cards (Meal Card with `[+ Log]`, Restaurant Card with `[Maps]`/`[+ Playlist]`, or Exercise Card) with strict non-medical refusal guardrails.

---

### 6.2 YouTube-Style Unified Playlist Engine & Active Workout Player

#### Polymorphic Playlist Model & Manual Authoring Scope *(Our Call)*
A single unified `Playlist` concept powers three domain bundles (and multi-day workout splits link their daily playlists via a shared `program_group_id` + `day_index`):
1. **`WORKOUT` Playlist:** E.g., *"Push Day — Chest & Triceps (45 min)"* (standalone or Day 1 of a 4-day Program). Contains ordered `PlaylistItem` entries referencing `exercise_id`, `sets`, `reps_range` (e.g., `"8-12"`), `rest_seconds` (e.g., `90`), `target_rpe`, `notes`, and optional `youtube_video_id`. **Manual Authoring in V1:** Full manual playlist builder (pick from library, sets/reps/rest, drag-reorder, attach optional YouTube URL) + **Freestyle Quick Workout** (`playlist_id = NULL`).
2. **`MEAL_PLAN` Playlist:** E.g., *"تضخيم نظيف — 2,600 سعرة / 170g بروتين"*. Contains ordered daily meals (`Breakfast`, `Lunch`, `Pre-Workout`, `Dinner`, `Snack`) with scheduled time, ingredients, recipe steps, and exact macros. **Manual Authoring in V1:** AI-generated + editable (AI Instant Swap, swap/add items from Food Search, adjust portions/times — no multi-step custom recipe author in V1).
3. **`RESTAURANT` Playlist:** E.g., *"مطاعم أكل صحي في المعادي"*. Contains ordered restaurant cards with name, neighborhood, coordinates, Google Maps link, **recommended healthy order(s)**, estimated calories/protein, and price tier. **Manual Authoring in V1:** 1-tap add from Healthy Restaurant Discovery + quick manual add form (Name, Area, Recommended Healthy Order, optional Maps URL).

#### Active Workout Player UX (YouTube Playlist Experience on Android Java)
When the user taps any `WORKOUT` Playlist card:
- **Playlist Overview Screen:** Cover banner (muscle groups targeted, total duration, exercise count), prominent **"ابدأ التمرين / Start Playlist"** CTA, ordered queue of exercise rows with thumbnails, **Share** button (generates `FT-XXXXXX` code + shareable link), and **Add to Calendar** button.
- **Active Player Screen (Queue Mode):**
  - **Top Media Stage (16:9):**
    - Default mode: **Smooth 2-frame Exercise Animation** cycling `start_image` ↔ `end_image` every 1.2s (works 100% offline!).
    - Toggle tabs on the media stage: `[صور / Photos]` | `[فيديو / Video]` (plays `wger` MP4 via Media3 ExoPlayer if available, or loads `YouTubePlayerView` on-demand when online).
  - **Active Exercise Card:** Exercise name (AR/EN), target muscles, **Progressive Overload Banner** (*"المرة اللي فاتت: 60 كجم × 10 عدّات — جرب 62.5 كجم!"*), and interactive Set Logger rows (`Set #`, `Weight kg`, `Reps`, `Done ✓`).
  - **Smart Rest Timer:** Checking a Set auto-starts a countdown timer (runs inside an Android **Foreground Service** with persistent notification so locking the phone or switching apps never pauses the timer, vibrating + beeping when rest ends). Includes `-15s / +15s / Skip` buttons.
  - **Instant AI Swap Button (`بدّل التمرين`):** Calls `POST /api/v1/ai/swap-exercise` (or falls back to offline same-muscle/same-equipment filter from Room DB!) to replace the exercise for this session or permanently in the playlist.
  - **Bottom Expandable Queue ("Up Next"):** Shows remaining exercises in playlist order with next-up preview, drag-to-reorder, skip, and session completion summary (total volume lifted, duration, streak increment).

#### Community Playlist Sharing *(Our Call: Immutable Snapshot + Clickable HTTPS Preview)*
- Owner taps **Share** on any Playlist -> backend creates an **immutable snapshot** in `shared_playlist_snapshots` with a unique 8-char code (`FT-A7K9M2`). Because it is a snapshot (not a live pointer), editing/deleting the owner's private playlist or deleting their account never breaks shared links, and personal user data/logs are structurally impossible to leak.
- Backend serves a lightweight public HTML preview page at `https://<domain>/p/FT-A7K9M2` (with Open Graph preview, item list, copyable code, and Android App Link via `/.well-known/assetlinks.json` + `fittrack://playlist/FT-A7K9M2` fallback) so links shared on WhatsApp/SMS are clickable.
- Recipient opens the link or enters `FT-A7K9M2` in the **Import Playlist** screen -> previews items -> taps **Save Copy to My Playlists** (clones into their local Room DB + syncs to their account).

---

### 6.3 Open-Source Exercise Library Pipeline

1. **Primary Dataset (Offline-First Metadata + Proactive Playlist Media Prefetch) *(Our Call)*:** `yuhonas/free-exercise-db` (License: The Unlicense / Public Domain, ~870 exercises).
   - A one-time Node.js ingestion script (`backend/scripts/seed-exercises.ts`) downloads and normalizes the JSON into MongoDB AND generates a pre-packaged compressed JSON asset (`android/app/src/main/assets/exercises_seed.json`) bundled inside the APK (~1.5 MB) so the full catalog is searchable immediately offline without bloating the APK with 50+ MB of unused images.
   - Images (`0.jpg`, `1.jpg`) are served via a static CDN (`jsDelivr` / Cloudflare R2 mirror of the public domain assets) and cached permanently on device by **Glide**.
   - **Guaranteed Offline Gym Media:** Whenever a user saves, imports, or schedules a `WORKOUT` Playlist, a `WorkManager` **Playlist Media Prefetcher** proactively downloads & pins `0.jpg`/`1.jpg` (and small `wger` MP4s on Wi-Fi) for every exercise in that playlist into Glide's disk cache—guaranteeing 100% offline 2-frame animations during gym sessions.
2. **Secondary Enrichment (Open-Source Videos & Multilingual):** `wger` REST API (`https://wger.de/api/v2/exerciseinfo/` and `/video/`) queried during seed-build time (NOT live from user phones to respect wger's free public API limits!) to attach CC-licensed video URLs and attribution metadata where matching exercises exist. Attribution notices are displayed cleanly in the exercise info sheet.
3. **Optional YouTube Video Links *(Our Call)*:** Seed script includes a pre-curated mapping for the top ~100 compound exercises (`exercise_id → youtube_video_id`), AND users can optionally attach a YouTube URL to any exercise inside their own playlists (validated via `^[a-zA-Z0-9_-]{11}$`), played on-demand online via `android-youtube-player`.
4. **Arabic Localization:** Key top-200 gym exercises include curated Arabic display names & muscle group labels (`صدر`, `ظهر`, `أكتاف`, `بايسبس`, `ترايسبس`, `رجلين`, `بطن`) in the seed dataset so Arabic search works natively offline.

---

### 6.4 Nutrition, Calorie/Protein Engine & Healthy Restaurant Discovery

#### Calorie & Macro Calculation Engine (Local Deterministic + Server Synced)
- **BMR (Mifflin-St Jeor):**
  - Male: `10 × weight_kg + 6.25 × height_cm - 5 × age + 5`
  - Female: `10 × weight_kg + 6.25 × height_cm - 5 × age - 161`
- **TDEE:** `BMR × activity_multiplier` (`1.2` sedentary, `1.375` light 1-3d, `1.55` moderate 3-5d, `1.725` active 6-7d, `1.9` athlete).
- **Goal Targets:**
  - Fat Loss (`CUT`): `TDEE - 500 kcal` (floor: `1200` female / `1500` male), Protein `2.0 g/kg`.
  - Maintain (`MAINTAIN`): `TDEE`, Protein `1.7 g/kg`.
  - Muscle Gain (`BULK`): `TDEE + 300 kcal`, Protein `1.8 g/kg`.
  - Fat = `25%` of target calories (`÷ 9` g), Carbs = remaining calories (`÷ 4` g).
  - Daily Water Target = `35 ml × weight_kg` (+ `500 ml` on scheduled workout days).

#### Multi-Source Food Logging Waterfall
1. **Local Seeded Arabic/Egyptian Foods (~250+ staples):** Bundled in Room + MongoDB (e.g., عيش بلدي، فول مدمس، طعمية، صدور فراخ مشوية، كشري، أرز أبيض/بسمتي، جبنة قريش، بيض مسلوق، شوفان، تونة، لبن، زبادي يوناني، بطاطا مشوية) — works 100% offline with instant autocomplete.
2. **Barcode Scanner & Private Custom Foods *(Our Call)*:** CameraX + ML Kit scans EAN-13/UPC -> checks local Room cache -> calls Backend `GET /api/v1/foods/barcode/:code` (allowed for both Guest and authenticated users with light rate-limiting) -> queries `Open Food Facts` API v2 -> caches in MongoDB/Redis -> displays per-100g & per-serving macros for 1-tap logging. If a local Egyptian barcode is missing in Open Food Facts, the user can save a **private custom food entry** (`food_items.user_id = currentUser`, synced privately via `/sync` so user entries never poison the global catalog).
3. **Global Whole Foods Search:** `GET /api/v1/foods/search?q=...` queries local DB first, then falls back to `USDA FoodData Central` API + `Open Food Facts` text search (cached in Redis).
4. **Colloquial Arabic/English AI Food Logger:** User types e.g. *"فطرت 3 بيضات مسلوقين ورغيف عيش بلدي وقطعة جبنة قريش"* -> `POST /api/v1/ai/parse-meal` -> returns itemized structured JSON with estimated weights, calories, protein, carbs, fat, and a visible `"تقدير تقريبي بالـ AI — يمكنك تعديل الكمية"` badge before saving to `food_logs`.

#### Healthy Meal & Restaurant Discovery (`POST /api/v1/ai/discover-restaurants`)
- User searches either by **current GPS location** (optional runtime permission) or by **typing a city/area** (e.g., *"مدينة نصر، القاهرة"* or *"الرياض"*) + optional filters (High Protein, Low Cal, Budget, Keto).
- **Backend Pipeline:**
  1. Checks Redis cache `(locationKey, filters)`.
  2. If GPS/city resolves via Nominatim/coordinates, queries **OpenStreetMap Overpass API** (radius 5 km) for nearby restaurants/grills/healthy cafes/salad bars.
  3. Sends top real OSM candidates (if found) + user's **remaining daily calories & protein** to the AI Gateway to rank spots and craft **specific healthy menu order recommendations** with macro estimates.
  4. If OSM data is sparse for that neighborhood, AI still suggests well-known healthy dining categories/chains in that city with a clear *"تحقق من الفرع على خرائط جوجل"* verification tag.
  5. Returns structured `RestaurantRecommendation[]` cards -> Android shows each card with a **Google Maps button** and a 1-tap **"أضف إلى بلاي ليست المطاعم / Add to Restaurant Playlist"** action.

#### Weekly AI Adaptive Check-in
- Once every 7 days (when user logs ≥3 weigh-ins and ≥4 food log days), user can trigger `POST /api/v1/ai/weekly-checkin`:
  - Calculates 7-day rolling weight average vs prior week and compares against goal (`CUT`: expected `-0.3%` to `-0.8%` body weight/week; `BULK`: `+0.2%` to `+0.4%`/week).
  - AI returns an encouraging Arabic/English coaching summary + optional recommended calorie adjustment (bounded strictly in backend code to **±250 kcal max** for safety!) which the user must explicitly tap **Apply** to accept.

---

### 6.5 Calendar, Play-Safe Reminders & Android Home Screen Widget

#### Calendar, Recurring Schedule Semantics & Meal-to-Log Coupling *(Our Call)*
- Built-in monthly/weekly calendar screen showing all scheduled workouts, meals, and hydration reminders, color-coded with per-day completion history.
- **Clean Recurring Schema:** Separate `schedule_rules` (recurring weekly rules with `recurrence_days_mask`, `scheduled_time`, optional `playlist_id`/`playlist_item_id`, and `macro_snapshot_json`) from `schedule_occurrences` (per-date rows recording `COMPLETED` / `SKIPPED` / single-day `rescheduled_time` / `linked_log_id`). This preserves accurate historical streaks and supports editing or skipping a single day without corrupting the recurring series.
- **Water Reminders:** Configured as a single interval rule on `user_profiles` (`water_reminder_enabled`, `water_start_time`, `water_end_time`, `water_interval_min`, e.g., every 120 min between 08:00–22:00) rather than cluttering `schedule_rules` with 8 rows/day.
- **Adding a Program/Playlist to Calendar:** Scheduling a multi-day Workout Program maps each day's playlist to the user's chosen weekdays in 1 tap; scheduling a Meal Plan maps its Breakfast/Lunch/Dinner/Snack items with their `macro_snapshot_json`.
- **Exact Alarms & Reliability (Java):**
  - Checks `AlarmManager.canScheduleExactAlarms()` on Android 12+ (API 31+).
  - If granted: uses `setExactAndAllowWhileIdle()` for exact meal & workout times.
  - If denied: shows a non-blocking banner explaining how to enable exact reminders (linking to `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM`), and automatically falls back to `setWindow()` (10-minute window) so reminders STILL fire without crashing.
  - `BootCompletedReceiver` (`RECEIVE_BOOT_COMPLETED`) re-registers all upcoming alarms from Room DB after device reboot.
  - **Notification Action Coupling:**
    - Meal reminder `"تم الأكل ✓"`: If linked to a `MEAL_PLAN` item with `macro_snapshot_json`, automatically creates an **idempotent** `food_logs` entry (linked via `linked_log_id` so tapping twice never double-logs!) and immediately updates Remaining Calories/Protein on the Home Screen Widget. If it is a generic unlinked meal reminder, opens the Quick Food Logger directly on that meal slot.
    - Workout reminder `"ابدأ التمرين ▶"`: launches directly into `ActiveWorkoutActivity` for that day's playlist.
    - Water reminder `"+250 ml 💧"`: inserts a `water_logs` entry in Room and updates the Widget in place.

#### Android Home Screen Widget (`TodayScheduleWidgetProvider`)
- **Widget Sizes:** Resizable `4×2` (default compact) up to `4×4` (full daily timeline).
- **Contents (Zero network dependency — reads directly from Room DB):**
  1. **Top Summary Strip:** Remaining Calories & Protein (`متبقي: 1,150 سعرة | 78g بروتين`) + Hydration progress (`1.5 / 3.0 L`) + Quick `+` button.
  2. **Scrollable Schedule List (`ListView` powered by `RemoteViewsService`):** Today's ordered meals, workouts, and water slots with exact times (e.g., `09:00 فطار — 520 سعرة`, `18:00 تمرين صدر وتراي ▶`, `20:30 عشاء — 650 سعرة`) and completion checkmarks.
  3. **Direct Click Targets (PendingIntents):**
     - Clicking a Workout item -> opens that Workout Playlist directly in `ActiveWorkoutActivity`.
     - Clicking a Meal item -> opens Today's Nutrition log focused on that meal slot.
     - Clicking the `+` icon -> opens Quick Food / Water Log modal.
- **Refresh Triggers:**
  - Immediate broadcast (`AppWidgetManager.ACTION_APPWIDGET_UPDATE` + `notifyAppWidgetViewDataChanged`) whenever Room mutates `food_logs`, `water_logs`, `schedule_rules`, `schedule_occurrences`, or `workout_sessions`.
  - Scheduled `WorkManager` midnight refresh so the widget automatically rolls over to the new day's schedule at `00:01`.

---

## 7. Data Model & Offline-First Sync Contract

### Core Entities (MongoDB Collections & Mirrored Android Room Tables)
All user-mutable collections use client-generated UUID strings as `_id` (simplifying offline-first sync with Android Room!) and include: `_id (UUID String)`, `userId (UUID String, indexed)`, `createdAt (Number UTC ms)`, `updatedAt (Number UTC ms, compound indexed with userId)`, `deletedAt (Number | null)` — plus Android-only `sync_status (TEXT: PENDING|SYNCED)`.

| Collection / Room Table | Key Fields & MongoDB Indexes | Purpose |
| :--- | :--- | :--- |
| `users` | `_id (UUID)`, `email (unique)`, `emailVerifiedAt`, `passwordHash (nullable for Google OAuth)`, `googleSub (unique sparse)`, `refreshTokenHash`, `role`, `createdAt` | Authentication, verification & security |
| `auth_otps` | `_id`, `email (indexed)`, `purpose` (`VERIFY_EMAIL`\|`RESET_PASSWORD`), `codeHash`, `expiresAt (TTL index: expireAfterSeconds: 0)`, `attempts`, `createdAt` | Email OTP verification & password reset (MongoDB only, auto-expires via TTL!) |
| `user_profiles` | `_id (= userId)`, `name`, `gender`, `birthYear`, `heightCm`, `weightKg`, `activityLevel`, `goal`, `splitPreference`, `equipment ([String])`, `injuries ([String])`, `allergies ([String])`, `dietType`, `dailyCalories`, `dailyProteinG`, `dailyCarbsG`, `dailyFatG`, `dailyWaterMl`, `waterReminder ({enabled, startTime, endTime, intervalMin})`, `language` (`ar`\|`en`), `updatedAt` | Biometrics, safety exclusions, water reminder config & macro targets |
| `exercises` | `_id (slug)`, `nameEn`, `nameAr`, `primaryMuscles ([String])`, `secondaryMuscles ([String])`, `equipment`, `level`, `category`, `instructionsEn ([String])`, `instructionsAr ([String])`, `imageUrls ([String])`, `wgerVideoUrl`, `youtubeVideoId`, `attribution` (compound text/filter indexes) | Shared read-only exercise catalog |
| `playlists` | `_id`, `userId`, `type` (`WORKOUT`\|`MEAL_PLAN`\|`RESTAURANT`), `programGroupId (UUID nullable)`, `dayIndex (Number nullable)`, `title`, `description`, `source` (`AI`\|`MANUAL`\|`IMPORTED`), `metadata (Object)`, `updatedAt`, `deletedAt` | Unified YouTube-style bundles & multi-day workout programs |
| `playlist_items` | `_id`, `userId`, `playlistId (indexed)`, `position (Number)`, `itemType`, `exerciseId (nullable)`, `title`, `payload (Object)`, `updatedAt`, `deletedAt` | Ordered exercises, meals, or restaurants |
| `shared_playlist_snapshots` | `_id (= shareCode)`, `type`, `title`, `description`, `itemsSnapshot ([Object])`, `ownerUserId (nullable)`, `createdAt` | Immutable public sharing snapshots (MongoDB only) |
| `workout_sessions` | `_id`, `userId`, `playlistId (nullable)`, `startedAt`, `endedAt`, `totalVolumeKg`, `notes`, `updatedAt`, `deletedAt` | Completed workout history (playlist or freestyle) & streaks |
| `workout_set_logs` | `_id`, `userId`, `sessionId (indexed)`, `exerciseId (indexed)`, `setNumber`, `weightKg`, `reps`, `completed`, `updatedAt`, `deletedAt` | Powers Progressive Overload comparisons |
| `food_items` | `_id`, `userId (nullable: null=global, non-null=private user food)`, `barcode (indexed sparse)`, `nameEn`, `nameAr`, `source` (`LOCAL_AR`\|`OFF`\|`USDA`\|`USER`), `servingSizeG`, `caloriesPer100g`, `proteinPer100g`, `carbsPer100g`, `fatPer100g`, `updatedAt`, `deletedAt` | Local Arabic + cached external + synced private user foods |
| `food_logs` | `_id`, `userId`, `logDate` (`YYYY-MM-DD`, indexed with `userId`), `mealSlot` (`BREAKFAST`\|`LUNCH`\|`DINNER`\|`SNACK`), `foodName`, `foodItemId (nullable)`, `grams`, `calories`, `proteinG`, `carbsG`, `fatG`, `isAiEstimated`, `updatedAt`, `deletedAt` | Daily nutrition journal |
| `water_logs` | `_id`, `userId`, `logDate`, `amountMl`, `loggedAt`, `updatedAt`, `deletedAt` | Hydration tracker |
| `body_metrics_logs` | `_id`, `userId`, `logDate`, `weightKg`, `waistCm`, `chestCm`, `armCm`, `updatedAt`, `deletedAt` | Weight & progress charts + weekly AI check-in |
| `schedule_rules` | `_id`, `userId`, `eventType` (`WORKOUT`\|`MEAL`), `title`, `playlistId (nullable)`, `playlistItemId (nullable)`, `mealSlot (nullable)`, `macroSnapshot (Object nullable)`, `startDate`, `scheduledTime` (`HH:mm`), `recurrenceDaysMask (Number: 0=one-off, bitmask Sun..Sat)`, `reminderEnabled`, `updatedAt`, `deletedAt` | Recurring or one-off workout & meal schedule definitions |
| `schedule_occurrences` | `_id`, `userId`, `ruleId (indexed)`, `occurrenceDate` (`YYYY-MM-DD`), `status` (`PENDING`\|`COMPLETED`\|`SKIPPED`), `rescheduledTime (nullable)`, `linkedLogId (nullable)`, `updatedAt`, `deletedAt` | Per-day history, single-day skips/reschedules & idempotent auto-log linkage |

### REST API Surface (`/api/v1`)
- **Auth & Account Lifecycle:** `POST /auth/register`, `POST /auth/verify-otp`, `POST /auth/login`, `POST /auth/google`, `POST /auth/forgot-password`, `POST /auth/reset-password`, `POST /auth/refresh`, `POST /auth/logout`, `DELETE /auth/account` (+ public web route `GET/POST /account-deletion`)
- **Profile:** `GET /profile`, `PUT /profile`
- **Sync:** `POST /sync/push` (batch upsert pending UUID mutations across profiles, playlists, items, private food_items, logs, sessions, schedule_rules/occurrences using LWW on `updated_at`), `GET /sync/pull?since=<utc_ms>` (returns all changed/tombstoned rows + `serverTime`)
- **Catalog (Guest + Authenticated):** `GET /exercises?q=&muscle=&equipment=&page=`, `GET /exercises/:id`, `GET /foods/search?q=`, `GET /foods/barcode/:code`
- **Playlists Sharing & App Links:** `POST /playlists/:id/share` (creates/returns immutable snapshot `share_code`), `GET /playlists/shared/:code` (public JSON preview), `POST /playlists/shared/:code/import`, plus public web routes `GET /p/:code` (HTML preview page) and `GET /.well-known/assetlinks.json`
- **AI Coach (Verified Users Only):** `POST /ai/generate-workout-playlist`, `POST /ai/generate-meal-playlist`, `POST /ai/parse-meal`, `POST /ai/swap-exercise`, `POST /ai/swap-meal`, `POST /ai/discover-restaurants`, `POST /ai/coach-ask`, `POST /ai/weekly-checkin`, `GET /ai/quota`
- **Health/Ops:** `GET /health` (returns DB/Redis readiness + count of healthy AI key slots without exposing any key material)

---

## 8. Security & Privacy Architecture

1. **Zero Client-Side Secrets:** OpenRouter (5 keys), Groq, USDA, JWT secrets, and DB credentials exist strictly in backend `.env` validated at boot via Zod.
2. **Authentication & Session Security:**
   - Passwords hashed with `argon2id`.
   - Access JWT (`15m`, HS256/EdDSA) + Refresh JWT (`30d`, rotated on every refresh and stored hashed in MongoDB to detect token reuse and enable instant revocation).
   - Android encrypts tokens at rest using **Google Tink AEAD + Android Keystore** on a background executor.
3. **API Hardening & Abuse Prevention:**
   - `helmet`, strict JSON body size limit (`50kb`), Zod validation on every request body/query/params, Mongoose `sanitizeFilter` / strict schema typing against NoSQL injection (`$gt`, `$ne`, `$where` operator injection blocked by Zod + Mongoose strictQuery!).
   - Multi-layer rate limiting via Redis: CGNAT-friendly per-verified-user AI daily budget + per-email OTP throttle + soft device signup cap (`X-Device-Id`, max 3 accounts/24h) + generous IP DDoS ceiling.
   - **Account Lifecycle & Deletion:** In-app `DELETE /api/v1/auth/account` + public web route `GET/POST /account-deletion` cascades deletion of personal logs/profile/sessions while keeping public `shared_playlist_snapshots` anonymized (`owner_user_id = NULL`).
   - **Prompt Injection Defense:** User free-text inputs (food description, city name, injury notes) are length-capped (≤300 chars), wrapped in explicit XML delimiters inside user messages, never concatenated into system instructions, and outputs are validated strictly against Zod schemas.
4. **Privacy & Data Hygiene:**
   - Shared playlists strictly copy public playlist metadata & items — never leak `user_id`, email, biometrics, weight logs, or workout weights.
   - GPS coordinates sent to restaurant search are rounded to ~1 km precision (geohash-5) for caching and never persisted in MongoDB.

---

## 9. High-Level Milestone Decomposition (For Implementation Planning)

Because this is a full-stack multi-subsystem product, implementation is cleanly divided into **5 independently testable milestones**:
1. **Milestone 1 — Node.js Backend Core & AI Multi-Key Rotation Gateway:** Project scaffold, MongoDB + Mongoose models & indexes, Auth (Email OTP + Google OAuth + JWT + Argon2 + Account Deletion web route), Exercise & Arabic Food seed pipeline, Redis Cache + 5-Key OpenRouter / Groq Rotation Engine + Safety-Aware Quota Shield + HTML Share Preview/App Links + unit/integration tests (`mongodb-memory-server` + Vitest).
2. **Milestone 2 — Android Java Foundation, Offline Room DB & Sync Engine:** Android Gradle project (Java 17, Room 2.8.5, Retrofit 3, WorkManager, Tink), Guest-first Onboarding + Macro Calculator + Injuries/Allergies UI (AR/EN RTL/LTR), Optional Login/OTP/Google Sign-In with Guest-to-Cloud migration, bundled Exercise Library browser, and Delta Sync Worker.
3. **Milestone 3 — Nutrition Tracker, Barcode Scanner & Colloquial AI Logger:** Daily Macro Dashboard, Local Arabic + OFF + USDA search + Private Custom Foods, CameraX + ML Kit Barcode Scanner, Colloquial Arabic AI Food Parser, Water & Body Weight Tracker + Charts.
4. **Milestone 4 — AI Plan Builder, YouTube-Style Playlists & Active Workout Player:** AI Multi-Day Workout Program & Meal Plan generation, Structured AI Coach Ask (`coach-ask`), Unified Playlist UI + Playlist Media Prefetcher (`WorkManager`), Active Workout Player (2-frame animation, ExoPlayer, YouTube Player, Foreground Rest Timer Service, Progressive Overload tracking, Freestyle mode), Instant AI Swap, and Immutable Share/Import Codes.
5. **Milestone 5 — Healthy Restaurants, Calendar, Reminders & Home Screen Widget:** Overpass + AI Restaurant Discovery -> Restaurant Playlists, Calendar Screen (`schedule_rules` + `schedule_occurrences`), Play-safe `AlarmManager` Reminders (with idempotent meal auto-log & Boot Receiver), `TodayScheduleWidgetProvider` (`AppWidgetProvider` + `RemoteViewsService`), and Weekly AI Adaptive Check-in.

---

## 10. What Is Left to the Builder

- Exact visual polish, animations, iconography, and final brand logo/color hex tuning (within the agreed Material 3 dark/light athletic theme supporting AR RTL & EN LTR).
- Exact selection of active `:free` OpenRouter model IDs at deployment time (configurable via `.env` since OpenRouter rotates free preview slugs periodically; `openrouter/free` acts as automatic fallback).
- Exact curation of the initial 250+ Arabic/Egyptian food entries and top-200 Arabic exercise name translations (JSON seed files).
- Choice of exact free-tier deployment host (Render, Railway, or Fly.io) and MongoDB provider (MongoDB Atlas M0 free tier) at deployment time.
- Unit/instrumentation test harness setup details (Vitest/Jest on backend, JUnit4 + Espresso/Room testing on Android).
