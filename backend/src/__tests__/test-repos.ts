import type { IAuthOtp, IUser } from '../models/user.model.js';
import type { IUserProfile } from '../models/profile.model.js';
import type { IExercise } from '../models/exercise.model.js';
import type { IPlaylist, IPlaylistItem, ISharedPlaylistSnapshot } from '../models/playlist.model.js';
import type { IWorkoutSession, IWorkoutSetLog } from '../models/workout.model.js';
import type { IBodyMetricsLog, IFoodItem, IFoodLog, IWaterLog } from '../models/nutrition.model.js';
import type { IScheduleOccurrence, IScheduleRule } from '../models/schedule.model.js';
import type {
  AppRepositories,
  ExerciseFilter,
  SyncPullResult,
  SyncPushPayload,
  SyncPushResult,
} from '../repositories/types.js';

function applyMapLww<T extends { _id: string; userId?: string | null; updatedAt: number }>(
  map: Map<string, T>,
  userId: string,
  items: T[],
  counters: { applied: number; skippedStale: number; rejectedForbidden: number },
): void {
  for (const item of items) {
    const existing = map.get(item._id);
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
    map.set(item._id, { ...item, userId });
    counters.applied++;
  }
}

function pullFromMap<T extends { userId?: string | null; updatedAt: number }>(
  map: Map<string, T>,
  userId: string,
  since: number,
): T[] {
  return [...map.values()].filter((doc) => doc.userId === userId && doc.updatedAt > since);
}

export function createInMemoryRepositories(): AppRepositories {
  const users = new Map<string, IUser>();
  const otps = new Map<string, IAuthOtp>();
  const profiles = new Map<string, IUserProfile>();
  const exercises = new Map<string, IExercise>();
  const playlists = new Map<string, IPlaylist>();
  const playlistItems = new Map<string, IPlaylistItem>();
  const snapshots = new Map<string, ISharedPlaylistSnapshot>();
  const workoutSessions = new Map<string, IWorkoutSession>();
  const workoutSetLogs = new Map<string, IWorkoutSetLog>();
  const foodItems = new Map<string, IFoodItem>();
  const foodLogs = new Map<string, IFoodLog>();
  const waterLogs = new Map<string, IWaterLog>();
  const bodyMetrics = new Map<string, IBodyMetricsLog>();
  const scheduleRules = new Map<string, IScheduleRule>();
  const scheduleOccurrences = new Map<string, IScheduleOccurrence>();

  const otpKey = (email: string, purpose: string) => `${email.toLowerCase()}::${purpose}`;

  return {
    auth: {
      async findUserByEmail(email) {
        const lower = email.toLowerCase();
        return [...users.values()].find((u) => u.email === lower) ?? null;
      },
      async findUserById(userId) {
        return users.get(userId) ?? null;
      },
      async findUserByGoogleSub(googleSub) {
        return [...users.values()].find((u) => u.googleSub === googleSub) ?? null;
      },
      async createUser(user) {
        users.set(user._id, { ...user });
        return user;
      },
      async updateUser(userId, patch) {
        const existing = users.get(userId);
        if (existing) {
          users.set(userId, { ...existing, ...patch, updatedAt: Date.now() });
        }
      },
      async deleteUserCascade(userId) {
        const user = users.get(userId);
        users.delete(userId);
        profiles.delete(userId);
        for (const [k, v] of playlists) if (v.userId === userId) playlists.delete(k);
        for (const [k, v] of playlistItems) if (v.userId === userId) playlistItems.delete(k);
        for (const [k, v] of workoutSessions) if (v.userId === userId) workoutSessions.delete(k);
        for (const [k, v] of workoutSetLogs) if (v.userId === userId) workoutSetLogs.delete(k);
        for (const [k, v] of foodItems) if (v.userId === userId) foodItems.delete(k);
        for (const [k, v] of foodLogs) if (v.userId === userId) foodLogs.delete(k);
        for (const [k, v] of waterLogs) if (v.userId === userId) waterLogs.delete(k);
        for (const [k, v] of bodyMetrics) if (v.userId === userId) bodyMetrics.delete(k);
        for (const [k, v] of scheduleRules) if (v.userId === userId) scheduleRules.delete(k);
        for (const [k, v] of scheduleOccurrences) if (v.userId === userId) scheduleOccurrences.delete(k);
        for (const [k, s] of snapshots) {
          if (s.ownerUserId === userId) snapshots.set(k, { ...s, ownerUserId: null });
        }
        if (user) {
          otps.delete(otpKey(user.email, 'VERIFY_EMAIL'));
          otps.delete(otpKey(user.email, 'RESET_PASSWORD'));
        }
      },
      async upsertOtp(otp) {
        otps.set(otpKey(otp.email, otp.purpose), { ...otp, email: otp.email.toLowerCase() });
      },
      async findLatestOtp(email, purpose) {
        return otps.get(otpKey(email, purpose)) ?? null;
      },
      async incrementOtpAttempts(email, purpose) {
        const k = otpKey(email, purpose);
        const cur = otps.get(k);
        if (cur) otps.set(k, { ...cur, attempts: cur.attempts + 1 });
      },
      async deleteOtps(email, purpose) {
        otps.delete(otpKey(email, purpose));
      },
    },

    profile: {
      async findByUserId(userId) {
        return profiles.get(userId) ?? null;
      },
      async upsertProfile(profile) {
        profiles.set(profile._id, { ...profile });
        return profile;
      },
    },

    catalog: {
      async seedExercises(items) {
        for (const item of items) exercises.set(item._id, { ...item });
        return items.length;
      },
      async listExercises(filter: ExerciseFilter) {
        let arr = [...exercises.values()];
        if (filter.muscle) {
          const m = filter.muscle.toLowerCase();
          arr = arr.filter((e) => e.primaryMuscles.some((pm) => pm.toLowerCase() === m));
        }
        if (filter.equipment) {
          const eq = filter.equipment.toLowerCase();
          arr = arr.filter((e) => e.equipment.toLowerCase() === eq);
        }
        if (filter.level) {
          const lv = filter.level.toLowerCase();
          arr = arr.filter((e) => e.level.toLowerCase() === lv);
        }
        if (filter.q) {
          const q = filter.q.trim().toLowerCase();
          arr = arr.filter(
            (e) =>
              e.nameEn.toLowerCase().includes(q) ||
              e.nameAr.toLowerCase().includes(q) ||
              e.primaryMuscles.some((pm) => pm.toLowerCase().includes(q)),
          );
        }
        const total = arr.length;
        const page = Math.max(1, filter.page ?? 1);
        const limit = Math.min(100, Math.max(1, filter.limit ?? 30));
        return { items: arr.slice((page - 1) * limit, page * limit), total };
      },
      async getAllExercises() {
        return [...exercises.values()];
      },
      async findExerciseById(id) {
        return exercises.get(id) ?? null;
      },
      async seedFoods(items) {
        for (const item of items) foodItems.set(item._id, { ...item });
        return items.length;
      },
      async searchFoods(query, userId, limit) {
        const q = query.trim().toLowerCase();
        return [...foodItems.values()]
          .filter(
            (f) =>
              f.deletedAt === null &&
              (f.userId === null || (userId !== null && f.userId === userId)) &&
              (f.nameEn.toLowerCase().includes(q) || f.nameAr.toLowerCase().includes(q)),
          )
          .slice(0, limit);
      },
      async findFoodByBarcode(barcode, userId) {
        const list = [...foodItems.values()].filter((f) => f.deletedAt === null && f.barcode === barcode);
        if (userId) {
          const own = list.find((f) => f.userId === userId);
          if (own) return own;
        }
        return list.find((f) => f.userId === null) ?? null;
      },
      async upsertGlobalFood(item) {
        foodItems.set(item._id, { ...item, userId: null });
      },
    },

    playlists: {
      async findPlaylistById(playlistId) {
        return playlists.get(playlistId) ?? null;
      },
      async listUserPlaylists(userId) {
        return [...playlists.values()]
          .filter((p) => p.userId === userId && p.deletedAt === null)
          .sort((a, b) => b.updatedAt - a.updatedAt);
      },
      async listPlaylistItems(playlistId, userId) {
        return [...playlistItems.values()]
          .filter(
            (i) =>
              i.playlistId === playlistId &&
              i.deletedAt === null &&
              (!userId || i.userId === userId),
          )
          .sort((a, b) => a.position - b.position);
      },
      async savePlaylistWithItems(playlist, items) {
        playlists.set(playlist._id, { ...playlist });
        for (const item of items) playlistItems.set(item._id, { ...item });
      },
      async createSnapshot(snapshot) {
        snapshots.set(snapshot._id, { ...snapshot });
        return snapshot;
      },
      async findSnapshotByCode(shareCode) {
        return snapshots.get(shareCode) ?? null;
      },
    },

    sync: {
      async pushBatch(userId: string, payload: SyncPushPayload): Promise<SyncPushResult> {
        const counters = { applied: 0, skippedStale: 0, rejectedForbidden: 0 };
        if (payload.profile) {
          const existing = profiles.get(userId);
          if (!existing || payload.profile.updatedAt > existing.updatedAt) {
            profiles.set(userId, { ...payload.profile, _id: userId });
            counters.applied++;
          } else {
            counters.skippedStale++;
          }
        }
        applyMapLww(playlists, userId, payload.playlists, counters);
        applyMapLww(playlistItems, userId, payload.playlistItems, counters);
        applyMapLww(foodItems, userId, payload.foodItems, counters);
        applyMapLww(foodLogs, userId, payload.foodLogs, counters);
        applyMapLww(waterLogs, userId, payload.waterLogs, counters);
        applyMapLww(bodyMetrics, userId, payload.bodyMetricsLogs, counters);
        applyMapLww(workoutSessions, userId, payload.workoutSessions, counters);
        applyMapLww(workoutSetLogs, userId, payload.workoutSetLogs, counters);
        applyMapLww(scheduleRules, userId, payload.scheduleRules, counters);
        applyMapLww(scheduleOccurrences, userId, payload.scheduleOccurrences, counters);
        return { ...counters, serverTime: Date.now() };
      },

      async pullSince(userId: string, sinceUtcMs: number): Promise<SyncPullResult> {
        const prof = profiles.get(userId);
        return {
          profile: prof && prof.updatedAt > sinceUtcMs ? prof : null,
          playlists: pullFromMap(playlists, userId, sinceUtcMs),
          playlistItems: pullFromMap(playlistItems, userId, sinceUtcMs),
          foodItems: pullFromMap(foodItems, userId, sinceUtcMs),
          foodLogs: pullFromMap(foodLogs, userId, sinceUtcMs),
          waterLogs: pullFromMap(waterLogs, userId, sinceUtcMs),
          bodyMetricsLogs: pullFromMap(bodyMetrics, userId, sinceUtcMs),
          workoutSessions: pullFromMap(workoutSessions, userId, sinceUtcMs),
          workoutSetLogs: pullFromMap(workoutSetLogs, userId, sinceUtcMs),
          scheduleRules: pullFromMap(scheduleRules, userId, sinceUtcMs),
          scheduleOccurrences: pullFromMap(scheduleOccurrences, userId, sinceUtcMs),
          serverTime: Date.now(),
        };
      },

      async listRecentBodyMetrics(userId, limit) {
        return [...bodyMetrics.values()]
          .filter((b) => b.userId === userId && b.deletedAt === null)
          .sort((a, b) => b.logDate.localeCompare(a.logDate))
          .slice(0, limit);
      },

      async countRecentFoodLogDays(userId, sinceDate) {
        const dates = new Set(
          [...foodLogs.values()]
            .filter((f) => f.userId === userId && f.deletedAt === null && f.logDate >= sinceDate)
            .map((f) => f.logDate),
        );
        return dates.size;
      },
    },
  };
}
