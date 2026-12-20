package com.kinetic.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "schedule_events")
public class ScheduleEventEntity {
    @PrimaryKey
    @NonNull
    public String id = "";
    public String eventType = "WORKOUT"; // WORKOUT | MEAL | WATER
    public String title = "";
    public String scheduledDate = ""; // YYYY-MM-DD
    public String scheduledTime = "18:00"; // HH:mm
    public String meta = "";
    public String playlistId = null;
    public int caloriesSnapshot = 0;
    public double proteinSnapshot = 0.0;
    public boolean completed = false;
    public boolean reminderEnabled = true;
    public long updatedAt = 0L;
}
