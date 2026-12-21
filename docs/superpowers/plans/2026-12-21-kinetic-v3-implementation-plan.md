# KINETIC v3 — Ground-Up Rebuild Implementation Plan

> **For agentic workers:** Implementing via executing-plans with full automated verification gates before delivery.

**Goal:** Rebuild KINETIC from the ground up with **Kotlin + Jetpack Compose + Material 3**, **English-first + Arabic RTL**, **Light/Dark/System + 6 live themes**, **Mandatory Auth + Persistent Full-Screen 6-Digit OTP + Chrome Custom Tabs Google Web OAuth**, **Real-Time Live Macro Calculator**, **898 Photo Exercises + YouTube Playlists + Active Workout Player + Coach Studio + Healthy Dining + Calendar + Progress Charts + Home Widget**, hardened **Node.js/MongoDB/Vercel Backend**, and a **100% automated test gate (Vitest + Live Vercel E2E + JUnit + Robolectric + Compose UI Tests)** before handing over the APK.

**Spec:** [2026-12-21-kinetic-v3-compose-design.md](file:///d:/Downloads/fittracking/docs/superpowers/specs/2026-12-21-kinetic-v3-compose-design.md)

## Milestones
1. Backend v3 upgrade (`Google Web OAuth`, `POST /auth/resend-otp`, `onboardingDone` in MongoDB, `verificationRequired`, `ALLOW_GUEST_AUTH=false`, EN default) + 60+ Vitest tests.
2. Deploy Backend v3 to Vercel & run live EN/AR smoke suite.
3. Scaffold Kotlin 2.0 + Jetpack Compose + Material 3 + Room + KSP + Robolectric + Compose UI Test project (`com.kinetic.app`, `versionCode 3`).
4. Build Senior Design System (`KineticTheme`, Light/Dark/System, 6 curated color themes, Plus Jakarta Sans + Cairo fonts, `AppStrings` EN/AR, custom Compose Canvas charts).
5. Build Clean Core Data & Network Layer (Room v3, 898 exercises + 50 Egyptian foods, Retrofit + OkHttp auto-refresh, `CalculateMacrosUseCase`, Tink `SessionStore` with persisted `pendingVerifyEmail`).
6. Build Mandatory Auth (`AuthScreen`, Persistent Full-Screen `VerifyOtpScreen`, `ForgotPasswordScreen`, Chrome Custom Tabs Google Web OAuth) + 3-Step Live `OnboardingScreen`.
7. Build All Core Compose Feature Screens (`TodayScreen`, `QuickLogScreen`, `PlaylistsScreen`, `PlaylistDetailScreen`, `ActiveWorkoutScreen`, `ExerciseLibraryScreen` + Preview BottomSheet, `CoachScreen`, `DiningScreen`, `CalendarScreen`, `ProgressScreen`, `SettingsScreen`) + Live Home Screen Widget.
8. Run Full Automated Android Test Suite (`gradle testDebugUnitTest`: `MacroCalculatorTest`, `AuthAndOtpPersistenceTest`, `OnboardingLiveCalcUiTest`, `ThemeAndLanguageUiTest`, `NutritionAndWorkoutTest`) + Zero-AI audit.
9. Build Final `app-debug.apk` (`BUILD SUCCESSFUL`), clean secret-free push to `origin main`, and deliver full verified report.
