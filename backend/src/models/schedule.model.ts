import mongoose, { Schema } from 'mongoose';

export interface IScheduleRule {
  _id: string;
  userId: string;
  eventType: 'WORKOUT' | 'MEAL';
  title: string;
  playlistId: string | null;
  playlistItemId: string | null;
  mealSlot: 'BREAKFAST' | 'LUNCH' | 'DINNER' | 'SNACK' | null;
  macroSnapshot: Record<string, unknown> | null;
  startDate: string; // YYYY-MM-DD
  scheduledTime: string; // HH:mm
  recurrenceDaysMask: number; // 0 = one-off, bitmask Sun=1..Sat=64
  reminderEnabled: boolean;
  createdAt: number;
  updatedAt: number;
  deletedAt: number | null;
}

const scheduleRuleSchema = new Schema<IScheduleRule>(
  {
    _id: { type: String, required: true },
    userId: { type: String, required: true },
    eventType: { type: String, enum: ['WORKOUT', 'MEAL'], required: true },
    title: { type: String, required: true },
    playlistId: { type: String, default: null },
    playlistItemId: { type: String, default: null },
    mealSlot: {
      type: String,
      enum: ['BREAKFAST', 'LUNCH', 'DINNER', 'SNACK'],
      default: null,
    },
    macroSnapshot: { type: Schema.Types.Mixed, default: null },
    startDate: { type: String, required: true },
    scheduledTime: { type: String, required: true },
    recurrenceDaysMask: { type: Number, default: 0 },
    reminderEnabled: { type: Boolean, default: true },
    createdAt: { type: Number, default: () => Date.now() },
    updatedAt: { type: Number, required: true },
    deletedAt: { type: Number, default: null },
  },
  { versionKey: false },
);

scheduleRuleSchema.index({ userId: 1, updatedAt: 1 });

export interface IScheduleOccurrence {
  _id: string;
  userId: string;
  ruleId: string;
  occurrenceDate: string; // YYYY-MM-DD
  status: 'PENDING' | 'COMPLETED' | 'SKIPPED';
  rescheduledTime: string | null;
  linkedLogId: string | null;
  createdAt: number;
  updatedAt: number;
  deletedAt: number | null;
}

const scheduleOccurrenceSchema = new Schema<IScheduleOccurrence>(
  {
    _id: { type: String, required: true },
    userId: { type: String, required: true },
    ruleId: { type: String, required: true },
    occurrenceDate: { type: String, required: true },
    status: { type: String, enum: ['PENDING', 'COMPLETED', 'SKIPPED'], default: 'PENDING' },
    rescheduledTime: { type: String, default: null },
    linkedLogId: { type: String, default: null },
    createdAt: { type: Number, default: () => Date.now() },
    updatedAt: { type: Number, required: true },
    deletedAt: { type: Number, default: null },
  },
  { versionKey: false },
);

scheduleOccurrenceSchema.index({ userId: 1, ruleId: 1, occurrenceDate: 1 }, { unique: true });
scheduleOccurrenceSchema.index({ userId: 1, occurrenceDate: 1 });
scheduleOccurrenceSchema.index({ userId: 1, updatedAt: 1 });

export const ScheduleRuleModel =
  (mongoose.models.ScheduleRule as mongoose.Model<IScheduleRule> | undefined) ??
  mongoose.model<IScheduleRule>('ScheduleRule', scheduleRuleSchema, 'schedule_rules');

export const ScheduleOccurrenceModel =
  (mongoose.models.ScheduleOccurrence as mongoose.Model<IScheduleOccurrence> | undefined) ??
  mongoose.model<IScheduleOccurrence>(
    'ScheduleOccurrence',
    scheduleOccurrenceSchema,
    'schedule_occurrences',
  );
