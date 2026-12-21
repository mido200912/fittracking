import { Router, type Request, type Response } from 'express';
import { validateBody } from '../../middlewares/validate.middleware.js';
import type { AuthenticatedRequest } from '../../middlewares/auth.middleware.js';
import {
  forgotPasswordSchema,
  googleAuthSchema,
  googleExchangeSchema,
  guestSessionSchema,
  loginSchema,
  refreshTokenSchema,
  registerSchema,
  resendOtpSchema,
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

  router.post('/resend-otp', validateBody(resendOtpSchema), async (req: Request, res: Response) => {
    const result = await authService.resendVerificationOtp(req.body.email);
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

  router.get('/google/start', async (req: Request, res: Response) => {
    const state = String(req.query.state ?? '');
    const googleUrl = await authService.startGoogleWebOAuth(state);
    res.redirect(302, googleUrl);
  });

  router.get('/google/callback', async (req: Request, res: Response) => {
    const code = String(req.query.code ?? '');
    const state = String(req.query.state ?? '');
    if (!code || !state) {
      res.status(400).type('html').send('<!doctype html><html><body style="font-family:sans-serif;background:#090c12;color:#f5f7fb;padding:32px;text-align:center"><h2>Sign-in cancelled</h2><p>Return to the KINETIC app to try again.</p></body></html>');
      return;
    }
    const appDeepLink = await authService.handleGoogleWebCallback(code, state);
    const safeLink = appDeepLink.replace(/"/g, '&quot;');
    res
      .status(200)
      .type('html')
      .send(`<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <meta http-equiv="refresh" content="0;url=${safeLink}" />
  <title>KINETIC — Returning to app</title>
  <style>
    body { font-family: system-ui, -apple-system, sans-serif; background: #090c12; color: #f5f7fb; display:flex; align-items:center; justify-content:center; min-height:100vh; margin:0; padding:24px; text-align:center; }
    .card { max-width:360px; background:#121722; border:1px solid #232d3f; border-radius:20px; padding:28px; }
    a.btn { display:inline-block; margin-top:18px; padding:14px 28px; background:#ff6b2c; color:#fff; text-decoration:none; border-radius:14px; font-weight:700; }
  </style>
</head>
<body>
  <div class="card">
    <h2>Signed in with Google</h2>
    <p>Redirecting you back to KINETIC...</p>
    <a class="btn" href="${safeLink}">Open KINETIC</a>
  </div>
  <script>window.location.replace(${JSON.stringify(appDeepLink)});</script>
</body>
</html>`);
  });

  router.post('/google/exchange', validateBody(googleExchangeSchema), async (req: Request, res: Response) => {
    const result = await authService.exchangeGoogleCode(req.body.code);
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
