package com.kinetic.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "water_logs")
public class WaterLogEntity {
    @PrimaryKey
    @NonNull
    public String id = "";
    public String logDate = "";
    public int amountMl = 250;
    public long loggedAt = 0L;
    public long updatedAt = 0L;
    public Long deletedAt = null;
}
