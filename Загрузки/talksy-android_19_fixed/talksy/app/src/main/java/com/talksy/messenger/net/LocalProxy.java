package com.talksy.messenger.net;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Локальный мост 127.0.0.1: понимает HTTP CONNECT от HttpURLConnection и пробрасывает соединение в Talksy Proxy.
 * TLS остаётся между приложением и сервером Talksy — мост и прокси видят только шифртекст.
 * Слушает только loopback.
 */
final class LocalProxy {
    private LocalProxy() {}

    private static ServerSocket server;
    private static String curKey = "";
    private static final ExecutorService POOL = Executors.newCachedThreadPool();

    static synchronized int ensure(String host, int port, String secret) throws IOException {
        String key = host + ":" + port + ":" + secret;
        if (server != null && !server.isClosed() && key.equals(curKey)) return server.getLocalPort();
        if (server != null) try { server.close(); } catch (IOException ignored) {}
        final ServerSocket ss = new ServerSocket(0, 64, InetAddress.getByAddress(new byte[]{127, 0, 0, 1}));
        server = ss; curKey = key;
        final String h = host, s = secret; final int p = port;
        Thread t = new Thread(() -> {
            while (!ss.isClosed()) {
                try {
                    final Socket c = ss.accept();
                    POOL.execute(() -> serve(c, h, p, s));
                } catch (IOException e) { break; }
            }
        }, "talksy-localproxy");
        t.setDaemon(true);
        t.start();
        return ss.getLocalPort();
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') break;
            if (c != '\r') sb.append((char) c);
            if (sb.length() > 4096) throw new IOException("line too long");
        }
        if (c < 0 && sb.length() == 0) throw new IOException("eof");
        return sb.toString();
    }

    private static void serve(Socket client, String ph, int pp, String secret) {
        TalksyProxyClient.Tunnel tun = null;
        try {
            client.setTcpNoDelay(true);
            client.setSoTimeout(15000);
            InputStream cin = client.getInputStream();
            OutputStream cout = client.getOutputStream();
            String first = readLine(cin);
            while (!readLine(cin).isEmpty()) { /* заголовки CONNECT не нужны */ }
            String[] parts = first.split(" ");
            if (parts.length < 2 || !"CONNECT".equalsIgnoreCase(parts[0])) {
                cout.write("HTTP/1.1 405 Method Not Allowed\r\nContent-Length: 0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                client.close();
                return;
            }
            String target = parts[1];
            int idx = target.lastIndexOf(':');
            String th = idx > 0 ? target.substring(0, idx) : target;
            int tp = idx > 0 ? Integer.parseInt(target.substring(idx + 1)) : 443;
            try {
                tun = TalksyProxyClient.connect(ph, pp, secret, th, tp);
            } catch (IOException e) {
                cout.write("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                client.close();
                return;
            }
            cout.write("HTTP/1.1 200 Connection established\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            cout.flush();
            client.setSoTimeout(0);
            final TalksyProxyClient.Tunnel t = tun;
            POOL.execute(() -> pipe(cin, t.out, client, t));
            pipe(t.in, cout, client, t);
        } catch (Exception e) {
            try { client.close(); } catch (IOException ignored) {}
            if (tun != null) tun.close();
        }
    }

    private static void pipe(InputStream in, OutputStream out, Socket client, TalksyProxyClient.Tunnel t) {
        byte[] buf = new byte[32768];
        try {
            int n;
            while ((n = in.read(buf)) >= 0) { out.write(buf, 0, n); out.flush(); }
        } catch (IOException ignored) {
        } finally {
            try { client.close(); } catch (IOException ignored) {}
            t.close();
        }
    }
}
