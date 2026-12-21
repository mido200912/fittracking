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
  verificationRequired: boolean;
  emailDelivered?: boolean;
  user: {
    id: string;
    email: string;
    isVerified: boolean;
    onboardingDone: boolean;
  };
}

export class AuthService {
  private readonly env: AppEnv;
  private readonly store: KeyValueStore;
  private readonly authRepo: AuthRepository;
  private readonly profileRepo: ProfileRepository;
  private readonly emailService: EmailService;
  private readonly googleVerifier: GoogleTokenVerifier;
  private readonly fetchFn: typeof fetch;

  constructor(deps: {
    env: AppEnv;
    store: KeyValueStore;
    authRepo: AuthRepository;
    profileRepo: ProfileRepository;
    emailService: EmailService;
    googleVerifier?: GoogleTokenVerifier;
    fetchFn?: typeof fetch;
  }) {
    this.env = deps.env;
    this.store = deps.store;
    this.authRepo = deps.authRepo;
    this.profileRepo = deps.profileRepo;
    this.emailService = deps.emailService;
    this.fetchFn = deps.fetchFn ?? fetch;
    this.googleVerifier = deps.googleVerifier ?? createDefaultGoogleVerifier(deps.env.googleClientId, this.fetchFn);
  }

  private async issueTokens(
    user: IUser,
    extras?: { emailDelivered?: boolean },
  ): Promise<AuthTokenResponse> {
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

    const profile = await this.profileRepo.findByUserId(user._id);
    const isVerified = user.emailVerifiedAt !== null;

    return {
      accessToken,
      refreshToken,
      verificationRequired: !isVerified,
      ...(extras?.emailDelivered !== undefined ? { emailDelivered: extras.emailDelivered } : {}),
      user: {
        id: user._id,
        email: user.email,
        isVerified,
        onboardingDone: Boolean(profile?.onboardingDone),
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
      language: 'en',
      onboardingDone: false,
      updatedAt: now,
    });

    const delivery = await this.issueOtp(user.email, 'VERIFY_EMAIL');
    let finalUser = user;
    if (delivery.sandboxRestricted) {
      // Allow immediate registration usability when Resend free sandbox restricts recipient domains
      await this.authRepo.updateUser(user._id, { emailVerifiedAt: now });
      finalUser = { ...user, emailVerifiedAt: now };
    }
    return this.issueTokens(finalUser, { emailDelivered: delivery.delivered });
  }

  async resendVerificationOtp(emailRaw: string): Promise<{ message: string; cooldownSeconds: number; emailDelivered: boolean }> {
    const email = emailRaw.trim().toLowerCase();
    const user = await this.authRepo.findUserByEmail(email);
    if (!user) {
      return { message: 'If an unverified account exists, a new code has been sent.', cooldownSeconds: 60, emailDelivered: false };
    }
    if (user.emailVerifiedAt !== null) {
      throw AppError.badRequest('Email is already verified', undefined, 'ALREADY_VERIFIED');
    }

    const cdKey = `auth:otp:resend_cd:${email}`;
    const existingCd = await this.store.get(cdKey);
    if (existingCd) {
      throw AppError.tooManyRequests('Please wait 60 seconds before requesting another code.');
    }
    await this.store.set(cdKey, '1', 60);
    const delivery = await this.issueOtp(email, 'VERIFY_EMAIL');
    return {
      message: 'Verification code sent.',
      cooldownSeconds: 60,
      emailDelivered: delivery.delivered,
    };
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

    if (user.emailVerifiedAt === null) {
      try {
        const cdKey = `auth:otp:resend_cd:${user.email}`;
        if (!(await this.store.get(cdKey))) {
          await this.store.set(cdKey, '1', 60);
          await this.issueOtp(user.email, 'VERIFY_EMAIL');
        }
      } catch {
        // Non-fatal if OTP throttled; client still lands on VerifyOtp screen
      }
    }

    return this.issueTokens(user);
  }

  private async upsertGoogleUser(info: GoogleTokenInfo): Promise<IUser> {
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
        language: 'en',
        onboardingDone: false,
        updatedAt: now,
      });
    } else if (!user.emailVerifiedAt) {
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
    return user;
  }

  async googleSignIn(idToken: string): Promise<AuthTokenResponse> {
    const info = await this.googleVerifier.verifyIdToken(idToken);
    if (!info) {
      throw AppError.unauthorized('Invalid Google ID token', 'INVALID_GOOGLE_TOKEN');
    }
    const user = await this.upsertGoogleUser(info);
    return this.issueTokens(user);
  }

  async startGoogleWebOAuth(clientState: string): Promise<string> {
    if (!this.env.googleClientId || !this.env.googleClientSecret) {
      throw new AppError(
        503,
        'GOOGLE_OAUTH_NOT_CONFIGURED',
        'Google Web OAuth requires GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET on the server.',
      );
    }
    const state = clientState.trim();
    if (!/^[A-Za-z0-9_-]{16,128}$/.test(state)) {
      throw AppError.badRequest('Invalid OAuth state parameter', undefined, 'INVALID_OAUTH_STATE');
    }

    await this.store.set(`oauth:google:state:${state}`, '1', 300);
    const redirectUri = `${this.env.appBaseUrl}/api/v1/auth/google/callback`;
    const params = new URLSearchParams({
      client_id: this.env.googleClientId,
      redirect_uri: redirectUri,
      response_type: 'code',
      scope: 'openid email profile',
      state,
      prompt: 'select_account',
      access_type: 'online',
    });
    return `https://accounts.google.com/o/oauth2/v2/auth?${params.toString()}`;
  }

  async handleGoogleWebCallback(googleCode: string, clientState: string): Promise<string> {
    if (!this.env.googleClientId || !this.env.googleClientSecret) {
      throw new AppError(503, 'GOOGLE_OAUTH_NOT_CONFIGURED', 'Google Web OAuth is not configured.');
    }
    const state = clientState.trim();
    const stateKey = `oauth:google:state:${state}`;
    const validState = await this.store.get(stateKey);
    if (!validState) {
      throw AppError.unauthorized('OAuth state expired or invalid', 'INVALID_OAUTH_STATE');
    }
    await this.store.del(stateKey);

    const redirectUri = `${this.env.appBaseUrl}/api/v1/auth/google/callback`;
    const tokenRes = await this.fetchFn('https://oauth2.googleapis.com/token', {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({
        code: googleCode,
        client_id: this.env.googleClientId,
        client_secret: this.env.googleClientSecret,
        redirect_uri: redirectUri,
        grant_type: 'authorization_code',
      }).toString(),
    });
    if (!tokenRes.ok) {
      throw AppError.unauthorized('Failed to exchange Google authorization code', 'GOOGLE_CODE_EXCHANGE_FAILED');
    }

    const tokenData = (await tokenRes.json()) as {
      id_token?: string;
      access_token?: string;
    };

    let info: GoogleTokenInfo | null = null;
    if (tokenData.id_token) {
      info = await this.googleVerifier.verifyIdToken(tokenData.id_token);
    }
    if (!info && tokenData.access_token) {
      const uiRes = await this.fetchFn('https://www.googleapis.com/oauth2/v3/userinfo', {
        headers: { Authorization: `Bearer ${tokenData.access_token}` },
      });
      if (uiRes.ok) {
        const ui = (await uiRes.json()) as {
          sub?: string;
          email?: string;
          email_verified?: boolean;
          name?: string;
        };
        if (ui.sub && ui.email && ui.email_verified) {
          info = {
            sub: ui.sub,
            email: ui.email.toLowerCase(),
            name: ui.name || ui.email.split('@')[0] || 'KINETIC Athlete',
          };
        }
      }
    }
    if (!info) {
      throw AppError.unauthorized('Unable to verify Google profile', 'INVALID_GOOGLE_TOKEN');
    }

    const user = await this.upsertGoogleUser(info);
    const exchangeCode = crypto.randomBytes(32).toString('hex');
    await this.store.set(`oauth:google:exchange:${exchangeCode}`, user._id, 60);
    return `kinetic://auth/callback?code=${encodeURIComponent(exchangeCode)}&state=${encodeURIComponent(state)}`;
  }

  async exchangeGoogleCode(exchangeCode: string): Promise<AuthTokenResponse> {
    const key = `oauth:google:exchange:${exchangeCode.trim()}`;
    const userId = await this.store.get(key);
    if (!userId) {
      throw AppError.unauthorized('Sign-in code expired or already used', 'INVALID_EXCHANGE_CODE');
    }
    await this.store.del(key);
    const user = await this.authRepo.findUserById(userId);
    if (!user) {
      throw AppError.notFound('Account not found');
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
    if (!this.env.allowGuestAuth) {
      throw AppError.forbidden('Guest sign-in is disabled. Please sign in with email or Google.', 'GUEST_DISABLED');
    }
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
