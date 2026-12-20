import { describe, it, expect } from 'vitest';
import request from 'supertest';
import { createApp } from '../app.js';
import { loadEnv } from '../config/env.js';
import { MemoryKeyValueStore } from '../config/store.js';
import { createInMemoryRepositories } from './test-repos.js';

describe('Profile Macro Targets & Offline-First LWW Delta Sync', () => {
  async function createAuthedUser(app: ReturnType<typeof createApp>, email: string) {
    const res = await request(app)
      .post('/api/v1/auth/register')
      .send({ email, password: 'StrongPassword123!', name: email.split('@')[0] });
    return { token: res.body.accessToken as string, userId: res.body.user.id as string };
  }

  function makeApp() {
    return createApp({
      env: loadEnv({
        NODE_ENV: 'test',
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
      }),
      store: new MemoryKeyValueStore(),
      repos: createInMemoryRepositories(),
    });
  }

  it('PUT /api/v1/profile computes exact daily macros and saves injuries/allergies', async () => {
    const app = makeApp();
    const { token } = await createAuthedUser(app, 'prof@fittrack.ai');

    const put = await request(app)
      .put('/api/v1/profile')
      .set('Authorization', `Bearer ${token}`)
      .send({
        name: 'Omar',
        gender: 'MALE',
        birthYear: new Date().getUTCFullYear() - 26,
        heightCm: 180,
        weightKg: 80,
        activityLevel: 'MODERATE',
        goal: 'CUT',
        injuries: ['KNEE'],
        allergies: ['DAIRY'],
        language: 'ar',
      });

    expect(put.status).toBe(200);
    expect(put.body.dailyCalories).toBe(2290);
    expect(put.body.dailyProteinG).toBe(160);
    expect(put.body.injuries).toEqual(['KNEE']);

    const get = await request(app)
      .get('/api/v1/profile')
      .set('Authorization', `Bearer ${token}`);
    expect(get.status).toBe(200);
    expect(get.body.name).toBe('Omar');
  });

  it('enforces LWW on /sync/push, propagates deletedAt tombstones on /sync/pull, and blocks cross-user ID hijacking (Review Focus #4)', async () => {
    const app = makeApp();
    const userA = await createAuthedUser(app, 'synca@fittrack.ai');
    const userB = await createAuthedUser(app, 'syncb@fittrack.ai');

    const t1 = 1_700_000_010_000;
    const t2 = 1_700_000_020_000;
    const tStale = 1_700_000_005_000;
    const playlistId = 'pl-uuid-0001';

    // 1. User A pushes new playlist at t2
    const push1 = await request(app)
      .post('/api/v1/sync/push')
      .set('Authorization', `Bearer ${userA.token}`)
      .send({
        playlists: [
          {
            _id: playlistId,
            type: 'WORKOUT',
            title: 'Newest Push Day',
            source: 'MANUAL',
            updatedAt: t2,
            deletedAt: null,
          },
        ],
        waterLogs: [
          {
            _id: 'w-uuid-0001',
            logDate: '2026-12-20',
            amountMl: 500,
            loggedAt: t2,
            updatedAt: t2,
            deletedAt: null,
          },
        ],
      });
    expect(push1.status).toBe(200);
    expect(push1.body.applied).toBe(2);

    // 2. Stale client attempts to overwrite with older tStale -> MUST be skipped!
    const pushStale = await request(app)
      .post('/api/v1/sync/push')
      .set('Authorization', `Bearer ${userA.token}`)
      .send({
        playlists: [
          {
            _id: playlistId,
            type: 'WORKOUT',
            title: 'Stale Old Title',
            source: 'MANUAL',
            updatedAt: tStale,
            deletedAt: null,
          },
        ],
      });
    expect(pushStale.status).toBe(200);
    expect(pushStale.body.skippedStale).toBe(1);
    expect(pushStale.body.applied).toBe(0);

    // 3. User B tries to overwrite User A's playlist UUID with even newer timestamp -> MUST be rejected!
    const pushHijack = await request(app)
      .post('/api/v1/sync/push')
      .set('Authorization', `Bearer ${userB.token}`)
      .send({
        playlists: [
          {
            _id: playlistId,
            type: 'WORKOUT',
            title: 'Hijacked',
            source: 'MANUAL',
            updatedAt: t2 + 50_000,
            deletedAt: null,
          },
        ],
      });
    expect(pushHijack.status).toBe(200);
    expect(pushHijack.body.rejectedForbidden).toBe(1);

    // 4. User A soft-deletes water log at t2 + 5000 and pulls since t1 -> tombstone propagates & playlist title stayed intact!
    const tDelete = t2 + 5000;
    await request(app)
      .post('/api/v1/sync/push')
      .set('Authorization', `Bearer ${userA.token}`)
      .send({
        waterLogs: [
          {
            _id: 'w-uuid-0001',
            logDate: '2026-12-20',
            amountMl: 500,
            loggedAt: t2,
            updatedAt: tDelete,
            deletedAt: tDelete,
          },
        ],
      });

    const pull = await request(app)
      .get('/api/v1/sync/pull')
      .query({ since: t1 })
      .set('Authorization', `Bearer ${userA.token}`);

    expect(pull.status).toBe(200);
    expect(pull.body.playlists).toHaveLength(1);
    expect(pull.body.playlists[0].title).toBe('Newest Push Day');
    expect(pull.body.waterLogs[0].deletedAt).toBe(tDelete);
  });
});
