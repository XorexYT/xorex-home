package com.gathin.tvhome;

import android.animation.TimeInterpolator;
import android.view.View;
import android.view.animation.PathInterpolator;

/** Material 3 motion shared by the menus and dialogs: the emphasized easing and the focus lift. */
final class M3 {
    /** Material 3 "emphasized decelerate": things arriving on screen. */
    static final TimeInterpolator EMPHASIZED_DECELERATE = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);
    /** Material 3 "standard": small state changes such as focus. */
    static final TimeInterpolator STANDARD = new PathInterpolator(0.2f, 0f, 0f, 1f);

    /** How long things take to enter, and how long a focus change takes, in milliseconds. */
    static final int ENTER_MS = 300;
    static final int FOCUS_MS = 150;

    private M3() {
    }

    /**
     * The focused item grows a little, as Material on TV does, so it reads from across the room. Replaces any
     * focus listener the view had. Without animations the size jumps straight there.
     */
    static void liftOnFocus(View view, float scale, boolean animate) {
        view.setOnFocusChangeListener((v, focused) -> {
            float to = focused ? scale : 1f;
            if (!animate) {
                v.setScaleX(to);
                v.setScaleY(to);
                return;
            }
            v.animate().scaleX(to).scaleY(to).setDuration(FOCUS_MS).setInterpolator(STANDARD).start();
        });
    }
}
