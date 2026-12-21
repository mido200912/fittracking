package com.kinetic.app.widget;

import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.DateUtils;
import com.kinetic.app.data.local.entity.ScheduleEventEntity;
import com.kinetic.app.data.prefs.TokenStore;

import java.util.ArrayList;
import java.util.List;

public class ScheduleWidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext());
    }

    private static final class Factory implements RemoteViewsFactory {
        private final Context context;
        private final List<ScheduleEventEntity> rows = new ArrayList<>();

        Factory(Context context) {
            this.context = context;
        }

        @Override
        public void onCreate() {
            onDataSetChanged();
        }

        @Override
        public void onDataSetChanged() {
            rows.clear();
            List<ScheduleEventEntity> todayEvents = AppDatabase.getInstance(context)
                    .kineticDao()
                    .getScheduleForDate(DateUtils.today());
            if (todayEvents != null) {
                rows.addAll(todayEvents);
            }
        }

        @Override public void onDestroy() { rows.clear(); }

        @Override
        public int getCount() {
            return Math.max(1, rows.size());
        }

        @Override
        public RemoteViews getViewAt(int position) {
            RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.item_widget_row);
            boolean isAr = "ar".equals(new TokenStore(context).getLanguage());
            if (rows.isEmpty()) {
                rv.setTextViewText(R.id.widget_row_time, "—");
                rv.setTextViewText(R.id.widget_row_title, isAr ? "أضف مواعيدك من الكالندر" : "Add schedule events in Calendar");
            } else {
                ScheduleEventEntity ev = rows.get(position);
                rv.setTextViewText(R.id.widget_row_time, ev.scheduledTime);
                rv.setTextViewText(R.id.widget_row_title, (ev.completed ? "✓ " : "") + ev.title);
            }
            rv.setOnClickFillInIntent(R.id.widget_row_root, new Intent());
            return rv;
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean hasStableIds() { return true; }
    }
}
