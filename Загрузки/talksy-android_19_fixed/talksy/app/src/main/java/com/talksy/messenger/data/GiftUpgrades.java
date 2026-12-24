package com.talksy.messenger.data;

import com.talksy.messenger.net.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Коллекционные подарки: модель, фон, символ, номер. Всё решает сервер, клиент только показывает. */
public final class GiftUpgrades {
    private GiftUpgrades() {}

    private static final Map<Long, JSONObject> CACHE = new HashMap<>();
    private static final Map<Long, Boolean> NONE = new HashMap<>();

    public static synchronized JSONObject cached(long itemId) { return CACHE.get(itemId); }

    public static synchronized void reset() { CACHE.clear(); NONE.clear(); }

    /** {ok, upgraded, price, can_upgrade, upgrade?, options} */
    public static void info(ApiClient api, long itemId, ApiClient.JsonCallback cb) {
        api.economyGet("/gifts/upgrade/info?item_id=" + itemId, (ok, json, err) -> {
            if (ok && json != null) {
                JSONObject up = json.optJSONObject("upgrade");
                synchronized (GiftUpgrades.class) { if (up != null) CACHE.put(itemId, up); else NONE.put(itemId, true); }
            }
            cb.onResult(ok, json, err);
        });
    }

    public static void upgrade(ApiClient api, long itemId, String key, ApiClient.JsonCallback cb) {
        JSONObject b = new JSONObject();
        try { b.put("item_id", itemId); b.put("idempotency_key", key); } catch (Exception ignored) { }
        api.economyPost("/gifts/upgrade", b, (ok, json, err) -> {
            if (ok && json != null && json.optJSONObject("upgrade") != null) {
                synchronized (GiftUpgrades.class) { CACHE.put(itemId, json.optJSONObject("upgrade")); NONE.remove(itemId); }
            }
            cb.onResult(ok, json, err);
        });
    }

    /** Пакетная подгрузка для списков (профиль): после ответа вызывается done. */
    public static void batch(ApiClient api, List<Long> ids, Runnable done) {
        StringBuilder sb = new StringBuilder();
        synchronized (GiftUpgrades.class) {
            for (long id : ids) {
                if (CACHE.containsKey(id) || NONE.containsKey(id)) continue;
                if (sb.length() > 0) sb.append(',');
                sb.append(id);
            }
        }
        if (sb.length() == 0) { if (done != null) done.run(); return; }
        final String asked = sb.toString();
        api.economyGet("/gifts/upgrades?ids=" + asked, (ok, json, err) -> {
            if (ok && json != null) {
                JSONObject m = json.optJSONObject("upgrades");
                synchronized (GiftUpgrades.class) {
                    for (String s : asked.split(",")) {
                        long id = Long.parseLong(s);
                        JSONObject u = m == null ? null : m.optJSONObject(s);
                        if (u != null) CACHE.put(id, u); else NONE.put(id, true);
                    }
                }
            }
            if (done != null) done.run();
        });
    }

    public static String pct(double p) {
        return (p == Math.rint(p) ? String.valueOf((long) p) : String.valueOf(p)) + "%";
    }

    public static int parse(String hex, int def) {
        try { return android.graphics.Color.parseColor(hex); } catch (Exception e) { return def; }
    }

    /** Случайный «кадр» для анимации рулетки из списков вариантов сервера. */
    public static JSONObject randomPreview(JSONObject options, java.util.Random r) {
        JSONObject o = new JSONObject();
        try {
            JSONArray m = options.optJSONArray("models"), b = options.optJSONArray("backdrops"), s = options.optJSONArray("symbols");
            if (m != null && m.length() > 0) o.put("model", m.getJSONObject(r.nextInt(m.length())));
            if (b != null && b.length() > 0) o.put("backdrop", b.getJSONObject(r.nextInt(b.length())));
            if (s != null && s.length() > 0) o.put("symbol", s.getJSONObject(r.nextInt(s.length())));
        } catch (Exception ignored) { }
        return o;
    }
}
