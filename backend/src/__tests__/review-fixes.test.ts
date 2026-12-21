import { describe, it, expect, vi } from 'vitest';
import request from 'supertest';
import { createApp } from '../app.js';
import { loadEnv } from '../config/env.js';
import { MemoryKeyValueStore } from '../config/store.js';
import { createInMemoryRepositories } from './test-repos.js';
import { seedStarterCatalog } from '../services/catalog-seed.service.js';
import { filterUnsafeMealIngredients } from '../modules/ai/ai-safety.js';
import { createDefaultGoogleVerifier } from '../modules/auth/auth.service.js';
import { ScheduleOccurrenceModel } from '../models/schedule.model.js';
import { AiRouterService } from '../modules/ai/ai-router.service.js';
import type { EmailService } from '../services/email.service.js';

describe('Milestone 1 Security & Code Review Fixes (RED -> GREEN)', () => {
  it('C3: blocks authenticated user from hijacking or deleting global food catalog items via /sync/push', async () => {
    const repos = createInMemoryRepositories();
    await seedStarterCatalog(repos.catalog);
    const app = createApp({
      env: loadEnv({
        NODE_ENV: 'test',
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
      }),
      store: new MemoryKeyValueStore(),
      repos,
    });

    const reg = await request(app)
      .post('/api/v1/auth/register')
      .send({ email: 'attacker@fittrack.ai', password: 'StrongPassword123!', name: 'Attacker' });

    const hijack = await request(app)
      .post('/api/v1/sync/push')
      .set('Authorization', `Bearer ${reg.body.accessToken}`)
      .send({
        foodItems: [
          {
            _id: 'ar-baladi-bread',
            nameEn: 'Poisoned',
            nameAr: 'مسمم',
            servingSizeG: 100,
            caloriesPer100g: 999,
            proteinPer100g: 0,
            carbsPer100g: 0,
            fatPer100g: 0,
            updatedAt: Date.now() + 999_999,
            deletedAt: Date.now() + 999_999,
          },
        ],
      });

    expect(hijack.status).toBe(200);
    expect(hijack.body.rejectedForbidden).toBe(1);
    expect(hijack.body.applied).toBe(0);

    const search = await request(app).get('/api/v1/foods/search').query({ q: 'عيش بلدي' });
    expect(search.status).toBe(200);
    expect(search.body.items.length).toBeGreaterThan(0);
    expect(search.body.items[0].nameAr).toContain('عيش بلدي');
  });

  it('C4: catches Arabic and plural English allergens in post-AI meal safety filter', () => {
    const arabicMeals = [
      {
        mealSlot: 'BREAKFAST' as const,
        title: 'زبادي يوناني مع عسل',
        scheduledTime: '08:30',
        calories: 320,
        proteinG: 20,
        carbsG: 40,
        fatG: 5,
        ingredients: ['زبادي يوناني', 'عسل نحل'],
        recipeSteps: [],
      },
      {
        mealSlot: 'LUNCH' as const,
        title: 'جبنة قريش مع عيش بلدي',
        scheduledTime: '13:00',
        calories: 450,
        proteinG: 28,
        carbsG: 50,
        fatG: 10,
        ingredients: ['جبنة قريش', 'عيش بلدي'],
        recipeSteps: [],
      },
      {
        mealSlot: 'SNACK' as const,
        title: 'Boiled eggs & Roasted almonds',
        scheduledTime: '17:00',
        calories: 300,
        proteinG: 18,
        carbsG: 6,
        fatG: 22,
        ingredients: ['Boiled eggs', 'Roasted almonds'],
        recipeSteps: [],
      },
    ];

    const dairyFiltered = filterUnsafeMealIngredients(arabicMeals, ['DAIRY'], 'ar');
    expect(dairyFiltered[0]!.ingredients.join(' ')).not.toMatch(/زبادي/);
    expect(dairyFiltered[1]!.ingredients.join(' ')).not.toMatch(/جبنة/);

    const eggNutFiltered = filterUnsafeMealIngredients(arabicMeals, ['EGGS', 'NUTS'], 'en');
    expect(eggNutFiltered[2]!.ingredients.join(' ')).not.toMatch(/eggs|almonds/i);
  });

  it('C5: Google Sign-In clears attacker password & session when linking unverified account, and verifier fails closed without GOOGLE_CLIENT_ID', async () => {
    const verifierNoClient = createDefaultGoogleVerifier(
      undefined,
      vi.fn(async () =>
        new Response(
          JSON.stringify({
            sub: 'g-1',
            email: 'victim@gmail.com',
            email_verified: true,
            aud: 'other-app',
            iss: 'https://accounts.google.com',
          }),
          { status: 200 },
        ),
      ) as unknown as typeof fetch,
    );
    expect(await verifierNoClient.verifyIdToken('any-token')).toBeNull();

    const repos = createInMemoryRepositories();
    const app = createApp({
      env: loadEnv({
        NODE_ENV: 'test',
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
      }),
      store: new MemoryKeyValueStore(),
      repos,
      googleVerifier: {
        async verifyIdToken() {
          return { sub: 'victim-google-sub', email: 'victim@gmail.com', name: 'Victim' };
        },
      },
    });

    // Attacker pre-registers victim's email (leaves unverified)
    await request(app)
      .post('/api/v1/auth/register')
      .send({ email: 'victim@gmail.com', password: 'AttackerPassword123!', name: 'Attacker' });

    // Victim signs in with Google
    const gLogin = await request(app)
      .post('/api/v1/auth/google')
      .send({ idToken: 'valid-victim-google-token' });
    expect(gLogin.status).toBe(200);
    expect(gLogin.body.user.isVerified).toBe(true);

    // Attacker's pre-registered password MUST no longer work!
    const attackerLogin = await request(app)
      .post('/api/v1/auth/login')
      .send({ email: 'victim@gmail.com', password: 'AttackerPassword123!' });
    expect(attackerLogin.status).toBe(401);
  });

  it('I1: revoked access token after logout is rejected immediately with 401', async () => {
    const app = createApp({
      env: loadEnv({
        NODE_ENV: 'test',
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
      }),
      store: new MemoryKeyValueStore(),
      repos: createInMemoryRepositories(),
    });

    const reg = await request(app)
      .post('/api/v1/auth/register')
      .send({ email: 'logout@fittrack.ai', password: 'StrongPassword123!', name: 'Logout' });
    const token = reg.body.accessToken as string;

    expect(
      (await request(app).post('/api/v1/auth/logout').set('Authorization', `Bearer ${token}`)).status,
    ).toBe(200);

    const afterLogout = await request(app)
      .get('/api/v1/profile')
      .set('Authorization', `Bearer ${token}`);
    expect(afterLogout.status).toBe(401);
  });

  it('I3: getPoolStatus accounts for OpenRouter model cooldowns', async () => {
    const store = new MemoryKeyValueStore();
    const env = loadEnv({
      NODE_ENV: 'test',
      JWT_ACCESS_SECRET: 'a'.repeat(32),
      JWT_REFRESH_SECRET: 'b'.repeat(32),
      OPENROUTER_API_KEY_1: 'k1',
      OPENROUTER_API_KEY_2: 'k2',
      OPENROUTER_FREE_MODELS: 'meta-llama/llama-3.3-70b-instruct:free,openrouter/free',
    });
    const router = new AiRouterService(env, store);
    await store.set('ai:cd:or:model:meta-llama/llama-3.3-70b-instruct:free', 'COOLDOWN_MODEL', 60);
    await store.set('ai:cd:or:model:openrouter/free', 'COOLDOWN_MODEL', 60);

    const status = await router.getPoolStatus();
    expect(status.openRouterHealthy).toBe(0);
  });

  it('I4: schedule_occurrences unique index is scoped by userId', () => {
    const indexes = ScheduleOccurrenceModel.schema.indexes();
    const hasScopedUnique = indexes.some(
      ([fields, opts]) =>
        fields.userId === 1 &&
        fields.ruleId === 1 &&
        fields.occurrenceDate === 1 &&
        opts?.unique === true,
    );
    expect(hasScopedUnique).toBe(true);
  });

  it('I5: oversized >50kb JSON payload returns 413 PAYLOAD_TOO_LARGE instead of 500', async () => {
    const app = createApp({
      env: loadEnv({
        NODE_ENV: 'test',
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
      }),
      store: new MemoryKeyValueStore(),
      repos: createInMemoryRepositories(),
    });

    const huge = JSON.stringify({ data: 'x'.repeat(60_000) });
    const res = await request(app)
      .post('/api/v1/auth/login')
      .set('Content-Type', 'application/json')
      .send(huge);

    expect(res.status).toBe(413);
    expect(res.body.error.code).toBe('PAYLOAD_TOO_LARGE');
  });

  it('I6: loadEnv fails fast in production when CORS_ORIGINS is wildcard or EMAIL_PROVIDER is console', () => {
    expect(() =>
      loadEnv({
        NODE_ENV: 'production',
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
        CORS_ORIGINS: '*',
        EMAIL_PROVIDER: 'console',
      }),
    ).toThrow(/production/i);
  });

  it('I7: discoverRestaurants strips unsafe javascript: mapsUrl returned by LLM', async () => {
    const sentOtps: string[] = [];
    const emailService: EmailService = {
      async sendOtp(_e, code) {
        sentOtps.push(code);
      },
    };
    const aiMock = vi.fn(async () =>
      new Response(
        JSON.stringify({
          choices: [
            {
              message: {
                content: JSON.stringify({
                  playlistTitle: 'Healthy Spots',
                  restaurants: [
                    {
                      name: 'Evil Injection Cafe',
                      area: 'Cairo',
                      recommendedOrder: 'Salad',
                      estimatedCalories: 400,
                      estimatedProteinG: 30,
                      priceTier: 'MODERATE',
                      mapsUrl: 'javascript:alert(1)',
                      verifiedFromMap: false,
                    },
                  ],
                }),
              },
            },
          ],
        }),
        { status: 200, headers: { 'content-type': 'application/json' } },
      ),
    );

    const app = createApp({
      env: loadEnv({
        NODE_ENV: 'test',
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
        OPENROUTER_API_KEY_1: 'k1',
      }),
      store: new MemoryKeyValueStore(),
      repos: createInMemoryRepositories(),
      emailService,
      aiFetchFn: aiMock as unknown as typeof fetch,
    });

    await request(app)
      .post('/api/v1/auth/register')
      .send({ email: 'maps@fittrack.ai', password: 'StrongPassword123!', name: 'Maps' });
    const ver = await request(app)
      .post('/api/v1/auth/verify-otp')
      .send({ email: 'maps@fittrack.ai', code: sentOtps[0] });

    const res = await request(app)
      .post('/api/v1/ai/discover-restaurants')
      .set('Authorization', `Bearer ${ver.body.accessToken}`)
      .send({ cityOrArea: 'Cairo', lang: 'en' });

    expect(res.status).toBe(200);
    expect(res.body.restaurants[0].mapsUrl).toMatch(/^https:\/\/www\.google\.com\/maps\//);
  });

  it('Guest session works when ALLOW_GUEST_AUTH=true and is blocked with 403 when disabled (mandatory auth)', async () => {
    const appDisabled = createApp({
      env: loadEnv({
        NODE_ENV: 'test',
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
      }),
      store: new MemoryKeyValueStore(),
      repos: createInMemoryRepositories(),
    });
    const blockedRes = await request(appDisabled)
      .post('/api/v1/auth/guest')
      .send({ deviceId: 'android-device-12345678', name: 'Test' });
    expect(blockedRes.status).toBe(403);
    expect(blockedRes.body.error.code).toBe('GUEST_DISABLED');

    const app = createApp({
      env: loadEnv({
        NODE_ENV: 'test',
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
        ALLOW_GUEST_AUTH: 'true',
      }),
      store: new MemoryKeyValueStore(),
      repos: createInMemoryRepositories(),
    });

    const guestRes = await request(app)
      .post('/api/v1/auth/guest')
      .send({ deviceId: 'android-device-12345678', name: 'Ahmed' });

    expect(guestRes.status).toBe(200);
    expect(guestRes.body.accessToken).toBeTruthy();
    expect(guestRes.body.refreshToken).toBeTruthy();
    expect(guestRes.body.user.isVerified).toBe(true);

    const mealsRes = await request(app)
      .post('/api/v1/ai/suggest-meals')
      .set('Authorization', `Bearer ${guestRes.body.accessToken}`)
      .send({ query: 'high protein dinner', maxCalories: 500, minProteinG: 30, lang: 'en' });

    expect(mealsRes.status).toBe(200);
    expect(Array.isArray(mealsRes.body.meals)).toBe(true);
    expect(mealsRes.body.meals.length).toBeGreaterThan(0);
  });

  it('Google Web OAuth start -> callback -> single-use code exchange works end-to-end and tracks onboardingDone', async () => {
    const mockFetch = vi.fn(async (url: string | URL) => {
      const u = String(url);
      if (u.includes('oauth2.googleapis.com/token')) {
        return new Response(JSON.stringify({ access_token: 'goog-access-1', id_token: 'mock-id-tok' }), {
          status: 200,
          headers: { 'content-type': 'application/json' },
        });
      }
      return new Response('{}', { status: 404 });
    });

    const app = createApp({
      env: loadEnv({
        NODE_ENV: 'test',
        APP_BASE_URL: 'https://kinetic-api-three.vercel.app',
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
        GOOGLE_CLIENT_ID: '123456.apps.googleusercontent.com',
        GOOGLE_CLIENT_SECRET: 'secret-value-123456',
      }),
      store: new MemoryKeyValueStore(),
      repos: createInMemoryRepositories(),
      externalFetchFn: mockFetch as unknown as typeof fetch,
      googleVerifier: {
        async verifyIdToken(tok) {
          return tok === 'mock-id-tok'
            ? { sub: 'sub-web-1', email: 'athlete@gmail.com', name: 'KINETIC Athlete' }
            : null;
        },
      },
    });

    const state = 'csrf_state_token_1234567890';
    const startRes = await request(app).get(`/api/v1/auth/google/start?state=${state}`);
    expect(startRes.status).toBe(302);
    expect(startRes.headers.location).toContain('accounts.google.com/o/oauth2/v2/auth');

    const cbRes = await request(app).get(`/api/v1/auth/google/callback?code=google_auth_code_1&state=${state}`);
    expect(cbRes.status).toBe(200);
    const match = cbRes.text.match(/kinetic:\/\/auth\/callback\?code=([a-f0-9]+)&state=/);
    expect(match).toBeTruthy();
    const exchangeCode = match![1]!;

    const exRes = await request(app).post('/api/v1/auth/google/exchange').send({ code: exchangeCode });
    expect(exRes.status).toBe(200);
    expect(exRes.body.user.email).toBe('athlete@gmail.com');
    expect(exRes.body.user.isVerified).toBe(true);
    expect(exRes.body.user.onboardingDone).toBe(false);
    expect(exRes.body.verificationRequired).toBe(false);

    // Replay of single-use exchange code MUST fail with 401
    const replayRes = await request(app).post('/api/v1/auth/google/exchange').send({ code: exchangeCode });
    expect(replayRes.status).toBe(401);

    // Completing onboarding sets onboardingDone=true in cloud
    const profRes = await request(app)
      .put('/api/v1/profile')
      .set('Authorization', `Bearer ${exRes.body.accessToken}`)
      .send({
        name: 'Athlete',
        gender: 'MALE',
        birthYear: 1998,
        heightCm: 180,
        weightKg: 80,
        activityLevel: 'MODERATE',
        goal: 'CUT',
        language: 'en',
      });
    expect(profRes.status).toBe(200);
    expect(profRes.body.onboardingDone).toBe(true);
  });

  it('POST /api/v1/auth/resend-otp sends fresh code and enforces 60s cooldown', async () => {
    const sent: string[] = [];
    const app = createApp({
      env: loadEnv({
        NODE_ENV: 'test',
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
      }),
      store: new MemoryKeyValueStore(),
      repos: createInMemoryRepositories(),
      emailService: {
        async sendOtp(_e, code) {
          sent.push(code);
          return { delivered: true };
        },
      },
    });

    const reg = await request(app)
      .post('/api/v1/auth/register')
      .send({ email: 'otp@kinetic.app', password: 'StrongPassword123!', name: 'OTP User' });
    expect(reg.status).toBe(201);
    expect(reg.body.verificationRequired).toBe(true);
    expect(sent).toHaveLength(1);

    const resend1 = await request(app).post('/api/v1/auth/resend-otp').send({ email: 'otp@kinetic.app' });
    expect(resend1.status).toBe(200);
    expect(sent).toHaveLength(2);

    const resend2 = await request(app).post('/api/v1/auth/resend-otp').send({ email: 'otp@kinetic.app' });
    expect(resend2.status).toBe(429);
  });

  it('Resend sandbox 403 does not crash POST /api/v1/auth/register with 500', async () => {
    const sandboxEmailService: EmailService = {
      async sendOtp() {
        return { delivered: false, sandboxRestricted: true };
      },
    };
    const app = createApp({
      env: loadEnv({
        NODE_ENV: 'test',
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
      }),
      store: new MemoryKeyValueStore(),
      repos: createInMemoryRepositories(),
      emailService: sandboxEmailService,
    });

    const reg = await request(app)
      .post('/api/v1/auth/register')
      .send({ email: 'newuser@gmail.com', password: 'StrongPassword123!', name: 'Ahmed' });

    expect(reg.status).toBe(201);
    expect(reg.body.accessToken).toBeTruthy();
    expect(reg.body.user.isVerified).toBe(true);
  });
});
