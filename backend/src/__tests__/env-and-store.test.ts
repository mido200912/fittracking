import { describe, it, expect } from 'vitest';
import { loadEnv } from '../config/env.js';
import { MemoryKeyValueStore } from '../config/store.js';

describe('Env Guardrails & KeyValueStore', () => {
  it('collects up to 5 OpenRouter keys from indexed OPENROUTER_API_KEY_1..5 variables', () => {
    const env = loadEnv({
      NODE_ENV: 'test',
      JWT_ACCESS_SECRET: 'a'.repeat(32),
      JWT_REFRESH_SECRET: 'b'.repeat(32),
      OPENROUTER_API_KEY_1: 'k1',
      OPENROUTER_API_KEY_2: 'k2',
      OPENROUTER_API_KEY_3: 'k3',
      OPENROUTER_API_KEY_4: 'k4',
      OPENROUTER_API_KEY_5: 'k5',
    });
    expect(env.openRouterKeys).toEqual(['k1', 'k2', 'k3', 'k4', 'k5']);
  });

  it('rejects any OpenRouter model slug that is not :free or openrouter/free', () => {
    expect(() =>
      loadEnv({
        NODE_ENV: 'test',
        JWT_ACCESS_SECRET: 'a'.repeat(32),
        JWT_REFRESH_SECRET: 'b'.repeat(32),
        OPENROUTER_FREE_MODELS: 'openai/gpt-4o',
      }),
    ).toThrow(/free/i);
  });

  it('MemoryKeyValueStore handles TTL expiry and atomic increment with expiry', async () => {
    let now = 1_000_000;
    const store = new MemoryKeyValueStore(() => now);

    await store.set('cache:a', 'hello', 10);
    expect(await store.get('cache:a')).toBe('hello');

    now += 11_000;
    expect(await store.get('cache:a')).toBeNull();

    expect(await store.incrWithExpiry('quota:u1', 60)).toBe(1);
    expect(await store.incrWithExpiry('quota:u1', 60)).toBe(2);
    now += 61_000;
    expect(await store.incrWithExpiry('quota:u1', 60)).toBe(1);
  });
});
