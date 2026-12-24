package com.talksy.messenger.extra;

import android.content.Context;
import android.widget.Toast;

import org.json.JSONArray;

/** Достижения: считаются по счётчикам, которые ведут остальные функции. */
public final class XAch {
    private XAch() {}

    public static final String[] NAMES = {"Первый снежок", "Снеговик", "Дед Мороз", "Записная книжка", "Неделя подряд",
            "Рекордсмен", "Час в приложении", "Свои шаблоны", "Исследователь ленты"};
    public static final String[] DESC = {"Поймайте снежинку", "Поймайте 40 снежинок", "Поймайте 600 снежинок", "Заведите 5 заметок",
            "Бонус 7 дней подряд", "Наберите 25 в игре", "Проведите час в приложении за день", "Добавьте 6 быстрых ответов", "Откройте ленту"};
    public static final int[] GOAL = {1, 40, 600, 5, 7, 25, 3600, 6, 1};

    public static int value(Context c, int i) {
        switch (i) {
            case 0: case 1: case 2: return XPrefs.getInt(c, "snow_caught", 0);
            case 3: return XPrefs.getArr(c, "notes").length();
            case 4: return XPrefs.getInt(c, "snow_streak", 0);
            case 5: return XPrefs.getInt(c, "snow_rec", 0);
            case 6: return ScreenTime.seconds(c, XPrefs.today());
            case 7: return XPrefs.getArr(c, "qr").length();
            case 8: return XPrefs.getInt(c, "feed_opened", 0);
            default: return 0;
        }
    }

    public static void check(Context c) {
        try {
            JSONArray got = XPrefs.getArr(c, "ach");
            for (int i = 0; i < NAMES.length; i++) {
                if (value(c, i) < GOAL[i]) continue;
                boolean has = false;
                for (int k = 0; k < got.length(); k++) if (NAMES[i].equals(got.optString(k))) has = true;
                if (!has) {
                    got.put(NAMES[i]);
                    XPrefs.putArr(c, "ach", got);
                    Toast.makeText(c.getApplicationContext(), "🏆 Достижение: " + NAMES[i], Toast.LENGTH_LONG).show();
                }
            }
        } catch (Exception ignored) { }
    }
}
