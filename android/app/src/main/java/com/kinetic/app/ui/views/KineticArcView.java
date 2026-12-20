package com.kinetic.app.ui.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.kinetic.app.R;

/**
 * Precision 240-degree athletic chronograph fuel dial with tick marks and animated sweep.
 */
public class KineticArcView extends View {
    private static final float START_ANGLE = 150f;
    private static final float TOTAL_SWEEP = 240f;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcBounds = new RectF();

    private float animatedProgress = 0f;
    private float targetProgress = 0f;
    private int lastWidth = 0;
    private ValueAnimator animator;

    public KineticArcView(Context context) {
        super(context);
        init(context);
    }

    public KineticArcView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        float d = context.getResources().getDisplayMetrics().density;
        float strokePx = 13f * d;

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(strokePx);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setColor(ContextCompat.getColor(context, R.color.macro_track));

        fillPaint.setStyle(Paint.Style.STROKE);
        fillPaint.setStrokeWidth(strokePx);
        fillPaint.setStrokeCap(Paint.Cap.ROUND);
        fillPaint.setColor(ContextCompat.getColor(context, R.color.kinetic_signal));

        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(strokePx * 2.1f);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setColor(0x28FF5A1F);

        tickPaint.setStyle(Paint.Style.STROKE);
        tickPaint.setStrokeWidth(1.5f * d);
        tickPaint.setStrokeCap(Paint.Cap.ROUND);
        tickPaint.setColor(0x448796A8);

        knobPaint.setStyle(Paint.Style.FILL);
        knobPaint.setColor(0xFFFFFFFF);
    }

    public void setProgress(float ratio) {
        float clamped = Math.max(0f, Math.min(1f, ratio));
        if (Math.abs(clamped - targetProgress) < 0.002f && Math.abs(animatedProgress - clamped) < 0.002f) {
            return;
        }
        targetProgress = clamped;
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(animatedProgress, targetProgress);
        animator.setDuration(460);
        animator.setInterpolator(new DecelerateInterpolator(2.2f));
        animator.addUpdateListener(a -> {
            animatedProgress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) animator.cancel();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        float pad = 22f * d;
        float diameter = Math.min(w - pad * 2f, h * 1.15f - pad);
        float left = (w - diameter) / 2f;
        float top = pad * 0.7f;
        arcBounds.set(left, top, left + diameter, top + diameter);

        if (w != lastWidth) {
            lastWidth = w;
            fillPaint.setShader(new LinearGradient(
                    left, top + diameter, left + diameter, top,
                    new int[]{0xFFFF5A1F, 0xFFFF8A3D, 0xFFFFB26B},
                    null,
                    Shader.TileMode.CLAMP
            ));
        }

        // Precision outer chronograph ticks
        float cx = arcBounds.centerX();
        float cy = arcBounds.centerY();
        float outerR = diameter / 2f + 11f * d;
        float innerR = diameter / 2f + 6f * d;
        int tickCount = 24;
        for (int i = 0; i <= tickCount; i++) {
            double rad = Math.toRadians(START_ANGLE + (TOTAL_SWEEP * i / tickCount));
            float sx = (float) (cx + Math.cos(rad) * innerR);
            float sy = (float) (cy + Math.sin(rad) * innerR);
            float ex = (float) (cx + Math.cos(rad) * (i % 6 == 0 ? outerR + 2f * d : outerR));
            float ey = (float) (cy + Math.sin(rad) * (i % 6 == 0 ? outerR + 2f * d : outerR));
            canvas.drawLine(sx, sy, ex, ey, tickPaint);
        }

        // Track
        canvas.drawArc(arcBounds, START_ANGLE, TOTAL_SWEEP, false, trackPaint);

        // Animated progress + subtle ambient halo + crisp end knob
        if (animatedProgress > 0.005f) {
            float sweep = TOTAL_SWEEP * animatedProgress;
            canvas.drawArc(arcBounds, START_ANGLE, sweep, false, glowPaint);
            canvas.drawArc(arcBounds, START_ANGLE, sweep, false, fillPaint);

            double tipRad = Math.toRadians(START_ANGLE + sweep);
            float kx = (float) (cx + Math.cos(tipRad) * (diameter / 2f));
            float ky = (float) (cy + Math.sin(tipRad) * (diameter / 2f));
            canvas.drawCircle(kx, ky, 4.2f * d, knobPaint);
        }
    }
}
