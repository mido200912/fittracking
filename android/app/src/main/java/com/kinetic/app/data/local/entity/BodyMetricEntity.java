package com.kinetic.app.data.local.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "body_metrics")
public class BodyMetricEntity {
    @PrimaryKey
    @NonNull
    public String id = "";
    public String logDate = "";
    public double weightKg = 0.0;
    public Double waistCm = null;
    public long updatedAt = 0L;
}
