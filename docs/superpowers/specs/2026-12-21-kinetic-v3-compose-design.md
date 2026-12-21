# KINETIC v3 — Ground-Up Architecture & Design Specification

**Date:** 2026-12-21
**Product:** **KINETIC** (Arabic localized name: **كينتيك**)
**Platforms:** Native Android (**Kotlin + Jetpack Compose + Material 3**) + **Node.js / TypeScript / Express 5 / MongoDB Atlas / Upstash Redis / Vercel Serverless**
**Status:** Proposed for Approval

---

## 1. Intent, Goals & Anti-Goals

### Why Rebuild From Scratch
Previous iterations patched raw Android Java XML layouts (`LinearLayout`, `ScrollView`, `EditText`, `AlertDialog`), which created recurring UX breakages and a rigid, cluttered UI:
- Email OTP used a transient `AlertDialog` that vanished whenever the user left the app to copy the code from Gmail.
- Native Play Services Google Sign-In failed on debug builds (`ApiException: 10`) due to package suffix & SHA-1 mismatches.
- Auth was optional (guest bypass), whereas the product requires mandatory verified accounts with real cloud sync.
- Onboarding lacked real-time reactive state binding across weight, height, age, gender, and activity level.
- The UI was locked to Arabic-only dark mode with a single accent color instead of a universal, polished multi-theme experience.

### Goals
1. **Universal, Modern, Clean UI for Everyone:** Light Mode and Dark Mode crafted as equal first-class citizens, plus **6 curated color themes** live-switchable in Settings with zero flicker.
2. **English-First Bilingual Experience:** **English (LTR)** is the default primary language; users can switch seamlessly to **Arabic (RTL)** (and back) from Settings, updating all UI strings, layout direction, fonts, and backend Coach language (`lang: "en" | "ar"`).
3. **Mandatory, Bulletproof Authentication:**
   - No guest bypass. Strict auth gate on app launch (`Auth → Verify OTP → Onboarding → Home`).
   - **Persistent Full-Screen 6-Digit OTP Screen** backed by persisted `pendingVerifyEmail` so leaving the app to check Gmail (even across OS process death) returns directly to the OTP screen.
   - **Working Google Sign-In via Chrome Custom Tabs Web OAuth** (PKCE/state + 60-second single-use opaque code exchange — zero tokens in URLs, zero SHA-1 debug failures on any device).
   - Full **Forgot Password & Reset Password** flow + **Resend OTP** with 60s countdown.
4. **Strong Clean Logic & Strong Backend:**
   - Android Clean Architecture (**MVVM + Unidirectional `StateFlow` + UseCases + Repositories + Room Offline-First Cache + Cloud Delta Sync**).
   - Hardened Express 5 + MongoDB Atlas + Upstash Redis backend with live Groq (`qwen/qwen3.8-27b`, `openai/gpt-oss-120b`, `openai/gpt-oss-20b`) + 5-key OpenRouter (`:free` cost-locked) rotation.
5. **Zero-Defect Testing Gate Before Delivery:** Every domain rule, ViewModel state transition, Compose screen (including OTP persistence, live calorie recalculation, theme & language switching), backend route, and live Vercel endpoint must pass automated tests before any APK is delivered.

### Non-Goals & Anti-Goals
- **Zero visible AI branding:** Never display `"AI"`, `"FitTrack AI"`, `"ذكاء اصطناعي"`, `"ذكي"`, robot icons, or sparkle badges anywhere in the UI, emails, or web pages.
- **No paid OpenRouter models:** Strict `:free` / `openrouter/free` enforcement remains locked in backend config.
- **No hardcoded/fake user data:** Every screen reads real Room DB + synced MongoDB / Vercel API data.
- **No `USE_EXACT_ALARM`:** Keep Play Store-compliant `SCHEDULE_EXACT_ALARM` only.

---

## 2. Architectural Approaches Evaluated

| Approach | Summary | Trade-offs | Decision |
|---|---|---|---|
| **A. Kotlin + Jetpack Compose + Material 3 (Native Android) + Node.js/MongoDB** | Declarative modern UI, instant live Light/Dark + 6 themes without Activity recreation, Clean MVVM + `StateFlow` + Room + Compose UI/Robolectric tests, native Home Widget, local CLI APK build. | Migrates Android codebase from Java 17 to Kotlin 2.0 (same JVM/Android SDK 35 + Gradle 8.10.2 already installed). | **SELECTED** (User approved) |
| **B. Java 17 + Material 3 XML Views** | Retains Java 17 strictly with XML layouts and MVVM. | XML Views are stiffer for rich animations and require full Activity recreation on theme change; slower UI iteration. | Rejected |
| **C. Expo / React Native** | Cross-platform JS/TS mobile + web preview. | Heavier local Android NDK build pipeline on Windows; Home Screen Widget requires custom native bridge. | Rejected |

### Google Sign-In Approach
- **Selected: Browser Web OAuth via Chrome Custom Tabs** (`GET /api/v1/auth/google/start` → Google consent → `GET /api/v1/auth/google/callback` → `kinetic://auth/callback?code=<opaque>&state=<state>` → `POST /api/v1/auth/google/exchange`).
- **Why:** Works identically across every debug APK, release APK, and Android phone without Google Play Services `ApiException: 10` SHA-1 mismatches.
- **Security:** `state` CSRF token (5 min TTL in Redis) validated on both backend and Android client; single-use opaque exchange `code` (60s TTL in Redis) exchanged over HTTPS POST so JWTs never appear in URLs or browser history.
- **Prerequisite:** User sets `GOOGLE_CLIENT_SECRET` in `backend/.env` & Vercel Production and adds `https://kinetic-api-three.vercel.app/api/v1/auth/google/callback` to Authorized Redirect URIs in Google Cloud Console.

---

## 3. Visual Design System ("Warm Precision Studio")

### Appearance Modes
- **Light Mode (First-Class Default Option):** Clean warm porcelain canvas (`#F6F7FA`), pure white cards (`#FFFFFF`), crisp 1dp border (`#E6E9F0`), deep charcoal ink (`#111827`), muted slate (`#64748B`).
- **Dark Mode:** Deep graphite obsidian (`#090C12`), elevated slate surface (`#121722`), raised inner pill (`#1A2130`), subtle 1dp border (`#232D3F`), bone-white ink (`#F5F7FB`), cool muted (`#8A97AB`).
- **System Mode:** Automatically follows Android OS Light/Dark preference.

### 6 Curated Live Themes (`ThemePreset`)
Each theme defines tailored Light & Dark primary, primary-container, and gradient accent tokens while keeping macro colors semantically consistent (Protein Cobalt `#3B82F6`, Carbs Amber `#F59E0B`, Fat Emerald `#10B981`, Water Cyan `#06B6D4`):
1. **`EMBER` (Kinetic Ember — Default):** `#EA580C` (Light) / `#FF6B2C` (Dark)
2. **`COBALT` (Ocean Cobalt):** `#2563EB` (Light) / `#4F8BFF` (Dark)
3. **`EMERALD` (Emerald Vitality):** `#059669` (Light) / `#10B981` (Dark)
4. **`VIOLET` (Royal Studio):** `#7C3AED` (Light) / `#9D6BFF` (Dark)
5. **`ROSE` (Coral Pulse):** `#E11D48` (Light) / `#FB7185` (Dark)
6. **`GOLD` (Obsidian Gold):** `#B45309` (Light) / `#F59E0B` (Dark)

### Typography & Bilingual Layout
- **English (Default, `LTR`):** Bundled geometric sans (`Plus Jakarta Sans` or clean system sans + `fontFeatureSettings = "tnum"` for numeric telemetry).
- **Arabic (`RTL`):** Bundled **Cairo** (`Regular / SemiBold / Bold / ExtraBold`) applied automatically when language is `ar`, paired with `CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl)`.

---

## 4. Application Architecture & Screen Flows

### Navigation & Mandatory Auth Gate
```
App Launch (MainActivity -> KineticNavHost)
  │
  ├─ [No Access/Refresh Token] ──────────────► AuthScreen (Sign In | Register | Google OAuth | Forgot Password)
  │                                               │
  ├─ [Token present, !isVerified OR               ▼
  │   pendingVerifyEmail != null] ───────────► VerifyOtpScreen (Persistent Full-Screen 6-Digit OTP + Paste + 60s Resend)
  │                                               │
  ├─ [Verified, !onboardingDone] ────────────► OnboardingScreen (3-Step Guided Wizard + Live Real-Time Macro Engine)
  │                                               │
  └─ [Verified & Ready] ─────────────────────► MainTabsShell
                                                 ├── Today (Hero Chronograph, 4 Meal Slots, Hydration, Next Workout, Timeline)
                                                 ├── Plans (YouTube-style 16:9 Playlist Cards, Filter Chips, Share/Import FT-XXXXXX)
                                                 ├── Library (898 Photo Exercises, Search, Filters, Exercise Detail BottomSheet)
                                                 ├── Coach (4 Clean Tabs: Workouts | Meal Plan | Meal Search | Ask Coach)
                                                 └── Dining (Healthy Spots, City/Diet Chips, Maps, Save to Playlist, Log Meal)
                                               Sub-screens (Top Bar / Navigation):
                                                 ├── QuickLogScreen (3 Tabs: Catalog | Natural Text | Barcode & Manual)
                                                 ├── PlaylistDetailScreen (YouTube Banner, Numbered Queue, Add Exercise, Schedule)
                                                 ├── ActiveWorkoutScreen (2-Frame Stage, YouTube Link, Overload, Rest Ring, Live Swap, Queue)
                                                 ├── CalendarScreen (7-Day Interactive Strip, TimePicker, Presets, Exact Alarms)
                                                 ├── ProgressScreen (Smooth Bezier Weight Chart, 7-Day Calorie Bars, KPIs)
                                                 └── SettingsScreen (Light/Dark/System, 6 Themes, English/Arabic, Body Goals, Account/Logout/Delete)
```

### Key Logic & Data Guarantees
1. **Live Reactive Macro Calculation (`CalculateMacrosUseCase`):** Pure Kotlin function invoked on every state mutation (`gender`, `age`, `weightKg`, `heightCm`, `activityLevel`, `goal`) in `OnboardingViewModel` — recomputes `bmr`, `tdee`, `dailyCalories`, `proteinG`, `carbsG`, `fatG`, `waterMl`, `bmi` instantaneously with safe clamping and zero NaN states.
2. **Offline-First Room + Bidirectional MongoDB Sync:** All food logs, water logs, body metrics, playlists, playlist items, workout set logs, and schedule events are saved locally in Room immediately (instant UI + Home Widget refresh) and synchronized to Vercel MongoDB via `SyncManager` (`POST /api/v1/sync/push` + `GET /api/v1/sync/pull` + `PUT /api/v1/profile`).
3. **Full Bilingual Consistency:** `AppLanguage` (`EN` default, `AR` switchable) is passed in every API request (`lang: "en" | "ar"`) and controls Exercise/Food display names (`nameEn` vs `nameAr`).
4. **Home Screen Widget (`TodayScheduleWidgetProvider`):** Offline-first RemoteViews widget updated live whenever food, water, profile, or schedule changes; displays localized remaining calories, protein, water, and today's scheduled events.

---

## 5. Backend Hardening Contract

Keeping our proven Express 5 + Mongoose 9 + Zod 4 + Upstash Redis + Vercel architecture, adding:
1. **Google Web OAuth Flow (CSRF + One-Time Code Exchange):**
   - `GET /api/v1/auth/google/start?state=<clientState>` → Validates `state`, stores `oauth:state:<state>` in Redis (300s), redirects to Google OAuth 2.0 consent URL (`scope=openid email profile`).
   - `GET /api/v1/auth/google/callback?code=<googleCode>&state=<clientState>` → Verifies `state` in Redis (single-use), exchanges `googleCode` at `https://oauth2.googleapis.com/token` using `GOOGLE_CLIENT_ID` + `GOOGLE_CLIENT_SECRET`, verifies `id_token` / userinfo, upserts verified user in MongoDB, generates 32-byte random opaque `exchangeCode` stored in Redis (60s TTL) mapped to `{ userId }`, and redirects to `kinetic://auth/callback?code=<exchangeCode>&state=<clientState>` (with a styled fallback HTML button if browser blocks auto-redirect).
   - `POST /api/v1/auth/google/exchange` `{ code: string }` → Consumes single-use `exchangeCode` from Redis and returns standard `{ accessToken, refreshToken, user }`.
2. **Email OTP Reliability & Mandatory Auth Gate (Builder-Verified Contract):**
   - `POST /api/v1/auth/resend-otp` `{ email: string }` → Enforces 60-second cooldown in Redis (`auth:otp:cooldown:<email>`), issues fresh 6-digit OTP, sends via Resend.
   - `POST /api/v1/auth/register` → Attempts Resend OTP delivery and returns `{ accessToken, refreshToken, user: { id, email, isVerified, onboardingDone }, verificationRequired: boolean, emailDelivered: boolean }`. When Resend delivers (owner email or verified domain), `isVerified = false` and `verificationRequired = true` → Android navigates to persistent full-screen `VerifyOtpScreen`. When Resend returns HTTP 403/422 sandbox restriction (unverified custom domain), account auto-activates (`isVerified = true, verificationRequired = false`) so live registration never returns 500; once a verified domain is added to Resend, strict OTP applies to 100% of emails automatically with zero code changes.
   - `POST /api/v1/auth/login` → If user exists with valid password and `emailVerifiedAt === null`, issues tokens with `verificationRequired: true` and triggers an OTP send (respecting 60s cooldown) so Android routes directly to persistent `VerifyOtpScreen`.
   - Strict `requireVerifiedUser` enforced on `/api/v1/profile`, `/api/v1/ai/*`, `/api/v1/playlists/*`, `/api/v1/sync/*` so unverified sessions can only complete OTP verification or log out.
   - `POST /api/v1/auth/guest` gated behind `ALLOW_GUEST_AUTH=false` in production (mandatory auth enforced).
   - Keep existing `POST /api/v1/auth/google` (`idToken`) alongside new Web OAuth routes (`/google/start`, `/google/callback`, `/google/exchange`) for backwards compatibility and test coverage.
3. **Cloud Persistence of `onboardingDone` & Clean v3 Migration:**
   - Add explicit `onboardingDone: boolean` (default `false`) to MongoDB `UserProfile`, set to `true` on `PUT /api/v1/profile`, and return `user.onboardingDone` in all auth token responses + `GET /api/v1/profile` so returning users on a new device skip onboarding while brand-new Email/Google users always complete it once.
   - Android v3 (`versionCode = 3`, single package ID `com.kinetic.app` with no `.debug` suffix so `kinetic://auth/callback` never triggers dual-install disambiguation) uses a clean Room v3 database (`fallbackToDestructiveMigration()`) and clears any legacy v2 guest session token on upgrade so the Mandatory Auth Gate runs cleanly.
4. **AI Reliability:** Preserve our live verified Groq (`qwen/qwen3.8-27b`, `openai/gpt-oss-120b`, `openai/gpt-oss-20b`) + 5-key OpenRouter (`:free` cost-locked) router with model-level upstream `429` isolation and `lang: 'en' | 'ar'` defaulting to `'en'`.

---

## 6. Automated Testing & Verification Gate (Pre-Delivery)

Nothing is delivered until ALL 5 verification gates pass with fresh output:
1. **Backend Unit & Integration Suite:** `npx tsc --noEmit && npm run build && npm test` (60+ Vitest tests covering Google Web OAuth start/callback/exchange, resend OTP cooldown, strict verified-user gate, AI router, sync, catalog, security).
2. **Live Vercel Production Smoke Suite:** Automated Node script verifying `health`, `register`, `resend-otp`, `login`, `google/start` redirect, `profile`, `coach-ask`, `parse-meal`, `discover-restaurants`, `generate-workout-playlist`, `generate-meal-playlist`, `suggest-meals` in BOTH `en` and `ar`.
3. **Android Unit & ViewModel Tests (`gradle testDebugUnitTest`):**
   - `MacroCalculatorTest` (exact formula verification across Gender/Age/Weight/Height/Activity/Goal — including Cut weight/height mutations).
   - `AuthViewModelTest` (mandatory auth gate, register → `VerifyOtp` persistence across process kill, resend OTP timer, Google OAuth state validation & code exchange).
   - `OnboardingViewModelTest` (live reactive recalculation on every field edit).
   - `SettingsViewModelTest` (Light/Dark/System, all 6 themes, English default ↔ Arabic RTL switch).
   - `NutritionViewModelTest`, `CoachViewModelTest`, `PlaylistsViewModelTest`, `WorkoutPlayerViewModelTest`, `CalendarViewModelTest`.
4. **Android Compose UI Tests via Robolectric (`gradle testDebugUnitTest`):**
   - Renders real Compose UI on JVM: verifies `AuthScreen` renders Sign In/Register/Google, `VerifyOtpScreen` survives Activity recreation without losing state or email, `OnboardingScreen` updates displayed calories & protein live when weight/height changes, `SettingsScreen` switches Light/Dark, themes, and English ↔ Arabic!
5. **Build, Security & Brand Hygiene Gate:**
   - Zero occurrences of `AI` / `FitTrack` / `ذكي` in Android user-facing strings.
   - Zero real secrets in git diff / history; clean push to `origin main`.
   - Clean `gradle assembleDebug` (`BUILD SUCCESSFUL`, `GRADLE_EXIT=0`, fresh `app-debug.apk`).

---

## 7. Open Configuration Needed From User Before Google Web OAuth Goes Live

To activate **Google Web OAuth** on `https://kinetic-api-three.vercel.app`, the user needs to:
1. Provide (or add to `backend/.env` and Vercel Production) `GOOGLE_CLIENT_SECRET` from the same Google Cloud Web OAuth Client as `GOOGLE_CLIENT_ID`.
2. In Google Cloud Console → Credentials → that Web OAuth Client → **Authorized redirect URIs**, add:
   `https://kinetic-api-three.vercel.app/api/v1/auth/google/callback`

*(Note: Backend & Android build and all automated tests work immediately; Google Web OAuth live redirect activates the second `GOOGLE_CLIENT_SECRET` + Redirect URI are set.)*
