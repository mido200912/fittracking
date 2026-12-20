package com.kinetic.app.ui.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;

/**
 * Circular rest-countdown ring for Active Workout Player.
 */
public class RestTimerRingView extends View {
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private float progress = 1f;

    public RestTimerRingView(Context context) {
        super(context);
        init(context);
    }

    public RestTimerRingView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        float d = context.getResources().getDisplayMetrics().density;
        float sw = 6.5f * d;
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(sw);
        trackPaint.setColor(0xFF1F2937);

        fillPaint.setStyle(Paint.Style.STROKE);
        fillPaint.setStrokeWidth(sw);
        fillPaint.setStrokeCap(Paint.Cap.ROUND);
        fillPaint.setColor(0xFFFF5A1F);
    }

    public void setProgress(float ratio) {
        this.progress = Math.max(0f, Math.min(1f, ratio));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int size = Math.min(getWidth(), getHeight());
        if (size <= 0) return;
        float pad = fillPaint.getStrokeWidth();
        float left = (getWidth() - size) / 2f + pad;
        float top = (getHeight() - size) / 2f + pad;
        bounds.set(left, top, left + size - pad * 2f, top + size - pad * 2f);
        canvas.drawOval(bounds, trackPaint);
        canvas.drawArc(bounds, -90f, 360f * progress, false, fillPaint);
    }
}
