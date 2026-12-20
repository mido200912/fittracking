import { z } from 'zod';

const uuidId = z.string().trim().min(4).max(80);
const utcMs = z.number().int().min(0);
const nullableUtcMs = utcMs.nullable().optional();

export const syncProfileItemSchema = z.object({
  _id: uuidId.optional(),
  name: z.string().max(80).default(''),
  gender: z.enum(['MALE', 'FEMALE']).default('MALE'),
  birthYear: z.number().int().min(1920).max(2020).default(1998),
  heightCm: z.number().min(100).max(250).default(175),
  weightKg: z.number().min(30).max(300).default(75),
  activityLevel: z.enum(['SEDENTARY', 'LIGHT', 'MODERATE', 'ACTIVE', 'ATHLETE']).default('MODERATE'),
  goal: z.enum(['CUT', 'MAINTAIN', 'BULK']).default('MAINTAIN'),
  splitPreference: z.enum(['AUTO', 'FULL_BODY', 'UPPER_LOWER', 'PPL', 'BRO_SPLIT']).default('AUTO'),
  equipment: z.array(z.string().max(40)).max(20).default([]),
  injuries: z.array(z.string().max(30)).max(15).default([]),
  allergies: z.array(z.string().max(30)).max(15).default([]),
  dietType: z.enum(['BALANCED', 'HIGH_PROTEIN', 'LOW_CARB', 'KETO', 'VEGETARIAN', 'BUDGET_EGYPT']).default('BALANCED'),
  dailyCalories: z.number().min(1000).max(8000).default(2200),
  dailyProteinG: z.number().min(30).max(500).default(150),
  dailyCarbsG: z.number().min(0).max(1000).default(220),
  dailyFatG: z.number().min(10).max(300).default(65),
  dailyWaterMl: z.number().min(500).max(10000).default(2600),
  waterReminder: z
    .object({
      enabled: z.boolean().default(true),
      startTime: z.string().regex(/^\d{2}:\d{2}$/).default('08:00'),
      endTime: z.string().regex(/^\d{2}:\d{2}$/).default('22:00'),
      intervalMin: z.number().int().min(30).max(360).default(120),
    })
    .optional(),
  language: z.enum(['ar', 'en']).default('ar'),
  updatedAt: utcMs,
});

const baseSyncedSchema = z.object({
  _id: uuidId,
  createdAt: utcMs.optional(),
  updatedAt: utcMs,
  deletedAt: nullableUtcMs,
});

export const syncPushSchema = z.object({
  profile: syncProfileItemSchema.optional(),
  playlists: z
    .array(
      baseSyncedSchema.extend({
        type: z.enum(['WORKOUT', 'MEAL_PLAN', 'RESTAURANT']),
        programGroupId: uuidId.nullable().optional(),
        dayIndex: z.number().int().min(1).max(7).nullable().optional(),
        title: z.string().min(1).max(140),
        description: z.string().max(500).default(''),
        source: z.enum(['AI', 'MANUAL', 'IMPORTED']).default('MANUAL'),
        metadata: z.record(z.string(), z.unknown()).default({}),
      }),
    )
    .max(200)
    .default([]),
  playlistItems: z
    .array(
      baseSyncedSchema.extend({
        playlistId: uuidId,
        position: z.number().int().min(0),
        itemType: z.enum(['EXERCISE', 'MEAL', 'RESTAURANT']),
        exerciseId: z.string().max(120).nullable().optional(),
        title: z.string().min(1).max(140),
        payload: z.record(z.string(), z.unknown()).default({}),
      }),
    )
    .max(500)
    .default([]),
  foodItems: z
    .array(
      baseSyncedSchema.extend({
        barcode: z.string().max(40).nullable().optional(),
        nameEn: z.string().min(1).max(140),
        nameAr: z.string().min(1).max(140),
        servingSizeG: z.number().min(1).max(5000).default(100),
        caloriesPer100g: z.number().min(0).max(1000),
        proteinPer100g: z.number().min(0).max(100),
        carbsPer100g: z.number().min(0).max(100),
        fatPer100g: z.number().min(0).max(100),
      }),
    )
    .max(200)
    .default([]),
  foodLogs: z
    .array(
      baseSyncedSchema.extend({
        logDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
        mealSlot: z.enum(['BREAKFAST', 'LUNCH', 'DINNER', 'SNACK']),
        foodName: z.string().min(1).max(140),
        foodItemId: uuidId.nullable().optional(),
        grams: z.number().min(1).max(5000),
        calories: z.number().min(0).max(5000),
        proteinG: z.number().min(0).max(400),
        carbsG: z.number().min(0).max(600),
        fatG: z.number().min(0).max(300),
        isAiEstimated: z.boolean().default(false),
      }),
    )
    .max(300)
    .default([]),
  waterLogs: z
    .array(
      baseSyncedSchema.extend({
        logDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
        amountMl: z.number().int().min(10).max(5000),
        loggedAt: utcMs,
      }),
    )
    .max(300)
    .default([]),
  bodyMetricsLogs: z
    .array(
      baseSyncedSchema.extend({
        logDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
        weightKg: z.number().min(25).max(350),
        waistCm: z.number().min(30).max(250).nullable().optional(),
        chestCm: z.number().min(40).max(250).nullable().optional(),
        armCm: z.number().min(15).max(100).nullable().optional(),
      }),
    )
    .max(200)
    .default([]),
  workoutSessions: z
    .array(
      baseSyncedSchema.extend({
        playlistId: uuidId.nullable().optional(),
        startedAt: utcMs,
        endedAt: utcMs.nullable().optional(),
        totalVolumeKg: z.number().min(0).default(0),
        notes: z.string().max(400).default(''),
      }),
    )
    .max(200)
    .default([]),
  workoutSetLogs: z
    .array(
      baseSyncedSchema.extend({
        sessionId: uuidId,
        exerciseId: z.string().min(1).max(120),
        setNumber: z.number().int().min(1).max(30),
        weightKg: z.number().min(0).max(1000),
        reps: z.number().int().min(0).max(500),
        completed: z.boolean().default(true),
      }),
    )
    .max(500)
    .default([]),
  scheduleRules: z
    .array(
      baseSyncedSchema.extend({
        eventType: z.enum(['WORKOUT', 'MEAL']),
        title: z.string().min(1).max(140),
        playlistId: uuidId.nullable().optional(),
        playlistItemId: uuidId.nullable().optional(),
        mealSlot: z.enum(['BREAKFAST', 'LUNCH', 'DINNER', 'SNACK']).nullable().optional(),
        macroSnapshot: z.record(z.string(), z.unknown()).nullable().optional(),
        startDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
        scheduledTime: z.string().regex(/^\d{2}:\d{2}$/),
        recurrenceDaysMask: z.number().int().min(0).max(127).default(0),
        reminderEnabled: z.boolean().default(true),
      }),
    )
    .max(200)
    .default([]),
  scheduleOccurrences: z
    .array(
      baseSyncedSchema.extend({
        ruleId: uuidId,
        occurrenceDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
        status: z.enum(['PENDING', 'COMPLETED', 'SKIPPED']).default('PENDING'),
        rescheduledTime: z.string().regex(/^\d{2}:\d{2}$/).nullable().optional(),
        linkedLogId: uuidId.nullable().optional(),
      }),
    )
    .max(400)
    .default([]),
});

export const syncPullQuerySchema = z.object({
  since: z.coerce.number().int().min(0).default(0),
});
