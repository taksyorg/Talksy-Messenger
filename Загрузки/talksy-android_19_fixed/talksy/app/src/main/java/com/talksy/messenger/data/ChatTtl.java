package com.talksy.messenger.data;

import android.content.Context;
import com.talksy.messenger.R;

/**
 * Единый список вариантов «исчезающих сообщений» (TTL) и подписей к ним.
 * Раньше эти же 5 значений были продублированы в ChatActivity (TTL_VALUES) и
 * UserProfileActivity (PROFILE_TTL_VALUES) — вынесено сюда, чтобы не держать
 * в двух местах одну и ту же константу (должна совпадать с CHAT_TTL_CHOICES на сервере).
 */
public final class ChatTtl {
    private ChatTtl() {}

    public static final int[] VALUES = {0, 3600, 86400, 604800, 2592000};

    public static CharSequence[] labels(Context c) {
        return new CharSequence[]{
                c.getString(R.string.ttl_off), c.getString(R.string.ttl_hour),
                c.getString(R.string.ttl_day), c.getString(R.string.ttl_week), c.getString(R.string.ttl_month)
        };
    }

    /** Подпись для произвольного значения в секундах (для бейджа/уведомления, а не для списка выбора). */
    public static String label(Context c, int seconds) {
        if (seconds == 3600) return c.getString(R.string.ttl_hour);
        if (seconds == 86400) return c.getString(R.string.ttl_day);
        if (seconds == 604800) return c.getString(R.string.ttl_week);
        if (seconds == 2592000) return c.getString(R.string.ttl_month);
        return c.getString(R.string.ttl_off);
    }

    public static int checkedIndex(int currentSeconds) {
        for (int i = 0; i < VALUES.length; i++) if (VALUES[i] == currentSeconds) return i;
        return 0;
    }
}
