package com.talksy.messenger.extra;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.ui.widget.SettingsUi;

/** «Время в приложении»: кольцо дневной цели, график за 7 дней и итоги. */
public class ScreenTimeActivity extends BaseActivity {
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        list = XUi.page(this, "Время в приложении");
        draw();
    }

    private void draw() {
        list.removeAllViews();
        int goalMin = XPrefs.getInt(this, "x_goal", 0);
        int shownGoal = goalMin > 0 ? goalMin : 60;
        int today = ScreenTime.seconds(this, XPrefs.today());
        int[] days = new int[7];
        int total = 0, active = 0, max = shownGoal * 30;
        for (int i = 0; i < 7; i++) {
            days[i] = ScreenTime.seconds(this, XPrefs.dayAgo(6 - i));
            total += days[i];
            if (days[i] > 0) active++;
            if (days[i] > max) max = days[i];
        }
        float frac = Math.min(today / (shownGoal * 60f), 1f);

        LinearLayout hero = new LinearLayout(this);
        hero.setGravity(Gravity.CENTER);
        hero.addView(new Ring(this, frac, XUi.dur(today), goalMin > 0 ? "сегодня · лимит " + goalMin + " мин" : "сегодня"),
                new LinearLayout.LayoutParams(SettingsUi.dp(this, 200), SettingsUi.dp(this, 200)));
        list.addView(hero, new LinearLayout.LayoutParams(-1, -2));

        list.addView(SettingsUi.header(this, "Последние 7 дней"));
        list.addView(new Bars(this, days, max), new LinearLayout.LayoutParams(-1, SettingsUi.dp(this, 170)));

        LinearLayout stats = SettingsUi.card(this);
        stats.addView(SettingsUi.row(this, null, "За неделю", null, XUi.dur(total), null).view);
        SettingsUi.divider(stats);
        stats.addView(SettingsUi.row(this, null, "В среднем за день", null, XUi.dur(total / 7), null).view);
        SettingsUi.divider(stats);
        stats.addView(SettingsUi.row(this, null, "Активных дней", null, active + " из 7", null).view);
        LinearLayout.LayoutParams sp = (LinearLayout.LayoutParams) stats.getLayoutParams();
        sp.topMargin = SettingsUi.dp(this, 14);
        list.addView(stats);

        list.addView(SettingsUi.header(this, "Дневной лимит"));
        LinearLayout lim = SettingsUi.card(this);
        lim.addView(XUi.choiceRow(this, "Лимит", new String[]{"Не ограничивать", "15 минут", "30 минут", "1 час", "2 часа", "4 часа"},
                new String[]{"0", "15", "30", "60", "120", "240"}, "x_goal_s", String.valueOf(goalMin), () -> {
                    XPrefs.putInt(this, "x_goal", Integer.parseInt(XPrefs.getStr(this, "x_goal_s", "0")));
                    XPrefs.putStr(this, "goal_done", "");
                    draw();
                }).view);
        list.addView(lim);
        list.addView(SettingsUi.note(this, "Считается время, пока приложение открыто на экране. Данные хранятся только на этом устройстве."));
    }

    private static final class Ring extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float frac;
        private final String big, small;
        private float k;

        Ring(Context c, float frac, String big, String small) {
            super(c);
            this.frac = frac; this.big = big; this.small = small;
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(1100);
            va.setInterpolator(new DecelerateInterpolator(2f));
            va.addUpdateListener(a -> { k = (float) a.getAnimatedValue(); invalidate(); });
            va.start();
        }

        @Override protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth(), cx = w / 2f, cy = getHeight() / 2f, r = w / 2f - 14 * d;
            rect.set(cx - r, cy - r, cx + r, cy + r);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(14 * d);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(0x38787880);
            c.drawArc(rect, 0, 360, false, p);
            p.setColor(frac >= 1f ? 0xFFFF9F0A : 0xFF30D158);
            c.drawArc(rect, -90, 360f * frac * k, false, p);
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(ContextCompat.getColor(getContext(), R.color.text1));
            p.setTextSize(24 * d);
            p.setFakeBoldText(true);
            c.drawText(big, cx, cy + 4 * d, p);
            p.setFakeBoldText(false);
            p.setColor(ContextCompat.getColor(getContext(), R.color.text2));
            p.setTextSize(12 * d);
            c.drawText(small, cx, cy + 26 * d, p);
        }
    }

    private static final class Bars extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final int[] v;
        private final int max;
        private float k;

        Bars(Context c, int[] v, int max) {
            super(c);
            this.v = v; this.max = Math.max(max, 1);
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(900);
            va.setInterpolator(new DecelerateInterpolator(1.5f));
            va.addUpdateListener(a -> { k = (float) a.getAnimatedValue(); invalidate(); });
            va.start();
        }

        @Override protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            float w = getWidth(), h = getHeight(), slot = w / 7f, bw = Math.min(30 * d, slot * 0.6f);
            float base = h - 24 * d, top = 18 * d;
            p.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < 7; i++) {
                float cx = slot * i + slot / 2f;
                float part = Math.max(0f, Math.min(1f, k * 1.4f - i * 0.1f));
                float bh = Math.max(4 * d, (base - top) * v[i] / max) * part;
                rect.set(cx - bw / 2f, base - bh, cx + bw / 2f, base);
                p.setStyle(Paint.Style.FILL);
                p.setColor(i == 6 ? 0xFF30D158 : ContextCompat.getColor(getContext(), R.color.accent));
                c.drawRoundRect(rect, 8 * d, 8 * d, p);
                p.setColor(ContextCompat.getColor(getContext(), R.color.text3));
                p.setTextSize(11 * d);
                c.drawText(XPrefs.dayLabel(6 - i), cx, h - 6 * d, p);
                if (v[i] > 0 && part >= 1f) {
                    p.setColor(ContextCompat.getColor(getContext(), R.color.text2));
                    p.setTextSize(10 * d);
                    c.drawText((v[i] / 60) + "м", cx, base - bh - 4 * d, p);
                }
            }
        }
    }
}
