import { Redis } from '@upstash/redis';
import type { AppEnv } from './env.js';

export interface KeyValueStore {
  get(key: string): Promise<string | null>;
  mget?(keys: string[]): Promise<Array<string | null>>;
  set(key: string, value: string, ttlSeconds?: number): Promise<void>;
  del(key: string): Promise<void>;
  incrWithExpiry(key: string, ttlSeconds: number): Promise<number>;
  getJson<T>(key: string): Promise<T | null>;
  setJson<T>(key: string, value: T, ttlSeconds?: number): Promise<void>;
  clear?(): void;
}

interface MemoryEntry {
  value: string;
  expiresAt?: number;
}

export class MemoryKeyValueStore implements KeyValueStore {
  private readonly map = new Map<string, MemoryEntry>();
  private readonly nowFn: () => number;

  constructor(nowFn: () => number = () => Date.now()) {
    this.nowFn = nowFn;
  }

  private getValidEntry(key: string): MemoryEntry | undefined {
    const entry = this.map.get(key);
    if (!entry) return undefined;
    if (entry.expiresAt !== undefined && this.nowFn() >= entry.expiresAt) {
      this.map.delete(key);
      return undefined;
    }
    return entry;
  }

  async get(key: string): Promise<string | null> {
    return this.getValidEntry(key)?.value ?? null;
  }

  async mget(keys: string[]): Promise<Array<string | null>> {
    return keys.map((k) => this.getValidEntry(k)?.value ?? null);
  }

  async set(key: string, value: string, ttlSeconds?: number): Promise<void> {
    const expiresAt = ttlSeconds ? this.nowFn() + ttlSeconds * 1000 : undefined;
    this.map.set(key, { value, expiresAt });
  }

  async del(key: string): Promise<void> {
    this.map.delete(key);
  }

  async incrWithExpiry(key: string, ttlSeconds: number): Promise<number> {
    const existing = this.getValidEntry(key);
    if (!existing) {
      await this.set(key, '1', ttlSeconds);
      return 1;
    }
    const next = Number.parseInt(existing.value, 10) + 1;
    existing.value = String(next);
    this.map.set(key, existing);
    return next;
  }

  async getJson<T>(key: string): Promise<T | null> {
    const raw = await this.get(key);
    if (!raw) return null;
    return JSON.parse(raw) as T;
  }

  async setJson<T>(key: string, value: T, ttlSeconds?: number): Promise<void> {
    await this.set(key, JSON.stringify(value), ttlSeconds);
  }

  clear(): void {
    this.map.clear();
  }
}

export class UpstashKeyValueStore implements KeyValueStore {
  private readonly redis: Redis;

  constructor(url: string, token: string) {
    this.redis = new Redis({ url, token, automaticDeserialization: false });
  }

  async get(key: string): Promise<string | null> {
    const val = await this.redis.get<string | number | Record<string, unknown>>(key);
    if (val === null || val === undefined) return null;
    return typeof val === 'string' ? val : JSON.stringify(val);
  }

  async mget(keys: string[]): Promise<Array<string | null>> {
    if (keys.length === 0) return [];
    const values = await this.redis.mget<Array<string | number | Record<string, unknown> | null>>(...keys);
    return keys.map((_, idx) => {
      const val = values?.[idx];
      if (val === null || val === undefined) return null;
      return typeof val === 'string' ? val : JSON.stringify(val);
    });
  }

  async set(key: string, value: string, ttlSeconds?: number): Promise<void> {
    if (ttlSeconds && ttlSeconds > 0) {
      await this.redis.set(key, value, { ex: Math.ceil(ttlSeconds) });
    } else {
      await this.redis.set(key, value);
    }
  }

  async del(key: string): Promise<void> {
    await this.redis.del(key);
  }

  async incrWithExpiry(key: string, ttlSeconds: number): Promise<number> {
    const pipeline = this.redis.pipeline();
    pipeline.incr(key);
    pipeline.expire(key, Math.ceil(ttlSeconds), 'NX');
    const results = await pipeline.exec<[number, number]>();
    return Number(results[0] ?? 1);
  }

  async getJson<T>(key: string): Promise<T | null> {
    const raw = await this.get(key);
    if (!raw) return null;
    return JSON.parse(raw) as T;
  }

  async setJson<T>(key: string, value: T, ttlSeconds?: number): Promise<void> {
    await this.set(key, JSON.stringify(value), ttlSeconds);
  }
}

export async function batchStoreGet(store: KeyValueStore, keys: string[]): Promise<Array<string | null>> {
  if (keys.length === 0) return [];
  if (typeof store.mget === 'function') {
    return store.mget(keys);
  }
  return Promise.all(keys.map((k) => store.get(k)));
}

export function createStore(env: AppEnv): KeyValueStore {
  if (env.upstashRedisUrl && env.upstashRedisToken) {
    return new UpstashKeyValueStore(env.upstashRedisUrl, env.upstashRedisToken);
  }
  return new MemoryKeyValueStore();
}
