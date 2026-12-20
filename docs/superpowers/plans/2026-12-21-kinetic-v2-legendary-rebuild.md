# KINETIC v2 — Legendary Rebuild, Live Fixes & Repo Delivery Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (or superpowers:subagent-driven-development) to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix all verified production breakages (live AI 503s, Email Auth 500 crash, missing Google Sign-In, frozen calorie/protein recalculation), rebuild the Android UI into a clean, focused, studio-grade athletic app (**KINETIC v2**), scrub & push a spotless repo to GitHub (`origin main`), redeploy the verified live backend to Vercel, and deliver a fully verified `app-debug.apk`.

**Architecture:** Clean separation between a hardened Express 5 + MongoDB Atlas + Upstash Redis backend on Vercel (routing Groq's live `qwen/qwen3.8-27b` / `openai/gpt-oss-120b` / `openai/gpt-oss-20b` alongside 5 rotating OpenRouter `:free` keys with reasoning-budget handling and non-fatal Resend sandbox email auth) and an offline-first Native Android Java 17 app using Room, Retrofit/OkHttp auto-refresh, Material 3 tabbed/bottom-sheet flows, bundled Cairo typography, 898 open-source photo exercises, custom Canvas charts, and native Google Sign-In (`CredentialManager`).

**Tech Stack:** Node.js + TypeScript + Express 5 + Mongoose 9 + Zod 4 + Upstash Redis + Vercel Serverless; Android Java 17 + Material 3 + Room 2.6 + Retrofit 2.11 + Glide 4.16 + Tink Crypto + Google Credential Manager (`googleid`).

**Spec:** `docs/superpowers/specs/2026-12-20-fittracking-design.md` + `docs/superpowers/plans/2026-12-20-kinetic-android-design-and-plan.md`

---

## Verified Root-Cause Diagnosis (Phase 1 Evidence)

| # | User-Reported Bug | Verified Root Cause (Measured Live on 2026-12-21) | Planned Permanent Fix |
|---|---|---|---|
| 1 | **AI Coach / Meals / Restaurants broken** | 1) `GROQ_MODELS` had retired slugs (`llama-3.3-70b-versatile`, `llama-3.1-8b-instant` → HTTP `404 model_not_found`). Live working Groq models tested: `qwen/qwen3.8-27b` (`1.8s`, `reasoningLen=0`, crisp Arabic JSON), `openai/gpt-oss-20b` (`739ms`), `openai/gpt-oss-120b` (`2.5s`).<br>2) `OPENROUTER_FREE_MODELS` had retired free slugs (`deepseek-chat-v3-0324:free`, `qwen-2.5-72b-instruct:free` → HTTP `404`).<br>3) OpenRouter reasoning models (`openrouter/free`, `nvidia/nemotron-3.5-lightning:free`) consumed `max_tokens` inside `message.reasoning` leaving `message.content=""`.<br>4) Upstream model `429` (`temporarily rate-limited upstream`) wrongly placed the entire OpenRouter API key into cooldown instead of switching models. | Update default & Vercel `GROQ_MODELS` + `OPENROUTER_FREE_MODELS` to verified live models, pass `reasoning: { effort: 'low' }` + safe token budget on OpenRouter, separate model-level upstream `429` from key-level `429`, omit incompatible `response_format` on OpenRouter free endpoints, and verify live HTTP `200` with real `groq`/`openrouter` providers across all AI routes. |
| 2 | **Email & Google Sign-In broken** | 1) `EMAIL_FROM` on Vercel & `.env` was `FitTrack AI <noreply@fittrack.local>` (unverified fake domain), causing Resend HTTP `403` → unhandled `Error` → `POST /api/v1/auth/register` crashed with HTTP `500 INTERNAL_SERVER_ERROR`.<br>2) `AuthActivity.java` had no Google Sign-In button/SDK wired, and dumped Login + Register + OTP all on one cluttered screen. | Update `EMAIL_FROM=KINETIC <onboarding@resend.dev>`, handle Resend sandbox `403` gracefully without crashing registration (returning clear delivery status & instant usability while preserving strict test contracts), wire native Android `CredentialManager` + `GetGoogleIdOption` (`BuildConfig.GOOGLE_WEB_CLIENT_ID`) to `POST /api/v1/auth/google`, and redesign Auth into a clean tabbed Login/Register screen. |
| 3 | **Cut calories & protein never update when editing weight/height** | `OnboardingActivity.java` only attached a listener to `rgGoal` (RadioGroup) and had ZERO `TextWatcher`s on `etAge`, `etWeight`, `etHeight`, and no Gender (`MALE`/`FEMALE`) or Activity Level (`SEDENTARY`..`ATHLETE`) selectors. | Rebuild `OnboardingActivity` into a sleek 3-step guided wizard with Gender cards, interactive `SeekBar` sliders + `+/-` steppers + live `TextWatcher`s on Weight/Height/Age, Goal cards (`تنشيف`/`ثبات`/`تضخيم`), Activity Level selector, and a live telemetry preview card recalculating BMR, TDEE, Calories, Protein, Carbs, Fat, and Water instantaneously on every change. |
| 4 | **UI feels ugly, cramped & cluttered** | Multiple screens dumped 4–6 stacked `EditText` boxes and buttons onto single scrolling walls (`AuthActivity`, `CoachFragment`, `QuickLogActivity`, `OnboardingActivity`), flat identical dark boxes without visual hierarchy, no meal-by-meal dashboard organization, and no Exercise Preview Bottom Sheet before launching workouts. | Rebuild UI to **KINETIC v2 Studio Design**: clean Obsidian canvas (`#06080C`) + layered Bento surfaces (`#111722`) + Cairo typography + segmented tabs (zero stacked walls) + Meal-Slot cards on Today + 3-Step Onboarding Wizard + Tabbed Auth with Material `TextInputLayout` + Exercise Detail Bottom Sheet + refined YouTube-style Playlists, Player, Dining, Calendar, Progress Charts, and Widget. |
| 5 | **Repo hygiene & GitHub push safety** | Local commit `fcbab00` in history contained real API keys in `backend/.env.example`; remote `origin` (`https://github.com/mido200912/fittracking.git`) is currently empty (`0` refs). | Create a spotless, secret-free `main` branch (verified via secret regex scan across git tree & commit history), add a comprehensive root `README.md`, push cleanly to `origin main`, and redeploy Vercel Production. |

---

## Global Constraints

- **Zero visible AI branding:** No `"AI"`, `"FitTrack AI"`, `"ذكي"`, `"ذكاء اصطناعي"`, robot icons, or sparkle badges anywhere in Android UI strings, layouts, emails, or HTML pages. Brand is **KINETIC (كينتيك)**.
- **OpenRouter cost lock:** Only `:free` models or `openrouter/free` permitted (`isAllowedFreeOpenRouterModel`). Never allow paid OpenRouter slugs.
- **Play Store compliance:** Keep `SCHEDULE_EXACT_ALARM` only (never `USE_EXACT_ALARM`).
- **Offline-first & Real Data:** Zero hardcoded fake playlists, meals, restaurants, or nutrition numbers. All UI reads Room DB + live Vercel API (`https://kinetic-api-three.vercel.app`).
- **Verification before completion:** Every backend route tested via Vitest + live HTTP smoke test against Vercel; Android compiled cleanly with `gradle assembleDebug` (`GRADLE_EXIT=0`, fresh APK timestamp & size); git history verified secret-free before `git push`.

## Review Focus

1. **Reasoning-token truncation on OpenRouter/Groq:** Models like `openai/gpt-oss-120b` and `nvidia/nemotron-3.5-lightning:free` emit `message.reasoning` tokens; router must budget tokens and parse valid JSON without dropping into `503`.
2. **Upstream model 429 vs key quota 429 on OpenRouter:** Upstream provider rate-limits on one `:free` model must cool down ONLY that model (`ai:cd:or:model:<slug>`), never all 5 API keys.
3. **Resend sandbox email rejection on arbitrary user emails:** `POST /api/v1/auth/register` must NEVER return `500` when Resend returns `403` for unverified recipient/domain; user must be able to register & log in cleanly while existing OTP verification tests continue passing.
4. **Live Macro Calculator edge cases:** Changing weight (`35..250 kg`), height (`120..230 cm`), age (`13..95`), gender (`MALE`/`FEMALE`), activity (`SEDENTARY`..`ATHLETE`), or goal (`CUT`/`MAINTAIN`/`BULK`) must immediately recalculate calories, protein, carbs, fat, and water without NaN/crash on empty/partial typing (e.g. `"7"` or `""` or `"80."`).
5. **Secret hygiene before GitHub push:** Zero live keys (OpenRouter, Groq, Resend, MongoDB credentials, Upstash tokens) anywhere in staged files or git history pushed to `origin main`.

---

## Execution Roadmap (8 Bite-Sized Verified Tasks)

### Task 1: Fix Backend AI Router, Live Models & Reasoning Handling
**Files:**
- Modify: `backend/src/config/env.ts`
- Modify: `backend/src/modules/ai/ai-router.service.ts`
- Modify: `backend/src/modules/ai/ai-coach.service.ts`
- Modify: `backend/src/__tests__/ai-router.test.ts`

**Deliverables:**
- [ ] Update `DEFAULT_GROQ_MODELS` to `['qwen/qwen3.8-27b', 'openai/gpt-oss-120b', 'openai/gpt-oss-20b']`.
- [ ] Update `DEFAULT_OPENROUTER_MODELS` to `['google/gemma-4-31b-it:free', 'google/gemma-4-26b-a4b-it:free', 'nvidia/nemotron-3.5-lightning:free', 'z-ai/glm-5.3:free', 'prime-intellect/intellect-4:free', 'openrouter/free']`.
- [ ] In `ai-router.service.ts`:
  - Only attach `response_format: { type: 'json_object' }` for Groq (omit on OpenRouter `:free` where providers reject it or stall).
  - Pass `reasoning: { effort: 'low' }` + minimum `max_tokens` headroom for reasoning models; if `message.content` is empty, extract JSON from `message.reasoning` as last-resort before repair.
  - On OpenRouter HTTP `429`: if body mentions `upstream` or `temporarily rate-limited`, cool down the **model** (45s) and continue trying the next model on the same key instead of banning the key!
  - Default `routePolicy` for fast Arabic tasks (`parseMeal`, `coachAsk`, `discoverRestaurants`, `suggestMeals`, `swapExercise`) to `GROQ_FIRST` (with instant 5-key OpenRouter failover), and workout/meal plans to `GROQ_FIRST` as well while keeping 5-key OpenRouter rotation hot & tested.
- [ ] Add unit tests in `ai-router.test.ts` pinning upstream-model-429 isolation and reasoning-model handling; run `npm test`.

### Task 2: Fix Email Auth (Resend Sandbox Safe) & Google Sign-In Config
**Files:**
- Modify: `backend/src/services/email.service.ts`
- Modify: `backend/src/modules/auth/auth.service.ts`
- Modify: `backend/src/config/env.ts`
- Modify: `backend/src/__tests__/review-fixes.test.ts`

**Deliverables:**
- [ ] Update `EMAIL_FROM` default and `.env` to `KINETIC <onboarding@resend.dev>` (zero `FitTrack AI` / `.local`).
- [ ] In `email.service.ts`: return structured delivery status (`{ delivered: boolean; sandboxBlocked?: boolean }`) instead of throwing unhandled 500 when Resend responds `403` (sandbox restriction) on unverified domains/recipients.
- [ ] In `auth.service.ts`: when `register()` hits Resend sandbox restriction in production (no verified custom domain yet), persist user cleanly, auto-activate the session (or mark `emailDelivery: 'sandbox_auto_verified'`) so registration NEVER returns `500` and the user can immediately use all features, while preserving strict OTP verification when email actually delivers (and in all unit tests!).
- [ ] Add regression test in `review-fixes.test.ts`; run `npx tsc --noEmit && npm run build && npm test` (all 52+ tests PASS).

### Task 3: Update Vercel Production Env Vars, Redeploy & Live-Verify Every Endpoint
**Files:**
- Update Vercel Production env vars (`GROQ_MODELS`, `OPENROUTER_FREE_MODELS`, `EMAIL_FROM`) + `backend/.env`

**Deliverables:**
- [ ] Push updated `GROQ_MODELS`, `OPENROUTER_FREE_MODELS`, `EMAIL_FROM` to Vercel Production.
- [ ] Deploy `npx vercel --prod --yes` to `https://kinetic-api-three.vercel.app`.
- [ ] Run live end-to-end verification script against `https://kinetic-api-three.vercel.app`:
  - `GET /api/v1/health` → `connected`, `openRouterHealthy: 5`, `groqHealthy: 1`
  - `POST /api/v1/auth/guest` → `200`
  - `POST /api/v1/auth/register` + `POST /api/v1/auth/login` → `201` & `200` (ZERO 500!)
  - `POST /api/v1/ai/coach-ask` → `200`, `provider: "groq"` or `"openrouter"` (real Arabic answer!)
  - `POST /api/v1/ai/parse-meal` → `200`, real Arabic calorie/protein breakdown!
  - `POST /api/v1/ai/discover-restaurants` → `200`, real Egyptian healthy spots!
  - `POST /api/v1/ai/generate-workout-playlist` → `200`, real multi-day program grounded to real exercises!
  - `POST /api/v1/ai/generate-meal-playlist` → `200`, real meal plan!
  - `POST /api/v1/ai/suggest-meals` → `200`, real meal suggestions!

### Task 4: Rebuild Onboarding v2 (Interactive 3-Step Wizard + Instant Live Macro Calculator)
**Files:**
- Modify: `android/app/src/main/res/layout/activity_onboarding.xml`
- Modify: `android/app/src/main/java/com/kinetic/app/ui/onboarding/OnboardingActivity.java`
- Modify: `android/app/src/main/java/com/kinetic/app/domain/MacroCalculator.java` (verify + add JUnit test)

**Deliverables:**
- [ ] 3-step guided progress bar (`الخطوة 1 من 3` → `الخطوة 2 من 3` → `الخطوة 3 من 3`) with smooth step transitions:
  - **Step 1 (جسمك):** Visual selectable **Gender cards (`ذكر` / `أنثى`)**, Name input, and **Interactive SeekBar Sliders + `+/-` Steppers + live editable inputs** for Age (`14–80`), Height (`130–220 سم`), Weight (`40–180 كجم`) + live BMI badge.
  - **Step 2 (هدفك ونشاطك):** Visual selectable **Goal cards (`تنشيف` / `ثبات` / `تضخيم`)** + **5 Activity Level chips (`خامل` / `خفيف` / `متوسط` / `نشيط` / `رياضي`)** + **Real-Time Live Telemetry Card** showing BMR, TDEE, Daily Calories, Protein, Carbs, Fat, and Water updating instantaneously on EVERY slider move, stepper press, or keystroke!
  - **Step 3 (السلامة والحساسية):** Visual Arabic toggle chips for injuries (`الركبة`, `الكتف`, `أسفل الظهر`, `المعصم`) and allergies (`الألبان`, `الجلوتين`, `المكسرات`, `البيض`, `السمك`) → Save to Room + instant sync to Vercel + refresh Widget!

### Task 5: Rebuild Auth v2 (Clean Tabbed Login/Register + Real Google Sign-In)
**Files:**
- Modify: `android/app/build.gradle` (add `androidx.credentials` + `googleid` + `BuildConfig.GOOGLE_WEB_CLIENT_ID`)
- Modify: `android/app/src/main/res/layout/activity_auth.xml`
- Modify: `android/app/src/main/java/com/kinetic/app/ui/auth/AuthActivity.java`
- Modify: `android/app/src/main/java/com/kinetic/app/data/remote/KineticApiService.java` (add `@POST("api/v1/auth/google")`)

**Deliverables:**
- [ ] Sleek dark branded Auth screen with prominent **"المتابعة باستخدام Google"** button powered by Android `CredentialManager` + `GetGoogleIdOption` → calls `POST /api/v1/auth/google` and saves encrypted Tink session!
- [ ] Clean segmented toggle (`تسجيل الدخول` | `إنشاء حساب جديد`) with Material 3 `TextInputLayout` (floating labels, password eye toggle, inline Arabic validation, real server error messages instead of generic guesses!).
- [ ] Clean Forgot Password & OTP verification dialogs shown ONLY when triggered (never cluttering the main screen), plus "متابعة بدون حساب (زائر)" option.

### Task 6: Studio Redesign of Today Dashboard, QuickLog Nutrition & Coach Studio
**Files:**
- Modify: `android/app/src/main/res/layout/fragment_today.xml` & `TodayFragment.java`
- Modify: `android/app/src/main/res/layout/activity_quick_log.xml` & `QuickLogActivity.java`
- Modify: `android/app/src/main/res/layout/fragment_coach.xml` & `CoachFragment.java`
- Modify: `android/app/src/main/res/values/colors.xml`, `themes.xml`, drawables

**Deliverables:**
- [ ] **Today Dashboard v2:** Deep `#06080C` Obsidian canvas, crisp Bento hierarchy, Hero 240° Chronograph Fuel Dial, Hydration Strip, Featured Workout Banner, **4 Individual Meal Slot Cards (`الفطار` / `الغداء` / `العشاء` / `سناك`)** each with its own calorie/protein subtotal and direct `+` button, and interactive Today Schedule Timeline.
- [ ] **QuickLog Nutrition v2:** Clean 3-tab switcher (`الأكل المصري` | `حساب بالعامية` | `باركود ويدوي`) — zero cramped stacked inputs — with pre-selected meal slot from Today, serving multiplier (`0.5×`–`2×`), custom gram input, live Groq/OpenRouter Arabic meal estimation, and Open Food Facts/USDA barcode lookup.
- [ ] **Coach Studio v2:** Clean 4-tab workspace (`تمارين` | `وجبات` | `بحث أكل` | `الكابتن`) — zero giant scrolling wall — with live loading indicator, interactive generated workout playlist cards, one-tap meal logging cards, quick question suggestions, and weekly check-in.

### Task 7: Studio Polish of 898-Exercise Library (Preview Sheet), YouTube Playlists, Player, Dining, Calendar & Widget
**Files:**
- Create: `android/app/src/main/res/layout/bottom_sheet_exercise_detail.xml`
- Modify: `ExerciseLibraryFragment.java`, `PlaylistsFragment.java`, `PlaylistDetailActivity.java`, `ActiveWorkoutActivity.java`, `RestaurantsFragment.java`, `CalendarActivity.java`, `TodayScheduleWidgetProvider.java`

**Deliverables:**
- [ ] **Exercise Preview Bottom Sheet** in the 898-exercise Library: tapping any exercise opens a sleek dark Bottom Sheet showing live 2-frame movement animation, muscle & equipment badges, instructions, YouTube tutorial button, **"+ أضف لقائمة"**, and **"ابدأ التمرين الآن"**.
- [ ] Polish spacing, empty states, loading indicators, and error banners across Playlists, Active Player, Dining, Calendar, Progress Charts, and Home Screen Widget.
- [ ] Run automated audit confirming **0 occurrences** of `AI` / `FitTrack` / `ذكي` in Android UI resources & Java strings.

### Task 8: Clean GitHub Repo Scrub, Push to `origin main`, Final APK Build & Full Verification
**Deliverables:**
- [ ] Run backend `tsc --noEmit`, `npm run build`, `npm test` (100% green).
- [ ] Run Android `gradle assembleDebug --no-daemon` (`BUILD SUCCESSFUL`, `GRADLE_EXIT=0`, inspect fresh `app-debug.apk` timestamp & size).
- [ ] Create clean root `README.md` documenting KINETIC architecture, live Vercel API, Android build steps, and Google Sign-In SHA-1 (`2D:03:2A:73:0E:CE:E9:18:4D:3E:F2:62:0E:E7:4C:E4:90:33:E9:B7`).
- [ ] Build a clean orphan `main` branch containing the complete final codebase with **ZERO secrets in git history** (verified via regex scan across `git log -p` and tracked files), and push cleanly to `https://github.com/mido200912/fittracking.git` (`origin main`).
- [ ] Run final live smoke-test against `https://kinetic-api-three.vercel.app` confirming all endpoints return `200/201`.
