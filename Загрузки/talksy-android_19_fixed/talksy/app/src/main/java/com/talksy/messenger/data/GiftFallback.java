package com.talksy.messenger.data;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Картинка-заглушка для подарка без изображения: цветная подарочная коробка с бантом.
 * Цвет стабильно выводится из id подарка, поэтому у разных подарков коробки разные, а у одного и того же — всегда одинаковая.
 */
public final class GiftFallback extends Drawable {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();
    private final int c1, c2, ribbon;

    private GiftFallback(String id) {
        int h = (id == null ? 0 : id.hashCode()) & 0x7fffffff;
        float hue = h % 360;
        c1 = Color.HSVToColor(new float[]{hue, 0.55f, 0.98f});
        c2 = Color.HSVToColor(new float[]{(hue + 28) % 360, 0.75f, 0.78f});
        ribbon = Color.HSVToColor(new float[]{(hue + 180) % 360, 0.25f, 1f});
    }

    public static Drawable make(String giftId) { return new GiftFallback(giftId); }

    @Override public void draw(Canvas c) {
        float w = getBounds().width(), h = getBounds().height(), s = Math.min(w, h);
        c.save();
        c.translate(getBounds().left + (w - s) / 2f, getBounds().top + (h - s) / 2f);
        // мягкая подложка
        p.setShader(new LinearGradient(0, 0, s, s, Color.argb(60, Color.red(c1), Color.green(c1), Color.blue(c1)), 0x00000000, Shader.TileMode.CLAMP));
        r.set(0, 0, s, s);
        c.drawRoundRect(r, s * 0.24f, s * 0.24f, p);
        p.setShader(null);
        // тень
        p.setColor(0x26000000);
        c.drawOval(s * 0.2f, s * 0.84f, s * 0.8f, s * 0.93f, p);
        // корпус
        p.setShader(new LinearGradient(0, s * 0.42f, 0, s * 0.88f, c1, c2, Shader.TileMode.CLAMP));
        r.set(s * 0.2f, s * 0.44f, s * 0.8f, s * 0.86f);
        c.drawRoundRect(r, s * 0.05f, s * 0.05f, p);
        // крышка
        p.setShader(new LinearGradient(0, s * 0.32f, 0, s * 0.48f, c1, c2, Shader.TileMode.CLAMP));
        r.set(s * 0.15f, s * 0.32f, s * 0.85f, s * 0.48f);
        c.drawRoundRect(r, s * 0.045f, s * 0.045f, p);
        p.setShader(null);
        // лента
        p.setColor(ribbon);
        c.drawRect(s * 0.45f, s * 0.32f, s * 0.55f, s * 0.86f, p);
        // бант
        path.reset();
        path.moveTo(s * 0.5f, s * 0.32f);
        path.cubicTo(s * 0.28f, s * 0.08f, s * 0.12f, s * 0.26f, s * 0.5f, s * 0.32f);
        path.cubicTo(s * 0.88f, s * 0.26f, s * 0.72f, s * 0.08f, s * 0.5f, s * 0.32f);
        c.drawPath(path, p);
        p.setColor(Color.argb(150, 255, 255, 255));
        c.drawCircle(s * 0.5f, s * 0.31f, s * 0.035f, p);
        // блик на корпусе
        p.setColor(0x33FFFFFF);
        c.drawRoundRect(s * 0.24f, s * 0.5f, s * 0.31f, s * 0.8f, s * 0.03f, s * 0.03f, p);
        c.restore();
    }

    @Override public void setAlpha(int a) { p.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public int getIntrinsicWidth() { return 256; }
    @Override public int getIntrinsicHeight() { return 256; }
}
