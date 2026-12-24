package com.talksy.messenger.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;

import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.MediaCache;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Анимированные кастомные эмодзи (GIF, анимированный WebP, APNG).
 * Работает с Android 9+ (AnimatedImageDrawable). На более старых версиях остаётся первый кадр.
 * Одновременно играет не больше MAX_ACTIVE анимаций; при уходе вида с экрана анимация останавливается.
 */
public final class EmojiAnim {
    private EmojiAnim() {}

    public static final int MAX_ACTIVE = 28;
    private static final Executor POOL = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<Long, Boolean> KNOWN = new HashMap<>();
    private static final WeakHashMap<TextView, Group> GROUPS = new WeakHashMap<>();
    private static int active;

    /** Определяем по заголовку файла: GIF, WebP с блоком ANIM, PNG с acTL. */
    public static boolean isAnimatedFile(File f) {
        byte[] b = new byte[600];
        int n;
        try (FileInputStream in = new FileInputStream(f)) { n = in.read(b); } catch (Exception e) { return false; }
        return isAnimatedBytes(b, n);
    }

    public static boolean isAnimatedBytes(byte[] b, int n) {
        if (n < 12) return false;
        if (b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8') return true;
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return has(b, n, "ANIM");
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return has(b, n, "acTL");
        return false;
    }

    private static boolean has(byte[] b, int n, String s) {
        for (int i = 0; i + 4 <= n; i++) if (b[i] == s.charAt(0) && b[i + 1] == s.charAt(1) && b[i + 2] == s.charAt(2) && b[i + 3] == s.charAt(3)) return true;
        return false;
    }

    /** Группа анимаций одного TextView: пересоздаётся при каждой привязке текста. */
    private static final class Group implements View.OnAttachStateChangeListener {
        final TextView tv;
        final List<Anim> list = new ArrayList<>();
        Group(TextView tv) { this.tv = tv; tv.addOnAttachStateChangeListener(this); }
        void clear() { for (Anim a : list) a.release(); list.clear(); }
        @Override public void onViewAttachedToWindow(View v) { for (Anim a : list) a.resume(); }
        @Override public void onViewDetachedFromWindow(View v) { for (Anim a : list) a.pause(); }
    }

    /** Вызывается перед расстановкой спанов: прежние анимации этого TextView останавливаются. */
    public static void resetFor(TextView tv) {
        Group g = GROUPS.get(tv);
        if (g != null) g.clear();
    }

    private static Group group(TextView tv) {
        Group g = GROUPS.get(tv);
        if (g == null) { g = new Group(tv); GROUPS.put(tv, g); }
        return g;
    }

    /** Попытка оживить эмодзи: скачивается файл (кэш), определяется формат, на главном потоке запускается анимация. */
    public static void start(Context ctx, final CustomEmoji.Holder h, final TextView tv, final String fullUrl) {
        if (Build.VERSION.SDK_INT < 28 || fullUrl == null) return;
        Boolean known = KNOWN.get(h.id);
        if (known != null && !known) return;
        final Context app = ctx.getApplicationContext();
        MediaCache.get(app, TrafficStats.CAT_PHOTO, fullUrl, (file, err) -> {
            if (file == null) return;
            POOL.execute(() -> {
                boolean anim = isAnimatedFile(file);
                synchronized (KNOWN) { KNOWN.put(h.id, anim); }
                if (!anim) return;
                final Drawable d = Api28.decode(file, h.size);
                if (d == null) return;
                MAIN.post(() -> {
                    if (active >= MAX_ACTIVE) return;
                    Anim a = new Anim(h, tv, d);
                    group(tv).list.add(a);
                    a.begin();
                });
            });
        });
    }

    /** Обёртка вокруг AnimatedImageDrawable: перерисовывает TextView на каждом кадре. */
    static final class Anim implements Drawable.Callback {
        final CustomEmoji.Holder h;
        final TextView tv;
        final Drawable d;
        boolean on;
        Anim(CustomEmoji.Holder h, TextView tv, Drawable d) { this.h = h; this.tv = tv; this.d = d; }

        void begin() {
            d.setCallback(this);
            h.anim = d;
            on = true;
            active++;
            Api28.start(d);
            tv.invalidate();
        }
        void pause() { if (on) { Api28.stop(d); } }
        void resume() { if (on) { Api28.start(d); tv.invalidate(); } }
        void release() {
            if (on) { on = false; active = Math.max(0, active - 1); Api28.stop(d); d.setCallback(null); if (h.anim == d) h.anim = null; }
        }
        @Override public void invalidateDrawable(Drawable who) { tv.invalidate(); }
        @Override public void scheduleDrawable(Drawable who, Runnable what, long when) { tv.postDelayed(what, Math.max(0, when - SystemClock.uptimeMillis())); }
        @Override public void unscheduleDrawable(Drawable who, Runnable what) { tv.removeCallbacks(what); }
    }

    /** Всё, что трогает API 28+, — здесь, чтобы старые версии не загружали эти классы. */
    private static final class Api28 {
        static Drawable decode(File f, int size) {
            try {
                return android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(f), (dec, info, src) -> {
                    int w = info.getSize().getWidth(), hh = info.getSize().getHeight();
                    int max = Math.max(w, hh), lim = Math.max(size * 2, 64);
                    if (max > lim) { float k = lim / (float) max; dec.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(hh * k))); }
                });
            } catch (Throwable t) { return null; }
        }
        static void start(Drawable d) {
            if (d instanceof android.graphics.drawable.AnimatedImageDrawable) {
                android.graphics.drawable.AnimatedImageDrawable a = (android.graphics.drawable.AnimatedImageDrawable) d;
                a.setRepeatCount(android.graphics.drawable.AnimatedImageDrawable.REPEAT_INFINITE);
                a.start();
            }
        }
        static void stop(Drawable d) {
            if (d instanceof android.graphics.drawable.AnimatedImageDrawable) ((android.graphics.drawable.AnimatedImageDrawable) d).stop();
        }
    }
}
