import fs from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { loadEnv } from '../src/config/env.js';
import { connectDatabase, disconnectDatabase } from '../src/config/database.js';
import { createMongoRepositories } from '../src/repositories/mongo.repositories.js';
import {
  loadStarterArabicFoods,
  loadStarterExercises,
} from '../src/services/catalog-seed.service.js';
import type { IExercise } from '../src/models/exercise.model.js';

const FREE_EXERCISE_DB_URL =
  'https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/dist/exercises.json';
const IMAGE_CDN_PREFIX =
  'https://cdn.jsdelivr.net/gh/yuhonas/free-exercise-db@main/exercises';

interface FreeExerciseRaw {
  id: string;
  name: string;
  primaryMuscles?: string[];
  secondaryMuscles?: string[];
  equipment?: string | null;
  level?: string;
  category?: string;
  instructions?: string[];
  images?: string[];
}

async function fetchFullFreeExerciseDb(starter: IExercise[]): Promise<IExercise[]> {
  const starterById = new Map(starter.map((e) => [e._id, e]));
  try {
    const res = await fetch(FREE_EXERCISE_DB_URL);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const list = (await res.json()) as FreeExerciseRaw[];
    return list.map((raw) => {
      const curated = starterById.get(raw.id);
      return {
        _id: raw.id,
        nameEn: raw.name,
        nameAr: curated?.nameAr ?? raw.name,
        primaryMuscles: raw.primaryMuscles ?? [],
        secondaryMuscles: raw.secondaryMuscles ?? [],
        equipment: raw.equipment ?? 'body only',
        level: raw.level ?? 'beginner',
        category: raw.category ?? 'strength',
        instructionsEn: raw.instructions ?? [],
        instructionsAr: curated?.instructionsAr ?? raw.instructions ?? [],
        imageUrls: (raw.images ?? []).map((img) => `${IMAGE_CDN_PREFIX}/${img}`),
        wgerVideoUrl: curated?.wgerVideoUrl ?? null,
        youtubeVideoId: curated?.youtubeVideoId ?? null,
        contraindicatedInjuries: curated?.contraindicatedInjuries ?? [],
        attribution: 'free-exercise-db (Public Domain / Unlicense)',
      };
    });
  } catch (err) {
    console.warn('[Seed] Remote free-exercise-db fetch skipped, using curated starter set:', err);
    return starter;
  }
}

async function main(): Promise<void> {
  const env = loadEnv();
  const useFull = process.argv.includes('--full');
  const exportAndroid = process.argv.includes('--export-android');

  const starterExercises = await loadStarterExercises();
  const exercises = useFull ? await fetchFullFreeExerciseDb(starterExercises) : starterExercises;
  const foods = await loadStarterArabicFoods();

  await connectDatabase(env.mongodbUri);
  const repos = createMongoRepositories();
  const exCount = await repos.catalog.seedExercises(exercises);
  const foodCount = await repos.catalog.seedFoods(foods);
  console.info(`[Seed] Seeded ${exCount} exercises and ${foodCount} Egyptian/Arabic foods into MongoDB.`);

  if (exportAndroid) {
    const __dirname = path.dirname(fileURLToPath(import.meta.url));
    const assetsDir = path.resolve(__dirname, '../../android/app/src/main/assets');
    await fs.mkdir(assetsDir, { recursive: true });
    await fs.writeFile(path.join(assetsDir, 'exercises_seed.json'), JSON.stringify(exercises));
    await fs.writeFile(path.join(assetsDir, 'arabic_foods_seed.json'), JSON.stringify(foods));
    console.info(`[Seed] Exported offline Android JSON assets to ${assetsDir}`);
  }

  await disconnectDatabase();
}

main().catch((err) => {
  console.error('[Seed] Failed:', err);
  process.exit(1);
});
