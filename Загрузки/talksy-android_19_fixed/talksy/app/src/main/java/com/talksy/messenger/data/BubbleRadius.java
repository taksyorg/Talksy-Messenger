package com.talksy.messenger.data;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import com.talksy.messenger.R;

/**
 * Настройка «скруглённости» пузырей сообщений.
 * Раньше радиус был зашит прямо в drawable (bg_bubble_in/bg_bubble_out — 24dp/8dp) —
 * теперь пользователь выбирает один из пресетов в Настройки → Оформление, а фон
 * пузыря строится на лету (GradientDrawable) с теми же цветами, что и раньше в XML.
 * Радиус «хвостика» всегда минимальный — так он остаётся узнаваемым при любом пресете.
 */
public final class BubbleRadius {
    private BubbleRadius() {}

    public static final int[] VALUES = {8, 16, 24, 32};
    private static final int TAIL_DP = 8;
    private static final int DEFAULT_INDEX = 2; // 24dp — прежнее поведение по умолчанию

    public static CharSequence[] labels(Context c) {
        return new CharSequence[]{
                c.getString(R.string.bubble_radius_square),
                c.getString(R.string.bubble_radius_soft),
                c.getString(R.string.bubble_radius_round),
                c.getString(R.string.bubble_radius_extra),
        };
    }

    public static int currentIndex(Context c) {
        int saved = (int) new Prefs(c).getLong(Prefs.KEY_BUBBLE_RADIUS, VALUES[DEFAULT_INDEX]);
        for (int i = 0; i < VALUES.length; i++) if (VALUES[i] == saved) return i;
        return DEFAULT_INDEX;
    }

    public static void setIndex(Context c, int index) {
        if (index < 0 || index >= VALUES.length) index = DEFAULT_INDEX;
        new Prefs(c).putLong(Prefs.KEY_BUBBLE_RADIUS, VALUES[index]);
    }

    private static float dp(Context c, int v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    /** Фон входящего пузыря: сплошной цвет bubble_in, хвостик снизу-слева (как в bg_bubble_in.xml). */
    public static void applyIn(View v, Context c) {
        if (v == null) return;
        float r = dp(c, VALUES[currentIndex(c)]);
        float tail = dp(c, TAIL_DP);
        GradientDrawable d = new GradientDrawable();
        d.setColor(BubbleTheme.inColor(c));
        // Порядок setCornerRadii: TL,TL, TR,TR, BR,BR, BL,BL
        d.setCornerRadii(new float[]{r, r, r, r, r, r, tail, tail});
        v.setBackground(d);
    }

    /** Фон исходящего пузыря: градиент accent→accent2, хвостик снизу-справа (как в bg_bubble_out.xml). */
    public static void applyOut(View v, Context c) {
        if (v == null) return;
        float r = dp(c, VALUES[currentIndex(c)]);
        float tail = dp(c, TAIL_DP);
        GradientDrawable d = new GradientDrawable();
        d.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        d.setColors(new int[]{BubbleTheme.outStart(c), BubbleTheme.outEnd(c)});
        d.setCornerRadii(new float[]{r, r, r, r, tail, tail, r, r});
        v.setBackground(d);
    }
}
