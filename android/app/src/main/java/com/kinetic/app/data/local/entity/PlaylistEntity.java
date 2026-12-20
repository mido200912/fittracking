package com.kinetic.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "playlists")
public class PlaylistEntity {
    @PrimaryKey
    @NonNull
    public String id = "";
    public String type = "WORKOUT"; // WORKOUT | MEAL_PLAN | RESTAURANT
    public String title = "";
    public String description = "";
    public String source = "MANUAL"; // COACH | MANUAL | IMPORTED
    public String shareCode = null;
    public long updatedAt = 0L;
    public Long deletedAt = null;
}
