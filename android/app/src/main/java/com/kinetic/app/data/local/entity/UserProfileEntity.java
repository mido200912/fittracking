package com.kinetic.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "user_profile")
public class UserProfileEntity {
    @PrimaryKey
    @NonNull
    public String id = "guest";
    public String name = "";
    public String gender = "MALE";
    public int birthYear = 1998;
    public double heightCm = 175.0;
    public double weightKg = 75.0;
    public String activityLevel = "MODERATE";
    public String goal = "MAINTAIN";
    public String injuriesCsv = "";
    public String allergiesCsv = "";
    public int dailyCalories = 2290;
    public int dailyProteinG = 160;
    public int dailyCarbsG = 269;
    public int dailyFatG = 64;
    public int dailyWaterMl = 2800;
    public boolean onboardingDone = false;
    public boolean isGuest = true;
    public long updatedAt = 0L;
}
