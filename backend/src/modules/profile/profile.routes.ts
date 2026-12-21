import { Router, type Response } from 'express';
import { z } from 'zod';
import type { AuthenticatedRequest } from '../../middlewares/auth.middleware.js';
import { validateBody } from '../../middlewares/validate.middleware.js';
import type { ProfileRepository } from '../../repositories/types.js';
import { calculateDailyTargets } from '../../services/macro-calculator.js';
import { AppError } from '../../errors/app-error.js';

const updateProfileSchema = z.object({
  name: z.string().trim().min(1).max(80).optional(),
  gender: z.enum(['MALE', 'FEMALE']),
  birthYear: z.number().int().min(1920).max(2020),
  heightCm: z.number().min(100).max(250),
  weightKg: z.number().min(30).max(300),
  activityLevel: z.enum(['SEDENTARY', 'LIGHT', 'MODERATE', 'ACTIVE', 'ATHLETE']),
  goal: z.enum(['CUT', 'MAINTAIN', 'BULK']),
  splitPreference: z.enum(['AUTO', 'FULL_BODY', 'UPPER_LOWER', 'PPL', 'BRO_SPLIT']).optional(),
  equipment: z.array(z.string().trim().max(40)).max(20).optional(),
  injuries: z.array(z.string().trim().toUpperCase().max(30)).max(15).optional(),
  allergies: z.array(z.string().trim().toUpperCase().max(30)).max(15).optional(),
  dietType: z
    .enum(['BALANCED', 'HIGH_PROTEIN', 'LOW_CARB', 'KETO', 'VEGETARIAN', 'BUDGET_EGYPT'])
    .optional(),
  waterReminder: z
    .object({
      enabled: z.boolean(),
      startTime: z.string().regex(/^\d{2}:\d{2}$/),
      endTime: z.string().regex(/^\d{2}:\d{2}$/),
      intervalMin: z.number().int().min(30).max(360),
    })
    .optional(),
  language: z.enum(['ar', 'en']).optional(),
  overrideCalories: z.number().int().min(1200).max(6000).optional(),
  overrideProteinG: z.number().int().min(40).max(400).optional(),
});

export function createProfileRouter(deps: {
  profileRepo: ProfileRepository;
  requireAuth: (req: AuthenticatedRequest, res: Response, next: (err?: unknown) => void) => void;
}): Router {
  const router = Router();

  router.get('/', deps.requireAuth, async (req: AuthenticatedRequest, res: Response) => {
    const profile = await deps.profileRepo.findByUserId(req.auth!.userId);
    if (!profile) {
      throw AppError.notFound('User profile not found');
    }
    res.status(200).json(profile);
  });

  router.put(
    '/',
    deps.requireAuth,
    validateBody(updateProfileSchema),
    async (req: AuthenticatedRequest, res: Response) => {
      const userId = req.auth!.userId;
      const body = req.body as z.infer<typeof updateProfileSchema>;
      const existing = await deps.profileRepo.findByUserId(userId);
      const age = Math.max(13, Math.min(100, new Date().getUTCFullYear() - body.birthYear));

      const targets = calculateDailyTargets({
        gender: body.gender,
        age,
        weightKg: body.weightKg,
        heightCm: body.heightCm,
        activityLevel: body.activityLevel,
        goal: body.goal,
      });

      const saved = await deps.profileRepo.upsertProfile({
        _id: userId,
        name: body.name ?? existing?.name ?? '',
        gender: body.gender,
        birthYear: body.birthYear,
        heightCm: body.heightCm,
        weightKg: body.weightKg,
        activityLevel: body.activityLevel,
        goal: body.goal,
        splitPreference: body.splitPreference ?? existing?.splitPreference ?? 'AUTO',
        equipment: body.equipment ?? existing?.equipment ?? ['barbell', 'dumbbell', 'cable', 'machine', 'body only'],
        injuries: body.injuries ?? existing?.injuries ?? [],
        allergies: body.allergies ?? existing?.allergies ?? [],
        dietType: body.dietType ?? existing?.dietType ?? 'BALANCED',
        dailyCalories: body.overrideCalories ?? targets.dailyCalories,
        dailyProteinG: body.overrideProteinG ?? targets.dailyProteinG,
        dailyCarbsG: targets.dailyCarbsG,
        dailyFatG: targets.dailyFatG,
        dailyWaterMl: targets.dailyWaterMl,
        waterReminder: body.waterReminder ??
          existing?.waterReminder ?? {
            enabled: true,
            startTime: '08:00',
            endTime: '22:00',
            intervalMin: 120,
          },
        language: body.language ?? existing?.language ?? 'en',
        onboardingDone: true,
        updatedAt: Date.now(),
      });

      res.status(200).json({ ...saved, bmr: targets.bmr, tdee: targets.tdee });
    },
  );

  return router;
}
