package com.talksy.messenger.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.view.View;

import com.talksy.messenger.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Обои чатов. id хранится строкой: default | custom | один из готовых (indigo, sunset…) |
 * "c:RRGGBB" (цвет) | "g:RRGGBB:RRGGBB" (градиент). Параметры: размытие, движение, узор и его яркость.
 */
public class ChatWallpaper {

    public static final String DEFAULT = "default";
    public static final String CUSTOM = "custom";
    public static final String CUSTOM_TMP = "custom_tmp";     // выбранное фото до нажатия «Установить»
    public static final String CUSTOM_FILE_NAME = "chat_wallpaper.jpg";
    private static final String TMP_FILE_NAME = "chat_wallpaper_tmp.jpg";

    public static final String K_BLUR = "wp_blur", K_MOTION = "wp_motion", K_PATTERN = "wp_pattern", K_INTENSITY = "wp_intensity";

    /** Готовые градиенты и цвета для сетки выбора. */
    public static final String[] GRADIENTS = {
            "g:FF9A8B:FF6A88", "g:F6D365:FDA085", "g:84FAB0:8FD3F4", "g:A18CD1:FBC2EB", "g:5EE7DF:B490CA", "g:667EEA:764BA2",
            "g:0F2027:2C5364", "g:232526:414345", "g:FF512F:DD2476", "g:11998E:38EF7D", "g:2193B0:6DD5ED", "g:DA4453:89216B"};
    public static final String[] COLORS = {
            "c:C8E6C9", "c:DCEDC8", "c:FFF9C4", "c:FFE0B2", "c:FFCCBC", "c:F8BBD0", "c:E1BEE7", "c:D1C4E9",
            "c:C5CAE9", "c:BBDEFB", "c:B3E5FC", "c:B2EBF2", "c:B2DFDB", "c:CFD8DC", "c:263238", "c:1B1B2F"};
    public static final String[] PRESETS = {"indigo", "sunset", "ocean", "forest", "rose", "midnight"};

    public static File customFile(Context ctx) { return new File(ctx.getFilesDir(), CUSTOM_FILE_NAME); }
    public static File tmpFile(Context ctx) { return new File(ctx.getFilesDir(), TMP_FILE_NAME); }

    public static int drawableFor(String presetId) {
        if (presetId == null) return 0;
        switch (presetId) {
            case "indigo": return R.drawable.wallpaper_indigo;
            case "sunset": return R.drawable.wallpaper_sunset;
            case "ocean": return R.drawable.wallpaper_ocean;
            case "forest": return R.drawable.wallpaper_forest;
            case "rose": return R.drawable.wallpaper_rose;
            case "midnight": return R.drawable.wallpaper_midnight;
            default: return 0;
        }
    }

    public static String labelFor(Context ctx, String presetId) {
        if (presetId == null || DEFAULT.equals(presetId)) return ctx.getString(R.string.wallpaper_default);
        if (CUSTOM.equals(presetId)) return ctx.getString(R.string.wallpaper_custom);
        if (presetId.startsWith("c:")) return com.talksy.messenger.data.Str.t(R.string.wpx_color);
        if (presetId.startsWith("g:")) return com.talksy.messenger.data.Str.t(R.string.wpx_gradient);
        switch (presetId) {
            case "indigo": return ctx.getString(R.string.wallpaper_indigo);
            case "sunset": return ctx.getString(R.string.wallpaper_sunset);
            case "ocean": return ctx.getString(R.string.wallpaper_ocean);
            case "forest": return ctx.getString(R.string.wallpaper_forest);
            case "rose": return ctx.getString(R.string.wallpaper_rose);
            case "midnight": return ctx.getString(R.string.wallpaper_midnight);
            default: return ctx.getString(R.string.wallpaper_default);
        }
    }

    public static final class Config {
        public String id = DEFAULT;
        public boolean blur, motion, pattern;
        public int intensity = 40;
    }

    public static Config load(Context ctx) {
        Prefs p = new Prefs(ctx);
        Config c = new Config();
        c.id = p.get(Prefs.KEY_CHAT_WALLPAPER, DEFAULT);
        c.blur = p.getBool(K_BLUR, false);
        c.motion = p.getBool(K_MOTION, false);
        c.pattern = p.getBool(K_PATTERN, false);
        try { c.intensity = Integer.parseInt(p.get(K_INTENSITY, "40")); } catch (Exception ignored) { }
        return c;
    }

    public static void save(Context ctx, Config c) {
        Prefs p = new Prefs(ctx);
        p.put(Prefs.KEY_CHAT_WALLPAPER, c.id);
        p.putBool(K_BLUR, c.blur);
        p.putBool(K_MOTION, c.motion);
        p.putBool(K_PATTERN, c.pattern);
        p.put(K_INTENSITY, String.valueOf(c.intensity));
    }

    private static int parseHex(String h, int def) {
        try { return Color.parseColor("#" + h); } catch (Exception e) { return def; }
    }

    private static boolean isDark(int color) {
        return (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) < 140;
    }

    /** Собирает Drawable по настройкам; null — значит «по умолчанию» (цвет темы). */
    public static WallpaperDrawable build(Context ctx, Config cfg) {
        String id = cfg.id;
        WallpaperDrawable d = null;
        if (CUSTOM.equals(id) || CUSTOM_TMP.equals(id)) {
            File f = CUSTOM_TMP.equals(id) ? tmpFile(ctx) : customFile(ctx);
            Bitmap bmp = f.exists() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
            if (bmp != null) d = new WallpaperDrawable(ctx, bmp, null, true);
        } else if (id != null && id.startsWith("c:")) {
            int col = parseHex(id.substring(2), 0xFF263238);
            d = new WallpaperDrawable(ctx, null, new android.graphics.drawable.ColorDrawable(col), isDark(col));
        } else if (id != null && id.startsWith("g:")) {
            String[] p = id.split(":");
            if (p.length == 3) {
                int a = parseHex(p[1], 0xFF6366F1), b = parseHex(p[2], 0xFF312E81);
                GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{a, b});
                d = new WallpaperDrawable(ctx, null, g, isDark(a) && isDark(b) || (isDark(a) != isDark(b) && isDark(b)));
            }
        } else {
            int res = drawableFor(id);
            if (res != 0) {
                Drawable base = ctx.getResources().getDrawable(res, ctx.getTheme()).mutate();
                d = new WallpaperDrawable(ctx, null, base, true);
            }
        }
        if (d == null) return null;
        return d.setBlur(cfg.blur).setMotion(cfg.motion).setPattern(cfg.pattern).setIntensity(cfg.intensity);
    }

    /** Применяет сохранённые обои к корню чата (и включает «движение», если оно выбрано). */
    public static void apply(View chatRoot, String presetId) {
        Context ctx = chatRoot.getContext();
        Config cfg = load(ctx);
        cfg.id = presetId == null ? cfg.id : presetId;
        WallpaperDrawable d = build(ctx, cfg);
        detachMotion(chatRoot);
        if (d == null) { chatRoot.setBackgroundResource(R.color.bg); return; }
        chatRoot.setBackground(d);
        if (cfg.motion) attachMotion(chatRoot, d);
    }

    /** Подписка на наклон телефона на время, пока вид на экране. */
    private static final java.util.WeakHashMap<View, Runnable> MOTION = new java.util.WeakHashMap<>();

    public static void detachMotion(View v) {
        Runnable r = MOTION.remove(v);
        if (r != null) r.run();
    }

    public static void attachMotion(final View v, final WallpaperDrawable d) {
        detachMotion(v);
        final SensorManager sm = (SensorManager) v.getContext().getSystemService(Context.SENSOR_SERVICE);
        final Sensor acc = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (acc == null) return;
        final SensorEventListener l = new SensorEventListener() {
            float fx, fy;
            @Override public void onSensorChanged(SensorEvent e) {
                fx += (e.values[0] - fx) * 0.12f;   // сглаживание
                fy += (e.values[1] - fy) * 0.12f;
                d.setTilt(-fx / 5f, (fy - 6.5f) / 4f);
            }
            @Override public void onAccuracyChanged(Sensor s, int a) { }
        };
        View.OnAttachStateChangeListener st = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View x) { sm.registerListener(l, acc, SensorManager.SENSOR_DELAY_UI); }
            @Override public void onViewDetachedFromWindow(View x) { sm.unregisterListener(l); }
        };
        v.addOnAttachStateChangeListener(st);
        MOTION.put(v, () -> { v.removeOnAttachStateChangeListener(st); sm.unregisterListener(l); });
        if (v.isAttachedToWindow()) st.onViewAttachedToWindow(v);
    }

    /** Сохраняет выбранное фото во временный файл (до 1080 px); true — получилось. */
    public static boolean saveTemp(Context ctx, Uri uri) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = ctx.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(is, null, bounds); }
            int sample = 1;
            while (bounds.outWidth / sample > 2160 || bounds.outHeight / sample > 2160) sample *= 2;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            Bitmap bmp;
            try (InputStream is = ctx.getContentResolver().openInputStream(uri)) { bmp = BitmapFactory.decodeStream(is, null, o); }
            if (bmp == null) return false;
            int max = Math.max(bmp.getWidth(), bmp.getHeight());
            if (max > 1080) { float k = 1080f / max; bmp = Bitmap.createScaledBitmap(bmp, Math.round(bmp.getWidth() * k), Math.round(bmp.getHeight() * k), true); }
            try (FileOutputStream fos = new FileOutputStream(tmpFile(ctx))) { bmp.compress(Bitmap.CompressFormat.JPEG, 87, fos); }
            return true;
        } catch (Exception e) { return false; }
    }

    /** «Установить»: временное фото становится постоянным. */
    public static void commitTmp(Context ctx) {
        File t = tmpFile(ctx), f = customFile(ctx);
        if (t.exists()) { if (f.exists()) f.delete(); t.renameTo(f); }
    }

    /** Ссылка для друзей: talksy://wallpaper?id=…&blur=1… Фото из галереи так передать нельзя. */
    public static String shareLink(Config c) {
        if (CUSTOM.equals(c.id) || CUSTOM_TMP.equals(c.id)) return null;
        return "talksy://wallpaper?id=" + Uri.encode(c.id) + "&blur=" + (c.blur ? 1 : 0) + "&motion=" + (c.motion ? 1 : 0)
                + "&pattern=" + (c.pattern ? 1 : 0) + "&intensity=" + c.intensity;
    }

    public static Config fromLink(Uri u) {
        Config c = new Config();
        String id = u.getQueryParameter("id");
        c.id = id == null ? DEFAULT : id;
        c.blur = "1".equals(u.getQueryParameter("blur"));
        c.motion = "1".equals(u.getQueryParameter("motion"));
        c.pattern = "1".equals(u.getQueryParameter("pattern"));
        try { c.intensity = Math.max(0, Math.min(100, Integer.parseInt(u.getQueryParameter("intensity")))); } catch (Exception ignored) { }
        boolean ok = DEFAULT.equals(c.id) || c.id.startsWith("c:") || c.id.startsWith("g:") || drawableFor(c.id) != 0;
        if (!ok) c.id = DEFAULT;
        return c;
    }
}
