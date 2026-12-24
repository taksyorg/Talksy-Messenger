package com.talksy.messenger;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import com.talksy.messenger.data.Prefs;

public class TalksyApp extends Application {
    private static android.content.Context sAppContext;

    public static android.content.Context appContext() { return sAppContext; }

    @Override
    public void onCreate() {
        super.onCreate();
        sAppContext = getApplicationContext();
        installCrashLogger();
        com.talksy.messenger.data.SecretChats.bootstrap(this);
        com.talksy.messenger.data.TrafficStats.init(this);
        com.talksy.messenger.net.MediaCache.init(this);
        com.talksy.messenger.net.MediaCache.trimAsync(this);
        startBackgroundSync();
        boolean dark = new Prefs(this).getBool(Prefs.KEY_DARK_THEME, true);
        AppCompatDelegate.setDefaultNightMode(
                dark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
    }

    /** Пишет трассу последнего вылета в файлы приложения (files/last_crash.txt) — по ней видно точную причину. */
    private void installCrashLogger() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                String rep = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(new java.util.Date())
                        + "  thread=" + t.getName() + "  sdk=" + android.os.Build.VERSION.SDK_INT + "  " + android.os.Build.MODEL + "\n" + sw;
                java.io.File f = new java.io.File(getFilesDir(), "last_crash.txt");
                try (java.io.FileWriter w = new java.io.FileWriter(f, false)) { w.write(rep); }
            } catch (Throwable ignored) { }
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    /** Текст последнего вылета или null. */
    public static String lastCrash(android.content.Context c) {
        try {
            java.io.File f = new java.io.File(c.getFilesDir(), "last_crash.txt");
            if (!f.exists()) return null;
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
                byte[] buf = new byte[4096]; int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            }
            return bo.toString("UTF-8");
        } catch (Throwable t) { return null; }
    }

    private void startBackgroundSync() {
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        final com.talksy.messenger.sync.ConnectionMonitor monitor = new com.talksy.messenger.sync.ConnectionMonitor(this);
        monitor.start(has -> h.post(() -> {
            if (!has) return;
            com.talksy.messenger.sync.LegacyOutbox.get(this).flush();
            com.talksy.messenger.sync.LegacySync.get(this).run(true);
        }));
        h.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    com.talksy.messenger.sync.LegacyOutbox.get(TalksyApp.this).flush();
                    com.talksy.messenger.sync.LegacySync.get(TalksyApp.this).run();
                } catch (Throwable ignored) {}
                h.postDelayed(this, 30_000);
            }
        }, 3_000);
    }
}
