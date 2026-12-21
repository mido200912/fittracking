import crypto from 'node:crypto';
import type { AppEnv } from '../../config/env.js';
import type { PlaylistRepository } from '../../repositories/types.js';
import type { IPlaylist, IPlaylistItem, ISharedPlaylistSnapshot } from '../../models/playlist.model.js';
import { AppError } from '../../errors/app-error.js';

const SHARE_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

function generateShareCode(): string {
  let suffix = '';
  for (let i = 0; i < 6; i++) {
    suffix += SHARE_ALPHABET[crypto.randomInt(0, SHARE_ALPHABET.length)];
  }
  return `FT-${suffix}`;
}

export class PlaylistsService {
  private readonly env: AppEnv;
  private readonly playlistRepo: PlaylistRepository;

  constructor(env: AppEnv, playlistRepo: PlaylistRepository) {
    this.env = env;
    this.playlistRepo = playlistRepo;
  }

  async listUserPlaylists(userId: string) {
    return this.playlistRepo.listUserPlaylists(userId);
  }

  async sharePlaylist(userId: string, playlistId: string) {
    const playlist = await this.playlistRepo.findPlaylistById(playlistId);
    if (!playlist || playlist.deletedAt !== null) {
      throw AppError.notFound('Playlist not found');
    }
    if (playlist.userId !== userId) {
      throw AppError.forbidden('You can only share your own playlists');
    }

    const items = await this.playlistRepo.listPlaylistItems(playlistId, userId);
    const shareCode = generateShareCode();

    const snapshot: ISharedPlaylistSnapshot = {
      _id: shareCode,
      type: playlist.type,
      title: playlist.title,
      description: playlist.description,
      itemsSnapshot: items.map((it) => ({
        position: it.position,
        itemType: it.itemType,
        exerciseId: it.exerciseId,
        title: it.title,
        payload: it.payload,
      })),
      ownerUserId: userId,
      createdAt: Date.now(),
    };

    await this.playlistRepo.createSnapshot(snapshot);
    return {
      shareCode,
      shareUrl: `${this.env.appBaseUrl}/p/${shareCode}`,
      deepLink: `kinetic://playlist/${shareCode}`,
    };
  }

  async getPublicSnapshot(shareCode: string) {
    const cleanCode = shareCode.trim().toUpperCase();
    const snap = await this.playlistRepo.findSnapshotByCode(cleanCode);
    if (!snap) {
      throw AppError.notFound('Shared playlist not found');
    }

    // Never expose ownerUserId or any internal fields publicly
    return {
      shareCode: snap._id,
      type: snap.type,
      title: snap.title,
      description: snap.description,
      items: snap.itemsSnapshot,
      createdAt: snap.createdAt,
    };
  }

  async importSharedPlaylist(userId: string, shareCode: string) {
    const cleanCode = shareCode.trim().toUpperCase();
    const snap = await this.playlistRepo.findSnapshotByCode(cleanCode);
    if (!snap) {
      throw AppError.notFound('Shared playlist not found');
    }

    const now = Date.now();
    const newPlaylistId = crypto.randomUUID();
    const playlist: IPlaylist = {
      _id: newPlaylistId,
      userId,
      type: snap.type,
      programGroupId: null,
      dayIndex: null,
      title: snap.title,
      description: snap.description,
      source: 'IMPORTED',
      metadata: { importedFromShareCode: snap._id },
      createdAt: now,
      updatedAt: now,
      deletedAt: null,
    };

    const items: IPlaylistItem[] = snap.itemsSnapshot.map((it, idx) => ({
      _id: crypto.randomUUID(),
      userId,
      playlistId: newPlaylistId,
      position: it.position ?? idx,
      itemType: it.itemType,
      exerciseId: it.exerciseId ?? null,
      title: it.title,
      payload: it.payload ?? {},
      createdAt: now,
      updatedAt: now,
      deletedAt: null,
    }));

    await this.playlistRepo.savePlaylistWithItems(playlist, items);
    return { playlist, items };
  }
}
