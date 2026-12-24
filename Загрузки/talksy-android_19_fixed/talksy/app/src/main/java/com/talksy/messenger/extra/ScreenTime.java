package com.talksy.messenger.extra;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/** Считает, сколько времени приложение открыто на экране (как «Время в приложении» в веб-версии). */
public final class ScreenTime {
    private ScreenTime() {}

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static Context app;
    private static int active;
    private static String curDay = "";
    private static int curSec;

    private static final Runnable TICK = new Runnable() {
        @Override public void run() {
            if (active <= 0 || app == null) return;
            String d = XPrefs.today();
            if (!d.equals(curDay)) { flush(); curDay = d; curSec = XPrefs.getInt(app, "tm_" + d, 0); }
            curSec++;
            if (curSec % 10 == 0) flush();
            int goal = XPrefs.getInt(app, "x_goal", 0);
            if (goal > 0 && curSec >= goal * 60 && !d.equals(XPrefs.getStr(app, "goal_done", ""))) {
                XPrefs.putStr(app, "goal_done", d);
                Toast.makeText(app, "⏱ Дневной лимит времени в приложении достигнут", Toast.LENGTH_LONG).show();
            }
            H.postDelayed(this, 1000);
        }
    };

    private static void flush() {
        if (app != null && !curDay.isEmpty()) XPrefs.putInt(app, "tm_" + curDay, curSec);
    }

    public static void resume(Context c) {
        app = c.getApplicationContext();
        if (active++ == 0) {
            curDay = XPrefs.today();
            curSec = XPrefs.getInt(app, "tm_" + curDay, 0);
            H.removeCallbacks(TICK);
            H.postDelayed(TICK, 1000);
        }
    }

    public static void pause() {
        if (active > 0 && --active == 0) {
            H.removeCallbacks(TICK);
            flush();
        }
    }

    public static int seconds(Context c, String day) {
        if (day.equals(curDay) && app != null) return curSec;
        return XPrefs.getInt(c, "tm_" + day, 0);
    }
}
