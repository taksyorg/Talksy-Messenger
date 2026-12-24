package com.talksy.messenger.ui;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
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

/** Все версии приложения, которые лежат на сервере: обновиться или откатиться на любую из них. */
public class ReleasesActivity extends BaseActivity {
    private LinearLayout list;
    private ApiClient api;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        api = new ApiClient(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ContextCompat.getColor(this, R.color.bg));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(SettingsUi.dp(this, 6), 0, 0, 0);
        bar.setBackgroundColor(ContextCompat.getColor(this, R.color.bg2));
        bar.setElevation(SettingsUi.dp(this, 2));
        ImageButton back = new ImageButton(this);
        back.setBackgroundResource(R.drawable.ripple_item_round);
        back.setImageResource(R.drawable.ic_back);
        back.setOnClickListener(v -> { finish(); AnimUtils.back(this); });
        AnimUtils.pressScale(back);
        bar.addView(back, new LinearLayout.LayoutParams(SettingsUi.dp(this, 40), SettingsUi.dp(this, 40)));
        TextView title = new TextView(this);
        title.setText(R.string.rel_title);
        title.setTextColor(ContextCompat.getColor(this, R.color.text1));
        title.setTextSize(16);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.setMarginStart(SettingsUi.dp(this, 8));
        bar.addView(title, tlp);
        root.addView(bar, new LinearLayout.LayoutParams(-1, SettingsUi.dp(this, 58)));

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = SettingsUi.dp(this, 14);
        list.setPadding(pad, pad, pad, pad * 2);
        scroll.addView(list, new ViewGroup.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        load();
    }

    private TextView note(String t) {
        TextView n = SettingsUi.note(this, t);
        return n;
    }

    private void load() {
        list.removeAllViews();
        list.addView(note(getString(R.string.rel_loading)));
        api.supportGet("/app/releases?code=" + UpdateChecker.currentCode(this), (ok, json, err) -> {
            if (isFinishing()) return;
            list.removeAllViews();
            if (!ok || json == null) {
                list.addView(note(err != null ? err : getString(R.string.error_generic)));
                return;
            }
            list.addView(note(getString(R.string.rel_intro, UpdateChecker.currentName(this), UpdateChecker.currentCode(this))));
            JSONArray arr = json.optJSONArray("releases");
            if (arr == null || arr.length() == 0) { list.addView(note(getString(R.string.rel_empty))); return; }
            for (int i = 0; i < arr.length(); i++) list.addView(card(arr.optJSONObject(i)));
        });
    }

    private TextView chip(String text, int color) {
        TextView c = new TextView(this);
        c.setText(text);
        c.setTextSize(11);
        c.setTextColor(android.graphics.Color.WHITE);
        c.setTypeface(c.getTypeface(), Typeface.BOLD);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(SettingsUi.dp(this, 10));
        g.setColor(color);
        c.setBackground(g);
        c.setPadding(SettingsUi.dp(this, 8), SettingsUi.dp(this, 2), SettingsUi.dp(this, 8), SettingsUi.dp(this, 2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginStart(SettingsUi.dp(this, 8));
        c.setLayoutParams(lp);
        return c;
    }

    private View card(final JSONObject r) {
        LinearLayout card = SettingsUi.card(this);
        int p = SettingsUi.dp(this, 16);
        card.setPadding(p, p, p, p);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(this);
        name.setText("Talksy " + r.optString("name"));
        name.setTextColor(ContextCompat.getColor(this, R.color.text1));
        name.setTextSize(18);
        name.setTypeface(name.getTypeface(), Typeface.BOLD);
        head.addView(name);
        final boolean installed = r.optBoolean("installed");
        final boolean downgrade = r.optBoolean("downgrade");
        if (r.optBoolean("latest")) head.addView(chip(getString(R.string.rel_latest), ContextCompat.getColor(this, R.color.ok)));
        if (installed) head.addView(chip(getString(R.string.rel_installed), ContextCompat.getColor(this, R.color.accent)));
        card.addView(head);

        StringBuilder meta = new StringBuilder();
        String date = r.optString("date");
        if (!date.isEmpty()) meta.append(date).append(" • ");
        meta.append(SettingsUi.bytes(r.optLong("size"))).append(" • build ").append(r.optLong("code"));
        TextView m = new TextView(this);
        m.setText(meta.toString());
        m.setTextColor(ContextCompat.getColor(this, R.color.text2));
        m.setTextSize(12);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-2, -2);
        mp.topMargin = SettingsUi.dp(this, 4);
        card.addView(m, mp);

        String notes = r.optString("notes");
        if (!notes.isEmpty()) {
            TextView n = new TextView(this);
            n.setText(notes);
            n.setTextColor(ContextCompat.getColor(this, R.color.text1));
            n.setTextSize(14);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-2, -2);
            np.topMargin = SettingsUi.dp(this, 10);
            card.addView(n, np);
        }

        TextView btn = new TextView(this);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(15);
        btn.setTypeface(btn.getTypeface(), Typeface.BOLD);
        btn.setPadding(0, SettingsUi.dp(this, 12), 0, SettingsUi.dp(this, 12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(SettingsUi.dp(this, 22));
        if (installed) {
            btn.setText(R.string.rel_installed);
            btn.setTextColor(ContextCompat.getColor(this, R.color.text2));
            bg.setColor(ContextCompat.getColor(this, R.color.bg3));
        } else if (downgrade) {
            btn.setText(R.string.rel_rollback);
            btn.setTextColor(ContextCompat.getColor(this, R.color.err));
            bg.setColor(ContextCompat.getColor(this, R.color.bg3));
            bg.setStroke(SettingsUi.dp(this, 1), ContextCompat.getColor(this, R.color.err));
            btn.setOnClickListener(v -> new TDialog.Builder(this)
                    .setTitle(R.string.rel_downgrade_title)
                    .setMessage(getString(R.string.rel_downgrade_msg, r.optString("name")))
                    .setPositiveButton(R.string.rel_downgrade_go, (d, w) -> UpdateChecker.downloadRelease(this, api, r))
                    .setNegativeButton(R.string.cancel, null)
                    .show());
        } else {
            btn.setText(R.string.rel_update);
            btn.setTextColor(android.graphics.Color.WHITE);
            bg.setColor(ContextCompat.getColor(this, R.color.accent));
            btn.setOnClickListener(v -> UpdateChecker.downloadRelease(this, api, r));
        }
        btn.setBackground(bg);
        if (!installed) AnimUtils.pressScale(btn);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = SettingsUi.dp(this, 14);
        card.addView(btn, bp);
        return card;
    }
}
