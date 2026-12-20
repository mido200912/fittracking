import fs from 'node:fs';
import path from 'node:path';
import { MongoMemoryServer } from 'mongodb-memory-server';
import mongoose from 'mongoose';
import { beforeAll, afterAll, beforeEach } from 'vitest';

let sharedServer: MongoMemoryServer | undefined;

function resolveCachedBinary(): string | undefined {
  if (process.env.MONGOMS_SYSTEM_BINARY && fs.existsSync(process.env.MONGOMS_SYSTEM_BINARY)) {
    return process.env.MONGOMS_SYSTEM_BINARY;
  }
  const localBinary = path.resolve(
    process.cwd(),
    'node_modules/.cache/mongodb-memory-server/mongod.exe',
  );
  if (fs.existsSync(localBinary)) {
    return localBinary;
  }
  return undefined;
}

export function useMongoMemoryServer(): void {
  beforeAll(async () => {
    mongoose.set('strictQuery', true);
    mongoose.set('sanitizeFilter', true);
    if (!sharedServer) {
      const systemBinary = resolveCachedBinary();
      sharedServer = await MongoMemoryServer.create(
        systemBinary ? { binary: { systemBinary } } : undefined,
      );
    }
    if (mongoose.connection.readyState === 0) {
      await mongoose.connect(sharedServer.getUri());
    }
  });

  beforeEach(async () => {
    const collections = mongoose.connection.collections;
    for (const collection of Object.values(collections)) {
      await collection.deleteMany({});
    }
  });

  afterAll(async () => {
    if (mongoose.connection.readyState !== 0) {
      await mongoose.disconnect();
    }
    if (sharedServer) {
      await sharedServer.stop();
      sharedServer = undefined;
    }
  });
}
