import express, { type Express, type Request, type Response } from 'express';
import helmet from 'helmet';
import cors from 'cors';
import { loadEnv, type AppEnv } from './config/env.js';
import { getDatabaseStatus } from './config/database.js';
import { createStore, type KeyValueStore } from './config/store.js';
import { createMongoRepositories } from './repositories/mongo.repositories.js';
import type { AppRepositories } from './repositories/types.js';
import { createEmailService, type EmailService } from './services/email.service.js';
import { createAuthMiddlewares } from './middlewares/auth.middleware.js';
import { errorMiddleware } from './middlewares/error.middleware.js';
import { AuthService, type GoogleTokenVerifier } from './modules/auth/auth.service.js';
import {
  createAuthRouter,
  createPublicAccountDeletionRouter,
} from './modules/auth/auth.routes.js';
import { FoodExternalService } from './modules/catalog/food-external.service.js';
import { createCatalogRouter } from './modules/catalog/catalog.routes.js';
import { createProfileRouter } from './modules/profile/profile.routes.js';
import { createSyncRouter } from './modules/sync/sync.routes.js';
import { AiRouterService } from './modules/ai/ai-router.service.js';
import { QuotaShieldService } from './modules/ai/quota-shield.service.js';
import { OverpassService } from './modules/ai/overpass.service.js';
import { AiCoachService } from './modules/ai/ai-coach.service.js';
import { createAiRouter } from './modules/ai/ai.routes.js';
import { PlaylistsService } from './modules/playlists/playlists.service.js';
import {
  createPlaylistsApiRouter,
  createPublicSharingRouter,
} from './modules/playlists/playlists.routes.js';

export interface AppDependencies {
  env?: AppEnv;
  store?: KeyValueStore;
  repos?: AppRepositories;
  emailService?: EmailService;
  googleVerifier?: GoogleTokenVerifier;
  aiFetchFn?: typeof fetch;
  externalFetchFn?: typeof fetch;
  beforeRoutes?: (app: Express) => void;
  beforeErrorHandler?: (app: Express) => void;
  extraMounts?: (ctx: {
    app: Express;
    env: AppEnv;
    store: KeyValueStore;
    repos: AppRepositories;
    aiRouter: AiRouterService;
    requireAuth: ReturnType<typeof createAuthMiddlewares>['requireAuth'];
    requireVerifiedUser: ReturnType<typeof createAuthMiddlewares>['requireVerifiedUser'];
    optionalAuth: ReturnType<typeof createAuthMiddlewares>['optionalAuth'];
  }) => void;
}

export function createApp(deps: AppDependencies = {}): Express {
  const env = deps.env ?? loadEnv();
  const store = deps.store ?? createStore(env);
  const repos = deps.repos ?? createMongoRepositories();
  const emailService = deps.emailService ?? createEmailService(env);
  const aiRouter = new AiRouterService(env, store, deps.aiFetchFn);
  const { requireAuth, requireVerifiedUser, optionalAuth } = createAuthMiddlewares(env, repos.auth);

  const authService = new AuthService({
    env,
    store,
    authRepo: repos.auth,
    profileRepo: repos.profile,
    emailService,
    googleVerifier: deps.googleVerifier,
    fetchFn: deps.externalFetchFn,
  });

  const foodExternal = new FoodExternalService(env.usdaApiKey, store, deps.externalFetchFn);
  const quotaShield = new QuotaShieldService(store);
  const overpass = new OverpassService(store, deps.externalFetchFn);
  const aiCoach = new AiCoachService({
    aiRouter,
    quotaShield,
    overpass,
    catalogRepo: repos.catalog,
    profileRepo: repos.profile,
    playlistRepo: repos.playlists,
    syncRepo: repos.sync,
  });
  const playlistsService = new PlaylistsService(env, repos.playlists);

  const app = express();
  const helmetMiddleware =
    (helmet as unknown as { default?: () => express.RequestHandler }).default ??
    (helmet as unknown as () => express.RequestHandler);
  app.use(helmetMiddleware());
  const isWildcardCors = env.corsOrigins.includes('*');
  app.use(
    cors({
      origin: isWildcardCors ? '*' : env.corsOrigins,
      credentials: !isWildcardCors,
    }),
  );
  app.use(express.json({ limit: '50kb' }));
  app.use(express.urlencoded({ extended: false, limit: '10kb' }));

  if (deps.beforeRoutes) {
    deps.beforeRoutes(app);
  }

  app.get('/', (_req: Request, res: Response) => {
    res.status(200).json({ app: 'KINETIC API', status: 'ok' });
  });

  app.get('/api/v1/health', async (_req: Request, res: Response) => {
    const aiPool = await aiRouter.getPoolStatus();
    res.status(200).json({
      status: 'ok',
      database: getDatabaseStatus(),
      aiPool,
      timestamp: new Date().toISOString(),
    });
  });

  app.use('/api/v1/auth', createAuthRouter(authService, requireAuth));
  app.use('/api/v1/profile', createProfileRouter({ profileRepo: repos.profile, requireAuth }));
  app.use('/api/v1/sync', createSyncRouter({ syncRepo: repos.sync, requireAuth }));
  app.use('/api/v1/ai', createAiRouter({ aiCoach, requireVerifiedUser }));
  app.use('/api/v1/playlists', createPlaylistsApiRouter({ playlistsService, requireAuth }));
  app.use('/api/v1', createCatalogRouter({ catalogRepo: repos.catalog, foodExternal, optionalAuth }));
  app.use('/', createPublicAccountDeletionRouter(authService));
  app.use('/', createPublicSharingRouter(env, playlistsService));

  if (deps.extraMounts) {
    deps.extraMounts({
      app,
      env,
      store,
      repos,
      aiRouter,
      requireAuth,
      requireVerifiedUser,
      optionalAuth,
    });
  }

  app.use((_req: Request, res: Response) => {
    res.status(404).json({
      error: { code: 'NOT_FOUND', message: 'Route not found' },
    });
  });

  if (deps.beforeErrorHandler) {
    deps.beforeErrorHandler(app);
  }

  app.use(errorMiddleware);
  return app;
}
