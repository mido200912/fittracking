import mongoose, { Schema } from 'mongoose';

export interface IUser {
  _id: string;
  email: string;
  emailVerifiedAt: number | null;
  passwordHash: string | null;
  googleSub?: string;
  refreshTokenHash: string | null;
  role: 'USER' | 'ADMIN';
  createdAt: number;
  updatedAt: number;
}

const userSchema = new Schema<IUser>(
  {
    _id: { type: String, required: true },
    email: { type: String, required: true, lowercase: true, trim: true },
    emailVerifiedAt: { type: Number, default: null },
    passwordHash: { type: String, default: null },
    googleSub: { type: String, default: undefined },
    refreshTokenHash: { type: String, default: null },
    role: { type: String, enum: ['USER', 'ADMIN'], default: 'USER' },
    createdAt: { type: Number, default: () => Date.now() },
    updatedAt: { type: Number, default: () => Date.now() },
  },
  { versionKey: false },
);

userSchema.index({ email: 1 }, { unique: true });
userSchema.index({ googleSub: 1 }, { unique: true, sparse: true });

export interface IAuthOtp {
  email: string;
  purpose: 'VERIFY_EMAIL' | 'RESET_PASSWORD';
  codeHash: string;
  expiresAt: Date;
  attempts: number;
  createdAt: number;
}

const authOtpSchema = new Schema<IAuthOtp>(
  {
    email: { type: String, required: true, lowercase: true, trim: true },
    purpose: { type: String, enum: ['VERIFY_EMAIL', 'RESET_PASSWORD'], required: true },
    codeHash: { type: String, required: true },
    expiresAt: { type: Date, required: true },
    attempts: { type: Number, default: 0 },
    createdAt: { type: Number, default: () => Date.now() },
  },
  { versionKey: false },
);

authOtpSchema.index({ expiresAt: 1 }, { expireAfterSeconds: 0 });
authOtpSchema.index({ email: 1, purpose: 1 });

export const UserModel =
  (mongoose.models.User as mongoose.Model<IUser> | undefined) ??
  mongoose.model<IUser>('User', userSchema, 'users');

export const AuthOtpModel =
  (mongoose.models.AuthOtp as mongoose.Model<IAuthOtp> | undefined) ??
  mongoose.model<IAuthOtp>('AuthOtp', authOtpSchema, 'auth_otps');
