import { describe, it, expect, vi } from 'vitest';
import { z } from 'zod';
import { loadEnv } from '../config/env.js';
import { MemoryKeyValueStore } from '../config/store.js';
import { AiRouterService } from '../modules/ai/ai-router.service.js';
import { QuotaShieldService } from '../modules/ai/quota-shield.service.js';

const sampleSchema = z.object({
  title: z.string(),
  count: z.number(),
});

function makeJsonResponse(status: number, body: unknown, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json', ...headers },
  });
}

function makeChatSuccess(content: string): Response {
  return makeJsonResponse(200, {
    choices: [{ message: { content } }],
  });
}

describe('AI 5-Key OpenRouter + Groq Rotation Engine & Quota Shield', () => {
  const baseEnv = loadEnv({
    NODE_ENV: 'test',
    JWT_ACCESS_SECRET: 'a'.repeat(32),
    JWT_REFRESH_SECRET: 'b'.repeat(32),
    OPENROUTER_API_KEY_1: 'or-key-1',
    OPENROUTER_API_KEY_2: 'or-key-2',
    OPENROUTER_API_KEY_3: 'or-key-3',
    OPENROUTER_API_KEY_4: 'or-key-4',
    OPENROUTER_API_KEY_5: 'or-key-5',
    OPENROUTER_FREE_MODELS: 'meta-llama/llama-3.3-70b-instruct:free,openrouter/free',
    GROQ_API_KEY_1: 'groq-key-1',
    GROQ_MODELS: 'llama-3.3-70b-versatile,llama-3.1-8b-instant',
  });

  it('rotates across OpenRouter keys 1..5 on 429/402 and skips cooled-down keys on next request', async () => {
    const store = new MemoryKeyValueStore();
    const seenAuths: string[] = [];

    const mockFetch = vi.fn(async (_url: string | URL, init?: RequestInit) => {
      const auth = new Headers(init?.headers).get('authorization') ?? '';
      seenAuths.push(auth);
      if (auth === 'Bearer or-key-1' || auth === 'Bearer or-key-2') {
        return makeJsonResponse(429, { error: 'rate limit' }, { 'retry-after': '120' });
      }
      if (auth === 'Bearer or-key-3' || auth === 'Bearer or-key-4') {
        return makeJsonResponse(402, { error: 'daily quota exhausted' });
      }
      if (auth === 'Bearer or-key-5') {
        return makeChatSuccess(JSON.stringify({ title: 'Push Day', count: 6 }));
      }
      return makeJsonResponse(500, { error: 'unexpected' });
    });

    const router = new AiRouterService(baseEnv, store, mockFetch as unknown as typeof fetch);

    const first = await router.completeJson({
      routePolicy: 'OPENROUTER_FIRST',
      systemPrompt: 'Return JSON only.',
      userPrompt: 'Build push workout.',
      schema: sampleSchema,
    });

    expect(first.provider).toBe('openrouter');
    expect(first.keySlot).toBe(5);
    expect(first.data).toEqual({ title: 'Push Day', count: 6 });

    seenAuths.length = 0;

    // Second request must jump straight to healthy key 5 (skipping cooled-down keys 1..4)
    const second = await router.completeJson({
      routePolicy: 'OPENROUTER_FIRST',
      systemPrompt: 'Return JSON only.',
      userPrompt: 'Build pull workout.',
      schema: sampleSchema,
    });

    expect(second.keySlot).toBe(5);
    expect(seenAuths).toEqual(['Bearer or-key-5']);

    const pool = await router.getPoolStatus();
    expect(pool.openRouterConfigured).toBe(5);
    expect(pool.openRouterHealthy).toBe(1);
  });

  it('fails over automatically to Groq when all 5 OpenRouter keys are exhausted', async () => {
    const store = new MemoryKeyValueStore();

    const mockFetch = vi.fn(async (url: string | URL) => {
      const urlStr = String(url);
      if (urlStr.includes('openrouter.ai')) {
        return makeJsonResponse(429, { error: 'all openrouter busy' });
      }
      if (urlStr.includes('api.groq.com')) {
        return makeChatSuccess(JSON.stringify({ title: 'Groq Fallback Plan', count: 4 }));
      }
      return makeJsonResponse(500, {});
    });

    const router = new AiRouterService(baseEnv, store, mockFetch as unknown as typeof fetch);
    const result = await router.completeJson({
      routePolicy: 'OPENROUTER_FIRST',
      systemPrompt: 'Return JSON only.',
      userPrompt: 'Create plan.',
      schema: sampleSchema,
    });

    expect(result.provider).toBe('groq');
    expect(result.data).toEqual({ title: 'Groq Fallback Plan', count: 4 });
  });

  it('routes GROQ_FIRST quick tasks to Groq models first and rotates Groq models on 429', async () => {
    const store = new MemoryKeyValueStore();
    const modelsTried: string[] = [];

    const mockFetch = vi.fn(async (_url: string | URL, init?: RequestInit) => {
      const body = JSON.parse(String(init?.body ?? '{}')) as { model: string };
      modelsTried.push(body.model);
      if (body.model === 'llama-3.3-70b-versatile') {
        return makeJsonResponse(429, { error: 'tpm exceeded' });
      }
      return makeChatSuccess(JSON.stringify({ title: 'Parsed Meal', count: 3 }));
    });

    const router = new AiRouterService(baseEnv, store, mockFetch as unknown as typeof fetch);
    const result = await router.completeJson({
      routePolicy: 'GROQ_FIRST',
      systemPrompt: 'Parse meal.',
      userPrompt: '3 boiled eggs',
      schema: sampleSchema,
    });

    expect(result.provider).toBe('groq');
    expect(result.model).toBe('llama-3.1-8b-instant');
    expect(modelsTried).toEqual(['llama-3.3-70b-versatile', 'llama-3.1-8b-instant']);
  });

  it('performs 1 repair retry when LLM returns malformed JSON and succeeds on valid repair', async () => {
    const store = new MemoryKeyValueStore();
    let callCount = 0;

    const mockFetch = vi.fn(async () => {
      callCount++;
      if (callCount === 1) {
        return makeChatSuccess('Here is your plan: {"title": "Missing count"}');
      }
      return makeChatSuccess(JSON.stringify({ title: 'Fixed Plan', count: 5 }));
    });

    const router = new AiRouterService(baseEnv, store, mockFetch as unknown as typeof fetch);
    const result = await router.completeJson({
      routePolicy: 'GROQ_FIRST',
      systemPrompt: 'Return JSON.',
      userPrompt: 'Make plan.',
      schema: sampleSchema,
    });

    expect(callCount).toBe(2);
    expect(result.data).toEqual({ title: 'Fixed Plan', count: 5 });
  });

  it('cools down only the congested OpenRouter model (not the API key) on upstream 429 and extracts reasoning JSON', async () => {
    const store = new MemoryKeyValueStore();
    const seenModels: string[] = [];

    const mockFetch = vi.fn(async (_url: string | URL, init?: RequestInit) => {
      const body = JSON.parse(String(init?.body ?? '{}')) as { model: string };
      seenModels.push(body.model);
      if (body.model === 'meta-llama/llama-3.3-70b-instruct:free') {
        return makeJsonResponse(429, {
          error: { message: 'Provider returned error', metadata: { raw: 'temporarily rate-limited upstream' } },
        });
      }
      return makeJsonResponse(200, {
        choices: [{ message: { content: '', reasoning: 'Thinking... {"title": "Recovered JSON", "count": 7}' } }],
      });
    });

    const router = new AiRouterService(baseEnv, store, mockFetch as unknown as typeof fetch);
    const result = await router.completeJson({
      routePolicy: 'OPENROUTER_FIRST',
      systemPrompt: 'Return JSON.',
      userPrompt: 'Plan.',
      schema: sampleSchema,
    });

    expect(result.provider).toBe('openrouter');
    expect(result.keySlot).toBe(1);
    expect(result.model).toBe('openrouter/free');
    expect(result.data).toEqual({ title: 'Recovered JSON', count: 7 });
    expect(seenModels).toEqual(['meta-llama/llama-3.3-70b-instruct:free', 'openrouter/free']);

    // Key 1 must STILL be healthy (only the first model was cooled down)
    const pool = await router.getPoolStatus();
    expect(pool.openRouterHealthy).toBe(5);
  });

  it('QuotaShield enforces daily per-user limits and disables cross-user cache on injuries, allergies, or regeneration', async () => {
    const store = new MemoryKeyValueStore();
    const shield = new QuotaShieldService(store);

    const b1 = await shield.consumeBudget('user-1', 'PLAN');
    expect(b1).toEqual({ remaining: 1, limit: 2 });
    const b2 = await shield.consumeBudget('user-1', 'PLAN');
    expect(b2).toEqual({ remaining: 0, limit: 2 });
    await expect(shield.consumeBudget('user-1', 'PLAN')).rejects.toMatchObject({
      statusCode: 429,
    });

    const safeKey = shield.buildPlanCacheKey({
      kind: 'WORKOUT',
      goal: 'CUT',
      gender: 'MALE',
      level: 'beginner',
      daysPerWeek: 4,
      splitPreference: 'UPPER_LOWER',
      equipment: ['dumbbell', 'barbell'],
      calorieBucket: 2200,
      dietType: 'BALANCED',
      lang: 'ar',
      injuries: [],
      allergies: [],
      variationSeed: 0,
    });
    expect(safeKey).toBeTruthy();

    const injuredKey = shield.buildPlanCacheKey({
      kind: 'WORKOUT',
      goal: 'CUT',
      gender: 'MALE',
      level: 'beginner',
      daysPerWeek: 4,
      splitPreference: 'UPPER_LOWER',
      equipment: ['dumbbell', 'barbell'],
      calorieBucket: 2200,
      dietType: 'BALANCED',
      lang: 'ar',
      injuries: ['KNEE'],
      allergies: [],
      variationSeed: 0,
    });
    expect(injuredKey).toBeNull();

    const regenKey = shield.buildPlanCacheKey({
      kind: 'WORKOUT',
      goal: 'CUT',
      gender: 'MALE',
      level: 'beginner',
      daysPerWeek: 4,
      splitPreference: 'UPPER_LOWER',
      equipment: ['dumbbell', 'barbell'],
      calorieBucket: 2200,
      dietType: 'BALANCED',
      lang: 'ar',
      injuries: [],
      allergies: [],
      variationSeed: 1,
    });
    expect(regenKey).toBeNull();
  });
});
