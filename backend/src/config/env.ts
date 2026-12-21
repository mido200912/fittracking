import dotenv from 'dotenv';
import { z } from 'zod';

dotenv.config();

const DEFAULT_OPENROUTER_MODELS = [
  'google/gemma-4-31b-it:free',
  'google/gemma-4-26b-a4b-it:free',
  'nvidia/nemotron-3.5-lightning:free',
  'z-ai/glm-5.3:free',
  'prime-intellect/intellect-4:free',
  'openrouter/free',
];

const DEFAULT_GROQ_MODELS = [
  'qwen/qwen3.8-27b',
  'openai/gpt-oss-120b',
  'openai/gpt-oss-20b',
];

function splitCsv(value?: string): string[] {
  if (!value) return [];
  return value
    .split(',')
    .map((s) => s.trim())
    .filter((s) => s.length > 0);
}

const rawEnvSchema = z.object({
  NODE_ENV: z.enum(['development', 'production', 'test']).default('development'),
  PORT: z.coerce.number().int().min(1).max(65535).default(4000),
  APP_BASE_URL: z.string().url().default('http://localhost:4000'),
  MONGODB_URI: z.string().min(1).default('mongodb://127.0.0.1:27017/fittrack_ai'),
  JWT_ACCESS_SECRET: z.string().min(32, 'JWT_ACCESS_SECRET must be at least 32 characters'),
  JWT_REFRESH_SECRET: z.string().min(32, 'JWT_REFRESH_SECRET must be at least 32 characters'),
  CORS_ORIGINS: z.string().default('*'),

  OPENROUTER_API_KEYS: z.string().optional(),
  OPENROUTER_API_KEY_1: z.string().optional(),
  OPENROUTER_API_KEY_2: z.string().optional(),
  OPENROUTER_API_KEY_3: z.string().optional(),
  OPENROUTER_API_KEY_4: z.string().optional(),
  OPENROUTER_API_KEY_5: z.string().optional(),
  OPENROUTER_FREE_MODELS: z.string().optional(),

  GROQ_API_KEYS: z.string().optional(),
  GROQ_API_KEY_1: z.string().optional(),
  GROQ_API_KEY_2: z.string().optional(),
  GROQ_MODELS: z.string().optional(),

  UPSTASH_REDIS_REST_URL: z.string().optional(),
  UPSTASH_REDIS_REST_TOKEN: z.string().optional(),

  USDA_API_KEY: z.string().default('DEMO_KEY'),
  GOOGLE_CLIENT_ID: z.string().optional(),
  GOOGLE_CLIENT_SECRET: z.string().optional(),
  ALLOW_GUEST_AUTH: z.enum(['true', 'false']).default('false'),
  EMAIL_PROVIDER: z.enum(['console', 'resend']).default('console'),
  RESEND_API_KEY: z.string().optional(),
  EMAIL_FROM: z.string().default('KINETIC <onboarding@resend.dev>'),

  ANDROID_APP_PACKAGE: z.string().default('com.kinetic.app'),
  ANDROID_SHA256_CERT: z.string().default(''),
});

export interface AppEnv {
  nodeEnv: 'development' | 'production' | 'test';
  port: number;
  appBaseUrl: string;
  mongodbUri: string;
  jwtAccessSecret: string;
  jwtRefreshSecret: string;
  corsOrigins: string[];
  openRouterKeys: string[];
  openRouterFreeModels: string[];
  groqKeys: string[];
  groqModels: string[];
  upstashRedisUrl?: string;
  upstashRedisToken?: string;
  usdaApiKey: string;
  googleClientId?: string;
  googleClientSecret?: string;
  allowGuestAuth: boolean;
  emailProvider: 'console' | 'resend';
  resendApiKey?: string;
  emailFrom: string;
  androidAppPackage: string;
  androidSha256Cert: string;
}

export function isAllowedFreeOpenRouterModel(slug: string): boolean {
  return slug === 'openrouter/free' || slug.endsWith(':free');
}

export function loadEnv(raw: NodeJS.ProcessEnv = process.env): AppEnv {
  const parsed = rawEnvSchema.parse(raw);

  const openRouterKeys = [
    ...splitCsv(parsed.OPENROUTER_API_KEYS),
    parsed.OPENROUTER_API_KEY_1?.trim() ?? '',
    parsed.OPENROUTER_API_KEY_2?.trim() ?? '',
    parsed.OPENROUTER_API_KEY_3?.trim() ?? '',
    parsed.OPENROUTER_API_KEY_4?.trim() ?? '',
    parsed.OPENROUTER_API_KEY_5?.trim() ?? '',
  ]
    .filter((k, idx, arr) => k.length > 0 && arr.indexOf(k) === idx)
    .slice(0, 5);

  const openRouterFreeModels = parsed.OPENROUTER_FREE_MODELS
    ? splitCsv(parsed.OPENROUTER_FREE_MODELS)
    : DEFAULT_OPENROUTER_MODELS;

  for (const model of openRouterFreeModels) {
    if (!isAllowedFreeOpenRouterModel(model)) {
      throw new Error(
        `Invalid OpenRouter model "${model}": only :free models or "openrouter/free" are permitted to prevent accidental billing`,
      );
    }
  }

  const groqKeys = [
    ...splitCsv(parsed.GROQ_API_KEYS),
    parsed.GROQ_API_KEY_1?.trim() ?? '',
    parsed.GROQ_API_KEY_2?.trim() ?? '',
  ].filter((k, idx, arr) => k.length > 0 && arr.indexOf(k) === idx);

  const groqModels = parsed.GROQ_MODELS ? splitCsv(parsed.GROQ_MODELS) : DEFAULT_GROQ_MODELS;
  const corsOrigins = splitCsv(parsed.CORS_ORIGINS);

  if (parsed.NODE_ENV === 'production') {
    if (corsOrigins.length === 0 || corsOrigins.includes('*')) {
      throw new Error('Invalid production configuration: CORS_ORIGINS must list explicit origins (not "*")');
    }
    if (parsed.EMAIL_PROVIDER === 'console') {
      throw new Error('Invalid production configuration: EMAIL_PROVIDER cannot be "console" in production');
    }
    if (parsed.EMAIL_PROVIDER === 'resend' && !parsed.RESEND_API_KEY?.trim()) {
      throw new Error('Invalid production configuration: RESEND_API_KEY is required when EMAIL_PROVIDER=resend');
    }
  }

  return {
    nodeEnv: parsed.NODE_ENV,
    port: parsed.PORT,
    appBaseUrl: parsed.APP_BASE_URL.replace(/\/$/, ''),
    mongodbUri: parsed.MONGODB_URI,
    jwtAccessSecret: parsed.JWT_ACCESS_SECRET,
    jwtRefreshSecret: parsed.JWT_REFRESH_SECRET,
    corsOrigins,
    openRouterKeys,
    openRouterFreeModels,
    groqKeys,
    groqModels,
    upstashRedisUrl: parsed.UPSTASH_REDIS_REST_URL?.trim() || undefined,
    upstashRedisToken: parsed.UPSTASH_REDIS_REST_TOKEN?.trim() || undefined,
    usdaApiKey: parsed.USDA_API_KEY,
    googleClientId: parsed.GOOGLE_CLIENT_ID?.trim() || undefined,
    googleClientSecret: parsed.GOOGLE_CLIENT_SECRET?.trim() || undefined,
    allowGuestAuth: parsed.ALLOW_GUEST_AUTH === 'true',
    emailProvider: parsed.EMAIL_PROVIDER,
    resendApiKey: parsed.RESEND_API_KEY?.trim() || undefined,
    emailFrom: parsed.EMAIL_FROM,
    androidAppPackage: parsed.ANDROID_APP_PACKAGE,
    androidSha256Cert: parsed.ANDROID_SHA256_CERT,
  };
}
