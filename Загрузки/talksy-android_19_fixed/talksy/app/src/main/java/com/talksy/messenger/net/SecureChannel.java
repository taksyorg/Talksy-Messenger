package com.talksy.messenger.net;

import android.content.Context;
import android.util.Base64;

import com.talksy.messenger.data.Prefs;

import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.concurrent.atomic.AtomicLong;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;

/**
 * Talksy Secure Channel (TSC1): обычное (не E2E) шифрование трафика клиент ↔ сервер на уровне приложения.
 * Сервер расшифровывает запрос и обрабатывает как обычно. Протокол и сервер: secure_channel_api.py.
 *
 * Ключ сервера закрепляется при первом подключении (TOFU, отпечаток SHA-256). Если отпечаток потом изменился,
 * соединение отклоняется (защита от подмены) — сбросить закреп можно в настройках сети.
 */
public final class SecureChannel {
    private SecureChannel() {}

    /** Низкоуровневая отправка JSON без туннеля (обычный HTTP(S) через прокси приложения). */
    public interface Transport {
        JSONObject plain(String method, String url, JSONObject body) throws Exception;
    }

    /** Туннель недоступен ДО отправки запроса — безопасно повторить обычным способом. */
    public static final class Unavailable extends Exception {
        public Unavailable(String m, Throwable c) { super(m, c); }
    }

    /** Отпечаток ключа сервера изменился — не фолбэчим молча. */
    public static final class KeyChanged extends java.io.IOException {
        public KeyChanged(String m) { super(m); }
    }

    private static final SecureRandom RNG = new SecureRandom();
    private static final Object LOCK = new Object();
    private static String sid, sidBase;
    private static byte[] kc, ks;
    private static final AtomicLong COUNTER = new AtomicLong(1);
    private static long expiresAt;
    private static long unavailableUntil;

    public static String prefKey(String base) { return "sc_pin_" + Integer.toHexString(base.hashCode()); }

    public static boolean enabled(Context c) {
        return !"0".equals(new Prefs(c).get(Prefs.KEY_SC_ENABLED, "1"));
    }

    public static void setEnabled(Context c, boolean on) {
        new Prefs(c).put(Prefs.KEY_SC_ENABLED, on ? "1" : "0");
        reset();
    }

    /** Забыть закреплённый ключ сервера (например, после переустановки сервера). */
    public static void forgetPin(Context c, String base) {
        new Prefs(c).put(prefKey(base), "");
        reset();
    }

    public static void reset() {
        synchronized (LOCK) { sid = null; kc = ks = null; unavailableUntil = 0; }
    }

    /** Туннелируем только JSON-запросы к нашему серверу, кроме самого /sc. */
    public static boolean eligible(Context c, String base, String url) {
        if (base == null || base.isEmpty() || !url.startsWith(base)) return false;
        if (!enabled(c) || System.currentTimeMillis() < unavailableUntil) return false;
        String path = url.substring(base.length());
        return path.startsWith("/") && !path.startsWith("/sc/");
    }

    // ---- крипто ----
    static byte[] hkdf(byte[] key, String info) throws Exception {
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec("talksy-tsc1".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] prk = m.doFinal(key);
        m.init(new SecretKeySpec(prk, "HmacSHA256"));
        m.update(info.getBytes(StandardCharsets.UTF_8));
        m.update((byte) 1);
        return m.doFinal();
    }

    static byte[] nonce(char dir, long i) {
        return ByteBuffer.allocate(12).put((byte) dir).put((byte) 0).put((byte) 0).put((byte) 0).putLong(i).array();
    }

    static byte[] aad(String sid, long i) {
        byte[] s = sid.getBytes(StandardCharsets.UTF_8);
        return ByteBuffer.allocate(s.length + 8).put(s).putLong(i).array();
    }

    static byte[] gcm(boolean enc, byte[] key, byte[] nonce, byte[] aad, byte[] data) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(enc ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        c.updateAAD(aad);
        return c.doFinal(data);
    }

    private static String b64(byte[] b) { return Base64.encodeToString(b, Base64.NO_WRAP); }
    private static byte[] unb64(String s) { return Base64.decode(s, Base64.DEFAULT); }

    // ---- рукопожатие ----
    private static void handshake(Context ctx, String base, Transport t) throws Exception {
        JSONObject pub;
        try {
            pub = t.plain("GET", base + "/sc/pub", null);
        } catch (Exception e) {
            throw new Unavailable("sc pub", e);
        }
        if (pub == null || !pub.optBoolean("ok") || pub.optString("pub").isEmpty()) {
            unavailableUntil = System.currentTimeMillis() + 10 * 60_000L; // старый сервер без /sc
            throw new Unavailable("sc not supported", null);
        }
        byte[] der = unb64(pub.getString("pub"));
        String fp = hex(MessageDigest.getInstance("SHA-256").digest(der));
        Prefs pr = new Prefs(ctx);
        String pinned = pr.get(prefKey(base), "");
        if (pinned == null || pinned.isEmpty()) pr.put(prefKey(base), fp);
        else if (!pinned.equals(fp)) throw new KeyChanged("Ключ шифрования сервера изменился. Если вы не меняли сервер, не продолжайте (возможна подмена). Сбросить: Настройки → Прокси и сеть.");

        byte[] K = new byte[32];
        RNG.nextBytes(K);
        java.security.PublicKey pk = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        Cipher rsa = Cipher.getInstance("RSA/ECB/OAEPPadding");
        rsa.init(Cipher.ENCRYPT_MODE, pk, new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT));
        byte[] wrapped = rsa.doFinal(K);

        JSONObject r;
        try {
            r = t.plain("POST", base + "/sc/session", new JSONObject().put("w", b64(wrapped)));
        } catch (Exception e) {
            throw new Unavailable("sc session", e);
        }
        if (r == null || !r.optBoolean("ok")) throw new Unavailable("sc session refused", null);
        byte[] nkc = hkdf(K, "tsc1 c2s"), nks = hkdf(K, "tsc1 s2c");
        String nsid = r.getString("sid");
        byte[] ok = gcm(false, nks, nonce('S', -1L), nsid.getBytes(StandardCharsets.UTF_8), unb64(r.getString("confirm")));
        if (!"tsc1-ok".equals(new String(ok, StandardCharsets.UTF_8))) throw new Unavailable("sc confirm", null);
        sid = nsid; sidBase = base; kc = nkc; ks = nks;
        COUNTER.set(1);
        expiresAt = System.currentTimeMillis() + Math.max(60_000L, r.optLong("ttl", 43200) * 1000L - 120_000L);
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    /**
     * Выполняет запрос через туннель. url — полный адрес на нашем сервере (с query). Возвращает JSON-ответ как обычный запрос.
     * @throws Unavailable если туннель не поднялся (запрос НЕ отправлялся — можно повторить без шифрования)
     */
    public static JSONObject call(Context ctx, String base, Transport t, String method, String url, JSONObject body, boolean background) throws Exception {
        String path = url.substring(base.length());
        for (int attempt = 0; attempt < 2; attempt++) {
            String mySid; byte[] myKc, myKs; long i;
            synchronized (LOCK) {
                if (sid == null || !base.equals(sidBase) || System.currentTimeMillis() > expiresAt) handshake(ctx, base, t);
                mySid = sid; myKc = kc; myKs = ks; i = COUNTER.getAndIncrement();
            }
            JSONObject msg = new JSONObject().put("m", method).put("p", path);
            if (body != null) msg.put("b", body);
            if (background) msg.put("h", new JSONObject().put("X-Background", "1"));
            byte[] ct = gcm(true, myKc, nonce('C', i), aad(mySid, i), msg.toString().getBytes(StandardCharsets.UTF_8));
            JSONObject env = new JSONObject().put("s", mySid).put("i", i).put("d", b64(ct));
            JSONObject resp = t.plain("POST", base + "/sc/call", env);
            if (resp != null && resp.has("d")) {
                byte[] plain = gcm(false, myKs, nonce('S', i), aad(mySid, i), unb64(resp.getString("d")));
                JSONObject out = new JSONObject(new String(plain, StandardCharsets.UTF_8));
                String b = out.optString("b", "");
                return new JSONObject(b.isEmpty() ? "{}" : b);
            }
            String e = resp == null ? "" : resp.optString("error");
            if ("sc_session".equals(e)) { // сервер перезапущен/сессия истекла: запрос не выполнялся — повторяем с новым ключом
                synchronized (LOCK) { if (mySid.equals(sid)) sid = null; }
                continue;
            }
            return resp != null ? resp : new JSONObject();
        }
        throw new java.io.IOException("secure channel session");
    }
}
