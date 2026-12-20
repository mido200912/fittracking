package com.kinetic.app.reminders;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.kinetic.app.KineticApp;
import com.kinetic.app.R;
import com.kinetic.app.ui.main.MainActivity;

public class ReminderReceiver extends BroadcastReceiver {
    public static final String EXTRA_TITLE = "reminder_title";
    public static final String EXTRA_NOTIFICATION_ID = "notification_id";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED && android.os.Build.VERSION.SDK_INT >= 33) {
            return;
        }

        String title = intent.getStringExtra(EXTRA_TITLE);
        if (title == null || title.isEmpty()) title = context.getString(R.string.app_name);
        int notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 1001);

        PendingIntent openApp = PendingIntent.getActivity(
                context,
                notifId,
                new Intent(context, MainActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, KineticApp.CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_kinetic_logo)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(title)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(openApp);

        NotificationManagerCompat.from(context).notify(notifId, builder.build());
    }
}
