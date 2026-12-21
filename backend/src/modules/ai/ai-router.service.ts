import type { z } from 'zod';
import { isAllowedFreeOpenRouterModel, type AppEnv } from '../../config/env.js';
import { batchStoreGet, type KeyValueStore } from '../../config/store.js';
import { AppError } from '../../errors/app-error.js';

export type AiRoutePolicy = 'OPENROUTER_FIRST' | 'GROQ_FIRST';

export interface AiCompletionRequest<T> {
  routePolicy: AiRoutePolicy;
  systemPrompt: string;
  userPrompt: string;
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  schema: z.ZodType<T, any>;
  temperature?: number;
  maxTokens?: number;
}

export interface AiCompletionResult<T> {
  data: T;
  provider: 'openrouter' | 'groq';
  model: string;
  keySlot: number;
}

export interface AiPoolStatus {
  openRouterConfigured: number;
  openRouterHealthy: number;
  groqConfigured: number;
  groqHealthy: number;
}

const OPENROUTER_URL = 'https://openrouter.ai/api/v1/chat/completions';
const GROQ_URL = 'https://api.groq.com/openai/v1/chat/completions';
const DEFAULT_TIMEOUT_MS = 14_000;
const MAX_TOTAL_DEADLINE_MS = 22_000;
const MAX_UPSTREAM_ATTEMPTS = 10;

function secondsUntilNextUtcDay(): number {
  const now = new Date();
  const next = Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate() + 1, 0, 5, 0);
  return Math.max(60, Math.ceil((next - now.getTime()) / 1000));
}

function parseRetryAfterSeconds(headers: Headers): number {
  const raw = headers.get('retry-after');
  if (!raw) return 65;
  const num = Number.parseInt(raw, 10);
  if (Number.isFinite(num) && num > 0) {
    return Math.min(Math.max(num, 15), 3600);
  }
  return 65;
}

function extractJsonText(rawContent: string): string {
  const trimmed = rawContent.trim();
  const fenced = trimmed.match(/```(?:json)?\s*([\s\S]*?)```/i);
  if (fenced?.[1]) {
    return fenced[1].trim();
  }
  const firstBrace = trimmed.indexOf('{');
  const lastBrace = trimmed.lastIndexOf('}');
  if (firstBrace !== -1 && lastBrace > firstBrace) {
    return trimmed.slice(firstBrace, lastBrace + 1);
  }
  return trimmed;
}

interface ProviderAttemptResult {
  ok: true;
  content: string;
}

interface ProviderAttemptFailure {
  ok: false;
  status: number;
  retryAfterSeconds: number;
  bodyText: string;
}

export class AiRouterService {
  private readonly env: AppEnv;
  private readonly store: KeyValueStore;
  private readonly fetchFn: typeof fetch;
  private openRouterCursor = 0;
  private poolStatusCache: { value: AiPoolStatus; expiresAt: number } | null = null;
  private cooldownSnapshotCache: { cooled: Set<string>; expiresAt: number } | null = null;

  constructor(env: AppEnv, store: KeyValueStore, fetchFn: typeof fetch = fetch) {
    this.env = env;
    this.store = store;
    this.fetchFn = fetchFn;
  }

  private openRouterKeyCooldownKey(slot: number): string {
    return `ai:cd:or:key:${slot}`;
  }

  private openRouterModelCooldownKey(model: string): string {
    return `ai:cd:or:model:${model}`;
  }

  private groqSlotCooldownKey(slot: number, model: string): string {
    return `ai:cd:groq:${slot}:${model}`;
  }

  private invalidateCooldownCaches(): void {
    this.poolStatusCache = null;
    this.cooldownSnapshotCache = null;
  }

  private async markCooldown(key: string, value: string, ttlSeconds: number): Promise<void> {
    this.invalidateCooldownCaches();
    await this.store.set(key, value, ttlSeconds);
  }

  private async getAllCooledKeys(): Promise<Set<string>> {
    if (this.cooldownSnapshotCache && Date.now() < this.cooldownSnapshotCache.expiresAt) {
      return new Set(this.cooldownSnapshotCache.cooled);
    }
    const keys: string[] = [
      ...this.env.openRouterFreeModels.map((m) => this.openRouterModelCooldownKey(m)),
      ...this.env.openRouterKeys.map((_, i) => this.openRouterKeyCooldownKey(i + 1)),
    ];
    for (let i = 0; i < this.env.groqKeys.length; i++) {
      for (const model of this.env.groqModels) {
        keys.push(this.groqSlotCooldownKey(i + 1, model));
      }
    }
    const vals = await batchStoreGet(this.store, keys);
    const cooled = new Set<string>();
    keys.forEach((k, i) => {
      if (vals[i]) cooled.add(k);
    });
    // Short 8s cache in non-test environments prevents redundant Upstash round-trips while keeping instant invalidation on writes
    if (this.env.nodeEnv !== 'test') {
      this.cooldownSnapshotCache = { cooled, expiresAt: Date.now() + 8_000 };
    }
    return new Set(cooled);
  }

  async getPoolStatus(): Promise<AiPoolStatus> {
    if (this.env.nodeEnv !== 'test' && this.poolStatusCache && Date.now() < this.poolStatusCache.expiresAt) {
      return this.poolStatusCache.value;
    }
    const cooled = await this.getAllCooledKeys();
    const anyOrModelHealthy = this.env.openRouterFreeModels.some(
      (m) => !cooled.has(this.openRouterModelCooldownKey(m)),
    );
    const openRouterHealthy = anyOrModelHealthy
      ? this.env.openRouterKeys.filter((_, i) => !cooled.has(this.openRouterKeyCooldownKey(i + 1))).length
      : 0;

    let groqHealthy = 0;
    for (let i = 0; i < this.env.groqKeys.length; i++) {
      if (this.env.groqModels.some((m) => !cooled.has(this.groqSlotCooldownKey(i + 1, m)))) {
        groqHealthy++;
      }
    }

    const result: AiPoolStatus = {
      openRouterConfigured: this.env.openRouterKeys.length,
      openRouterHealthy,
      groqConfigured: this.env.groqKeys.length,
      groqHealthy,
    };
    if (this.env.nodeEnv !== 'test') {
      this.poolStatusCache = { value: result, expiresAt: Date.now() + 8_000 };
    }
    return result;
  }

  private async callChatEndpoint(
    provider: 'openrouter' | 'groq',
    apiKey: string,
    model: string,
    messages: Array<{ role: 'system' | 'user' | 'assistant'; content: string }>,
    temperature: number,
    maxTokens: number,
  ): Promise<ProviderAttemptResult | ProviderAttemptFailure> {
    if (provider === 'openrouter' && !isAllowedFreeOpenRouterModel(model)) {
      throw new AppError(500, 'AI_MODEL_POLICY_VIOLATION', `Blocked non-free OpenRouter model: ${model}`);
    }

    const url = provider === 'openrouter' ? OPENROUTER_URL : GROQ_URL;
    const headers: Record<string, string> = {
      Authorization: `Bearer ${apiKey}`,
      'Content-Type': 'application/json',
    };

    if (provider === 'openrouter') {
      headers['HTTP-Referer'] = this.env.appBaseUrl;
      headers['X-Title'] = 'KINETIC';
    }

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), DEFAULT_TIMEOUT_MS);

    const requestBody: Record<string, unknown> = {
      model,
      messages,
      temperature,
      max_tokens: provider === 'openrouter' ? Math.max(maxTokens, 1600) : Math.max(maxTokens, 900),
    };
    if (provider === 'groq') {
      requestBody.response_format = { type: 'json_object' };
    } else {
      requestBody.reasoning = { effort: 'low' };
    }

    try {
      const response = await this.fetchFn(url, {
        method: 'POST',
        headers,
        signal: controller.signal,
        body: JSON.stringify(requestBody),
      });

      if (!response.ok) {
        const bodyText = await response.text().catch(() => '');
        return {
          ok: false,
          status: response.status,
          retryAfterSeconds: parseRetryAfterSeconds(response.headers),
          bodyText,
        };
      }

      const payload = (await response.json()) as {
        choices?: Array<{ message?: { content?: string | null; reasoning?: string | null } }>;
      };
      const rawContent = payload.choices?.[0]?.message?.content;
      const rawReasoning = payload.choices?.[0]?.message?.reasoning;
      const content =
        typeof rawContent === 'string' && rawContent.trim().length > 0
          ? rawContent
          : typeof rawReasoning === 'string' && rawReasoning.includes('{')
            ? rawReasoning
            : '';
      if (!content) {
        return {
          ok: false,
          status: 502,
          retryAfterSeconds: 30,
          bodyText: 'Empty AI completion content',
        };
      }

      return { ok: true, content };
    } catch (err) {
      return {
        ok: false,
        status: 503,
        retryAfterSeconds: 45,
        bodyText: err instanceof Error ? err.message : 'Network error',
      };
    } finally {
      clearTimeout(timer);
    }
  }

  private async tryValidateOrRepair<T>(
    provider: 'openrouter' | 'groq',
    apiKey: string,
    model: string,
    keySlot: number,
    rawContent: string,
    req: AiCompletionRequest<T>,
  ): Promise<AiCompletionResult<T> | null> {
    const parseAttempt = (text: string) => {
      try {
        const json = JSON.parse(extractJsonText(text));
        return req.schema.safeParse(json);
      } catch {
        return null;
      }
    };

    const firstParsed = parseAttempt(rawContent);
    if (firstParsed?.success) {
      return { data: firstParsed.data, provider, model, keySlot };
    }

    const issueSummary =
      firstParsed && !firstParsed.success
        ? JSON.stringify(firstParsed.error.issues.slice(0, 6))
        : 'Response was not valid JSON';

    const repairResponse = await this.callChatEndpoint(
      provider,
      apiKey,
      model,
      [
        { role: 'system', content: `${req.systemPrompt}\nReturn ONLY valid JSON matching the schema.` },
        { role: 'user', content: req.userPrompt },
        { role: 'assistant', content: rawContent.slice(0, 1500) },
        {
          role: 'user',
          content: `Your previous JSON failed validation: ${issueSummary}. Return ONLY the corrected valid JSON object.`,
        },
      ],
      0.1,
      req.maxTokens ?? 1400,
    );

    if (!repairResponse.ok) return null;

    const secondParsed = parseAttempt(repairResponse.content);
    if (secondParsed?.success) {
      return { data: secondParsed.data, provider, model, keySlot };
    }
    return null;
  }

  private async tryOpenRouterPool<T>(
    req: AiCompletionRequest<T>,
    budget: { deadlineMs: number; attempts: number },
  ): Promise<AiCompletionResult<T> | null> {
    const keys = this.env.openRouterKeys;
    if (keys.length === 0) return null;

    const totalKeys = keys.length;
    const startOffset = this.openRouterCursor % totalKeys;
    const cooledAll = await this.getAllCooledKeys();

    for (let offset = 0; offset < totalKeys; offset++) {
      if (Date.now() >= budget.deadlineMs || budget.attempts >= MAX_UPSTREAM_ATTEMPTS) return null;
      const idx = (startOffset + offset) % totalKeys;
      const slot = idx + 1;
      const apiKey = keys[idx];
      if (!apiKey || cooledAll.has(this.openRouterKeyCooldownKey(slot))) continue;

      let keyExhausted = false;
      for (const model of this.env.openRouterFreeModels) {
        if (Date.now() >= budget.deadlineMs || budget.attempts >= MAX_UPSTREAM_ATTEMPTS) return null;
        if (cooledAll.has(this.openRouterModelCooldownKey(model))) continue;

        budget.attempts++;
        const attempt = await this.callChatEndpoint(
          'openrouter',
          apiKey,
          model,
          [
            { role: 'system', content: req.systemPrompt },
            { role: 'user', content: req.userPrompt },
          ],
          req.temperature ?? 0.3,
          req.maxTokens ?? 1400,
        );

        if (attempt.ok) {
          this.openRouterCursor = (idx + 1) % totalKeys;
          const validated = await this.tryValidateOrRepair(
            'openrouter',
            apiKey,
            model,
            slot,
            attempt.content,
            req,
          );
          if (validated) return validated;
          continue;
        }

        if (attempt.status === 401 || attempt.status === 403) {
          const k = this.openRouterKeyCooldownKey(slot);
          cooledAll.add(k);
          await this.markCooldown(k, 'DISABLED', 86_400);
          keyExhausted = true;
          break;
        }

        if (attempt.status === 402) {
          const k = this.openRouterKeyCooldownKey(slot);
          cooledAll.add(k);
          await this.markCooldown(k, 'COOLDOWN_DAILY', secondsUntilNextUtcDay());
          keyExhausted = true;
          break;
        }

        if (attempt.status === 429) {
          const isUpstreamModelLimit = /upstream|temporarily rate-limited|provider returned error/i.test(
            attempt.bodyText,
          );
          if (isUpstreamModelLimit) {
            const mk = this.openRouterModelCooldownKey(model);
            cooledAll.add(mk);
            await this.markCooldown(mk, 'COOLDOWN_MODEL', 45);
            continue;
          }
          const isDaily = /daily|rpd|per day/i.test(attempt.bodyText);
          const ttl = isDaily ? secondsUntilNextUtcDay() : attempt.retryAfterSeconds;
          const k = this.openRouterKeyCooldownKey(slot);
          cooledAll.add(k);
          await this.markCooldown(k, isDaily ? 'COOLDOWN_DAILY' : 'COOLDOWN_MINUTE', ttl);
          keyExhausted = true;
          break;
        }

        const mk = this.openRouterModelCooldownKey(model);
        cooledAll.add(mk);
        await this.markCooldown(mk, 'COOLDOWN_MODEL', 90);
      }

      if (keyExhausted) {
        continue;
      }
    }

    return null;
  }

  private async tryGroqPool<T>(
    req: AiCompletionRequest<T>,
    budget: { deadlineMs: number; attempts: number },
  ): Promise<AiCompletionResult<T> | null> {
    const keys = this.env.groqKeys;
    if (keys.length === 0) return null;

    const cooled = await this.getAllCooledKeys();

    for (let idx = 0; idx < keys.length; idx++) {
      if (Date.now() >= budget.deadlineMs || budget.attempts >= MAX_UPSTREAM_ATTEMPTS) return null;
      const slot = idx + 1;
      const apiKey = keys[idx];
      if (!apiKey) continue;

      for (const model of this.env.groqModels) {
        if (Date.now() >= budget.deadlineMs || budget.attempts >= MAX_UPSTREAM_ATTEMPTS) return null;
        const cdKey = this.groqSlotCooldownKey(slot, model);
        if (cooled.has(cdKey)) continue;

        budget.attempts++;
        const attempt = await this.callChatEndpoint(
          'groq',
          apiKey,
          model,
          [
            { role: 'system', content: req.systemPrompt },
            { role: 'user', content: req.userPrompt },
          ],
          req.temperature ?? 0.2,
          req.maxTokens ?? 1400,
        );

        if (attempt.ok) {
          const validated = await this.tryValidateOrRepair(
            'groq',
            apiKey,
            model,
            slot,
            attempt.content,
            req,
          );
          if (validated) return validated;
          continue;
        }

        if (attempt.status === 401 || attempt.status === 403) {
          await Promise.all(
            this.env.groqModels.map((m) => {
              const k = this.groqSlotCooldownKey(slot, m);
              cooled.add(k);
              return this.markCooldown(k, 'DISABLED', 86_400);
            }),
          );
          break;
        }

        if (attempt.status === 402) {
          cooled.add(cdKey);
          await this.markCooldown(cdKey, 'COOLDOWN_DAILY', secondsUntilNextUtcDay());
          continue;
        }
        const isDaily = attempt.status === 429 && /daily|rpd|per day/i.test(attempt.bodyText);
        const ttl = isDaily
          ? secondsUntilNextUtcDay()
          : attempt.status === 429
            ? attempt.retryAfterSeconds
            : 60;
        cooled.add(cdKey);
        await this.markCooldown(cdKey, isDaily ? 'COOLDOWN_DAILY' : 'COOLDOWN_SLOT', ttl);
      }
    }

    return null;
  }

  async completeJson<T>(req: AiCompletionRequest<T>): Promise<AiCompletionResult<T>> {
    const order: Array<'openrouter' | 'groq'> =
      req.routePolicy === 'GROQ_FIRST' ? ['groq', 'openrouter'] : ['openrouter', 'groq'];
    const budget = { deadlineMs: Date.now() + MAX_TOTAL_DEADLINE_MS, attempts: 0 };

    for (const provider of order) {
      const result =
        provider === 'openrouter'
          ? await this.tryOpenRouterPool(req, budget)
          : await this.tryGroqPool(req, budget);
      if (result) {
        return result;
      }
    }

    throw new AppError(
      503,
      'AI_PROVIDERS_UNAVAILABLE',
      'All free AI provider slots are currently busy or in cooldown',
    );
  }
}
