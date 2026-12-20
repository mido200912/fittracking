package com.kinetic.app.widget;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;

import com.kinetic.app.R;

public final class WidgetRefresher {
    private WidgetRefresher() {}

    public static void refreshAll(Context context) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(context);
        ComponentName cn = new ComponentName(context, TodayScheduleWidgetProvider.class);
        int[] ids = mgr.getAppWidgetIds(cn);
        if (ids != null && ids.length > 0) {
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.widget_schedule_list);
            new TodayScheduleWidgetProvider().onUpdate(context, mgr, ids);
        }
    }
}
