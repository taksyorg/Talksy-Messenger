package com.talksy.messenger.data;

import com.talksy.messenger.net.ApiClient;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Чаевые валютой Talksy под постами каналов: кэш итогов и запросы. */
public final class ChannelTips {
    private ChannelTips() {}

    public static final class Stats {
        public long total, mine;
        public int count;
    }

    private static final Map<String, Stats> CACHE = new HashMap<>();

    private static String key(long gid, long pid) { return gid + ":" + pid; }

    /** При смене аккаунта: чужие суммы «моих» донатов и флаги не должны просачиваться. */
    public static void reset() { CACHE.clear(); ENABLED.clear(); }

    public static Stats get(long gid, long pid) {
        Stats s = CACHE.get(key(gid, pid));
        return s == null ? new Stats() : s;
    }

    /** Меняет кэш локально (оптимистично при старте отмены и откат при отмене). */
    public static void bump(long gid, long pid, long delta, boolean mineToo) {
        Stats s = CACHE.get(key(gid, pid));
        if (s == null) { s = new Stats(); CACHE.put(key(gid, pid), s); }
        s.total = Math.max(0, s.total + delta);
        if (mineToo) s.mine = Math.max(0, s.mine + delta);
        s.count = Math.max(0, s.count + (delta > 0 ? 1 : -1));
    }

    private static void put(long gid, long pid, JSONObject o) {
        Stats s = new Stats();
        s.total = o.optLong("total");
        s.count = o.optInt("count");
        s.mine = o.optLong("mine");
        CACHE.put(key(gid, pid), s);
    }

    private static final Map<Long, Boolean> ENABLED = new HashMap<>();

    public static boolean cachedEnabled(long gid, boolean def) {
        Boolean b = ENABLED.get(gid);
        return b == null ? def : b;
    }

    public interface Flag { void on(boolean enabled, boolean canEdit); }

    public static void loadSettings(ApiClient api, long gid, Flag cb) {
        api.supportGet("/tips/settings?group_id=" + gid, (ok, json, err) -> {
            if (!ok || json == null) return;
            boolean en = json.optBoolean("enabled");
            ENABLED.put(gid, en);
            if (cb != null) cb.on(en, json.optBoolean("can_edit"));
        });
    }

    public static void saveSettings(ApiClient api, long gid, boolean enabled, Flag cb) {
        try {
            JSONObject b = new JSONObject();
            b.put("group_id", gid);
            b.put("enabled", enabled);
            api.supportPost("/tips/settings", b, (ok, json, err) -> {
                if (ok && json != null) ENABLED.put(gid, json.optBoolean("enabled"));
                if (cb != null) cb.on(ok && json != null && json.optBoolean("enabled") == enabled, true);
            });
        } catch (Exception e) { if (cb != null) cb.on(false, true); }
    }

    public interface Changed { void on(boolean changed); }

    public static void loadPosts(ApiClient api, long gid, List<Long> ids, Changed cb) {
        if (ids.isEmpty()) { if (cb != null) cb.on(false); return; }
        StringBuilder sb = new StringBuilder();
        for (long id : ids) { if (sb.length() > 0) sb.append(','); sb.append(id); }
        api.supportGet("/tips/posts?group_id=" + gid + "&ids=" + sb, (ok, json, err) -> {
            boolean changed = false;
            JSONObject posts = ok && json != null ? json.optJSONObject("posts") : null;
            if (posts != null) {
                for (long id : ids) {
                    JSONObject o = posts.optJSONObject(String.valueOf(id));
                    if (o == null) continue;
                    Stats old = CACHE.get(key(gid, id));
                    long t = o.optLong("total"), m = o.optLong("mine");
                    if (old == null || old.total != t || old.mine != m) changed = true;
                    put(gid, id, o);
                }
            }
            if (cb != null) cb.on(changed);
        });
    }

    public static void send(ApiClient api, long gid, long pid, long amount, boolean anon, boolean showLeader, String idemKey,
                            ApiClient.JsonCallback cb) {
        JSONObject b = new JSONObject();
        try {
            b.put("group_id", gid); b.put("post_id", pid); b.put("amount", amount);
            b.put("anonymous", anon); b.put("show_leader", showLeader); b.put("idempotency_key", idemKey);
        } catch (Exception ignored) {}
        api.supportPost("/tips/send", b, (ok, json, err) -> {
            if (ok && json != null) put(gid, pid, json);
            cb.onResult(ok, json, err);
        });
    }
}
