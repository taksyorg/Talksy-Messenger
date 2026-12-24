package com.talksy.messenger.data;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

import com.talksy.messenger.ui.widget.FxView;

import java.util.WeakHashMap;

/** Анимации подарков: «живое» покачивание, искры по касанию, полёт подарка при отправке. */
public final class GiftAnim {
    private GiftAnim() {}

    private static final WeakHashMap<View, ValueAnimator> IDLE = new WeakHashMap<>();

    /** Мягко покачивает картинку подарка. Останавливается, когда view уходит с экрана. */
    public static void idle(final View v) {
        if (v == null || !AnimUtils.isEnabled(v.getContext())) return;
        stop(v);
        final float d = v.getResources().getDisplayMetrics().density;
        final float phase = (float) (Math.random() * Math.PI * 2);
        final float amp = Math.max(2f, Math.min(6f, v.getLayoutParams() != null && v.getLayoutParams().height > 0
                ? v.getLayoutParams().height / d / 22f : 3f)) * d;
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(2600 + (long) (Math.random() * 900));
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.setInterpolator(new android.view.animation.LinearInterpolator());
        a.addUpdateListener(an -> {
            float t = (float) an.getAnimatedValue() * (float) (Math.PI * 2) + phase;
            v.setTranslationY((float) Math.sin(t) * -amp);
            v.setRotation((float) Math.sin(t + 1.2f) * 3.5f);
            float s = 1f + (float) Math.sin(t * 2f) * 0.018f;
            v.setScaleX(s);
            v.setScaleY(s);
        });
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) { }
            @Override public void onViewDetachedFromWindow(View view) { stop(view); view.removeOnAttachStateChangeListener(this); }
        });
        IDLE.put(v, a);
        a.start();
    }

    public static void stop(View v) {
        ValueAnimator a = IDLE.remove(v);
        if (a != null) a.cancel();
        if (v != null) { v.setTranslationY(0); v.setRotation(0); v.setScaleX(1f); v.setScaleY(1f); }
    }

    private static FxView overlay(Activity a) {
        ViewGroup content = a.findViewById(android.R.id.content);
        FxView fx = new FxView(a);
        fx.setClickable(false);
        content.addView(fx, new FrameLayout.LayoutParams(-1, -1));
        return fx;
    }

    private static void removeLater(Activity a, FxView fx, long ms) {
        fx.postDelayed(() -> {
            ViewGroup p = (ViewGroup) fx.getParent();
            if (p != null) p.removeView(fx);
        }, ms);
    }

    /** Искры вокруг view (по касанию подарка в чате). */
    public static void sparkle(Activity a, View anchor) {
        if (a == null || anchor == null || !AnimUtils.isEnabled(a)) return;
        int[] loc = new int[2], base = new int[2];
        anchor.getLocationOnScreen(loc);
        ((View) a.findViewById(android.R.id.content)).getLocationOnScreen(base);
        FxView fx = overlay(a);
        fx.burst(loc[0] - base[0] + anchor.getWidth() / 2f, loc[1] - base[1] + anchor.getHeight() / 2f, 26, true);
        anchor.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        anchor.animate().cancel();
        anchor.animate().scaleX(1.18f).scaleY(1.18f).setDuration(120).withEndAction(() ->
                anchor.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(new OvershootInterpolator(4f)).start()).start();
        removeLater(a, fx, 2200);
    }

    /**
     * Подарок вылетает из центра экрана вверх с салютом. По окончании вызывает after.
     * Картинка берётся из drawable уже показанного подарка.
     */
    public static void fly(Activity a, Drawable drawable, Runnable after) {
        if (a == null || a.isFinishing() || !AnimUtils.isEnabled(a)) {
            if (after != null) after.run();
            return;
        }
        ViewGroup content = a.findViewById(android.R.id.content);
        final float d = a.getResources().getDisplayMetrics().density;
        FxView fx = overlay(a);
        ImageView iv = null;
        if (drawable != null) {
            iv = new ImageView(a);
            iv.setImageDrawable(drawable.getConstantState() != null ? drawable.getConstantState().newDrawable().mutate() : drawable);
            int size = (int) (150 * d);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size, size, android.view.Gravity.CENTER);
            content.addView(iv, lp);
            iv.setScaleX(0.4f);
            iv.setScaleY(0.4f);
            iv.setAlpha(0f);
            final ImageView fiv = iv;
            iv.animate().alpha(1f).scaleX(1.25f).scaleY(1.25f).setDuration(260).setInterpolator(new OvershootInterpolator(2.5f))
                    .withEndAction(() -> fiv.animate().translationY(-content.getHeight() * 0.65f).scaleX(0.5f).scaleY(0.5f).alpha(0f)
                            .setDuration(620).setInterpolator(new AccelerateInterpolator(1.4f)).start()).start();
        }
        final ImageView fiv2 = iv;
        content.postDelayed(() -> {
            fx.burst(content.getWidth() / 2f, content.getHeight() / 2f, 40, true);
            fx.firework(content.getWidth() * 0.3f, content.getHeight() * 0.32f, 0xFFFFD60A);
            fx.firework(content.getWidth() * 0.7f, content.getHeight() * 0.28f, 0xFF4CC9F0);
            content.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }, 380);
        content.postDelayed(() -> {
            if (fiv2 != null && fiv2.getParent() != null) ((ViewGroup) fiv2.getParent()).removeView(fiv2);
            if (after != null) after.run();
        }, 1150);
        removeLater(a, fx, 2600);
    }
}
