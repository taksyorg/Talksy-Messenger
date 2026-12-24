package com.talksy.messenger.ui.widget;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import com.talksy.messenger.data.MessageTextUtils;
import com.talksy.messenger.ui.NoticesActivity;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.IconManager;
import com.talksy.messenger.data.Notices;
import com.talksy.messenger.data.model.DeviceSession;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.DevicesActivity;

import java.util.List;

/** Плашки над списком чатов: свежие рассылки администрации и «Кто-то получил доступ к Вашим чатам». */
public final class NoticeCards {
    private NoticeCards() {}

    private static int dp(Activity a, float v) { return SettingsUi.dp(a, v); }

    /** Перерисовывает плашки. Сетевые проверки запускаются сами, не чаще, чем раз в 45 секунд. */
    private static long lastCheck;

    public static void refresh(Activity a, ApiClient api, LinearLayout holder, boolean force) {
        render(a, api, holder, null);
        long now = System.currentTimeMillis();
        if (!force && now - lastCheck < 45_000) return;
        lastCheck = now;
        Notices.refresh(a, api, () -> {
            if (a.isFinishing()) return;
            render(a, api, holder, null);
        });
        Notices.checkNewLogins(a, api, unknown -> {
            if (a.isFinishing()) return;
            render(a, api, holder, unknown);
        });
    }

    private static List<DeviceSession> pending;

    private static void render(Activity a, ApiClient api, LinearLayout holder, List<DeviceSession> unknown) {
        if (unknown != null) pending = unknown;
        holder.removeAllViews();
        if (pending != null && !pending.isEmpty()) holder.addView(loginCard(a, api, holder));
        for (Notices.Item it : Notices.cards(a)) holder.addView(noticeCard(a, api, holder, it));
        holder.setVisibility(holder.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    private static LinearLayout card(Activity a) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.bg_panel);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(a, 12), dp(a, 8), dp(a, 12), 0);
        c.setLayoutParams(lp);
        return c;
    }

    private static TextView text(Activity a, CharSequence t, int sp, int color, boolean bold) {
        TextView v = new TextView(a);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(color);
        if (bold) v.setTypeface(v.getTypeface(), Typeface.BOLD);
        return v;
    }

    private static int kindColor(String kind) {
        switch (kind == null ? "" : kind) {
            case "security": return 0xFFEF4444;
            case "birthday": return 0xFFEC4899;
            case "system": return 0xFF64748B;
            default: return 0xFF6366F1;
        }
    }

    /** Плашка рассылки от администрации: заголовок, текст, кнопка действия и крестик. */
    private static View noticeCard(Activity a, ApiClient api, LinearLayout holder, Notices.Item it) {
        LinearLayout c = card(a);
        int col = kindColor(it.kind);
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.TOP);
        row.setPadding(dp(a, 16), dp(a, 12), dp(a, 4), dp(a, 12));
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        if (it.title != null && !it.title.isEmpty()) {
            TextView t = text(a, it.title, 16, ContextCompat.getColor(a, R.color.text1), true);
            MessageTextUtils.render(t, api, false);
            tx.addView(t);
        }
        if (it.body != null && !it.body.isEmpty()) {
            TextView b = text(a, it.body, 14, ContextCompat.getColor(a, R.color.text2), false);
            MessageTextUtils.render(b, api, false);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
            bp.topMargin = dp(a, 3);
            tx.addView(b, bp);
        }
        if (it.actionType != null && !it.actionType.isEmpty()) {
            TextView btn = text(a, it.actionLabel != null && !it.actionLabel.isEmpty() ? it.actionLabel
                    : NoticesActivity.defaultLabel(a, it), 14, Color.WHITE, true);
            btn.setGravity(Gravity.CENTER);
            GradientDrawable g = new GradientDrawable();
            g.setColor(col);
            g.setCornerRadius(dp(a, 14));
            btn.setBackground(g);
            btn.setPadding(dp(a, 18), 0, dp(a, 18), 0);
            AnimUtils.pressScale(btn);
            btn.setOnClickListener(v -> NoticesActivity.runAction(a, api, it));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, dp(a, 40));
            bp.topMargin = dp(a, 10);
            tx.addView(btn, bp);
        }
        row.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView x = new TextView(a);
        x.setGravity(Gravity.CENTER);
        IconManager.set(x, "close", 18, ContextCompat.getColor(a, R.color.text2));
        x.setBackgroundResource(R.drawable.ripple_item_round);
        row.addView(x, new LinearLayout.LayoutParams(dp(a, 40), dp(a, 40)));
        c.addView(row);
        x.setOnClickListener(v -> {
            Notices.dismissCard(a, it.id);
            holder.removeView(c);
            holder.setVisibility(holder.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        });
        return c;
    }

    private static View loginCard(Activity a, ApiClient api, LinearLayout holder) {
        LinearLayout c = card(a);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(a, 20), dp(a, 18), dp(a, 20), dp(a, 8));
        TextView t = text(a, a.getString(R.string.card_login_title), 17, ContextCompat.getColor(a, R.color.text1), true);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        String where = pending.isEmpty() ? "" : Notices.describe(pending.get(0));
        if (pending.size() > 1) where += " +" + (pending.size() - 1);
        TextView sub = text(a, a.getString(R.string.card_login_sub, where), 13, ContextCompat.getColor(a, R.color.text2), false);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.topMargin = dp(a, 8);
        c.addView(sub, sp);

        LinearLayout btns = new LinearLayout(a);
        btns.setGravity(Gravity.CENTER);
        TextView yes = text(a, a.getString(R.string.card_yes), 15, ContextCompat.getColor(a, R.color.accent), true);
        TextView no = text(a, a.getString(R.string.card_no), 15, 0xFFFF5C6C, true);
        for (TextView b : new TextView[]{yes, no}) {
            b.setGravity(Gravity.CENTER);
            b.setBackgroundResource(R.drawable.ripple_item);
            AnimUtils.pressScale(b);
        }
        btns.addView(yes, new LinearLayout.LayoutParams(0, dp(a, 48), 1f));
        btns.addView(no, new LinearLayout.LayoutParams(0, dp(a, 48), 1f));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = dp(a, 8);
        c.addView(btns, bp);

        yes.setOnClickListener(v -> {
            Notices.confirmSessions(a, pending);
            pending = null;
            holder.removeView(c);
            holder.setVisibility(holder.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        });
        no.setOnClickListener(v -> {
            Toast.makeText(a, R.string.card_login_terminate_hint, Toast.LENGTH_LONG).show();
            a.startActivity(new Intent(a, DevicesActivity.class));
            AnimUtils.forward(a);
        });
        return c;
    }
}
