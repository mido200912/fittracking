import mongoose, { Schema } from 'mongoose';

export type PlaylistType = 'WORKOUT' | 'MEAL_PLAN' | 'RESTAURANT';
export type PlaylistSource = 'AI' | 'MANUAL' | 'IMPORTED';
export type PlaylistItemType = 'EXERCISE' | 'MEAL' | 'RESTAURANT';

export interface IPlaylist {
  _id: string;
  userId: string;
  type: PlaylistType;
  programGroupId: string | null;
  dayIndex: number | null;
  title: string;
  description: string;
  source: PlaylistSource;
  metadata: Record<string, unknown>;
  createdAt: number;
  updatedAt: number;
  deletedAt: number | null;
}

const playlistSchema = new Schema<IPlaylist>(
  {
    _id: { type: String, required: true },
    userId: { type: String, required: true },
    type: { type: String, enum: ['WORKOUT', 'MEAL_PLAN', 'RESTAURANT'], required: true },
    programGroupId: { type: String, default: null },
    dayIndex: { type: Number, default: null },
    title: { type: String, required: true },
    description: { type: String, default: '' },
    source: { type: String, enum: ['AI', 'MANUAL', 'IMPORTED'], default: 'MANUAL' },
    metadata: { type: Schema.Types.Mixed, default: {} },
    createdAt: { type: Number, default: () => Date.now() },
    updatedAt: { type: Number, required: true },
    deletedAt: { type: Number, default: null },
  },
  { versionKey: false },
);

playlistSchema.index({ userId: 1, updatedAt: 1 });
playlistSchema.index({ userId: 1, type: 1 });

export interface IPlaylistItem {
  _id: string;
  userId: string;
  playlistId: string;
  position: number;
  itemType: PlaylistItemType;
  exerciseId: string | null;
  title: string;
  payload: Record<string, unknown>;
  createdAt: number;
  updatedAt: number;
  deletedAt: number | null;
}

const playlistItemSchema = new Schema<IPlaylistItem>(
  {
    _id: { type: String, required: true },
    userId: { type: String, required: true },
    playlistId: { type: String, required: true },
    position: { type: Number, required: true },
    itemType: { type: String, enum: ['EXERCISE', 'MEAL', 'RESTAURANT'], required: true },
    exerciseId: { type: String, default: null },
    title: { type: String, required: true },
    payload: { type: Schema.Types.Mixed, default: {} },
    createdAt: { type: Number, default: () => Date.now() },
    updatedAt: { type: Number, required: true },
    deletedAt: { type: Number, default: null },
  },
  { versionKey: false },
);

playlistItemSchema.index({ playlistId: 1, position: 1 });
playlistItemSchema.index({ userId: 1, updatedAt: 1 });

export interface ISharedPlaylistSnapshot {
  _id: string; // Share code e.g. FT-A7K9M2
  type: PlaylistType;
  title: string;
  description: string;
  itemsSnapshot: Array<{
    position: number;
    itemType: PlaylistItemType;
    exerciseId?: string | null;
    title: string;
    payload?: Record<string, unknown>;
  }>;
  ownerUserId: string | null;
  createdAt: number;
}

const sharedPlaylistSnapshotSchema = new Schema<ISharedPlaylistSnapshot>(
  {
    _id: { type: String, required: true },
    type: { type: String, enum: ['WORKOUT', 'MEAL_PLAN', 'RESTAURANT'], required: true },
    title: { type: String, required: true },
    description: { type: String, default: '' },
    itemsSnapshot: { type: Schema.Types.Mixed, default: [] },
    ownerUserId: { type: String, default: null },
    createdAt: { type: Number, default: () => Date.now() },
  },
  { versionKey: false },
);

sharedPlaylistSnapshotSchema.index({ ownerUserId: 1 });

export const PlaylistModel =
  (mongoose.models.Playlist as mongoose.Model<IPlaylist> | undefined) ??
  mongoose.model<IPlaylist>('Playlist', playlistSchema, 'playlists');

export const PlaylistItemModel =
  (mongoose.models.PlaylistItem as mongoose.Model<IPlaylistItem> | undefined) ??
  mongoose.model<IPlaylistItem>('PlaylistItem', playlistItemSchema, 'playlist_items');

export const SharedPlaylistSnapshotModel =
  (mongoose.models.SharedPlaylistSnapshot as mongoose.Model<ISharedPlaylistSnapshot> | undefined) ??
  mongoose.model<ISharedPlaylistSnapshot>(
    'SharedPlaylistSnapshot',
    sharedPlaylistSnapshotSchema,
    'shared_playlist_snapshots',
  );
