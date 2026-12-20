import type { IncomingMessage, ServerResponse } from 'node:http';
import mongoose from 'mongoose';
import { loadEnv } from '../src/config/env.js';
import { connectDatabase } from '../src/config/database.js';
import { createApp } from '../src/app.js';
import { ExerciseModel } from '../src/models/exercise.model.js';
import { createMongoRepositories } from '../src/repositories/mongo.repositories.js';
import { seedStarterCatalog } from '../src/services/catalog-seed.service.js';

let appInstance: ReturnType<typeof createApp> | null = null;
let connectPromise: Promise<void> | null = null;
let seedChecked = false;

async function ensureReady() {
  const env = loadEnv();

  if (mongoose.connection.readyState !== 1) {
    if (!connectPromise) {
      connectPromise = connectDatabase(env.mongodbUri).catch((err) => {
        connectPromise = null;
        throw err;
      });
    }
    await connectPromise;
  }

  if (!seedChecked) {
    seedChecked = true;
    const count = await ExerciseModel.countDocuments();
    if (count === 0) {
      const repos = createMongoRepositories();
      await seedStarterCatalog(repos.catalog);
    }
  }

  if (!appInstance) {
    appInstance = createApp({ env });
  }
  return appInstance;
}

export default async function handler(req: IncomingMessage, res: ServerResponse): Promise<void> {
  const app = await ensureReady();
  app(req as never, res as never);
}
