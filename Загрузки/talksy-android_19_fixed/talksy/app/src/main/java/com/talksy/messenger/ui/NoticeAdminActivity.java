package com.talksy.messenger.ui;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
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

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Рассылки для админа: список всех уведомлений (в том числе запланированных),
 * редактор с типом, текстом, кнопкой действия, аудиторией и временем отправки по Москве.
 */
public class NoticeAdminActivity extends BaseActivity {

    private static final TimeZone MSK = TimeZone.getTimeZone("Europe/Moscow");
    private static final String[] KINDS = {"news", "security", "birthday", "system"};
    private final String[] KIND_NAMES = {com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_30198e9f), com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_d4fab139), com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_bf1a203b), com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_3ac98f27)};
    private static final String[] ACTIONS = {"", "gift", "profile", "link"};
    private final String[] ACTION_NAMES = {com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_514e4bd9), com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_232b9b16), com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_eb0b9b0d), com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_046e475e)};

    private ApiClient api;
    private LinearLayout root;
    private LinearLayout listBox;
    private final List<JSONObject> items = new ArrayList<>();

    // состояние редактора
    private long editId;
    private int kindIdx, actionIdx;
    private long sendAtMs;
    private EditText fTitle, fBody, fArg, fLabel, fAudience, fUser, fAge, fGift;
    private android.widget.CheckBox cbCelebrate;
    private LinearLayout extraBox;
    private TextView whenView;
    private LinearLayout kindRow, actionRow;

    private int dp(float v) { return SettingsUi.dp(this, v); }
    private int c(int res) { return ContextCompat.getColor(this, res); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        api = new ApiClient(this);
        showList();
    }

    @Override
    public void onBackPressed() {
        if (editorOpen) { showList(); return; }
        super.onBackPressed();
        AnimUtils.back(this);
    }

    private boolean editorOpen;

    private LinearLayout bar(String title, View.OnClickListener back, View extra) {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(6), dp(8), dp(6));
        ImageButton bk = new ImageButton(this);
        bk.setBackgroundResource(R.drawable.ripple_item_round);
        bk.setImageResource(R.drawable.ic_back);
        bk.setOnClickListener(back);
        bar.addView(bk, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(18);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setTextColor(c(R.color.text1));
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        if (extra != null) bar.addView(extra);
        return bar;
    }

    private TextView pill(String text, boolean accent) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(14);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(accent ? Color.WHITE : c(R.color.text1));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(accent ? c(R.color.accent) : 0x22808090);
        t.setBackground(g);
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        AnimUtils.pressScale(t);
        return t;
    }

    // ---------------- список ----------------

    private void showList() {
        editorOpen = false;
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(c(R.color.bg));
        TextView add = pill(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_d785fbc0), true);
        add.setOnClickListener(v -> openEditor(null));
        root.addView(bar(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_08a679f2), v -> { finish(); AnimUtils.back(this); }, add));

        ScrollView sv = new ScrollView(this);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(12), dp(4), dp(12), dp(24));
        sv.addView(listBox);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        renderList();
        load();
    }

    private void load() {
        api.supportGet("/notices/admin/list", (ok, json, err) -> {
            if (isFinishing() || editorOpen) return;
            if (!ok || json == null) {
                Toast.makeText(this, err != null ? err : getString(R.string.error_generic), Toast.LENGTH_SHORT).show();
                return;
            }
            items.clear();
            JSONArray a = json.optJSONArray("notices");
            if (a != null) for (int i = 0; i < a.length(); i++) items.add(a.optJSONObject(i));
            renderList();
        });
    }

    private void renderList() {
        listBox.removeAllViews();
        if (items.isEmpty()) {
            TextView e = new TextView(this);
            e.setText(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_dc126197));
            e.setTextColor(c(R.color.text2));
            e.setPadding(dp(8), dp(24), dp(8), 0);
            listBox.addView(e);
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("d MMM yyyy, HH:mm", new Locale("ru"));
        f.setTimeZone(MSK);
        for (JSONObject n : items) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_panel);
            card.setPadding(dp(16), dp(12), dp(16), dp(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(8);
            boolean sent = n.optBoolean("sent");
            TextView st = new TextView(this);
            long ms = (long) (n.optDouble("send_at") * 1000);
            st.setText((sent ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_6f900ee1) : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_05f0077c)) + f.format(new Date(ms)) + com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_de127f17));
            st.setTextSize(10);
            st.setLetterSpacing(0.06f);
            st.setTypeface(st.getTypeface(), Typeface.BOLD);
            st.setTextColor(sent ? 0xFF22C55E : 0xFFF59E0B);
            card.addView(st);
            TextView t = new TextView(this);
            String title = n.optString("title");
            t.setText(title.isEmpty() ? n.optString("body") : title);
            t.setTextSize(16);
            t.setMaxLines(2);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setTypeface(t.getTypeface(), Typeface.BOLD);
            t.setTextColor(c(R.color.text1));
            card.addView(t);
            String aud = n.optString("audience", "all");
            TextView s = new TextView(this);
            s.setText(("all".equals(aud) ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_13f05419) : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_a164a9d4) + aud.replace("users:", "")) + " · " + kindName(n.optString("kind")));
            s.setTextSize(12);
            s.setTextColor(c(R.color.text2));
            card.addView(s);
            card.setOnClickListener(v -> openEditor(n));
            AnimUtils.pressScale(card);
            listBox.addView(card, lp);
        }
    }

    private String kindName(String k) {
        for (int i = 0; i < KINDS.length; i++) if (KINDS[i].equals(k)) return KIND_NAMES[i];
        return KIND_NAMES[0];
    }

    // ---------------- редактор ----------------

    private EditText field(String hint, boolean multiline) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(c(R.color.text1));
        e.setHintTextColor(c(R.color.text2));
        e.setTextSize(15);
        e.setBackgroundResource(R.drawable.bg_pill);
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        if (multiline) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setMinLines(5);
            e.setGravity(Gravity.TOP);
        } else {
            e.setInputType(InputType.TYPE_CLASS_TEXT);
            e.setSingleLine(true);
        }
        return e;
    }

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s.toUpperCase(Locale.getDefault()));
        t.setTextSize(11);
        t.setLetterSpacing(0.08f);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setTextColor(c(R.color.accent));
        t.setPadding(dp(4), dp(16), 0, dp(6));
        return t;
    }

    private LinearLayout chips(String[] names, int selected, java.util.function.IntConsumer onPick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView t = pill(names[i], i == selected);
            t.setTextSize(13);
            t.setOnClickListener(v -> { onPick.accept(idx); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginEnd(dp(6));
            row.addView(t, lp);
        }
        return row;
    }

    private void refreshChips(LinearLayout row, String[] names, int selected, java.util.function.IntConsumer onPick) {
        row.removeAllViews();
        LinearLayout fresh = chips(names, selected, onPick);
        while (fresh.getChildCount() > 0) {
            View v = fresh.getChildAt(0);
            fresh.removeViewAt(0);
            row.addView(v, v.getLayoutParams());
        }
    }

    private void openEditor(JSONObject n) {
        editorOpen = true;
        editId = n == null ? 0 : n.optLong("id");
        kindIdx = 0;
        actionIdx = 0;
        sendAtMs = 0;
        if (n != null) {
            for (int i = 0; i < KINDS.length; i++) if (KINDS[i].equals(n.optString("kind"))) kindIdx = i;
            for (int i = 0; i < ACTIONS.length; i++) if (ACTIONS[i].equals(n.optString("action_type"))) actionIdx = i;
            sendAtMs = (long) (n.optDouble("send_at") * 1000);
        }

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(c(R.color.bg));
        TextView save = pill(sendAtMs > System.currentTimeMillis() ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_76efdb4d) : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_76dcf737), true);
        root.addView(bar(n == null ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_f0cbee24) : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_29f74d43), v -> showList(), save));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(16), 0, dp(16), dp(40));
        sv.addView(f);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        f.addView(label(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_d25691ca)));
        kindRow = new LinearLayout(this);
        android.widget.HorizontalScrollView hs1 = new android.widget.HorizontalScrollView(this);
        hs1.setHorizontalScrollBarEnabled(false);
        hs1.addView(kindRow);
        f.addView(hs1);
        refreshChips(kindRow, KIND_NAMES, kindIdx, this::pickKind);

        f.addView(label(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_a8504d51)));
        fTitle = field(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_d185072c), false);
        f.addView(fTitle);

        f.addView(label(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_93970437)));
        fBody = field(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_45b587aa), true);
        f.addView(fBody);

        extraBox = new LinearLayout(this);
        extraBox.setOrientation(LinearLayout.VERTICAL);
        extraBox.addView(label(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_00e15e6e)));
        fUser = field(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_9e3f1023), false);
        extraBox.addView(fUser);
        fAge = field(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_966ef2d8), false);
        fAge.setInputType(InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(-1, -2);
        ep.topMargin = dp(8);
        extraBox.addView(fAge, ep);
        fGift = field(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_9f322da6), false);
        extraBox.addView(fGift, ep);
        cbCelebrate = new android.widget.CheckBox(this);
        cbCelebrate.setText(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_965f2c24));
        cbCelebrate.setTextColor(c(R.color.text1));
        cbCelebrate.setChecked(true);
        LinearLayout.LayoutParams cbp = new LinearLayout.LayoutParams(-2, -2);
        cbp.topMargin = dp(8);
        extraBox.addView(cbCelebrate, cbp);
        TextView prev = pill(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_9d3f04b5), false);
        prev.setOnClickListener(v -> {
            int age = 0;
            try { age = Integer.parseInt(fAge.getText().toString().trim()); } catch (NumberFormatException ignored) {}
            String gift = fGift.getText().toString().trim();
            CelebrationActivity.launch(this, 0, fTitle.getText().toString().trim(), fBody.getText().toString().trim(),
                    age, fUser.getText().toString().trim().replace("@", ""), gift, true);
        });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2);
        pp.topMargin = dp(10);
        extraBox.addView(prev, pp);
        extraBox.setVisibility(kindIdx == 2 ? View.VISIBLE : View.GONE);
        f.addView(extraBox);

        f.addView(label(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_31e32f67)));
        actionRow = new LinearLayout(this);
        android.widget.HorizontalScrollView hs2 = new android.widget.HorizontalScrollView(this);
        hs2.setHorizontalScrollBarEnabled(false);
        hs2.addView(actionRow);
        f.addView(hs2);
        refreshChips(actionRow, ACTION_NAMES, actionIdx, this::pickAction);
        fArg = field(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_574b530c), false);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2);
        ap.topMargin = dp(8);
        f.addView(fArg, ap);
        fLabel = field(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_929df49e), false);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(-1, -2);
        lp2.topMargin = dp(8);
        f.addView(fLabel, lp2);

        f.addView(label(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_e9476ab1)));
        fAudience = field(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_9b80e697), false);
        f.addView(fAudience);

        f.addView(label(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_903dd956)));
        whenView = pill("", false);
        whenView.setOnClickListener(v -> pickWhen());
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-2, -2);
        f.addView(whenView, wp);
        TextView hint = new TextView(this);
        hint.setText(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_d1315d04));
        hint.setTextSize(12);
        hint.setTextColor(c(R.color.text2));
        hint.setPadding(dp(4), dp(6), 0, 0);
        f.addView(hint);

        if (n != null) {
            fTitle.setText(n.optString("title"));
            fBody.setText(n.optString("body"));
            fArg.setText(n.optString("action_arg"));
            fLabel.setText(n.optString("action_label"));
            String aud = n.optString("audience", "all");
            fAudience.setText("all".equals(aud) ? "" : aud.replace("users:", ""));
            JSONObject ex = n.optJSONObject("extra");
            if (ex != null) {
                fUser.setText(ex.optString("username"));
                int ag = ex.optInt("age", 0);
                fAge.setText(ag > 0 ? String.valueOf(ag) : "");
                fGift.setText(ex.optString("gift_id"));
                cbCelebrate.setChecked(ex.optBoolean("celebrate", true));
            }

            TextView del = pill(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_8c215ab3), false);
            del.setTextColor(0xFFFF5C6C);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-2, -2);
            dl.topMargin = dp(28);
            f.addView(del, dl);
            del.setOnClickListener(v -> confirmDelete());
        }
        updateWhen();

        save.setOnClickListener(v -> doSave(save));
        setContentView(root);
    }

    private void pickKind(int i) {
        kindIdx = i;
        if (extraBox != null) extraBox.setVisibility(i == 2 ? View.VISIBLE : View.GONE);
        refreshChips(kindRow, KIND_NAMES, kindIdx, this::pickKind);
    }

    private void pickAction(int i) {
        actionIdx = i;
        refreshChips(actionRow, ACTION_NAMES, actionIdx, this::pickAction);
    }

    private void updateWhen() {
        if (sendAtMs <= System.currentTimeMillis()) {
            whenView.setText(editId == 0 ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_e5b7b8ba) : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_f13c7552));
        } else {
            SimpleDateFormat f = new SimpleDateFormat("d MMMM yyyy, HH:mm", new Locale("ru"));
            f.setTimeZone(MSK);
            whenView.setText(f.format(new Date(sendAtMs)) + com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_de127f17));
        }
    }

    private void pickWhen() {
        Calendar cal = Calendar.getInstance(MSK);
        if (sendAtMs > System.currentTimeMillis()) cal.setTimeInMillis(sendAtMs);
        else cal.add(Calendar.HOUR_OF_DAY, 1);
        final Calendar pick = Calendar.getInstance(MSK);
        new DatePickerDialog(this, (dv, y, m, d) -> {
            pick.set(y, m, d, 0, 0, 0);
            new TimePickerDialog(this, (tv, h, min) -> {
                pick.set(Calendar.HOUR_OF_DAY, h);
                pick.set(Calendar.MINUTE, min);
                pick.set(Calendar.SECOND, 0);
                pick.set(Calendar.MILLISECOND, 0);
                sendAtMs = pick.getTimeInMillis();
                updateWhen();
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show();
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void doSave(TextView btn) {
        String title = fTitle.getText().toString().trim();
        String body = fBody.getText().toString().trim();
        if (title.isEmpty() && body.isEmpty()) {
            Toast.makeText(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_ac8c9c4e), Toast.LENGTH_SHORT).show();
            return;
        }
        String aud = fAudience.getText().toString().trim();
        JSONObject j = new JSONObject();
        try {
            if (editId > 0) j.put("id", editId);
            j.put("kind", KINDS[kindIdx]);
            j.put("title", title);
            j.put("body", body);
            j.put("action_type", ACTIONS[actionIdx]);
            j.put("action_arg", fArg.getText().toString().trim());
            j.put("action_label", fLabel.getText().toString().trim());
            j.put("audience", aud.isEmpty() ? "all" : "users:" + aud);
            j.put("send_at", sendAtMs > System.currentTimeMillis() ? sendAtMs / 1000.0 : 0);
            if (kindIdx == 2) {
                JSONObject ex = new JSONObject();
                ex.put("username", fUser.getText().toString().trim().replace("@", ""));
                String ageS = fAge.getText().toString().trim();
                if (!ageS.isEmpty()) ex.put("age", Integer.parseInt(ageS));
                ex.put("gift_id", fGift.getText().toString().trim());
                ex.put("celebrate", cbCelebrate.isChecked());
                j.put("extra", ex);
            }
        } catch (Exception ignored) {}
        btn.setEnabled(false);
        api.supportPost("/notices/admin/save", j, (ok, json, err) -> {
            if (isFinishing()) return;
            btn.setEnabled(true);
            if (!ok) {
                Toast.makeText(this, err != null ? err : getString(R.string.error_generic), Toast.LENGTH_LONG).show();
                return;
            }
            Toast.makeText(this, sendAtMs > System.currentTimeMillis() ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_307b94ae) : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_add0be79), Toast.LENGTH_SHORT).show();
            showList();
        });
    }

    private void confirmDelete() {
        new TDialog.Builder(this)
                .setTitle(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_463dc92f))
                .setMessage(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_58e5b11b))
                .setPositiveButton(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_86ea33ae), (d, w) -> {
                    JSONObject j = new JSONObject();
                    try { j.put("id", editId); } catch (Exception ignored) {}
                    api.supportPost("/notices/admin/delete", j, (ok, json, err) -> {
                        if (isFinishing()) return;
                        if (ok) showList();
                        else Toast.makeText(this, err != null ? err : getString(R.string.error_generic), Toast.LENGTH_SHORT).show();
                    });
                })
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }
}
