import { describe, it, expect, vi } from 'vitest';
import request from 'supertest';
import { createApp } from '../app.js';
import { loadEnv } from '../config/env.js';
import { MemoryKeyValueStore } from '../config/store.js';
import { createInMemoryRepositories } from './test-repos.js';
import { seedStarterCatalog } from '../services/catalog-seed.service.js';
import type { EmailService } from '../services/email.service.js';

function chatOk(payload: unknown): Response {
  return new Response(
    JSON.stringify({ choices: [{ message: { content: JSON.stringify(payload) } }] }),
    { status: 200, headers: { 'content-type': 'application/json' } },
  );
}

describe('AI Coach (All 8 Flows) & Immutable Playlist Sharing', () => {
  async function setupAiApp(aiFetchFn: typeof fetch, externalFetchFn?: typeof fetch) {
    const sentOtps: Array<{ email: string; code: string }> = [];
    const emailService: EmailService = {
      async sendOtp(email, code) {
        sentOtps.push({ email, code });
      },
    };
    const repos = createInMemoryRepositories();
    const store = new MemoryKeyValueStore();
    await seedStarterCatalog(repos.catalog);

    const env = loadEnv({
      NODE_ENV: 'test',
      JWT_ACCESS_SECRET: 'a'.repeat(32),
      JWT_REFRESH_SECRET: 'b'.repeat(32),
      OPENROUTER_API_KEY_1: 'or-1',
      OPENROUTER_API_KEY_2: 'or-2',
      OPENROUTER_API_KEY_3: 'or-3',
      OPENROUTER_API_KEY_4: 'or-4',
      OPENROUTER_API_KEY_5: 'or-5',
      GROQ_API_KEY_1: 'groq-1',
      ANDROID_APP_PACKAGE: 'com.fittrack.ai',
      ANDROID_SHA256_CERT: 'AA:BB:CC:DD',
    });

    const app = createApp({ env, store, repos, emailService, aiFetchFn, externalFetchFn });

    async function createVerifiedUser(email: string) {
      const reg = await request(app)
        .post('/api/v1/auth/register')
        .send({ email, password: 'StrongPassword123!', name: email.split('@')[0] });
      const otp = sentOtps.find((o) => o.email === email)!;
      const ver = await request(app)
        .post('/api/v1/auth/verify-otp')
        .send({ email, code: otp.code });
      return { token: ver.body.accessToken as string, userId: ver.body.user.id as string };
    }

    return { app, repos, createVerifiedUser, sentOtps };
  }

  it('blocks unverified accounts from AI endpoints with 403', async () => {
    const { app } = await setupAiApp(vi.fn() as unknown as typeof fetch);
    const reg = await request(app)
      .post('/api/v1/auth/register')
      .send({ email: 'unverified@fittrack.ai', password: 'StrongPassword123!', name: 'Unverified' });

    const res = await request(app)
      .post('/api/v1/ai/parse-meal')
      .set('Authorization', `Bearer ${reg.body.accessToken}`)
      .send({ description: '3 boiled eggs', lang: 'en' });
    expect(res.status).toBe(403);
  });

  it('generates multi-day workout program grounded to real exercises, filters KNEE injuries, and emits X-AI-Remaining-Daily (Review Focus #3)', async () => {
    const aiMock = vi.fn(async () =>
      chatOk({
        programTitle: '4-Day Gym Split',
        summary: 'Balanced hypertrophy split.',
        days: [
          {
            dayTitle: 'Day 1: Push',
            items: [
              { exerciseId: 'Incline_Dumbbell_Press', sets: 4, repsRange: '8-12', restSeconds: 90 },
              { exerciseId: 'Fake_Hallucinated_Move', sets: 3, repsRange: '12', restSeconds: 60 },
            ],
          },
          {
            dayTitle: 'Day 2: Legs',
            items: [
              { exerciseId: 'Barbell_Full_Squat', sets: 4, repsRange: '8-10', restSeconds: 120 },
              { exerciseId: 'Lying_Leg_Curls', sets: 3, repsRange: '10-12', restSeconds: 75 },
            ],
          },
        ],
      }),
    );

    const { app, createVerifiedUser } = await setupAiApp(aiMock as unknown as typeof fetch);
    const user = await createVerifiedUser('workout@fittrack.ai');

    const res = await request(app)
      .post('/api/v1/ai/generate-workout-playlist')
      .set('Authorization', `Bearer ${user.token}`)
      .send({
        daysPerWeek: 2,
        goal: 'CUT',
        injuries: ['KNEE'],
        equipment: ['dumbbell', 'machine', 'body only', 'cable'],
        lang: 'ar',
      });

    expect(res.status).toBe(200);
    expect(res.headers['x-ai-remaining-daily']).toBe('19');
    expect(res.body.playlists).toHaveLength(2);
    const allIds: string[] = res.body.playlists.flatMap(
      (p: { items: Array<{ exerciseId: string }> }) => p.items.map((i) => i.exerciseId),
    );
    expect(allIds).not.toContain('Barbell_Full_Squat');
    expect(allIds).not.toContain('Fake_Hallucinated_Move');
  });

  it('falls back cleanly to deterministic safe workout program when all 5 OpenRouter keys + Groq fail (Review Focus #2)', async () => {
    const allDown = vi.fn(async () => new Response('rate limited', { status: 429 }));
    const { app, createVerifiedUser } = await setupAiApp(allDown as unknown as typeof fetch);
    const user = await createVerifiedUser('fallback@fittrack.ai');

    const res = await request(app)
      .post('/api/v1/ai/generate-workout-playlist')
      .set('Authorization', `Bearer ${user.token}`)
      .send({ daysPerWeek: 3, goal: 'BULK', injuries: ['KNEE'], lang: 'ar' });

    expect(res.status).toBe(200);
    expect(res.body.provider).toBe('fallback_template');
    expect(res.body.playlists).toHaveLength(3);
  });

  it('handles meal plan allergy filtering, colloquial parse-meal caching & length guard, swap, restaurants, coach-ask, and clamped weekly check-in (Review Focus #5)', async () => {
    const aiMock = vi.fn(async (_url: string | URL, init?: RequestInit) => {
      const bodyStr = String(init?.body ?? '');
      if (bodyStr.includes('MEAL_PLAN_TASK')) {
        return chatOk({
          planTitle: 'تضخيم يومي',
          meals: [
            {
              mealSlot: 'BREAKFAST',
              title: 'Greek Yogurt & Oats',
              scheduledTime: '08:30',
              calories: 450,
              proteinG: 32,
              carbsG: 50,
              fatG: 12,
              ingredients: ['Greek yogurt', 'Oats'],
              recipeSteps: ['Mix'],
            },
          ],
        });
      }
      if (bodyStr.includes('PARSE_MEAL_TASK')) {
        return chatOk({
          items: [
            { name: 'صدور فراخ مشوية', estimatedGrams: 200, calories: 330, proteinG: 62, carbsG: 0, fatG: 7.2 },
          ],
          notes: 'تقدير تقريبي',
        });
      }
      if (bodyStr.includes('SWAP_EXERCISE_TASK')) {
        return chatOk({ exerciseId: 'Cable_Crossover', reason: 'Great chest alternative with free cable.' });
      }
      if (bodyStr.includes('SWAP_MEAL_TASK')) {
        return chatOk({
          meal: {
            mealSlot: 'LUNCH',
            title: 'تونة مع بطاطس مسلوقة',
            scheduledTime: '14:00',
            calories: 520,
            proteinG: 44,
            carbsG: 55,
            fatG: 8,
            ingredients: ['تونة مصفاة', 'بطاطس مسلوقة'],
            recipeSteps: ['اخلط المكونات'],
          },
          reason: 'بديل سريع بنفس البروتين.',
        });
      }
      if (bodyStr.includes('RESTAURANT_TASK')) {
        return chatOk({
          playlistTitle: 'مطاعم صحية في المعادي',
          restaurants: [
            {
              name: 'Lychee Healthy Bar',
              area: 'Maadi',
              recommendedOrder: 'Grilled Chicken Quinoa Bowl',
              estimatedCalories: 540,
              estimatedProteinG: 48,
              priceTier: 'MODERATE',
              verifiedFromMap: true,
            },
          ],
        });
      }
      if (bodyStr.includes('COACH_ASK_TASK')) {
        return chatOk({
          summary: 'ركز على 1.8 جم بروتين لكل كيلو من وزنك مع شرب 3 لتر مياه.',
          cards: [{ type: 'TIP', title: 'توزيع البروتين', subtitle: '4 وجبات يومياً', payload: {} }],
        });
      }
      if (bodyStr.includes('WEEKLY_CHECKIN_TASK')) {
        return chatOk({
          coachingSummary: 'ثبات بسيط في الوزن — هنقلل السعرات تدريجياً.',
          recommendedCalorieDelta: -900, // Extreme suggestion that MUST be clamped to -250!
          actionItems: ['زود 2000 خطوة يومياً'],
        });
      }
      return chatOk({});
    });

    const overpassMock = vi.fn(async () =>
      new Response(
        JSON.stringify({
          elements: [
            {
              id: 77,
              lat: 29.96,
              lon: 31.25,
              tags: { name: 'Lychee Healthy Bar', amenity: 'cafe', cuisine: 'healthy' },
            },
          ],
        }),
        { status: 200, headers: { 'content-type': 'application/json' } },
      ),
    );

    const { app, repos, createVerifiedUser } = await setupAiApp(
      aiMock as unknown as typeof fetch,
      overpassMock as unknown as typeof fetch,
    );
    const user = await createVerifiedUser('coach@fittrack.ai');

    // Oversized parse-meal -> 400
    const badParse = await request(app)
      .post('/api/v1/ai/parse-meal')
      .set('Authorization', `Bearer ${user.token}`)
      .send({ description: 'a'.repeat(305), lang: 'ar' });
    expect(badParse.status).toBe(400);

    // Meal plan filters DAIRY allergy
    const mealPlan = await request(app)
      .post('/api/v1/ai/generate-meal-playlist')
      .set('Authorization', `Bearer ${user.token}`)
      .send({ allergies: ['DAIRY'], dietType: 'HIGH_PROTEIN', lang: 'ar' });
    expect(mealPlan.status).toBe(200);
    expect(JSON.stringify(mealPlan.body.playlist.items)).not.toMatch(/yogurt/i);

    // Colloquial parse-meal + cache hit on 2nd call
    const p1 = await request(app)
      .post('/api/v1/ai/parse-meal')
      .set('Authorization', `Bearer ${user.token}`)
      .send({ description: 'أكلت 200 جرام صدور فراخ مشوية', lang: 'ar' });
    expect(p1.status).toBe(200);
    expect(p1.body.isAiEstimated).toBe(true);
    const callsAfterP1 = aiMock.mock.calls.length;

    const p2 = await request(app)
      .post('/api/v1/ai/parse-meal')
      .set('Authorization', `Bearer ${user.token}`)
      .send({ description: '  أكلت 200 جرام صدور فراخ مشوية  ', lang: 'ar' });
    expect(p2.status).toBe(200);
    expect(p2.body.cached).toBe(true);
    expect(aiMock.mock.calls.length).toBe(callsAfterP1);

    // Swap exercise & meal
    const swapEx = await request(app)
      .post('/api/v1/ai/swap-exercise')
      .set('Authorization', `Bearer ${user.token}`)
      .send({ exerciseId: 'Barbell_Bench_Press_-_Medium_Grip', lang: 'ar' });
    expect(swapEx.status).toBe(200);
    expect(swapEx.body.exercise._id).toBe('Cable_Crossover');

    const swapMeal = await request(app)
      .post('/api/v1/ai/swap-meal')
      .set('Authorization', `Bearer ${user.token}`)
      .send({ mealTitle: 'فراخ ورز', targetCalories: 520, targetProteinG: 45, lang: 'ar' });
    expect(swapMeal.status).toBe(200);
    expect(swapMeal.body.meal.title).toContain('تونة');

    // Discover restaurants -> includes Overpass mapsUrl + ready playlist item
    const restRes = await request(app)
      .post('/api/v1/ai/discover-restaurants')
      .set('Authorization', `Bearer ${user.token}`)
      .send({ cityOrArea: 'المعادي، القاهرة', lat: 29.96, lon: 31.25, lang: 'ar' });
    expect(restRes.status).toBe(200);
    expect(restRes.body.restaurants[0].name).toBe('Lychee Healthy Bar');
    expect(restRes.body.restaurants[0].mapsUrl).toContain('29.96,31.25');

    // Coach Ask
    const ask = await request(app)
      .post('/api/v1/ai/coach-ask')
      .set('Authorization', `Bearer ${user.token}`)
      .send({ question: 'آخد قد إيه بروتين يومياً؟', lang: 'ar' });
    expect(ask.status).toBe(200);
    expect(ask.body.disclaimer).toBeTruthy();

    // Weekly check-in clamps extreme -900 delta to -250!
    await repos.sync.pushBatch(user.userId, {
      playlists: [],
      playlistItems: [],
      foodItems: [],
      foodLogs: [
        { _id: 'fl1', userId: user.userId, logDate: '2026-12-16', mealSlot: 'LUNCH', foodName: 'A', foodItemId: null, grams: 100, calories: 2000, proteinG: 150, carbsG: 200, fatG: 60, isAiEstimated: false, createdAt: 1, updatedAt: 1, deletedAt: null },
        { _id: 'fl2', userId: user.userId, logDate: '2026-12-17', mealSlot: 'LUNCH', foodName: 'A', foodItemId: null, grams: 100, calories: 2000, proteinG: 150, carbsG: 200, fatG: 60, isAiEstimated: false, createdAt: 2, updatedAt: 2, deletedAt: null },
        { _id: 'fl3', userId: user.userId, logDate: '2026-12-18', mealSlot: 'LUNCH', foodName: 'A', foodItemId: null, grams: 100, calories: 2000, proteinG: 150, carbsG: 200, fatG: 60, isAiEstimated: false, createdAt: 3, updatedAt: 3, deletedAt: null },
        { _id: 'fl4', userId: user.userId, logDate: '2026-12-19', mealSlot: 'LUNCH', foodName: 'A', foodItemId: null, grams: 100, calories: 2000, proteinG: 150, carbsG: 200, fatG: 60, isAiEstimated: false, createdAt: 4, updatedAt: 4, deletedAt: null },
      ],
      waterLogs: [],
      bodyMetricsLogs: [
        { _id: 'bm1', userId: user.userId, logDate: '2026-12-10', weightKg: 82.0, waistCm: null, chestCm: null, armCm: null, createdAt: 1, updatedAt: 1, deletedAt: null },
        { _id: 'bm2', userId: user.userId, logDate: '2026-12-15', weightKg: 82.0, waistCm: null, chestCm: null, armCm: null, createdAt: 2, updatedAt: 2, deletedAt: null },
        { _id: 'bm3', userId: user.userId, logDate: '2026-12-19', weightKg: 82.0, waistCm: null, chestCm: null, armCm: null, createdAt: 3, updatedAt: 3, deletedAt: null },
      ],
      workoutSessions: [],
      workoutSetLogs: [],
      scheduleRules: [],
      scheduleOccurrences: [],
    });

    const checkin = await request(app)
      .post('/api/v1/ai/weekly-checkin')
      .set('Authorization', `Bearer ${user.token}`)
      .send({ lang: 'ar' });
    expect(checkin.status).toBe(200);
    expect(checkin.body.recommendedCalorieDelta).toBe(-250);

    const quota = await request(app)
      .get('/api/v1/ai/quota')
      .set('Authorization', `Bearer ${user.token}`);
    expect(quota.status).toBe(200);
    expect(quota.body.weekly.remaining).toBe(4);
  });

  it('creates immutable FT-XXXXXX playlist share snapshots without PII, renders HTML preview, serves assetlinks, and imports cleanly into another user account', async () => {
    const { app, repos, createVerifiedUser } = await setupAiApp(vi.fn() as unknown as typeof fetch);
    const owner = await createVerifiedUser('owner@fittrack.ai');
    const friend = await createVerifiedUser('friend@fittrack.ai');

    const playlistId = 'pl-share-1';
    const now = Date.now();
    await repos.playlists.savePlaylistWithItems(
      {
        _id: playlistId,
        userId: owner.userId,
        type: 'WORKOUT',
        programGroupId: null,
        dayIndex: null,
        title: 'Chest Pump v1',
        description: 'My favorite push playlist',
        source: 'MANUAL',
        metadata: {},
        createdAt: now,
        updatedAt: now,
        deletedAt: null,
      },
      [
        {
          _id: 'pli-share-1',
          userId: owner.userId,
          playlistId,
          position: 0,
          itemType: 'EXERCISE',
          exerciseId: 'Pushups',
          title: 'Pushups',
          payload: { sets: 4, repsRange: '15' },
          createdAt: now,
          updatedAt: now,
          deletedAt: null,
        },
      ],
    );

    const shareRes = await request(app)
      .post(`/api/v1/playlists/${playlistId}/share`)
      .set('Authorization', `Bearer ${owner.token}`);
    expect(shareRes.status).toBe(201);
    const shareCode = shareRes.body.shareCode as string;
    expect(shareCode).toMatch(/^FT-[A-Z0-9]{6}$/);

    // Owner mutates their private playlist -> snapshot MUST stay immutable ("Chest Pump v1")
    await repos.playlists.savePlaylistWithItems(
      {
        _id: playlistId,
        userId: owner.userId,
        type: 'WORKOUT',
        programGroupId: null,
        dayIndex: null,
        title: 'Renamed Private Title',
        description: '',
        source: 'MANUAL',
        metadata: {},
        createdAt: now,
        updatedAt: now + 5000,
        deletedAt: null,
      },
      [],
    );

    const pubJson = await request(app).get(`/api/v1/playlists/shared/${shareCode}`);
    expect(pubJson.status).toBe(200);
    expect(pubJson.body.title).toBe('Chest Pump v1');
    expect(JSON.stringify(pubJson.body)).not.toContain(owner.userId);
    expect(JSON.stringify(pubJson.body)).not.toContain('owner@fittrack.ai');

    const htmlPreview = await request(app).get(`/p/${shareCode}`);
    expect(htmlPreview.status).toBe(200);
    expect(htmlPreview.text).toContain('Chest Pump v1');
    expect(htmlPreview.text).toContain(shareCode);

    const assetLinks = await request(app).get('/.well-known/assetlinks.json');
    expect(assetLinks.status).toBe(200);
    expect(assetLinks.body[0].target.package_name).toBe('com.fittrack.ai');

    const imported = await request(app)
      .post(`/api/v1/playlists/shared/${shareCode}/import`)
      .set('Authorization', `Bearer ${friend.token}`);
    expect(imported.status).toBe(201);
    expect(imported.body.playlist.source).toBe('IMPORTED');
    expect(imported.body.items).toHaveLength(1);
  });

  it('coach-ask imports live userContext + profile data and grounds chat workoutPlaylist & allergy-safe mealPlan', async () => {
    let capturedPrompt = '';
    const aiMock = vi.fn(async (_url: string | URL, init?: RequestInit) => {
      const body = JSON.parse(String(init?.body ?? '{}')) as {
        messages: Array<{ role: string; content: string }>;
      };
      capturedPrompt = body.messages.map((m) => m.content).join('\n');
      return chatOk({
        summary: 'بناءً على وزنك 88 كجم والمتبقي ليك 950 سعرة، جهزتلك تمرينة آمنة للركبة ووجبة بدون ألبان.',
        workoutPlaylist: {
          title: 'Upper Body Cut',
          description: 'Safe for knee',
          exercises: [
            { exerciseId: 'Barbell_Full_Squat', name: 'Squat', sets: 3, repsRange: '8-10', restSeconds: 90 },
            { exerciseId: 'Dumbbell_Bench_Press', name: 'DB Bench', sets: 4, repsRange: '8-12', restSeconds: 90 },
          ],
        },
        mealPlan: {
          title: 'Remaining Macros Meal',
          meals: [
            {
              mealSlot: 'DINNER',
              title: 'جبنة قريش بالزبادي',
              scheduledTime: '20:00',
              calories: 450,
              proteinG: 40,
              carbsG: 30,
              fatG: 10,
              ingredients: ['جبنة قريش', 'زبادي'],
              recipeSteps: [],
            },
          ],
        },
        suggestedFollowUps: ['قلل وقت التمرينة', 'زود البروتين'],
        cards: [],
      });
    });

    const { app, createVerifiedUser } = await setupAiApp(aiMock as unknown as typeof fetch);
    const user = await createVerifiedUser('chatctx@kinetic.app');

    const res = await request(app)
      .post('/api/v1/ai/coach-ask')
      .set('Authorization', `Bearer ${user.token}`)
      .send({
        question: 'اعملي تمرينة ووجبة عشاء على باقي سعراتي النهارده',
        lang: 'ar',
        recentTurns: [{ role: 'user', text: 'أهلاً كابتن' }],
        userContext: {
          name: 'Mido',
          weightKg: 88,
          heightCm: 180,
          goal: 'CUT',
          dailyCalories: 2300,
          dailyProteinG: 175,
          consumedCaloriesToday: 1350,
          consumedProteinToday: 95,
          injuries: ['KNEE'],
          allergies: ['DAIRY'],
          todayMeals: ['Grilled Chicken (650 kcal)'],
        },
      });

    expect(res.status).toBe(200);
    expect(capturedPrompt).toContain('88 kg');
    expect(capturedPrompt).toContain('Remaining Today: 950 kcal | 80g protein');
    expect(capturedPrompt).toContain('KNEE');
    expect(capturedPrompt).toContain('DAIRY');
    expect(res.body.workoutPlaylist.exercises.map((e: { exerciseId: string }) => e.exerciseId)).not.toContain('Barbell_Full_Squat');
    expect(JSON.stringify(res.body.mealPlan.meals)).not.toContain('زبادي');
    expect(res.body.suggestedFollowUps).toHaveLength(2);
  });
});
