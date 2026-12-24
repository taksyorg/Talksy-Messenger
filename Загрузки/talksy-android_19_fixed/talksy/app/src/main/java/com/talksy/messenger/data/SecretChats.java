package com.talksy.messenger.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import com.talksy.messenger.net.CryptoManager;
import com.talksy.messenger.sync.LocalDb;

import org.json.JSONArray;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class SecretChats {
    private SecretChats() {}

    private static SharedPreferences device(Context c) {
        return c.getApplicationContext().getSharedPreferences("talksy_secret_device", Context.MODE_PRIVATE);
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(Accounts.scope(c, "talksy_secret"), Context.MODE_PRIVATE);
    }

    public static void bootstrap(Context c) {
        SharedPreferences d = device(c);
        if (d.contains("since")) return;
        boolean upgrade = new Prefs(c).getBool(Prefs.KEY_LOGGED_IN, false);
        d.edit().putLong("since", upgrade ? 0L : System.currentTimeMillis()).apply();
    }

    private static long since(Context c) {
        return device(c).getLong("since", 0L);
    }

    private static String fingerprint() {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(CryptoManager.getMyPublicKeyBase64().getBytes("UTF-8"));
            return Base64.encodeToString(h, Base64.NO_WRAP | Base64.URL_SAFE).substring(0, 22);
        } catch (Exception e) {
            return "";
        }
    }

    public static synchronized boolean validate(Context c) {
        SharedPreferences s = sp(c);
        Set<Long> ids = peersRaw(s);
        String stored = s.getString("fp", "");
        if (!CryptoManager.hasKeyPair()) {
            if (!ids.isEmpty() || !stored.isEmpty()) wipeAll(c, ids);
            return false;
        }
        String now = fingerprint();
        if (now.isEmpty()) return true;
        if (stored.isEmpty()) {
            s.edit().putString("fp", now).apply();
            return true;
        }
        if (!stored.equals(now)) {
            wipeAll(c, ids);
            s.edit().putString("fp", now).apply();
            return false;
        }
        return true;
    }

    private static void wipeAll(Context c, Set<Long> ids) {
        try {
            LocalDb db = LocalDb.get(c);
            for (long id : ids) db.deleteEncrypted(LocalDb.userKey(id));
        } catch (Exception ignored) {}
        sp(c).edit().remove("peers").apply();
    }

    private static Set<Long> peersRaw(SharedPreferences s) {
        Set<Long> out = new LinkedHashSet<>();
        try {
            JSONArray a = new JSONArray(s.getString("peers", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getLong(i));
        } catch (Exception ignored) {}
        return out;
    }

    private static void save(Context c, Set<Long> ids) {
        JSONArray a = new JSONArray();
        for (long id : ids) a.put(id);
        SharedPreferences.Editor e = sp(c).edit().putString("peers", a.toString());
        if (sp(c).getString("fp", "").isEmpty()) {
            String f = fingerprint();
            if (!f.isEmpty()) e.putString("fp", f);
        }
        e.apply();
    }

    public static synchronized List<Long> peers(Context c) {
        validate(c);
        return new ArrayList<>(peersRaw(sp(c)));
    }

    public static boolean isSecret(Context c, long peerId) {
        return peersRaw(sp(c)).contains(peerId);
    }

    public static synchronized void open(Context c, long peerId) {
        if (peerId <= 0) return;
        validate(c);
        Set<Long> ids = peersRaw(sp(c));
        if (ids.add(peerId)) save(c, ids);
    }

    public static synchronized void noteIncoming(Context c, long peerId, long timeMs) {
        if (peerId <= 0 || timeMs <= since(c)) return;
        if (!validate(c)) return;
        open(c, peerId);
    }

    public static synchronized void remove(Context c, long peerId) {
        Set<Long> ids = peersRaw(sp(c));
        if (ids.remove(peerId)) save(c, ids);
        try { LocalDb.get(c).deleteEncrypted(LocalDb.userKey(peerId)); } catch (Exception ignored) {}
    }

    public static synchronized void discover(Context c) {
        if (!validate(c)) return;
        long since = since(c);
        try {
            LocalDb db = LocalDb.get(c);
            Set<Long> ids = peersRaw(sp(c));
            boolean changed = false;
            for (com.talksy.messenger.data.model.ChatListItem it : db.getChatList(false)) {
                if (it.isGroup || ids.contains(it.id)) continue;
                if (db.lastEncryptedTime(LocalDb.userKey(it.id)) > since) { ids.add(it.id); changed = true; }
            }
            if (changed) save(c, ids);
        } catch (Exception ignored) {}
    }

    public static boolean hiddenFromMain(Context c, long peerId) {
        if (!isSecret(c, peerId)) return false;
        try { return !LocalDb.get(c).hasPlainMessages(LocalDb.userKey(peerId)); } catch (Exception e) { return false; }
    }
}
