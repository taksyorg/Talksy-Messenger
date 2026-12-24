package com.talksy.messenger.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.DynamicDrawableSpan;
import android.util.LruCache;
import android.widget.TextView;

import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.AvatarLoader;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Кастомные эмодзи. В тексте сообщения это токен «ce:ID», в реакции — строка «ce:ID».
 * Токен рисуется картинкой; сами картинки берутся с сервера и кэшируются.
 */
public final class CustomEmoji {
    private CustomEmoji() {}

    public static final Pattern TOKEN = Pattern.compile("ce:(\\d+)");
    public static final Pattern BARE = Pattern.compile("ce:(\\d+)");

    public static final class Item { public long id; public String url = ""; }
    public static final class Pack {
        public long id, ownerId;
        public String title = "";
        public String previewUrl = "";          // ПЕРВАЯ эмодзи пака
        public final List<Item> items = new ArrayList<>();
    }

    private static final Map<Long, String> URLS = new HashMap<>();
    private static final LruCache<Long, Bitmap> BMPS = new LruCache<>(80);
    private static final Set<Long> LOADING = new HashSet<>();

    /** Адреса картинок хранятся и на диске: после выхода из чата/перезапуска эмодзи рисуются сразу, без запроса к серверу. */
    private static android.content.SharedPreferences store() {
        android.content.Context c = com.talksy.messenger.TalksyApp.appContext();
        return c == null ? null : c.getSharedPreferences("custom_emoji_urls", Context.MODE_PRIVATE);
    }

    static void putUrl(long id, String url) {
        if (url == null || url.isEmpty()) return;
        URLS.put(id, url);
        try { android.content.SharedPreferences sp = store(); if (sp != null) sp.edit().putString("u" + id, url).apply(); } catch (Throwable ignored) { }
    }

    static String urlOf(long id) {
        String u = URLS.get(id);
        if (u != null) return u;
        try {
            android.content.SharedPreferences sp = store();
            u = sp == null ? null : sp.getString("u" + id, null);
            if (u != null) URLS.put(id, u);
        } catch (Throwable ignored) { }
        return u;
    }

    /** Превью в списке чатов: кастомные эмодзи показываются картинками, как в самом чате. */
    public static void setPreview(TextView tv, String s) {
        if (s == null || s.isEmpty()) { tv.setText(""); return; }
        if (!has(s) || s.startsWith(SecretMedia.PREFIX)) { tv.setText(plain(s)); return; }
        tv.setText(s);
        apply(tv, false);
    }

    public static String token(long id) { return "ce:" + id + ""; }

    public static boolean has(CharSequence s) { return s != null && s.length() > 4 && TOKEN.matcher(s).find(); }

    /** Для превью чатов и уведомлений: токены заменяются обычным значком. */
    public static String plain(String s) {
        if (s != null && s.startsWith(SecretMedia.PREFIX)) {
            try { String p = SecretMedia.preview(com.talksy.messenger.TalksyApp.appContext(), s); if (p != null) return p; } catch (Throwable ignored) {}
        }
        if (s == null || s.indexOf('') < 0) return s;
        return TOKEN.matcher(s).replaceAll("😀");
    }

    public static String reactionToken(long id) { return "ce:" + id; }

    // ---------- паки ----------

    public interface PacksCb { void on(boolean ok, List<Pack> packs, String error); }

    private static Pack parsePack(JSONObject o) {
        Pack p = new Pack();
        p.id = o.optLong("id");
        p.ownerId = o.optLong("owner_id");
        p.title = o.optString("title");
        p.previewUrl = o.optString("preview_url");
        JSONArray a = o.optJSONArray("emoji");
        if (a != null) for (int i = 0; i < a.length(); i++) {
            JSONObject e = a.optJSONObject(i);
            if (e == null) continue;
            Item it = new Item();
            it.id = e.optLong("id");
            it.url = e.optString("media_url");
            p.items.add(it);
            putUrl(it.id, it.url);
        }
        if (p.previewUrl.isEmpty() && !p.items.isEmpty()) p.previewUrl = p.items.get(0).url;
        return p;
    }

    public static void loadPacks(ApiClient api, PacksCb cb) {
        api.supportGet("/emoji/packs", (ok, json, err) -> {
            List<Pack> out = new ArrayList<>();
            JSONArray a = ok && json != null ? json.optJSONArray("packs") : null;
            if (a != null) for (int i = 0; i < a.length(); i++) { JSONObject o = a.optJSONObject(i); if (o != null) out.add(parsePack(o)); }
            cb.on(ok, out, err);
        });
    }

    public static void createPack(ApiClient api, String title, PacksCb cb) {
        JSONObject b = new JSONObject();
        try { b.put("title", title); } catch (Exception ignored) {}
        api.supportPost("/emoji/packs/create", b, (ok, json, err) -> {
            List<Pack> out = new ArrayList<>();
            if (ok && json != null && json.optJSONObject("pack") != null) out.add(parsePack(json.optJSONObject("pack")));
            cb.on(ok, out, err);
        });
    }

    public static void addToPack(ApiClient api, long packId, String mediaUrl, ApiClient.JsonCallback cb) {
        JSONObject b = new JSONObject();
        try { b.put("media_url", mediaUrl); } catch (Exception ignored) {}
        api.supportPost("/emoji/packs/" + packId + "/add", b, cb);
    }

    public static void removeFromPack(ApiClient api, long packId, long emojiId, ApiClient.JsonCallback cb) {
        JSONObject b = new JSONObject();
        try { b.put("emoji_id", emojiId); } catch (Exception ignored) {}
        api.supportPost("/emoji/packs/" + packId + "/remove", b, cb);
    }

    public static void deletePack(ApiClient api, long packId, ApiClient.JsonCallback cb) {
        api.supportPost("/emoji/packs/" + packId + "/delete", new JSONObject(), cb);
    }

    // ---------- картинки ----------

    public interface BmpCb { void on(Bitmap b); }

    public static Bitmap cachedBitmap(long id) { return BMPS.get(id); }

    public static void loadBitmap(Context c, long id, BmpCb cb) {
        Bitmap b = BMPS.get(id);
        if (b != null) { cb.on(b); return; }
        String url = urlOf(id);
        if (url == null) { fetchUrls(c, java.util.Collections.singletonList(id), () -> {
            if (urlOf(id) != null) loadBitmap(c, id, cb);
        }); return; }
        AvatarLoader.loadRaw(urlFull(c, url), 160, bmp -> {
            if (bmp != null) { BMPS.put(id, bmp); cb.on(bmp); }
        });
    }

    public static void loadUrl(Context c, String url, BmpCb cb) {
        if (url == null || url.isEmpty()) return;
        AvatarLoader.loadRaw(urlFull(c, url), 160, bmp -> { if (bmp != null) cb.on(bmp); });
    }

    static String urlFull(Context c, String url) {
        return url.startsWith("http") ? url : new ApiClient(c).getBaseUrl() + url;
    }

    private static void fetchUrls(Context c, List<Long> ids, Runnable done) {
        List<Long> need = new ArrayList<>();
        synchronized (LOADING) {
            for (long id : ids) if (urlOf(id) == null && LOADING.add(id)) need.add(id);
        }
        if (need.isEmpty()) { if (done != null) done.run(); return; }
        StringBuilder sb = new StringBuilder();
        for (long id : need) { if (sb.length() > 0) sb.append(','); sb.append(id); }
        new ApiClient(c).supportGet("/emoji/batch?ids=" + sb, (ok, json, err) -> {
            JSONObject m = ok && json != null ? json.optJSONObject("emoji") : null;
            synchronized (LOADING) { LOADING.removeAll(need); }
            if (m != null) for (long id : need) { String u = m.optString(String.valueOf(id), ""); if (!u.isEmpty()) putUrl(id, u); }
            if (done != null) done.run();
        });
    }

    // ---------- отрисовка ----------

    static final class Holder extends Drawable {
        final long id;
        final int size;
        Bitmap bmp;
        Drawable anim;      // живая анимация (EmojiAnim), если эмодзи анимированное
        final Rect dst = new Rect();
        final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG | android.graphics.Paint.ANTI_ALIAS_FLAG);

        Holder(long id, int size) { this.id = id; this.size = size; setBounds(0, 0, size, size); bmp = BMPS.get(id); }

        @Override public void draw(Canvas c) {
            Drawable a = anim;
            if (a != null) {
                Rect b = getBounds();
                int iw = Math.max(1, a.getIntrinsicWidth()), ih = Math.max(1, a.getIntrinsicHeight());
                float k = Math.min(b.width() / (float) iw, b.height() / (float) ih);
                int w = Math.round(iw * k), h = Math.round(ih * k);
                int l = b.left + (b.width() - w) / 2, t = b.top + (b.height() - h) / 2;
                a.setBounds(l, t, l + w, t + h);
                a.draw(c);
                return;
            }
            if (bmp == null) return;
            dst.set(getBounds());
            c.drawBitmap(bmp, null, dst, paint);
        }
        @Override public void setAlpha(int a) { paint.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { paint.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    public static final class EmojiSpan extends DynamicDrawableSpan {
        final Holder holder;
        EmojiSpan(Holder h) { super(ALIGN_BOTTOM); holder = h; }
        @Override public Drawable getDrawable() { return holder; }
    }

    private static void fill(Spannable sp, Pattern pat, TextView tv, int size, boolean animate) {
        if (animate) EmojiAnim.resetFor(tv);
        Matcher m = pat.matcher(sp);
        List<Long> missing = new ArrayList<>();
        final List<Holder> holders = new ArrayList<>();
        while (m.find()) {
            long id;
            try { id = Long.parseLong(m.group(1)); } catch (NumberFormatException e) { continue; }
            Holder h = new Holder(id, size);
            holders.add(h);
            sp.setSpan(new EmojiSpan(h), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (h.bmp == null) missing.add(id);
        }
        final Context c = tv.getContext().getApplicationContext();
        for (Holder h : holders) {
            if (h.bmp != null) { if (animate) animate(c, h, tv); continue; }
            loadBitmap(c, h.id, bmp -> { h.bmp = bmp; tv.invalidate(); if (animate) animate(c, h, tv); });
        }
    }

    private static void animate(Context c, Holder h, TextView tv) {
        String u = urlOf(h.id);
        if (u != null) EmojiAnim.start(c, h, tv, urlFull(c, u));
    }

    /** Заменяет токены в тексте TextView картинками (сообщения). */
    public static void apply(TextView tv) { apply(tv, true); }

    /** animate=false — для превью в списках: статичная картинка, без лишней нагрузки. */
    public static void apply(TextView tv, boolean animate) {
        CharSequence cur = tv.getText();
        if (!has(cur)) return;
        SpannableStringBuilder sp = new SpannableStringBuilder(cur);
        fill(sp, TOKEN, tv, (int) (tv.getTextSize() * 1.3f), animate);
        tv.setText(sp);
    }

    /** Реакции: «ce:ID 3  👍 2». */
    public static CharSequence decorateBare(TextView tv, CharSequence text) {
        if (text == null || text.toString().indexOf("ce:") < 0) return text;
        SpannableStringBuilder sp = new SpannableStringBuilder(text);
        fill(sp, BARE, tv, (int) (tv.getTextSize() * 1.35f), true);
        return sp;
    }

    /** Поле ввода: токены сразу показываются картинками. */
    public static void decorateEditable(android.widget.EditText et) {
        Editable ed = et.getText();
        for (EmojiSpan s : ed.getSpans(0, ed.length(), EmojiSpan.class)) ed.removeSpan(s);
        if (!has(ed)) return;
        fill(ed, TOKEN, et, (int) (et.getTextSize() * 1.3f), false);
    }

    /** Вставка токена в позицию курсора. */
    public static void insert(android.widget.EditText et, long id) {
        int a = Math.max(0, et.getSelectionStart()), b = Math.max(0, et.getSelectionEnd());
        et.getText().replace(Math.min(a, b), Math.max(a, b), token(id));
        decorateEditable(et);
    }

    /** Устанавливает токены для скрытия «сломанных» остатков при удалении символа токена. */
    public static void installBackspaceGuard(android.widget.EditText et) {
        et.addTextChangedListener(new android.text.TextWatcher() {
            boolean busy;
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable e) {
                if (busy) return;
                busy = true;
                try {
                    // остатки токена без пары (удалили один из служебных символов) вычищаем целиком
                    String s = e.toString();
                    Matcher m = Pattern.compile("(?!ce:\\d+)[^]{0,12}?|(?<!ce:\\d{0,12})(?<!)ce:\\d+").matcher(s);
                    int shift = 0;
                    while (m.find()) { e.delete(m.start() - shift, m.end() - shift); shift += m.end() - m.start(); }
                    decorateEditable(et);
                } catch (Exception ignored) {
                } finally { busy = false; }
            }
        });
    }
}
