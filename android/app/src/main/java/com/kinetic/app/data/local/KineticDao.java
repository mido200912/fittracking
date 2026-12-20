package com.kinetic.app.data.local;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.kinetic.app.data.local.entity.BodyMetricEntity;
import com.kinetic.app.data.local.entity.FoodLogEntity;
import com.kinetic.app.data.local.entity.PlaylistEntity;
import com.kinetic.app.data.local.entity.PlaylistItemEntity;
import com.kinetic.app.data.local.entity.ScheduleEventEntity;
import com.kinetic.app.data.local.entity.UserProfileEntity;
import com.kinetic.app.data.local.entity.WaterLogEntity;
import com.kinetic.app.data.local.entity.WorkoutSetLogEntity;

import java.util.List;

@Dao
public interface KineticDao {

    // Profile
    @Query("SELECT * FROM user_profile LIMIT 1")
    UserProfileEntity getProfile();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertProfile(UserProfileEntity profile);

    // Food Logs
    @Query("SELECT * FROM food_logs WHERE logDate = :date AND deletedAt IS NULL ORDER BY updatedAt DESC")
    List<FoodLogEntity> getFoodLogsForDate(String date);

    @Query("SELECT COALESCE(SUM(calories), 0) FROM food_logs WHERE logDate = :date AND deletedAt IS NULL")
    int getTotalCaloriesForDate(String date);

    @Query("SELECT COALESCE(SUM(proteinG), 0) FROM food_logs WHERE logDate = :date AND deletedAt IS NULL")
    double getTotalProteinForDate(String date);

    @Query("SELECT COALESCE(SUM(carbsG), 0) FROM food_logs WHERE logDate = :date AND deletedAt IS NULL")
    double getTotalCarbsForDate(String date);

    @Query("SELECT COALESCE(SUM(fatG), 0) FROM food_logs WHERE logDate = :date AND deletedAt IS NULL")
    double getTotalFatForDate(String date);

    @Query("SELECT COUNT(DISTINCT logDate) FROM food_logs WHERE deletedAt IS NULL")
    int getLoggedFoodDaysCount();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertFoodLog(FoodLogEntity log);

    @Query("DELETE FROM food_logs WHERE id = :id")
    void deleteFoodLog(String id);

    // Water Logs
    @Query("SELECT COALESCE(SUM(amountMl), 0) FROM water_logs WHERE logDate = :date AND deletedAt IS NULL")
    int getTotalWaterForDate(String date);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertWaterLog(WaterLogEntity log);

    // Body Metrics
    @Query("SELECT * FROM body_metrics ORDER BY logDate DESC, updatedAt DESC LIMIT 30")
    List<BodyMetricEntity> getRecentBodyMetrics();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertBodyMetric(BodyMetricEntity metric);

    @Query("DELETE FROM body_metrics WHERE id = :id")
    void deleteBodyMetric(String id);

    // Playlists & Items
    @Query("SELECT * FROM playlists WHERE deletedAt IS NULL ORDER BY updatedAt DESC")
    List<PlaylistEntity> getAllPlaylists();

    @Query("SELECT * FROM playlists WHERE type = :type AND deletedAt IS NULL ORDER BY updatedAt DESC")
    List<PlaylistEntity> getPlaylistsByType(String type);

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    PlaylistEntity getPlaylistById(String id);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertPlaylist(PlaylistEntity playlist);

    @Query("DELETE FROM playlists WHERE id = :id")
    void deletePlaylist(String id);

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC")
    List<PlaylistItemEntity> getItemsForPlaylist(String playlistId);

    @Query("SELECT * FROM playlist_items WHERE itemType = :itemType ORDER BY updatedAt DESC LIMIT 30")
    List<PlaylistItemEntity> getItemsByType(String itemType);

    @Query("SELECT COUNT(*) FROM playlist_items WHERE playlistId = :playlistId")
    int getItemCountForPlaylist(String playlistId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertPlaylistItem(PlaylistItemEntity item);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertPlaylistItems(List<PlaylistItemEntity> items);

    @Query("DELETE FROM playlist_items WHERE id = :id")
    void deletePlaylistItem(String id);

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    void deleteItemsForPlaylist(String playlistId);

    // Workout Set Logs (Progressive Overload & Analytics)
    @Query("SELECT * FROM workout_set_logs WHERE exerciseId = :exerciseId ORDER BY loggedAt DESC LIMIT 1")
    WorkoutSetLogEntity getLatestSetForExercise(String exerciseId);

    @Query("SELECT COUNT(DISTINCT sessionId) FROM workout_set_logs")
    int getTotalWorkoutSessionsCount();

    @Query("SELECT COALESCE(SUM(weightKg * reps), 0) FROM workout_set_logs")
    double getTotalVolumeKg();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertWorkoutSetLog(WorkoutSetLogEntity log);

    // Schedule Events
    @Query("SELECT * FROM schedule_events WHERE scheduledDate = :date ORDER BY scheduledTime ASC")
    List<ScheduleEventEntity> getScheduleForDate(String date);

    @Query("SELECT COUNT(*) FROM schedule_events WHERE scheduledDate = :date")
    int getScheduleCountForDate(String date);

    @Query("SELECT * FROM schedule_events ORDER BY scheduledDate ASC, scheduledTime ASC LIMIT 100")
    List<ScheduleEventEntity> getAllScheduledEvents();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertScheduleEvent(ScheduleEventEntity event);

    @Query("UPDATE schedule_events SET completed = :completed, updatedAt = :updatedAt WHERE id = :id")
    void setScheduleCompleted(String id, boolean completed, long updatedAt);

    @Query("DELETE FROM schedule_events WHERE id = :id")
    void deleteScheduleEvent(String id);
}
