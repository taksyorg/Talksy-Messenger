package com.talksy.messenger.data;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Запоминает последнее известное значение «исчезающих сообщений» (TTL) для чата.
 *
 * TTL хранится на сервере одной записью на ПАРУ собеседников (см. /chats/ttl), а не
 * отдельно для каждого пользователя — то есть включить или изменить его может любая
 * сторона переписки. До этого изменения нигде в интерфейсе не было видно: пользователь
 * мог не трогать настройку автоудаления, но сообщения всё равно начинали пропадать
 * навсегда, если собеседник включил таймер — выглядело это как баг приложения.
 * Этот класс позволяет заметить, что значение изменилось (кем бы оно ни было изменено),
 * чтобы показать пользователю предупреждение.
 */
public final class ChatTtlState {
    private ChatTtlState() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(Accounts.scope(c, "talksy_chat_ttl"), Context.MODE_PRIVATE);
    }

    /** -1, если значение ещё ни разу не было получено с сервера для этого собеседника. */
    public static int getKnown(Context c, long peerId) {
        return sp(c).getInt("peer_" + peerId, -1);
    }

    public static void setKnown(Context c, long peerId, int ttlSeconds) {
        sp(c).edit().putInt("peer_" + peerId, ttlSeconds).apply();
    }
}
