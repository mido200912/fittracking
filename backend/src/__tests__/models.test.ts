import { describe, it, expect } from 'vitest';
import { UserModel, AuthOtpModel } from '../models/user.model.js';
import { UserProfileModel } from '../models/profile.model.js';
import { ExerciseModel } from '../models/exercise.model.js';
import {
  PlaylistModel,
  PlaylistItemModel,
  SharedPlaylistSnapshotModel,
} from '../models/playlist.model.js';
import { WorkoutSessionModel, WorkoutSetLogModel } from '../models/workout.model.js';
import {
  FoodItemModel,
  FoodLogModel,
  WaterLogModel,
  BodyMetricsLogModel,
} from '../models/nutrition.model.js';
import { ScheduleRuleModel, ScheduleOccurrenceModel } from '../models/schedule.model.js';

describe('MongoDB Mongoose Models & Indexes (All 15 Collections)', () => {
  it('defines UserModel with UUID _id, unique email, and sparse unique googleSub', async () => {
    const user = new UserModel({
      _id: '11111111-1111-4111-8111-111111111111',
      email: 'gym@fittrack.ai',
      passwordHash: '$argon2id$hash',
    });
    await expect(user.validate()).resolves.toBeUndefined();

    const indexes = UserModel.schema.indexes();
    const hasEmailUnique = indexes.some(([fields, opts]) => fields.email === 1 && opts?.unique === true);
    const hasGoogleSparse = indexes.some(
      ([fields, opts]) => fields.googleSub === 1 && opts?.unique === true && opts?.sparse === true,
    );
    expect(hasEmailUnique).toBe(true);
    expect(hasGoogleSparse).toBe(true);
  });

  it('defines AuthOtpModel with MongoDB TTL index on expiresAt (expireAfterSeconds: 0)', async () => {
    const otp = new AuthOtpModel({
      email: 'gym@fittrack.ai',
      purpose: 'VERIFY_EMAIL',
      codeHash: 'hashed-otp',
      expiresAt: new Date(Date.now() + 600_000),
    });
    await expect(otp.validate()).resolves.toBeUndefined();

    const indexes = AuthOtpModel.schema.indexes();
    const hasTtl = indexes.some(
      ([fields, opts]) => fields.expiresAt === 1 && opts?.expireAfterSeconds === 0,
    );
    expect(hasTtl).toBe(true);
  });

  it('defines UserProfileModel with injuries, allergies, waterReminder, and macro targets', async () => {
    const profile = new UserProfileModel({
      _id: '11111111-1111-4111-8111-111111111111',
      name: 'Ahmed',
      gender: 'MALE',
      birthYear: 1998,
      heightCm: 180,
      weightKg: 82,
      activityLevel: 'MODERATE',
      goal: 'CUT',
      injuries: ['KNEE'],
      allergies: ['DAIRY'],
      updatedAt: Date.now(),
    });
    await expect(profile.validate()).resolves.toBeUndefined();
    expect(profile.waterReminder.intervalMin).toBe(120);
  });

  it('defines Exercise, Playlist, PlaylistItem, SharedPlaylistSnapshot, Workout, Nutrition, and Schedule models with sync & unique indexes', async () => {
    const ex = new ExerciseModel({
      _id: 'Pushups',
      nameEn: 'Pushups',
      nameAr: 'تمرين الضغط',
      primaryMuscles: ['chest'],
      equipment: 'body only',
    });
    await expect(ex.validate()).resolves.toBeUndefined();

    const playlist = new PlaylistModel({
      _id: '22222222-2222-4222-8222-222222222222',
      userId: '11111111-1111-4111-8111-111111111111',
      type: 'WORKOUT',
      programGroupId: '33333333-3333-4333-8333-333333333333',
      dayIndex: 1,
      title: 'Push Day',
      source: 'AI',
      updatedAt: Date.now(),
    });
    await expect(playlist.validate()).resolves.toBeUndefined();

    const item = new PlaylistItemModel({
      _id: '44444444-4444-4444-8444-444444444444',
      userId: '11111111-1111-4111-8111-111111111111',
      playlistId: playlist._id,
      position: 0,
      itemType: 'EXERCISE',
      exerciseId: 'Pushups',
      title: 'Pushups',
      payload: { sets: 3, repsRange: '12-15', restSeconds: 60 },
      updatedAt: Date.now(),
    });
    await expect(item.validate()).resolves.toBeUndefined();

    const snap = new SharedPlaylistSnapshotModel({
      _id: 'FT-AB12CD',
      type: 'WORKOUT',
      title: 'Push Day',
      itemsSnapshot: [{ position: 0, title: 'Pushups' }],
    });
    await expect(snap.validate()).resolves.toBeUndefined();

    const session = new WorkoutSessionModel({
      _id: '55555555-5555-4555-8555-555555555555',
      userId: '11111111-1111-4111-8111-111111111111',
      startedAt: Date.now(),
      updatedAt: Date.now(),
    });
    await expect(session.validate()).resolves.toBeUndefined();

    const setLog = new WorkoutSetLogModel({
      _id: '66666666-6666-4666-8666-666666666666',
      userId: '11111111-1111-4111-8111-111111111111',
      sessionId: session._id,
      exerciseId: 'Pushups',
      setNumber: 1,
      weightKg: 0,
      reps: 15,
      updatedAt: Date.now(),
    });
    await expect(setLog.validate()).resolves.toBeUndefined();

    const food = new FoodItemModel({
      _id: 'ar-foul',
      nameEn: 'Foul',
      nameAr: 'فول مدمس',
      source: 'LOCAL_AR',
      servingSizeG: 150,
      caloriesPer100g: 110,
      proteinPer100g: 7.6,
      carbsPer100g: 19.6,
      fatPer100g: 0.4,
      updatedAt: Date.now(),
    });
    await expect(food.validate()).resolves.toBeUndefined();

    const foodLog = new FoodLogModel({
      _id: '77777777-7777-4777-8777-777777777777',
      userId: '11111111-1111-4111-8111-111111111111',
      logDate: '2026-12-20',
      mealSlot: 'BREAKFAST',
      foodName: 'فول مدمس',
      grams: 150,
      calories: 165,
      proteinG: 11.4,
      carbsG: 29.4,
      fatG: 0.6,
      updatedAt: Date.now(),
    });
    await expect(foodLog.validate()).resolves.toBeUndefined();

    const waterLog = new WaterLogModel({
      _id: '88888888-8888-4888-8888-888888888888',
      userId: '11111111-1111-4111-8111-111111111111',
      logDate: '2026-12-20',
      amountMl: 500,
      loggedAt: Date.now(),
      updatedAt: Date.now(),
    });
    await expect(waterLog.validate()).resolves.toBeUndefined();

    const metrics = new BodyMetricsLogModel({
      _id: '99999999-9999-4999-8999-999999999999',
      userId: '11111111-1111-4111-8111-111111111111',
      logDate: '2026-12-20',
      weightKg: 81.5,
      updatedAt: Date.now(),
    });
    await expect(metrics.validate()).resolves.toBeUndefined();

    const rule = new ScheduleRuleModel({
      _id: 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
      userId: '11111111-1111-4111-8111-111111111111',
      eventType: 'WORKOUT',
      title: 'Push Day',
      playlistId: playlist._id,
      startDate: '2026-12-20',
      scheduledTime: '18:00',
      recurrenceDaysMask: 42,
      updatedAt: Date.now(),
    });
    await expect(rule.validate()).resolves.toBeUndefined();

    const occ = new ScheduleOccurrenceModel({
      _id: 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb',
      userId: '11111111-1111-4111-8111-111111111111',
      ruleId: rule._id,
      occurrenceDate: '2026-12-20',
      status: 'COMPLETED',
      updatedAt: Date.now(),
    });
    await expect(occ.validate()).resolves.toBeUndefined();

    const occIndexes = ScheduleOccurrenceModel.schema.indexes();
    const hasUniqueRuleDate = occIndexes.some(
      ([fields, opts]) => fields.ruleId === 1 && fields.occurrenceDate === 1 && opts?.unique === true,
    );
    expect(hasUniqueRuleDate).toBe(true);
  });
});
