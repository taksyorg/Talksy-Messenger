package com.talksy.messenger.data;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Локальные, не серверные настройки приватности по собеседнику: запрет копирования сообщений
 * и экрана (FLAG_SECURE) в этом чате, и отметка «пожаловался». Ничего из этого не уходит
 * на сервер — хранится только в SharedPreferences на самом телефоне, по текущему аккаунту.
 */
public final class ChatPrivacy {
    private ChatPrivacy() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(Accounts.scope(c, "talksy_chat_privacy"), Context.MODE_PRIVATE);
    }

    public static boolean isCopyForbidden(Context c, long peerId) {
        if (peerId <= 0) return false;
        return sp(c).getBoolean("nocopy_" + peerId, false);
    }

    public static void setCopyForbidden(Context c, long peerId, boolean forbidden) {
        if (peerId <= 0) return;
        sp(c).edit().putBoolean("nocopy_" + peerId, forbidden).apply();
    }

    public static boolean isReported(Context c, long peerId) {
        if (peerId <= 0) return false;
        return sp(c).getBoolean("reported_" + peerId, false);
    }

    public static void setReported(Context c, long peerId) {
        if (peerId <= 0) return;
        sp(c).edit().putBoolean("reported_" + peerId, true).putLong("reported_at_" + peerId, System.currentTimeMillis()).apply();
    }
}
