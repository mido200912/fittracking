package com.kinetic.app.ui.views;

import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * Emil Kowalski design-engineering motion primitives:
 * subtle ease-out entrances (never scale 0), tactile press & clean haptics.
 */
public final class KineticMotion {
    private static final DecelerateInterpolator EASE_OUT = new DecelerateInterpolator(2.0f);

    private KineticMotion() {}

    public static void staggerReveal(View... views) {
        if (views == null) return;
        float shiftPx = 0f;
        for (int i = 0; i < views.length; i++) {
            View v = views[i];
            if (v == null) continue;
            if (shiftPx == 0f) {
                shiftPx = 10f * v.getResources().getDisplayMetrics().density;
            }
            v.setAlpha(0f);
            v.setTranslationY(shiftPx);
            v.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(i * 40L)
                    .setDuration(240L)
                    .setInterpolator(EASE_OUT)
                    .start();
        }
    }

    public static void hapticTick(View view) {
        if (view != null) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }
}
