import mongoose, { Schema } from 'mongoose';

export interface IWorkoutSession {
  _id: string;
  userId: string;
  playlistId: string | null;
  startedAt: number;
  endedAt: number | null;
  totalVolumeKg: number;
  notes: string;
  createdAt: number;
  updatedAt: number;
  deletedAt: number | null;
}

const workoutSessionSchema = new Schema<IWorkoutSession>(
  {
    _id: { type: String, required: true },
    userId: { type: String, required: true },
    playlistId: { type: String, default: null },
    startedAt: { type: Number, required: true },
    endedAt: { type: Number, default: null },
    totalVolumeKg: { type: Number, default: 0 },
    notes: { type: String, default: '' },
    createdAt: { type: Number, default: () => Date.now() },
    updatedAt: { type: Number, required: true },
    deletedAt: { type: Number, default: null },
  },
  { versionKey: false },
);

workoutSessionSchema.index({ userId: 1, startedAt: -1 });
workoutSessionSchema.index({ userId: 1, updatedAt: 1 });

export interface IWorkoutSetLog {
  _id: string;
  userId: string;
  sessionId: string;
  exerciseId: string;
  setNumber: number;
  weightKg: number;
  reps: number;
  completed: boolean;
  createdAt: number;
  updatedAt: number;
  deletedAt: number | null;
}

const workoutSetLogSchema = new Schema<IWorkoutSetLog>(
  {
    _id: { type: String, required: true },
    userId: { type: String, required: true },
    sessionId: { type: String, required: true },
    exerciseId: { type: String, required: true },
    setNumber: { type: Number, required: true },
    weightKg: { type: Number, required: true },
    reps: { type: Number, required: true },
    completed: { type: Boolean, default: true },
    createdAt: { type: Number, default: () => Date.now() },
    updatedAt: { type: Number, required: true },
    deletedAt: { type: Number, default: null },
  },
  { versionKey: false },
);

workoutSetLogSchema.index({ userId: 1, exerciseId: 1, updatedAt: -1 });
workoutSetLogSchema.index({ sessionId: 1 });
workoutSetLogSchema.index({ userId: 1, updatedAt: 1 });

export const WorkoutSessionModel =
  (mongoose.models.WorkoutSession as mongoose.Model<IWorkoutSession> | undefined) ??
  mongoose.model<IWorkoutSession>('WorkoutSession', workoutSessionSchema, 'workout_sessions');

export const WorkoutSetLogModel =
  (mongoose.models.WorkoutSetLog as mongoose.Model<IWorkoutSetLog> | undefined) ??
  mongoose.model<IWorkoutSetLog>('WorkoutSetLog', workoutSetLogSchema, 'workout_set_logs');
