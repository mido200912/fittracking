package com.kinetic.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "workout_set_logs")
public class WorkoutSetLogEntity {
    @PrimaryKey
    @NonNull
    public String id = "";
    public String sessionId = "";
    public String exerciseId = "";
    public int setNumber = 1;
    public double weightKg = 0.0;
    public int reps = 10;
    public boolean completed = true;
    public long loggedAt = 0L;
}
