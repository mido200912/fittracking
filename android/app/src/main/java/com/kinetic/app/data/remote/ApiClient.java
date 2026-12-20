package com.kinetic.app.data.remote;

import android.content.Context;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kinetic.app.BuildConfig;
import com.kinetic.app.data.local.entity.UserProfileEntity;
import com.kinetic.app.data.prefs.TokenStore;

import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class ApiClient {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static volatile KineticApiService INSTANCE;
    private static final Object AUTH_LOCK = new Object();

    private ApiClient() {}

    private static String normalizedBaseUrl() {
        String baseUrl = BuildConfig.API_BASE_URL;
        return baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
    }

    public static KineticApiService getService(Context context) {
        if (INSTANCE == null) {
            synchronized (ApiClient.class) {
                if (INSTANCE == null) {
                    final TokenStore tokenStore = new TokenStore(context.getApplicationContext());
                    final String baseUrl = normalizedBaseUrl();

                    final OkHttpClient rawAuthClient = new OkHttpClient.Builder()
                            .connectTimeout(15, TimeUnit.SECONDS)
                            .readTimeout(25, TimeUnit.SECONDS)
                            .build();

                    OkHttpClient client = new OkHttpClient.Builder()
                            .connectTimeout(20, TimeUnit.SECONDS)
                            .readTimeout(45, TimeUnit.SECONDS)
                            .writeTimeout(25, TimeUnit.SECONDS)
                            .addInterceptor(chain -> {
                                Request original = chain.request();
                                String path = original.url().encodedPath();
                                boolean isAuthOrHealth = path.contains("/auth/") || path.endsWith("/health");

                                String token = tokenStore.getAccessToken();
                                if ((token == null || token.isEmpty()) && !isAuthOrHealth) {
                                    token = bootstrapGuestSession(rawAuthClient, baseUrl, tokenStore);
                                }

                                Request.Builder builder = original.newBuilder()
                                        .header("X-Device-Id", tokenStore.getOrCreateDeviceId());
                                if (token != null && !token.isEmpty() && !path.contains("/auth/guest") && !path.contains("/auth/refresh")) {
                                    builder.header("Authorization", "Bearer " + token);
                                }
                                return chain.proceed(builder.build());
                            })
                            .authenticator((route, response) -> {
                                if (responseCount(response) >= 2) return null;
                                String path = response.request().url().encodedPath();
                                if (path.contains("/auth/")) return null;

                                synchronized (AUTH_LOCK) {
                                    String refreshed = refreshOrGuest(rawAuthClient, baseUrl, tokenStore);
                                    if (refreshed == null || refreshed.isEmpty()) return null;
                                    return response.request().newBuilder()
                                            .header("Authorization", "Bearer " + refreshed)
                                            .build();
                                }
                            })
                            .build();

                    Retrofit retrofit = new Retrofit.Builder()
                            .baseUrl(baseUrl)
                            .client(client)
                            .addConverterFactory(GsonConverterFactory.create())
                            .build();

                    INSTANCE = retrofit.create(KineticApiService.class);
                }
            }
        }
        return INSTANCE;
    }

    private static int responseCount(Response response) {
        int count = 1;
        while ((response = response.priorResponse()) != null) {
            count++;
        }
        return count;
    }

    private static String bootstrapGuestSession(OkHttpClient rawClient, String baseUrl, TokenStore store) {
        synchronized (AUTH_LOCK) {
            String existing = store.getAccessToken();
            if (existing != null && !existing.isEmpty()) return existing;
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("deviceId", store.getOrCreateDeviceId());
                Request req = new Request.Builder()
                        .url(baseUrl + "api/v1/auth/guest")
                        .header("X-Device-Id", store.getOrCreateDeviceId())
                        .post(RequestBody.create(JSON, payload.toString()))
                        .build();
                try (Response res = rawClient.newCall(req).execute()) {
                    if (res.isSuccessful() && res.body() != null) {
                        JsonObject body = JsonParser.parseString(res.body().string()).getAsJsonObject();
                        String access = body.get("accessToken").getAsString();
                        String refresh = body.get("refreshToken").getAsString();
                        store.saveSession(access, refresh, "guest", true);
                        return access;
                    }
                }
            } catch (Exception ignored) {
            }
            return null;
        }
    }

    private static String refreshOrGuest(OkHttpClient rawClient, String baseUrl, TokenStore store) {
        String refresh = store.getRefreshToken();
        if (refresh != null && !refresh.isEmpty()) {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("refreshToken", refresh);
                Request req = new Request.Builder()
                        .url(baseUrl + "api/v1/auth/refresh")
                        .post(RequestBody.create(JSON, payload.toString()))
                        .build();
                try (Response res = rawClient.newCall(req).execute()) {
                    if (res.isSuccessful() && res.body() != null) {
                        JsonObject body = JsonParser.parseString(res.body().string()).getAsJsonObject();
                        String access = body.get("accessToken").getAsString();
                        String nextRefresh = body.get("refreshToken").getAsString();
                        store.saveSession(access, nextRefresh, store.getEmail(), store.isGuestSession());
                        return access;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (store.isGuestSession()) {
            store.clear();
            return bootstrapGuestSession(rawClient, baseUrl, store);
        }
        return null;
    }

    /**
     * Best-effort cloud sync of user profile so the backend Coach personalizes every plan.
     */
    public static void syncProfileToCloud(Context context, UserProfileEntity p) {
        if (p == null) return;
        JsonObject body = new JsonObject();
        body.addProperty("name", p.name != null && !p.name.isEmpty() ? p.name : "بطل كينتيك");
        body.addProperty("gender", "FEMALE".equalsIgnoreCase(p.gender) ? "FEMALE" : "MALE");
        body.addProperty("birthYear", p.birthYear > 1930 ? p.birthYear : 1998);
        body.addProperty("heightCm", p.heightCm > 100 ? p.heightCm : 176);
        body.addProperty("weightKg", p.weightKg > 30 ? p.weightKg : 78);
        body.addProperty("activityLevel", p.activityLevel != null && !p.activityLevel.isEmpty() ? p.activityLevel : "MODERATE");
        body.addProperty("goal", p.goal != null && !p.goal.isEmpty() ? p.goal : "MAINTAIN");
        body.addProperty("language", "ar");

        JsonArray injuries = new JsonArray();
        if (p.injuriesCsv != null && !p.injuriesCsv.trim().isEmpty()) {
            for (String s : p.injuriesCsv.split(",")) {
                String t = s.trim().toUpperCase();
                if (!t.isEmpty()) injuries.add(t);
            }
        }
        body.add("injuries", injuries);

        JsonArray allergies = new JsonArray();
        if (p.allergiesCsv != null && !p.allergiesCsv.trim().isEmpty()) {
            for (String s : p.allergiesCsv.split(",")) {
                String t = s.trim().toUpperCase();
                if (!t.isEmpty()) allergies.add(t);
            }
        }
        body.add("allergies", allergies);

        getService(context).updateProfile(body).enqueue(new Callback<JsonObject>() {
            @Override public void onResponse(Call<JsonObject> call, retrofit2.Response<JsonObject> response) {}
            @Override public void onFailure(Call<JsonObject> call, Throwable t) {}
        });
    }
}
