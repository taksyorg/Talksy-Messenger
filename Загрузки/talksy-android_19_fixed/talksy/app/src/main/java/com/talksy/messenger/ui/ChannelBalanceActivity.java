package com.talksy.messenger.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.widget.SettingsUi;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Date;

/** Баланс канала: накоплено, вывод от 1000, график дохода за 30 дней и кто зачислял (аноним остаётся анонимом). */
public class ChannelBalanceActivity extends BaseActivity {
    public static final String EXTRA_GROUP_ID = "group_id";
    private ApiClient api;
    private long gid;
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        api = new ApiClient(this);
        gid = getIntent().getLongExtra(EXTRA_GROUP_ID, -1);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ContextCompat.getColor(this, R.color.bg));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(SettingsUi.dp(this, 8), SettingsUi.dp(this, 6), SettingsUi.dp(this, 8), SettingsUi.dp(this, 6));
        android.widget.ImageButton back = new android.widget.ImageButton(this);
        back.setBackgroundResource(R.drawable.ripple_item_round);
        back.setImageResource(R.drawable.ic_back);
        back.setOnClickListener(v -> { finish(); AnimUtils.back(this); });
        bar.addView(back, new LinearLayout.LayoutParams(SettingsUi.dp(this, 44), SettingsUi.dp(this, 44)));
        TextView t = new TextView(this);
        t.setText(R.string.chbal_title);
        t.setTextSize(19);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setTextColor(ContextCompat.getColor(this, R.color.text1));
        bar.addView(t);
        root.addView(bar);
        ScrollView sv = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(SettingsUi.dp(this, 14), SettingsUi.dp(this, 6), SettingsUi.dp(this, 14), SettingsUi.dp(this, 24));
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
    }

    @Override
    protected void onResume() { super.onResume(); load(); }

    private void load() {
        int tz = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000;
        api.supportGet("/channels/" + gid + "/balance?tz_offset_min=" + tz, (ok, j, err) -> {
            if (isFinishing()) return;
            if (!ok || j == null) { Toast.makeText(this, err != null ? err : getString(R.string.tip_failed), Toast.LENGTH_LONG).show(); return; }
            render(j);
        });
    }

    private TextView tv(String s, int sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(sp);
        v.setTextColor(color);
        if (bold) v.setTypeface(v.getTypeface(), Typeface.BOLD);
        return v;
    }

    private void render(JSONObject j) {
        content.removeAllViews();
        long avail = j.optLong("available"), min = j.optLong("min_withdraw", 1000);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(SettingsUi.dp(this, 18), SettingsUi.dp(this, 20), SettingsUi.dp(this, 18), SettingsUi.dp(this, 18));
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFFF59E0B, 0xFFEF4444});
        g.setCornerRadius(SettingsUi.dp(this, 22));
        card.setBackground(g);
        card.addView(tv(getString(R.string.chbal_available), 13, 0xCCFFFFFF, false));
        TextView big = tv("0", 36, 0xFFFFFFFF, true);
        card.addView(big);
        // счётчик «накручивается»
        if (AnimUtils.isEnabled(this)) {
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofInt(0, (int) avail);
            va.setDuration(900);
            va.addUpdateListener(a -> EconomyUi.setAmount(big, (int) a.getAnimatedValue()));
            va.start();
        } else EconomyUi.setAmount(big, avail);
        card.addView(tv(getString(R.string.chbal_withdrawn, EconomyUi.amount(j.optLong("withdrawn"))), 12, 0xCCFFFFFF, false));
        content.addView(card);

        TextView btn = tv(getString(R.string.chbal_withdraw), 16, 0xFFFFFFFF, true);
        btn.setGravity(Gravity.CENTER);
        boolean can = j.optBoolean("can_withdraw");
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(SettingsUi.dp(this, 16));
        bg.setColor(can ? ContextCompat.getColor(this, R.color.accent) : 0x55888888);
        btn.setBackground(bg);
        AnimUtils.pressScale(btn);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, SettingsUi.dp(this, 52));
        bp.topMargin = SettingsUi.dp(this, 14);
        content.addView(btn, bp);
        if (!can) {
            TextView hint = tv(getString(R.string.chbal_min_hint, EconomyUi.amount(min), EconomyUi.amount(avail)), 12, ContextCompat.getColor(this, R.color.text2), false);
            hint.setGravity(Gravity.CENTER);
            content.addView(hint);
        }
        btn.setOnClickListener(v -> {
            if (!can) { AnimUtils.shake(btn); return; }
            btn.setEnabled(false);
            api.supportPost("/channels/" + gid + "/withdraw", new JSONObject(), (ok, r, err) -> {
                btn.setEnabled(true);
                if (!ok) { Toast.makeText(this, err != null ? err : getString(R.string.tip_failed), Toast.LENGTH_LONG).show(); return; }
                load();
            });
        });

        content.addView(tv(getString(R.string.chbal_income), 15, ContextCompat.getColor(this, R.color.text1), true), topMargin(20));
        JSONArray chart = j.optJSONArray("chart");
        Bars bars = new Bars(this, chart);
        content.addView(bars, new LinearLayout.LayoutParams(-1, SettingsUi.dp(this, 120)));
        if (AnimUtils.isEnabled(this)) bars.animateIn();

        content.addView(tv(getString(R.string.chbal_history), 15, ContextCompat.getColor(this, R.color.text1), true), topMargin(20));
        JSONArray hist = j.optJSONArray("history");
        if (hist == null || hist.length() == 0) {
            content.addView(tv(getString(R.string.chbal_empty), 14, ContextCompat.getColor(this, R.color.text2), false), topMargin(8));
            return;
        }
        java.text.DateFormat df = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT);
        for (int i = 0; i < hist.length(); i++) {
            JSONObject o = hist.optJSONObject(i);
            if (o == null) continue;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, SettingsUi.dp(this, 8), 0, SettingsUi.dp(this, 8));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            boolean anon = o.optBoolean("anonymous");
            col.addView(tv(anon ? getString(R.string.chbal_anonymous) : o.optString("name"), 15, ContextCompat.getColor(this, R.color.text1), false));
            col.addView(tv(df.format(new Date((long) (o.optDouble("time") * 1000))), 11, ContextCompat.getColor(this, R.color.text2), false));
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            row.addView(tv("+" + EconomyUi.amount(o.optLong("amount")), 14, 0xFF22C55E, true));
            content.addView(row);
        }
    }

    private LinearLayout.LayoutParams topMargin(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = SettingsUi.dp(this, dp);
        return lp;
    }

    /** Столбчатая диаграмма дохода за 30 дней. */
    private static final class Bars extends View {
        private final long[] v;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float k = 1f;

        Bars(Context c, JSONArray a) {
            super(c);
            v = new long[a == null ? 0 : a.length()];
            for (int i = 0; i < v.length; i++) v[i] = a.optJSONObject(i) == null ? 0 : a.optJSONObject(i).optLong("amount");
            p.setColor(0xFFF59E0B);
        }

        void animateIn() {
            k = 0f;
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(800);
            va.addUpdateListener(a -> { k = (float) a.getAnimatedValue(); invalidate(); });
            va.start();
        }

        @Override protected void onDraw(Canvas c) {
            if (v.length == 0) return;
            long max = 1;
            for (long x : v) max = Math.max(max, x);
            float w = getWidth() / (float) v.length, gap = w * 0.25f;
            RectF r = new RectF();
            for (int i = 0; i < v.length; i++) {
                float h = Math.max(getHeight() * 0.03f, (getHeight() - 4) * (v[i] / (float) max) * k);
                r.set(i * w + gap, getHeight() - h, (i + 1) * w - gap, getHeight());
                p.setAlpha(v[i] == 0 ? 70 : 255);
                c.drawRoundRect(r, w / 3, w / 3, p);
            }
        }
    }
}
