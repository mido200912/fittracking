package com.kinetic.app.ui.views;

import android.annotation.SuppressLint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * Tactile press feedback following emil-design-eng principles:
 * subtle scale(0.97) on press, snappy 120ms ease-out release, optional light haptic.
 */
public final class TactileTouchListener implements View.OnTouchListener {
    private static final float PRESSED_SCALE = 0.97f;
    private static final long DURATION_MS = 120L;
    private static final DecelerateInterpolator EASE_OUT = new DecelerateInterpolator(2.2f);

    public static void attach(View view) {
        view.setOnTouchListener(new TactileTouchListener());
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouch(View v, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            v.animate().scaleX(PRESSED_SCALE).scaleY(PRESSED_SCALE)
                    .setDuration(DURATION_MS).setInterpolator(EASE_OUT).start();
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            v.animate().scaleX(1f).scaleY(1f)
                    .setDuration(DURATION_MS).setInterpolator(EASE_OUT).start();
        }
        return false;
    }
}
