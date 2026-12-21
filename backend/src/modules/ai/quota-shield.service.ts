import crypto from 'node:crypto';
import { batchStoreGet, type KeyValueStore } from '../../config/store.js';
import { AppError } from '../../errors/app-error.js';

export type QuotaBucket = 'PLAN' | 'QUICK' | 'WEEKLY';

export interface QuotaUsage {
  remaining: number;
  limit: number;
}

export interface PlanCacheParams {
  kind: 'WORKOUT' | 'MEAL_PLAN';
  goal: string;
  gender: string;
  level: string;
  daysPerWeek: number;
  splitPreference: string;
  equipment: string[];
  calorieBucket: number;
  dietType: string;
  lang: 'ar' | 'en';
  injuries: string[];
  allergies: string[];
  variationSeed: number;
}

const BUCKET_LIMITS: Record<QuotaBucket, { limit: number; ttlSeconds: number }> = {
  PLAN: { limit: 20, ttlSeconds: 86_400 },
  QUICK: { limit: 100, ttlSeconds: 86_400 },
  WEEKLY: { limit: 5, ttlSeconds: 7 * 86_400 },
};

function currentUtcDateStamp(): string {
  return new Date().toISOString().slice(0, 10);
}

function currentIsoWeekStamp(): string {
  const d = new Date();
  const jan1 = new Date(Date.UTC(d.getUTCFullYear(), 0, 1));
  const days = Math.floor((d.getTime() - jan1.getTime()) / 86_400_000);
  const week = Math.ceil((days + jan1.getUTCDay() + 1) / 7);
  return `${d.getUTCFullYear()}-W${String(week).padStart(2, '0')}`;
}

export class QuotaShieldService {
  private readonly store: KeyValueStore;

  constructor(store: KeyValueStore) {
    this.store = store;
  }

  private quotaKey(userId: string, bucket: QuotaBucket): string {
    const windowStamp = bucket === 'WEEKLY' ? currentIsoWeekStamp() : currentUtcDateStamp();
    return `ai:quota:${bucket}:${userId}:${windowStamp}`;
  }

  async getQuotaSummary(userId: string): Promise<{
    plan: QuotaUsage;
    quick: QuotaUsage;
    weekly: QuotaUsage;
  }> {
    const buckets: QuotaBucket[] = ['PLAN', 'QUICK', 'WEEKLY'];
    const rawVals = await batchStoreGet(
      this.store,
      buckets.map((b) => this.quotaKey(userId, b)),
    );
    const toUsage = (idx: number, bucket: QuotaBucket): QuotaUsage => {
      const cfg = BUCKET_LIMITS[bucket];
      const used = rawVals[idx] ? Number.parseInt(rawVals[idx]!, 10) : 0;
      return { remaining: Math.max(0, cfg.limit - used), limit: cfg.limit };
    };
    return {
      plan: toUsage(0, 'PLAN'),
      quick: toUsage(1, 'QUICK'),
      weekly: toUsage(2, 'WEEKLY'),
    };
  }

  async consumeBudget(userId: string, bucket: QuotaBucket): Promise<QuotaUsage> {
    const cfg = BUCKET_LIMITS[bucket];
    const key = this.quotaKey(userId, bucket);
    const count = await this.store.incrWithExpiry(key, cfg.ttlSeconds);

    if (count > cfg.limit) {
      throw AppError.tooManyRequests(
        `Daily AI ${bucket.toLowerCase()} quota reached (${cfg.limit}/${bucket === 'WEEKLY' ? 'week' : 'day'}). Try again tomorrow.`,
        { bucket, limit: cfg.limit, remaining: 0 },
        'AI_QUOTA_EXCEEDED',
      );
    }

    return { remaining: cfg.limit - count, limit: cfg.limit };
  }

  /**
   * Safety Rule: Cross-user plan cache is ONLY allowed when injuries & allergies are empty
   * AND variationSeed === 0. Otherwise returns null so personalized/regenerated plans are never
   * leaked or served stale across users.
   */
  buildPlanCacheKey(params: PlanCacheParams): string | null {
    if (params.injuries.length > 0 || params.allergies.length > 0 || params.variationSeed > 0) {
      return null;
    }

    const bucketedCalories = Math.round(params.calorieBucket / 200) * 200;
    const normalizedPayload = JSON.stringify({
      k: params.kind,
      g: params.goal,
      s: params.gender,
      l: params.level,
      d: params.daysPerWeek,
      sp: params.splitPreference,
      eq: [...params.equipment].map((e) => e.toLowerCase().trim()).sort(),
      cal: bucketedCalories,
      dt: params.dietType,
      lang: params.lang,
    });

    const hash = crypto.createHash('sha256').update(normalizedPayload).digest('hex').slice(0, 24);
    return `ai:cache:plan:${params.kind}:${hash}`;
  }

  buildNormalizedTextCacheKey(prefix: string, rawText: string, extra = ''): string {
    const normalized = rawText.trim().toLowerCase().replace(/\s+/g, ' ');
    const hash = crypto
      .createHash('sha256')
      .update(`${normalized}|${extra.toLowerCase()}`)
      .digest('hex')
      .slice(0, 24);
    return `ai:cache:${prefix}:${hash}`;
  }

  async getCached<T>(key: string): Promise<T | null> {
    return this.store.getJson<T>(key);
  }

  async setCached<T>(key: string, value: T, ttlSeconds: number): Promise<void> {
    await this.store.setJson(key, value, ttlSeconds);
  }
}
