import type { IAuthOtp, IUser } from '../models/user.model.js';
import type { IUserProfile } from '../models/profile.model.js';
import type { IExercise } from '../models/exercise.model.js';
import type { IPlaylist, IPlaylistItem, ISharedPlaylistSnapshot } from '../models/playlist.model.js';
import type { IWorkoutSession, IWorkoutSetLog } from '../models/workout.model.js';
import type { IBodyMetricsLog, IFoodItem, IFoodLog, IWaterLog } from '../models/nutrition.model.js';
import type { IScheduleOccurrence, IScheduleRule } from '../models/schedule.model.js';

export interface AuthRepository {
  findUserByEmail(email: string): Promise<IUser | null>;
  findUserById(userId: string): Promise<IUser | null>;
  findUserByGoogleSub(googleSub: string): Promise<IUser | null>;
  createUser(user: IUser): Promise<IUser>;
  updateUser(userId: string, patch: Partial<IUser>): Promise<void>;
  deleteUserCascade(userId: string): Promise<void>;
  upsertOtp(otp: IAuthOtp): Promise<void>;
  findLatestOtp(email: string, purpose: 'VERIFY_EMAIL' | 'RESET_PASSWORD'): Promise<IAuthOtp | null>;
  incrementOtpAttempts(email: string, purpose: 'VERIFY_EMAIL' | 'RESET_PASSWORD'): Promise<void>;
  deleteOtps(email: string, purpose: 'VERIFY_EMAIL' | 'RESET_PASSWORD'): Promise<void>;
}

export interface ProfileRepository {
  findByUserId(userId: string): Promise<IUserProfile | null>;
  upsertProfile(profile: IUserProfile): Promise<IUserProfile>;
}

export interface ExerciseFilter {
  q?: string;
  muscle?: string;
  equipment?: string;
  level?: string;
  page?: number;
  limit?: number;
}

export interface CatalogRepository {
  seedExercises(items: IExercise[]): Promise<number>;
  listExercises(filter: ExerciseFilter): Promise<{ items: IExercise[]; total: number }>;
  getAllExercises(): Promise<IExercise[]>;
  findExerciseById(id: string): Promise<IExercise | null>;
  seedFoods(items: IFoodItem[]): Promise<number>;
  searchFoods(query: string, userId: string | null, limit: number): Promise<IFoodItem[]>;
  findFoodByBarcode(barcode: string, userId: string | null): Promise<IFoodItem | null>;
  upsertGlobalFood(item: IFoodItem): Promise<void>;
}

export interface PlaylistRepository {
  findPlaylistById(playlistId: string): Promise<IPlaylist | null>;
  listUserPlaylists(userId: string): Promise<IPlaylist[]>;
  listPlaylistItems(playlistId: string, userId?: string): Promise<IPlaylistItem[]>;
  savePlaylistWithItems(playlist: IPlaylist, items: IPlaylistItem[]): Promise<void>;
  createSnapshot(snapshot: ISharedPlaylistSnapshot): Promise<ISharedPlaylistSnapshot>;
  findSnapshotByCode(shareCode: string): Promise<ISharedPlaylistSnapshot | null>;
}

export interface SyncCollectionRecord {
  _id: string;
  userId?: string | null;
  updatedAt: number;
  deletedAt?: number | null;
}

export interface SyncPushPayload {
  profile?: IUserProfile;
  playlists: IPlaylist[];
  playlistItems: IPlaylistItem[];
  foodItems: IFoodItem[];
  foodLogs: IFoodLog[];
  waterLogs: IWaterLog[];
  bodyMetricsLogs: IBodyMetricsLog[];
  workoutSessions: IWorkoutSession[];
  workoutSetLogs: IWorkoutSetLog[];
  scheduleRules: IScheduleRule[];
  scheduleOccurrences: IScheduleOccurrence[];
}

export interface SyncPushResult {
  applied: number;
  skippedStale: number;
  rejectedForbidden: number;
  serverTime: number;
}

export interface SyncPullResult {
  profile: IUserProfile | null;
  playlists: IPlaylist[];
  playlistItems: IPlaylistItem[];
  foodItems: IFoodItem[];
  foodLogs: IFoodLog[];
  waterLogs: IWaterLog[];
  bodyMetricsLogs: IBodyMetricsLog[];
  workoutSessions: IWorkoutSession[];
  workoutSetLogs: IWorkoutSetLog[];
  scheduleRules: IScheduleRule[];
  scheduleOccurrences: IScheduleOccurrence[];
  serverTime: number;
}

export interface SyncRepository {
  pushBatch(userId: string, payload: SyncPushPayload): Promise<SyncPushResult>;
  pullSince(userId: string, sinceUtcMs: number): Promise<SyncPullResult>;
  listRecentBodyMetrics(userId: string, limit: number): Promise<IBodyMetricsLog[]>;
  countRecentFoodLogDays(userId: string, sinceDate: string): Promise<number>;
}

export interface AppRepositories {
  auth: AuthRepository;
  profile: ProfileRepository;
  catalog: CatalogRepository;
  playlists: PlaylistRepository;
  sync: SyncRepository;
}
