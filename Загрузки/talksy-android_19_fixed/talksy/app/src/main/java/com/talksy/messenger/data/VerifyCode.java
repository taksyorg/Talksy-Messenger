package com.talksy.messenger.data;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;

/** Эмодзи-код сверки: одинаков у обоих собеседников (порядок отпечатков не важен), совпадает с features_v3.verify_code на сервере. */
public final class VerifyCode {
    private static final String[] EMOJI = {"🐶","🐱","🦊","🐼","🐸","🦁","🐙","🦄","🐢","🦉","🐝","🦋","🌵","🍀","🍄","🌙",
            "⭐","🔥","🌊","⚡","🍎","🍋","🍇","🥑","🎲","🎸","🚀","⚓","🔑","🎈","🧩","🏔"};
    private VerifyCode() { }

    public static String compute(String fpA, String fpB) {
        try {
            String[] p = {fpA.trim().toLowerCase(), fpB.trim().toLowerCase()};
            Arrays.sort(p);
            byte[] h = MessageDigest.getInstance("SHA-256").digest(("talksy-verify|" + p[0] + "|" + p[1]).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 5; i++) sb.append(EMOJI[(h[i] & 0xff) % EMOJI.length]).append(' ');
            return sb.toString().trim();
        } catch (Exception e) { return ""; }
    }

    /** Отпечаток DTLS из SDP: строка a=fingerprint:sha-256 AA:BB:… */
    public static String fingerprintFromSdp(String sdp) {
        if (sdp == null) return null;
        for (String line : sdp.split("\\r?\\n")) {
            if (line.startsWith("a=fingerprint:")) { String[] t = line.split(" "); return t.length > 1 ? t[1].replace(":", "") : null; }
        }
        return null;
    }
}
