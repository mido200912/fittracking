import { describe, it, expect } from 'vitest';
import request from 'supertest';
import { createApp } from '../app.js';
import { loadEnv } from '../config/env.js';
import { MemoryKeyValueStore } from '../config/store.js';
import { createInMemoryRepositories } from './test-repos.js';
import type { EmailService } from '../services/email.service.js';

function createTestHarness() {
  const sentOtps: Array<{ email: string; code: string; purpose: string }> = [];
  const emailService: EmailService = {
    async sendOtp(email, code, purpose) {
      sentOtps.push({ email, code, purpose });
    },
  };
  const repos = createInMemoryRepositories();
  const store = new MemoryKeyValueStore();
  const env = loadEnv({
    NODE_ENV: 'test',
    JWT_ACCESS_SECRET: 'a'.repeat(32),
    JWT_REFRESH_SECRET: 'b'.repeat(32),
    OPENROUTER_API_KEY_1: 'sk-or-test-1',
    GROQ_API_KEY_1: 'gsk_test_1',
  });
  const app = createApp({
    env,
    store,
    repos,
    emailService,
    googleVerifier: {
      async verifyIdToken(idToken) {
        if (idToken === 'valid-google-token') {
          return { sub: 'google-sub-123', email: 'googleuser@fittrack.ai', name: 'Google Lifter' };
        }
        return null;
      },
    },
  });
  return { app, sentOtps, repos, store };
}

describe('Auth, OTP, JWT Rotation, Device Cap & Account Deletion', () => {
  it('registers user, verifies 6-digit email OTP, logs in, and revokes session on refresh token reuse (Review Focus #1)', async () => {
    const { app, sentOtps } = createTestHarness();

    const reg = await request(app)
      .post('/api/v1/auth/register')
      .set('X-Device-Id', 'dev-001')
      .send({ email: 'ahmed@fittrack.ai', password: 'StrongPassword123!', name: 'Ahmed' });

    expect(reg.status).toBe(201);
    expect(reg.body.user.isVerified).toBe(false);
    expect(sentOtps).toHaveLength(1);
    expect(sentOtps[0]!.code).toMatch(/^\d{6}$/);

    const verify = await request(app)
      .post('/api/v1/auth/verify-otp')
      .send({ email: 'ahmed@fittrack.ai', code: sentOtps[0]!.code });

    expect(verify.status).toBe(200);
    expect(verify.body.user.isVerified).toBe(true);
    const oldRefresh = verify.body.refreshToken as string;
    expect(oldRefresh).toBeTruthy();

    // Rotate refresh token once
    const refreshed = await request(app)
      .post('/api/v1/auth/refresh')
      .send({ refreshToken: oldRefresh });
    expect(refreshed.status).toBe(200);
    const newRefresh = refreshed.body.refreshToken as string;
    expect(newRefresh).not.toBe(oldRefresh);

    // Reusing old refresh token MUST return 401 AND revoke the new refresh token too!
    const reuseAttempt = await request(app)
      .post('/api/v1/auth/refresh')
      .send({ refreshToken: oldRefresh });
    expect(reuseAttempt.status).toBe(401);

    const revokedNewAttempt = await request(app)
      .post('/api/v1/auth/refresh')
      .send({ refreshToken: newRefresh });
    expect(revokedNewAttempt.status).toBe(401);
  });

  it('rejects NoSQL operator injection payload on login with 400 (Review Focus #5)', async () => {
    const { app } = createTestHarness();
    const res = await request(app)
      .post('/api/v1/auth/login')
      .send({ email: { $ne: null }, password: 'StrongPassword123!' });
    expect(res.status).toBe(400);
  });

  it('supports forgot-password and reset-password with OTP', async () => {
    const { app, sentOtps } = createTestHarness();
    await request(app)
      .post('/api/v1/auth/register')
      .send({ email: 'reset@fittrack.ai', password: 'OldPassword123!', name: 'Reset User' });

    const forgot = await request(app)
      .post('/api/v1/auth/forgot-password')
      .send({ email: 'reset@fittrack.ai' });
    expect(forgot.status).toBe(200);
    const resetOtp = sentOtps.find((o) => o.purpose === 'RESET_PASSWORD');
    expect(resetOtp).toBeDefined();

    const reset = await request(app)
      .post('/api/v1/auth/reset-password')
      .send({ email: 'reset@fittrack.ai', code: resetOtp!.code, newPassword: 'NewPassword456!' });
    expect(reset.status).toBe(200);

    const oldLogin = await request(app)
      .post('/api/v1/auth/login')
      .send({ email: 'reset@fittrack.ai', password: 'OldPassword123!' });
    expect(oldLogin.status).toBe(401);

    const newLogin = await request(app)
      .post('/api/v1/auth/login')
      .send({ email: 'reset@fittrack.ai', password: 'NewPassword456!' });
    expect(newLogin.status).toBe(200);
  });

  it('signs in verified user via Google OAuth and enforces max 3 device signups per 24h', async () => {
    const { app } = createTestHarness();

    const gRes = await request(app)
      .post('/api/v1/auth/google')
      .send({ idToken: 'valid-google-token' });
    expect(gRes.status).toBe(200);
    expect(gRes.body.user.isVerified).toBe(true);

    for (let i = 1; i <= 3; i++) {
      const ok = await request(app)
        .post('/api/v1/auth/register')
        .set('X-Device-Id', 'same-device-xyz')
        .send({ email: `u${i}@fittrack.ai`, password: 'StrongPassword123!', name: `U${i}` });
      expect(ok.status).toBe(201);
    }

    const fourth = await request(app)
      .post('/api/v1/auth/register')
      .set('X-Device-Id', 'same-device-xyz')
      .send({ email: 'u4@fittrack.ai', password: 'StrongPassword123!', name: 'U4' });
    expect(fourth.status).toBe(429);
  });

  it('cascades user account deletion while anonymizing public shared playlist snapshots and serves Play Store HTML deletion page', async () => {
    const { app, sentOtps, repos } = createTestHarness();
    const reg = await request(app)
      .post('/api/v1/auth/register')
      .send({ email: 'del@fittrack.ai', password: 'StrongPassword123!', name: 'Del User' });
    const userId = reg.body.user.id as string;
    const verify = await request(app)
      .post('/api/v1/auth/verify-otp')
      .send({ email: 'del@fittrack.ai', code: sentOtps[0]!.code });
    const accessToken = verify.body.accessToken as string;

    await repos.playlists.createSnapshot({
      _id: 'FT-KEEP01',
      type: 'WORKOUT',
      title: 'Public Push',
      description: '',
      itemsSnapshot: [],
      ownerUserId: userId,
      createdAt: Date.now(),
    });

    const htmlPage = await request(app).get('/account-deletion');
    expect(htmlPage.status).toBe(200);
    expect(htmlPage.text).toContain('Delete');

    const del = await request(app)
      .delete('/api/v1/auth/account')
      .set('Authorization', `Bearer ${accessToken}`);
    expect(del.status).toBe(200);

    expect(await repos.auth.findUserById(userId)).toBeNull();
    const snap = await repos.playlists.findSnapshotByCode('FT-KEEP01');
    expect(snap).not.toBeNull();
    expect(snap!.ownerUserId).toBeNull();
  });
});
