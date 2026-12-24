package com.talksy.messenger.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class Favorites {
    private Favorites() {}

    public static class Item {
        public String id;
        public String from;
        public String text;
        public String mediaUrl;
        public String mediaName;
        public String mediaType;
        public long time;
        public long savedAt;
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(Accounts.scope(c, "talksy_favorites"), Context.MODE_PRIVATE);
    }

    public static List<Item> list(Context c) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp(c).getString("items", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Item it = new Item();
                it.id = o.optString("id");
                it.from = o.optString("from");
                it.text = o.optString("text");
                it.mediaUrl = o.isNull("media_url") ? null : o.optString("media_url", null);
                it.mediaName = o.optString("media_name", "");
                it.mediaType = o.optString("media_type", "");
                it.time = o.optLong("time");
                it.savedAt = o.optLong("saved_at");
                out.add(it);
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static void save(Context c, List<Item> items) {
        JSONArray a = new JSONArray();
        try {
            for (Item it : items) {
                JSONObject o = new JSONObject();
                o.put("id", it.id);
                o.put("from", it.from);
                o.put("text", it.text);
                o.put("media_url", it.mediaUrl);
                o.put("media_name", it.mediaName);
                o.put("media_type", it.mediaType == null ? "" : it.mediaType);
                o.put("time", it.time);
                o.put("saved_at", it.savedAt);
                a.put(o);
            }
        } catch (Exception ignored) {}
        sp(c).edit().putString("items", a.toString()).apply();
    }

    public static boolean toggle(Context c, Item item) {
        List<Item> items = list(c);
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id.equals(item.id)) {
                items.remove(i);
                save(c, items);
                return false;
            }
        }
        item.savedAt = System.currentTimeMillis();
        items.add(0, item);
        save(c, items);
        return true;
    }

    /** Собственная заметка в чате «Избранное». */
    public static Item addNote(Context c, String text, String mediaUrl, String mediaName) {
        return addNote(c, text, mediaUrl, mediaName, null);
    }

    public static Item addNote(Context c, String text, String mediaUrl, String mediaName, String mediaType) {
        Item it = new Item();
        it.mediaType = mediaType == null ? "" : mediaType;
        long now = System.currentTimeMillis();
        it.id = "note_" + now + "_" + (int) (Math.random() * 1000);
        it.from = "";
        it.text = text == null ? "" : text;
        it.mediaUrl = mediaUrl;
        it.mediaName = mediaName == null ? "" : mediaName;
        it.time = now;
        it.savedAt = now;
        List<Item> items = list(c);
        items.add(0, it);
        save(c, items);
        return it;
    }

    public static void remove(Context c, String id) {
        List<Item> items = list(c);
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id.equals(id)) { items.remove(i); break; }
        }
        save(c, items);
    }

    public static boolean has(Context c, String id) {
        for (Item it : list(c)) if (it.id.equals(id)) return true;
        return false;
    }

    // ---- «Избранное» как обычный чат ----

    public static long lastTime(Context c) {
        long t = 0;
        for (Item it : list(c)) t = Math.max(t, Math.max(it.savedAt, it.time));
        return t;
    }

    public static boolean isPinned(Context c) {
        return sp(c).getBoolean("chat_pinned", false);
    }

    public static void setPinned(Context c, boolean v) {
        sp(c).edit().putBoolean("chat_pinned", v).apply();
    }
}
