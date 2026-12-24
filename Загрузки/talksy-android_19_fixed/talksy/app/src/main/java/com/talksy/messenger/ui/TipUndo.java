package com.talksy.messenger.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.ChannelTips;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.widget.SettingsUi;

/**
 * Отправка валюты с отменой в течение 5 секунд: пока идёт обратный отсчёт, на сервер ничего не уходит,
 * реальное списание выполняется только по истечении таймера (или сразу, если экран закрыли).
 */
public final class TipUndo {
    private TipUndo() {}

    public static final long WINDOW_MS = 5000;

    public interface Changed { void run(); }

    private static final Handler H = new Handler(Looper.getMainLooper());

    public static void start(Activity a, long gid, long pid, long amount, boolean anon, boolean showLeader, Changed changed) {
        final Context app = a.getApplicationContext();
        final String idem = EconomyUi.newKey();
        ChannelTips.bump(gid, pid, amount, true);          // оптимистично показываем плашку
        if (changed != null) changed.run();

        final boolean[] done = {false};
        final long t0 = System.currentTimeMillis();
        final Ring ring = new Ring(a);
        final TextView label = new TextView(a);
        final LinearLayout toast = new LinearLayout(a);

        Runnable commit = () -> {
            if (done[0]) return;
            done[0] = true;
            ApiClient api = new ApiClient(app);
            ChannelTips.send(api, gid, pid, amount, anon, showLeader, idem, (ok, json, err) -> {
                if (!ok) {
                    ChannelTips.bump(gid, pid, -amount, true);
                    Toast.makeText(app, err != null ? err : app.getString(R.string.tip_failed), Toast.LENGTH_LONG).show();
                }
                if (changed != null) changed.run();
            });
        };

        toast.setOrientation(LinearLayout.HORIZONTAL);
        toast.setGravity(Gravity.CENTER_VERTICAL);
        int p = SettingsUi.dp(a, 14);
        toast.setPadding(p, SettingsUi.dp(a, 10), p, SettingsUi.dp(a, 10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xEE1F2430);
        bg.setCornerRadius(SettingsUi.dp(a, 18));
        toast.setBackground(bg);
        toast.setElevation(SettingsUi.dp(a, 8));
        android.widget.ImageView ic = EconomyUi.currencyIcon(a, 30);
        toast.addView(ic);
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = new TextView(a);
        t1.setText(R.string.tip_sent_title);
        t1.setTextColor(Color.WHITE);
        t1.setTextSize(14);
        t1.setTypeface(t1.getTypeface(), Typeface.BOLD);
        tx.addView(t1);
        EconomyUi.setAmount(label, amount);
        label.setTextColor(0xFFB6BDCB);
        label.setTextSize(12);
        tx.addView(label);
        LinearLayout.LayoutParams txp = new LinearLayout.LayoutParams(0, -2, 1f);
        txp.setMargins(SettingsUi.dp(a, 10), 0, SettingsUi.dp(a, 8), 0);
        toast.addView(tx, txp);
        TextView cancel = new TextView(a);
        cancel.setText(R.string.tip_undo);
        cancel.setTextColor(0xFF60A5FA);
        cancel.setTextSize(14);
        cancel.setTypeface(cancel.getTypeface(), Typeface.BOLD);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(SettingsUi.dp(a, 8), SettingsUi.dp(a, 6), SettingsUi.dp(a, 8), SettingsUi.dp(a, 6));
        toast.addView(cancel);
        toast.addView(ring, new LinearLayout.LayoutParams(SettingsUi.dp(a, 30), SettingsUi.dp(a, 30)));

        ViewGroup content = a.findViewById(android.R.id.content);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        int m = SettingsUi.dp(a, 12);
        lp.setMargins(m, 0, m, SettingsUi.dp(a, 84));
        final FrameLayout box = new FrameLayout(a);
        box.addView(toast, new FrameLayout.LayoutParams(-1, -2));
        content.addView(box, lp);

        Runnable[] tick = new Runnable[1];
        Runnable remove = () -> {
            H.removeCallbacks(tick[0]);
            if (box.getParent() == null) return;
            box.animate().alpha(0f).translationY(SettingsUi.dp(a, 30)).setDuration(220).withEndAction(() -> {
                if (box.getParent() instanceof ViewGroup) ((ViewGroup) box.getParent()).removeView(box);
            }).start();
        };
        tick[0] = new Runnable() {
            @Override public void run() {
                long left = WINDOW_MS - (System.currentTimeMillis() - t0);
                if (done[0]) return;
                if (a.isFinishing() || a.isDestroyed()) { commit.run(); return; }  // экран закрыли — доводим отправку до конца
                if (left <= 0) { commit.run(); remove.run(); return; }
                ring.set(left / (float) WINDOW_MS, (int) Math.ceil(left / 1000.0));
                H.postDelayed(this, 50);
            }
        };
        H.post(tick[0]);

        cancel.setOnClickListener(v -> {
            if (done[0]) return;
            done[0] = true;                                   // ничего не отправляли, откатываем только плашку
            H.removeCallbacks(tick[0]);
            ChannelTips.bump(gid, pid, -amount, true);
            if (changed != null) changed.run();
            remove.run();
        });
    }

    /** Кольцо обратного отсчёта с цифрой. */
    private static final class Ring extends View {
        private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG), back = new Paint(Paint.ANTI_ALIAS_FLAG), txt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float frac = 1f;
        private int secs = 5;
        private final RectF r = new RectF();

        Ring(Context c) {
            super(c);
            float w = SettingsUi.dp(c, 3);
            for (Paint p : new Paint[]{arc, back}) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); }
            arc.setColor(0xFF60A5FA);
            arc.setStrokeCap(Paint.Cap.ROUND);
            back.setColor(0x33FFFFFF);
            txt.setColor(Color.WHITE);
            txt.setTextAlign(Paint.Align.CENTER);
            txt.setTextSize(SettingsUi.dp(c, 12));
            txt.setTypeface(Typeface.DEFAULT_BOLD);
        }

        void set(float f, int s) { frac = f; secs = s; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float pad = arc.getStrokeWidth();
            r.set(pad, pad, getWidth() - pad, getHeight() - pad);
            c.drawOval(r, back);
            c.drawArc(r, -90, 360f * frac, false, arc);
            c.drawText(String.valueOf(secs), getWidth() / 2f, getHeight() / 2f + txt.getTextSize() / 3f, txt);
        }
    }
}
