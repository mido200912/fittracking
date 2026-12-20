import { describe, it, expect } from 'vitest';
import request from 'supertest';
import { createApp } from '../app.js';
import { loadEnv } from '../config/env.js';
import { createInMemoryRepositories } from './test-repos.js';

describe('Health & Env Guardrails', () => {
  it('GET /api/v1/health returns readiness and healthy key counts without leaking secrets', async () => {
    const env = loadEnv({
      NODE_ENV: 'test',
      JWT_ACCESS_SECRET: 'a'.repeat(32),
      JWT_REFRESH_SECRET: 'b'.repeat(32),
      OPENROUTER_API_KEY_1: 'sk-or-v1-secret-one',
      OPENROUTER_API_KEY_2: 'sk-or-v1-secret-two',
      GROQ_API_KEY_1: 'gsk_secret_groq_key',
    });
    const app = createApp({ env, repos: createInMemoryRepositories() });
    const res = await request(app).get('/api/v1/health');

    expect(res.status).toBe(200);
    expect(res.body.status).toBe('ok');
    expect(['connected', 'disconnected', 'connecting']).toContain(res.body.database);
    expect(res.body.aiPool.openRouterConfigured).toBe(2);
    expect(res.body.aiPool.groqConfigured).toBe(1);
    expect(JSON.stringify(res.body)).not.toContain('sk-or-v1-secret');
    expect(JSON.stringify(res.body)).not.toContain('gsk_secret');
  });
});
