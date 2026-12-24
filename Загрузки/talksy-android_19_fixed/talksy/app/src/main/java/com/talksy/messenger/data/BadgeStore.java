package com.talksy.messenger.data;

import android.content.Context;
import android.text.SpannableStringBuilder;
import android.widget.TextView;

import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.TDialog;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BadgeStore {
    private BadgeStore() {}

    private static final Map<Long, List<String>> cache = new HashMap<>();
    private static final Set<Long> pending = new HashSet<>();
    private static final Map<Long, List<Runnable>> waiters = new HashMap<>();
    private static final List<Long> queue = new ArrayList<>();
    private static boolean scheduled;
    private static final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private static ApiClient api;

    public static List<String> cached(long uid) {
        List<String> l = cache.get(uid);
        return l == null ? Collections.<String>emptyList() : l;
    }

    public static boolean has(long uid) { return cache.containsKey(uid); }

    public static void put(long uid, List<String> badges) {
        cache.put(uid, new ArrayList<>(badges));
    }

    public static void clear() {
        cache.clear();
    }

    public static void load(Context ctx, long uid, Runnable done) {
        if (uid <= 0) return;
        if (cache.containsKey(uid)) return;
        if (api == null) api = new ApiClient(ctx.getApplicationContext());
        if (done != null) {
            List<Runnable> w = waiters.get(uid);
            if (w == null) { w = new ArrayList<>(); waiters.put(uid, w); }
            w.add(done);
        }
        if (pending.contains(uid)) return;
        pending.add(uid);
        queue.add(uid);
        if (!scheduled) {
            scheduled = true;
            main.postDelayed(BadgeStore::flush, 60);
        }
    }

    private static void flush() {
        scheduled = false;
        if (queue.isEmpty()) return;
        final List<Long> batch = new ArrayList<>(queue.subList(0, Math.min(queue.size(), 100)));
        queue.removeAll(batch);
        if (!queue.isEmpty()) { scheduled = true; main.postDelayed(BadgeStore::flush, 60); }
        StringBuilder sb = new StringBuilder();
        for (long id : batch) { if (sb.length() > 0) sb.append(','); sb.append(id); }
        api.supportGet("/badges/of?ids=" + sb, (ok, json, err) -> {
            for (long id : batch) pending.remove(id);
            if (ok && json != null) {
                JSONObject map = json.optJSONObject("badges");
                for (long id : batch) {
                    List<String> l = new ArrayList<>();
                    JSONArray a = map == null ? null : map.optJSONArray(String.valueOf(id));
                    if (a != null) for (int i = 0; i < a.length(); i++) l.add(a.optString(i));
                    cache.put(id, l);
                }
            }
            for (long id : batch) {
                List<Runnable> w = waiters.remove(id);
                if (w != null && cache.containsKey(id)) for (Runnable r : w) r.run();
            }
        });
    }

    public static CharSequence decorate(Context ctx, CharSequence name, List<String> badges, int max, int sizeDp) {
        if (badges == null || badges.isEmpty()) return name;
        SpannableStringBuilder sb = new SpannableStringBuilder(name == null ? "" : name);
        int color = IconManager.tint(ctx);
        int n = 0;
        for (String b : badges) {
            if (max > 0 && n >= max) break;
            sb.append(' ').append(IconManager.inline(ctx, Badges.icon(b), sizeDp, color));
            n++;
        }
        return sb;
    }

    public static void bind(TextView tv, long uid, CharSequence name, int max) { bind(tv, uid, name, max, null); }

    /** suffix — необязательный хвост после имени и значков (тег участника группы). */
    public static void bind(TextView tv, long uid, CharSequence name, int max, CharSequence suffix) {
        final Context ctx = tv.getContext();
        final CharSequence base = name == null ? "" : name;
        tv.setTag(uid);
        tv.setText(withSuffix(decorate(ctx, base, cached(uid), max, 15), suffix));
        if (uid > 0 && !cache.containsKey(uid)) {
            load(ctx, uid, () -> {
                Object t = tv.getTag();
                if (t instanceof Long && (Long) t == uid) tv.setText(withSuffix(decorate(ctx, base, cached(uid), max, 15), suffix));
            });
        }
    }

    private static CharSequence withSuffix(CharSequence head, CharSequence suffix) {
        if (suffix == null || suffix.length() == 0) return head;
        SpannableStringBuilder sb = new SpannableStringBuilder(head);
        sb.append("  ").append(suffix);
        return sb;
    }

    public static void showList(Context ctx, CharSequence title, List<String> badges) {
        if (badges == null || badges.isEmpty()) return;
        CharSequence[] items = new CharSequence[badges.size()];
        int color = IconManager.tint(ctx);
        for (int i = 0; i < items.length; i++) {
            SpannableStringBuilder sb = new SpannableStringBuilder();
            sb.append(IconManager.inline(ctx, Badges.icon(badges.get(i)), 20, color)).append("  ").append(Badges.name(badges.get(i)));
            items[i] = sb;
        }
        new TDialog.Builder(ctx).setTitle(title).setItems(items, null).show();
    }
}
