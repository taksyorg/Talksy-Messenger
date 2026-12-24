package com.talksy.messenger.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.talksy.messenger.data.model.DeviceSession;
import com.talksy.messenger.net.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Чат «Уведомления»: рассылки с сервера (/notices), локальные события безопасности,
 * подсказка про день рождения и проверка новых входов в аккаунт.
 * Все данные хранятся отдельно для каждого аккаунта.
 */
public final class Notices {
    private Notices() {}

    public static class Item {
        public long id;
        public String kind = "news";
        public String title = "";
        public String body = "";
        public String actionType = "";
        public String actionArg = "";
        public String actionLabel = "";
        public long timeMs;
        public boolean local;
        /** Праздничные поля: именинник, возраст, подарок и показ полноэкранного поздравления. */
        public boolean forYou;
        public boolean celebrate;
        public String username = "";
        public int age;
        public String giftId = "";
        public boolean secret;
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(Accounts.scope(c, "talksy_notices"), Context.MODE_PRIVATE);
    }

    private static Item fromJson(JSONObject o, boolean local) {
        Item it = new Item();
        it.id = o.optLong("id");
        it.kind = o.optString("kind", "news");
        it.title = o.optString("title", "");
        it.body = o.optString("body", "");
        it.actionType = o.optString("action_type", "");
        it.actionArg = o.optString("action_arg", "");
        it.actionLabel = o.optString("action_label", "");
        it.timeMs = (long) (o.optDouble("time", 0) * 1000);
        it.forYou = o.optBoolean("for_you");
        JSONObject ex = o.optJSONObject("extra");
        if (ex != null) {
            it.username = ex.optString("username", "");
            it.age = ex.optInt("age", 0);
            it.giftId = ex.optString("gift_id", "");
            it.celebrate = ex.optBoolean("celebrate");
            it.secret = ex.optBoolean("secret");
        }
        if (local) it.timeMs = o.optLong("time_ms", it.timeMs);
        it.local = local;
        return it;
    }

    private static List<Item> readList(String json, boolean local) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) out.add(fromJson(a.getJSONObject(i), local));
        } catch (Exception ignored) {}
        return out;
    }

    /** Всё, что пришло с сервера и сохранено локально, включая скрытые праздничные записи. */
    private static List<Item> cachedRaw(Context c) {
        SharedPreferences p = sp(c);
        List<Item> all = readList(p.getString("server", "[]"), false);
        all.addAll(readList(p.getString("local", "[]"), true));
        Collections.sort(all, (a, b) -> Long.compare(a.timeMs, b.timeMs));
        return all;
    }

    /** Все видимые уведомления от старых к новым. Личные праздничные записи не показываются нигде. */
    public static List<Item> cached(Context c) {
        List<Item> out = new ArrayList<>();
        for (Item it : cachedRaw(c)) if (!(it.forYou && it.celebrate)) out.add(it);
        return out;
    }

    private static final long CARD_TTL_MS = 3L * 24 * 3600 * 1000;

    /** Рассылки, которые показываются плашками над списком чатов: свежие и ещё не закрытые. */
    public static List<Item> cards(Context c) {
        SharedPreferences p = sp(c);
        long now = System.currentTimeMillis();
        List<Item> out = new ArrayList<>();
        List<Item> all = cached(c);
        for (int i = all.size() - 1; i >= 0 && out.size() < 2; i--) {
            Item it = all.get(i);
            if (it.local || it.id <= 0) continue;
            if (now - it.timeMs > CARD_TTL_MS) continue;
            if (p.getBoolean("dismissed_" + it.id, false)) continue;
            out.add(it);
        }
        return out;
    }

    public static void dismissCard(Context c, long id) {
        sp(c).edit().putBoolean("dismissed_" + id, true).apply();
    }

    public static Item last(Context c) {
        List<Item> l = cached(c);
        return l.isEmpty() ? null : l.get(l.size() - 1);
    }

    public static int unread(Context c) {
        SharedPreferences p = sp(c);
        return p.getInt("unread", 0) + p.getInt("local_unread", 0);
    }

    public static boolean isAdmin(Context c) {
        return sp(c).getBoolean("is_admin", false);
    }

    public static void refresh(Context c, ApiClient api, Runnable done) {
        if (api == null || !api.isConfigured()) { if (done != null) done.run(); return; }
        final Context app = c.getApplicationContext();
        api.supportGet("/notices", (ok, json, err) -> {
            if (ok && json != null) {
                JSONArray arr = json.optJSONArray("notices");
                SharedPreferences.Editor e = sp(app).edit();
                e.putString("server", arr == null ? "[]" : arr.toString());
                e.putInt("unread", json.optInt("unread", 0));
                e.putBoolean("is_admin", json.optBoolean("is_admin", false));
                e.apply();
            }
            if (done != null) done.run();
        });
    }

    public static void markRead(Context c, ApiClient api) {
        sp(c).edit().putInt("unread", 0).putInt("local_unread", 0).apply();
        if (api != null && api.isConfigured()) api.supportPost("/notices/read", new JSONObject(), (ok, json, err) -> {});
    }

    public static synchronized void addLocal(Context c, Item it) {
        SharedPreferences p = sp(c);
        try {
            JSONArray a = new JSONArray(p.getString("local", "[]"));
            JSONObject o = new JSONObject();
            o.put("id", -System.currentTimeMillis());
            o.put("kind", it.kind);
            o.put("title", it.title);
            o.put("body", it.body);
            o.put("action_type", it.actionType);
            o.put("action_arg", it.actionArg);
            o.put("action_label", it.actionLabel);
            o.put("time_ms", it.timeMs > 0 ? it.timeMs : System.currentTimeMillis());
            a.put(o);
            // храним последние 50 локальных
            JSONArray trimmed = new JSONArray();
            for (int i = Math.max(0, a.length() - 50); i < a.length(); i++) trimmed.put(a.get(i));
            p.edit().putString("local", trimmed.toString()).putInt("local_unread", p.getInt("local_unread", 0) + 1).apply();
        } catch (Exception ignored) {}
    }

    // ---- праздничный экран ----

    /** Рассылка, для которой надо показать полноэкранное поздравление (один раз на устройство). */
    public static Item pendingCelebration(Context c) {
        SharedPreferences p = sp(c);
        Item best = null;
        for (Item it : cachedRaw(c)) {
            if (it.local || !it.forYou || !it.celebrate) continue;
            if (p.getBoolean("celebrated_" + it.id, false)) continue;
            if (best == null || it.timeMs > best.timeMs) best = it;
        }
        return best;
    }

    public static void markCelebrated(Context c, long id) {
        SharedPreferences.Editor e = sp(c).edit().putBoolean("celebrated_" + id, true);
        long now = System.currentTimeMillis();
        // все личные праздничные записи, уже дошедшие до устройства, считаются показанными вместе с этой
        for (Item it : cachedRaw(c)) if (!it.local && it.forYou && it.celebrate && it.timeMs <= now) e.putBoolean("celebrated_" + it.id, true);
        e.apply();
    }

    public static Item byId(Context c, long id) {
        for (Item it : cachedRaw(c)) if (it.id == id) return it;
        return null;
    }

    // ---- день рождения ----

    public static boolean birthdayPromptNeeded(Context c) {
        SharedPreferences p = sp(c);
        return p.getBoolean("bday_known", false) && !p.getBoolean("bday_set", false) && !p.getBoolean("bday_dismissed", false);
    }

    public static void dismissBirthdayPrompt(Context c) {
        sp(c).edit().putBoolean("bday_dismissed", true).apply();
    }

    public static void refreshBirthday(Context c, ApiClient api, Runnable done) {
        if (api == null || !api.isConfigured()) { if (done != null) done.run(); return; }
        final Context app = c.getApplicationContext();
        api.supportGet("/me/birthday", (ok, json, err) -> {
            if (ok && json != null) {
                sp(app).edit().putBoolean("bday_known", true).putBoolean("bday_set", json.optBoolean("set")).apply();
            }
            if (done != null) done.run();
        });
    }

    public static void saveBirthday(Context c, ApiClient api, int day, int month, Integer year, ApiClient.JsonCallback cb) {
        final Context app = c.getApplicationContext();
        JSONObject b = new JSONObject();
        try {
            b.put("day", day);
            b.put("month", month);
            if (year != null) b.put("year", year);
        } catch (Exception ignored) {}
        api.supportPost("/me/birthday", b, (ok, json, err) -> {
            if (ok) sp(app).edit().putBoolean("bday_set", true).putBoolean("bday_known", true).apply();
            if (cb != null) cb.onResult(ok, json, err);
        });
    }

    // ---- новые входы в аккаунт ----

    private static Set<Long> known(SharedPreferences p) {
        Set<Long> out = new HashSet<>();
        for (String s : p.getString("known_sessions", "").split(",")) {
            try { if (!s.isEmpty()) out.add(Long.parseLong(s)); } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    private static void saveKnown(SharedPreferences p, Set<Long> ids) {
        StringBuilder sb = new StringBuilder();
        for (long id : ids) { if (sb.length() > 0) sb.append(','); sb.append(id); }
        p.edit().putString("known_sessions", sb.toString()).apply();
    }

    public interface LoginCheck { void onResult(List<DeviceSession> unknown); }

    /**
     * Находит сессии, которых пользователь ещё не подтверждал. Первый запуск только запоминает
     * текущие сессии и ничего не показывает.
     */
    public static void checkNewLogins(Context c, ApiClient api, LoginCheck cb) {
        if (api == null || !api.isConfigured()) return;
        final Context app = c.getApplicationContext();
        api.getSessionList((ok, data, err) -> {
            if (!ok || data == null) return;
            SharedPreferences p = sp(app);
            Set<Long> k = known(p);
            if (!p.getBoolean("sessions_seeded", false)) {
                for (DeviceSession s : data.sessions) k.add(s.id);
                saveKnown(p, k);
                p.edit().putBoolean("sessions_seeded", true).apply();
                cb.onResult(new ArrayList<>());
                return;
            }
            List<DeviceSession> unknown = new ArrayList<>();
            for (DeviceSession s : data.sessions) {
                if (!s.isCurrent && !k.contains(s.id)) unknown.add(s);
            }
            for (DeviceSession s : data.sessions) if (s.isCurrent) k.add(s.id);
            saveKnown(p, k);
            if (!unknown.isEmpty()) {
                SharedPreferences.Editor e = p.edit();
                Set<Long> pending = new HashSet<>();
                for (String s : p.getString("pending_sessions", "").split(",")) {
                    try { if (!s.isEmpty()) pending.add(Long.parseLong(s)); } catch (NumberFormatException ignored) {}
                }
                boolean fresh = false;
                for (DeviceSession s : unknown) if (pending.add(s.id)) fresh = true;
                StringBuilder sb = new StringBuilder();
                for (long id : pending) { if (sb.length() > 0) sb.append(','); sb.append(id); }
                e.putString("pending_sessions", sb.toString()).apply();
                if (fresh) {
                    Item it = new Item();
                    it.kind = "security";
                    it.title = app.getString(com.talksy.messenger.R.string.card_login_title);
                    DeviceSession s0 = unknown.get(0);
                    it.body = app.getString(com.talksy.messenger.R.string.card_login_notice, describe(s0));
                    it.timeMs = System.currentTimeMillis();
                    addLocal(app, it);
                }
            }
            // карточка показывается, пока есть неподтверждённые и ещё существующие сессии
            List<DeviceSession> stillPending = new ArrayList<>();
            Set<Long> pend = new HashSet<>();
            for (String s : p.getString("pending_sessions", "").split(",")) {
                try { if (!s.isEmpty()) pend.add(Long.parseLong(s)); } catch (NumberFormatException ignored) {}
            }
            for (DeviceSession s : data.sessions) if (pend.contains(s.id) && !s.isCurrent) stillPending.add(s);
            cb.onResult(stillPending);
        });
    }

    /** Пользователь подтвердил «Да, это я». */
    public static void confirmSessions(Context c, List<DeviceSession> sessions) {
        SharedPreferences p = sp(c);
        Set<Long> k = known(p);
        for (DeviceSession s : sessions) k.add(s.id);
        saveKnown(p, k);
        p.edit().putString("pending_sessions", "").apply();
    }

    public static String describe(DeviceSession s) {
        StringBuilder sb = new StringBuilder();
        if (s.device != null && !s.device.isEmpty()) sb.append(s.device);
        String where = s.whereText();
        if (!where.isEmpty()) { if (sb.length() > 0) sb.append(", "); sb.append(where); }
        if (sb.length() == 0) sb.append(s.appText());
        return sb.toString();
    }
}
