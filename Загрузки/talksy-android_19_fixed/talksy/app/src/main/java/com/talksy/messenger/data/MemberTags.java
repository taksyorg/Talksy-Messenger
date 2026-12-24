package com.talksy.messenger.data;

import com.talksy.messenger.net.ApiClient;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Теги участников групп: короткая подпись рядом с именем (как «Member Tag» в Telegram). */
public final class MemberTags {
    private MemberTags() {}

    private static final class G {
        final Map<Long, String> tags = new HashMap<>();
        final Map<Long, String> roles = new HashMap<>();
        boolean allow = true, canEdit = true, canManage;
        long loadedAt;
    }

    private static final Map<Long, G> CACHE = new HashMap<>();

    public static void reset() { CACHE.clear(); }

    public static String tag(long gid, long uid) {
        G g = CACHE.get(gid);
        String t = g == null ? null : g.tags.get(uid);
        return t == null ? "" : t;
    }

    /** "owner" | "admin" | "" */
    public static String role(long gid, long uid) {
        G g = CACHE.get(gid);
        String r = g == null ? null : g.roles.get(uid);
        return r == null ? "" : r;
    }

    public static boolean canEdit(long gid) { G g = CACHE.get(gid); return g == null || g.canEdit; }
    public static boolean canManage(long gid) { G g = CACHE.get(gid); return g != null && g.canManage; }
    public static boolean allowMembers(long gid) { G g = CACHE.get(gid); return g == null || g.allow; }

    public interface Done { void on(boolean ok); }

    public static void load(ApiClient api, long gid, Done cb) {
        api.supportGet("/groups/" + gid + "/tags", (ok, json, err) -> {
            if (!ok || json == null) { if (cb != null) cb.on(false); return; }
            G g = new G();
            fill(g.tags, json.optJSONObject("tags"));
            fill(g.roles, json.optJSONObject("roles"));
            g.allow = json.optBoolean("allow_members", true);
            g.canEdit = json.optBoolean("can_edit", true);
            g.canManage = json.optBoolean("can_manage");
            g.loadedAt = System.currentTimeMillis();
            CACHE.put(gid, g);
            if (cb != null) cb.on(true);
        });
    }

    private static void fill(Map<Long, String> m, JSONObject o) {
        if (o == null) return;
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            try { m.put(Long.parseLong(k), o.optString(k)); } catch (NumberFormatException ignored) { }
        }
    }

    public static boolean stale(long gid) {
        G g = CACHE.get(gid);
        return g == null || System.currentTimeMillis() - g.loadedAt > 60_000;
    }

    public static void setMine(ApiClient api, long gid, long myId, String tag, Done cb) {
        try {
            api.supportPost("/groups/" + gid + "/tags/me", new JSONObject().put("tag", tag), (ok, json, err) -> {
                if (ok && json != null) {
                    G g = CACHE.get(gid);
                    if (g != null) {
                        String t = json.optString("tag");
                        if (t.isEmpty()) g.tags.remove(myId); else g.tags.put(myId, t);
                    }
                }
                if (cb != null) cb.on(ok && json != null);
            });
        } catch (Exception e) { if (cb != null) cb.on(false); }
    }

    public static void setAllow(ApiClient api, long gid, boolean allow, Done cb) {
        try {
            api.supportPost("/groups/" + gid + "/tags/settings", new JSONObject().put("allow_members", allow), (ok, json, err) -> {
                if (ok && json != null) { G g = CACHE.get(gid); if (g != null) g.allow = json.optBoolean("allow_members"); }
                if (cb != null) cb.on(ok && json != null);
            });
        } catch (Exception e) { if (cb != null) cb.on(false); }
    }
}
