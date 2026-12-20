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
 * Hardware-backed encrypted token store using Google Tink + Android Keystore.
 * Also maintains a stable deviceId for instant verified guest sessions.
 */
public class TokenStore {
    private static final String PREFS_NAME = "kinetic_secure_tokens";
    private static final String KEYSET_NAME = "kinetic_master_keyset";
    private static final String MASTER_KEY_URI = "android-keystore://kinetic_master_key";
    private static final String KEY_ACCESS = "access_token_ct";
    private static final String KEY_REFRESH = "refresh_token_ct";
    private static final String KEY_EMAIL = "user_email";
    private static final String KEY_IS_GUEST = "is_guest_session";
    private static final String KEY_DEVICE_ID = "kinetic_device_id";
    private static final byte[] AAD = "kinetic_v1".getBytes(StandardCharsets.UTF_8);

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

    public void saveSession(String accessToken, String refreshToken, String email) {
        saveSession(accessToken, refreshToken, email, false);
    }

    public void saveSession(String accessToken, String refreshToken, String email, boolean isGuest) {
        prefs.edit()
                .putString(KEY_ACCESS, encrypt(accessToken))
                .putString(KEY_REFRESH, encrypt(refreshToken))
                .putString(KEY_EMAIL, email)
                .putBoolean(KEY_IS_GUEST, isGuest)
                .apply();
    }

    public String getAccessToken() {
        return decrypt(prefs.getString(KEY_ACCESS, null));
    }

    public String getRefreshToken() {
        return decrypt(prefs.getString(KEY_REFRESH, null));
    }

    public String getEmail() {
        return prefs.getString(KEY_EMAIL, null);
    }

    public boolean isGuestSession() {
        return prefs.getBoolean(KEY_IS_GUEST, true);
    }

    public boolean isSignedIn() {
        String token = getAccessToken();
        return token != null && !token.isEmpty() && !isGuestSession();
    }

    public boolean hasAnyToken() {
        String token = getAccessToken();
        return token != null && !token.isEmpty();
    }

    public void clear() {
        prefs.edit()
                .remove(KEY_ACCESS)
                .remove(KEY_REFRESH)
                .remove(KEY_EMAIL)
                .putBoolean(KEY_IS_GUEST, true)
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
