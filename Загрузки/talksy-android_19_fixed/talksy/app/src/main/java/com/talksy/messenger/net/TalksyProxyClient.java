package com.talksy.messenger.net;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Клиент Talksy Proxy (протокол TLP1, сервер — talksy_proxy.py).
 *
 * Прокси — простой ретранслятор без обфускации: после проверки секрета (HMAC) он даёт «трубу» до разрешённого
 * адреса. Поверх трубы идёт обычный TLS-трафик приложения, согласованный напрямую с сервером Talksy,
 * поэтому прокси видит только шифртекст и меняет лишь ваш IP. Сам прокси ничего не расшифровывает.
 */
public class TalksyProxyClient {

    private static final byte[] MAGIC = {'T', 'L', 'P', '1'};
    private static final int CONNECT_TIMEOUT_MS = 8000;

    public static class Tunnel {
        public final Socket socket;
        public final InputStream in;
        public final OutputStream out;
        Tunnel(Socket s, InputStream i, OutputStream o) { socket = s; in = i; out = o; }
        public void close() { try { socket.close(); } catch (IOException ignored) {} }
    }

    public static Tunnel connect(String proxyHost, int proxyPort, String secret,
                                 String targetHost, int targetPort) throws IOException {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(proxyHost, proxyPort), CONNECT_TIMEOUT_MS);
            socket.setTcpNoDelay(true);
            socket.setSoTimeout(CONNECT_TIMEOUT_MS);

            byte[] host = targetHost.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.US_ASCII);
            if (host.length == 0 || host.length > 255) throw new IOException("bad target");
            byte[] nonce = new byte[16];
            new SecureRandom().nextBytes(nonce);
            ByteBuffer body = ByteBuffer.allocate(8 + 16 + 1 + host.length + 2);
            body.putLong(System.currentTimeMillis() / 1000L).put(nonce).put((byte) host.length).put(host).putShort((short) targetPort);
            byte[] b = body.array();

            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update(MAGIC); mac.update(b); mac.update("talksy-proxy-v1".getBytes(StandardCharsets.US_ASCII));
            byte[] tag = mac.doFinal();

            OutputStream out = socket.getOutputStream();
            byte[] pkt = new byte[4 + b.length + 32];
            System.arraycopy(MAGIC, 0, pkt, 0, 4);
            System.arraycopy(b, 0, pkt, 4, b.length);
            System.arraycopy(tag, 0, pkt, 4 + b.length, 32);
            out.write(pkt);
            out.flush();

            InputStream in = socket.getInputStream();
            int status = in.read();
            if (status != 0x01) throw new IOException(status < 0 ? "Talksy-proxy: отказ (неверный секрет или адрес не разрешён)" : "Talksy-proxy: сервер недоступен через прокси");
            socket.setSoTimeout(0);
            return new Tunnel(socket, in, out);
        } catch (IOException e) {
            try { socket.close(); } catch (IOException ignored) {}
            throw e;
        } catch (Exception e) {
            try { socket.close(); } catch (IOException ignored) {}
            throw new IOException("Talksy-proxy: " + e.getMessage(), e);
        }
    }

    public static boolean test(String proxyHost, int proxyPort, String secret, String targetHost, int targetPort) {
        try {
            Tunnel t = connect(proxyHost, proxyPort, secret, targetHost, targetPort);
            t.close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
