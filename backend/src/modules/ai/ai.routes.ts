import { Router, type Response } from 'express';
import type { AuthenticatedRequest } from '../../middlewares/auth.middleware.js';
import { validateBody } from '../../middlewares/validate.middleware.js';
import {
  coachAskInputSchema,
  discoverRestaurantsInputSchema,
  generateMealPlanInputSchema,
  generateWorkoutInputSchema,
  parseMealInputSchema,
  suggestMealsInputSchema,
  swapExerciseInputSchema,
  swapMealInputSchema,
  weeklyCheckinInputSchema,
} from './ai.schemas.js';
import type { AiCoachService } from './ai-coach.service.js';

export function createAiRouter(deps: {
  aiCoach: AiCoachService;
  requireVerifiedUser: (
    req: AuthenticatedRequest,
    res: Response,
    next: (err?: unknown) => void,
  ) => void;
}): Router {
  const router = Router();
  router.use(deps.requireVerifiedUser);

  router.get('/quota', async (req: AuthenticatedRequest, res: Response) => {
    const summary = await deps.aiCoach.getQuota(req.auth!.userId);
    res.status(200).json(summary);
  });

  router.post(
    '/generate-workout-playlist',
    validateBody(generateWorkoutInputSchema),
    async (req: AuthenticatedRequest, res: Response) => {
      const result = await deps.aiCoach.generateWorkoutProgram(req.auth!.userId, req.body);
      res.setHeader('X-AI-Remaining-Daily', String(result.quota.remaining));
      res.status(200).json(result);
    },
  );

  router.post(
    '/generate-meal-playlist',
    validateBody(generateMealPlanInputSchema),
    async (req: AuthenticatedRequest, res: Response) => {
      const result = await deps.aiCoach.generateMealPlan(req.auth!.userId, req.body);
      res.setHeader('X-AI-Remaining-Daily', String(result.quota.remaining));
      res.status(200).json(result);
    },
  );

  router.post(
    '/parse-meal',
    validateBody(parseMealInputSchema),
    async (req: AuthenticatedRequest, res: Response) => {
      const result = await deps.aiCoach.parseMeal(req.auth!.userId, req.body);
      res.setHeader('X-AI-Remaining-Daily', String(result.quota.remaining));
      res.status(200).json(result);
    },
  );

  router.post(
    '/swap-exercise',
    validateBody(swapExerciseInputSchema),
    async (req: AuthenticatedRequest, res: Response) => {
      const result = await deps.aiCoach.swapExercise(req.auth!.userId, req.body);
      res.setHeader('X-AI-Remaining-Daily', String(result.quota.remaining));
      res.status(200).json(result);
    },
  );

  router.post(
    '/swap-meal',
    validateBody(swapMealInputSchema),
    async (req: AuthenticatedRequest, res: Response) => {
      const result = await deps.aiCoach.swapMeal(req.auth!.userId, req.body);
      res.setHeader('X-AI-Remaining-Daily', String(result.quota.remaining));
      res.status(200).json(result);
    },
  );

  router.post(
    '/discover-restaurants',
    validateBody(discoverRestaurantsInputSchema),
    async (req: AuthenticatedRequest, res: Response) => {
      const result = await deps.aiCoach.discoverRestaurants(req.auth!.userId, req.body);
      res.setHeader('X-AI-Remaining-Daily', String(result.quota.remaining));
      res.status(200).json(result);
    },
  );

  router.post(
    '/coach-ask',
    validateBody(coachAskInputSchema),
    async (req: AuthenticatedRequest, res: Response) => {
      const result = await deps.aiCoach.coachAsk(req.auth!.userId, req.body);
      res.setHeader('X-AI-Remaining-Daily', String(result.quota.remaining));
      res.status(200).json(result);
    },
  );

  router.post(
    '/weekly-checkin',
    validateBody(weeklyCheckinInputSchema),
    async (req: AuthenticatedRequest, res: Response) => {
      const result = await deps.aiCoach.weeklyCheckin(req.auth!.userId, req.body.lang);
      res.setHeader('X-AI-Remaining-Daily', String(result.quota.remaining));
      res.status(200).json(result);
    },
  );

  router.post(
    '/suggest-meals',
    validateBody(suggestMealsInputSchema),
    async (req: AuthenticatedRequest, res: Response) => {
      const result = await deps.aiCoach.suggestMeals(req.auth!.userId, req.body);
      res.setHeader('X-AI-Remaining-Daily', String(result.quota.remaining));
      res.status(200).json(result);
    },
  );

  return router;
}
