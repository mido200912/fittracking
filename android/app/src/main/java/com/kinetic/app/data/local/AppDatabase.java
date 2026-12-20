package com.kinetic.app.data.local;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

import com.kinetic.app.data.local.entity.BodyMetricEntity;
import com.kinetic.app.data.local.entity.FoodLogEntity;
import com.kinetic.app.data.local.entity.PlaylistEntity;
import com.kinetic.app.data.local.entity.PlaylistItemEntity;
import com.kinetic.app.data.local.entity.ScheduleEventEntity;
import com.kinetic.app.data.local.entity.UserProfileEntity;
import com.kinetic.app.data.local.entity.WaterLogEntity;
import com.kinetic.app.data.local.entity.WorkoutSetLogEntity;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Database(
        entities = {
                UserProfileEntity.class,
                FoodLogEntity.class,
                WaterLogEntity.class,
                BodyMetricEntity.class,
                PlaylistEntity.class,
                PlaylistItemEntity.class,
                WorkoutSetLogEntity.class,
                ScheduleEventEntity.class
        },
        version = 2,
        exportSchema = false
)
public abstract class AppDatabase extends RoomDatabase {
    private static volatile AppDatabase INSTANCE;
    public static final ExecutorService IO = Executors.newFixedThreadPool(4);

    public abstract KineticDao kineticDao();

    public static AppDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    "kinetic.db"
                            )
                            .fallbackToDestructiveMigration()
                            .build();
                }
            }
        }
        return INSTANCE;
    }
}
