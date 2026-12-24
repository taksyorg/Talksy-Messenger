package com.talksy.messenger.data;

import com.talksy.messenger.net.ApiClient;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Опросы 2.0: кэш состояния и запросы к /polls. */
public final class Polls {
    private Polls() {}

    public static final class Option {
        public long id;
        public String text;
        public int votes;
        /** null — неизвестно (викторина, ещё не голосовал), иначе правильный ли вариант. */
        public Boolean correct;
    }

    public static final class Poll {
        public long id, groupId, creatorId;
        public String question, description, explanation;
        public boolean multiple, showVoters, allowAdd, allowRevote, shuffle, quiz, closed;
        public double closesAt;
        public int totalVoters;
        public final List<Option> options = new ArrayList<>();
        public final List<Long> myVotes = new ArrayList<>();
        public long fetchedAt;

        public boolean voted() { return !myVotes.isEmpty(); }
        /** Показывать ли проценты: голос отдан, опрос закрыт или это не викторина — как в Telegram, после голосования. */
        public boolean showResults() { return voted() || closed; }
    }

    public interface Result { void on(Poll p, String error); }

    private static final Map<Long, Poll> CACHE = new HashMap<>();

    public static void reset() { CACHE.clear(); }
    public static Poll cached(long id) { return CACHE.get(id); }

    public static Poll parse(JSONObject o) {
        Poll p = new Poll();
        p.id = o.optLong("id"); p.groupId = o.optLong("group_id"); p.creatorId = o.optLong("creator_id");
        p.question = o.optString("question"); p.description = o.optString("description");
        p.explanation = o.optString("explanation");
        p.multiple = o.optBoolean("multiple"); p.showVoters = o.optBoolean("show_voters");
        p.allowAdd = o.optBoolean("allow_add"); p.allowRevote = o.optBoolean("allow_revote", true);
        p.shuffle = o.optBoolean("shuffle"); p.quiz = o.optBoolean("quiz"); p.closed = o.optBoolean("closed");
        p.closesAt = o.isNull("closes_at") ? 0 : o.optDouble("closes_at", 0);
        p.totalVoters = o.optInt("total_voters");
        JSONArray a = o.optJSONArray("options");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject jo = a.optJSONObject(i);
            if (jo == null) continue;
            Option op = new Option();
            op.id = jo.optLong("id"); op.text = jo.optString("text"); op.votes = jo.optInt("votes");
            if (jo.has("correct")) op.correct = jo.optBoolean("correct");
            p.options.add(op);
        }
        JSONArray m = o.optJSONArray("my_votes");
        for (int i = 0; m != null && i < m.length(); i++) p.myVotes.add(m.optLong(i));
        p.fetchedAt = System.currentTimeMillis();
        return p;
    }

    /** Порядок показа: при «перемешать» — стабильно для пары (опрос, пользователь), чтобы список не прыгал. */
    public static List<Option> ordered(Poll p, long myId) {
        List<Option> l = new ArrayList<>(p.options);
        if (p.shuffle && !p.showResults()) Collections.shuffle(l, new Random(p.id * 31 + myId));
        return l;
    }

    private static void deliver(boolean ok, JSONObject json, String err, Result cb) {
        if (ok && json != null && json.optJSONObject("poll") != null) {
            Poll p = parse(json.optJSONObject("poll"));
            CACHE.put(p.id, p);
            if (cb != null) cb.on(p, null);
        } else if (cb != null) cb.on(null, err != null ? err : (json != null ? json.optString("error", null) : null));
    }

    public static void load(ApiClient api, long id, Result cb) {
        api.supportGet("/polls/" + id, (ok, json, err) -> deliver(ok, json, err, cb));
    }

    public static void vote(ApiClient api, long id, List<Long> options, Result cb) {
        try {
            JSONArray a = new JSONArray();
            for (long o : options) a.put(o);
            api.supportPost("/polls/" + id + "/vote", new JSONObject().put("options", a), (ok, json, err) -> deliver(ok, json, err, cb));
        } catch (JSONException e) { if (cb != null) cb.on(null, null); }
    }

    public static void addOption(ApiClient api, long id, String text, Result cb) {
        try {
            api.supportPost("/polls/" + id + "/add_option", new JSONObject().put("text", text), (ok, json, err) -> deliver(ok, json, err, cb));
        } catch (JSONException e) { if (cb != null) cb.on(null, null); }
    }

    public static void close(ApiClient api, long id, Result cb) {
        api.supportPost("/polls/" + id + "/close", null, (ok, json, err) -> deliver(ok, json, err, cb));
    }

    public interface Voters { void on(List<String> names, String error); }

    public static void voters(ApiClient api, long id, long optionId, Voters cb) {
        api.supportGet("/polls/" + id + "/voters?option_id=" + optionId, (ok, json, err) -> {
            if (!ok || json == null) { cb.on(null, err); return; }
            List<String> l = new ArrayList<>();
            JSONArray a = json.optJSONArray("voters");
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject v = a.optJSONObject(i);
                if (v == null) continue;
                String n = v.optString("name");
                String u = v.optString("username", "");
                l.add(n + (u.isEmpty() || "null".equals(u) ? "" : "  @" + u));
            }
            cb.on(l, null);
        });
    }

    public static void create(ApiClient api, JSONObject body, Result cb) {
        api.supportPost("/polls/create", body, (ok, json, err) -> deliver(ok, json, err, cb));
    }
}
