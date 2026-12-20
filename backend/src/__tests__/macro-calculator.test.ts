import { describe, it, expect } from 'vitest';
import { calculateDailyTargets } from '../services/macro-calculator.js';

describe('Mifflin-St Jeor Macro & Water Calculator', () => {
  it('computes exact CUT macros for a 26yo 80kg 180cm moderately active male', () => {
    const result = calculateDailyTargets({
      gender: 'MALE',
      age: 26,
      weightKg: 80,
      heightCm: 180,
      activityLevel: 'MODERATE',
      goal: 'CUT',
    });
    // BMR = 10*80 + 6.25*180 - 5*26 + 5 = 800 + 1125 - 130 + 5 = 1800
    // TDEE = 1800 * 1.55 = 2790
    // CUT = 2790 - 500 = 2290
    // Protein = 2.0 * 80 = 160g (640 kcal)
    // Fat = round((2290 * 0.25) / 9) = 64g (576 kcal)
    // Carbs = round((2290 - 640 - 576) / 4) = 269g
    expect(result.bmr).toBe(1800);
    expect(result.tdee).toBe(2790);
    expect(result.dailyCalories).toBe(2290);
    expect(result.dailyProteinG).toBe(160);
    expect(result.dailyFatG).toBe(64);
    expect(result.dailyCarbsG).toBe(269);
    expect(result.dailyWaterMl).toBe(2800);
  });

  it('enforces safe calorie floor (1200 female, 1500 male) on aggressive CUT', () => {
    const female = calculateDailyTargets({
      gender: 'FEMALE',
      age: 35,
      weightKg: 48,
      heightCm: 155,
      activityLevel: 'SEDENTARY',
      goal: 'CUT',
    });
    expect(female.dailyCalories).toBeGreaterThanOrEqual(1200);

    const male = calculateDailyTargets({
      gender: 'MALE',
      age: 45,
      weightKg: 58,
      heightCm: 165,
      activityLevel: 'SEDENTARY',
      goal: 'CUT',
    });
    expect(male.dailyCalories).toBeGreaterThanOrEqual(1500);
  });

  it('adds +300 kcal surplus and 1.8 g/kg protein on BULK', () => {
    const bulk = calculateDailyTargets({
      gender: 'MALE',
      age: 24,
      weightKg: 70,
      heightCm: 175,
      activityLevel: 'LIGHT',
      goal: 'BULK',
    });
    // BMR = 700 + 1093.75 - 120 + 5 = 1678.75 -> 1679
    // TDEE = round(1678.75 * 1.375) = 2308
    expect(bulk.dailyCalories).toBe(bulk.tdee + 300);
    expect(bulk.dailyProteinG).toBe(126);
  });
});
