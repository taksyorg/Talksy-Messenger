package com.talksy.messenger.data;

import android.content.Context;
import android.util.Base64;

import com.talksy.messenger.R;
import com.talksy.messenger.data.model.MediaAttachment;
import com.talksy.messenger.net.MediaCrypto;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;

/**
 * Медиа в секретных чатах: голосовые, кружки, фото, файлы и стикеры.
 *
 * Файл шифруется на устройстве (MediaCrypto, каскад AES-256-GCM + ChaCha20-Poly1305, ключ у каждого файла свой)
 * и загружается на сервер как безымянный бинарник. Ключ, тип, имя, длительность и ссылка лежат ВНУТРИ обычного
 * E2E-сообщения (текст секретного чата), поэтому сервер не знает ни содержимого, ни типа, ни имени файла.
 * Стикер/эмодзи отправляются так же — ссылкой внутри шифртекста: сервер не видит, какой стикер выбран.
 */
public final class SecretMedia {
    private SecretMedia() {}

    public static final String PREFIX = "⁠TKM2:";

    public static final class Env {
        public String kind, name, mime, url, wave, emoji;
        public long size, dur;
        public byte[] key;
        public boolean sticker;
    }

    public static boolean is(String text) { return text != null && text.startsWith(PREFIX); }

    /** Короткая подпись для превью чата (без ключа!). */
    public static String preview(Context c, String text) {
        if (!is(text)) return null;
        Env e = parse(text);
        if (e == null) return c.getString(R.string.secret_media_generic);
        if (e.sticker) return c.getString(R.string.secret_media_sticker);
        switch (e.kind == null ? "" : e.kind) {
            case "voice": return c.getString(R.string.secret_media_voice);
            case "round": return c.getString(R.string.secret_media_round);
            case "image": return c.getString(R.string.secret_media_photo);
            default: return c.getString(R.string.secret_media_file);
        }
    }

    public static String build(Env e) throws Exception {
        JSONObject o = new JSONObject();
        o.put("v", 2);
        if (e.sticker) { o.put("st", true); o.put("k", e.kind); o.put("u", e.url); if (e.emoji != null) o.put("e", e.emoji); return PREFIX + o; }
        o.put("k", e.kind); o.put("n", e.name); o.put("m", e.mime); o.put("u", e.url);
        o.put("s", e.size); o.put("d", e.dur); if (e.wave != null) o.put("w", e.wave);
        o.put("x", Base64.encodeToString(e.key, Base64.NO_WRAP));
        return PREFIX + o;
    }

    public static Env parse(String text) {
        if (!is(text)) return null;
        try {
            JSONObject o = new JSONObject(text.substring(PREFIX.length()));
            Env e = new Env();
            e.kind = o.optString("k", "file"); e.url = o.optString("u", null);
            if (o.optBoolean("st")) { e.sticker = true; e.emoji = o.optString("e", null); return e; }
            e.name = o.optString("n", "file"); e.mime = o.optString("m", "application/octet-stream");
            e.size = o.optLong("s"); e.dur = o.optLong("d"); e.wave = o.optString("w", null);
            e.key = Base64.decode(o.getString("x"), Base64.NO_WRAP);
            return e.url == null || e.key.length != 32 ? null : e;
        } catch (Exception ex) { return null; }
    }

    private static File dir(Context c) {
        File d = new File(c.getCacheDir(), "secret_media");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static String hash(String s) throws Exception {
        byte[] h = MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"));
        return Base64.encodeToString(h, Base64.NO_WRAP | Base64.URL_SAFE).substring(0, 24);
    }

    private static String safeExt(String name) {
        if (name == null) return "";
        int i = name.lastIndexOf('.');
        if (i < 0 || name.length() - i > 8) return "";
        return name.substring(i).replaceAll("[^A-Za-z0-9.]", "");
    }

    /** Шифрует файл во временный; вызывать не на UI-потоке. Возвращает {файл, ключ}. */
    public static File encryptToTemp(Context c, File plain, byte[] key) throws Exception {
        File out = File.createTempFile("tlk", ".bin", dir(c));
        try (InputStream in = new FileInputStream(plain); OutputStream os = new FileOutputStream(out)) {
            MediaCrypto.encrypt(in, os, key);
        } catch (Exception e) { out.delete(); throw e; }
        return out;
    }

    public static File copyUriToTemp(Context c, android.net.Uri uri) throws Exception {
        File f = File.createTempFile("tlp", ".tmp", dir(c));
        try (InputStream in = c.getContentResolver().openInputStream(uri); OutputStream os = new FileOutputStream(f)) {
            if (in == null) throw new java.io.IOException("open");
            byte[] b = new byte[16384]; int n;
            while ((n = in.read(b)) > 0) os.write(b, 0, n);
        } catch (Exception e) { f.delete(); throw e; }
        return f;
    }

    /** После отправки запоминаем расшифрованный файл под ссылкой, чтобы не качать собственное сообщение. */
    public static void rememberPlain(Context c, String url, File plain, String name) {
        try {
            File dst = new File(dir(c), hash(url) + safeExt(name));
            if (!plain.renameTo(dst)) { try (InputStream in = new FileInputStream(plain); OutputStream os = new FileOutputStream(dst)) { byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) os.write(b, 0, n); } plain.delete(); }
        } catch (Exception ignored) {}
    }

    /** Скачивает и расшифровывает файл; вызывать не на UI-потоке. Заполняет MediaAttachment для адаптера. */
    public static MediaAttachment materialize(Context c, Env e) {
        MediaAttachment m = new MediaAttachment();
        m.type = e.kind;
        if (e.sticker) { m.url = e.url; return m; }
        m.filename = e.name; m.size = e.size; m.durationMs = e.dur; m.waveform = e.wave;
        try {
            File dst = new File(dir(c), hash(e.url) + safeExt(e.name));
            if (!dst.exists() || dst.length() == 0) {
                String base = new com.talksy.messenger.net.ApiClient(c).getBaseUrl();
                File enc = com.talksy.messenger.net.MediaCache.getOrDownload(base + e.url);
                if (enc == null) return markBroken(m);
                File tmp = new File(dst.getPath() + ".part");
                try (InputStream in = new FileInputStream(enc); OutputStream os = new FileOutputStream(tmp)) {
                    MediaCrypto.decrypt(in, os, e.key);
                } catch (Exception ex) { tmp.delete(); return markBroken(m); }
                if (!tmp.renameTo(dst)) { tmp.delete(); return markBroken(m); }
            }
            m.localPath = dst.getAbsolutePath();
        } catch (Exception ex) { return markBroken(m); }
        return m;
    }

    private static MediaAttachment markBroken(MediaAttachment m) { m.type = "file"; m.filename = "⚠"; return m; }

    /** Расшифрованные копии не должны жить вечно: чистим всё старше суток и при выходе из секретного чата. */
    public static void purge(Context c, boolean all) {
        try {
            File[] fs = dir(c).listFiles();
            if (fs == null) return;
            long limit = System.currentTimeMillis() - 24L * 3600_000L;
            for (File f : fs) if (all || f.lastModified() < limit) f.delete();
        } catch (Exception ignored) {}
    }
}
