package com.talksy.messenger.net;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Потоковое шифрование файлов (голосовые, кружки, фото, файлы) для секретных чатов.
 *
 * Схема «каскад»: каждый блок 64 КиБ шифруется ДВАЖДЫ независимыми шифрами с независимыми ключами:
 *   внутри AES-256-GCM, снаружи ChaCha20-Poly1305. Ключи выводятся через HKDF-SHA256 из одного
 *   случайного 256-бит ключа файла и случайной соли заголовка, поэтому у каждого файла свои ключи.
 * Формат STREAM: счётчик блока и флаг «последний» входят в AAD — блоки нельзя переставить, выкинуть
 * или обрезать файл (проверка тега последнего блока). Сам ключ файла передаётся только внутри
 * E2E-сообщения (см. SecretMedia), сервер хранит лишь шифртекст.
 *
 * Если ChaCha20-Poly1305 в системе нет (Android &lt; 9), используется один слой AES-256-GCM
 * (suite=1); получатель читает оба варианта, если ему доступен нужный шифр.
 */
public final class MediaCrypto {
    private MediaCrypto() {}

    public static final int CHUNK = 64 * 1024;
    private static final byte[] MAGIC = {'T', 'L', 'K', '2'};
    private static final int SUITE_AES = 1, SUITE_CASCADE = 2;
    private static final int HEADER = 4 + 1 + 16;
    private static final int TAG = 16;
    private static final SecureRandom RNG = new SecureRandom();

    private static Boolean cascade;

    public static synchronized boolean cascadeAvailable() {
        if (cascade == null) {
            try {
                Cipher c = Cipher.getInstance("ChaCha20-Poly1305");
                c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(new byte[32], "ChaCha20"), new IvParameterSpec(new byte[12]));
                c.doFinal(new byte[1]);
                cascade = true;
            } catch (Throwable t) { cascade = false; }
        }
        return cascade;
    }

    public static byte[] newKey() {
        byte[] k = new byte[32];
        RNG.nextBytes(k);
        return k;
    }

    // ---- HKDF-SHA256 (RFC 5869) ----
    private static byte[] hmac(byte[] key, byte[]... parts) throws GeneralSecurityException {
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(key, "HmacSHA256"));
        for (byte[] p : parts) m.update(p);
        return m.doFinal();
    }

    private static byte[] hkdf(byte[] ikm, byte[] salt, String info, int len) throws GeneralSecurityException {
        byte[] prk = hmac(salt, ikm);
        byte[] infoB = info.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] t = new byte[0];
        for (int i = 1; out.size() < len; i++) {
            t = hmac(prk, t, infoB, new byte[]{(byte) i});
            out.write(t, 0, t.length);
        }
        byte[] r = new byte[len];
        System.arraycopy(out.toByteArray(), 0, r, 0, len);
        return r;
    }

    private static final class Keys {
        byte[] aesKey, chaKey, aesPrefix, chaPrefix, headerHash;
    }

    private static Keys derive(byte[] master, byte[] header) throws GeneralSecurityException {
        byte[] salt = new byte[16];
        System.arraycopy(header, 5, salt, 0, 16);
        Keys k = new Keys();
        k.aesKey = hkdf(master, salt, "talksy-media-v2/aes256gcm", 32);
        k.chaKey = hkdf(master, salt, "talksy-media-v2/chacha20poly1305", 32);
        k.aesPrefix = hkdf(master, salt, "talksy-media-v2/nonce-aes", 4);
        k.chaPrefix = hkdf(master, salt, "talksy-media-v2/nonce-cha", 4);
        k.headerHash = MessageDigest.getInstance("SHA-256").digest(header);
        return k;
    }

    private static byte[] nonce(byte[] prefix, long counter) {
        return ByteBuffer.allocate(12).put(prefix).putLong(counter).array();
    }

    private static byte[] aad(Keys k, long counter, boolean last) {
        return ByteBuffer.allocate(32 + 8 + 1).put(k.headerHash).putLong(counter).put((byte) (last ? 1 : 0)).array();
    }

    private static byte[] seal(Keys k, int suite, byte[] plain, int len, long ctr, boolean last) throws GeneralSecurityException {
        byte[] ad = aad(k, ctr, last);
        Cipher a = Cipher.getInstance("AES/GCM/NoPadding");
        a.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(k.aesKey, "AES"), new GCMParameterSpec(128, nonce(k.aesPrefix, ctr)));
        a.updateAAD(ad);
        byte[] inner = a.doFinal(plain, 0, len);
        if (suite == SUITE_AES) return inner;
        Cipher c = Cipher.getInstance("ChaCha20-Poly1305");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(k.chaKey, "ChaCha20"), new IvParameterSpec(nonce(k.chaPrefix, ctr)));
        c.updateAAD(ad);
        return c.doFinal(inner);
    }

    private static byte[] open(Keys k, int suite, byte[] ct, int len, long ctr, boolean last) throws GeneralSecurityException {
        byte[] ad = aad(k, ctr, last);
        byte[] inner;
        if (suite == SUITE_CASCADE) {
            Cipher c = Cipher.getInstance("ChaCha20-Poly1305");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(k.chaKey, "ChaCha20"), new IvParameterSpec(nonce(k.chaPrefix, ctr)));
            c.updateAAD(ad);
            inner = c.doFinal(ct, 0, len);
        } else {
            inner = java.util.Arrays.copyOf(ct, len);
        }
        Cipher a = Cipher.getInstance("AES/GCM/NoPadding");
        a.init(Cipher.DECRYPT_MODE, new SecretKeySpec(k.aesKey, "AES"), new GCMParameterSpec(128, nonce(k.aesPrefix, ctr)));
        a.updateAAD(ad);
        return a.doFinal(inner);
    }

    private static int readFully(InputStream in, byte[] buf, int len) throws IOException {
        int got = 0;
        while (got < len) {
            int n = in.read(buf, got, len - got);
            if (n < 0) break;
            got += n;
        }
        return got;
    }

    public static void encrypt(InputStream in, OutputStream out, byte[] master) throws IOException, GeneralSecurityException {
        if (master == null || master.length != 32) throw new GeneralSecurityException("bad key");
        int suite = cascadeAvailable() ? SUITE_CASCADE : SUITE_AES;
        byte[] header = new byte[HEADER];
        System.arraycopy(MAGIC, 0, header, 0, 4);
        header[4] = (byte) suite;
        byte[] salt = new byte[16];
        RNG.nextBytes(salt);
        System.arraycopy(salt, 0, header, 5, 16);
        out.write(header);
        Keys k = derive(master, header);

        byte[] cur = new byte[CHUNK], next = new byte[CHUNK];
        int curLen = readFully(in, cur, CHUNK);
        long ctr = 0;
        while (true) {
            int nextLen = curLen < CHUNK ? 0 : readFully(in, next, CHUNK);
            boolean last = nextLen == 0;
            out.write(seal(k, suite, cur, curLen, ctr++, last));
            if (last) break;
            byte[] t = cur; cur = next; next = t; curLen = nextLen;
        }
        out.flush();
    }

    public static void decrypt(InputStream in, OutputStream out, byte[] master) throws IOException, GeneralSecurityException {
        if (master == null || master.length != 32) throw new GeneralSecurityException("bad key");
        byte[] header = new byte[HEADER];
        if (readFully(in, header, HEADER) != HEADER) throw new EOFException("header");
        for (int i = 0; i < 4; i++) if (header[i] != MAGIC[i]) throw new GeneralSecurityException("not a Talksy blob");
        int suite = header[4];
        if (suite != SUITE_AES && suite != SUITE_CASCADE) throw new GeneralSecurityException("unknown suite");
        if (suite == SUITE_CASCADE && !cascadeAvailable()) throw new GeneralSecurityException("ChaCha20 unsupported");
        Keys k = derive(master, header);

        int overhead = TAG * (suite == SUITE_CASCADE ? 2 : 1);
        int full = CHUNK + overhead;
        byte[] cur = new byte[full], next = new byte[full];
        int curLen = readFully(in, cur, full);
        if (curLen < overhead) throw new GeneralSecurityException("truncated");
        long ctr = 0;
        while (true) {
            int nextLen = curLen < full ? 0 : readFully(in, next, full);
            boolean last = nextLen == 0;
            out.write(open(k, suite, cur, curLen, ctr++, last));
            if (last) break;
            if (nextLen < overhead) throw new GeneralSecurityException("truncated");
            byte[] t = cur; cur = next; next = t; curLen = nextLen;
        }
        out.flush();
    }

    /**
     * Код безопасности: 5 эмодзи из хэша двух публичных ключей (одинаков у обоих собеседников).
     * Если у вас и у собеседника коды совпали — сервер не подменял ключи.
     */
    private static final String[] EMOJI = {"🐶","🐱","🦊","🐻","🐼","🐨","🐯","🦁","🐸","🐵","🐔","🐧","🐦","🦉","🦄","🐝",
            "🦋","🐢","🐙","🐬","🐳","🦈","🌵","🌲","🍀","🍄","🌸","🌻","🌙","⭐","🔥","❄️",
            "🍎","🍋","🍉","🍇","🍓","🥑","🌽","🍕","🍪","🎂","⚽","🏀","🎸","🎲","🚀","⛵",
            "🚲","🎈","🎁","🔑","🔔","📌","💎","🧲","⏰","🧭","🏰","🌈","☂️","🎯","🧩","🪁"};

    public static String safetyCode(String pubA, String pubB) {
        try {
            String a = pubA == null ? "" : pubA, b = pubB == null ? "" : pubB;
            if (a.compareTo(b) > 0) { String t = a; a = b; b = t; }
            byte[] h = MessageDigest.getInstance("SHA-256").digest((a + "|" + b).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 5; i++) { if (i > 0) sb.append(' '); sb.append(EMOJI[(h[i] & 0xFF) & 63]); }
            return sb.toString();
        } catch (Exception e) { return ""; }
    }
}
