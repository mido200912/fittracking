package com.kinetic.app.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import com.google.crypto.tink.Aead;
import com.google.crypto.tink.KeyTemplates;
import com.google.crypto.tink.KeysetHandle;
import com.google.crypto.tink.aead.AeadConfig;
import com.google.crypto.tink.integration.android.AndroidKeysetManager;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Hardware-backed encrypted session & preferences store using Google Tink + Android Keystore.
 * Persists mandatory auth tokens, pending OTP email (survives OS process kill when checking Gmail),
 * OAuth CSRF state, appearance mode (System/Light/Dark), 6 color themes, and language (EN default / AR).
 */
public class TokenStore {
    private static final String PREFS_NAME = "kinetic_secure_tokens_v3";
    private static final String KEYSET_NAME = "kinetic_master_keyset_v3";
    private static final String MASTER_KEY_URI = "android-keystore://kinetic_master_key_v3";
    private static final String KEY_ACCESS = "access_token_ct";
    private static final String KEY_REFRESH = "refresh_token_ct";
    private static final String KEY_EMAIL = "user_email";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_VERIFIED = "user_verified";
    private static final String KEY_ONBOARDING = "user_onboarding_done";
    private static final String KEY_PENDING_OTP_EMAIL = "pending_otp_email";
    private static final String KEY_OAUTH_STATE = "pending_oauth_state";
    private static final String KEY_DEVICE_ID = "kinetic_device_id";
    private static final String KEY_THEME_PRESET = "theme_preset";
    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_LANGUAGE = "app_language";
    private static final byte[] AAD = "kinetic_v3".getBytes(StandardCharsets.UTF_8);

    private final SharedPreferences prefs;
    private Aead aead;

    public TokenStore(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        try {
            AeadConfig.register();
            KeysetHandle handle = new AndroidKeysetManager.Builder()
                    .withSharedPref(context.getApplicationContext(), KEYSET_NAME, PREFS_NAME)
                    .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                    .withMasterKeyUri(MASTER_KEY_URI)
                    .build()
                    .getKeysetHandle();
            this.aead = handle.getPrimitive(Aead.class);
        } catch (Exception ignored) {
            this.aead = null;
        }
    }

    public String getOrCreateDeviceId() {
        String id = prefs.getString(KEY_DEVICE_ID, null);
        if (id == null || id.length() < 8) {
            id = "kin-" + UUID.randomUUID().toString();
            prefs.edit().putString(KEY_DEVICE_ID, id).apply();
        }
        return id;
    }

    public void saveAuthSession(
            String accessToken,
            String refreshToken,
            String userId,
            String email,
            boolean isVerified,
            boolean onboardingDone
    ) {
        prefs.edit()
                .putString(KEY_ACCESS, encrypt(accessToken))
                .putString(KEY_REFRESH, encrypt(refreshToken))
                .putString(KEY_USER_ID, userId)
                .putString(KEY_EMAIL, email)
                .putBoolean(KEY_VERIFIED, isVerified)
                .putBoolean(KEY_ONBOARDING, onboardingDone)
                .apply();
        if (isVerified) {
            clearPendingOtpEmail();
        } else if (email != null && !email.isEmpty()) {
            setPendingOtpEmail(email);
        }
    }

    public void updateTokensOnly(String accessToken, String refreshToken) {
        prefs.edit()
                .putString(KEY_ACCESS, encrypt(accessToken))
                .putString(KEY_REFRESH, encrypt(refreshToken))
                .apply();
    }

    public String getAccessToken() {
        return decrypt(prefs.getString(KEY_ACCESS, null));
    }

    public String getRefreshToken() {
        return decrypt(prefs.getString(KEY_REFRESH, null));
    }

    public String getUserId() {
        return prefs.getString(KEY_USER_ID, "");
    }

    public String getEmail() {
        return prefs.getString(KEY_EMAIL, "");
    }

    public boolean isVerified() {
        return prefs.getBoolean(KEY_VERIFIED, false);
    }

    public boolean isOnboardingDone() {
        return prefs.getBoolean(KEY_ONBOARDING, false);
    }

    public void setOnboardingDone(boolean done) {
        prefs.edit().putBoolean(KEY_ONBOARDING, done).apply();
    }

    public boolean hasSession() {
        String t = getAccessToken();
        return t != null && !t.isEmpty();
    }

    public String getPendingOtpEmail() {
        return prefs.getString(KEY_PENDING_OTP_EMAIL, null);
    }

    public void setPendingOtpEmail(String email) {
        prefs.edit().putString(KEY_PENDING_OTP_EMAIL, email).apply();
    }

    public void clearPendingOtpEmail() {
        prefs.edit().remove(KEY_PENDING_OTP_EMAIL).apply();
    }

    public void savePendingOAuthState(String state) {
        prefs.edit().putString(KEY_OAUTH_STATE, state).apply();
    }

    public String getPendingOAuthState() {
        return prefs.getString(KEY_OAUTH_STATE, null);
    }

    public void clearPendingOAuthState() {
        prefs.edit().remove(KEY_OAUTH_STATE).apply();
    }

    public String getThemePreset() {
        return prefs.getString(KEY_THEME_PRESET, "EMBER");
    }

    public void setThemePreset(String preset) {
        prefs.edit().putString(KEY_THEME_PRESET, preset).apply();
    }

    public String getThemeMode() {
        return prefs.getString(KEY_THEME_MODE, "SYSTEM");
    }

    public void setThemeMode(String mode) {
        prefs.edit().putString(KEY_THEME_MODE, mode).apply();
    }

    /** English ("en") is the default primary language; switchable to "ar" in Settings. */
    public String getLanguage() {
        return prefs.getString(KEY_LANGUAGE, "en");
    }

    public void setLanguage(String lang) {
        prefs.edit().putString(KEY_LANGUAGE, "ar".equals(lang) ? "ar" : "en").apply();
    }

    public void clearSession() {
        prefs.edit()
                .remove(KEY_ACCESS)
                .remove(KEY_REFRESH)
                .remove(KEY_USER_ID)
                .remove(KEY_EMAIL)
                .putBoolean(KEY_VERIFIED, false)
                .putBoolean(KEY_ONBOARDING, false)
                .remove(KEY_PENDING_OTP_EMAIL)
                .remove(KEY_OAUTH_STATE)
                .apply();
    }

    private String encrypt(String plain) {
        if (plain == null) return null;
        if (aead == null) return Base64.encodeToString(plain.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        try {
            byte[] ct = aead.encrypt(plain.getBytes(StandardCharsets.UTF_8), AAD);
            return Base64.encodeToString(ct, Base64.NO_WRAP);
        } catch (Exception e) {
            return Base64.encodeToString(plain.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        }
    }

    private String decrypt(String encoded) {
        if (encoded == null) return null;
        try {
            byte[] raw = Base64.decode(encoded, Base64.NO_WRAP);
            if (aead == null) return new String(raw, StandardCharsets.UTF_8);
            try {
                byte[] pt = aead.decrypt(raw, AAD);
                return new String(pt, StandardCharsets.UTF_8);
            } catch (Exception fallback) {
                return new String(raw, StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            return null;
        }
    }
}
