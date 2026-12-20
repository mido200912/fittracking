import { Router, type Request, type Response } from 'express';
import { z } from 'zod';
import type { AuthenticatedRequest } from '../../middlewares/auth.middleware.js';
import { validateQuery } from '../../middlewares/validate.middleware.js';
import type { CatalogRepository } from '../../repositories/types.js';
import type { FoodExternalService } from './food-external.service.js';
import { AppError } from '../../errors/app-error.js';

const exerciseQuerySchema = z.object({
  q: z.string().trim().max(100).optional(),
  muscle: z.string().trim().max(40).optional(),
  equipment: z.string().trim().max(40).optional(),
  level: z.string().trim().max(30).optional(),
  page: z.coerce.number().int().min(1).default(1),
  limit: z.coerce.number().int().min(1).max(100).default(30),
});

const foodSearchQuerySchema = z.object({
  q: z.string().trim().min(1).max(100),
  limit: z.coerce.number().int().min(1).max(50).default(20),
});

export function createCatalogRouter(deps: {
  catalogRepo: CatalogRepository;
  foodExternal: FoodExternalService;
  optionalAuth: (req: AuthenticatedRequest, res: Response, next: (err?: unknown) => void) => void;
}): Router {
  const router = Router();

  router.get(
    '/exercises',
    validateQuery(exerciseQuerySchema),
    async (req: Request, res: Response) => {
      const q = (req as Request & { validatedQuery: z.infer<typeof exerciseQuerySchema> }).validatedQuery;
      const result = await deps.catalogRepo.listExercises(q);
      res.status(200).json({
        items: result.items,
        total: result.total,
        page: q.page,
        limit: q.limit,
      });
    },
  );

  router.get('/exercises/:id', async (req: Request, res: Response) => {
    const id = String(req.params.id ?? '').trim();
    const exercise = await deps.catalogRepo.findExerciseById(id);
    if (!exercise) {
      throw AppError.notFound('Exercise not found');
    }
    res.status(200).json(exercise);
  });

  router.get(
    '/foods/search',
    deps.optionalAuth,
    validateQuery(foodSearchQuerySchema),
    async (req: AuthenticatedRequest, res: Response) => {
      const q = (req as Request & { validatedQuery: z.infer<typeof foodSearchQuerySchema> }).validatedQuery;
      const userId = req.auth?.userId ?? null;
      const localItems = await deps.catalogRepo.searchFoods(q.q, userId, q.limit);

      if (localItems.length >= 5) {
        res.status(200).json({ items: localItems, sources: ['LOCAL'] });
        return;
      }

      const [usda, off] = await Promise.all([
        deps.foodExternal.searchUsda(q.q, Math.max(3, q.limit - localItems.length)),
        deps.foodExternal.searchOpenFoodFactsText(q.q, 5),
      ]);

      const merged = [
        ...localItems,
        ...usda.map((u) => ({
          _id: u.id,
          userId: null,
          barcode: u.barcode,
          nameEn: u.nameEn,
          nameAr: u.nameAr,
          source: u.source,
          servingSizeG: u.servingSizeG,
          caloriesPer100g: u.caloriesPer100g,
          proteinPer100g: u.proteinPer100g,
          carbsPer100g: u.carbsPer100g,
          fatPer100g: u.fatPer100g,
        })),
        ...off.map((o) => ({
          _id: o.id,
          userId: null,
          barcode: o.barcode,
          nameEn: o.nameEn,
          nameAr: o.nameAr,
          source: o.source,
          servingSizeG: o.servingSizeG,
          caloriesPer100g: o.caloriesPer100g,
          proteinPer100g: o.proteinPer100g,
          carbsPer100g: o.carbsPer100g,
          fatPer100g: o.fatPer100g,
        })),
      ].slice(0, q.limit);

      res.status(200).json({ items: merged, sources: ['LOCAL', 'USDA', 'OFF'] });
    },
  );

  router.get('/foods/barcode/:code', deps.optionalAuth, async (req: AuthenticatedRequest, res: Response) => {
    const code = String(req.params.code ?? '').replace(/[^0-9]/g, '');
    if (code.length < 6 || code.length > 20) {
      throw AppError.badRequest('Invalid barcode format');
    }

    const userId = req.auth?.userId ?? null;
    const localHit = await deps.catalogRepo.findFoodByBarcode(code, userId);
    if (localHit) {
      res.status(200).json(localHit);
      return;
    }

    const external = await deps.foodExternal.lookupBarcode(code);
    if (!external) {
      throw AppError.notFound('Product barcode not found. You can add it as a custom food.');
    }

    const now = Date.now();
    const record = {
      _id: external.id,
      userId: null,
      barcode: external.barcode,
      nameEn: external.nameEn,
      nameAr: external.nameAr,
      source: external.source,
      servingSizeG: external.servingSizeG,
      caloriesPer100g: external.caloriesPer100g,
      proteinPer100g: external.proteinPer100g,
      carbsPer100g: external.carbsPer100g,
      fatPer100g: external.fatPer100g,
      createdAt: now,
      updatedAt: now,
      deletedAt: null,
    };

    await deps.catalogRepo.upsertGlobalFood(record);
    res.status(200).json(record);
  });

  return router;
}
