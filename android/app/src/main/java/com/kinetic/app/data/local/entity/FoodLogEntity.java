package com.kinetic.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "food_logs")
public class FoodLogEntity {
    @PrimaryKey
    @NonNull
    public String id = "";
    public String logDate = ""; // YYYY-MM-DD
    public String mealSlot = "LUNCH";
    public String foodName = "";
    public double grams = 100.0;
    public int calories = 0;
    public double proteinG = 0.0;
    public double carbsG = 0.0;
    public double fatG = 0.0;
    public boolean isQuickEstimate = false;
    public long updatedAt = 0L;
    public Long deletedAt = null;
}
