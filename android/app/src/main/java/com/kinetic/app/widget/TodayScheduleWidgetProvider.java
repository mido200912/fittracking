package com.kinetic.app.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.RemoteViews;

import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.DateUtils;
import com.kinetic.app.data.local.KineticDao;
import com.kinetic.app.data.local.entity.UserProfileEntity;
import com.kinetic.app.ui.main.MainActivity;
import com.kinetic.app.ui.nutrition.QuickLogActivity;

import java.util.Locale;

public class TodayScheduleWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        final PendingResult pendingResult = goAsync();
        AppDatabase.IO.execute(() -> {
            try {
                KineticDao dao = AppDatabase.getInstance(context).kineticDao();
                String today = DateUtils.today();
                UserProfileEntity profile = dao.getProfile();
                int targetCal = profile != null ? profile.dailyCalories : 2200;
                int targetProt = profile != null ? profile.dailyProteinG : 150;
                int targetWater = profile != null ? profile.dailyWaterMl : 2600;
                int eatenCal = dao.getTotalCaloriesForDate(today);
                double eatenProt = dao.getTotalProteinForDate(today);
                int waterMl = dao.getTotalWaterForDate(today);
                int remCal = Math.max(0, targetCal - eatenCal);
                int remProt = (int) Math.max(0, Math.round(targetProt - eatenProt));
                String summary = String.format(Locale.US, "متبقي %d سعرة · %d جم بروتين", remCal, remProt);
                String waterSummary = String.format(Locale.US, "المياه: %d / %d مل", waterMl, targetWater);

                for (int appWidgetId : appWidgetIds) {
                    RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_today_schedule);
                    views.setTextViewText(R.id.widget_macro_summary, summary);
                    views.setTextViewText(R.id.widget_water_summary, waterSummary);

                    Intent serviceIntent = new Intent(context, ScheduleWidgetService.class);
                    serviceIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId);
                    serviceIntent.setData(Uri.parse(serviceIntent.toUri(Intent.URI_INTENT_SCHEME)));
                    views.setRemoteAdapter(R.id.widget_schedule_list, serviceIntent);

                    Intent openApp = new Intent(context, MainActivity.class);
                    PendingIntent piMain = PendingIntent.getActivity(
                            context, 0, openApp,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                    );
                    Intent quickMeal = new Intent(context, QuickLogActivity.class);
                    PendingIntent piMeal = PendingIntent.getActivity(
                            context, 1, quickMeal,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                    );

                    views.setOnClickPendingIntent(R.id.widget_header_box, piMain);
                    views.setOnClickPendingIntent(R.id.widget_quick_add, piMeal);
                    views.setPendingIntentTemplate(R.id.widget_schedule_list, piMain);

                    appWidgetManager.updateAppWidget(appWidgetId, views);
                }
            } finally {
                if (pendingResult != null) pendingResult.finish();
            }
        });
    }
}
