export type Gender = 'MALE' | 'FEMALE';
export type ActivityLevel = 'SEDENTARY' | 'LIGHT' | 'MODERATE' | 'ACTIVE' | 'ATHLETE';
export type FitnessGoal = 'CUT' | 'MAINTAIN' | 'BULK';

export interface BiometricsInput {
  gender: Gender;
  age: number;
  weightKg: number;
  heightCm: number;
  activityLevel: ActivityLevel;
  goal: FitnessGoal;
}

export interface MacroTargets {
  bmr: number;
  tdee: number;
  dailyCalories: number;
  dailyProteinG: number;
  dailyFatG: number;
  dailyCarbsG: number;
  dailyWaterMl: number;
}

const ACTIVITY_MULTIPLIERS: Record<ActivityLevel, number> = {
  SEDENTARY: 1.2,
  LIGHT: 1.375,
  MODERATE: 1.55,
  ACTIVE: 1.725,
  ATHLETE: 1.9,
};

const GOAL_CALORIE_DELTAS: Record<FitnessGoal, number> = {
  CUT: -500,
  MAINTAIN: 0,
  BULK: 300,
};

const GOAL_PROTEIN_PER_KG: Record<FitnessGoal, number> = {
  CUT: 2.0,
  MAINTAIN: 1.7,
  BULK: 1.8,
};

export function calculateDailyTargets(input: BiometricsInput): MacroTargets {
  const bmrRaw =
    10 * input.weightKg +
    6.25 * input.heightCm -
    5 * input.age +
    (input.gender === 'MALE' ? 5 : -161);

  const tdeeRaw = bmrRaw * ACTIVITY_MULTIPLIERS[input.activityLevel];
  const tdee = Math.round(tdeeRaw);
  const floor = input.gender === 'MALE' ? 1500 : 1200;
  const dailyCalories = Math.max(floor, tdee + GOAL_CALORIE_DELTAS[input.goal]);

  const dailyProteinG = Math.round(input.weightKg * GOAL_PROTEIN_PER_KG[input.goal]);
  const dailyFatG = Math.round((dailyCalories * 0.25) / 9);
  const remainingCarbsKcal = Math.max(0, dailyCalories - dailyProteinG * 4 - dailyFatG * 9);
  const dailyCarbsG = Math.round(remainingCarbsKcal / 4);
  const dailyWaterMl = Math.round(input.weightKg * 35);

  return {
    bmr: Math.round(bmrRaw),
    tdee,
    dailyCalories,
    dailyProteinG,
    dailyFatG,
    dailyCarbsG,
    dailyWaterMl,
  };
}
