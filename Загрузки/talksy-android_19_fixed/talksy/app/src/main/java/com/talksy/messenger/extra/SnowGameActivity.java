package com.talksy.messenger.extra;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import com.talksy.messenger.BaseActivity;

import java.util.ArrayList;
import java.util.Random;

/** Мини-игра «Поймай снежинки»: 30 секунд, подарки дают +5, угольки отнимают 3. */
public class SnowGameActivity extends BaseActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout root = new FrameLayout(this);
        root.addView(new Game(this), new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
    }

    private final class Game extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Random rnd = new Random();
        private final ArrayList<float[]> items = new ArrayList<>(); // x, y, speed, kind(0 flake,1 gift,2 coal)
        private final float d;
        private final int record;
        private long start, lastSpawn;
        private int score;
        private boolean over;
        private long lastFrame;

        Game(Context c) {
            super(c);
            d = c.getResources().getDisplayMetrics().density;
            record = XPrefs.getInt(c, "snow_rec", 0);
            start = SystemClock.uptimeMillis();
            setBackgroundColor(0xFF0B1A33);
        }

        @Override protected void onDraw(Canvas canvas) {
            long now = SystemClock.uptimeMillis();
            float dt = lastFrame == 0 ? 1f : Math.min((now - lastFrame) / 16.67f, 3f);
            lastFrame = now;
            int w = getWidth(), h = getHeight();
            float left = 30 - (now - start) / 1000f;
            if (!over && left <= 0) finishGame();
            if (!over) {
                if (now - lastSpawn > Math.max(260, 620 - score * 6)) {
                    lastSpawn = now;
                    float k = rnd.nextFloat();
                    items.add(new float[]{30 * d + rnd.nextFloat() * (w - 60 * d), -20 * d,
                            (1.2f + rnd.nextFloat() * 1.8f + score / 60f) * d, k < 0.1f ? 1 : k < 0.22f ? 2 : 0});
                }
                for (int i = items.size() - 1; i >= 0; i--) {
                    float[] it = items.get(i);
                    it[1] += it[2] * dt;
                    if (it[1] > h + 30 * d) items.remove(i);
                }
            }
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(30 * d);
            p.setColor(0xFFFFFFFF);
            for (float[] it : items) canvas.drawText(it[3] == 1 ? "🎁" : it[3] == 2 ? "🪨" : "❄️", it[0], it[1] + 10 * d, p);
            p.setTextSize(16 * d);
            p.setTextAlign(Paint.Align.LEFT);
            canvas.drawText("Счёт " + score, 16 * d, 44 * d, p);
            p.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(over ? "" : "Время " + Math.max(0, (int) Math.ceil(left)), w - 16 * d, 44 * d, p);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(13 * d);
            p.setColor(0xFF9FB4D6);
            canvas.drawText("Рекорд " + Math.max(record, score), w / 2f, 44 * d, p);
            if (over) {
                p.setColor(0xFFFFFFFF);
                p.setTextSize(28 * d);
                canvas.drawText("Время вышло", w / 2f, h / 2f - 24 * d, p);
                p.setTextSize(18 * d);
                canvas.drawText("Счёт: " + score + (score > record ? " · новый рекорд!" : ""), w / 2f, h / 2f + 8 * d, p);
                p.setTextSize(14 * d);
                p.setColor(0xFF9FB4D6);
                canvas.drawText("Нажмите, чтобы выйти", w / 2f, h / 2f + 44 * d, p);
            }
            postInvalidateOnAnimation();
        }

        private void finishGame() {
            over = true;
            Context c = getContext();
            Snow.addCaught(c, Math.max(0, score));
            if (score > record) XPrefs.putInt(c, "snow_rec", score);
            XAch.check(c);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() != MotionEvent.ACTION_DOWN) return true;
            if (over) { finish(); return true; }
            for (int i = items.size() - 1; i >= 0; i--) {
                float[] it = items.get(i);
                if (Math.hypot(it[0] - e.getX(), it[1] - e.getY()) < 38 * d) {
                    score += it[3] == 1 ? 5 : it[3] == 2 ? -3 : 1;
                    if (score < 0) score = 0;
                    items.remove(i);
                    break;
                }
            }
            return true;
        }
    }
}
