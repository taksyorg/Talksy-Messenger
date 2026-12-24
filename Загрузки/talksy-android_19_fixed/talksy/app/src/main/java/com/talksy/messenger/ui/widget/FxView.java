package com.talksy.messenger.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Лёгкий движок частиц для праздничных эффектов: салют, конфетти, воздушные шарики, искры вокруг подарка.
 * Ничего не рисует, пока нет живых частиц, и сам останавливает перерисовку.
 */
public class FxView extends View {

    private static final int[] PALETTE = {
            0xFFFFD60A, 0xFFFF595E, 0xFF4CC9F0, 0xFF72EFDD, 0xFFFF9F1C, 0xFFBE78FF, 0xFF7CFF6B, 0xFFFF82C8, 0xFFFFFFFF
    };

    private static final class P {
        float x, y, vx, vy, age, life, size, rot, vr, gravity, drag;
        int color, kind; // 0 круг, 1 прямоугольник, 2 звезда
        boolean trail;
    }

    private static final class Balloon {
        float x, y, vy, phase, r;
        int color;
    }

    private final List<P> particles = new ArrayList<>();
    private final List<Balloon> balloons = new ArrayList<>();
    private final Random rnd = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private long last;
    private float rainPerSec;
    private float balloonPerSec;
    private float rainAcc, balloonAcc;
    private boolean running;

    public FxView(Context c) { super(c); init(); }
    public FxView(Context c, AttributeSet a) { super(c, a); init(); }

    private void init() {
        setWillNotDraw(false);
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    public void setConfettiRain(boolean on, float perSecond) {
        rainPerSec = on ? perSecond : 0;
        kick();
    }

    public void setBalloons(boolean on, float perSecond) {
        balloonPerSec = on ? perSecond : 0;
        kick();
    }

    /** Взрыв частиц из точки (x, y) в координатах этого view. */
    public void burst(float x, float y, int count, boolean stars) {
        for (int i = 0; i < count; i++) {
            P p = new P();
            double ang = rnd.nextDouble() * Math.PI * 2;
            float sp = dp(120 + rnd.nextFloat() * 420);
            p.x = x;
            p.y = y;
            p.vx = (float) Math.cos(ang) * sp;
            p.vy = (float) Math.sin(ang) * sp;
            p.life = 0.9f + rnd.nextFloat() * 0.9f;
            p.size = dp(3 + rnd.nextFloat() * 4);
            p.color = PALETTE[rnd.nextInt(PALETTE.length)];
            p.kind = stars && rnd.nextInt(3) == 0 ? 2 : (rnd.nextBoolean() ? 0 : 1);
            p.gravity = dp(420);
            p.drag = 1.6f;
            p.trail = true;
            p.rot = rnd.nextFloat() * 360;
            p.vr = (rnd.nextFloat() - 0.5f) * 720;
            particles.add(p);
        }
        kick();
    }

    /** Салют: несколько красивых вспышек одного цвета. */
    public void firework(float x, float y, int color) {
        int n = 46;
        for (int i = 0; i < n; i++) {
            P p = new P();
            double ang = (Math.PI * 2 * i) / n + rnd.nextDouble() * 0.1;
            float sp = dp(160 + rnd.nextFloat() * 120);
            p.x = x;
            p.y = y;
            p.vx = (float) Math.cos(ang) * sp;
            p.vy = (float) Math.sin(ang) * sp;
            p.life = 1.1f + rnd.nextFloat() * 0.5f;
            p.size = dp(2.5f + rnd.nextFloat() * 2.5f);
            p.color = color;
            p.kind = 0;
            p.gravity = dp(160);
            p.drag = 1.9f;
            p.trail = true;
            particles.add(p);
        }
        kick();
    }

    public void clear() {
        particles.clear();
        balloons.clear();
        rainPerSec = 0;
        balloonPerSec = 0;
        invalidate();
    }

    private void kick() {
        if (!running) {
            running = true;
            last = System.nanoTime();
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        super.onDetachedFromWindow();
    }

    private void spawnRain(float dt) {
        rainAcc += rainPerSec * dt;
        while (rainAcc >= 1f) {
            rainAcc -= 1f;
            P p = new P();
            p.x = rnd.nextFloat() * getWidth();
            p.y = -dp(12);
            p.vx = (rnd.nextFloat() - 0.5f) * dp(90);
            p.vy = dp(120 + rnd.nextFloat() * 160);
            p.life = 6f;
            p.size = dp(4 + rnd.nextFloat() * 5);
            p.color = PALETTE[rnd.nextInt(PALETTE.length - 1)];
            p.kind = rnd.nextInt(4) == 0 ? 0 : 1;
            p.gravity = dp(30);
            p.drag = 0.15f;
            p.rot = rnd.nextFloat() * 360;
            p.vr = (rnd.nextFloat() - 0.5f) * 540;
            particles.add(p);
        }
    }

    private void spawnBalloons(float dt) {
        balloonAcc += balloonPerSec * dt;
        while (balloonAcc >= 1f) {
            balloonAcc -= 1f;
            Balloon b = new Balloon();
            b.r = dp(22 + rnd.nextFloat() * 16);
            b.x = b.r + rnd.nextFloat() * Math.max(1, getWidth() - 2 * b.r);
            b.y = getHeight() + b.r * 2;
            b.vy = dp(70 + rnd.nextFloat() * 90);
            b.phase = rnd.nextFloat() * 6.28f;
            b.color = PALETTE[rnd.nextInt(PALETTE.length - 1)];
            balloons.add(b);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (!running) return;
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        spawnRain(dt);
        spawnBalloons(dt);

        // шарики
        Iterator<Balloon> bi = balloons.iterator();
        while (bi.hasNext()) {
            Balloon b = bi.next();
            b.y -= b.vy * dt;
            b.phase += dt * 1.6f;
            float sx = b.x + (float) Math.sin(b.phase) * dp(14);
            if (b.y < -b.r * 4) { bi.remove(); continue; }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(0x88FFFFFF);
            path.reset();
            path.moveTo(sx, b.y + b.r * 1.25f);
            path.quadTo(sx - dp(8), b.y + b.r * 2f, sx + dp(4), b.y + b.r * 3f);
            c.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(b.color);
            rect.set(sx - b.r * 0.8f, b.y - b.r, sx + b.r * 0.8f, b.y + b.r * 1.25f);
            c.drawOval(rect, paint);
            path.reset();
            path.moveTo(sx, b.y + b.r * 1.2f);
            path.lineTo(sx - dp(4), b.y + b.r * 1.5f);
            path.lineTo(sx + dp(4), b.y + b.r * 1.5f);
            path.close();
            c.drawPath(path, paint);
            paint.setColor(0x66FFFFFF);
            rect.set(sx - b.r * 0.45f, b.y - b.r * 0.7f, sx - b.r * 0.1f, b.y - b.r * 0.2f);
            c.drawOval(rect, paint);
        }

        // частицы
        Iterator<P> it = particles.iterator();
        while (it.hasNext()) {
            P p = it.next();
            p.age += dt;
            if (p.age >= p.life || p.y > getHeight() + dp(40)) { it.remove(); continue; }
            float damp = Math.max(0f, 1f - p.drag * dt);
            p.vx *= damp;
            p.vy = p.vy * damp + p.gravity * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.rot += p.vr * dt;
            float t = p.age / p.life;
            int alpha = (int) (255 * (t < 0.7f ? 1f : (1f - t) / 0.3f));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((p.color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24));
            if (p.trail) {
                paint.setStrokeWidth(p.size * 0.8f);
                paint.setStyle(Paint.Style.STROKE);
                c.drawLine(p.x, p.y, p.x - p.vx * 0.035f, p.y - p.vy * 0.035f, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            switch (p.kind) {
                case 0:
                    c.drawCircle(p.x, p.y, p.size, paint);
                    break;
                case 1:
                    c.save();
                    c.rotate(p.rot, p.x, p.y);
                    c.drawRect(p.x - p.size, p.y - p.size * 0.5f, p.x + p.size, p.y + p.size * 0.5f, paint);
                    c.restore();
                    break;
                default:
                    star(c, p.x, p.y, p.size * 2.2f, p.rot);
            }
        }

        if (particles.isEmpty() && balloons.isEmpty() && rainPerSec <= 0 && balloonPerSec <= 0) {
            running = false;
        } else {
            postInvalidateOnAnimation();
        }
    }

    private void star(Canvas c, float x, float y, float r, float rot) {
        c.save();
        c.rotate(rot, x, y);
        path.reset();
        path.moveTo(x, y - r);
        path.lineTo(x + r * 0.25f, y - r * 0.25f);
        path.lineTo(x + r, y);
        path.lineTo(x + r * 0.25f, y + r * 0.25f);
        path.lineTo(x, y + r);
        path.lineTo(x - r * 0.25f, y + r * 0.25f);
        path.lineTo(x - r, y);
        path.lineTo(x - r * 0.25f, y - r * 0.25f);
        path.close();
        c.drawPath(path, paint);
        c.restore();
    }
}
