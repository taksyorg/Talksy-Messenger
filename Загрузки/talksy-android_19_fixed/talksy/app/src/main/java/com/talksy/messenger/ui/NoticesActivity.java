package com.talksy.messenger.ui;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.IconManager;
import com.talksy.messenger.data.MentionUtils;
import com.talksy.messenger.data.MessageTextUtils;
import com.talksy.messenger.data.Notices;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.widget.SettingsUi;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Системный чат «Уведомления»: важные события аккаунта, новости и рассылки от команды. */
public class NoticesActivity extends BaseActivity {

    private ApiClient api;
    private LinearLayout list;
    private ScrollView scroll;
    private TextView empty;
    private ImageButton btnEdit;
    private boolean animated;

    private int dp(float v) { return SettingsUi.dp(this, v); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        api = new ApiClient(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ContextCompat.getColor(this, R.color.bg));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(6), dp(8), dp(6));
        ImageButton back = new ImageButton(this);
        back.setBackgroundResource(R.drawable.ripple_item_round);
        back.setImageResource(R.drawable.ic_back);
        back.setOnClickListener(v -> { finish(); AnimUtils.back(this); });
        bar.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));

        TextView logo = new TextView(this);
        logo.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF6366F1, 0xFF22D3EE});
        g.setShape(GradientDrawable.OVAL);
        logo.setBackground(g);
        IconManager.set(logo, "notifications", 20, Color.WHITE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
        lp.setMargins(dp(4), 0, dp(10), 0);
        bar.addView(logo, lp);

        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(R.string.notices_title);
        title.setTextSize(18);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        title.setTextColor(ContextCompat.getColor(this, R.color.text1));
        titleRow.addView(title);
        int badgeRes = getResources().getIdentifier("ic_tk_badge_official_app", "drawable", getPackageName());
        if (badgeRes != 0) {
            ImageView badge = new ImageView(this);
            badge.setImageResource(badgeRes);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(18), dp(18));
            bp.setMarginStart(dp(5));
            titleRow.addView(badge, bp);
        }
        tx.addView(titleRow);
        TextView sub = new TextView(this);
        sub.setText(R.string.notices_sub);
        sub.setTextSize(12);
        sub.setTextColor(ContextCompat.getColor(this, R.color.text2));
        tx.addView(sub);
        bar.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));

        btnEdit = new ImageButton(this);
        btnEdit.setBackgroundResource(R.drawable.ripple_item_round);
        btnEdit.setImageDrawable(IconManager.get(this, "edit", 22));
        btnEdit.setVisibility(Notices.isAdmin(this) ? View.VISIBLE : View.GONE);
        btnEdit.setOnClickListener(v -> { startActivity(new Intent(this, NoticeAdminActivity.class)); AnimUtils.forward(this); });
        bar.addView(btnEdit, new LinearLayout.LayoutParams(dp(44), dp(44)));
        root.addView(bar);

        android.widget.FrameLayout body = new android.widget.FrameLayout(this);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(8), dp(12), dp(24));
        scroll.addView(list);
        body.addView(scroll);
        empty = new TextView(this);
        empty.setText(R.string.notices_empty);
        empty.setGravity(Gravity.CENTER);
        empty.setTextColor(ContextCompat.getColor(this, R.color.text2));
        empty.setTextSize(15);
        empty.setPadding(dp(32), 0, dp(32), 0);
        body.addView(empty, new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
        Notices.refresh(this, api, () -> {
            if (isFinishing()) return;
            btnEdit.setVisibility(Notices.isAdmin(this) ? View.VISIBLE : View.GONE);
            render();
        });
    }

    private void render() {
        List<Notices.Item> items = Notices.cached(this);
        list.removeAllViews();
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        String lastDay = "";
        SimpleDateFormat dayFmt = new SimpleDateFormat("d MMMM", Locale.getDefault());
        SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
        for (Notices.Item it : items) {
            String day = dayFmt.format(new Date(it.timeMs));
            if (!day.equals(lastDay)) {
                lastDay = day;
                list.addView(dayChip(day));
            }
            list.addView(card(it, timeFmt.format(new Date(it.timeMs))));
        }
        
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        Notices.markRead(this, api);
    }

    private View dayChip(String day) {
        TextView t = com.talksy.messenger.ui.widget.DateDividers.chip(this, day);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.setMargins(0, dp(12), 0, dp(4));
        t.setLayoutParams(lp);
        return t;
    }

    private static int kindColor(String kind) {
        switch (kind) {
            case "security": return 0xFFEF4444;
            case "birthday": return 0xFFEC4899;
            case "system": return 0xFF64748B;
            default: return 0xFF6366F1;
        }
    }

    private String kindLabel(String kind) {
        switch (kind) {
            case "security": return getString(R.string.notices_kind_security);
            case "birthday": return getString(R.string.notices_kind_birthday);
            case "system": return getString(R.string.notices_kind_system);
            default: return getString(R.string.notices_kind_news);
        }
    }

    private View card(Notices.Item it, String time) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.bg_panel);
        c.setPadding(dp(16), dp(12), dp(16), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(6), 0, dp(2));
        c.setLayoutParams(lp);

        int col = kindColor(it.kind);
        TextView chip = new TextView(this);
        chip.setText(kindLabel(it.kind).toUpperCase(Locale.getDefault()));
        chip.setTextSize(10);
        chip.setLetterSpacing(0.08f);
        chip.setTypeface(chip.getTypeface(), Typeface.BOLD);
        chip.setTextColor(col);
        c.addView(chip);

        if (it.title != null && !it.title.isEmpty()) {
            TextView t = new TextView(this);
            t.setText(it.title);
            t.setTextSize(16);
            t.setTypeface(t.getTypeface(), Typeface.BOLD);
            t.setTextColor(ContextCompat.getColor(this, R.color.text1));
            MessageTextUtils.render(t, api, false);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
            tp.topMargin = dp(4);
            c.addView(t, tp);
        }
        if (it.body != null && !it.body.isEmpty()) {
            TextView b = new TextView(this);
            b.setText(it.body);
            b.setTextSize(15);
            b.setTextColor(ContextCompat.getColor(this, R.color.text1));
            b.setLineSpacing(0, 1.1f);
            b.setTextIsSelectable(false);
            MessageTextUtils.render(b, api, false);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
            bp.topMargin = dp(4);
            c.addView(b, bp);
        }

        if (it.actionType != null && !it.actionType.isEmpty()) {
            TextView btn = new TextView(this);
            String label = it.actionLabel != null && !it.actionLabel.isEmpty() ? it.actionLabel : defaultLabel(this, it);
            btn.setText(label);
            btn.setTextSize(14);
            btn.setTypeface(btn.getTypeface(), Typeface.BOLD);
            btn.setTextColor(Color.WHITE);
            btn.setGravity(Gravity.CENTER);
            GradientDrawable g = new GradientDrawable();
            g.setColor(col);
            g.setCornerRadius(dp(14));
            btn.setBackground(g);
            AnimUtils.pressScale(btn);
            btn.setOnClickListener(v -> runAction(this, api, it));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(44));
            bp.topMargin = dp(10);
            c.addView(btn, bp);
        }

        TextView tm = new TextView(this);
        tm.setText(time);
        tm.setTextSize(11);
        tm.setTextColor(ContextCompat.getColor(this, R.color.text2));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.gravity = Gravity.END;
        tp.topMargin = dp(6);
        c.addView(tm, tp);
        return c;
    }

    public static String defaultLabel(android.content.Context cx, Notices.Item it) {
        switch (it.actionType) {
            case "gift": return cx.getString(R.string.notices_action_gift);
            case "profile": return cx.getString(R.string.notices_action_profile);
            default: return cx.getString(R.string.notices_action_open);
        }
    }

    public static void runAction(android.app.Activity act, com.talksy.messenger.net.ApiClient api, Notices.Item it) {
        String arg = it.actionArg == null ? "" : it.actionArg;
        switch (it.actionType) {
            case "gift":
                api.findByUsername(arg, (ok, user, err) -> {
                    if (act.isFinishing()) return;
                    if (!ok || user == null) {
                        Toast.makeText(act, R.string.mention_not_found, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    GiftFlow.openShop(act, user.id, user.name);
                });
                break;
            case "profile":
                MentionUtils.onMentionTappedPublic(act, api, "@" + arg);
                break;
            case "link":
                LinkRouter.open(act, arg);
                break;
            default:
        }
    }
}
