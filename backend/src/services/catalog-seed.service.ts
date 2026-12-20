import fs from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import type { IExercise } from '../models/exercise.model.js';
import type { IFoodItem } from '../models/nutrition.model.js';
import type { CatalogRepository } from '../repositories/types.js';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const DATA_DIR = path.resolve(__dirname, '../../data');

interface RawArabicFood {
  _id: string;
  nameEn: string;
  nameAr: string;
  servingSizeG: number;
  caloriesPer100g: number;
  proteinPer100g: number;
  carbsPer100g: number;
  fatPer100g: number;
}

export async function loadStarterExercises(): Promise<IExercise[]> {
  const raw = await fs.readFile(path.join(DATA_DIR, 'exercises-starter.json'), 'utf-8');
  return JSON.parse(raw) as IExercise[];
}

export async function loadStarterArabicFoods(): Promise<IFoodItem[]> {
  const raw = await fs.readFile(path.join(DATA_DIR, 'arabic-foods.json'), 'utf-8');
  const parsed = JSON.parse(raw) as RawArabicFood[];
  const now = Date.now();
  return parsed.map((item) => ({
    ...item,
    userId: null,
    barcode: null,
    source: 'LOCAL_AR',
    createdAt: now,
    updatedAt: now,
    deletedAt: null,
  }));
}

export async function seedStarterCatalog(
  catalogRepo: CatalogRepository,
): Promise<{ exercises: number; foods: number }> {
  const [exercises, foods] = await Promise.all([loadStarterExercises(), loadStarterArabicFoods()]);
  const [exCount, foodCount] = await Promise.all([
    catalogRepo.seedExercises(exercises),
    catalogRepo.seedFoods(foods),
  ]);
  return { exercises: exCount, foods: foodCount };
}
