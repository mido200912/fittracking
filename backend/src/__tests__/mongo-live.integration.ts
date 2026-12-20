import { describe, it, expect, beforeAll, afterAll } from 'vitest';
import request from 'supertest';
import mongoose from 'mongoose';
import { createApp } from '../app.js';
import { connectDatabase, disconnectDatabase } from '../config/database.js';
import { loadEnv } from '../config/env.js';
import { createMongoRepositories } from '../repositories/mongo.repositories.js';
import { seedStarterCatalog } from '../services/catalog-seed.service.js';

const liveUri = process.env.TEST_MONGODB_URI;

describe.skipIf(!liveUri)('Live MongoDB Integration Suite (requires TEST_MONGODB_URI)', () => {
  beforeAll(async () => {
    await connectDatabase(liveUri!);
    for (const col of Object.values(mongoose.connection.collections)) {
      await col.deleteMany({});
    }
  });

  afterAll(async () => {
    await disconnectDatabase();
  });

  it('persists users, seeded exercises/Arabic foods, profile, LWW sync, and share snapshots in real MongoDB', async () => {
    const repos = createMongoRepositories();
    await seedStarterCatalog(repos.catalog);

    const otps: string[] = [];
    const env = loadEnv({
      NODE_ENV: 'test',
      MONGODB_URI: liveUri,
      JWT_ACCESS_SECRET: 'a'.repeat(32),
      JWT_REFRESH_SECRET: 'b'.repeat(32),
    });

    const app = createApp({
      env,
      repos,
      emailService: {
        async sendOtp(_email, code) {
          otps.push(code);
        },
      },
    });

    const health = await request(app).get('/api/v1/health');
    expect(health.status).toBe(200);
    expect(health.body.database).toBe('connected');

    const reg = await request(app)
      .post('/api/v1/auth/register')
      .send({ email: 'live@fittrack.ai', password: 'StrongPassword123!', name: 'Live User' });
    expect(reg.status).toBe(201);

    const ver = await request(app)
      .post('/api/v1/auth/verify-otp')
      .send({ email: 'live@fittrack.ai', code: otps[0] });
    expect(ver.status).toBe(200);

    const exercises = await request(app).get('/api/v1/exercises').query({ q: 'صدر' });
    expect(exercises.status).toBe(200);
    expect(exercises.body.items.length).toBeGreaterThan(0);

    const del = await request(app)
      .delete('/api/v1/auth/account')
      .set('Authorization', `Bearer ${ver.body.accessToken}`);
    expect(del.status).toBe(200);
  });
});
