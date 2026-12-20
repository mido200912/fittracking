import { z } from 'zod';

export const INJURY_TAGS = ['KNEE', 'LOWER_BACK', 'SHOULDER', 'WRIST', 'NECK', 'ANKLE'] as const;
export const ALLERGY_TAGS = ['DAIRY', 'LACTOSE', 'GLUTEN', 'NUTS', 'PEANUTS', 'EGGS', 'SHELLFISH', 'SOY', 'FISH'] as const;

export const generateWorkoutInputSchema = z.object({
  daysPerWeek: z.number().int().min(1).max(6).default(4),
  splitPreference: z.enum(['AUTO', 'FULL_BODY', 'UPPER_LOWER', 'PPL', 'BRO_SPLIT']).default('AUTO'),
  level: z.enum(['beginner', 'intermediate', 'expert']).default('beginner'),
  equipment: z.array(z.string().trim().min(1).max(40)).max(15).default(['barbell', 'dumbbell', 'cable', 'machine', 'body only']),
  injuries: z.array(z.string().trim().toUpperCase().max(30)).max(10).default([]),
  goal: z.enum(['CUT', 'MAINTAIN', 'BULK']).default('MAINTAIN'),
  lang: z.enum(['ar', 'en']).default('ar'),
  variationSeed: z.number().int().min(0).max(5).default(0),
  saveToPlaylists: z.boolean().default(true),
});

export const generateMealPlanInputSchema = z.object({
  dailyCalories: z.number().int().min(1200).max(6000).optional(),
  dailyProteinG: z.number().int().min(40).max(400).optional(),
  mealsCount: z.number().int().min(3).max(5).default(4),
  dietType: z.enum(['BALANCED', 'HIGH_PROTEIN', 'LOW_CARB', 'KETO', 'VEGETARIAN', 'BUDGET_EGYPT']).default('BALANCED'),
  allergies: z.array(z.string().trim().toUpperCase().max(30)).max(10).default([]),
  lang: z.enum(['ar', 'en']).default('ar'),
  variationSeed: z.number().int().min(0).max(5).default(0),
  saveToPlaylists: z.boolean().default(true),
});

export const parseMealInputSchema = z.object({
  description: z.string().trim().min(2).max(300),
  lang: z.enum(['ar', 'en']).default('ar'),
});

export const swapExerciseInputSchema = z.object({
  exerciseId: z.string().trim().min(1).max(120),
  reason: z.string().trim().max(150).optional(),
  equipment: z.array(z.string().trim().max(40)).max(15).optional(),
  injuries: z.array(z.string().trim().toUpperCase().max(30)).max(10).optional(),
  lang: z.enum(['ar', 'en']).default('ar'),
});

export const swapMealInputSchema = z.object({
  mealTitle: z.string().trim().min(2).max(150),
  targetCalories: z.number().min(100).max(2500),
  targetProteinG: z.number().min(5).max(200),
  mealSlot: z.enum(['BREAKFAST', 'LUNCH', 'DINNER', 'SNACK']).default('LUNCH'),
  allergies: z.array(z.string().trim().toUpperCase().max(30)).max(10).default([]),
  lang: z.enum(['ar', 'en']).default('ar'),
});

export const discoverRestaurantsInputSchema = z.object({
  cityOrArea: z.string().trim().min(2).max(120).optional(),
  lat: z.number().min(-90).max(90).optional(),
  lon: z.number().min(-180).max(180).optional(),
  dietFilter: z.enum(['HIGH_PROTEIN', 'LOW_CAL', 'BALANCED', 'KETO', 'BUDGET']).default('HIGH_PROTEIN'),
  remainingCalories: z.number().min(100).max(4000).optional(),
  remainingProteinG: z.number().min(10).max(300).optional(),
  lang: z.enum(['ar', 'en']).default('ar'),
}).refine((d) => Boolean(d.cityOrArea) || (d.lat !== undefined && d.lon !== undefined), {
  message: 'Provide either cityOrArea or lat/lon coordinates',
});

export const coachAskInputSchema = z.object({
  question: z.string().trim().min(2).max(300),
  recentTurns: z
    .array(
      z.object({
        role: z.enum(['user', 'assistant']),
        text: z.string().trim().max(300),
      }),
    )
    .max(4)
    .default([]),
  lang: z.enum(['ar', 'en']).default('ar'),
});

export const weeklyCheckinInputSchema = z.object({
  lang: z.enum(['ar', 'en']).default('ar'),
});

export const suggestMealsInputSchema = z.object({
  query: z.string().trim().min(1).max(200).optional(),
  maxCalories: z.number().min(100).max(2500).optional(),
  minProteinG: z.number().min(0).max(200).optional(),
  mealSlot: z.enum(['BREAKFAST', 'LUNCH', 'DINNER', 'SNACK']).optional(),
  dietType: z.enum(['BALANCED', 'HIGH_PROTEIN', 'LOW_CARB', 'KETO', 'VEGETARIAN', 'BUDGET_EGYPT']).default('HIGH_PROTEIN'),
  allergies: z.array(z.string().trim().toUpperCase().max(30)).max(10).default([]),
  lang: z.enum(['ar', 'en']).default('ar'),
});

// Strict AI Output Schemas (validated by AiRouterService)
export const aiWorkoutDayOutputSchema = z.object({
  dayTitle: z.string().min(1).max(120),
  items: z
    .array(
      z.object({
        exerciseId: z.string().min(1).max(120),
        sets: z.number().int().min(1).max(10).default(3),
        repsRange: z.string().min(1).max(30).default('8-12'),
        restSeconds: z.number().int().min(20).max(300).default(90),
        notes: z.string().max(200).optional(),
      }),
    )
    .min(1)
    .max(12),
});

export const aiWorkoutProgramOutputSchema = z.object({
  programTitle: z.string().min(1).max(120),
  summary: z.string().max(400).default(''),
  days: z.array(aiWorkoutDayOutputSchema).min(1).max(6),
});

export const aiMealItemSchema = z.object({
  mealSlot: z.enum(['BREAKFAST', 'LUNCH', 'DINNER', 'SNACK']),
  title: z.string().min(1).max(120),
  scheduledTime: z.string().regex(/^\d{2}:\d{2}$/).default('12:00'),
  calories: z.number().min(50).max(2500),
  proteinG: z.number().min(0).max(200),
  carbsG: z.number().min(0).max(350),
  fatG: z.number().min(0).max(150),
  ingredients: z.array(z.string().max(120)).min(1).max(15),
  recipeSteps: z.array(z.string().max(200)).max(10).default([]),
});

export const aiMealPlanOutputSchema = z.object({
  planTitle: z.string().min(1).max(120),
  meals: z.array(aiMealItemSchema).min(1).max(6),
});

export const aiSuggestMealsOutputSchema = z.object({
  meals: z.array(aiMealItemSchema).min(1).max(6),
});

export const aiParsedMealOutputSchema = z.object({
  items: z
    .array(
      z.object({
        name: z.string().min(1).max(120),
        estimatedGrams: z.number().min(1).max(3000),
        calories: z.number().min(0).max(3500),
        proteinG: z.number().min(0).max(250),
        carbsG: z.number().min(0).max(450),
        fatG: z.number().min(0).max(200),
      }),
    )
    .min(1)
    .max(15),
  notes: z.string().max(250).optional(),
});

export const aiSwapExerciseOutputSchema = z.object({
  exerciseId: z.string().min(1).max(120),
  reason: z.string().max(250),
});

export const aiSwapMealOutputSchema = z.object({
  meal: aiMealItemSchema,
  reason: z.string().max(250),
});

export const aiRestaurantRecommendationSchema = z.object({
  name: z.string().min(1).max(120),
  area: z.string().max(150).default(''),
  recommendedOrder: z.string().min(1).max(250),
  estimatedCalories: z.number().min(100).max(2500),
  estimatedProteinG: z.number().min(5).max(200),
  priceTier: z.enum(['BUDGET', 'MODERATE', 'PREMIUM']).default('MODERATE'),
  mapsUrl: z.string().max(400).optional(),
  verifiedFromMap: z.boolean().default(false),
});

export const aiDiscoverRestaurantsOutputSchema = z.object({
  playlistTitle: z.string().min(1).max(120),
  restaurants: z.array(aiRestaurantRecommendationSchema).min(1).max(10),
});

export const aiCoachAskOutputSchema = z.object({
  summary: z.string().min(1).max(700),
  cards: z
    .array(
      z.object({
        type: z.enum(['MEAL', 'RESTAURANT', 'EXERCISE', 'TIP']),
        title: z.string().min(1).max(120),
        subtitle: z.string().max(240).default(''),
        payload: z.record(z.string(), z.unknown()).default({}),
      }),
    )
    .max(5)
    .default([]),
});

export const aiWeeklyCheckinOutputSchema = z.object({
  coachingSummary: z.string().min(1).max(600),
  recommendedCalorieDelta: z.number().min(-1500).max(1500),
  actionItems: z.array(z.string().max(180)).max(4).default([]),
});
