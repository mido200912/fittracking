package com.kinetic.app.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Smooth hardware-accelerated Bezier line chart for weight tracking.
 */
public class WeightChartView extends View {
    public static final class Point {
        public final String label;
        public final float value;
        public Point(String label, float value) {
            this.label = label;
            this.value = value;
        }
    }

    private final List<Point> points = new ArrayList<>();
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path linePath = new Path();
    private final Path fillPath = new Path();

    public WeightChartView(Context context) {
        super(context);
        init(context);
    }

    public WeightChartView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        float d = context.getResources().getDisplayMetrics().density;

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * d);
        gridPaint.setColor(0xFF202B3A);
        gridPaint.setPathEffect(new DashPathEffect(new float[]{6f * d, 6f * d}, 0f));

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(3f * d);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setColor(0xFFFF5A1F);

        fillPaint.setStyle(Paint.Style.FILL);

        dotFillPaint.setStyle(Paint.Style.FILL);
        dotFillPaint.setColor(0xFFFF5A1F);

        dotRingPaint.setStyle(Paint.Style.STROKE);
        dotRingPaint.setStrokeWidth(2.5f * d);
        dotRingPaint.setColor(0xFFF5F8FC);

        textPaint.setColor(0xFF728296);
        textPaint.setTextSize(10.5f * d);
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setPoints(List<Point> list) {
        points.clear();
        if (list != null) points.addAll(list);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        float padL = 36f * d;
        float padR = 16f * d;
        float padT = 18f * d;
        float padB = 26f * d;
        float chartW = w - padL - padR;
        float chartH = h - padT - padB;

        if (points.isEmpty()) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(13f * d);
            canvas.drawText("سجّل وزنك لعرض منحنى التقدم هنا", w / 2f, h / 2f, textPaint);
            return;
        }

        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (Point p : points) {
            min = Math.min(min, p.value);
            max = Math.max(max, p.value);
        }
        if (Math.abs(max - min) < 0.5f) {
            min -= 1.5f;
            max += 1.5f;
        } else {
            float span = max - min;
            min -= span * 0.2f;
            max += span * 0.2f;
        }

        // Horizontal reference lines + labels
        textPaint.setTextSize(10f * d);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        for (int i = 0; i <= 2; i++) {
            float y = padT + chartH * i / 2f;
            canvas.drawLine(padL, y, w - padR, y, gridPaint);
            float val = max - (max - min) * i / 2f;
            canvas.drawText(String.format(Locale.US, "%.1f", val), padL - 6f * d, y + 4f * d, textPaint);
        }

        int n = points.size();
        float[] xs = new float[n];
        float[] ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = n == 1 ? (padL + chartW / 2f) : (padL + chartW * i / (n - 1f));
            ys[i] = padT + chartH * (1f - (points.get(i).value - min) / (max - min));
        }

        if (n >= 2) {
            linePath.reset();
            fillPath.reset();
            linePath.moveTo(xs[0], ys[0]);
            fillPath.moveTo(xs[0], padT + chartH);
            fillPath.lineTo(xs[0], ys[0]);
            for (int i = 0; i < n - 1; i++) {
                float midX = (xs[i] + xs[i + 1]) / 2f;
                linePath.cubicTo(midX, ys[i], midX, ys[i + 1], xs[i + 1], ys[i + 1]);
                fillPath.cubicTo(midX, ys[i], midX, ys[i + 1], xs[i + 1], ys[i + 1]);
            }
            fillPath.lineTo(xs[n - 1], padT + chartH);
            fillPath.close();

            fillPaint.setShader(new LinearGradient(
                    0, padT, 0, padT + chartH,
                    new int[]{0x55FF5A1F, 0x05FF5A1F},
                    null,
                    Shader.TileMode.CLAMP
            ));
            canvas.drawPath(fillPath, fillPaint);
            canvas.drawPath(linePath, linePaint);
        }

        textPaint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < n; i++) {
            boolean isLast = (i == n - 1);
            float r = isLast ? 5.5f * d : 3.5f * d;
            canvas.drawCircle(xs[i], ys[i], r, dotFillPaint);
            if (isLast) {
                canvas.drawCircle(xs[i], ys[i], r, dotRingPaint);
            }
            if (i == 0 || i == n - 1 || n <= 5 || i % 2 == 0) {
                canvas.drawText(points.get(i).label, xs[i], h - 6f * d, textPaint);
            }
        }
    }
}
