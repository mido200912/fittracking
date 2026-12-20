package com.kinetic.app.ui.calendar;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.DateUtils;
import com.kinetic.app.data.local.KineticDao;
import com.kinetic.app.data.local.entity.ScheduleEventEntity;
import com.kinetic.app.reminders.AlarmScheduler;
import com.kinetic.app.ui.views.KineticMotion;
import com.kinetic.app.ui.views.TactileTouchListener;
import com.kinetic.app.widget.WidgetRefresher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class CalendarActivity extends AppCompatActivity {
    private final List<ScheduleEventEntity> events = new ArrayList<>();
    private RecyclerView.Adapter<RecyclerView.ViewHolder> adapter;
    private LinearLayout weekStrip;
    private TextView tvEmpty, tvDayHeader, btnPickTime;

    private String selectedDateIso = DateUtils.today();
    private String selectedEventType = "WORKOUT";
    private int selectedHour = 18;
    private int selectedMinute = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_calendar);

        View btnBack = findViewById(R.id.btn_back_calendar);
        EditText etTitle = findViewById(R.id.et_sched_title);
        btnPickTime = findViewById(R.id.btn_pick_time);
        View btnAdd = findViewById(R.id.btn_add_reminder);
        View btnPreset = findViewById(R.id.btn_preset_schedule);
        ChipGroup typeGroup = findViewById(R.id.chip_group_event_type);
        weekStrip = findViewById(R.id.week_strip_container);
        tvEmpty = findViewById(R.id.tv_calendar_empty);
        tvDayHeader = findViewById(R.id.tv_selected_day_header);
        RecyclerView rv = findViewById(R.id.rv_calendar_events);

        for (View v : new View[]{btnBack, btnPickTime, btnAdd, btnPreset}) {
            TactileTouchListener.attach(v);
        }

        btnBack.setOnClickListener(v -> finish());

        typeGroup.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chip_ev_meal) selectedEventType = "MEAL";
            else if (id == R.id.chip_ev_water) selectedEventType = "WATER";
            else if (id == R.id.chip_ev_supp) selectedEventType = "SUPPLEMENT";
            else selectedEventType = "WORKOUT";
        });

        btnPickTime.setOnClickListener(v -> {
            TimePickerDialog dlg = new TimePickerDialog(this, (view, h, m) -> {
                selectedHour = h;
                selectedMinute = m;
                btnPickTime.setText(String.format(Locale.US, "%02d:%02d", h, m));
            }, selectedHour, selectedMinute, true);
            dlg.show();
        });

        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_timeline_row, parent, false);
                return new RecyclerView.ViewHolder(v) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                ScheduleEventEntity ev = events.get(position);
                ((TextView) holder.itemView.findViewById(R.id.tv_time)).setText(ev.scheduledTime);
                ((TextView) holder.itemView.findViewById(R.id.tv_title)).setText(ev.title);
                ((TextView) holder.itemView.findViewById(R.id.tv_meta)).setText(eventTypeAr(ev.eventType) + " · " + ev.scheduledDate);
                ((TextView) holder.itemView.findViewById(R.id.tv_action_badge)).setText(ev.completed ? "تم ✓" : "مفعّل");
                holder.itemView.findViewById(R.id.node_dot).setBackgroundResource(
                        ev.completed ? R.drawable.bg_dot_done : R.drawable.bg_dot_signal);

                TactileTouchListener.attach(holder.itemView);
                holder.itemView.setOnClickListener(v -> {
                    KineticMotion.hapticTick(v);
                    AppDatabase.IO.execute(() -> {
                        AppDatabase.getInstance(CalendarActivity.this).kineticDao()
                                .setScheduleCompleted(ev.id, !ev.completed, System.currentTimeMillis());
                        WidgetRefresher.refreshAll(CalendarActivity.this);
                        loadEvents();
                    });
                });

                holder.itemView.setOnLongClickListener(v -> {
                    new AlertDialog.Builder(CalendarActivity.this)
                            .setTitle("حذف التذكير")
                            .setMessage("هل تريد حذف \"" + ev.title + "\"؟")
                            .setPositiveButton("حذف", (d, w) -> AppDatabase.IO.execute(() -> {
                                AppDatabase.getInstance(CalendarActivity.this).kineticDao().deleteScheduleEvent(ev.id);
                                WidgetRefresher.refreshAll(CalendarActivity.this);
                                loadEvents();
                            }))
                            .setNegativeButton("إلغاء", null)
                            .show();
                    return true;
                });
            }

            @Override
            public int getItemCount() {
                return events.size();
            }
        };
        rv.setAdapter(adapter);

        btnAdd.setOnClickListener(v -> {
            String title = etTitle.getText().toString().trim();
            if (title.isEmpty()) {
                Toast.makeText(this, "اكتب عنوان التذكير أولاً", Toast.LENGTH_SHORT).show();
                return;
            }
            KineticMotion.hapticTick(v);
            String timeStr = String.format(Locale.US, "%02d:%02d", selectedHour, selectedMinute);
            addEvent(title, timeStr, selectedEventType);
            etTitle.setText("");
        });

        btnPreset.setOnClickListener(v -> showQuickPresetsDialog());

        loadEvents();
    }

    private void addEvent(String title, String timeStr, String type) {
        ScheduleEventEntity ev = new ScheduleEventEntity();
        ev.id = UUID.randomUUID().toString();
        ev.title = title;
        ev.scheduledTime = timeStr;
        ev.scheduledDate = selectedDateIso;
        ev.eventType = type;
        ev.reminderEnabled = true;
        ev.updatedAt = System.currentTimeMillis();

        AlarmScheduler.scheduleDailyReminder(this, Math.abs(ev.id.hashCode()), ev.title, ev.scheduledTime);
        AppDatabase.IO.execute(() -> {
            AppDatabase.getInstance(this).kineticDao().upsertScheduleEvent(ev);
            WidgetRefresher.refreshAll(this);
            loadEvents();
            runOnUiThread(() -> Toast.makeText(this, "تم إضافة التذكير وتحديث الويدجت ✓", Toast.LENGTH_SHORT).show());
        });
    }

    private void showQuickPresetsDialog() {
        String[] presets = {
                "جدول 3 وجبات أساسية (09:00 / 14:30 / 20:30)",
                "تذكير شرب المياه (10:00 / 13:00 / 16:00 / 20:00)",
                "تذكير تمرين + بروتين بعد التمرين (18:00 / 19:30)"
        };
        new AlertDialog.Builder(this)
                .setTitle("إضافة جدول سريع لليوم المحدد")
                .setItems(presets, (d, which) -> {
                    AppDatabase.IO.execute(() -> {
                        KineticDao dao = AppDatabase.getInstance(this).kineticDao();
                        if (which == 0) {
                            insertPreset(dao, "وجبة الفطار", "09:00", "MEAL");
                            insertPreset(dao, "وجبة الغداء", "14:30", "MEAL");
                            insertPreset(dao, "وجبة العشاء", "20:30", "MEAL");
                        } else if (which == 1) {
                            insertPreset(dao, "شرب 500 مل مياه", "10:00", "WATER");
                            insertPreset(dao, "شرب 500 مل مياه", "13:00", "WATER");
                            insertPreset(dao, "شرب 500 مل مياه", "16:00", "WATER");
                            insertPreset(dao, "شرب 500 مل مياه", "20:00", "WATER");
                        } else {
                            insertPreset(dao, "موعد التمرين", "18:00", "WORKOUT");
                            insertPreset(dao, "وجبة وبروتين بعد التمرين", "19:30", "MEAL");
                        }
                        WidgetRefresher.refreshAll(this);
                        loadEvents();
                        runOnUiThread(() -> Toast.makeText(this, "تم تفعيل التذكيرات وتحديث الويدجت ✓", Toast.LENGTH_SHORT).show());
                    });
                })
                .show();
    }

    private void insertPreset(KineticDao dao, String title, String time, String type) {
        ScheduleEventEntity ev = new ScheduleEventEntity();
        ev.id = UUID.randomUUID().toString();
        ev.title = title;
        ev.scheduledDate = selectedDateIso;
        ev.scheduledTime = time;
        ev.eventType = type;
        ev.reminderEnabled = true;
        ev.updatedAt = System.currentTimeMillis();
        AlarmScheduler.scheduleDailyReminder(this, Math.abs(ev.id.hashCode()), ev.title, ev.scheduledTime);
        dao.upsertScheduleEvent(ev);
    }

    private void loadEvents() {
        AppDatabase.IO.execute(() -> {
            KineticDao dao = AppDatabase.getInstance(this).kineticDao();
            List<ScheduleEventEntity> loaded = dao.getScheduleForDate(selectedDateIso);
            int[] dayCounts = new int[7];
            String[] dayIsos = new String[7];
            for (int i = 0; i < 7; i++) {
                dayIsos[i] = DateUtils.daysOffset(i);
                dayCounts[i] = dao.getScheduleCountForDate(dayIsos[i]);
            }

            runOnUiThread(() -> {
                renderWeekStrip(dayIsos, dayCounts);
                tvDayHeader.setText("مواعيد " + selectedDateIso + " (" + loaded.size() + ") · اضغط للإنجاز أو مطولاً للحذف");
                events.clear();
                events.addAll(loaded);
                adapter.notifyDataSetChanged();
                tvEmpty.setVisibility(events.isEmpty() ? View.VISIBLE : View.GONE);
            });
        });
    }

    private void renderWeekStrip(String[] dayIsos, int[] counts) {
        weekStrip.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < 7; i++) {
            final String iso = dayIsos[i];
            boolean selected = iso.equals(selectedDateIso);
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, (int) (66 * d), 1f);
            lp.setMargins((int) (2 * d), 0, (int) (2 * d), 0);
            cell.setLayoutParams(lp);
            cell.setBackgroundResource(selected ? R.drawable.bg_btn_signal_sm : R.drawable.bg_plate_card);

            TextView tvDay = new TextView(this);
            tvDay.setText(DateUtils.shortDayLabelAr(i));
            tvDay.setTextSize(10f);
            tvDay.setTextColor(getColor(selected ? R.color.kinetic_on_signal : R.color.kinetic_muted));
            tvDay.setGravity(Gravity.CENTER);

            TextView tvNum = new TextView(this);
            tvNum.setText(DateUtils.dayNumber(i));
            tvNum.setTextSize(15f);
            tvNum.setTextColor(getColor(selected ? R.color.kinetic_on_signal : R.color.kinetic_ink));
            tvNum.setGravity(Gravity.CENTER);

            TextView tvDot = new TextView(this);
            tvDot.setText(counts[i] > 0 ? "•" : "");
            tvDot.setTextSize(14f);
            tvDot.setTextColor(getColor(selected ? R.color.kinetic_on_signal : R.color.kinetic_signal));
            tvDot.setGravity(Gravity.CENTER);

            cell.addView(tvDay);
            cell.addView(tvNum);
            cell.addView(tvDot);

            cell.setOnClickListener(v -> {
                KineticMotion.hapticTick(v);
                selectedDateIso = iso;
                loadEvents();
            });
            weekStrip.addView(cell);
        }
    }

    private String eventTypeAr(String type) {
        if ("WORKOUT".equals(type)) return "تمرين";
        if ("WATER".equals(type)) return "مياه";
        if ("SUPPLEMENT".equals(type)) return "مكملات";
        return "وجبة";
    }
}
