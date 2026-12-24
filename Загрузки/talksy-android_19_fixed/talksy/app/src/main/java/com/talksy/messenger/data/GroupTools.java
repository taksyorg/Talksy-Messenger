package com.talksy.messenger.data;

import com.talksy.messenger.net.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Инструменты групп и каналов: настройки, закрепы, ограничения, отложенные публикации (сервер group_tools_api). */
public final class GroupTools {
    private GroupTools() {}

    public static final class Pin { public long messageId; public String text = "", mediaType = ""; public boolean encrypted; }

    public static final class State {
        public int slowMode, autoDelete;
        public boolean blockLinks, signatures = true, protectContent, restricted;
        public String bannedWords = "", welcome = "", rules = "";
        public long restrictedUntil;
        public int slowWait;
        public String role = "";
        public final List<Pin> pins = new ArrayList<>();
        public long loadedAtMs;
    }

    public interface StateCb { void on(boolean ok, State s); }

    public static State parse(JSONObject j) {
        State s = new State();
        JSONObject o = j.optJSONObject("settings");
        if (o != null) {
            s.slowMode = o.optInt("slow_mode");
            s.autoDelete = o.optInt("auto_delete");
            s.blockLinks = o.optBoolean("block_links");
            s.signatures = o.optBoolean("signatures", true);
            s.protectContent = o.optBoolean("protect_content");
            s.bannedWords = o.optString("banned_words");
            s.welcome = o.optString("welcome");
            s.rules = o.optString("rules");
        }
        s.role = j.isNull("role") ? "" : j.optString("role");
        s.restricted = j.optBoolean("restricted");
        s.restrictedUntil = (long) j.optDouble("restricted_until", 0);
        s.slowWait = j.optInt("slow_wait");
        JSONArray pins = j.optJSONArray("pins");
        if (pins != null) for (int i = 0; i < pins.length(); i++) {
            JSONObject p = pins.optJSONObject(i);
            if (p == null) continue;
            Pin pin = new Pin();
            pin.messageId = p.optLong("message_id");
            pin.text = p.optString("text");
            pin.mediaType = p.optString("media_type");
            pin.encrypted = p.optBoolean("encrypted");
            s.pins.add(pin);
        }
        s.loadedAtMs = System.currentTimeMillis();
        return s;
    }

    public static void load(ApiClient api, long gid, StateCb cb) {
        api.supportGet("/gtools/" + gid, (ok, json, err) -> cb.on(ok && json != null, ok && json != null ? parse(json) : null));
    }

    public static void saveSettings(ApiClient api, long gid, JSONObject changes, ApiClient.JsonCallback cb) {
        api.supportPost("/gtools/" + gid + "/settings", changes, cb);
    }

    public static void pin(ApiClient api, long gid, long messageId, boolean pin, ApiClient.JsonCallback cb) {
        JSONObject b = new JSONObject();
        try { b.put("message_id", messageId); b.put("pin", pin); } catch (Exception ignored) {}
        api.supportPost("/gtools/" + gid + "/pin", b, cb);
    }

    public static void restrict(ApiClient api, long gid, long userId, int minutes, boolean clear, ApiClient.JsonCallback cb) {
        JSONObject b = new JSONObject();
        try { b.put("user_id", userId); b.put("minutes", minutes); b.put("clear", clear); } catch (Exception ignored) {}
        api.supportPost("/gtools/" + gid + "/restrict", b, cb);
    }

    public static void schedule(ApiClient api, long gid, String text, long sendAtSec, ApiClient.JsonCallback cb) {
        JSONObject b = new JSONObject();
        try { b.put("text", text); b.put("send_at", sendAtSec); } catch (Exception ignored) {}
        api.supportPost("/gtools/" + gid + "/schedule", b, cb);
    }
}
