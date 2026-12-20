package com.kinetic.app.ui.progress;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.DateUtils;
import com.kinetic.app.data.local.KineticDao;
import com.kinetic.app.data.local.entity.BodyMetricEntity;
import com.kinetic.app.data.local.entity.UserProfileEntity;
import com.kinetic.app.ui.views.KineticMotion;
import com.kinetic.app.ui.views.TactileTouchListener;
import com.kinetic.app.ui.views.WeeklyCaloriesChartView;
import com.kinetic.app.ui.views.WeightChartView;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class ProgressActivity extends AppCompatActivity {
    private WeightChartView weightChart;
    private WeeklyCaloriesChartView caloriesChart;
    private TextView tvWeightDelta, tvWorkouts, tvVolume;
    private LinearLayout historyContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_progress);

        View btnBack = findViewById(R.id.btn_back_progress);
        EditText etWeight = findViewById(R.id.et_log_weight);
        View btnSave = findViewById(R.id.btn_save_weight);
        weightChart = findViewById(R.id.weight_chart_view);
        caloriesChart = findViewById(R.id.calories_chart_view);
        tvWeightDelta = findViewById(R.id.tv_kpi_weight_delta);
        tvWorkouts = findViewById(R.id.tv_kpi_workouts);
        tvVolume = findViewById(R.id.tv_kpi_volume);
        historyContainer = findViewById(R.id.weight_history_container);

        TactileTouchListener.attach(btnBack);
        TactileTouchListener.attach(btnSave);
        btnBack.setOnClickListener(v -> finish());

        btnSave.setOnClickListener(v -> {
            double w;
            try {
                w = Double.parseDouble(etWeight.getText().toString().trim());
                if (w < 25 || w > 300) throw new IllegalArgumentException();
            } catch (Exception e) {
                Toast.makeText(this, "أدخل وزن صحيح بالكيلو (بين 25 و300)", Toast.LENGTH_SHORT).show();
                return;
            }
            KineticMotion.hapticTick(v);
            BodyMetricEntity m = new BodyMetricEntity();
            m.id = UUID.randomUUID().toString();
            m.logDate = DateUtils.today();
            m.weightKg = w;
            m.updatedAt = System.currentTimeMillis();

            AppDatabase.IO.execute(() -> {
                AppDatabase.getInstance(this).kineticDao().upsertBodyMetric(m);
                runOnUiThread(() -> {
                    etWeight.setText("");
                    Toast.makeText(this, "تم تسجيل الوزن: " + w + " كجم", Toast.LENGTH_SHORT).show();
                });
                loadAnalytics();
            });
        });

        loadAnalytics();
    }

    private void loadAnalytics() {
        AppDatabase.IO.execute(() -> {
            KineticDao dao = AppDatabase.getInstance(this).kineticDao();
            UserProfileEntity profile = dao.getProfile();
            List<BodyMetricEntity> list = dao.getRecentBodyMetrics();
            int workouts = dao.getTotalWorkoutSessionsCount();
            double volume = dao.getTotalVolumeKg();
            int targetCal = profile != null ? profile.dailyCalories : 2200;

            List<WeeklyCaloriesChartView.DayBar> dayBars = new ArrayList<>();
            for (int delta = -6; delta <= 0; delta++) {
                String iso = DateUtils.daysOffset(delta);
                int cals = dao.getTotalCaloriesForDate(iso);
                dayBars.add(new WeeklyCaloriesChartView.DayBar(DateUtils.shortDayLabelAr(delta), cals));
            }

            List<WeightChartView.Point> chartPts = new ArrayList<>();
            List<BodyMetricEntity> asc = new ArrayList<>(list);
            Collections.reverse(asc);
            for (BodyMetricEntity b : asc) {
                chartPts.add(new WeightChartView.Point(DateUtils.shortDateLabel(b.logDate), (float) b.weightKg));
            }

            runOnUiThread(() -> {
                NumberFormat nf = NumberFormat.getIntegerInstance(Locale.US);
                tvWorkouts.setText(String.valueOf(workouts));
                tvVolume.setText(nf.format(Math.round(volume)) + " كجم");

                if (list.size() >= 2) {
                    double diff = list.get(0).weightKg - list.get(list.size() - 1).weightKg;
                    String sign = diff > 0 ? "+" : "";
                    tvWeightDelta.setText(String.format(Locale.US, "%s%.1f كجم", sign, diff));
                } else if (list.size() == 1) {
                    tvWeightDelta.setText(String.format(Locale.US, "%.1f كجم", list.get(0).weightKg));
                } else {
                    tvWeightDelta.setText("--");
                }

                weightChart.setPoints(chartPts);
                caloriesChart.setData(dayBars, targetCal);

                historyContainer.removeAllViews();
                LayoutInflater inf = LayoutInflater.from(this);
                if (list.isEmpty()) {
                    View empty = inf.inflate(R.layout.item_exercise_row, historyContainer, false);
                    ((TextView) empty.findViewById(R.id.tv_item_title)).setText("لا توجد قراءات وزن مسجّلة بعد");
                    ((TextView) empty.findViewById(R.id.tv_item_subtitle)).setText("سجّل وزنك بالأعلى ليظهر المنحنى والتقدّم الأسبوعي.");
                    ((TextView) empty.findViewById(R.id.tv_item_tag)).setText("جديد");
                    historyContainer.addView(empty);
                    return;
                }
                for (BodyMetricEntity b : list) {
                    View row = inf.inflate(R.layout.item_exercise_row, historyContainer, false);
                    ((TextView) row.findViewById(R.id.tv_item_title)).setText(String.format(Locale.US, "%.1f كجم", b.weightKg));
                    ((TextView) row.findViewById(R.id.tv_item_subtitle)).setText("تاريخ القياس: " + b.logDate);
                    ((TextView) row.findViewById(R.id.tv_item_tag)).setText("مسجّل");
                    TactileTouchListener.attach(row);
                    row.setOnLongClickListener(v -> {
                        new AlertDialog.Builder(this)
                                .setTitle("حذف القراءة")
                                .setMessage("هل تريد حذف قياس " + b.weightKg + " كجم؟")
                                .setPositiveButton("حذف", (d, w) -> AppDatabase.IO.execute(() -> {
                                    dao.deleteBodyMetric(b.id);
                                    loadAnalytics();
                                }))
                                .setNegativeButton("إلغاء", null)
                                .show();
                        return true;
                    });
                    historyContainer.addView(row);
                }
            });
        });
    }
}
