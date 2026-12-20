package com.kinetic.app.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 7-day rounded capsule bar chart for calorie adherence vs daily target.
 */
public class WeeklyCaloriesChartView extends View {
    public static final class DayBar {
        public final String dayLabel;
        public final int calories;
        public DayBar(String dayLabel, int calories) {
            this.dayLabel = dayLabel;
            this.calories = calories;
        }
    }

    private final List<DayBar> bars = new ArrayList<>();
    private int targetCalories = 2200;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint targetLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public WeeklyCaloriesChartView(Context context) {
        super(context);
        init(context);
    }

    public WeeklyCaloriesChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        float d = context.getResources().getDisplayMetrics().density;
        trackPaint.setColor(0xFF1A222E);
        targetLinePaint.setStyle(Paint.Style.STROKE);
        targetLinePaint.setStrokeWidth(1.5f * d);
        targetLinePaint.setColor(0xAAFF8A3D);
        targetLinePaint.setPathEffect(new DashPathEffect(new float[]{6f * d, 5f * d}, 0f));
        labelPaint.setColor(0xFF8796A8);
        labelPaint.setTextSize(10.5f * d);
        labelPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(List<DayBar> data, int dailyTarget) {
        bars.clear();
        if (data != null) bars.addAll(data);
        targetCalories = Math.max(1000, dailyTarget);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || bars.isEmpty()) return;

        float d = getResources().getDisplayMetrics().density;
        float padT = 14f * d;
        float padB = 24f * d;
        float chartH = h - padT - padB;

        int maxVal = Math.max(targetCalories, 1000);
        for (DayBar b : bars) maxVal = Math.max(maxVal, b.calories);
        maxVal = (int) Math.round(maxVal * 1.15);

        // Target reference line
        float targetY = padT + chartH * (1f - (float) targetCalories / maxVal);
        canvas.drawLine(8f * d, targetY, w - 8f * d, targetY, targetLinePaint);

        int n = bars.size();
        float slotW = w / (float) n;
        float barW = Math.min(22f * d, slotW * 0.48f);
        float radius = barW / 2f;

        for (int i = 0; i < n; i++) {
            DayBar b = bars.get(i);
            float cx = slotW * i + slotW / 2f;
            rect.set(cx - barW / 2f, padT, cx + barW / 2f, padT + chartH);
            canvas.drawRoundRect(rect, radius, radius, trackPaint);

            if (b.calories > 0) {
                float ratio = Math.min(1f, (float) b.calories / maxVal);
                float top = padT + chartH * (1f - ratio);
                if (b.calories > targetCalories * 1.15f) {
                    barPaint.setColor(0xFFEF4444);
                } else if (b.calories >= targetCalories * 0.8f) {
                    barPaint.setColor(0xFF10B981);
                } else {
                    barPaint.setColor(0xFFFF5A1F);
                }
                rect.set(cx - barW / 2f, top, cx + barW / 2f, padT + chartH);
                canvas.drawRoundRect(rect, radius, radius, barPaint);
            }

            canvas.drawText(b.dayLabel, cx, h - 6f * d, labelPaint);
        }
    }
}
