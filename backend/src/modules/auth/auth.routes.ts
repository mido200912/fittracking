import { Router, type Request, type Response } from 'express';
import { validateBody } from '../../middlewares/validate.middleware.js';
import type { AuthenticatedRequest } from '../../middlewares/auth.middleware.js';
import {
  forgotPasswordSchema,
  googleAuthSchema,
  guestSessionSchema,
  loginSchema,
  refreshTokenSchema,
  registerSchema,
  resetPasswordSchema,
  verifyOtpSchema,
  webAccountDeletionSchema,
} from './auth.schemas.js';
import type { AuthService } from './auth.service.js';

export function createAuthRouter(
  authService: AuthService,
  requireAuth: (req: AuthenticatedRequest, res: Response, next: (err?: unknown) => void) => void,
): Router {
  const router = Router();

  router.post('/register', validateBody(registerSchema), async (req: Request, res: Response) => {
    const deviceId = req.header('X-Device-Id');
    const result = await authService.register(req.body, deviceId);
    res.status(201).json(result);
  });

  router.post('/verify-otp', validateBody(verifyOtpSchema), async (req: Request, res: Response) => {
    const result = await authService.verifyEmailOtp(req.body.email, req.body.code);
    res.status(200).json(result);
  });

  router.post('/login', validateBody(loginSchema), async (req: Request, res: Response) => {
    const result = await authService.login(req.body.email, req.body.password);
    res.status(200).json(result);
  });

  router.post('/google', validateBody(googleAuthSchema), async (req: Request, res: Response) => {
    const result = await authService.googleSignIn(req.body.idToken);
    res.status(200).json(result);
  });

  router.post('/guest', validateBody(guestSessionSchema), async (req: Request, res: Response) => {
    const deviceId = req.body.deviceId || req.header('X-Device-Id') || '';
    const result = await authService.createGuestSession(deviceId, req.body.name);
    res.status(200).json(result);
  });

  router.post(
    '/forgot-password',
    validateBody(forgotPasswordSchema),
    async (req: Request, res: Response) => {
      await authService.forgotPassword(req.body.email);
      res.status(200).json({ message: 'If an account exists, a reset code has been sent.' });
    },
  );

  router.post(
    '/reset-password',
    validateBody(resetPasswordSchema),
    async (req: Request, res: Response) => {
      await authService.resetPassword(req.body.email, req.body.code, req.body.newPassword);
      res.status(200).json({ message: 'Password updated successfully.' });
    },
  );

  router.post('/refresh', validateBody(refreshTokenSchema), async (req: Request, res: Response) => {
    const result = await authService.refresh(req.body.refreshToken);
    res.status(200).json(result);
  });

  router.post('/logout', requireAuth, async (req: AuthenticatedRequest, res: Response) => {
    await authService.logout(req.auth!.userId);
    res.status(200).json({ message: 'Logged out successfully.' });
  });

  router.delete('/account', requireAuth, async (req: AuthenticatedRequest, res: Response) => {
    await authService.deleteAccount(req.auth!.userId);
    res.status(200).json({ message: 'Account and personal data permanently deleted.' });
  });

  return router;
}

export function createPublicAccountDeletionRouter(authService: AuthService): Router {
  const router = Router();

  router.get('/account-deletion', (_req: Request, res: Response) => {
    res.status(200).type('html').send(`<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>KINETIC — Delete Account</title>
  <style>
    body { font-family: system-ui, sans-serif; max-width: 480px; margin: 48px auto; padding: 0 16px; background: #0d1117; color: #f0f6fc; }
    input, button { width: 100%; padding: 12px; margin: 8px 0; border-radius: 8px; border: 1px solid #30363d; box-sizing: border-box; }
    input { background: #161b22; color: #f0f6fc; }
    button { background: #da3633; color: #fff; font-weight: 600; cursor: pointer; border: none; }
  </style>
</head>
<body>
  <h1>Delete Your KINETIC Account</h1>
  <p>Submitting this form permanently deletes your profile, nutrition logs, workout history, and schedules. Publicly shared playlist snapshots remain anonymized.</p>
  <form method="POST" action="/account-deletion">
    <input type="email" name="email" placeholder="Account Email" required />
    <input type="password" name="password" placeholder="Account Password" required />
    <button type="submit">Permanently Delete Account</button>
  </form>
</body>
</html>`);
  });

  router.post(
    '/account-deletion',
    validateBody(webAccountDeletionSchema),
    async (req: Request, res: Response) => {
      await authService.deleteAccountByCredentials(req.body.email, req.body.password);
      res.status(200).json({ message: 'Account permanently deleted.' });
    },
  );

  return router;
}
