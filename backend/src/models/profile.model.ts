import mongoose, { Schema } from 'mongoose';

export interface IWaterReminderConfig {
  enabled: boolean;
  startTime: string;
  endTime: string;
  intervalMin: number;
}

export interface IUserProfile {
  _id: string; // Equals userId
  name: string;
  gender: 'MALE' | 'FEMALE';
  birthYear: number;
  heightCm: number;
  weightKg: number;
  activityLevel: 'SEDENTARY' | 'LIGHT' | 'MODERATE' | 'ACTIVE' | 'ATHLETE';
  goal: 'CUT' | 'MAINTAIN' | 'BULK';
  splitPreference: 'AUTO' | 'FULL_BODY' | 'UPPER_LOWER' | 'PPL' | 'BRO_SPLIT';
  equipment: string[];
  injuries: string[];
  allergies: string[];
  dietType: 'BALANCED' | 'HIGH_PROTEIN' | 'LOW_CARB' | 'KETO' | 'VEGETARIAN' | 'BUDGET_EGYPT';
  dailyCalories: number;
  dailyProteinG: number;
  dailyCarbsG: number;
  dailyFatG: number;
  dailyWaterMl: number;
  waterReminder: IWaterReminderConfig;
  language: 'ar' | 'en';
  onboardingDone?: boolean;
  updatedAt: number;
}

const waterReminderSchema = new Schema<IWaterReminderConfig>(
  {
    enabled: { type: Boolean, default: true },
    startTime: { type: String, default: '08:00' },
    endTime: { type: String, default: '22:00' },
    intervalMin: { type: Number, default: 120 },
  },
  { _id: false },
);

const userProfileSchema = new Schema<IUserProfile>(
  {
    _id: { type: String, required: true },
    name: { type: String, default: '' },
    gender: { type: String, enum: ['MALE', 'FEMALE'], default: 'MALE' },
    birthYear: { type: Number, default: 1998 },
    heightCm: { type: Number, default: 175 },
    weightKg: { type: Number, default: 75 },
    activityLevel: {
      type: String,
      enum: ['SEDENTARY', 'LIGHT', 'MODERATE', 'ACTIVE', 'ATHLETE'],
      default: 'MODERATE',
    },
    goal: { type: String, enum: ['CUT', 'MAINTAIN', 'BULK'], default: 'MAINTAIN' },
    splitPreference: {
      type: String,
      enum: ['AUTO', 'FULL_BODY', 'UPPER_LOWER', 'PPL', 'BRO_SPLIT'],
      default: 'AUTO',
    },
    equipment: { type: [String], default: ['barbell', 'dumbbell', 'cable', 'machine', 'body only'] },
    injuries: { type: [String], default: [] },
    allergies: { type: [String], default: [] },
    dietType: {
      type: String,
      enum: ['BALANCED', 'HIGH_PROTEIN', 'LOW_CARB', 'KETO', 'VEGETARIAN', 'BUDGET_EGYPT'],
      default: 'BALANCED',
    },
    dailyCalories: { type: Number, default: 2200 },
    dailyProteinG: { type: Number, default: 140 },
    dailyCarbsG: { type: Number, default: 250 },
    dailyFatG: { type: Number, default: 61 },
    dailyWaterMl: { type: Number, default: 2625 },
    waterReminder: { type: waterReminderSchema, default: () => ({}) },
    language: { type: String, enum: ['ar', 'en'], default: 'en' },
    onboardingDone: { type: Boolean, default: false },
    updatedAt: { type: Number, default: () => Date.now() },
  },
  { versionKey: false },
);

export const UserProfileModel =
  (mongoose.models.UserProfile as mongoose.Model<IUserProfile> | undefined) ??
  mongoose.model<IUserProfile>('UserProfile', userProfileSchema, 'user_profiles');
