import crypto from 'node:crypto';
import argon2 from 'argon2';
import jwt from 'jsonwebtoken';
import type { AppEnv } from '../../config/env.js';
import type { KeyValueStore } from '../../config/store.js';
import type { AuthRepository, ProfileRepository } from '../../repositories/types.js';
import type { EmailService } from '../../services/email.service.js';
import { AppError } from '../../errors/app-error.js';
import type { IUser } from '../../models/user.model.js';

export interface GoogleTokenInfo {
  sub: string;
  email: string;
  name: string;
}

export interface GoogleTokenVerifier {
  verifyIdToken(idToken: string): Promise<GoogleTokenInfo | null>;
}

export function createDefaultGoogleVerifier(
  googleClientId?: string,
  fetchFn: typeof fetch = fetch,
): GoogleTokenVerifier {
  return {
    async verifyIdToken(idToken: string): Promise<GoogleTokenInfo | null> {
      if (!googleClientId || googleClientId.trim().length === 0) {
        return null;
      }
      const res = await fetchFn(
        `https://oauth2.googleapis.com/tokeninfo?id_token=${encodeURIComponent(idToken)}`,
      );
      if (!res.ok) return null;
      const data = (await res.json()) as {
        sub?: string;
        email?: string;
        email_verified?: string | boolean;
        name?: string;
        aud?: string;
        iss?: string;
      };
      if (!data.sub || !data.email) return null;
      if (data.email_verified !== true && data.email_verified !== 'true') return null;
      if (data.aud !== googleClientId) return null;
      if (data.iss !== 'accounts.google.com' && data.iss !== 'https://accounts.google.com') {
        return null;
      }
      return {
        sub: data.sub,
        email: data.email.toLowerCase(),
        name: data.name || data.email.split('@')[0] || 'FitTrack User',
      };
    },
  };
}

function sha256Hex(value: string): string {
  return crypto.createHash('sha256').update(value).digest('hex');
}

function generateSixDigitOtp(): string {
  return String(crypto.randomInt(100_000, 1_000_000));
}

interface RefreshPayload {
  sub: string;
  typ: 'refresh';
  jti: string;
}

export interface AuthTokenResponse {
  accessToken: string;
  refreshToken: string;
  user: {
    id: string;
    email: string;
    isVerified: boolean;
  };
}

export class AuthService {
  private readonly env: AppEnv;
  private readonly store: KeyValueStore;
  private readonly authRepo: AuthRepository;
  private readonly profileRepo: ProfileRepository;
  private readonly emailService: EmailService;
  private readonly googleVerifier: GoogleTokenVerifier;

  constructor(deps: {
    env: AppEnv;
    store: KeyValueStore;
    authRepo: AuthRepository;
    profileRepo: ProfileRepository;
    emailService: EmailService;
    googleVerifier?: GoogleTokenVerifier;
  }) {
    this.env = deps.env;
    this.store = deps.store;
    this.authRepo = deps.authRepo;
    this.profileRepo = deps.profileRepo;
    this.emailService = deps.emailService;
    this.googleVerifier = deps.googleVerifier ?? createDefaultGoogleVerifier(deps.env.googleClientId);
  }

  private async issueTokens(user: IUser): Promise<AuthTokenResponse> {
    const accessToken = jwt.sign(
      { sub: user._id, email: user.email, typ: 'access' },
      this.env.jwtAccessSecret,
      { expiresIn: '15m' },
    );

    const refreshToken = jwt.sign(
      { sub: user._id, typ: 'refresh', jti: crypto.randomUUID() },
      this.env.jwtRefreshSecret,
      { expiresIn: '30d' },
    );

    await this.authRepo.updateUser(user._id, {
      refreshTokenHash: sha256Hex(refreshToken),
    });

    return {
      accessToken,
      refreshToken,
      user: {
        id: user._id,
        email: user.email,
        isVerified: user.emailVerifiedAt !== null,
      },
    };
  }

  private async issueOtp(
    email: string,
    purpose: 'VERIFY_EMAIL' | 'RESET_PASSWORD',
  ): Promise<{ delivered: boolean; sandboxRestricted: boolean }> {
    const throttleKey = `auth:otp:throttle:${purpose}:${email}`;
    const count = await this.store.incrWithExpiry(throttleKey, 900);
    if (count > 5) {
      throw AppError.tooManyRequests('Too many OTP requests. Please wait 15 minutes.');
    }

    const code = generateSixDigitOtp();
    await this.authRepo.upsertOtp({
      email,
      purpose,
      codeHash: sha256Hex(code),
      expiresAt: new Date(Date.now() + 10 * 60_000),
      attempts: 0,
      createdAt: Date.now(),
    });
    const res = await this.emailService.sendOtp(email, code, purpose);
    if (res && res.delivered === false) {
      return { delivered: false, sandboxRestricted: Boolean(res.sandboxRestricted) };
    }
    return { delivered: true, sandboxRestricted: false };
  }

  async register(input: { email: string; password: string; name: string }, deviceId?: string): Promise<AuthTokenResponse> {
    if (deviceId) {
      const cleanDevice = deviceId.trim().slice(0, 128);
      if (cleanDevice.length > 0) {
        const count = await this.store.incrWithExpiry(`auth:device:reg:${cleanDevice}`, 86_400);
        if (count > 3) {
          throw AppError.tooManyRequests(
            'Maximum account registrations per device reached for today',
            undefined,
            'DEVICE_SIGNUP_LIMIT',
          );
        }
      }
    }

    const existing = await this.authRepo.findUserByEmail(input.email);
    if (existing) {
      throw AppError.conflict('An account with this email already exists', 'EMAIL_EXISTS');
    }

    const now = Date.now();
    const userId = crypto.randomUUID();
    const passwordHash = await argon2.hash(input.password, { type: argon2.argon2id });

    const user = await this.authRepo.createUser({
      _id: userId,
      email: input.email.toLowerCase(),
      emailVerifiedAt: null,
      passwordHash,
      refreshTokenHash: null,
      role: 'USER',
      createdAt: now,
      updatedAt: now,
    });

    await this.profileRepo.upsertProfile({
      _id: userId,
      name: input.name,
      gender: 'MALE',
      birthYear: 1998,
      heightCm: 175,
      weightKg: 75,
      activityLevel: 'MODERATE',
      goal: 'MAINTAIN',
      splitPreference: 'AUTO',
      equipment: ['barbell', 'dumbbell', 'cable', 'machine', 'body only'],
      injuries: [],
      allergies: [],
      dietType: 'BALANCED',
      dailyCalories: 2200,
      dailyProteinG: 140,
      dailyCarbsG: 250,
      dailyFatG: 61,
      dailyWaterMl: 2625,
      waterReminder: { enabled: true, startTime: '08:00', endTime: '22:00', intervalMin: 120 },
      language: 'ar',
      updatedAt: now,
    });

    const delivery = await this.issueOtp(user.email, 'VERIFY_EMAIL');
    let finalUser = user;
    if (delivery.sandboxRestricted) {
      // Allow immediate registration usability when Resend free sandbox restricts recipient domains
      await this.authRepo.updateUser(user._id, { emailVerifiedAt: now });
      finalUser = { ...user, emailVerifiedAt: now };
    }
    return this.issueTokens(finalUser);
  }

  async verifyEmailOtp(email: string, code: string): Promise<AuthTokenResponse> {
    const otp = await this.authRepo.findLatestOtp(email, 'VERIFY_EMAIL');
    if (!otp || otp.expiresAt.getTime() < Date.now()) {
      throw AppError.badRequest('Verification code is invalid or expired', undefined, 'INVALID_OTP');
    }
    if (otp.attempts >= 5) {
      throw AppError.tooManyRequests('Too many invalid attempts. Request a new code.');
    }

    const expectedHash = sha256Hex(code);
    if (!crypto.timingSafeEqual(Buffer.from(expectedHash), Buffer.from(otp.codeHash))) {
      await this.authRepo.incrementOtpAttempts(email, 'VERIFY_EMAIL');
      throw AppError.badRequest('Invalid verification code', undefined, 'INVALID_OTP');
    }

    const user = await this.authRepo.findUserByEmail(email);
    if (!user) {
      throw AppError.notFound('Account not found');
    }

    const verifiedAt = Date.now();
    await this.authRepo.updateUser(user._id, { emailVerifiedAt: verifiedAt });
    await this.authRepo.deleteOtps(email, 'VERIFY_EMAIL');

    return this.issueTokens({ ...user, emailVerifiedAt: verifiedAt });
  }

  async login(email: string, password: string): Promise<AuthTokenResponse> {
    const user = await this.authRepo.findUserByEmail(email);
    if (!user || !user.passwordHash) {
      throw AppError.unauthorized('Invalid email or password', 'INVALID_CREDENTIALS');
    }

    const valid = await argon2.verify(user.passwordHash, password);
    if (!valid) {
      throw AppError.unauthorized('Invalid email or password', 'INVALID_CREDENTIALS');
    }

    return this.issueTokens(user);
  }

  async googleSignIn(idToken: string): Promise<AuthTokenResponse> {
    const info = await this.googleVerifier.verifyIdToken(idToken);
    if (!info) {
      throw AppError.unauthorized('Invalid Google ID token', 'INVALID_GOOGLE_TOKEN');
    }

    let user =
      (await this.authRepo.findUserByGoogleSub(info.sub)) ??
      (await this.authRepo.findUserByEmail(info.email));

    const now = Date.now();
    if (!user) {
      const userId = crypto.randomUUID();
      user = await this.authRepo.createUser({
        _id: userId,
        email: info.email,
        emailVerifiedAt: now,
        passwordHash: null,
        googleSub: info.sub,
        refreshTokenHash: null,
        role: 'USER',
        createdAt: now,
        updatedAt: now,
      });

      await this.profileRepo.upsertProfile({
        _id: userId,
        name: info.name,
        gender: 'MALE',
        birthYear: 1998,
        heightCm: 175,
        weightKg: 75,
        activityLevel: 'MODERATE',
        goal: 'MAINTAIN',
        splitPreference: 'AUTO',
        equipment: ['barbell', 'dumbbell', 'cable', 'machine', 'body only'],
        injuries: [],
        allergies: [],
        dietType: 'BALANCED',
        dailyCalories: 2200,
        dailyProteinG: 140,
        dailyCarbsG: 250,
        dailyFatG: 61,
        dailyWaterMl: 2625,
        waterReminder: { enabled: true, startTime: '08:00', endTime: '22:00', intervalMin: 120 },
        language: 'ar',
        updatedAt: now,
      });
    } else if (!user.emailVerifiedAt) {
      // Pre-account takeover defense: clear any attacker-set password, sessions & pending OTPs
      await this.authRepo.updateUser(user._id, {
        googleSub: info.sub,
        emailVerifiedAt: now,
        passwordHash: null,
        refreshTokenHash: null,
      });
      await this.authRepo.deleteOtps(user.email, 'VERIFY_EMAIL');
      user = {
        ...user,
        googleSub: info.sub,
        emailVerifiedAt: now,
        passwordHash: null,
        refreshTokenHash: null,
      };
    } else if (!user.googleSub) {
      await this.authRepo.updateUser(user._id, { googleSub: info.sub });
      user = { ...user, googleSub: info.sub };
    }

    return this.issueTokens(user);
  }

  async forgotPassword(email: string): Promise<void> {
    const user = await this.authRepo.findUserByEmail(email);
    if (!user) return; // Prevent account enumeration
    await this.issueOtp(user.email, 'RESET_PASSWORD');
  }

  async resetPassword(email: string, code: string, newPassword: string): Promise<void> {
    const otp = await this.authRepo.findLatestOtp(email, 'RESET_PASSWORD');
    if (!otp || otp.expiresAt.getTime() < Date.now() || otp.attempts >= 5) {
      throw AppError.badRequest('Reset code is invalid or expired', undefined, 'INVALID_OTP');
    }

    const expectedHash = sha256Hex(code);
    if (!crypto.timingSafeEqual(Buffer.from(expectedHash), Buffer.from(otp.codeHash))) {
      await this.authRepo.incrementOtpAttempts(email, 'RESET_PASSWORD');
      throw AppError.badRequest('Invalid reset code', undefined, 'INVALID_OTP');
    }

    const user = await this.authRepo.findUserByEmail(email);
    if (!user) throw AppError.notFound('Account not found');

    const newHash = await argon2.hash(newPassword, { type: argon2.argon2id });
    await this.authRepo.updateUser(user._id, {
      passwordHash: newHash,
      refreshTokenHash: null, // Revoke all existing sessions
    });
    await this.authRepo.deleteOtps(email, 'RESET_PASSWORD');
  }

  async refresh(refreshToken: string): Promise<AuthTokenResponse> {
    let payload: RefreshPayload;
    try {
      payload = jwt.verify(refreshToken, this.env.jwtRefreshSecret) as RefreshPayload;
    } catch {
      throw AppError.unauthorized('Invalid or expired refresh token', 'INVALID_REFRESH_TOKEN');
    }

    if (payload.typ !== 'refresh' || !payload.sub) {
      throw AppError.unauthorized('Invalid refresh token', 'INVALID_REFRESH_TOKEN');
    }

    const user = await this.authRepo.findUserById(payload.sub);
    if (!user || !user.refreshTokenHash) {
      throw AppError.unauthorized('Session revoked. Please sign in again.', 'SESSION_REVOKED');
    }

    const incomingHash = sha256Hex(refreshToken);
    const matches =
      incomingHash.length === user.refreshTokenHash.length &&
      crypto.timingSafeEqual(Buffer.from(incomingHash), Buffer.from(user.refreshTokenHash));

    if (!matches) {
      // Refresh token reuse detected -> immediately revoke entire session!
      await this.authRepo.updateUser(user._id, { refreshTokenHash: null });
      throw AppError.unauthorized(
        'Refresh token reuse detected. Session has been revoked.',
        'TOKEN_REUSE_DETECTED',
      );
    }

    return this.issueTokens(user);
  }

  async createGuestSession(deviceIdRaw: string, name?: string): Promise<AuthTokenResponse> {
    const cleanId = deviceIdRaw.trim();
    if (cleanId.length < 8 || cleanId.length > 120) {
      throw AppError.badRequest('Valid deviceId is required');
    }

    const deviceHash = sha256Hex(cleanId).slice(0, 20);
    const throttleKey = `auth:guest:throttle:${deviceHash}`;
    const count = await this.store.incrWithExpiry(throttleKey, 3600);
    if (count > 30) {
      throw AppError.tooManyRequests('Too many guest session requests. Please try again shortly.');
    }

    const guestEmail = `guest.${deviceHash}@guest.kinetic.local`;
    let user = await this.authRepo.findUserByEmail(guestEmail);
    const now = Date.now();

    if (!user) {
      const userId = crypto.randomUUID();
      user = await this.authRepo.createUser({
        _id: userId,
        email: guestEmail,
        passwordHash: null,
        googleSub: undefined,
        emailVerifiedAt: now,
        refreshTokenHash: null,
        role: 'USER',
        createdAt: now,
        updatedAt: now,
      });

      await this.profileRepo.upsertProfile({
        _id: userId,
        name: name && name.trim().length > 0 ? name.trim().slice(0, 80) : 'بطل كينتيك',
        gender: 'MALE',
        birthYear: 1998,
        heightCm: 176,
        weightKg: 78,
        activityLevel: 'MODERATE',
        goal: 'MAINTAIN',
        splitPreference: 'AUTO',
        equipment: ['barbell', 'dumbbell', 'cable', 'machine', 'body only'],
        injuries: [],
        allergies: [],
        dietType: 'BALANCED',
        dailyCalories: 2200,
        dailyProteinG: 150,
        dailyCarbsG: 240,
        dailyFatG: 65,
        dailyWaterMl: 2700,
        waterReminder: { enabled: true, startTime: '08:00', endTime: '22:00', intervalMin: 120 },
        language: 'ar',
        updatedAt: now,
      });
    }

    return this.issueTokens(user);
  }

  async logout(userId: string): Promise<void> {
    await this.authRepo.updateUser(userId, { refreshTokenHash: null });
  }

  async deleteAccount(userId: string): Promise<void> {
    await this.authRepo.deleteUserCascade(userId);
  }

  async deleteAccountByCredentials(email: string, password: string): Promise<void> {
    const user = await this.authRepo.findUserByEmail(email);
    if (!user || !user.passwordHash) {
      throw AppError.unauthorized('Invalid email or password');
    }
    const ok = await argon2.verify(user.passwordHash, password);
    if (!ok) {
      throw AppError.unauthorized('Invalid email or password');
    }
    await this.authRepo.deleteUserCascade(user._id);
  }
}
