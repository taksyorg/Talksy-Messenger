package com.talksy.messenger.ui.widget;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.Birthdays;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.AvatarLoader;
import com.talksy.messenger.ui.GiftFlow;

import java.util.List;

/** Полоса над списком чатов: «Сегодня день рождения у X — отправьте подарок». */
public final class BirthdayStrip {
    private BirthdayStrip() {}

    public static void refresh(Activity a, ApiClient api, LinearLayout holder, boolean force) {
        Birthdays.loadToday(api, force, list -> {
            if (a.isFinishing()) return;
            render(a, api, holder, list);
        });
    }

    private static void render(Activity a, ApiClient api, LinearLayout holder, List<Birthdays.Person> list) {
        holder.removeAllViews();
        int shown = 0;
        for (Birthdays.Person p : list) {
            if (shown >= 3) break;
            holder.addView(card(a, api, p));
            shown++;
        }
        if (list.size() > shown) {
            TextView more = new TextView(a);
            more.setText(a.getString(R.string.bday_more, list.size() - shown));
            more.setTextSize(12);
            more.setTextColor(ContextCompat.getColor(a, R.color.text2));
            more.setGravity(Gravity.CENTER);
            holder.addView(more);
        }
        holder.setVisibility(holder.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    private static View card(Activity a, ApiClient api, Birthdays.Person p) {
        LinearLayout c = new LinearLayout(a);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(SettingsUi.dp(a, 12), SettingsUi.dp(a, 10), SettingsUi.dp(a, 12), SettingsUi.dp(a, 10));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0x33EC4899, 0x33F97316});
        bg.setCornerRadius(SettingsUi.dp(a, 16));
        bg.setStroke(SettingsUi.dp(a, 1), 0x55EC4899);
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(SettingsUi.dp(a, 12), SettingsUi.dp(a, 8), SettingsUi.dp(a, 12), 0);
        c.setLayoutParams(lp);

        ImageView av = new ImageView(a);
        av.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable ph = new GradientDrawable();
        ph.setShape(GradientDrawable.OVAL);
        ph.setColor(0x55EC4899);
        av.setBackground(ph);
        av.setClipToOutline(true);
        av.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        c.addView(av, new LinearLayout.LayoutParams(SettingsUi.dp(a, 42), SettingsUi.dp(a, 42)));
        if (p.avatarUrl != null && !p.avatarUrl.isEmpty()) {
            String url = p.avatarUrl.startsWith("http") ? p.avatarUrl : api.getBaseUrl() + p.avatarUrl;
            AvatarLoader.loadRaw(url, 128, bmp -> { if (bmp != null) av.setImageBitmap(bmp); });
        }

        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.setMarginStart(SettingsUi.dp(a, 12));
        c.addView(tx, tp);
        TextView t1 = new TextView(a);
        t1.setText("🎂 " + a.getString(R.string.bday_today_title, p.name));
        t1.setTextSize(14);
        t1.setTypeface(t1.getTypeface(), Typeface.BOLD);
        t1.setTextColor(ContextCompat.getColor(a, R.color.text1));
        tx.addView(t1);
        TextView t2 = new TextView(a);
        t2.setText(p.age != null ? a.getString(R.string.bday_today_age, p.age) : a.getString(R.string.bday_today_sub));
        t2.setTextSize(12);
        t2.setTextColor(ContextCompat.getColor(a, R.color.text2));
        tx.addView(t2);

        TextView gift = new TextView(a);
        gift.setText(R.string.bday_send_gift);
        gift.setTextSize(13);
        gift.setTypeface(gift.getTypeface(), Typeface.BOLD);
        gift.setTextColor(Color.WHITE);
        gift.setGravity(Gravity.CENTER);
        gift.setPadding(SettingsUi.dp(a, 14), 0, SettingsUi.dp(a, 14), 0);
        GradientDrawable gb = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFFEC4899, 0xFFF97316});
        gb.setCornerRadius(SettingsUi.dp(a, 14));
        gift.setBackground(gb);
        AnimUtils.pressScale(gift);
        gift.setOnClickListener(v -> GiftFlow.openShop(a, p.userId, p.name));
        c.addView(gift, new LinearLayout.LayoutParams(-2, SettingsUi.dp(a, 36)));

        c.setOnClickListener(v -> {
            android.content.Intent i = new android.content.Intent(a, com.talksy.messenger.ui.UserProfileActivity.class);
            i.putExtra("user_id", p.userId);
            i.putExtra("user_name", p.name);
            a.startActivity(i);
            AnimUtils.forward(a);
        });
        AnimUtils.pressScale(c);
        return c;
    }
}
