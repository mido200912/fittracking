import mongoose, { Schema } from 'mongoose';

export interface IFoodItem {
  _id: string;
  userId: string | null; // null = global catalog, non-null = private user food
  barcode?: string | null;
  nameEn: string;
  nameAr: string;
  source: 'LOCAL_AR' | 'OFF' | 'USDA' | 'USER';
  servingSizeG: number;
  caloriesPer100g: number;
  proteinPer100g: number;
  carbsPer100g: number;
  fatPer100g: number;
  createdAt: number;
  updatedAt: number;
  deletedAt: number | null;
}

const foodItemSchema = new Schema<IFoodItem>(
  {
    _id: { type: String, required: true },
    userId: { type: String, default: null },
    barcode: { type: String, default: undefined },
    nameEn: { type: String, required: true },
    nameAr: { type: String, required: true },
    source: { type: String, enum: ['LOCAL_AR', 'OFF', 'USDA', 'USER'], required: true },
    servingSizeG: { type: Number, default: 100 },
    caloriesPer100g: { type: Number, required: true },
    proteinPer100g: { type: Number, required: true },
    carbsPer100g: { type: Number, required: true },
    fatPer100g: { type: Number, required: true },
    createdAt: { type: Number, default: () => Date.now() },
    updatedAt: { type: Number, required: true },
    deletedAt: { type: Number, default: null },
  },
  { versionKey: false },
);

foodItemSchema.index({ barcode: 1 }, { sparse: true });
foodItemSchema.index({ userId: 1, updatedAt: 1 });
foodItemSchema.index({ nameEn: 'text', nameAr: 'text' });

export interface IFoodLog {
  _id: string;
  userId: string;
  logDate: string; // YYYY-MM-DD
  mealSlot: 'BREAKFAST' | 'LUNCH' | 'DINNER' | 'SNACK';
  foodName: string;
  foodItemId: string | null;
  grams: number;
  calories: number;
  proteinG: number;
  carbsG: number;
  fatG: number;
  isAiEstimated: boolean;
  createdAt: number;
  updatedAt: number;
  deletedAt: number | null;
}

const foodLogSchema = new Schema<IFoodLog>(
  {
    _id: { type: String, required: true },
    userId: { type: String, required: true },
    logDate: { type: String, required: true },
    mealSlot: { type: String, enum: ['BREAKFAST', 'LUNCH', 'DINNER', 'SNACK'], required: true },
    foodName: { type: String, required: true },
    foodItemId: { type: String, default: null },
    grams: { type: Number, required: true },
    calories: { type: Number, required: true },
    proteinG: { type: Number, required: true },
    carbsG: { type: Number, required: true },
    fatG: { type: Number, required: true },
    isAiEstimated: { type: Boolean, default: false },
    createdAt: { type: Number, default: () => Date.now() },
    updatedAt: { type: Number, required: true },
    deletedAt: { type: Number, default: null },
  },
  { versionKey: false },
);

foodLogSchema.index({ userId: 1, logDate: 1 });
foodLogSchema.index({ userId: 1, updatedAt: 1 });

export interface IWaterLog {
  _id: string;
  userId: string;
  logDate: string;
  amountMl: number;
  loggedAt: number;
  createdAt: number;
  updatedAt: number;
  deletedAt: number | null;
}

const waterLogSchema = new Schema<IWaterLog>(
  {
    _id: { type: String, required: true },
    userId: { type: String, required: true },
    logDate: { type: String, required: true },
    amountMl: { type: Number, required: true },
    loggedAt: { type: Number, required: true },
    createdAt: { type: Number, default: () => Date.now() },
    updatedAt: { type: Number, required: true },
    deletedAt: { type: Number, default: null },
  },
  { versionKey: false },
);

waterLogSchema.index({ userId: 1, logDate: 1 });
waterLogSchema.index({ userId: 1, updatedAt: 1 });

export interface IBodyMetricsLog {
  _id: string;
  userId: string;
  logDate: string;
  weightKg: number;
  waistCm: number | null;
  chestCm: number | null;
  armCm: number | null;
  createdAt: number;
  updatedAt: number;
  deletedAt: number | null;
}

const bodyMetricsLogSchema = new Schema<IBodyMetricsLog>(
  {
    _id: { type: String, required: true },
    userId: { type: String, required: true },
    logDate: { type: String, required: true },
    weightKg: { type: Number, required: true },
    waistCm: { type: Number, default: null },
    chestCm: { type: Number, default: null },
    armCm: { type: Number, default: null },
    createdAt: { type: Number, default: () => Date.now() },
    updatedAt: { type: Number, required: true },
    deletedAt: { type: Number, default: null },
  },
  { versionKey: false },
);

bodyMetricsLogSchema.index({ userId: 1, logDate: -1 });
bodyMetricsLogSchema.index({ userId: 1, updatedAt: 1 });

export const FoodItemModel =
  (mongoose.models.FoodItem as mongoose.Model<IFoodItem> | undefined) ??
  mongoose.model<IFoodItem>('FoodItem', foodItemSchema, 'food_items');

export const FoodLogModel =
  (mongoose.models.FoodLog as mongoose.Model<IFoodLog> | undefined) ??
  mongoose.model<IFoodLog>('FoodLog', foodLogSchema, 'food_logs');

export const WaterLogModel =
  (mongoose.models.WaterLog as mongoose.Model<IWaterLog> | undefined) ??
  mongoose.model<IWaterLog>('WaterLog', waterLogSchema, 'water_logs');

export const BodyMetricsLogModel =
  (mongoose.models.BodyMetricsLog as mongoose.Model<IBodyMetricsLog> | undefined) ??
  mongoose.model<IBodyMetricsLog>('BodyMetricsLog', bodyMetricsLogSchema, 'body_metrics_logs');
