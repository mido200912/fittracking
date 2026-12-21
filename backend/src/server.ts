import { loadEnv } from './config/env.js';
import { connectDatabase, disconnectDatabase } from './config/database.js';
import { createApp } from './app.js';

async function bootstrap(): Promise<void> {
  const env = loadEnv();
  await connectDatabase(env.mongodbUri);
  console.info('[FitTrack] Connected to MongoDB');

  let nerveMiddleware: ((app: ReturnType<typeof createApp>) => void) | undefined;
  let nerveErrorHook: ((app: ReturnType<typeof createApp>) => void) | undefined;

  if (env.nodeEnv === 'development' && process.env.NERVE_DISABLED !== '1') {
    try {
      const modName = 'nerve-xray';
      const nerveMod = (await import(modName)) as {
        nerve?: ((opts: { port?: number; autoOpen?: boolean }) => Parameters<ReturnType<typeof createApp>['use']>[0]) & {
          errorHandler: () => Parameters<ReturnType<typeof createApp>['use']>[0];
        };
      };
      if (nerveMod.nerve) {
        const n = nerveMod.nerve;
        const nervePort = Number(process.env.NERVE_PORT) || 4319;
        nerveMiddleware = (app) => {
          app.use(n({ port: nervePort, autoOpen: false }));
        };
        nerveErrorHook = (app) => {
          app.use(n.errorHandler());
        };
      }
    } catch {
      // nerve-xray is an optional devDependency; skip silently if unavailable
    }
  }

  const app = createApp({
    env,
    beforeRoutes: nerveMiddleware,
    beforeErrorHandler: nerveErrorHook,
  });
  const server = app.listen(env.port, () => {
    console.info(`[FitTrack] API listening on http://localhost:${env.port} (${env.nodeEnv})`);
  });

  const shutdown = (signal: string) => {
    console.info(`[FitTrack] Received ${signal}, shutting down gracefully...`);
    server.close(async () => {
      await disconnectDatabase();
      process.exit(0);
    });
    setTimeout(() => process.exit(1), 10_000).unref();
  };

  process.on('SIGTERM', () => shutdown('SIGTERM'));
  process.on('SIGINT', () => shutdown('SIGINT'));
}

if (process.env.NODE_ENV !== 'test') {
  bootstrap().catch((err) => {
    console.error('[FitTrack] Startup failed:', err);
    process.exit(1);
  });
}
