package com.kinetic.app;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;

public class KineticApp extends Application {
    public static final String CHANNEL_REMINDERS = "kinetic_reminders";
    public static final String CHANNEL_TIMER = "kinetic_rest_timer";

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannels();
    }

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager == null) return;

            NotificationChannel reminders = new NotificationChannel(
                    CHANNEL_REMINDERS,
                    "Schedule Reminders",
                    NotificationManager.IMPORTANCE_HIGH
            );
            reminders.setDescription("Meals, workouts, and hydration reminders");

            NotificationChannel timer = new NotificationChannel(
                    CHANNEL_TIMER,
                    "Rest Timer",
                    NotificationManager.IMPORTANCE_LOW
            );
            timer.setDescription("Active workout rest countdown");

            manager.createNotificationChannel(reminders);
            manager.createNotificationChannel(timer);
        }
    }
}
