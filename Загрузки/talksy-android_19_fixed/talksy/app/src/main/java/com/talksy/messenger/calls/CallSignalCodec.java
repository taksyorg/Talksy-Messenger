package com.talksy.messenger.calls;

import android.util.Base64;

import com.talksy.messenger.net.CryptoManager;

import org.json.JSONObject;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public class CallSignalCodec {

    // ---- одиночный звонок: RSA на каждое сообщение (как раньше) ----
    public static String encrypt(String plainText, String recipientPublicKeyBase64) throws Exception {
        CryptoManager.DirectEncrypted enc = CryptoManager.encryptDirect(plainText, recipientPublicKeyBase64);
        JSONObject o = new JSONObject();
        o.put("encText", enc.encText);
        o.put("encKey", enc.encKeyRecipient);
        o.put("iv", enc.iv);
        return o.toString();
    }

    public static String decrypt(String payload) throws Exception {
        JSONObject o = new JSONObject(payload);
        return CryptoManager.decryptDirect(o.getString("encText"), o.getString("encKey"), o.getString("iv"));
    }

    // ---- групповой звонок: ключ сессии на пару участников ----
    // В группе на 30 человек у новичка десятки сигналов от каждого. RSA-расшифровка на каждый была бы слишком медленной,
    // поэтому на каждого получателя берётся один AES-ключ: он упаковывается RSA и едет в каждом сообщении (получатель
    // расшифровывает RSA только при первом сообщении с новым sid), сами сигналы шифруются AES-256-GCM.
    private static final SecureRandom RND = new SecureRandom();

    private static final class Out { byte[] key; String sid, wrapped, pub; }

    private final Map<Long, Out> sendKeys = new HashMap<>();
    private final Map<String, byte[]> recvKeys = new HashMap<>();

    public synchronized String encryptSession(long peerId, String plain, String recipientPublicKeyBase64) throws Exception {
        Out o = sendKeys.get(peerId);
        if (o == null || !recipientPublicKeyBase64.equals(o.pub)) {
            o = new Out();
            o.key = CryptoManager.newSessionKey();
            byte[] sid = new byte[6];
            RND.nextBytes(sid);
            o.sid = Base64.encodeToString(sid, Base64.NO_WRAP | Base64.URL_SAFE);
            o.wrapped = CryptoManager.wrapKeyFor(o.key, recipientPublicKeyBase64);
            o.pub = recipientPublicKeyBase64;
            sendKeys.put(peerId, o);
        }
        byte[] iv = new byte[12];
        RND.nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(o.key, "AES"), new GCMParameterSpec(128, iv));
        byte[] ct = c.doFinal(plain.getBytes("UTF-8"));
        JSONObject j = new JSONObject();
        j.put("sid", o.sid);
        j.put("wk", o.wrapped);
        j.put("iv", Base64.encodeToString(iv, Base64.NO_WRAP));
        j.put("ct", Base64.encodeToString(ct, Base64.NO_WRAP));
        return j.toString();
    }

    public synchronized String decryptSession(String payload) throws Exception {
        JSONObject j = new JSONObject(payload);
        String sid = j.getString("sid");
        byte[] key = recvKeys.get(sid);
        if (key == null) {
            key = CryptoManager.unwrapKeyForMe(j.getString("wk"));
            recvKeys.put(sid, key);
        }
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, Base64.decode(j.getString("iv"), Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(j.getString("ct"), Base64.NO_WRAP)), "UTF-8");
    }

    public synchronized void forgetPeer(long peerId) { sendKeys.remove(peerId); }
}
