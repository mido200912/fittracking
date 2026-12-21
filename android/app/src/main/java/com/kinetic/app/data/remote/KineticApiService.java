package com.kinetic.app.data.remote;

import com.google.gson.JsonObject;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface KineticApiService {

    @POST("api/v1/auth/register")
    Call<JsonObject> register(@Body JsonObject body);

    @POST("api/v1/auth/verify-otp")
    Call<JsonObject> verifyOtp(@Body JsonObject body);

    @POST("api/v1/auth/resend-otp")
    Call<JsonObject> resendOtp(@Body JsonObject body);

    @POST("api/v1/auth/login")
    Call<JsonObject> login(@Body JsonObject body);

    @POST("api/v1/auth/google/exchange")
    Call<JsonObject> exchangeGoogleCode(@Body JsonObject body);

    @POST("api/v1/auth/refresh")
    Call<JsonObject> refreshToken(@Body JsonObject body);

    @POST("api/v1/auth/forgot-password")
    Call<JsonObject> forgotPassword(@Body JsonObject body);

    @POST("api/v1/auth/reset-password")
    Call<JsonObject> resetPassword(@Body JsonObject body);

    @POST("api/v1/auth/logout")
    Call<JsonObject> logout();

    @DELETE("api/v1/auth/account")
    Call<JsonObject> deleteAccount();

    @GET("api/v1/profile")
    Call<JsonObject> getProfile();

    @PUT("api/v1/profile")
    Call<JsonObject> updateProfile(@Body JsonObject body);

    @POST("api/v1/sync/push")
    Call<JsonObject> syncPush(@Body JsonObject body);

    @GET("api/v1/sync/pull")
    Call<JsonObject> syncPull(@Query("since") long sinceMs);

    @GET("api/v1/foods/search")
    Call<JsonObject> searchFoods(@Query("q") String query, @Query("limit") int limit);

    @GET("api/v1/foods/barcode/{code}")
    Call<JsonObject> lookupBarcode(@Path("code") String barcode);

    @POST("api/v1/ai/generate-workout-playlist")
    Call<JsonObject> buildWorkoutPlan(@Body JsonObject body);

    @POST("api/v1/ai/generate-meal-playlist")
    Call<JsonObject> buildMealPlan(@Body JsonObject body);

    @POST("api/v1/ai/suggest-meals")
    Call<JsonObject> suggestMeals(@Body JsonObject body);

    @POST("api/v1/ai/parse-meal")
    Call<JsonObject> estimateMeal(@Body JsonObject body);

    @POST("api/v1/ai/swap-exercise")
    Call<JsonObject> swapExercise(@Body JsonObject body);

    @POST("api/v1/ai/discover-restaurants")
    Call<JsonObject> discoverRestaurants(@Body JsonObject body);

    @POST("api/v1/ai/coach-ask")
    Call<JsonObject> askCoach(@Body JsonObject body);

    @POST("api/v1/ai/weekly-checkin")
    Call<JsonObject> weeklyCheckin(@Body JsonObject body);

    @POST("api/v1/playlists/{id}/share")
    Call<JsonObject> sharePlaylist(@Path("id") String playlistId);

    @POST("api/v1/playlists/shared/{code}/import")
    Call<JsonObject> importSharedPlaylist(@Path("code") String shareCode);
}
