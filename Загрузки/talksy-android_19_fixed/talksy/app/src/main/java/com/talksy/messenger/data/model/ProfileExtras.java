package com.talksy.messenger.data.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Ответ GET /profile/extras/<uid> — «дополнения профиля»: канал, привязанный к профилю,
 * и список треков («сейчас слушает» показываем первый трек списка).
 * См. серверный profile_extras.py (уже установлен на сервере — install(app, globals())
 * вызывается в server.py, поэтому новый серверный код тут не нужен, только клиент).
 */
public class ProfileExtras {
    public boolean self;
    public long balance = -1; // -1 = скрыт/не пришёл
    public final List<Track> music = new ArrayList<>();
    public Channel channel; // null — не привязан или скрыт
    public boolean hideBalance, hideMusic, hideChannel; // валидны только когда self==true

    public static class Track {
        public long id;
        public String title = "";
        public String artist = "";
        public String url = "";
        public long durationMs;
    }

    public static class Channel {
        public long id;
        public String name = "";
        public String handle = "";
        public String avatarUrl = "";
        public int subscribers;
        public boolean isPrivate;
        public String description = "";
    }
}
