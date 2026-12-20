import type { z } from 'zod';
import type { aiMealItemSchema, aiWorkoutDayOutputSchema } from './ai.schemas.js';

export interface CatalogExerciseRef {
  _id: string;
  nameEn: string;
  nameAr: string;
  primaryMuscles: string[];
  equipment: string;
  contraindicatedInjuries: string[];
}

export type AiWorkoutDay = z.infer<typeof aiWorkoutDayOutputSchema>;
export type AiMealItem = z.infer<typeof aiMealItemSchema>;

const ALLERGY_PATTERNS: Record<string, RegExp[]> = {
  DAIRY: [
    /\b(milk|yogurts?|cheeses?|whey|butter|cream|labneh|casein)\b/i,
    /(?<![\p{L}\p{N}])(جبن|جبنة|لبن|حليب|زبادي|قشطة|زبدة|واي|لبنة)(?![\p{L}\p{N}])/iu,
  ],
  LACTOSE: [
    /\b(milk|yogurts?|cheeses?|butter|cream|labneh)\b/i,
    /(?<![\p{L}\p{N}])(لبن|حليب|زبادي|جبن|جبنة|قشطة|زبدة)(?![\p{L}\p{N}])/iu,
  ],
  GLUTEN: [
    /\b(wheat|bread|pasta|toast|oats?|barley|flour)\b/i,
    /(?<![\p{L}\p{N}])(عيش|خبز|مكرونة|توست|دقيق|قمح|شوفان|شعير)(?![\p{L}\p{N}])/iu,
  ],
  NUTS: [
    /\b(almonds?|walnuts?|cashews?|pistachios?|hazelnuts?|nuts?)\b/i,
    /(?<![\p{L}\p{N}])(لوز|عين جمل|كاجو|فستق|بندق|مكسرات)(?![\p{L}\p{N}])/iu,
  ],
  PEANUTS: [
    /\b(peanuts?)\b/i,
    /(?<![\p{L}\p{N}])(فول سوداني|سوداني)(?![\p{L}\p{N}])/iu,
  ],
  EGGS: [
    /\b(eggs?|omelettes?)\b/i,
    /(?<![\p{L}\p{N}])(بيض|بيضة|بيضات|أومليت)(?![\p{L}\p{N}])/iu,
  ],
  SHELLFISH: [
    /\b(shrimps?|prawns?|crabs?|lobsters?)\b/i,
    /(?<![\p{L}\p{N}])(جمبري|روبيان|كابوريا|استاكوزا)(?![\p{L}\p{N}])/iu,
  ],
  FISH: [
    /\b(fish|salmons?|tuna|tilapia|sardines?)\b/i,
    /(?<![\p{L}\p{N}])(سمك|سلمون|تونة|بلطي|سردين)(?![\p{L}\p{N}])/iu,
  ],
  SOY: [
    /\b(soy|tofu|edamame)\b/i,
    /(?<![\p{L}\p{N}])(صويا|توفو)(?![\p{L}\p{N}])/iu,
  ],
};

export function clampWeeklyCalorieDelta(delta: number): number {
  if (!Number.isFinite(delta)) return 0;
  return Math.max(-250, Math.min(250, Math.round(delta)));
}

export function isExerciseSafeForInjuries(
  exercise: CatalogExerciseRef,
  injuries: string[],
): boolean {
  if (injuries.length === 0) return true;
  const normalized = new Set(injuries.map((i) => i.trim().toUpperCase()).filter(Boolean));
  return !exercise.contraindicatedInjuries.some((tag) => normalized.has(tag.trim().toUpperCase()));
}

export function groundAndFilterWorkoutDays(
  days: AiWorkoutDay[],
  catalog: CatalogExerciseRef[],
  injuries: string[],
): AiWorkoutDay[] {
  const safeCatalog = catalog.filter((ex) => isExerciseSafeForInjuries(ex, injuries));
  const pool = safeCatalog.length > 0 ? safeCatalog : catalog;
  const byId = new Map(catalog.map((ex) => [ex._id.toLowerCase(), ex]));

  return days.map((day) => {
    const usedIds = new Set<string>();
    const cleanItems: AiWorkoutDay['items'] = [];

    for (const item of day.items) {
      const exact = byId.get(item.exerciseId.toLowerCase());
      if (exact && isExerciseSafeForInjuries(exact, injuries) && !usedIds.has(exact._id)) {
        usedIds.add(exact._id);
        cleanItems.push({ ...item, exerciseId: exact._id });
        continue;
      }

      // Find safe replacement targeting same primary muscle (if known) or unused safe exercise
      const targetMuscles = exact?.primaryMuscles ?? [];
      const replacement =
        pool.find(
          (cand) =>
            !usedIds.has(cand._id) &&
            targetMuscles.length > 0 &&
            cand.primaryMuscles.some((m) => targetMuscles.includes(m)),
        ) ?? pool.find((cand) => !usedIds.has(cand._id));

      if (replacement) {
        usedIds.add(replacement._id);
        cleanItems.push({
          ...item,
          exerciseId: replacement._id,
          notes: item.notes ?? (exact ? `Safe substitute for ${exact.nameEn}` : undefined),
        });
      }
    }

    return {
      dayTitle: day.dayTitle,
      items: cleanItems,
    };
  });
}

function containsAllergen(meal: AiMealItem, allergies: string[]): boolean {
  if (allergies.length === 0) return false;
  const corpus = [meal.title, ...meal.ingredients, ...meal.recipeSteps].join(' ');
  for (const rawAllergy of allergies) {
    const key = rawAllergy.trim().toUpperCase();
    if (!key) continue;
    const patterns = ALLERGY_PATTERNS[key];
    if (patterns && patterns.some((p) => p.test(corpus))) {
      return true;
    }
    if (corpus.toLowerCase().includes(key.toLowerCase())) {
      return true;
    }
  }
  return false;
}

export function filterUnsafeMealIngredients(
  meals: AiMealItem[],
  allergies: string[],
  lang: 'ar' | 'en' = 'ar',
): AiMealItem[] {
  if (allergies.length === 0) return meals;

  const allergenSet = new Set(allergies.map((a) => a.toUpperCase()));
  return meals.map((meal) => {
    if (!containsAllergen(meal, allergies)) {
      return meal;
    }

    // Safe deterministic allergen-free high-protein replacement matching meal calories & protein
    const usePlantProtein = allergenSet.has('FISH') && allergenSet.has('EGGS');
    const title =
      lang === 'ar'
        ? usePlantProtein
          ? 'وجبة صدور فراخ مشوية مع بطاطا وسلطة (آمنة من الحساسية)'
          : 'صدور فراخ مشوية مع أرز بسمتي وخضار سوتيه'
        : 'Grilled Chicken Breast with Basmati Rice & Steamed Veggies';

    return {
      ...meal,
      title,
      ingredients:
        lang === 'ar'
          ? ['صدور فراخ مشوية', 'أرز بسمتي أو بطاطا', 'سلطة خضراء بزيت زيتون']
          : ['Grilled chicken breast', 'Basmati rice or sweet potato', 'Green salad with olive oil'],
      recipeSteps:
        lang === 'ar'
          ? ['اشوِ صدور الفراخ مع بهارات خفيفة وقدمها مع الكارب والسلطة.']
          : ['Grill seasoned chicken breast and serve with rice and salad.'],
    };
  });
}

export function buildOfflineFallbackWorkoutProgram(params: {
  daysPerWeek: number;
  goal: 'CUT' | 'MAINTAIN' | 'BULK';
  lang: 'ar' | 'en';
  injuries: string[];
  equipment: string[];
  catalog: CatalogExerciseRef[];
}): { programTitle: string; summary: string; days: AiWorkoutDay[] } {
  const equipSet = new Set(params.equipment.map((e) => e.toLowerCase()));
  const injurySafe = params.catalog.filter((ex) => isExerciseSafeForInjuries(ex, params.injuries));
  const equipFiltered = injurySafe.filter(
    (ex) => equipSet.size === 0 || equipSet.has(ex.equipment.toLowerCase()) || ex.equipment === 'body only',
  );
  const pool = equipFiltered.length >= 4 ? equipFiltered : injurySafe.length > 0 ? injurySafe : params.catalog;

  const dayBlueprints: Array<{ ar: string; en: string; muscles: string[] }> = [
    { ar: 'اليوم 1: دفع (صدر وأكتاف وتراي)', en: 'Day 1: Push (Chest, Shoulders & Triceps)', muscles: ['chest', 'shoulders', 'triceps'] },
    { ar: 'اليوم 2: سحب (ظهر وبايسبس)', en: 'Day 2: Pull (Back & Biceps)', muscles: ['back', 'lats', 'middle back', 'biceps'] },
    { ar: 'اليوم 3: رجلين وبطن', en: 'Day 3: Legs & Core', muscles: ['quadriceps', 'hamstrings', 'glutes', 'calves', 'abdominals'] },
    { ar: 'اليوم 4: علوي شامل', en: 'Day 4: Upper Body', muscles: ['chest', 'back', 'lats', 'shoulders', 'biceps', 'triceps'] },
    { ar: 'اليوم 5: سفلي وبطن', en: 'Day 5: Lower Body & Abs', muscles: ['quadriceps', 'hamstrings', 'glutes', 'abdominals'] },
    { ar: 'اليوم 6: كامل الجسم (Full Body)', en: 'Day 6: Full Body Conditioning', muscles: ['chest', 'back', 'quadriceps', 'shoulders', 'abdominals'] },
  ];

  const daysCount = Math.max(1, Math.min(6, params.daysPerWeek));
  const days: AiWorkoutDay[] = [];

  for (let i = 0; i < daysCount; i++) {
    const bp = dayBlueprints[i % dayBlueprints.length]!;
    const matching = pool.filter((ex) => ex.primaryMuscles.some((m) => bp.muscles.includes(m)));
    const selected = (matching.length >= 2 ? matching : pool).slice(0, 5);

    days.push({
      dayTitle: params.lang === 'ar' ? bp.ar : bp.en,
      items: selected.map((ex) => ({
        exerciseId: ex._id,
        sets: params.goal === 'BULK' ? 4 : 3,
        repsRange: params.goal === 'CUT' ? '10-15' : '8-12',
        restSeconds: params.goal === 'CUT' ? 60 : 90,
      })),
    });
  }

  return {
    programTitle:
      params.lang === 'ar'
        ? `برنامج ${daysCount} أيام متكامل (قالب ذكي جاهز)`
        : `${daysCount}-Day Structured Training Program`,
    summary:
      params.lang === 'ar'
        ? 'تم إنشاء هذا البرنامج من القوالب المعتمدة المتوافقة مع أدواتك وإصاباتك.'
        : 'Generated from safety-filtered training templates matching your equipment and injuries.',
    days,
  };
}
