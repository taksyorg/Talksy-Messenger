package com.talksy.messenger.data;

import android.content.Context;

import com.talksy.messenger.net.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/** Дни рождения: свой (дата и приватность) и «сегодня у контактов». */
public final class Birthdays {
    private Birthdays() {}

    public static final class Mine {
        public boolean set;
        public int day, month;
        public Integer year;
        public String privacy = "contacts";
    }

    public static final class Person {
        public long userId;
        public String name = "", handle = "", avatarUrl = "";
        public int inDays;
        public Integer age;
    }

    public interface MineCb { void on(boolean ok, Mine m); }
    public interface ListCb { void on(List<Person> list); }
    public interface UserCb { void on(boolean visible, boolean today, Integer age, int day, int month, Integer year); }

    private static int tzMin() {
        return TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000;
    }

    private static List<Person> parse(JSONObject json) {
        List<Person> out = new ArrayList<>();
        JSONArray a = json == null ? null : json.optJSONArray("users");
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            Person p = new Person();
            p.userId = o.optLong("user_id");
            p.name = o.optString("name");
            p.handle = o.optString("handle");
            p.avatarUrl = o.optString("avatar_url");
            p.inDays = o.optInt("in_days");
            p.age = o.isNull("age") ? null : o.optInt("age");
            out.add(p);
        }
        return out;
    }

    public static void loadMine(ApiClient api, MineCb cb) {
        api.supportGet("/me/birthday", (ok, json, err) -> {
            Mine m = new Mine();
            if (ok && json != null) {
                m.set = json.optBoolean("set");
                m.day = json.optInt("day");
                m.month = json.optInt("month");
                m.year = json.isNull("year") || !json.has("year") ? null : json.optInt("year");
                m.privacy = json.optString("privacy", "contacts");
            }
            cb.on(ok, m);
        });
    }

    public static void save(Context c, ApiClient api, int day, int month, Integer year, String privacy, ApiClient.JsonCallback cb) {
        Notices.saveBirthday(c, api, day, month, year, (ok, json, err) -> {
            if (!ok) { cb.onResult(false, json, err); return; }
            setPrivacy(api, privacy, cb);
        });
    }

    public static void setPrivacy(ApiClient api, String mode, ApiClient.JsonCallback cb) {
        JSONObject b = new JSONObject();
        try { b.put("mode", mode); } catch (Exception ignored) {}
        api.supportPost("/me/birthday/privacy", b, cb);
    }

    public static void clear(ApiClient api, ApiClient.JsonCallback cb) {
        api.supportPost("/me/birthday/clear", new JSONObject(), cb);
    }

    private static long lastToday;
    private static List<Person> todayCache = new ArrayList<>();

    public static void reset() { lastToday = 0; todayCache = new ArrayList<>(); }

    public static List<Person> todayCached() { return todayCache; }

    public static void loadToday(ApiClient api, boolean force, ListCb cb) {
        long now = System.currentTimeMillis();
        if (!force && now - lastToday < 5 * 60_000) { cb.on(todayCache); return; }
        api.supportGet("/birthdays/today?tz_offset_min=" + tzMin(), (ok, json, err) -> {
            if (ok) { lastToday = System.currentTimeMillis(); todayCache = parse(json); }
            cb.on(todayCache);
        });
    }

    public static void loadUser(ApiClient api, long userId, UserCb cb) {
        api.supportGet("/users/" + userId + "/birthday?tz_offset_min=" + tzMin(), (ok, json, err) -> {
            if (!ok || json == null || !json.optBoolean("visible")) { cb.on(false, false, null, 0, 0, null); return; }
            Integer age = json.isNull("age") || !json.has("age") ? null : json.optInt("age");
            Integer year = json.isNull("year") || !json.has("year") ? null : json.optInt("year");
            cb.on(true, json.optBoolean("today"), age, json.optInt("day"), json.optInt("month"), year);
        });
    }

    public static int maxDay(int month, Integer year) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year != null ? year : 2000, month - 1, 1);
        return c.getActualMaximum(Calendar.DAY_OF_MONTH);
    }

    public static String format(Context cx, int day, int month, Integer year) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year != null ? year : 2000, month - 1, day);
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(year != null ? "d MMMM yyyy" : "d MMMM", java.util.Locale.getDefault());
        return f.format(c.getTime());
    }
}
