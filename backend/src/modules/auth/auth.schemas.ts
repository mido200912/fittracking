import { z } from 'zod';

const safeEmail = z
  .string()
  .trim()
  .toLowerCase()
  .email('Valid email required')
  .max(254);

const strongPassword = z
  .string()
  .min(8, 'Password must be at least 8 characters')
  .max(128, 'Password is too long');

export const registerSchema = z.object({
  email: safeEmail,
  password: strongPassword,
  name: z.string().trim().min(1).max(80),
});

export const verifyOtpSchema = z.object({
  email: safeEmail,
  code: z.string().trim().regex(/^\d{6}$/, 'OTP must be 6 digits'),
});

export const loginSchema = z.object({
  email: safeEmail,
  password: z.string().min(1).max(128),
});

export const googleAuthSchema = z.object({
  idToken: z.string().trim().min(10).max(4096),
});

export const forgotPasswordSchema = z.object({
  email: safeEmail,
});

export const resetPasswordSchema = z.object({
  email: safeEmail,
  code: z.string().trim().regex(/^\d{6}$/, 'OTP must be 6 digits'),
  newPassword: strongPassword,
});

export const refreshTokenSchema = z.object({
  refreshToken: z.string().trim().min(10).max(2048),
});

export const webAccountDeletionSchema = z.object({
  email: safeEmail,
  password: z.string().min(1).max(128),
});

export const guestSessionSchema = z.object({
  deviceId: z.string().trim().min(8).max(120).optional(),
  name: z.string().trim().min(1).max(80).optional(),
});

export const resendOtpSchema = z.object({
  email: safeEmail,
});

export const googleExchangeSchema = z.object({
  code: z.string().trim().min(16).max(256),
});
