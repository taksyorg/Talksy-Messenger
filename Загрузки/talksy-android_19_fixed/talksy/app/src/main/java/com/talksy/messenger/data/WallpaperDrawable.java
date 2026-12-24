package com.talksy.messenger.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Фон чата: картинка (по центру с обрезкой), градиент или цвет. Поверх — необязательные размытие (для картинок),
 * узор из значков с регулируемой яркостью и «движение» (лёгкий сдвиг картинки при наклоне телефона).
 */
public class WallpaperDrawable extends Drawable {
    private final Bitmap bitmap;       // исходная картинка или null
    private Bitmap blurred;            // уменьшенная копия для размытия
    private final Drawable base;       // градиент/цвет, если нет картинки
    private final boolean dark;        // тёмная ли основа (выбирает цвет узора)
    private boolean blur, motion, pattern;
    private int intensity = 40;        // 0..100
    private float ox, oy;              // -1..1, сдвиг от наклона
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint pat = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix m = new Matrix();
    private BitmapShader shader;
    private final Context ctx;

    public WallpaperDrawable(Context c, Bitmap bmp, Drawable base, boolean dark) {
        this.ctx = c.getApplicationContext();
        this.bitmap = bmp; this.base = base; this.dark = dark;
    }

    public WallpaperDrawable setBlur(boolean v) { blur = v && bitmap != null; invalidateSelf(); return this; }
    public WallpaperDrawable setMotion(boolean v) { motion = v; invalidateSelf(); return this; }
    public WallpaperDrawable setPattern(boolean v) { pattern = v; invalidateSelf(); return this; }
    public WallpaperDrawable setIntensity(int v) { intensity = Math.max(0, Math.min(100, v)); invalidateSelf(); return this; }
    public boolean hasImage() { return bitmap != null; }
    public boolean isMotion() { return motion; }

    public void setTilt(float x, float y) {
        float nx = Math.max(-1f, Math.min(1f, x)), ny = Math.max(-1f, Math.min(1f, y));
        if (Math.abs(nx - ox) < 0.012f && Math.abs(ny - oy) < 0.012f) return;
        ox = nx; oy = ny;
        invalidateSelf();
    }

    @Override public void draw(Canvas c) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        if (bitmap != null) {
            Bitmap src = blur ? blurred() : bitmap;
            float s = Math.max(b.width() / (float) src.getWidth(), b.height() / (float) src.getHeight()) * (motion ? 1.14f : 1f);
            float dx = b.left + (b.width() - src.getWidth() * s) / 2f + (motion ? ox * b.width() * 0.06f : 0f);
            float dy = b.top + (b.height() - src.getHeight() * s) / 2f + (motion ? oy * b.height() * 0.04f : 0f);
            m.reset(); m.postScale(s, s); m.postTranslate(dx, dy);
            c.save(); c.clipRect(b);
            c.drawBitmap(src, m, paint);
            c.restore();
        } else if (base != null) {
            base.setBounds(b);
            base.draw(c);
        }
        if (pattern && intensity > 0) {
            if (shader == null) { shader = new BitmapShader(tile(dark), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT); pat.setShader(shader); }
            pat.setAlpha((int) (intensity * 2.2f));
            c.save();
            c.translate(motion ? ox * -14 : 0, motion ? oy * -14 : 0);
            c.drawRect(b.left - 20, b.top - 20, b.right + 20, b.bottom + 20, pat);
            c.restore();
        }
    }

    private Bitmap blurred() {
        if (blurred == null) {
            int w = Math.max(8, bitmap.getWidth() / 18), h = Math.max(8, bitmap.getHeight() / 18);
            Bitmap small = Bitmap.createScaledBitmap(bitmap, w, h, true);
            // два прохода уменьшения/увеличения дают мягкое размытие без RenderScript
            Bitmap tiny = Bitmap.createScaledBitmap(small, Math.max(4, w / 2), Math.max(4, h / 2), true);
            blurred = Bitmap.createScaledBitmap(tiny, w, h, true);
        }
        return blurred;
    }

    private static Bitmap TILE_DARK, TILE_LIGHT;

    /** Плитка узора: набор простых значков, разбросанных и повёрнутых; цвет — белый на тёмном, чёрный на светлом. */
    private static synchronized Bitmap tile(boolean darkBase) {
        Bitmap t = darkBase ? TILE_DARK : TILE_LIGHT;
        if (t != null) return t;
        int sz = 420;
        t = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(t);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(darkBase ? 0xFFFFFFFF : 0xFF000000);
        p.setTextAlign(Paint.Align.CENTER);
        String[] g = {"✦", "✿", "☁", "♡", "☾", "⚡", "★", "○", "✧", "♪", "☘", "❖"};
        java.util.Random r = new java.util.Random(7);
        int cols = 5;
        float cell = sz / (float) cols;
        for (int i = 0; i < cols; i++) for (int j = 0; j < cols; j++) {
            float x = i * cell + cell / 2f + (r.nextFloat() - 0.5f) * cell * 0.5f;
            float y = j * cell + cell / 2f + (r.nextFloat() - 0.5f) * cell * 0.5f;
            p.setTextSize(cell * (0.34f + r.nextFloat() * 0.22f));
            c.save();
            c.rotate((r.nextFloat() - 0.5f) * 70f, x, y);
            c.drawText(g[(i * 7 + j * 3 + r.nextInt(3)) % g.length], x, y + p.getTextSize() / 3f, p);
            c.restore();
        }
        if (darkBase) TILE_DARK = t; else TILE_LIGHT = t;
        return t;
    }

    @Override public void setAlpha(int a) { paint.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { paint.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
