# Milestone 1: Node.js Backend Core, MongoDB & AI 5-Key Gateway Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build and thoroughly test the complete Node.js + TypeScript + Express 5 + MongoDB (Mongoose) backend for FitTrack AI, including Auth/OTP/Account Deletion, Exercise & Arabic Food catalogs, Offline-First Delta Sync, the 5-Key OpenRouter + Groq AI Rotation Gateway with Smart Quota Shield, all 8 AI Coach endpoints, and Immutable Playlist Sharing.

**Architecture:** Modular layered Express 5 monolith (`config/`, `models/`, `middlewares/`, `services/`, `modules/{auth,profile,catalog,sync,ai,playlists}`) backed by MongoDB (Mongoose ODM with UUID `_id` strings for seamless Android Room sync) and an abstracted Cache/State Store supporting both Upstash Redis REST in production and an in-memory adapter for zero-dependency local dev and Vitest integration testing (`mongodb-memory-server`).

**Tech Stack:** Node.js 24 LTS (ESM), TypeScript 5, Express 5, Mongoose 9, Zod, Argon2, JSONWebToken, Helmet, CORS, Vitest, Supertest, `mongodb-memory-server`.

**Spec:** `docs/superpowers/specs/2026-12-20-fittracking-design.md`

## Global Constraints

- Backend runtime is Node.js (ESM `"type": "module"`) + TypeScript (`strict: true`) + Express 5 + MongoDB/Mongoose ODM (NOT PostgreSQL/Prisma).
- Zero hardcoded API keys or secrets anywhere in source files; every secret loads via Zod-validated `env.ts` and fails fast in production.
- OpenRouter model guard MUST reject any model slug that does not end with `:free` or equal `openrouter/free` so paid billing is impossible.
- Passwords MUST be hashed with `argon2` (`argon2id`); refresh tokens MUST be hashed before persistence and rotated on every refresh.
- All user-owned synced documents use client-generated UUIDv4 strings in `_id`, UTC epoch ms `updatedAt`, and nullable `deletedAt` soft tombstones.
- AI endpoints MUST require a verified user (`emailVerifiedAt != null`), enforce per-user daily budgets in the store (2 full plans/day, 15 quick actions/day, 1 weekly check-in/week), emit `X-AI-Remaining-Daily`, validate all AI outputs with Zod, and bypass cross-user plan cache whenever `injuries.length > 0`, `allergies.length > 0`, or `variationSeed > 0`.
- Weekly AI adaptive check-in calorie adjustment MUST be hard-clamped to `[-250, +250]` kcal in deterministic backend code regardless of what the LLM suggests.
- NoSQL injection operators (`$gt`, `$ne`, `$where`) MUST be prevented via Zod validation on all inputs and Mongoose `sanitizeFilter: true`.
- Shared playlists MUST be immutable snapshots (`shared_playlist_snapshots`) containing zero PII, and account deletion MUST cascade-delete user data while preserving anonymized snapshots (`ownerUserId = null`).

## Review Focus

1. **Refresh token reuse / revocation:** A logged-out or previously rotated refresh token must be rejected with `401` and invalidate the active session instead of silently issuing a new access token.
2. **All 5 OpenRouter keys + Groq simultaneously failing (429/402/5xx):** `POST /api/v1/ai/generate-workout-playlist` must fall back to a deterministic offline workout template (filtered by equipment & injuries) instead of returning `500` or crashing.
3. **Safety bypass & post-AI allergy/injury filtering:** A user with `injuries: ["KNEE"]` or `allergies: ["DAIRY"]` must never receive a cached cross-user plan generated for a healthy user, and any contraindicated exercise/ingredient returned by the LLM must be stripped/replaced before responding.
4. **Delta Sync LWW & stale overwrite protection:** Pushing a document with an older `updatedAt` than the server's stored version must NOT overwrite the newer server version, and deleted tombstones (`deletedAt != null`) must propagate in `GET /api/v1/sync/pull`.
5. **Malicious/NoSQL-injected or oversized payloads:** Sending `{ "email": { "$ne": null } }` to `/auth/login` or a >300-char prompt-injection payload to `/ai/parse-meal` must be rejected with `400` by Zod before touching MongoDB or calling an LLM.

---

## File Structure

```text
backend/
├── package.json
├── tsconfig.json
├── vitest.config.ts
├── .env.example
├── data/
│   ├── exercises-starter.json        # Normalized open-source free-exercise-db + wger sample + Arabic names
│   └── arabic-foods.json             # Curated Egyptian/Arabic staple foods (~60+ core verified items, extensible)
├── scripts/
│   └── seed-catalog.ts               # CLI script to ingest full free-exercise-db + wger + Arabic foods into MongoDB & export Android JSON asset
└── src/
    ├── server.ts                     # Bootstraps MongoDB connection, HTTP server & graceful shutdown
    ├── app.ts                        # Express 5 app factory (helmet, cors, json limit, routes, global error handler)
    ├── config/
    │   ├── env.ts                    # Zod-validated environment configuration (5 OpenRouter keys + Groq + secrets)
    │   ├── database.ts               # Mongoose connection + sanitizeFilter configuration
    │   └── store.ts                  # Unified KeyValueStore interface (Upstash Redis REST + In-Memory adapter)
    ├── errors/
    │   └── app-error.ts              # Typed AppError hierarchy (BadRequest, Unauthorized, Forbidden, NotFound, TooManyRequests)
    ├── middlewares/
    │   ├── auth.middleware.ts        # JWT access verifier (requireAuth, requireVerifiedUser, optionalAuth)
    │   ├── validate.middleware.ts    # Zod request body/query/params validator
    │   └── error.middleware.ts       # Centralized Express 5 error formatter
    ├── models/
    │   ├── user.model.ts             # User & AuthOtp Mongoose models (TTL index on expiresAt)
    │   ├── profile.model.ts          # UserProfile model (biometrics, injuries, allergies, waterReminder)
    │   ├── exercise.model.ts         # Exercise catalog model
    │   ├── playlist.model.ts         # Playlist, PlaylistItem & SharedPlaylistSnapshot models
    │   ├── workout.model.ts          # WorkoutSession & WorkoutSetLog models
    │   ├── nutrition.model.ts        # FoodItem, FoodLog, WaterLog & BodyMetricsLog models
    │   └── schedule.model.ts         # ScheduleRule & ScheduleOccurrence models
    ├── services/
    │   ├── email.service.ts          # Transactional email abstraction (console/test sink + Resend HTTP driver)
    │   ├── macro-calculator.ts       # Deterministic Mifflin-St Jeor BMR/TDEE/Macro/Water calculator
    │   └── catalog-seed.service.ts   # Idempotent seeder for exercises & Arabic foods into MongoDB
    └── modules/
        ├── auth/
        │   ├── auth.schemas.ts       # Zod schemas for register, verify-otp, login, google, forgot/reset, refresh
        │   ├── auth.service.ts       # Argon2id, OTP generation/verification, JWT rotation, account deletion cascade
        │   └── auth.routes.ts        # /api/v1/auth/* + public /account-deletion HTML & POST handler
        ├── profile/
        │   └── profile.routes.ts     # GET/PUT /api/v1/profile with automatic macro calculation
        ├── catalog/
        │   ├── food-external.service.ts # Open Food Facts v2 + USDA FoodData Central adapters with Store caching
        │   └── catalog.routes.ts     # GET /api/v1/exercises, /exercises/:id, /foods/search, /foods/barcode/:code
        ├── sync/
        │   ├── sync.schemas.ts       # Zod schemas for push batches & pull cursor
        │   ├── sync.service.ts       # LWW upsert across all user collections + delta pull
        │   └── sync.routes.ts        # POST /api/v1/sync/push, GET /api/v1/sync/pull
        ├── ai/
        │   ├── ai.schemas.ts         # Strict Zod input & output schemas for all 8 AI endpoints
        │   ├── ai-router.service.ts  # 5-Key OpenRouter + Groq multi-model rotation engine + Redis circuit breaker
        │   ├── quota-shield.service.ts # Per-user daily budget + safety-aware cache + deterministic fallbacks
        │   ├── overpass.service.ts   # OpenStreetMap Overpass API nearby restaurant fetcher
        │   ├── ai-coach.service.ts   # Orchestrates all 8 AI Coach flows + exercise ID grounding + safety filters
        │   └── ai.routes.ts          # /api/v1/ai/* endpoints + X-AI-Remaining-Daily header
        └── playlists/
            ├── playlists.service.ts  # Immutable share snapshot creation, preview & user clone import
            └── playlists.routes.ts   # /api/v1/playlists/:id/share, /shared/:code, /import + public /p/:code & /.well-known/assetlinks.json
```

---

### Task 1: Backend Scaffold, Env Validation, Store Abstraction & Health Check

**Files:**
- Create: `backend/package.json`
- Create: `backend/tsconfig.json`
- Create: `backend/vitest.config.ts`
- Create: `backend/.env.example`
- Create: `backend/src/config/env.ts`
- Create: `backend/src/config/database.ts`
- Create: `backend/src/config/store.ts`
- Create: `backend/src/errors/app-error.ts`
- Create: `backend/src/middlewares/validate.middleware.ts`
- Create: `backend/src/middlewares/error.middleware.ts`
- Create: `backend/src/app.ts`
- Create: `backend/src/server.ts`
- Test: `backend/src/__tests__/setup.ts`
- Test: `backend/src/__tests__/health.test.ts`

**Interfaces:**
- Consumes: None (foundation task).
- Produces:
  - `loadEnv(raw?: NodeJS.ProcessEnv): AppEnv` (`openRouterKeys: string[]`, `openRouterFreeModels: string[]`, `groqKeys: string[]`, `groqModels: string[]`, `jwtAccessSecret`, `jwtRefreshSecret`, `mongodbUri`, etc.)
  - `KeyValueStore` interface (`get`, `set`, `del`, `incrWithExpiry`, `clear`) + `MemoryKeyValueStore` + `createStore(env)`
  - `AppError` (`statusCode`, `code`, `message`, `details?`)
  - `validateBody(schema)`, `validateQuery(schema)` middlewares
  - `createApp(deps?: AppDependencies): Express`

- [ ] **Step 1: Initialize git repository and create `backend/package.json`, `tsconfig.json`, `vitest.config.ts`, `.env.example`, and install dependencies**
  - Install production deps: `express@5`, `mongoose`, `zod`, `argon2`, `jsonwebtoken`, `helmet`, `cors`, `dotenv`, `@upstash/redis`.
  - Install dev deps: `typescript`, `tsx`, `vitest`, `supertest`, `mongodb-memory-server`, `@types/node`, `@types/express`, `@types/jsonwebtoken`, `@types/cors`, `@types/supertest`.
- [ ] **Step 2: Write the failing test in `backend/src/__tests__/health.test.ts` and test harness `backend/src/__tests__/setup.ts`**

```typescript
import { describe, it, expect } from 'vitest';
import request from 'supertest';
import { createApp } from '../app.js';
import { loadEnv } from '../config/env.js';

describe('Health & Env Guardrails', () => {
  it('GET /api/v1/health returns readiness and healthy key counts without leaking secrets', async () => {
    const app = createApp();
    const res = await request(app).get('/api/v1/health');
    expect(res.status).toBe(200);
    expect(res.body.status).toBe('ok');
    expect(res.body.database).toBe('connected');
    expect(typeof res.body.aiPool.openRouterConfigured).toBe('number');
    expect(JSON.stringify(res.body)).not.toContain('sk-or-');
  });

  it('loadEnv rejects any OpenRouter model slug that is not :free or openrouter/free', () => {
    expect(() =>
      loadEnv({
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
        OPENROUTER_FREE_MODELS: 'openai/gpt-4o',
      })
    ).toThrow(/free/i);
  });
});
```

- [ ] **Step 3: Run test to verify it fails**
  - Run: `npm --prefix backend test -- src/__tests__/health.test.ts`
  - Expected: FAIL (missing `../app.js` and `../config/env.js`)
- [ ] **Step 4: Implement `env.ts`, `database.ts`, `store.ts`, `app-error.ts`, `validate.middleware.ts`, `error.middleware.ts`, `app.ts`, `server.ts`**
  - `loadEnv` parses up to 5 keys (`OPENROUTER_API_KEY_1..5` plus comma-separated `OPENROUTER_API_KEYS`), enforces every model in `OPENROUTER_FREE_MODELS` ends with `:free` or equals `openrouter/free`, and sets Mongoose `sanitizeFilter = true`.
- [ ] **Step 5: Run test to verify it passes**
  - Run: `npm --prefix backend test -- src/__tests__/health.test.ts`
  - Expected: PASS (2/2 tests pass)
- [ ] **Step 6: Commit**
  - Commit message: `feat(backend): scaffold Express 5, Mongoose, Zod env guards, and test harness`

---

### Task 2: Mongoose Models & Indexes (All 15 Collections)

**Files:**
- Create: `backend/src/models/user.model.ts`
- Create: `backend/src/models/profile.model.ts`
- Create: `backend/src/models/exercise.model.ts`
- Create: `backend/src/models/playlist.model.ts`
- Create: `backend/src/models/workout.model.ts`
- Create: `backend/src/models/nutrition.model.ts`
- Create: `backend/src/models/schedule.model.ts`
- Test: `backend/src/__tests__/models.test.ts`

**Interfaces:**
- Consumes: `mongoose` connection from Task 1.
- Produces: Exported Mongoose models & TypeScript interfaces for `UserModel`, `AuthOtpModel`, `UserProfileModel`, `ExerciseModel`, `PlaylistModel`, `PlaylistItemModel`, `SharedPlaylistSnapshotModel`, `WorkoutSessionModel`, `WorkoutSetLogModel`, `FoodItemModel`, `FoodLogModel`, `WaterLogModel`, `BodyMetricsLogModel`, `ScheduleRuleModel`, `ScheduleOccurrenceModel`.

- [ ] **Step 1: Write failing test `backend/src/__tests__/models.test.ts`**
  - Tests UUID `_id` persistence across `UserModel`, `PlaylistModel` (with `programGroupId` & `dayIndex`), `ScheduleRuleModel` + unique `(ruleId, occurrenceDate)` on `ScheduleOccurrenceModel`, TTL index existence on `AuthOtpModel.expiresAt`, and sparse unique `googleSub` on `UserModel`.
- [ ] **Step 2: Run test to verify it fails**
  - Run: `npm --prefix backend test -- src/__tests__/models.test.ts`
  - Expected: FAIL (model modules missing)
- [ ] **Step 3: Implement all 7 model files with exact indexes from Spec Section 7**
- [ ] **Step 4: Run test to verify it passes**
  - Run: `npm --prefix backend test -- src/__tests__/models.test.ts`
  - Expected: PASS
- [ ] **Step 5: Commit**
  - Commit message: `feat(backend): define Mongoose schemas and indexes for all 15 collections`

---

### Task 3: Auth, Email OTP, JWT Rotation, Google OAuth & Play Store Account Deletion

**Files:**
- Create: `backend/src/services/email.service.ts`
- Create: `backend/src/middlewares/auth.middleware.ts`
- Create: `backend/src/modules/auth/auth.schemas.ts`
- Create: `backend/src/modules/auth/auth.service.ts`
- Create: `backend/src/modules/auth/auth.routes.ts`
- Modify: `backend/src/app.ts` (mount `/api/v1/auth` and public `/account-deletion`)
- Test: `backend/src/__tests__/auth.test.ts`

**Interfaces:**
- Consumes: `UserModel`, `AuthOtpModel`, `UserProfileModel`, `SharedPlaylistSnapshotModel`, `KeyValueStore`, `AppEnv`.
- Produces:
  - `requireAuth`, `requireVerifiedUser`, `optionalAuth` Express middlewares (attaching `req.auth = { userId, email, isVerified }`)
  - `EmailService` interface (`sendOtp(email, code, purpose)`)
  - `GoogleTokenVerifier` injectable verifier (`verifyIdToken(idToken)`) for clean offline testing + production Google `tokeninfo`/JWKS verification
  - REST routes: `POST /api/v1/auth/{register,verify-otp,login,google,forgot-password,reset-password,refresh,logout}`, `DELETE /api/v1/auth/account`, and public `GET/POST /account-deletion`.

- [ ] **Step 1: Write failing tests in `backend/src/__tests__/auth.test.ts`**
  - Covers: register -> receives 6-digit OTP via `EmailService` -> verify OTP marks `emailVerifiedAt`; login issues access+refresh tokens; refresh rotates token AND **reusing an old refresh token returns 401 and revokes session (Review Focus #1)**; NoSQL operator `{ "$ne": null }` in login email returns 400 **(Review Focus #5)**; forgot/reset password flow; Google Sign-In creates verified account; device signup cap (`X-Device-Id`, max 3 accounts/24h -> 429 on 4th); `DELETE /api/v1/auth/account` cascades personal docs while setting `shared_playlist_snapshots.ownerUserId = null`; `GET /account-deletion` returns valid HTML form.
- [ ] **Step 2: Run test to verify it fails**
  - Run: `npm --prefix backend test -- src/__tests__/auth.test.ts`
  - Expected: FAIL
- [ ] **Step 3: Implement `email.service.ts`, `auth.middleware.ts`, `auth.schemas.ts`, `auth.service.ts`, `auth.routes.ts` and mount in `app.ts`**
- [ ] **Step 4: Run test to verify it passes**
  - Run: `npm --prefix backend test -- src/__tests__/auth.test.ts`
  - Expected: PASS
- [ ] **Step 5: Commit**
  - Commit message: `feat(backend): add Argon2/OTP auth, JWT rotation, device cap, and account deletion`

---

### Task 4: Exercise Catalog, Arabic Food Seed & Barcode/USDA/OFF Aggregator

**Files:**
- Create: `backend/data/exercises-starter.json`
- Create: `backend/data/arabic-foods.json`
- Create: `backend/src/services/catalog-seed.service.ts`
- Create: `backend/src/modules/catalog/food-external.service.ts`
- Create: `backend/src/modules/catalog/catalog.routes.ts`
- Create: `backend/scripts/seed-catalog.ts`
- Modify: `backend/src/app.ts` (mount `/api/v1/exercises` and `/api/v1/foods`)
- Test: `backend/src/__tests__/catalog.test.ts`

**Interfaces:**
- Consumes: `ExerciseModel`, `FoodItemModel`, `KeyValueStore`, `optionalAuth`.
- Produces:
  - `seedStarterCatalog(): Promise<{ exercises: number; foods: number }>`
  - `FoodExternalService` (injectable `fetchFn` for `Open Food Facts` v2 + `USDA FoodData Central`, cached in `KeyValueStore` and persisted to `FoodItemModel`)
  - Routes: `GET /api/v1/exercises`, `GET /api/v1/exercises/:id`, `GET /api/v1/foods/search`, `GET /api/v1/foods/barcode/:code`.

- [ ] **Step 1: Write failing tests in `backend/src/__tests__/catalog.test.ts`**
  - Covers: Arabic & English exercise search + muscle/equipment filters; single exercise lookup (with image URLs, optional wger/youtube video fields); Arabic food search (e.g., `"فول"`, `"صدور"`) works offline from seeded MongoDB; barcode lookup queries Open Food Facts once, caches in MongoDB/Store, and serves second request from cache without calling external fetch; private user `food_items` are returned ONLY to their owner and never leaked to guests or other users.
- [ ] **Step 2: Run test to verify it fails**
  - Run: `npm --prefix backend test -- src/__tests__/catalog.test.ts`
  - Expected: FAIL
- [ ] **Step 3: Create `exercises-starter.json` (rich curated starter covering all major muscle groups + Arabic names + equipment + injury contraindication tags), `arabic-foods.json` (~60 verified Egyptian/Arabic nutrition staples), `catalog-seed.service.ts`, `food-external.service.ts`, `catalog.routes.ts`, and `scripts/seed-catalog.ts` (which can download the full `yuhonas/free-exercise-db` + `wger` dataset when run online)**
- [ ] **Step 4: Run test to verify it passes**
  - Run: `npm --prefix backend test -- src/__tests__/catalog.test.ts`
  - Expected: PASS
- [ ] **Step 5: Commit**
  - Commit message: `feat(backend): add exercise catalog, Arabic food seed, and OFF/USDA barcode aggregator`

---

### Task 5: Macro Calculator, Profile Endpoints & Offline-First Delta Sync Engine

**Files:**
- Create: `backend/src/services/macro-calculator.ts`
- Create: `backend/src/modules/profile/profile.routes.ts`
- Create: `backend/src/modules/sync/sync.schemas.ts`
- Create: `backend/src/modules/sync/sync.service.ts`
- Create: `backend/src/modules/sync/sync.routes.ts`
- Modify: `backend/src/app.ts` (mount `/api/v1/profile` and `/api/v1/sync`)
- Test: `backend/src/__tests__/sync-profile.test.ts`

**Interfaces:**
- Consumes: All user-owned Mongoose models, `requireAuth`.
- Produces:
  - `calculateDailyTargets(input: BiometricsInput): MacroTargets` (exact Mifflin-St Jeor + goal deltas + safety floors `1200` F / `1500` M + water `35 * weightKg`)
  - `GET /api/v1/profile`, `PUT /api/v1/profile`
  - `POST /api/v1/sync/push`, `GET /api/v1/sync/pull?since=<utc_ms>`

- [ ] **Step 1: Write failing tests in `backend/src/__tests__/sync-profile.test.ts`**
  - Covers: Mifflin-St Jeor exact numbers for CUT/MAINTAIN/BULK + safety floor clamping; `PUT /api/v1/profile` computes & saves daily targets + injuries/allergies; `POST /api/v1/sync/push` upserts playlists, playlistItems, private foodItems, foodLogs, waterLogs, bodyMetrics, workoutSessions, workoutSetLogs, scheduleRules, scheduleOccurrences; **LWW rejects older `updatedAt` overwrites (Review Focus #4)**; soft deletes (`deletedAt != null`) propagate on `GET /api/v1/sync/pull?since=`; cross-user isolation (User B cannot overwrite User A's UUID `_id`!).
- [ ] **Step 2: Run test to verify it fails**
  - Run: `npm --prefix backend test -- src/__tests__/sync-profile.test.ts`
  - Expected: FAIL
- [ ] **Step 3: Implement `macro-calculator.ts`, `profile.routes.ts`, `sync.schemas.ts`, `sync.service.ts`, `sync.routes.ts` and mount in `app.ts`**
- [ ] **Step 4: Run test to verify it passes**
  - Run: `npm --prefix backend test -- src/__tests__/sync-profile.test.ts`
  - Expected: PASS
- [ ] **Step 5: Commit**
  - Commit message: `feat(backend): implement Mifflin-St Jeor macro calculator, profile API, and LWW delta sync`

---

### Task 6: AI 5-Key OpenRouter + Groq Rotation Engine & Smart Quota Shield

**Files:**
- Create: `backend/src/modules/ai/ai-router.service.ts`
- Create: `backend/src/modules/ai/quota-shield.service.ts`
- Test: `backend/src/__tests__/ai-router.test.ts`

**Interfaces:**
- Consumes: `AppEnv`, `KeyValueStore`.
- Produces:
  - `AiRouterService.completeJson<T>(request: AiCompletionRequest<T>): Promise<AiCompletionResult<T>>` (supports `routePolicy: 'OPENROUTER_FIRST' | 'GROQ_FIRST'`, 5 OpenRouter keys round-robin + `:free` model fallback, Groq per-model fallback, Redis circuit breaker cooldown on 429/402/401/5xx, 1-shot Zod repair retry on malformed JSON)
  - `AiRouterService.getPoolStatus(): Promise<{ openRouterConfigured: number; openRouterHealthy: number; groqConfigured: number; groqHealthy: number }>`
  - `QuotaShieldService.consumeBudget(userId, bucket: 'PLAN' | 'QUICK' | 'WEEKLY')` (returns `{ remaining, limit }`, throws `429` when exhausted)
  - `QuotaShieldService.buildPlanCacheKey(params)` (returns `null` when `injuries.length > 0 || allergies.length > 0 || variationSeed > 0` so unsafe cross-user cache is structurally impossible!)

- [ ] **Step 1: Write failing tests in `backend/src/__tests__/ai-router.test.ts`**
  - Covers:
    1. Rotating across all 5 OpenRouter keys sequentially when Key 1→4 return `429` or `402` -> succeeds on Key 5 and puts Keys 1→4 in Store cooldown so the next request jumps straight to Key 5!
    2. When all 5 OpenRouter keys fail (`429`/`503`), automatically fails over to **Groq** and succeeds!
    3. `GROQ_FIRST` routes quick tasks to Groq first and rotates across Groq models on `429` before failing over to OpenRouter.
    4. Invalid JSON from LLM triggers exactly 1 repair retry with Zod error feedback and succeeds if repaired.
    5. `QuotaShieldService` enforces 2/day PLAN and 15/day QUICK budgets per user, and returns `null` cross-user cache key whenever injuries/allergies are present or `variationSeed > 0` **(Review Focus #3)**.
- [ ] **Step 2: Run test to verify it fails**
  - Run: `npm --prefix backend test -- src/__tests__/ai-router.test.ts`
  - Expected: FAIL
- [ ] **Step 3: Implement `ai-router.service.ts` and `quota-shield.service.ts` (with injectable `fetchFn` for deterministic HTTP simulation)**
- [ ] **Step 4: Run test to verify it passes**
  - Run: `npm --prefix backend test -- src/__tests__/ai-router.test.ts`
  - Expected: PASS
- [ ] **Step 5: Commit**
  - Commit message: `feat(backend): build 5-key OpenRouter + Groq rotation engine and safety-aware quota shield`

---

### Task 7: AI Coach Endpoints (All 8 Flows), Overpass Restaurants & Immutable Playlist Sharing

**Files:**
- Create: `backend/src/modules/ai/ai.schemas.ts`
- Create: `backend/src/modules/ai/overpass.service.ts`
- Create: `backend/src/modules/ai/ai-coach.service.ts`
- Create: `backend/src/modules/ai/ai.routes.ts`
- Create: `backend/src/modules/playlists/playlists.service.ts`
- Create: `backend/src/modules/playlists/playlists.routes.ts`
- Modify: `backend/src/app.ts` (mount `/api/v1/ai`, `/api/v1/playlists`, `/p/:code`, `/.well-known/assetlinks.json`)
- Test: `backend/src/__tests__/ai-coach-and-sharing.test.ts`

**Interfaces:**
- Consumes: `AiRouterService`, `QuotaShieldService`, `ExerciseModel`, `UserProfileModel`, `PlaylistModel`, `PlaylistItemModel`, `SharedPlaylistSnapshotModel`, `BodyMetricsLogModel`, `requireAuth`, `requireVerifiedUser`.
- Produces:
  - AI endpoints (verified users only, emitting `X-AI-Remaining-Daily`):
    - `POST /api/v1/ai/generate-workout-playlist` (returns linked multi-day `WORKOUT` playlists grounded against real `ExerciseModel` slugs + injury safety filter + **offline deterministic fallback when all 5 OpenRouter keys + Groq fail — Review Focus #2**)
    - `POST /api/v1/ai/generate-meal-playlist` (1-day structured meal playlist + allergy post-filter)
    - `POST /api/v1/ai/parse-meal` (colloquial Arabic/English macro estimator with `isAiEstimated: true` & 300-char prompt-injection cap — **Review Focus #5**)
    - `POST /api/v1/ai/swap-exercise` & `POST /api/v1/ai/swap-meal`
    - `POST /api/v1/ai/discover-restaurants` (Overpass API + AI ranking + macro-friendly order suggestions + `addToPlaylistPayload`)
    - `POST /api/v1/ai/coach-ask` (structured cards, ≤120 words, non-medical disclaimer)
    - `POST /api/v1/ai/weekly-checkin` (rolling 7d weight comparison + **strict `[-250, +250]` kcal clamp**)
    - `GET /api/v1/ai/quota`
  - Playlist sharing endpoints:
    - `POST /api/v1/playlists/:id/share` -> `{ shareCode, shareUrl, deepLink }`
    - `GET /api/v1/playlists/shared/:code` -> sanitized public snapshot (no PII)
    - `POST /api/v1/playlists/shared/:code/import` -> clones into authenticated user's playlists & items
    - `GET /p/:code` -> HTML preview page with Open Graph tags & copyable code
    - `GET /.well-known/assetlinks.json` -> Android App Links JSON

- [ ] **Step 1: Write failing tests in `backend/src/__tests__/ai-coach-and-sharing.test.ts`**
  - Covers: unverified user gets `403` on AI routes; multi-day workout program generation validates/grounds exercise IDs against MongoDB and strips knee-contraindicated exercises for `injuries: ["KNEE"]` **(Review Focus #3)**; **all AI providers down returns valid deterministic fallback workout program instead of 500 (Review Focus #2)**; colloquial Arabic `parse-meal` rejects >300 chars with `400` **(Review Focus #5)** and caches normalized phrase; `discover-restaurants` integrates mocked Overpass spots + returns ready-to-save playlist payloads; `weekly-checkin` clamps an LLM's extreme `-900 kcal` recommendation strictly to `-250 kcal`; playlist sharing creates immutable `FT-XXXXXX` snapshot, serves HTML at `/p/:code` without leaking owner email/userId, stays intact when owner edits original playlist, and imports cleanly into User B's account.
- [ ] **Step 2: Run test to verify it fails**
  - Run: `npm --prefix backend test -- src/__tests__/ai-coach-and-sharing.test.ts`
  - Expected: FAIL
- [ ] **Step 3: Implement `ai.schemas.ts`, `overpass.service.ts`, `ai-coach.service.ts`, `ai.routes.ts`, `playlists.service.ts`, `playlists.routes.ts` and wire into `app.ts`**
- [ ] **Step 4: Run full test suite & TypeScript build to verify everything passes**
  - Run: `npm --prefix backend test` and `npm --prefix backend run build`
  - Expected: ALL test suites PASS (0 failures), `tsc` compiles with 0 errors.
- [ ] **Step 5: Run security audit (`npm --prefix backend audit`) and commit**
  - Commit message: `feat(backend): add all 8 AI Coach endpoints, Overpass restaurants, and immutable playlist sharing`
