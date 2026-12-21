import mongoose from 'mongoose';
import { AuthOtpModel, UserModel, type IAuthOtp, type IUser } from '../models/user.model.js';
import { UserProfileModel, type IUserProfile } from '../models/profile.model.js';
import { ExerciseModel, type IExercise } from '../models/exercise.model.js';
import {
  PlaylistItemModel,
  PlaylistModel,
  SharedPlaylistSnapshotModel,
  type IPlaylist,
  type IPlaylistItem,
  type ISharedPlaylistSnapshot,
} from '../models/playlist.model.js';
import {
  WorkoutSessionModel,
  WorkoutSetLogModel,
  type IWorkoutSession,
  type IWorkoutSetLog,
} from '../models/workout.model.js';
import {
  BodyMetricsLogModel,
  FoodItemModel,
  FoodLogModel,
  WaterLogModel,
  type IBodyMetricsLog,
  type IFoodItem,
  type IFoodLog,
  type IWaterLog,
} from '../models/nutrition.model.js';
import {
  ScheduleOccurrenceModel,
  ScheduleRuleModel,
  type IScheduleOccurrence,
  type IScheduleRule,
} from '../models/schedule.model.js';
import type {
  AppRepositories,
  ExerciseFilter,
  SyncPullResult,
  SyncPushPayload,
  SyncPushResult,
} from './types.js';

function escapeRegex(value: string): string {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

async function applyLwwBatch<T extends { _id: string; userId?: string | null; updatedAt: number }>(
  model: mongoose.Model<T>,
  userId: string,
  items: T[],
  counters: { applied: number; skippedStale: number; rejectedForbidden: number },
): Promise<void> {
  if (items.length === 0) return;

  // Deduplicate incoming batch by _id keeping the latest updatedAt
  const deduped = new Map<string, T>();
  for (const item of items) {
    const prev = deduped.get(item._id);
    if (!prev || item.updatedAt > prev.updatedAt) {
      deduped.set(item._id, item);
    } else {
      counters.skippedStale++;
    }
  }

  const ids = [...deduped.keys()];
  // Single batched query with mongoose.trusted($in) (compatible with sanitizeFilter: true)
  const existingDocs = await model
    .find({ _id: mongoose.trusted({ $in: ids }) } as Record<string, unknown>)
    .select({ _id: 1, userId: 1, updatedAt: 1 })
    .lean<Array<{ _id: string; userId?: string | null; updatedAt: number }>>();
  const existingById = new Map(existingDocs.map((d) => [String(d._id), d]));

  const bulkOps: mongoose.AnyBulkWriteOperation<T>[] = [];
  for (const item of deduped.values()) {
    const existing = existingById.get(item._id);
    if (existing) {
      if (existing.userId !== userId) {
        counters.rejectedForbidden++;
        continue;
      }
      if (existing.updatedAt >= item.updatedAt) {
        counters.skippedStale++;
        continue;
      }
    }
    bulkOps.push({
      replaceOne: {
        filter: { _id: item._id } as Record<string, unknown>,
        replacement: { ...item, userId } as T,
        upsert: true,
      },
    });
  }

  if (bulkOps.length === 0) return;

  try {
    await model.bulkWrite(bulkOps as unknown as Parameters<typeof model.bulkWrite>[0], { ordered: false });
    counters.applied += bulkOps.length;
  } catch (err) {
    const writeErrors =
      typeof err === 'object' && err !== null && 'writeErrors' in err
        ? ((err as { writeErrors?: Array<{ code?: number }> }).writeErrors ?? [])
        : null;
    if (writeErrors && writeErrors.every((e) => e.code === 11000)) {
      counters.applied += Math.max(0, bulkOps.length - writeErrors.length);
      counters.skippedStale += writeErrors.length;
      return;
    }
    throw err;
  }
}

export function createMongoRepositories(): AppRepositories {
  let cachedExercises: { items: IExercise[]; expiresAt: number } | null = null;
  const EXERCISE_CACHE_TTL_MS = 10 * 60_000;

  return {
    auth: {
      async findUserByEmail(email) {
        return UserModel.findOne({ email: email.toLowerCase() }).lean<IUser | null>();
      },
      async findUserById(userId) {
        return UserModel.findById(userId).lean<IUser | null>();
      },
      async findUserByGoogleSub(googleSub) {
        return UserModel.findOne({ googleSub }).lean<IUser | null>();
      },
      async createUser(user) {
        await UserModel.create(user);
        return user;
      },
      async updateUser(userId, patch) {
        await UserModel.updateOne({ _id: userId }, { $set: { ...patch, updatedAt: Date.now() } });
      },
      async deleteUserCascade(userId) {
        const user = await UserModel.findById(userId).lean<IUser | null>();
        await Promise.all([
          UserProfileModel.deleteOne({ _id: userId }),
          PlaylistModel.deleteMany({ userId }),
          PlaylistItemModel.deleteMany({ userId }),
          WorkoutSessionModel.deleteMany({ userId }),
          WorkoutSetLogModel.deleteMany({ userId }),
          FoodItemModel.deleteMany({ userId }),
          FoodLogModel.deleteMany({ userId }),
          WaterLogModel.deleteMany({ userId }),
          BodyMetricsLogModel.deleteMany({ userId }),
          ScheduleRuleModel.deleteMany({ userId }),
          ScheduleOccurrenceModel.deleteMany({ userId }),
          SharedPlaylistSnapshotModel.updateMany(
            { ownerUserId: userId },
            { $set: { ownerUserId: null } },
          ),
          user ? AuthOtpModel.deleteMany({ email: user.email }) : Promise.resolve(),
          UserModel.deleteOne({ _id: userId }),
        ]);
      },
      async upsertOtp(otp: IAuthOtp) {
        await AuthOtpModel.deleteMany({ email: otp.email.toLowerCase(), purpose: otp.purpose });
        await AuthOtpModel.create({ ...otp, email: otp.email.toLowerCase() });
      },
      async findLatestOtp(email, purpose) {
        return AuthOtpModel.findOne({ email: email.toLowerCase(), purpose })
          .sort({ createdAt: -1 })
          .lean<IAuthOtp | null>();
      },
      async incrementOtpAttempts(email, purpose) {
        await AuthOtpModel.updateOne(
          { email: email.toLowerCase(), purpose },
          { $inc: { attempts: 1 } },
        );
      },
      async deleteOtps(email, purpose) {
        await AuthOtpModel.deleteMany({ email: email.toLowerCase(), purpose });
      },
    },

    profile: {
      async findByUserId(userId) {
        return UserProfileModel.findById(userId).lean<IUserProfile | null>();
      },
      async upsertProfile(profile) {
        await UserProfileModel.replaceOne({ _id: profile._id }, profile, { upsert: true });
        return profile;
      },
    },

    catalog: {
      async seedExercises(items) {
        if (items.length === 0) return 0;
        const ops = items.map((doc) => ({
          replaceOne: { filter: { _id: doc._id }, replacement: doc, upsert: true },
        }));
        await ExerciseModel.bulkWrite(ops);
        cachedExercises = null;
        return items.length;
      },
      async listExercises(filter: ExerciseFilter) {
        const query: Record<string, unknown> = {};
        if (filter.muscle) query.primaryMuscles = filter.muscle.toLowerCase();
        if (filter.equipment) query.equipment = filter.equipment.toLowerCase();
        if (filter.level) query.level = filter.level.toLowerCase();
        if (filter.q) {
          const rx = new RegExp(escapeRegex(filter.q.trim()), 'i');
          query.$or = [{ nameEn: rx }, { nameAr: rx }, { primaryMuscles: rx }];
        }
        const page = Math.max(1, filter.page ?? 1);
        const limit = Math.min(100, Math.max(1, filter.limit ?? 30));
        const [items, total] = await Promise.all([
          ExerciseModel.find(query)
            .skip((page - 1) * limit)
            .limit(limit)
            .lean<IExercise[]>(),
          ExerciseModel.countDocuments(query),
        ]);
        return { items, total };
      },
      async getAllExercises() {
        if (cachedExercises && Date.now() < cachedExercises.expiresAt) {
          return cachedExercises.items;
        }
        const items = await ExerciseModel.find({}).lean<IExercise[]>();
        if (items.length > 0) {
          cachedExercises = { items, expiresAt: Date.now() + EXERCISE_CACHE_TTL_MS };
        }
        return items;
      },
      async findExerciseById(id) {
        return ExerciseModel.findById(id).lean<IExercise | null>();
      },
      async seedFoods(items) {
        if (items.length === 0) return 0;
        const ops = items.map((doc) => ({
          replaceOne: { filter: { _id: doc._id }, replacement: doc, upsert: true },
        }));
        await FoodItemModel.bulkWrite(ops);
        return items.length;
      },
      async searchFoods(query, userId, limit) {
        const rx = new RegExp(escapeRegex(query.trim()), 'i');
        const ownerScope = userId ? [{ userId: null }, { userId }] : [{ userId: null }];
        return FoodItemModel.find({
          deletedAt: null,
          $and: [{ $or: ownerScope }, { $or: [{ nameEn: rx }, { nameAr: rx }] }],
        })
          .limit(limit)
          .lean<IFoodItem[]>();
      },
      async findFoodByBarcode(barcode, userId) {
        if (userId) {
          const own = await FoodItemModel.findOne({ barcode, userId, deletedAt: null }).lean<IFoodItem | null>();
          if (own) return own;
        }
        return FoodItemModel.findOne({ barcode, userId: null, deletedAt: null }).lean<IFoodItem | null>();
      },
      async upsertGlobalFood(item) {
        await FoodItemModel.replaceOne({ _id: item._id }, { ...item, userId: null }, { upsert: true });
      },
    },

    playlists: {
      async findPlaylistById(playlistId) {
        return PlaylistModel.findById(playlistId).lean<IPlaylist | null>();
      },
      async listUserPlaylists(userId) {
        return PlaylistModel.find({ userId, deletedAt: null }).sort({ updatedAt: -1 }).lean<IPlaylist[]>();
      },
      async listPlaylistItems(playlistId, userId) {
        const query = userId
          ? { playlistId, userId, deletedAt: null }
          : { playlistId, deletedAt: null };
        return PlaylistItemModel.find(query)
          .sort({ position: 1 })
          .lean<IPlaylistItem[]>();
      },
      async savePlaylistWithItems(playlist, items) {
        await Promise.all([
          PlaylistModel.replaceOne({ _id: playlist._id }, playlist, { upsert: true }),
          items.length > 0
            ? PlaylistItemModel.bulkWrite(
                items.map((item) => ({
                  replaceOne: { filter: { _id: item._id }, replacement: item, upsert: true },
                })),
              )
            : Promise.resolve(),
        ]);
      },
      async createSnapshot(snapshot) {
        await SharedPlaylistSnapshotModel.create(snapshot);
        return snapshot;
      },
      async findSnapshotByCode(shareCode) {
        return SharedPlaylistSnapshotModel.findById(shareCode).lean<ISharedPlaylistSnapshot | null>();
      },
    },

    sync: {
      async pushBatch(userId: string, payload: SyncPushPayload): Promise<SyncPushResult> {
        const counters = { applied: 0, skippedStale: 0, rejectedForbidden: 0 };

        if (payload.profile) {
          const existing = await UserProfileModel.findById(userId).lean<IUserProfile | null>();
          if (!existing || payload.profile.updatedAt > existing.updatedAt) {
            await UserProfileModel.replaceOne(
              { _id: userId },
              { ...payload.profile, _id: userId },
              { upsert: true },
            );
            counters.applied++;
          } else {
            counters.skippedStale++;
          }
        }

        // Execute all 10 collection batches concurrently instead of sequential waterfall
        await Promise.all([
          applyLwwBatch<IPlaylist>(PlaylistModel, userId, payload.playlists, counters),
          applyLwwBatch<IPlaylistItem>(PlaylistItemModel, userId, payload.playlistItems, counters),
          applyLwwBatch<IFoodItem>(FoodItemModel, userId, payload.foodItems, counters),
          applyLwwBatch<IFoodLog>(FoodLogModel, userId, payload.foodLogs, counters),
          applyLwwBatch<IWaterLog>(WaterLogModel, userId, payload.waterLogs, counters),
          applyLwwBatch<IBodyMetricsLog>(BodyMetricsLogModel, userId, payload.bodyMetricsLogs, counters),
          applyLwwBatch<IWorkoutSession>(WorkoutSessionModel, userId, payload.workoutSessions, counters),
          applyLwwBatch<IWorkoutSetLog>(WorkoutSetLogModel, userId, payload.workoutSetLogs, counters),
          applyLwwBatch<IScheduleRule>(ScheduleRuleModel, userId, payload.scheduleRules, counters),
          applyLwwBatch<IScheduleOccurrence>(
            ScheduleOccurrenceModel,
            userId,
            payload.scheduleOccurrences,
            counters,
          ),
        ]);

        return { ...counters, serverTime: Date.now() };
      },

      async pullSince(userId: string, sinceUtcMs: number): Promise<SyncPullResult> {
        const serverTime = Date.now();
        const makeFilter = () => ({ userId, updatedAt: mongoose.trusted({ $gt: sinceUtcMs }) });
        const [
          profile,
          playlists,
          playlistItems,
          foodItems,
          foodLogs,
          waterLogs,
          bodyMetricsLogs,
          workoutSessions,
          workoutSetLogs,
          scheduleRules,
          scheduleOccurrences,
        ] = await Promise.all([
          UserProfileModel.findOne({ _id: userId, updatedAt: mongoose.trusted({ $gt: sinceUtcMs }) }).lean<IUserProfile | null>(),
          PlaylistModel.find(makeFilter()).lean<IPlaylist[]>(),
          PlaylistItemModel.find(makeFilter()).lean<IPlaylistItem[]>(),
          FoodItemModel.find(makeFilter()).lean<IFoodItem[]>(),
          FoodLogModel.find(makeFilter()).lean<IFoodLog[]>(),
          WaterLogModel.find(makeFilter()).lean<IWaterLog[]>(),
          BodyMetricsLogModel.find(makeFilter()).lean<IBodyMetricsLog[]>(),
          WorkoutSessionModel.find(makeFilter()).lean<IWorkoutSession[]>(),
          WorkoutSetLogModel.find(makeFilter()).lean<IWorkoutSetLog[]>(),
          ScheduleRuleModel.find(makeFilter()).lean<IScheduleRule[]>(),
          ScheduleOccurrenceModel.find(makeFilter()).lean<IScheduleOccurrence[]>(),
        ]);

        return {
          profile,
          playlists,
          playlistItems,
          foodItems,
          foodLogs,
          waterLogs,
          bodyMetricsLogs,
          workoutSessions,
          workoutSetLogs,
          scheduleRules,
          scheduleOccurrences,
          serverTime,
        };
      },

      async listRecentBodyMetrics(userId, limit) {
        return BodyMetricsLogModel.find({ userId, deletedAt: null })
          .sort({ logDate: -1 })
          .limit(limit)
          .lean<IBodyMetricsLog[]>();
      },

      async countRecentFoodLogDays(userId, sinceDate) {
        const dates = await FoodLogModel.distinct('logDate', {
          userId,
          deletedAt: null,
          logDate: mongoose.trusted({ $gte: sinceDate }),
        });
        return dates.length;
      },
    },
  };
}
