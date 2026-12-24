package com.talksy.messenger.extra;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/** Снегопад поверх экранов: сугробы внизу, тап по снежинке — очко. Включается в «Снег и игры». */
public final class Snow {
    private Snow() {}

    private static final String TAG = "x_snow_view";
    public static final String[] LEVELS = {"Снежок", "Снежный ком", "Снеговик", "Снеговик в шарфе", "Снеговик в шляпе", "Дед Мороз"};
    public static final int[] LEVEL_AT = {0, 10, 40, 100, 250, 600};

    private static final Set<String> SKIP = new HashSet<>(Arrays.asList(
            "LockActivity", "CallActivity", "GroupCallActivity", "StoryViewerActivity", "FullscreenImageActivity",
            "StoryCameraActivity", "MediaEditorActivity", "SnowGameActivity"));

    private static float[] drift;

    public static int level(int caught) {
        int l = 0;
        for (int i = 0; i < LEVEL_AT.length; i++) if (caught >= LEVEL_AT[i]) l = i;
        return l;
    }

    public static boolean enabled(Context c) { return XPrefs.getBool(c, "snow", true); }

    public static void addCaught(Context c, int n) {
        if (n <= 0) return;
        int before = level(XPrefs.getInt(c, "snow_caught", 0));
        XPrefs.putInt(c, "snow_caught", XPrefs.getInt(c, "snow_caught", 0) + n);
        int after = level(XPrefs.getInt(c, "snow_caught", 0));
        if (after > before) Toast.makeText(c.getApplicationContext(), "❄️ Новое звание: " + LEVELS[after], Toast.LENGTH_SHORT).show();
        XAch.check(c);
    }

    public static void attach(Activity a) {
        if (!enabled(a) || SKIP.contains(a.getClass().getSimpleName())) return;
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null || content.findViewWithTag(TAG) != null) return;
        SnowView v = new SnowView(a);
        v.setTag(TAG);
        content.addView(v, new FrameLayout.LayoutParams(-1, -1));
    }

    public static void detach(Activity a) {
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null) return;
        View v = content.findViewWithTag(TAG);
        if (v != null) content.removeView(v);
    }

    /** Вызывается из BaseActivity на каждое касание; ничего не перехватывает. */
    public static void touch(Activity a, MotionEvent ev) {
        if (ev.getActionMasked() != MotionEvent.ACTION_DOWN) return;
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null) return;
        View v = content.findViewWithTag(TAG);
        if (!(v instanceof SnowView)) return;
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        ((SnowView) v).tap(ev.getRawX() - loc[0], ev.getRawY() - loc[1]);
    }

    private static final class SnowView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Random rnd = new Random();
        private final int n;
        private final float[] x, y, r, v, ph, al;
        private final float[] sx = new float[48], sy = new float[48], svx = new float[48], svy = new float[48];
        private final int[] sl = new int[48];
        private final boolean dark, useDrift, canCatch;
        private final float d;
        private boolean inited;
        private long last;
        private float t;

        SnowView(Context c) {
            super(c);
            d = c.getResources().getDisplayMetrics().density;
            String dens = XPrefs.getStr(c, "snow_d", "mid");
            n = "low".equals(dens) ? 30 : "high".equals(dens) ? 110 : 60;
            x = new float[n]; y = new float[n]; r = new float[n]; v = new float[n]; ph = new float[n]; al = new float[n];
            dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            useDrift = XPrefs.getBool(c, "snow_drift", true);
            canCatch = XPrefs.getBool(c, "snow_catch", true);
            setWillNotDraw(false);
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            if (!inited && w > 0) {
                inited = true;
                for (int i = 0; i < n; i++) respawn(i, true, w, h);
            }
            int len = (int) (w / (6 * d)) + 2;
            if (drift == null || drift.length != len) drift = new float[len];
        }

        private void respawn(int i, boolean anywhere, int w, int h) {
            x[i] = rnd.nextFloat() * w;
            y[i] = anywhere ? rnd.nextFloat() * h : -5 * d;
            r[i] = 1f + rnd.nextFloat() * 2.6f;
            v[i] = 0.35f + rnd.nextFloat() * 0.9f;
            ph[i] = rnd.nextFloat() * 6.28f;
            al[i] = 0.45f + rnd.nextFloat() * 0.5f;
        }

        void tap(float px, float py) {
            if (!canCatch && !useDrift) return;
            int w = getWidth(), h = getHeight();
            int hit = 0;
            if (canCatch) {
                for (int i = 0; i < n; i++) {
                    if (Math.hypot(x[i] - px, y[i] - py) < (24 + r[i]) * d) {
                        respawn(i, false, w, h);
                        hit++;
                        for (int k = 0; k < sx.length; k++) {
                            if (sl[k] > 0) continue;
                            sx[k] = px; sy[k] = py; svx[k] = (rnd.nextFloat() - .5f) * 4 * d; svy[k] = (rnd.nextFloat() - .5f) * 4 * d; sl[k] = 14;
                            break;
                        }
                    }
                }
            }
            if (hit > 0) addCaught(getContext(), hit);
            if (useDrift && drift != null && py > h - 40 * d) {
                int i = Math.round(px / (6 * d));
                for (int k = -6; k <= 6; k++) if (i + k >= 0 && i + k < drift.length) drift[i + k] *= 0.3f;
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            long now = SystemClock.uptimeMillis();
            float dt = last == 0 ? 1f : Math.min((now - last) / 16.67f, 3f);
            last = now;
            t += 0.012f * dt;
            int w = getWidth(), h = getHeight();
            float step = 6 * d;
            p.setStyle(Paint.Style.FILL);
            p.setColor(dark ? 0xFFFFFFFF : 0xFF8FB4E8);
            for (int i = 0; i < n; i++) {
                y[i] += v[i] * d * dt;
                x[i] += (float) Math.sin(t + ph[i]) * 0.35f * d * dt;
                if (y[i] > h + 5 * d) {
                    if (useDrift && drift != null) {
                        int k = Math.max(0, Math.min(drift.length - 1, (int) (x[i] / step)));
                        drift[k] = Math.min(drift[k] + 1.6f, 34f);
                    }
                    respawn(i, false, w, h);
                }
                p.setAlpha((int) (al[i] * 255));
                canvas.drawCircle(x[i], y[i], r[i] * d, p);
            }
            if (useDrift && drift != null && drift.length > 2) {
                for (int k = 1; k < drift.length - 1; k++) {
                    float a = (drift[k - 1] + drift[k + 1]) / 2f;
                    drift[k] += (a - drift[k]) * 0.02f * dt;
                }
                path.reset();
                path.moveTo(0, h);
                for (int k = 0; k < drift.length; k++) path.lineTo(k * step, h - drift[k] * 0.55f * d - 2 * d);
                path.lineTo(w, h);
                path.close();
                p.setColor(dark ? 0xFFF2F7FF : 0xFFDBE8FA);
                p.setAlpha(255);
                canvas.drawPath(path, p);
            }
            p.setColor(0xFFFFFFFF);
            for (int k = 0; k < sx.length; k++) {
                if (sl[k] <= 0) continue;
                sl[k]--;
                sx[k] += svx[k]; sy[k] += svy[k];
                p.setAlpha(Math.max(0, sl[k] * 255 / 14));
                canvas.drawCircle(sx[k], sy[k], 1.6f * d, p);
            }
            postInvalidateOnAnimation();
        }
    }
}
