package com.talksy.messenger.data;

import com.talksy.messenger.net.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Кто видит историю: contacts (как раньше), close (близкие друзья), selected (выбранные контакты). */
public final class StoryPrivacy {
    private StoryPrivacy() {}

    public static final String CONTACTS = "contacts", CLOSE = "close", SELECTED = "selected";

    public static final class Person { public long id; public String name = "", color = "#6366F1"; }

    public interface PeopleCb { void on(boolean ok, List<Person> people, String error); }

    public static void closeFriends(ApiClient api, PeopleCb cb) {
        api.supportGet("/stories/close-friends", (ok, j, e) -> {
            List<Person> out = new ArrayList<>();
            JSONArray a = ok && j != null ? j.optJSONArray("friends") : null;
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                Person p = new Person();
                p.id = o.optLong("id"); p.name = o.optString("name"); p.color = o.optString("color", "#6366F1");
                out.add(p);
            }
            cb.on(ok, out, e);
        });
    }

    public static void setCloseFriends(ApiClient api, List<Long> add, List<Long> remove, ApiClient.JsonCallback cb) {
        JSONObject b = new JSONObject();
        try { b.put("add", new JSONArray(add)); b.put("remove", new JSONArray(remove)); } catch (Exception ignored) { }
        api.supportPost("/stories/close-friends", b, cb);
    }

    public static void setStoryPrivacy(ApiClient api, long storyId, String mode, List<Long> allowed, ApiClient.JsonCallback cb) {
        JSONObject b = new JSONObject();
        try { b.put("visibility", mode); b.put("allowed", new JSONArray(allowed == null ? new ArrayList<Long>() : allowed)); } catch (Exception ignored) { }
        api.supportPost("/stories/" + storyId + "/privacy", b, cb);
    }

    public static void storyPrivacy(ApiClient api, long storyId, ApiClient.JsonCallback cb) {
        api.supportGet("/stories/" + storyId + "/privacy", cb);
    }
}
