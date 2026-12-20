package com.kinetic.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "playlist_items")
public class PlaylistItemEntity {
    @PrimaryKey
    @NonNull
    public String id = "";
    public String playlistId = "";
    public int position = 0;
    public String itemType = "EXERCISE"; // EXERCISE | MEAL | RESTAURANT
    public String exerciseId = "";
    public String title = "";
    public String subtitle = "";
    public String imageUrl = "";
    public int sets = 3;
    public String repsRange = "8-12";
    public int restSeconds = 90;
    public String mapsUrl = "";
    public int estimatedCalories = 0;
    public double estimatedProteinG = 0.0;
    public long updatedAt = 0L;
}
