import { Router, type Request, type Response } from 'express';
import type { z } from 'zod';
import type { AuthenticatedRequest } from '../../middlewares/auth.middleware.js';
import { validateBody, validateQuery } from '../../middlewares/validate.middleware.js';
import type { SyncPushPayload, SyncRepository } from '../../repositories/types.js';
import { syncPullQuerySchema, syncPushSchema } from './sync.schemas.js';

export function createSyncRouter(deps: {
  syncRepo: SyncRepository;
  requireAuth: (req: AuthenticatedRequest, res: Response, next: (err?: unknown) => void) => void;
}): Router {
  const router = Router();

  router.post(
    '/push',
    deps.requireAuth,
    validateBody(syncPushSchema),
    async (req: AuthenticatedRequest, res: Response) => {
      const userId = req.auth!.userId;
      const body = req.body as z.infer<typeof syncPushSchema>;
      const now = Date.now();

      const payload: SyncPushPayload = {
        profile: body.profile
          ? {
              ...body.profile,
              _id: userId,
              waterReminder: body.profile.waterReminder ?? {
                enabled: true,
                startTime: '08:00',
                endTime: '22:00',
                intervalMin: 120,
              },
            }
          : undefined,
        playlists: body.playlists.map((p) => ({
          ...p,
          userId,
          programGroupId: p.programGroupId ?? null,
          dayIndex: p.dayIndex ?? null,
          createdAt: p.createdAt ?? now,
          deletedAt: p.deletedAt ?? null,
        })),
        playlistItems: body.playlistItems.map((i) => ({
          ...i,
          userId,
          exerciseId: i.exerciseId ?? null,
          createdAt: i.createdAt ?? now,
          deletedAt: i.deletedAt ?? null,
        })),
        foodItems: body.foodItems.map((f) => ({
          ...f,
          userId,
          barcode: f.barcode ?? null,
          source: 'USER' as const,
          createdAt: f.createdAt ?? now,
          deletedAt: f.deletedAt ?? null,
        })),
        foodLogs: body.foodLogs.map((l) => ({
          ...l,
          userId,
          foodItemId: l.foodItemId ?? null,
          createdAt: l.createdAt ?? now,
          deletedAt: l.deletedAt ?? null,
        })),
        waterLogs: body.waterLogs.map((w) => ({
          ...w,
          userId,
          createdAt: w.createdAt ?? now,
          deletedAt: w.deletedAt ?? null,
        })),
        bodyMetricsLogs: body.bodyMetricsLogs.map((b) => ({
          ...b,
          userId,
          waistCm: b.waistCm ?? null,
          chestCm: b.chestCm ?? null,
          armCm: b.armCm ?? null,
          createdAt: b.createdAt ?? now,
          deletedAt: b.deletedAt ?? null,
        })),
        workoutSessions: body.workoutSessions.map((s) => ({
          ...s,
          userId,
          playlistId: s.playlistId ?? null,
          endedAt: s.endedAt ?? null,
          createdAt: s.createdAt ?? now,
          deletedAt: s.deletedAt ?? null,
        })),
        workoutSetLogs: body.workoutSetLogs.map((s) => ({
          ...s,
          userId,
          createdAt: s.createdAt ?? now,
          deletedAt: s.deletedAt ?? null,
        })),
        scheduleRules: body.scheduleRules.map((r) => ({
          ...r,
          userId,
          playlistId: r.playlistId ?? null,
          playlistItemId: r.playlistItemId ?? null,
          mealSlot: r.mealSlot ?? null,
          macroSnapshot: r.macroSnapshot ?? null,
          createdAt: r.createdAt ?? now,
          deletedAt: r.deletedAt ?? null,
        })),
        scheduleOccurrences: body.scheduleOccurrences.map((o) => ({
          ...o,
          userId,
          rescheduledTime: o.rescheduledTime ?? null,
          linkedLogId: o.linkedLogId ?? null,
          createdAt: o.createdAt ?? now,
          deletedAt: o.deletedAt ?? null,
        })),
      };

      const result = await deps.syncRepo.pushBatch(userId, payload);
      res.status(200).json(result);
    },
  );

  router.get(
    '/pull',
    deps.requireAuth,
    validateQuery(syncPullQuerySchema),
    async (req: AuthenticatedRequest, res: Response) => {
      const q = (req as Request & { validatedQuery: z.infer<typeof syncPullQuerySchema> }).validatedQuery;
      const result = await deps.syncRepo.pullSince(req.auth!.userId, q.since);
      res.status(200).json(result);
    },
  );

  return router;
}
