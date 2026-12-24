package com.talksy.messenger.data;

import android.app.Activity;
import android.view.MotionEvent;
import android.view.View;

import com.talksy.messenger.R;

public class AnimUtils {

    /** Экраны открываются и закрываются мгновенно, без сдвигов и затуханий. */
    public static void forward(Activity activity) {
        activity.overridePendingTransition(0, 0);
    }

    public static void back(Activity activity) {
        activity.overridePendingTransition(0, 0);
    }

    public static boolean isEnabled(Activity activity) {
        return new Prefs(activity).getBool(Prefs.KEY_ANIMATIONS_ENABLED, true);
    }

    public static boolean isEnabled(android.content.Context context) {
        try { return new Prefs(context).getBool(Prefs.KEY_ANIMATIONS_ENABLED, true); } catch (Exception e) { return true; }
    }

    public static void pressScale(View view) {
        view.setOnTouchListener((v, event) -> {
            if (!isEnabled((Activity) v.getContext())) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(100).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(150)
                            .setInterpolator(new android.view.animation.OvershootInterpolator())
                            .start();
                    break;
            }
            return false;
        });
    }

    public static void press(final View v) {
        if (v == null || v.getStateListAnimator() != null) return;
        try {
            android.animation.AnimatorSet down = new android.animation.AnimatorSet();
            down.playTogether(
                    android.animation.ObjectAnimator.ofFloat(v, View.SCALE_X, 0.95f),
                    android.animation.ObjectAnimator.ofFloat(v, View.SCALE_Y, 0.95f));
            down.setDuration(110);
            android.animation.AnimatorSet up = new android.animation.AnimatorSet();
            up.playTogether(
                    android.animation.ObjectAnimator.ofFloat(v, View.SCALE_X, 1f),
                    android.animation.ObjectAnimator.ofFloat(v, View.SCALE_Y, 1f));
            up.setDuration(260);
            up.setInterpolator(new android.view.animation.OvershootInterpolator(2.4f));
            android.animation.StateListAnimator sla = new android.animation.StateListAnimator();
            sla.addState(new int[]{android.R.attr.state_pressed}, down);
            sla.addState(new int[]{}, up);
            v.setStateListAnimator(sla);
        } catch (Throwable ignored) {}
    }

    public static void pressEverywhere(View root) {
        if (root == null) return;
        if (root.hasOnClickListeners() && !(root instanceof android.widget.EditText) && !(root instanceof android.widget.CompoundButton)) {
            press(root);
        }
        if (root instanceof android.view.ViewGroup && !(root instanceof androidx.recyclerview.widget.RecyclerView)) {
            android.view.ViewGroup g = (android.view.ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) pressEverywhere(g.getChildAt(i));
        }
    }

    public static void wiggle(View v) {
        v.animate().rotation(14f).setDuration(90).withEndAction(() ->
                v.animate().rotation(-12f).setDuration(110).withEndAction(() ->
                        v.animate().rotation(0f).setDuration(220)
                                .setInterpolator(new android.view.animation.OvershootInterpolator(3f)).start()).start()).start();
    }

    public static void sendFlight(View v) {
        v.animate().translationX(26f).translationY(-26f).scaleX(0.7f).scaleY(0.7f).rotation(-18f).setDuration(130).withEndAction(() -> {
            v.setTranslationX(-26f);
            v.setTranslationY(26f);
            v.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).rotation(0f).setDuration(320)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();
        }).start();
    }

    private static boolean isEnabledSafe(View v) {
        try { return new Prefs(v.getContext()).getBool(Prefs.KEY_ANIMATIONS_ENABLED, true); } catch (Exception e) { return true; }
    }

    public static void shake(final View v) {
        if (v == null || !isEnabledSafe(v)) return;
        final float d = v.getResources().getDisplayMetrics().density;
        android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofFloat(v, View.TRANSLATION_X,
                0f, -14f * d, 12f * d, -9f * d, 7f * d, -4f * d, 2f * d, 0f);
        a.setDuration(480);
        a.start();
        try { v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); } catch (Throwable ignored) {}
    }

    public static void heartBounce(final View v) {
        if (v == null) return;
        v.animate().cancel();
        v.setScaleX(0.4f);
        v.setScaleY(0.4f);
        v.animate().scaleX(1.5f).scaleY(1.5f).setDuration(140).withEndAction(() ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(420)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(4f)).start()).start();
        try { v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); } catch (Throwable ignored) {}
    }

    /** Короткий «пульс»: вид увеличивается и возвращается (новая реакция, выросла сумма и т.п.). */
    public static void pulse(final View v) {
        if (v == null || !isEnabled(v.getContext())) return;
        v.animate().cancel();
        v.setScaleX(1f); v.setScaleY(1f);
        v.animate().scaleX(1.28f).scaleY(1.28f).setDuration(120)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(220)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(3f)).start()).start();
    }

    /** Пульс, только если для того же ключа (id сообщения) значение поменялось с прошлой привязки. */
    public static void pulseIfChanged(View v, long key, String value) {
        Object old = v.getTag(0x7f0b0000 ^ 0x5a5a);
        String now = key + "|" + value;
        if (old instanceof String) {
            String o = (String) old;
            if (o.startsWith(key + "|") && !o.equals(now)) pulse(v);
        }
        v.setTag(0x7f0b0000 ^ 0x5a5a, now);
    }

    public static void cascade(android.view.ViewGroup root) {
        if (root == null) return;

        if (!isEnabled(root.getContext())) {
            for (int i = 0; i < root.getChildCount(); i++) {
                root.getChildAt(i).setAlpha(1f);
                root.getChildAt(i).setTranslationY(0f);
            }
            return;
        }

        for (int i = 0; i < root.getChildCount(); i++) {
            android.view.View child = root.getChildAt(i);
            child.animate().cancel();
            child.setAlpha(0f);
            child.setTranslationY(18f * root.getResources().getDisplayMetrics().density);
            child.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(i * 45L)
                    .setDuration(260)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
        }
    }

}
