package com.talksy.messenger.data;

import android.content.Context;
import android.graphics.Color;

import com.talksy.messenger.R;

/**
 * Цветовая схема пузырей сообщений (Настройки → Оформление → "Цветовая схема чата").
 * Раньше цвета были захардкожены в colors.xml (bubble_in / accent / accent2) —
 * теперь это один из нескольких пресетов, которые читают BubbleRadius.applyIn/applyOut
 * и LiquidGlass.applyBubble. По умолчанию выбран пресет 0 — старое поведение без изменений.
 */
public final class BubbleTheme {
    private BubbleTheme() {}

    public static class Preset {
        public final int inLight, inDark, outStart, outEnd;
        Preset(int inLight, int inDark, int outStart, int outEnd) {
            this.inLight = inLight; this.inDark = inDark; this.outStart = outStart; this.outEnd = outEnd;
        }
    }

    // 0 — Обычная (прежнее поведение: белый/тёмно-синий входящий, сине-фиолетовый градиент исходящий)
    // 1 — Тёмно-бордовая (приглушённый баклажан / тёмно-красный, как в Night-темах других мессенджеров)
    // 2 — Графит (нейтральные серые тона)
    private static final Preset[] PRESETS = {
            new Preset(Color.parseColor("#FFFFFF"), Color.parseColor("#2A3B50"), Color.parseColor("#6366F1"), Color.parseColor("#8B5CF6")),
            new Preset(Color.parseColor("#362742"), Color.parseColor("#362742"), Color.parseColor("#7A1F23"), Color.parseColor("#4A1518")),
            new Preset(Color.parseColor("#E9E9EC"), Color.parseColor("#2E2E33"), Color.parseColor("#4B4B52"), Color.parseColor("#2F2F34")),
    };

    public static CharSequence[] labels(Context c) {
        return new CharSequence[]{
                c.getString(R.string.bubble_theme_default),
                c.getString(R.string.bubble_theme_maroon),
                c.getString(R.string.bubble_theme_graphite),
        };
    }

    public static int currentIndex(Context c) {
        int i = (int) new Prefs(c).getLong(Prefs.KEY_BUBBLE_THEME, 0);
        return (i >= 0 && i < PRESETS.length) ? i : 0;
    }

    public static void setIndex(Context c, int index) {
        if (index < 0 || index >= PRESETS.length) index = 0;
        new Prefs(c).putLong(Prefs.KEY_BUBBLE_THEME, index);
    }

    private static boolean isNight(Context c) {
        int mode = c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return mode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    public static int inColor(Context c) {
        Preset p = PRESETS[currentIndex(c)];
        return isNight(c) ? p.inDark : p.inLight;
    }

    public static int outStart(Context c) { return PRESETS[currentIndex(c)].outStart; }
    public static int outEnd(Context c) { return PRESETS[currentIndex(c)].outEnd; }
}
