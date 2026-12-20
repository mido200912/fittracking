# KINETIC (كينتيك) — Native Android Fitness, Nutrition & Coaching Platform

Full-stack athletic fitness, Arabic/Egyptian nutrition tracking, YouTube-style workout & meal playlists, healthy dining discovery, interactive calendar reminders, and home screen widget platform.

## Architecture

- **Android App (`android/`)**: Native **Java 17**, Material 3, Room offline-first SQLite database, Retrofit 2.11 + OkHttp automatic guest/refresh token flow, Tink hardware-encrypted token storage, Glide 2-frame exercise stage, bundled **Cairo** Arabic typography, custom Canvas telemetry dials & charts, 898 open-source photo exercises (`free-exercise-db`), 50+ Egyptian/Arabic staple foods, Google Sign-In (`play-services-auth`), and Android Home Screen Widget.
- **Backend API (`backend/`)**: **Node.js + TypeScript + Express 5**, **MongoDB Atlas (Mongoose 9)**, **Upstash Redis** rate-limiting & caching, **5-Key OpenRouter (`:free` cost-locked)** + **Groq (`qwen/qwen3.8-27b`, `openai/gpt-oss-120b`, `openai/gpt-oss-20b`)** failover pool, Open Food Facts + USDA barcode/food lookup, OpenStreetMap Overpass dining enrichment, Resend email OTP, and **Vercel Serverless** deployment.

## Live API

- Production Base URL: `https://kinetic-api-three.vercel.app`
- Health Check: `GET /api/v1/health`

## Local Setup

### Backend
```bash
cd backend
cp .env.example .env   # Fill MongoDB Atlas, Upstash Redis, 5 OpenRouter keys, Groq key, JWT secrets
npm install
npm test
npm run build
```

### Android APK (Headless CLI — No Android Studio Required)
Requires JDK 17, Android SDK 35 (`build-tools;35.0.0`), and Gradle 8.10.2:
```powershell
cd android
gradle assembleDebug --no-daemon
```
Output APK: `android/app/build/outputs/apk/debug/app-debug.apk`

### Google Sign-In Setup (Debug APK)
Register an Android OAuth Client in Google Cloud Console for package `com.kinetic.app.debug` (or `com.kinetic.app` for release) using your keystore's SHA-1 fingerprint, and set the Web Client ID in `GOOGLE_CLIENT_ID`.
