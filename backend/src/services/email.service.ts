import type { AppEnv } from '../config/env.js';

export interface EmailDeliveryResult {
  delivered: boolean;
  sandboxRestricted?: boolean;
}

export interface EmailService {
  sendOtp(
    email: string,
    code: string,
    purpose: 'VERIFY_EMAIL' | 'RESET_PASSWORD',
  ): Promise<EmailDeliveryResult | void>;
}

const EMAIL_TIMEOUT_MS = 6_000;

export function createEmailService(env: AppEnv, fetchFn: typeof fetch = fetch): EmailService {
  if (env.emailProvider === 'resend' && env.resendApiKey) {
    return {
      async sendOtp(email, code, purpose) {
        const subject =
          purpose === 'VERIFY_EMAIL'
            ? 'KINETIC — Verify Your Email'
            : 'KINETIC — Reset Your Password';
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), EMAIL_TIMEOUT_MS);
        try {
          const res = await fetchFn('https://api.resend.com/emails', {
            method: 'POST',
            headers: {
              Authorization: `Bearer ${env.resendApiKey}`,
              'Content-Type': 'application/json',
            },
            signal: controller.signal,
            body: JSON.stringify({
              from: env.emailFrom,
              to: [email],
              subject,
              text: `Your KINETIC verification code is: ${code}. It expires in 10 minutes.`,
            }),
          });
          if (!res.ok) {
            const errBody = await res.text().catch(() => '');
            // Resend free/sandbox returns 403/422 for unverified domains or test addresses
            if (res.status === 403 || res.status === 422) {
              console.warn(
                `[KINETIC Mail:${purpose}] Resend sandbox/domain restriction (${res.status}): ${errBody.slice(0, 180)}`,
              );
              return { delivered: false, sandboxRestricted: true };
            }
            console.warn(`[KINETIC Mail:${purpose}] Resend non-OK status ${res.status}`);
            return { delivered: false, sandboxRestricted: true };
          }
          return { delivered: true };
        } catch (err) {
          console.warn(
            `[KINETIC Mail:${purpose}] Network/timeout sending OTP via Resend:`,
            err instanceof Error ? err.message : String(err),
          );
          return { delivered: false, sandboxRestricted: true };
        } finally {
          clearTimeout(timer);
        }
      },
    };
  }

  return {
    async sendOtp(email, code, purpose) {
      if (env.nodeEnv !== 'test') {
        console.info(`[KINETIC Mail:${purpose}] To=${email} Code=${code}`);
      }
      return { delivered: true };
    },
  };
}
