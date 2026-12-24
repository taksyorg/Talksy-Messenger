package com.talksy.messenger.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.AvatarLoader;
import com.talksy.messenger.ui.widget.SettingsUi;

import org.json.JSONArray;
import org.json.JSONObject;

/** «Лидеры»: кто больше всех отправил валюты под этим постом (только те, кто разрешил показ). */
public final class TipLeadersSheet {
    private TipLeadersSheet() {}

    public static void show(Activity a, ApiClient api, long gid, long pid) {
        BottomSheetDialog d = new BottomSheetDialog(a);
        int pad = SettingsUi.dp(a, 18);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(ContextCompat.getColor(a, R.color.bg));
        TextView title = new TextView(a);
        title.setText(R.string.tip_leaders_title);
        title.setTextSize(19);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setTextColor(ContextCompat.getColor(a, R.color.text1));
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));
        TextView total = new TextView(a);
        total.setTextSize(13);
        total.setGravity(Gravity.CENTER);
        total.setTextColor(ContextCompat.getColor(a, R.color.text2));
        root.addView(total, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView sv = new ScrollView(a);
        sv.addView(list);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = SettingsUi.dp(a, 10);
        root.addView(sv, sp);
        TextView empty = new TextView(a);
        empty.setText(R.string.tip_leaders_empty);
        empty.setGravity(Gravity.CENTER);
        empty.setTextColor(ContextCompat.getColor(a, R.color.text2));
        empty.setPadding(0, SettingsUi.dp(a, 24), 0, SettingsUi.dp(a, 24));
        empty.setVisibility(View.GONE);
        root.addView(empty);
        d.setContentView(root);
        d.show();

        api.supportGet("/tips/post?group_id=" + gid + "&post_id=" + pid, (ok, json, err) -> {
            if (!ok || json == null || a.isFinishing()) { empty.setVisibility(View.VISIBLE); return; }
            total.setText(EconomyUi.icon(a, a.getString(R.string.tip_leaders_total, EconomyUi.amount(json.optLong("total")), json.optInt("count")), 14));
            JSONArray arr = json.optJSONArray("leaders");
            if (arr == null || arr.length() == 0) { empty.setVisibility(View.VISIBLE); return; }
            String[] medals = {"🥇", "🥈", "🥉"};
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                LinearLayout row = new LinearLayout(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, SettingsUi.dp(a, 8), 0, SettingsUi.dp(a, 8));
                TextView rank = new TextView(a);
                rank.setText(i < 3 ? medals[i] : String.valueOf(i + 1));
                rank.setTextSize(i < 3 ? 22 : 15);
                rank.setGravity(Gravity.CENTER);
                rank.setTextColor(ContextCompat.getColor(a, R.color.text2));
                row.addView(rank, new LinearLayout.LayoutParams(SettingsUi.dp(a, 34), -2));
                ImageView av = new ImageView(a);
                av.setScaleType(ImageView.ScaleType.CENTER_CROP);
                GradientDrawable ph = new GradientDrawable();
                ph.setShape(GradientDrawable.OVAL);
                ph.setColor(0x33F59E0B);
                av.setBackground(ph);
                av.setClipToOutline(true);
                av.setOutlineProvider(new android.view.ViewOutlineProvider() {
                    @Override public void getOutline(View v, android.graphics.Outline out) { out.setOval(0, 0, v.getWidth(), v.getHeight()); }
                });
                LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(SettingsUi.dp(a, 38), SettingsUi.dp(a, 38));
                ap.setMarginEnd(SettingsUi.dp(a, 12));
                row.addView(av, ap);
                String url = o.optString("avatar_url");
                if (!url.isEmpty()) AvatarLoader.loadRaw(url.startsWith("http") ? url : api.getBaseUrl() + url, 96, bmp -> { if (bmp != null) av.setImageBitmap(bmp); });
                TextView name = new TextView(a);
                name.setText(o.optString("name"));
                name.setTextSize(15);
                name.setTextColor(ContextCompat.getColor(a, R.color.text1));
                row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
                TextView sum = new TextView(a);
                EconomyUi.setAmount(sum, o.optLong("amount"));
                sum.setTextSize(14);
                sum.setTypeface(sum.getTypeface(), Typeface.BOLD);
                sum.setTextColor(0xFFF59E0B);
                row.addView(sum);
                final long uid = o.optLong("user_id");
                row.setOnClickListener(v -> {
                    android.content.Intent in = new android.content.Intent(a, UserProfileActivity.class);
                    in.putExtra("user_id", uid);
                    in.putExtra("user_name", o.optString("name"));
                    a.startActivity(in);
                });
                list.addView(row);
            }
        });
    }
}
