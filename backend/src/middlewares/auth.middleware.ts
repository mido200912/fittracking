import type { NextFunction, Request, Response } from 'express';
import jwt from 'jsonwebtoken';
import type { AppEnv } from '../config/env.js';
import type { AuthRepository } from '../repositories/types.js';
import { AppError } from '../errors/app-error.js';

export interface AuthContext {
  userId: string;
  email: string;
  isVerified: boolean;
}

export interface AuthenticatedRequest extends Request {
  auth?: AuthContext;
}

interface AccessTokenPayload {
  sub: string;
  email: string;
  typ: 'access';
}

export function createAuthMiddlewares(env: AppEnv, authRepo: AuthRepository) {
  async function parseBearer(req: AuthenticatedRequest): Promise<AuthContext | null> {
    const header = req.headers.authorization;
    if (!header || !header.startsWith('Bearer ')) {
      return null;
    }
    const token = header.slice('Bearer '.length).trim();
    try {
      const payload = jwt.verify(token, env.jwtAccessSecret, {
        algorithms: ['HS256'],
      }) as AccessTokenPayload;
      if (payload.typ !== 'access' || !payload.sub) {
        throw AppError.unauthorized('Invalid access token');
      }
      const user = await authRepo.findUserById(payload.sub);
      if (!user) {
        throw AppError.unauthorized('Account no longer exists');
      }
      if (!user.refreshTokenHash) {
        throw AppError.unauthorized('Session has been revoked. Please sign in again.');
      }
      return {
        userId: user._id,
        email: user.email,
        isVerified: user.emailVerifiedAt !== null,
      };
    } catch (err) {
      if (err instanceof AppError) throw err;
      throw AppError.unauthorized('Invalid or expired access token');
    }
  }

  const requireAuth = async (
    req: AuthenticatedRequest,
    _res: Response,
    next: NextFunction,
  ): Promise<void> => {
    const ctx = await parseBearer(req);
    if (!ctx) {
      next(AppError.unauthorized('Missing Bearer token'));
      return;
    }
    req.auth = ctx;
    next();
  };

  const requireVerifiedUser = async (
    req: AuthenticatedRequest,
    _res: Response,
    next: NextFunction,
  ): Promise<void> => {
    const ctx = await parseBearer(req);
    if (!ctx) {
      next(AppError.unauthorized('Missing Bearer token'));
      return;
    }
    if (!ctx.isVerified) {
      next(
        AppError.forbidden(
          'Email verification is required to access AI Coach features',
          'EMAIL_NOT_VERIFIED',
        ),
      );
      return;
    }
    req.auth = ctx;
    next();
  };

  const optionalAuth = async (
    req: AuthenticatedRequest,
    _res: Response,
    next: NextFunction,
  ): Promise<void> => {
    try {
      const ctx = await parseBearer(req);
      if (ctx) req.auth = ctx;
    } catch {
      // Guest access ignores invalid optional token
    }
    next();
  };

  return { requireAuth, requireVerifiedUser, optionalAuth };
}
