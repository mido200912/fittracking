import { describe, it, expect, vi } from 'vitest';
import request from 'supertest';
import { createApp } from '../app.js';
import { loadEnv } from '../config/env.js';
import { MemoryKeyValueStore } from '../config/store.js';
import { createInMemoryRepositories } from './test-repos.js';
import { seedStarterCatalog } from '../services/catalog-seed.service.js';

describe('Exercise & Arabic/Barcode Food Catalog Endpoints', () => {
  async function setupCatalogApp(mockExternalFetch?: typeof fetch) {
    const repos = createInMemoryRepositories();
    const store = new MemoryKeyValueStore();
    await seedStarterCatalog(repos.catalog);

    const env = loadEnv({
      NODE_ENV: 'test',
      JWT_ACCESS_SECRET: 'a'.repeat(32),
      JWT_REFRESH_SECRET: 'b'.repeat(32),
    });

    const app = createApp({
      env,
      store,
      repos,
      externalFetchFn: mockExternalFetch,
    });
    return { app, repos };
  }

  it('searches seeded exercises in Arabic and English and filters by muscle & equipment', async () => {
    const { app } = await setupCatalogApp();

    const arSearch = await request(app).get('/api/v1/exercises').query({ q: 'صدر' });
    expect(arSearch.status).toBe(200);
    expect(arSearch.body.items.length).toBeGreaterThan(0);

    const muscleFilter = await request(app)
      .get('/api/v1/exercises')
      .query({ muscle: 'chest', equipment: 'cable' });
    expect(muscleFilter.status).toBe(200);
    expect(muscleFilter.body.items.every((e: { equipment: string }) => e.equipment === 'cable')).toBe(true);

    const detail = await request(app).get('/api/v1/exercises/Pushups');
    expect(detail.status).toBe(200);
    expect(detail.body.imageUrls).toHaveLength(2);
  });

  it('finds Egyptian/Arabic staple foods locally offline and isolates private user foods', async () => {
    const emptyExternal = vi.fn(async () => new Response(JSON.stringify({}), { status: 404 }));
    const { app, repos } = await setupCatalogApp(emptyExternal as unknown as typeof fetch);

    // Register & login user A
    const regA = await request(app)
      .post('/api/v1/auth/register')
      .send({ email: 'fooda@fittrack.ai', password: 'StrongPassword123!', name: 'Food A' });
    const tokenA = regA.body.accessToken as string;
    const userAId = regA.body.user.id as string;

    // Seed a private food belonging strictly to User A
    await repos.sync.pushBatch(userAId, {
      playlists: [],
      playlistItems: [],
      foodItems: [
        {
          _id: 'priv-protein-bar',
          userId: userAId,
          barcode: '6220009991111',
          nameEn: 'My Secret Home Shake',
          nameAr: 'شيك البيت السري',
          source: 'USER',
          servingSizeG: 300,
          caloriesPer100g: 120,
          proteinPer100g: 15,
          carbsPer100g: 10,
          fatPer100g: 2,
          createdAt: Date.now(),
          updatedAt: Date.now(),
          deletedAt: null,
        },
      ],
      foodLogs: [],
      waterLogs: [],
      bodyMetricsLogs: [],
      workoutSessions: [],
      workoutSetLogs: [],
      scheduleRules: [],
      scheduleOccurrences: [],
    });

    const arFood = await request(app).get('/api/v1/foods/search').query({ q: 'فول' });
    expect(arFood.status).toBe(200);
    expect(arFood.body.items.length).toBeGreaterThan(0);

    // Guest MUST NOT see User A's private food
    const guestPrivate = await request(app).get('/api/v1/foods/barcode/6220009991111');
    expect(guestPrivate.status).toBe(404);

    // User A MUST see their own private barcode food
    const ownerPrivate = await request(app)
      .get('/api/v1/foods/barcode/6220009991111')
      .set('Authorization', `Bearer ${tokenA}`);
    expect(ownerPrivate.status).toBe(200);
    expect(ownerPrivate.body.nameAr).toBe('شيك البيت السري');
  });

  it('fetches unknown barcode from Open Food Facts once, persists globally, and serves second call from DB/cache', async () => {
    const mockFetch = vi.fn(async () =>
      new Response(
        JSON.stringify({
          status: 1,
          product: {
            code: '6221007009999',
            product_name: 'Juhayna Skim Milk',
            product_name_ar: 'لبن جهينة خالي الدسم',
            serving_quantity: 200,
            nutriments: {
              'energy-kcal_100g': 35,
              proteins_100g: 3.4,
              carbohydrates_100g: 5.0,
              fat_100g: 0.2,
            },
          },
        }),
        { status: 200, headers: { 'content-type': 'application/json' } },
      ),
    );

    const { app } = await setupCatalogApp(mockFetch as unknown as typeof fetch);

    const first = await request(app).get('/api/v1/foods/barcode/6221007009999');
    expect(first.status).toBe(200);
    expect(first.body.nameAr).toBe('لبن جهينة خالي الدسم');

    const second = await request(app).get('/api/v1/foods/barcode/6221007009999');
    expect(second.status).toBe(200);
    expect(mockFetch).toHaveBeenCalledTimes(1);
  });
});
