package com.kinetic.app.reminders;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.entity.ScheduleEventEntity;

import java.util.List;

public class BootCompletedReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        AppDatabase.IO.execute(() -> {
            List<ScheduleEventEntity> events = AppDatabase.getInstance(context)
                    .kineticDao()
                    .getAllScheduledEvents();
            for (ScheduleEventEntity ev : events) {
                if (ev.reminderEnabled) {
                    AlarmScheduler.scheduleDailyReminder(
                            context,
                            Math.abs(ev.id.hashCode()),
                            ev.title,
                            ev.scheduledTime
                    );
                }
            }
        });
    }
}
