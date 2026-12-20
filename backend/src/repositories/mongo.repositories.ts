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
  for (const item of items) {
    const existing = await model.findById(item._id).lean<T | null>();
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
    try {
      await model.replaceOne(
        { _id: item._id },
        { ...item, userId },
        { upsert: true },
      );
      counters.applied++;
    } catch (err) {
      const code = typeof err === 'object' && err !== null && 'code' in err ? (err as { code?: number }).code : undefined;
      if (code === 11000) {
        counters.skippedStale++;
        continue;
      }
      throw err;
    }
  }
}

export function createMongoRepositories(): AppRepositories {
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
        return ExerciseModel.find({}).lean<IExercise[]>();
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
        await PlaylistModel.replaceOne({ _id: playlist._id }, playlist, { upsert: true });
        if (items.length > 0) {
          await PlaylistItemModel.bulkWrite(
            items.map((item) => ({
              replaceOne: { filter: { _id: item._id }, replacement: item, upsert: true },
            })),
          );
        }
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

        await applyLwwBatch<IPlaylist>(PlaylistModel, userId, payload.playlists, counters);
        await applyLwwBatch<IPlaylistItem>(PlaylistItemModel, userId, payload.playlistItems, counters);
        await applyLwwBatch<IFoodItem>(FoodItemModel, userId, payload.foodItems, counters);
        await applyLwwBatch<IFoodLog>(FoodLogModel, userId, payload.foodLogs, counters);
        await applyLwwBatch<IWaterLog>(WaterLogModel, userId, payload.waterLogs, counters);
        await applyLwwBatch<IBodyMetricsLog>(BodyMetricsLogModel, userId, payload.bodyMetricsLogs, counters);
        await applyLwwBatch<IWorkoutSession>(WorkoutSessionModel, userId, payload.workoutSessions, counters);
        await applyLwwBatch<IWorkoutSetLog>(WorkoutSetLogModel, userId, payload.workoutSetLogs, counters);
        await applyLwwBatch<IScheduleRule>(ScheduleRuleModel, userId, payload.scheduleRules, counters);
        await applyLwwBatch<IScheduleOccurrence>(
          ScheduleOccurrenceModel,
          userId,
          payload.scheduleOccurrences,
          counters,
        );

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
