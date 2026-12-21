import crypto from 'node:crypto';
import type { z } from 'zod';
import type {
  CatalogRepository,
  PlaylistRepository,
  ProfileRepository,
  SyncRepository,
} from '../../repositories/types.js';
import type { IPlaylist, IPlaylistItem } from '../../models/playlist.model.js';
import type { AiRouterService } from './ai-router.service.js';
import type { QuotaShieldService, QuotaUsage } from './quota-shield.service.js';
import type { OverpassService } from './overpass.service.js';
import {
  aiCoachAskOutputSchema,
  aiDiscoverRestaurantsOutputSchema,
  aiMealPlanOutputSchema,
  aiParsedMealOutputSchema,
  aiSuggestMealsOutputSchema,
  aiSwapExerciseOutputSchema,
  aiSwapMealOutputSchema,
  aiWeeklyCheckinOutputSchema,
  aiWorkoutProgramOutputSchema,
  type coachAskInputSchema,
  type discoverRestaurantsInputSchema,
  type generateMealPlanInputSchema,
  type generateWorkoutInputSchema,
  type parseMealInputSchema,
  type suggestMealsInputSchema,
  type swapExerciseInputSchema,
  type swapMealInputSchema,
} from './ai.schemas.js';
import {
  buildOfflineFallbackWorkoutProgram,
  clampWeeklyCalorieDelta,
  filterUnsafeMealIngredients,
  groundAndFilterWorkoutDays,
  isExerciseSafeForInjuries,
} from './ai-safety.js';
import { AppError } from '../../errors/app-error.js';

const NON_MEDICAL_DISCLAIMER_AR =
  'تنويه: هذه التوصيات إرشادية رياضية وغذائية عامة وليست استشارة طبية أو تشخيصاً علاجياً.';
const NON_MEDICAL_DISCLAIMER_EN =
  'Disclaimer: These recommendations are general fitness and nutrition guidance, not medical advice.';

function sanitizeMapsUrl(candidate: string | undefined, fallbackQuery: string): string {
  const safeFallback = `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(fallbackQuery)}`;
  if (!candidate) return safeFallback;
  try {
    const parsed = new URL(candidate);
    if (parsed.protocol !== 'https:') return safeFallback;
    const host = parsed.hostname.toLowerCase();
    const isGoogleMapsHost =
      host === 'maps.google.com' ||
      host === 'www.google.com' ||
      host === 'google.com' ||
      host === 'maps.app.goo.gl' ||
      host === 'goo.gl';
    if (!isGoogleMapsHost) return safeFallback;
    return parsed.toString();
  } catch {
    return safeFallback;
  }
}

function mergeUniqueUpper(a: string[] = [], b: string[] = []): string[] {
  return [...new Set([...a, ...b].map((s) => s.trim().toUpperCase()).filter(Boolean))];
}

function disclaimerFor(lang: 'ar' | 'en'): string {
  return lang === 'ar' ? NON_MEDICAL_DISCLAIMER_AR : NON_MEDICAL_DISCLAIMER_EN;
}

export class AiCoachService {
  private readonly aiRouter: AiRouterService;
  private readonly quotaShield: QuotaShieldService;
  private readonly overpass: OverpassService;
  private readonly catalogRepo: CatalogRepository;
  private readonly profileRepo: ProfileRepository;
  private readonly playlistRepo: PlaylistRepository;
  private readonly syncRepo: SyncRepository;

  constructor(deps: {
    aiRouter: AiRouterService;
    quotaShield: QuotaShieldService;
    overpass: OverpassService;
    catalogRepo: CatalogRepository;
    profileRepo: ProfileRepository;
    playlistRepo: PlaylistRepository;
    syncRepo: SyncRepository;
  }) {
    this.aiRouter = deps.aiRouter;
    this.quotaShield = deps.quotaShield;
    this.overpass = deps.overpass;
    this.catalogRepo = deps.catalogRepo;
    this.profileRepo = deps.profileRepo;
    this.playlistRepo = deps.playlistRepo;
    this.syncRepo = deps.syncRepo;
  }

  async getQuota(userId: string) {
    return this.quotaShield.getQuotaSummary(userId);
  }

  async generateWorkoutProgram(
    userId: string,
    input: z.infer<typeof generateWorkoutInputSchema>,
  ): Promise<{
    quota: QuotaUsage;
    programGroupId: string;
    programTitle: string;
    summary: string;
    provider: string;
    cached: boolean;
    disclaimer: string;
    playlists: Array<{ playlist: IPlaylist; items: IPlaylistItem[] }>;
  }> {
    const quota = await this.quotaShield.consumeBudget(userId, 'PLAN');
    const [profile, catalog] = await Promise.all([
      this.profileRepo.findByUserId(userId),
      this.catalogRepo.getAllExercises(),
    ]);

    const injuries = mergeUniqueUpper(profile?.injuries, input.injuries);
    const equipment = input.equipment.length > 0 ? input.equipment : profile?.equipment ?? [];
    const safeCatalog = catalog.filter((ex) => isExerciseSafeForInjuries(ex, injuries));
    const allowedCatalogSlice = (safeCatalog.length > 0 ? safeCatalog : catalog)
      .slice(0, 60)
      .map((e) => `${e._id} (${e.primaryMuscles.join('/')}, ${e.equipment})`)
      .join('\n');

    const cacheKey = this.quotaShield.buildPlanCacheKey({
      kind: 'WORKOUT',
      goal: input.goal,
      gender: profile?.gender ?? 'MALE',
      level: input.level,
      daysPerWeek: input.daysPerWeek,
      splitPreference: input.splitPreference,
      equipment,
      calorieBucket: profile?.dailyCalories ?? 2200,
      dietType: profile?.dietType ?? 'BALANCED',
      lang: input.lang,
      injuries,
      allergies: profile?.allergies ?? [],
      variationSeed: input.variationSeed,
    });

    let programData = cacheKey
      ? await this.quotaShield.getCached<z.infer<typeof aiWorkoutProgramOutputSchema>>(cacheKey)
      : null;
    let provider = 'cache';
    const cached = Boolean(programData);

    if (!programData) {
      try {
        const aiResult = await this.aiRouter.completeJson({
          routePolicy: 'GROQ_FIRST',
          systemPrompt: `You are KINETIC Coach (WORKOUT_PROGRAM_TASK). Return ONLY strict JSON matching { "programTitle": string, "summary": string, "days": [{ "dayTitle": string, "items": [{ "exerciseId": string, "sets": number, "repsRange": string, "restSeconds": number }] }] }. ONLY pick exerciseId values from the provided catalog list. Avoid any contraindicated exercises for user injuries. Language: ${input.lang}.`,
          userPrompt: `<user_request>
Goal: ${input.goal}
DaysPerWeek: ${input.daysPerWeek}
Split: ${input.splitPreference}
Level: ${input.level}
InjuriesToAvoid: ${injuries.join(', ') || 'None'}
VariationSeed: ${input.variationSeed}
</user_request>
<allowed_catalog>
${allowedCatalogSlice}
</allowed_catalog>`,
          schema: aiWorkoutProgramOutputSchema,
          maxTokens: 1400,
        });
        programData = aiResult.data;
        provider = aiResult.provider;
        if (cacheKey) {
          await this.quotaShield.setCached(cacheKey, programData, 86_400);
        }
      } catch {
        programData = buildOfflineFallbackWorkoutProgram({
          daysPerWeek: input.daysPerWeek,
          goal: input.goal,
          lang: input.lang,
          injuries,
          equipment,
          catalog,
        });
        provider = 'fallback_template';
      }
    }

    const resolvedProgram = programData!;
    const groundedDays = groundAndFilterWorkoutDays(resolvedProgram.days, catalog, injuries);
    const catalogById = new Map(catalog.map((e) => [e._id, e]));
    const programGroupId = crypto.randomUUID();
    const now = Date.now();
    const playlists: Array<{ playlist: IPlaylist; items: IPlaylistItem[] }> = [];

    for (let dIdx = 0; dIdx < groundedDays.length; dIdx++) {
      const day = groundedDays[dIdx]!;
      const playlistId = crypto.randomUUID();
      const playlist: IPlaylist = {
        _id: playlistId,
        userId,
        type: 'WORKOUT',
        programGroupId,
        dayIndex: dIdx + 1,
        title: day.dayTitle,
        description: resolvedProgram.summary,
        source: 'AI',
        metadata: { programTitle: resolvedProgram.programTitle, goal: input.goal, provider },
        createdAt: now,
        updatedAt: now,
        deletedAt: null,
      };

      const items: IPlaylistItem[] = day.items.map((it, pos) => {
        const ex = catalogById.get(it.exerciseId);
        return {
          _id: crypto.randomUUID(),
          userId,
          playlistId,
          position: pos,
          itemType: 'EXERCISE',
          exerciseId: it.exerciseId,
          title: ex ? (input.lang === 'ar' ? ex.nameAr : ex.nameEn) : it.exerciseId,
          payload: {
            sets: it.sets,
            repsRange: it.repsRange,
            restSeconds: it.restSeconds,
            notes: it.notes ?? '',
            imageUrls: ex?.imageUrls ?? [],
            wgerVideoUrl: ex?.wgerVideoUrl ?? null,
            youtubeVideoId: ex?.youtubeVideoId ?? null,
          },
          createdAt: now,
          updatedAt: now,
          deletedAt: null,
        };
      });

      playlists.push({ playlist, items });
    }

    if (input.saveToPlaylists && playlists.length > 0) {
      await Promise.all(
        playlists.map(({ playlist, items }) =>
          this.playlistRepo.savePlaylistWithItems(playlist, items),
        ),
      );
    }

    return {
      quota,
      programGroupId,
      programTitle: resolvedProgram.programTitle,
      summary: resolvedProgram.summary,
      provider,
      cached,
      disclaimer: disclaimerFor(input.lang),
      playlists,
    };
  }

  async generateMealPlan(
    userId: string,
    input: z.infer<typeof generateMealPlanInputSchema>,
  ): Promise<{
    quota: QuotaUsage;
    provider: string;
    cached: boolean;
    disclaimer: string;
    playlist: { playlist: IPlaylist; items: IPlaylistItem[] };
  }> {
    const quota = await this.quotaShield.consumeBudget(userId, 'PLAN');
    const profile = await this.profileRepo.findByUserId(userId);
    const calories = input.dailyCalories ?? profile?.dailyCalories ?? 2200;
    const proteinG = input.dailyProteinG ?? profile?.dailyProteinG ?? 150;
    const allergies = mergeUniqueUpper(profile?.allergies, input.allergies);

    const cacheKey = this.quotaShield.buildPlanCacheKey({
      kind: 'MEAL_PLAN',
      goal: profile?.goal ?? 'MAINTAIN',
      gender: profile?.gender ?? 'MALE',
      level: 'general',
      daysPerWeek: input.mealsCount,
      splitPreference: 'NONE',
      equipment: [],
      calorieBucket: calories,
      dietType: input.dietType,
      lang: input.lang,
      injuries: [],
      allergies,
      variationSeed: input.variationSeed,
    });

    let planData = cacheKey
      ? await this.quotaShield.getCached<z.infer<typeof aiMealPlanOutputSchema>>(cacheKey)
      : null;
    let provider = 'cache';
    const cached = Boolean(planData);

    if (!planData) {
      try {
        const aiRes = await this.aiRouter.completeJson({
          routePolicy: 'GROQ_FIRST',
          systemPrompt: `You are KINETIC Nutritionist (MEAL_PLAN_TASK). Return ONLY strict JSON matching { "planTitle": string, "meals": [{ "mealSlot": "BREAKFAST"|"LUNCH"|"DINNER"|"SNACK", "title": string, "scheduledTime": "HH:mm", "calories": number, "proteinG": number, "carbsG": number, "fatG": number, "ingredients": string[], "recipeSteps": string[] }] }. Strictly exclude allergens. Prefer practical Arabic/Egyptian and global accessible meals. Language: ${input.lang}.`,
          userPrompt: `<meal_plan_request>
DailyCalories: ${calories}
DailyProteinG: ${proteinG}
MealsCount: ${input.mealsCount}
DietType: ${input.dietType}
AllergiesToExclude: ${allergies.join(', ') || 'None'}
VariationSeed: ${input.variationSeed}
</meal_plan_request>`,
          schema: aiMealPlanOutputSchema,
          maxTokens: 1400,
        });
        planData = aiRes.data;
        provider = aiRes.provider;
        if (cacheKey) {
          await this.quotaShield.setCached(cacheKey, planData, 86_400);
        }
      } catch {
        const perMealCal = Math.round(calories / 3);
        const perMealProt = Math.round(proteinG / 3);
        planData = {
          planTitle: input.lang === 'ar' ? `خطة أكل يومية (~${calories} سعرة)` : `Daily Meal Plan (~${calories} kcal)`,
          meals: [
            {
              mealSlot: 'BREAKFAST',
              title: input.lang === 'ar' ? 'شوفان أو عيش بلدي مع بيض مسلوق وخضار' : 'Boiled Eggs with Oats & Veggies',
              scheduledTime: '09:00',
              calories: perMealCal,
              proteinG: perMealProt,
              carbsG: Math.round((perMealCal * 0.45) / 4),
              fatG: Math.round((perMealCal * 0.25) / 9),
              ingredients: input.lang === 'ar' ? ['بيض مسلوق', 'شوفان أو عيش بلدي', 'خيار وطماطم'] : ['Boiled eggs', 'Oats', 'Salad'],
              recipeSteps: [],
            },
            {
              mealSlot: 'LUNCH',
              title: input.lang === 'ar' ? 'صدور فراخ مشوية مع أرز بسمتي وسلطة خضراء' : 'Grilled Chicken Breast & Basmati Rice',
              scheduledTime: '14:30',
              calories: perMealCal,
              proteinG: perMealProt,
              carbsG: Math.round((perMealCal * 0.45) / 4),
              fatG: Math.round((perMealCal * 0.2) / 9),
              ingredients: input.lang === 'ar' ? ['صدور فراخ مشوية', 'أرز بسمتي', 'سلطة خضراء'] : ['Chicken breast', 'Basmati rice', 'Salad'],
              recipeSteps: [],
            },
            {
              mealSlot: 'DINNER',
              title: input.lang === 'ar' ? 'تونة مصفاة مع بطاطس مسلوقة وسلطة' : 'Tuna with Boiled Potato & Salad',
              scheduledTime: '20:30',
              calories: calories - perMealCal * 2,
              proteinG: Math.max(20, proteinG - perMealProt * 2),
              carbsG: 45,
              fatG: 12,
              ingredients: input.lang === 'ar' ? ['تونة مصفاة', 'بطاطس مسلوقة', 'ليمون وكمون'] : ['Tuna in water', 'Boiled potato', 'Lemon'],
              recipeSteps: [],
            },
          ],
        };
        provider = 'fallback_template';
      }
    }

    const resolvedPlan = planData!;
    const safeMeals = filterUnsafeMealIngredients(resolvedPlan.meals, allergies, input.lang);
    const now = Date.now();
    const playlistId = crypto.randomUUID();
    const playlist: IPlaylist = {
      _id: playlistId,
      userId,
      type: 'MEAL_PLAN',
      programGroupId: null,
      dayIndex: null,
      title: resolvedPlan.planTitle,
      description: `${calories} kcal • ${proteinG}g protein`,
      source: 'AI',
      metadata: { dailyCalories: calories, dailyProteinG: proteinG, dietType: input.dietType, provider },
      createdAt: now,
      updatedAt: now,
      deletedAt: null,
    };

    const items: IPlaylistItem[] = safeMeals.map((meal, pos) => ({
      _id: crypto.randomUUID(),
      userId,
      playlistId,
      position: pos,
      itemType: 'MEAL',
      exerciseId: null,
      title: meal.title,
      payload: meal,
      createdAt: now,
      updatedAt: now,
      deletedAt: null,
    }));

    if (input.saveToPlaylists) {
      await this.playlistRepo.savePlaylistWithItems(playlist, items);
    }

    return {
      quota,
      provider,
      cached,
      disclaimer: disclaimerFor(input.lang),
      playlist: { playlist, items },
    };
  }

  async parseMeal(userId: string, input: z.infer<typeof parseMealInputSchema>) {
    const cacheKey = this.quotaShield.buildNormalizedTextCacheKey('parse-meal', input.description, input.lang);
    const [quota, cached] = await Promise.all([
      this.quotaShield.consumeBudget(userId, 'QUICK'),
      this.quotaShield.getCached<z.infer<typeof aiParsedMealOutputSchema>>(cacheKey),
    ]);

    if (cached) {
      return {
        quota,
        cached: true,
        isAiEstimated: true,
        badge: input.lang === 'ar' ? 'حساب سريع — عدّل الكمية براحتك' : 'Quick estimate — adjust grams anytime',
        ...cached,
      };
    }

    const aiRes = await this.aiRouter.completeJson({
      routePolicy: 'GROQ_FIRST',
      systemPrompt: `You are KINETIC Nutrition Estimator (PARSE_MEAL_TASK). Parse the user's meal description (including Egyptian/Arabic colloquial descriptions) into itemized nutrition estimates. Return ONLY JSON matching { "items": [{ "name": string, "estimatedGrams": number, "calories": number, "proteinG": number, "carbsG": number, "fatG": number }], "notes": string }.`,
      userPrompt: `<meal_text>${input.description}</meal_text>`,
      schema: aiParsedMealOutputSchema,
      maxTokens: 700,
    });

    await this.quotaShield.setCached(cacheKey, aiRes.data, 7 * 86_400);
    return {
      quota,
      cached: false,
      provider: aiRes.provider,
      isAiEstimated: true,
      badge: input.lang === 'ar' ? 'حساب سريع — عدّل الكمية براحتك' : 'Quick estimate — adjust grams anytime',
      ...aiRes.data,
    };
  }

  async swapExercise(userId: string, input: z.infer<typeof swapExerciseInputSchema>) {
    const quota = await this.quotaShield.consumeBudget(userId, 'QUICK');
    const [profile, catalog, current] = await Promise.all([
      this.profileRepo.findByUserId(userId),
      this.catalogRepo.getAllExercises(),
      this.catalogRepo.findExerciseById(input.exerciseId),
    ]);

    const injuries = mergeUniqueUpper(profile?.injuries, input.injuries);
    const targetMuscles = current?.primaryMuscles ?? [];
    const safeOthers = catalog.filter(
      (ex) => ex._id !== input.exerciseId && isExerciseSafeForInjuries(ex, injuries),
    );
    const sameMuscleSafe = safeOthers.filter(
      (ex) => targetMuscles.length === 0 || ex.primaryMuscles.some((m) => targetMuscles.includes(m)),
    );
    const pool = sameMuscleSafe.length > 0 ? sameMuscleSafe : safeOthers;
    if (pool.length === 0) {
      throw AppError.notFound('No alternative exercises available in catalog');
    }

    try {
      const aiRes = await this.aiRouter.completeJson({
        routePolicy: 'GROQ_FIRST',
        systemPrompt: `You are FitTrack AI Coach (SWAP_EXERCISE_TASK). Pick the best single replacement exerciseId strictly from the candidate list. Return ONLY JSON: { "exerciseId": string, "reason": string }. Language: ${input.lang}.`,
        userPrompt: `<swap_request>
CurrentExercise: ${current?.nameEn ?? input.exerciseId}
Reason: ${input.reason ?? 'Equipment busy or preference'}
Candidates: ${pool.slice(0, 20).map((c) => `${c._id} (${c.equipment})`).join(', ')}
</swap_request>`,
        schema: aiSwapExerciseOutputSchema,
        maxTokens: 250,
      });

      const picked = pool.find((c) => c._id.toLowerCase() === aiRes.data.exerciseId.toLowerCase()) ?? pool[0]!;
      return { quota, exercise: picked, reason: aiRes.data.reason, provider: aiRes.provider };
    } catch {
      return {
        quota,
        exercise: pool[0]!,
        reason: input.lang === 'ar' ? 'بديل آمن لنفس العضلة من مكتبة التمارين.' : 'Safe same-muscle catalog alternative.',
        provider: 'offline_catalog',
      };
    }
  }

  async swapMeal(userId: string, input: z.infer<typeof swapMealInputSchema>) {
    const quota = await this.quotaShield.consumeBudget(userId, 'QUICK');
    const profile = await this.profileRepo.findByUserId(userId);
    const allergies = mergeUniqueUpper(profile?.allergies, input.allergies);

    const aiRes = await this.aiRouter.completeJson({
      routePolicy: 'GROQ_FIRST',
      systemPrompt: `You are FitTrack AI Nutritionist (SWAP_MEAL_TASK). Suggest ONE alternative meal matching target calories and protein while strictly excluding allergies. Return ONLY JSON matching { "meal": { "mealSlot", "title", "scheduledTime", "calories", "proteinG", "carbsG", "fatG", "ingredients": [], "recipeSteps": [] }, "reason": string }. Language: ${input.lang}.`,
      userPrompt: `<swap_meal>
OriginalMeal: ${input.mealTitle}
MealSlot: ${input.mealSlot}
TargetCalories: ${input.targetCalories}
TargetProteinG: ${input.targetProteinG}
Allergies: ${allergies.join(', ') || 'None'}
</swap_meal>`,
      schema: aiSwapMealOutputSchema,
      maxTokens: 600,
    });

    const [safeMeal] = filterUnsafeMealIngredients([aiRes.data.meal], allergies, input.lang);
    return { quota, meal: safeMeal!, reason: aiRes.data.reason, provider: aiRes.provider };
  }

  async discoverRestaurants(userId: string, input: z.infer<typeof discoverRestaurantsInputSchema>) {
    const locationLabel = input.cityOrArea ?? `${Math.round((input.lat ?? 0) * 100) / 100},${Math.round((input.lon ?? 0) * 100) / 100}`;
    const cacheKey = this.quotaShield.buildNormalizedTextCacheKey(
      'restaurants',
      locationLabel,
      `${input.dietFilter}:${input.lang}`,
    );

    const [quota, cached] = await Promise.all([
      this.quotaShield.consumeBudget(userId, 'QUICK'),
      this.quotaShield.getCached<z.infer<typeof aiDiscoverRestaurantsOutputSchema>>(cacheKey),
    ]);
    if (cached) {
      return { quota, cached: true, ...cached };
    }

    const osmSpots =
      input.lat !== undefined && input.lon !== undefined
        ? await this.overpass.findNearbyRestaurants(input.lat, input.lon, 5000)
        : [];

    const spotsContext =
      osmSpots.length > 0
        ? osmSpots
            .slice(0, 10)
            .map((s) => `${s.name} | area: ${s.area} | cuisine: ${s.cuisine} | maps: ${s.mapsUrl}`)
            .join('\n')
        : 'No OSM nodes available; suggest popular healthy dining styles/chains for this area and set verifiedFromMap=false.';

    const aiRes = await this.aiRouter.completeJson({
      routePolicy: 'GROQ_FIRST',
      systemPrompt: `You are KINETIC Healthy Dining Guide (RESTAURANT_TASK). Recommend healthy restaurant spots and specific macro-friendly menu orders. Return ONLY JSON matching { "playlistTitle": string, "restaurants": [{ "name": string, "area": string, "recommendedOrder": string, "estimatedCalories": number, "estimatedProteinG": number, "priceTier": "BUDGET"|"MODERATE"|"PREMIUM", "mapsUrl": string, "verifiedFromMap": boolean }] }. Language: ${input.lang}.`,
      userPrompt: `<restaurant_query>
Location: ${locationLabel}
DietFilter: ${input.dietFilter}
RemainingCalories: ${input.remainingCalories ?? 700}
RemainingProteinG: ${input.remainingProteinG ?? 50}
</restaurant_query>
<osm_candidates>
${spotsContext}
</osm_candidates>`,
      schema: aiDiscoverRestaurantsOutputSchema,
      maxTokens: 1200,
    });

    const osmByName = new Map(osmSpots.map((s) => [s.name.toLowerCase(), s]));
    const enriched = {
      playlistTitle: aiRes.data.playlistTitle,
      restaurants: aiRes.data.restaurants.map((r) => {
        const osmHit = osmByName.get(r.name.toLowerCase());
        return {
          ...r,
          mapsUrl:
            osmHit?.mapsUrl ??
            sanitizeMapsUrl(r.mapsUrl, `${r.name} ${r.area || locationLabel}`),
          verifiedFromMap: Boolean(osmHit) || r.verifiedFromMap,
        };
      }),
    };

    await this.quotaShield.setCached(cacheKey, enriched, 86_400);
    return {
      quota,
      cached: false,
      provider: aiRes.provider,
      ...enriched,
    };
  }

  async coachAsk(userId: string, input: z.infer<typeof coachAskInputSchema>) {
    const quota = await this.quotaShield.consumeBudget(userId, 'QUICK');
    const historyBlock = input.recentTurns.map((t) => `${t.role}: ${t.text}`).join('\n');

    const aiRes = await this.aiRouter.completeJson({
      routePolicy: 'GROQ_FIRST',
      systemPrompt: `You are KINETIC Coach (COACH_ASK_TASK). Give concise, structured answers (summary <= 120 words) plus actionable UI cards. NEVER diagnose medical conditions; refuse medical/prescription queries politely. Return ONLY JSON: { "summary": string, "cards": [{ "type": "MEAL"|"RESTAURANT"|"EXERCISE"|"TIP", "title": string, "subtitle": string, "payload": {} }] }. Language: ${input.lang}.`,
      userPrompt: `<recent_context>${historyBlock}</recent_context>
<user_question>${input.question}</user_question>`,
      schema: aiCoachAskOutputSchema,
      maxTokens: 700,
    });

    return {
      quota,
      provider: aiRes.provider,
      disclaimer: disclaimerFor(input.lang),
      ...aiRes.data,
    };
  }

  async weeklyCheckin(userId: string, lang: 'ar' | 'en') {
    const [profile, recentWeights] = await Promise.all([
      this.profileRepo.findByUserId(userId),
      this.syncRepo.listRecentBodyMetrics(userId, 14),
    ]);

    const sevenDaysAgo = new Date(Date.now() - 7 * 86_400_000).toISOString().slice(0, 10);
    const loggedFoodDays = await this.syncRepo.countRecentFoodLogDays(userId, sevenDaysAgo);

    if (recentWeights.length < 3 || loggedFoodDays < 4) {
      throw AppError.badRequest(
        lang === 'ar'
          ? 'تحتاج على الأقل 3 قراءات وزن و4 أيام تسجيل أكل لإجراء المراجعة الأسبوعية.'
          : 'Log at least 3 weigh-ins and 4 days of food tracking before running a weekly check-in.',
        { loggedWeights: recentWeights.length, loggedFoodDays },
        'INSUFFICIENT_CHECKIN_DATA',
      );
    }

    const quota = await this.quotaShield.consumeBudget(userId, 'WEEKLY');

    const latestAvg =
      recentWeights.slice(0, Math.min(3, recentWeights.length)).reduce((s, x) => s + x.weightKg, 0) /
      Math.min(3, recentWeights.length);
    const earliestWeight = recentWeights[recentWeights.length - 1]!.weightKg;
    const weeklyDeltaKg = Math.round((latestAvg - earliestWeight) * 100) / 100;

    const aiRes = await this.aiRouter.completeJson({
      routePolicy: 'OPENROUTER_FIRST',
      systemPrompt: `You are FitTrack AI Adaptive Nutrition Coach (WEEKLY_CHECKIN_TASK). Review the user's weight trend vs goal and recommend a safe calorie adjustment (between -250 and +250 kcal). Return ONLY JSON: { "coachingSummary": string, "recommendedCalorieDelta": number, "actionItems": string[] }. Language: ${lang}.`,
      userPrompt: `<checkin_metrics>
Goal: ${profile?.goal ?? 'MAINTAIN'}
CurrentDailyCalories: ${profile?.dailyCalories ?? 2200}
RecentWeightAvgKg: ${latestAvg.toFixed(1)}
PreviousWeightKg: ${earliestWeight.toFixed(1)}
WeightChangeKg: ${weeklyDeltaKg}
FoodLoggedDaysLast7d: ${loggedFoodDays}
</checkin_metrics>`,
      schema: aiWeeklyCheckinOutputSchema,
      maxTokens: 600,
    });

    const clampedDelta = clampWeeklyCalorieDelta(aiRes.data.recommendedCalorieDelta);
    const currentCalories = profile?.dailyCalories ?? 2200;
    const floor = profile?.gender === 'FEMALE' ? 1200 : 1500;
    const suggestedDailyCalories = Math.max(floor, currentCalories + clampedDelta);

    return {
      quota,
      provider: aiRes.provider,
      coachingSummary: aiRes.data.coachingSummary,
      recommendedCalorieDelta: clampedDelta,
      currentDailyCalories: currentCalories,
      suggestedDailyCalories,
      actionItems: aiRes.data.actionItems,
      disclaimer: disclaimerFor(lang),
    };
  }

  async suggestMeals(
    userId: string,
    input: z.infer<typeof suggestMealsInputSchema>,
  ) {
    const quota = await this.quotaShield.consumeBudget(userId, 'QUICK');
    const profile = await this.profileRepo.findByUserId(userId);
    const allergies = mergeUniqueUpper(profile?.allergies, input.allergies);
    const maxCal = input.maxCalories ?? 650;
    const minProt = input.minProteinG ?? 25;

    let provider = 'fallback';
    let meals: Array<z.infer<typeof aiSuggestMealsOutputSchema>['meals'][number]> = [];

    try {
      const aiRes = await this.aiRouter.completeJson({
        routePolicy: 'GROQ_FIRST',
        systemPrompt: `You are Kinetic Nutritionist (SUGGEST_MEALS_TASK). Suggest 4 delicious, practical healthy Egyptian/Arabic or international meals matching the user's search query, calorie ceiling, and protein target. Strictly exclude allergies. Return ONLY strict JSON: { "meals": [{ "mealSlot": "BREAKFAST"|"LUNCH"|"DINNER"|"SNACK", "title": string, "scheduledTime": "HH:mm", "calories": number, "proteinG": number, "carbsG": number, "fatG": number, "ingredients": string[], "recipeSteps": string[] }] }. Language: ${input.lang}.`,
        userPrompt: `<meal_search>
Query: ${input.query ?? 'وجبات صحية عالية البروتين وسهلة التحضير'}
MaxCalories: ${maxCal}
MinProteinG: ${minProt}
MealSlot: ${input.mealSlot ?? 'ANY'}
DietType: ${input.dietType}
AllergiesToExclude: ${allergies.join(', ') || 'None'}
</meal_search>`,
        schema: aiSuggestMealsOutputSchema,
        maxTokens: 1100,
      });
      provider = aiRes.provider;
      meals = filterUnsafeMealIngredients(aiRes.data.meals, allergies, input.lang);
    } catch {
      const slot = input.mealSlot ?? 'LUNCH';
      meals = filterUnsafeMealIngredients(
        [
          {
            mealSlot: slot,
            title: 'صدور فراخ مشوية مع أرز بسمتي وسلطة',
            scheduledTime: '14:00',
            calories: Math.min(maxCal, 520),
            proteinG: 48,
            carbsG: 52,
            fatG: 11,
            ingredients: ['180 جم صدور دجاج', '150 جم أرز بسمتي مطبوخ', 'سلطة خضراء'],
            recipeSteps: ['تتبيل الدجاج بالليمون والبهارات وشويه 8 دقائق.', 'تقديمه مع الأرز والسلطة.'],
          },
          {
            mealSlot: 'BREAKFAST',
            title: 'بيض مسلوق مع توست أسمر وخضار طازج',
            scheduledTime: '09:00',
            calories: Math.min(maxCal, 430),
            proteinG: 32,
            carbsG: 44,
            fatG: 12,
            ingredients: ['3 بيضات', 'شريحتان توست أسمر', 'خيار وطماطم'],
            recipeSteps: ['سلق البيض وتقديمه مع التوست والخضار الطازج.'],
          },
          {
            mealSlot: 'DINNER',
            title: 'تونة بالليمون والكمون مع بطاطس مسلوقة',
            scheduledTime: '20:30',
            calories: Math.min(maxCal, 390),
            proteinG: 36,
            carbsG: 40,
            fatG: 7,
            ingredients: ['علبة تونة مصفاة', '180 جم بطاطس مسلوقة', 'ليمون وكمون'],
            recipeSteps: ['تصفية التونة ومزجها مع الليمون والكمون وتقديمها مع البطاطس.'],
          },
        ],
        allergies,
        input.lang,
      );
    }

    return {
      quota,
      provider,
      meals,
      disclaimer: disclaimerFor(input.lang),
    };
  }
}
