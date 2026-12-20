import mongoose, { Schema } from 'mongoose';

export interface IExercise {
  _id: string; // free-exercise-db slug
  nameEn: string;
  nameAr: string;
  primaryMuscles: string[];
  secondaryMuscles: string[];
  equipment: string;
  level: string;
  category: string;
  instructionsEn: string[];
  instructionsAr: string[];
  imageUrls: string[];
  wgerVideoUrl: string | null;
  youtubeVideoId: string | null;
  contraindicatedInjuries: string[];
  attribution: string;
}

const exerciseSchema = new Schema<IExercise>(
  {
    _id: { type: String, required: true },
    nameEn: { type: String, required: true },
    nameAr: { type: String, required: true },
    primaryMuscles: { type: [String], default: [] },
    secondaryMuscles: { type: [String], default: [] },
    equipment: { type: String, default: 'body only' },
    level: { type: String, default: 'beginner' },
    category: { type: String, default: 'strength' },
    instructionsEn: { type: [String], default: [] },
    instructionsAr: { type: [String], default: [] },
    imageUrls: { type: [String], default: [] },
    wgerVideoUrl: { type: String, default: null },
    youtubeVideoId: { type: String, default: null },
    contraindicatedInjuries: { type: [String], default: [] },
    attribution: { type: String, default: 'free-exercise-db (Public Domain / Unlicense)' },
  },
  { versionKey: false },
);

exerciseSchema.index({ primaryMuscles: 1 });
exerciseSchema.index({ equipment: 1 });
exerciseSchema.index({ nameEn: 'text', nameAr: 'text' });

export const ExerciseModel =
  (mongoose.models.Exercise as mongoose.Model<IExercise> | undefined) ??
  mongoose.model<IExercise>('Exercise', exerciseSchema, 'exercises');
