import { Router, type Request, type Response } from 'express';
import type { AppEnv } from '../../config/env.js';
import type { AuthenticatedRequest } from '../../middlewares/auth.middleware.js';
import type { PlaylistsService } from './playlists.service.js';

function escapeHtml(text: string): string {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

export function createPlaylistsApiRouter(deps: {
  playlistsService: PlaylistsService;
  requireAuth: (req: AuthenticatedRequest, res: Response, next: (err?: unknown) => void) => void;
}): Router {
  const router = Router();

  router.get('/', deps.requireAuth, async (req: AuthenticatedRequest, res: Response) => {
    const playlists = await deps.playlistsService.listUserPlaylists(req.auth!.userId);
    res.status(200).json({ playlists });
  });

  router.post('/:id/share', deps.requireAuth, async (req: AuthenticatedRequest, res: Response) => {
    const playlistId = String(req.params.id ?? '');
    const result = await deps.playlistsService.sharePlaylist(req.auth!.userId, playlistId);
    res.status(201).json(result);
  });

  router.get('/shared/:code', async (req: Request, res: Response) => {
    const code = String(req.params.code ?? '');
    const snap = await deps.playlistsService.getPublicSnapshot(code);
    res.status(200).json(snap);
  });

  router.post(
    '/shared/:code/import',
    deps.requireAuth,
    async (req: AuthenticatedRequest, res: Response) => {
      const code = String(req.params.code ?? '');
      const imported = await deps.playlistsService.importSharedPlaylist(req.auth!.userId, code);
      res.status(201).json(imported);
    },
  );

  return router;
}

export function createPublicSharingRouter(env: AppEnv, playlistsService: PlaylistsService): Router {
  const router = Router();

  router.get('/p/:code', async (req: Request, res: Response) => {
    const code = String(req.params.code ?? '');
    const snap = await playlistsService.getPublicSnapshot(code);
    const safeTitle = escapeHtml(snap.title);
    const safeDesc = escapeHtml(snap.description || `KINETIC ${snap.type} Playlist`);
    const safeCode = escapeHtml(snap.shareCode);
    const itemsHtml = snap.items
      .slice(0, 20)
      .map((item, idx) => `<li>${idx + 1}. ${escapeHtml(item.title)}</li>`)
      .join('');

    res.status(200).type('html').send(`<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>${safeTitle} — KINETIC</title>
  <meta property="og:title" content="${safeTitle}" />
  <meta property="og:description" content="${safeDesc}" />
  <style>
    body { font-family: system-ui, sans-serif; max-width: 520px; margin: 40px auto; padding: 0 16px; background: #0d1117; color: #f0f6fc; }
    .code { display: inline-block; padding: 8px 14px; background: #161b22; border: 1px solid #30363d; border-radius: 8px; font-weight: 700; letter-spacing: 1px; }
    .btn { display: inline-block; margin-top: 16px; padding: 12px 20px; background: #2ea043; color: #fff; text-decoration: none; border-radius: 8px; font-weight: 600; }
    ul { padding-left: 20px; line-height: 1.7; }
  </style>
</head>
<body>
  <h1>${safeTitle}</h1>
  <p>${safeDesc}</p>
  <p>Import Code: <span class="code">${safeCode}</span></p>
  <ul>${itemsHtml}</ul>
  <a class="btn" href="kinetic://playlist/${safeCode}">Open in KINETIC</a>
</body>
</html>`);
  });

  router.get('/.well-known/assetlinks.json', (_req: Request, res: Response) => {
    const fingerprints = env.androidSha256Cert
      ? env.androidSha256Cert.split(',').map((s) => s.trim()).filter(Boolean)
      : [];
    res.status(200).json([
      {
        relation: ['delegate_permission/common.handle_all_urls'],
        target: {
          namespace: 'android_app',
          package_name: env.androidAppPackage,
          sha256_cert_fingerprints: fingerprints,
        },
      },
    ]);
  });

  return router;
}
