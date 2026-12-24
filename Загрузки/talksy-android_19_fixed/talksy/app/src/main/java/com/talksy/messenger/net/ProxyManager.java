package com.talksy.messenger.net;

import android.content.Context;

import com.talksy.messenger.data.Prefs;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;

public class ProxyManager {

    public static final String MODE_OFF = "off";
    public static final String MODE_SOCKS5 = "socks5";
    public static final String MODE_CUSTOM = "custom";

    private final Prefs prefs;

    public ProxyManager(Context ctx) {
        this.prefs = new Prefs(ctx);
    }

    public String getMode() {
        return prefs.get(Prefs.KEY_PROXY_MODE, MODE_OFF);
    }

    public void save(String mode, String host, int port, String user, String pass, String secret) {
        prefs.put(Prefs.KEY_PROXY_MODE, mode);
        prefs.put(Prefs.KEY_PROXY_HOST, host);
        prefs.put(Prefs.KEY_PROXY_PORT, String.valueOf(port));
        prefs.put(Prefs.KEY_PROXY_USER, user == null ? "" : user);
        prefs.put(Prefs.KEY_PROXY_PASS, pass == null ? "" : pass);
        prefs.put(Prefs.KEY_PROXY_SECRET, secret == null ? "" : secret);
    }

    public String getHost() { return prefs.get(Prefs.KEY_PROXY_HOST, ""); }
    public int getPort() {
        try { return Integer.parseInt(prefs.get(Prefs.KEY_PROXY_PORT, "0")); }
        catch (NumberFormatException e) { return 0; }
    }
    public String getUser() { return prefs.get(Prefs.KEY_PROXY_USER, ""); }
    public String getPass() { return prefs.get(Prefs.KEY_PROXY_PASS, ""); }
    public String getSecret() { return prefs.get(Prefs.KEY_PROXY_SECRET, ""); }

    /** Только HTTPS: у http:// трафик открытый, и прокси смог бы его прочитать — в таком случае прокси не используется. */
    public boolean baseUrlIsHttps() {
        return prefs.get(Prefs.KEY_API_BASE_URL, com.talksy.messenger.BuildConfig.DEFAULT_BASE_URL).trim().toLowerCase().startsWith("https://");
    }

    private String[] baseHostPort() {
        try {
            java.net.URL u = new java.net.URL(prefs.get(Prefs.KEY_API_BASE_URL, com.talksy.messenger.BuildConfig.DEFAULT_BASE_URL).trim());
            return new String[]{u.getHost(), String.valueOf(u.getPort() > 0 ? u.getPort() : 443)};
        } catch (Exception e) { return new String[]{"", "443"}; }
    }

    private static boolean authSet;
    private void ensureSocksAuth() {
        if (authSet) return;
        authSet = true;
        final ProxyManager self = this;
        java.net.Authenticator.setDefault(new java.net.Authenticator() {
            @Override protected java.net.PasswordAuthentication getPasswordAuthentication() {
                if (getRequestorType() == RequestorType.PROXY && !self.getUser().isEmpty() && MODE_SOCKS5.equals(self.getMode()))
                    return new java.net.PasswordAuthentication(self.getUser(), self.getPass().toCharArray());
                return null;
            }
        });
    }

    public Proxy getJavaProxyOrNull() {
        String mode = getMode();
        String host = getHost();
        int port = getPort();
        if (host.isEmpty() || port <= 0) return null;
        if (MODE_OFF.equals(mode) || !baseUrlIsHttps()) return null;
        if (MODE_SOCKS5.equals(mode)) {
            ensureSocksAuth();
            return new Proxy(Proxy.Type.SOCKS, new InetSocketAddress(host, port));
        }
        if (MODE_CUSTOM.equals(mode)) {
            String secret = getSecret();
            if (secret.isEmpty()) return null;
            try {
                int lp = LocalProxy.ensure(host, port, secret);
                return new Proxy(Proxy.Type.HTTP, new InetSocketAddress("127.0.0.1", lp));
            } catch (Exception e) { return null; }
        }
        return null;
    }

    public boolean testConnection() {
        String mode = getMode();
        String host = getHost();
        int port = getPort();
        if (host.isEmpty() || port <= 0) return false;

        if (MODE_SOCKS5.equals(mode)) {
            ensureSocksAuth();
            try (Socket s = new Socket(new Proxy(Proxy.Type.SOCKS, new InetSocketAddress(host, port)))) {
                s.connect(new InetSocketAddress("example.com", 443), 8000);
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        if (MODE_CUSTOM.equals(mode)) {
            String secret = getSecret();
            if (secret.isEmpty()) return false;
            String[] t = baseHostPort();
            return !t[0].isEmpty() && TalksyProxyClient.test(host, port, secret, t[0], Integer.parseInt(t[1]));
        }

        return false;
    }

    /** Ссылка для передачи другу: talksy://proxy?server=…&port=…&secret=… */
    public String shareLink() {
        try {
            return "talksy://proxy?server=" + java.net.URLEncoder.encode(getHost(), "UTF-8") + "&port=" + getPort()
                    + "&secret=" + java.net.URLEncoder.encode(getSecret(), "UTF-8");
        } catch (Exception e) { return ""; }
    }

    /** Результат разбора ссылки прокси. */
    public static class Parsed { public String mode, host, user = "", pass = "", secret = ""; public int port; }

    /** Принимает socks5://[user:pass@]host:port, tg-стиль https://t.me/socks?server=&port=&user=&pass= и talksy://proxy?server|host=&port=&secret=. */
    public static Parsed parseLinkFull(String link) {
        try {
            if (link == null) return null;
            android.net.Uri u = android.net.Uri.parse(link.trim());
            String sch = u.getScheme() == null ? "" : u.getScheme().toLowerCase();
            Parsed p = new Parsed();
            if ("socks5".equals(sch) || "socks".equals(sch)) {
                p.mode = MODE_SOCKS5; p.host = u.getHost(); p.port = u.getPort() > 0 ? u.getPort() : 1080;
                String ui = u.getUserInfo();
                if (ui != null) { int i = ui.indexOf(':'); p.user = i < 0 ? ui : ui.substring(0, i); p.pass = i < 0 ? "" : ui.substring(i + 1); }
            } else if ("talksy".equals(sch)) {
                p.mode = MODE_CUSTOM;
                p.host = u.getQueryParameter("server") != null ? u.getQueryParameter("server") : u.getQueryParameter("host");
                String po = u.getQueryParameter("port"); p.port = po == null ? 0 : Integer.parseInt(po);
                p.secret = u.getQueryParameter("secret") == null ? "" : u.getQueryParameter("secret");
            } else if ("tg".equals(sch) || "https".equals(sch) || "http".equals(sch)) {
                p.mode = MODE_SOCKS5; p.host = u.getQueryParameter("server");
                String po = u.getQueryParameter("port"); p.port = po == null ? 0 : Integer.parseInt(po);
                if (u.getQueryParameter("user") != null) p.user = u.getQueryParameter("user");
                if (u.getQueryParameter("pass") != null) p.pass = u.getQueryParameter("pass");
            } else return null;
            return (p.host == null || p.host.isEmpty() || p.port <= 0 || p.port > 65535) ? null : p;
        } catch (Exception e) { return null; }
    }

    /** Ссылка для передачи: socks5://[user:pass@]host:port или talksy://proxy?server=…&port=…&secret=… (тот же формат, что и shareLink). */
    public static String buildLink(String mode, String host, int port, String user, String pass, String secret) {
        try {
            if (MODE_CUSTOM.equals(mode)) {
                return "talksy://proxy?server=" + java.net.URLEncoder.encode(host, "UTF-8") + "&port=" + port
                        + "&secret=" + java.net.URLEncoder.encode(secret == null ? "" : secret, "UTF-8");
            }
            String ui = (user == null || user.isEmpty()) ? "" : android.net.Uri.encode(user) + (pass == null || pass.isEmpty() ? "" : ":" + android.net.Uri.encode(pass)) + "@";
            return "socks5://" + ui + host + ":" + port;
        } catch (Exception e) { return ""; }
    }

    /** Разбор ссылки talksy://proxy?…; возвращает {host, port, secret} или null. */
    public static String[] parseLink(String link) {
        try {
            if (link == null) return null;
            android.net.Uri u = android.net.Uri.parse(link.trim());
            if (!"talksy".equals(u.getScheme()) || !"proxy".equals(u.getHost())) return null;
            String h = u.getQueryParameter("server"), p = u.getQueryParameter("port"), sec = u.getQueryParameter("secret");
            if (h == null || p == null || sec == null || h.isEmpty() || sec.isEmpty()) return null;
            Integer.parseInt(p);
            return new String[]{h, p, sec};
        } catch (Exception e) { return null; }
    }
}
