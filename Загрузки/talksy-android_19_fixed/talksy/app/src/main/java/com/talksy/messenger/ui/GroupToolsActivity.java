package com.talksy.messenger.ui;

import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.GroupTools;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.widget.SettingsUi;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.DateFormat;
import java.util.Date;

/** Инструменты группы/канала для владельца и админов: медленный режим, антиспам, приветствие, защита, автоудаление, журнал. */
public class GroupToolsActivity extends BaseActivity {
    public static final String EXTRA_GROUP_ID = "group_id";
    private ApiClient api;
    private long gid;
    private LinearLayout content;
    private GroupTools.State st;

    private static final int[] SLOW = {0, 10, 30, 60, 300, 900, 3600};
    private static final int[] AUTO = {0, 3600, 86400, 604800, 2592000};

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
        int d8 = SettingsUi.dp(this, 8);
        bar.setPadding(d8, d8 - 2, d8, d8 - 2);
        android.widget.ImageButton back = new android.widget.ImageButton(this);
        back.setBackgroundResource(R.drawable.ripple_item_round);
        back.setImageResource(R.drawable.ic_back);
        back.setOnClickListener(v -> { finish(); AnimUtils.back(this); });
        bar.addView(back, new LinearLayout.LayoutParams(SettingsUi.dp(this, 44), SettingsUi.dp(this, 44)));
        TextView t = new TextView(this);
        t.setText(R.string.gt_title);
        t.setTextSize(19);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setTextColor(ContextCompat.getColor(this, R.color.text1));
        bar.addView(t);
        root.addView(bar);
        ScrollView sv = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(SettingsUi.dp(this, 12), d8, SettingsUi.dp(this, 12), SettingsUi.dp(this, 24));
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
    }

    @Override protected void onResume() { super.onResume(); reload(); }

    private void reload() {
        GroupTools.load(api, gid, (ok, s) -> {
            if (isFinishing() || !ok) return;
            st = s;
            render();
        });
    }

    private void save(String key, Object value) {
        JSONObject o = new JSONObject();
        try { o.put(key, value); } catch (Exception ignored) {}
        GroupTools.saveSettings(api, gid, o, (ok, j, err) -> {
            if (!ok) Toast.makeText(this, err != null ? err : getString(R.string.profile_save_failed), Toast.LENGTH_LONG).show();
            reload();
        });
    }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = SettingsUi.dp(this, 10);
        return lp;
    }

    private static String dur(android.content.Context c, int s) {
        if (s == 0) return c.getString(R.string.gt_off);
        if (s < 60) return c.getString(R.string.gt_sec, s);
        if (s < 3600) return c.getString(R.string.gt_min, s / 60);
        if (s < 86400) return c.getString(R.string.gt_hour, s / 3600);
        return c.getString(R.string.gt_day, s / 86400);
    }

    private void choice(int title, int[] values, int current, String key) {
        CharSequence[] labels = new CharSequence[values.length];
        int sel = 0;
        for (int i = 0; i < values.length; i++) { labels[i] = dur(this, values[i]); if (values[i] == current) sel = i; }
        new TDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(labels, sel, (dd, which) -> { dd.dismiss(); save(key, values[which]); })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void textEdit(int title, String current, String key, boolean multiline) {
        EditText et = new EditText(this);
        et.setText(current);
        et.setInputType(InputType.TYPE_CLASS_TEXT | (multiline ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        et.setMinLines(multiline ? 3 : 1);
        et.setGravity(Gravity.TOP);
        LinearLayout box = new LinearLayout(this);
        int p = SettingsUi.dp(this, 20);
        box.setPadding(p, p / 2, p, 0);
        box.addView(et, new LinearLayout.LayoutParams(-1, -2));
        new TDialog.Builder(this).setTitle(title).setView(box)
                .setPositiveButton(R.string.save, (dd, w) -> save(key, et.getText().toString()))
                .setNegativeButton(R.string.cancel, null).show();
    }

    private View toggleRow(String icon, int title, int sub, boolean on, String key) {
        Switch sw = new Switch(this);
        sw.setChecked(on);
        SettingsUi.Row r = SettingsUi.styledRow(this, icon, getString(title), getString(sub), sw, null);
        sw.setOnCheckedChangeListener((b, v) -> save(key, v));
        r.view.setOnClickListener(v -> sw.toggle());
        return r.view;
    }

    private View valueRow(String icon, int title, int sub, String value, View.OnClickListener click) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(ContextCompat.getColor(this, R.color.accent));
        v.setTextSize(14);
        return SettingsUi.styledRow(this, icon, getString(title), sub == 0 ? null : getString(sub), v, click).view;
    }

    private void render() {
        content.removeAllViews();
        LinearLayout c1 = SettingsUi.card(this);
        c1.addView(valueRow("secure_chat", R.string.gt_slow, R.string.gt_slow_sub, dur(this, st.slowMode), v -> choice(R.string.gt_slow, SLOW, st.slowMode, "slow_mode")));
        SettingsUi.divider(c1);
        c1.addView(toggleRow("security_check", R.string.gt_block_links, R.string.gt_block_links_sub, st.blockLinks, "block_links"));
        SettingsUi.divider(c1);
        c1.addView(valueRow("hide", R.string.gt_banned, R.string.gt_banned_sub, st.bannedWords.isEmpty() ? getString(R.string.gt_off) : "✓",
                v -> textEdit(R.string.gt_banned, st.bannedWords, "banned_words", true)));
        content.addView(c1, gap());

        LinearLayout c2 = SettingsUi.card(this);
        c2.addView(valueRow("edit", R.string.gt_welcome, R.string.gt_welcome_sub, st.welcome.isEmpty() ? getString(R.string.gt_off) : "✓",
                v -> textEdit(R.string.gt_welcome, st.welcome, "welcome", true)));
        SettingsUi.divider(c2);
        c2.addView(valueRow("save", R.string.gt_rules, R.string.gt_rules_sub, st.rules.isEmpty() ? getString(R.string.gt_off) : "✓",
                v -> textEdit(R.string.gt_rules, st.rules, "rules", true)));
        content.addView(c2, gap());

        LinearLayout c3 = SettingsUi.card(this);
        c3.addView(toggleRow("edit", R.string.gt_signatures, R.string.gt_signatures_sub, st.signatures, "signatures"));
        SettingsUi.divider(c3);
        c3.addView(toggleRow("secure_chat", R.string.gt_protect, R.string.gt_protect_sub, st.protectContent, "protect_content"));
        SettingsUi.divider(c3);
        c3.addView(valueRow("delete", R.string.gt_autodelete, R.string.gt_autodelete_sub, dur(this, st.autoDelete), v -> choice(R.string.gt_autodelete, AUTO, st.autoDelete, "auto_delete")));
        content.addView(c3, gap());

        content.addView(SettingsUi.header(this, getString(R.string.gt_scheduled)), gap());
        LinearLayout sch = SettingsUi.card(this);
        content.addView(sch);
        api.supportGet("/gtools/" + gid + "/scheduled", (ok, j, e) -> {
            if (isFinishing()) return;
            JSONArray a = ok && j != null ? j.optJSONArray("items") : null;
            if (a == null || a.length() == 0) { sch.addView(note(R.string.gt_scheduled_empty)); return; }
            DateFormat df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                TextView x = new TextView(this);
                x.setText("⏰ " + df.format(new Date((long) (o.optDouble("send_at") * 1000))) + "\n" + o.optString("text"));
                x.setTextColor(ContextCompat.getColor(this, R.color.text1));
                x.setPadding(SettingsUi.dp(this, 16), SettingsUi.dp(this, 10), SettingsUi.dp(this, 16), SettingsUi.dp(this, 10));
                final long id = o.optLong("id");
                x.setOnClickListener(v -> new TDialog.Builder(this).setTitle(R.string.gt_cancel_sched)
                        .setPositiveButton(R.string.gt_cancel_yes, (dd, w) -> api.supportPost("/gtools/" + gid + "/scheduled/" + id + "/cancel", new JSONObject(), (k, r, er) -> reload()))
                        .setNegativeButton(R.string.cancel, null).show());
                sch.addView(x);
            }
        });

        content.addView(SettingsUi.header(this, getString(R.string.gt_log)), gap());
        LinearLayout log = SettingsUi.card(this);
        content.addView(log);
        api.supportGet("/gtools/" + gid + "/log?limit=30", (ok, j, e) -> {
            if (isFinishing()) return;
            JSONArray a = ok && j != null ? j.optJSONArray("log") : null;
            if (a == null || a.length() == 0) { log.addView(note(R.string.gt_log_empty)); return; }
            DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                TextView x = new TextView(this);
                x.setText(df.format(new Date((long) (o.optDouble("time") * 1000))) + " · " + o.optString("actor") + " · " + o.optString("action") + " " + o.optString("details"));
                x.setTextSize(12);
                x.setTextColor(ContextCompat.getColor(this, R.color.text2));
                x.setPadding(SettingsUi.dp(this, 16), SettingsUi.dp(this, 6), SettingsUi.dp(this, 16), SettingsUi.dp(this, 6));
                log.addView(x);
            }
        });
    }

    private TextView note(int res) {
        TextView x = new TextView(this);
        x.setText(res);
        x.setTextColor(ContextCompat.getColor(this, R.color.text2));
        x.setPadding(SettingsUi.dp(this, 16), SettingsUi.dp(this, 12), SettingsUi.dp(this, 16), SettingsUi.dp(this, 12));
        return x;
    }
}
