package com.talksy.messenger.data;

import com.talksy.messenger.net.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Запросы к серверу групповых звонков (/gcall). */
public final class GroupCalls {
    private GroupCalls() {}

    public static final class Member {
        public long id, joinedAtMs;
        public String name = "", color = "", avatarUrl = "", publicKey;
        public boolean muted, video, hand, screen;
    }

    public static final class Chat { public long id, userId; public String kind, text; }
    public static final class Signal { public long id, from; public String kind, payload; }

    public static final class Poll {
        public boolean ended, forcedMuted, kicked;
        public int stage = 8;
        public long creatorId;
        public final List<Member> members = new ArrayList<>();
        public final List<Signal> signals = new ArrayList<>();
        public final List<Chat> chat = new ArrayList<>();
    }

    public static final class Info { public long id, creatorId; public int count, max; public boolean video; }

    public interface Cb<T> { void on(T value, String error); }

    public static Member parseMember(JSONObject o) {
        Member m = new Member();
        m.id = o.optLong("id"); m.name = o.optString("name"); m.color = o.optString("color"); m.avatarUrl = o.optString("avatar_url");
        m.publicKey = o.isNull("public_key") ? null : o.optString("public_key", null);
        m.joinedAtMs = (long) (o.optDouble("joined_at") * 1000);
        m.muted = o.optBoolean("muted"); m.video = o.optBoolean("video"); m.hand = o.optBoolean("hand"); m.screen = o.optBoolean("screen");
        return m;
    }

    private static List<Member> members(JSONArray a) {
        List<Member> l = new ArrayList<>();
        for (int i = 0; a != null && i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null) l.add(parseMember(o)); }
        return l;
    }

    private static Info info(JSONObject c) {
        if (c == null) return null;
        Info i = new Info();
        i.id = c.optLong("id"); i.creatorId = c.optLong("creator_id"); i.count = c.optInt("count"); i.max = c.optInt("max", 30); i.video = c.optBoolean("video");
        return i;
    }

    public static void active(ApiClient api, long groupId, Cb<Info> cb) {
        api.supportGet("/gcall/active?group_id=" + groupId, (ok, j, e) -> cb.on(ok && j != null ? info(j.optJSONObject("call")) : null, ok ? null : e));
    }

    public static void start(ApiClient api, long groupId, boolean video, Cb<Info> cb) {
        try {
            api.supportPost("/gcall/start", new JSONObject().put("group_id", groupId).put("video", video),
                    (ok, j, e) -> cb.on(ok && j != null ? info(j.optJSONObject("call")) : null, ok ? null : e));
        } catch (Exception ex) { cb.on(null, ex.getMessage()); }
    }

    public interface JoinCb { void on(List<Member> members, long myId, String error); }

    public static void join(ApiClient api, long callId, JoinCb cb) {
        api.supportPost("/gcall/" + callId + "/join", null, (ok, j, e) -> {
            if (!ok || j == null) { cb.on(null, 0, e); return; }
            cb.on(members(j.optJSONArray("members")), j.optLong("me"), null);
        });
    }

    public static void leave(ApiClient api, long callId) { api.supportPost("/gcall/" + callId + "/leave", null, (ok, j, e) -> { }); }
    public static void end(ApiClient api, long callId, Cb<Boolean> cb) { api.supportPost("/gcall/" + callId + "/end", null, (ok, j, e) -> cb.on(ok, e)); }

    public static void state(ApiClient api, long callId, String key, boolean value) {
        try { api.supportPost("/gcall/" + callId + "/state", new JSONObject().put(key, value), (ok, j, e) -> { }); } catch (Exception ignored) { }
    }

    public static void stateCb(ApiClient api, long callId, String key, boolean value, Cb<Boolean> cb) {
        try { api.supportPost("/gcall/" + callId + "/state", new JSONObject().put(key, value), (ok, j, e) -> cb.on(ok, e)); }
        catch (Exception ex) { cb.on(false, ex.getMessage()); }
    }

    public static void poll(ApiClient api, long callId, long sig, long chat, String have, Cb<Poll> cb) {
        api.supportGet("/gcall/" + callId + "/poll?sig=" + sig + "&chat=" + chat + (have == null || have.isEmpty() ? "" : "&have=" + have), (ok, j, e) -> {
            if (!ok || j == null) { cb.on(null, e); return; }
            Poll p = new Poll();
            p.stage = j.optInt("stage", 8); p.ended = j.optBoolean("ended"); p.creatorId = j.optLong("creator_id");
            JSONObject f = j.optJSONObject("forced");
            if (f != null) { p.forcedMuted = f.optBoolean("muted"); p.kicked = f.optBoolean("kicked"); }
            p.members.addAll(members(j.optJSONArray("members")));
            JSONArray s = j.optJSONArray("signals");
            for (int i = 0; s != null && i < s.length(); i++) {
                JSONObject o = s.optJSONObject(i); if (o == null) continue;
                Signal sg = new Signal(); sg.id = o.optLong("id"); sg.from = o.optLong("from"); sg.kind = o.optString("kind"); sg.payload = o.optString("payload");
                p.signals.add(sg);
            }
            JSONArray c = j.optJSONArray("chat");
            for (int i = 0; c != null && i < c.length(); i++) {
                JSONObject o = c.optJSONObject(i); if (o == null) continue;
                Chat ch = new Chat(); ch.id = o.optLong("id"); ch.userId = o.optLong("user_id"); ch.kind = o.optString("kind"); ch.text = o.optString("text");
                p.chat.add(ch);
            }
            cb.on(p, null);
        });
    }

    public static void signal(ApiClient api, long callId, long to, String kind, String payload) {
        try { api.supportPost("/gcall/" + callId + "/signal", new JSONObject().put("to", to).put("kind", kind).put("payload", payload), (ok, j, e) -> { }); }
        catch (Exception ignored) { }
    }

    public static void chat(ApiClient api, long callId, String text, boolean reaction) {
        try { api.supportPost("/gcall/" + callId + "/chat", new JSONObject().put("text", text).put("kind", reaction ? "reaction" : "text"), (ok, j, e) -> { }); }
        catch (Exception ignored) { }
    }

    public static void mod(ApiClient api, long callId, long userId, String action, boolean off, Cb<Boolean> cb) {
        try { api.supportPost("/gcall/" + callId + "/mod", new JSONObject().put("user_id", userId).put("action", action).put("off", off), (ok, j, e) -> cb.on(ok, e)); }
        catch (Exception ex) { cb.on(false, ex.getMessage()); }
    }
}
