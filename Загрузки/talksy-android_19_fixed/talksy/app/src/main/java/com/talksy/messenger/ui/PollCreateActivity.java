package com.talksy.messenger.ui;

import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.Polls;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Создание опроса 2.0: описание, варианты, настройки, викторина, лимит по времени. */
public class PollCreateActivity extends EconomyScreen {
    public static final String EXTRA_GROUP_ID = "group_id";
    private static final int MAX_OPTS = 20;
    private static final int[] DURATIONS = {0, 300, 3600, 6 * 3600, 24 * 3600, 3 * 86400, 7 * 86400};

    private long groupId;
    private EditText question, description, explanation;
    private LinearLayout optionsBox;
    private final List<EditText> optionEdits = new ArrayList<>();
    private final List<CheckBox> correctBoxes = new ArrayList<>();
    private Switch swPublic, swMulti, swAdd, swRevote, swShuffle, swQuiz;
    private Spinner spDuration;
    private Button addOpt, create;
    private boolean sending;

    @Override protected String screenTitle() { return getString(R.string.poll_create_title); }

    private EditText field(int hintRes, int max, boolean multiline) {
        EditText e = new EditText(this);
        e.setHint(hintRes);
        e.setTextColor(EconomyUi.color(this, R.color.text1));
        e.setHintTextColor(EconomyUi.color(this, R.color.text3));
        e.setTextSize(15);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        e.setBackground(EconomyUi.round(this, EconomyUi.color(this, R.color.bg2), 12));
        e.setPadding(EconomyUi.dp(this, 14), EconomyUi.dp(this, 12), EconomyUi.dp(this, 14), EconomyUi.dp(this, 12));
        if (multiline) { e.setMinLines(2); e.setGravity(Gravity.TOP); }
        else e.setSingleLine(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(EconomyUi.dp(this, 14), EconomyUi.dp(this, 5), EconomyUi.dp(this, 14), EconomyUi.dp(this, 5));
        e.setLayoutParams(lp);
        return e;
    }

    private TextView header(int res) {
        TextView h = EconomyUi.text(this, getString(res), 13, R.color.text2, true);
        h.setPadding(EconomyUi.dp(this, 20), EconomyUi.dp(this, 14), 0, EconomyUi.dp(this, 2));
        return h;
    }

    private Switch toggle(LinearLayout parent, int titleRes, boolean on) {
        LinearLayout r = EconomyUi.row(this);
        r.setPadding(EconomyUi.dp(this, 20), EconomyUi.dp(this, 8), EconomyUi.dp(this, 16), EconomyUi.dp(this, 8));
        TextView t = EconomyUi.text(this, getString(titleRes), 15, R.color.text1, false);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(t);
        Switch s = new Switch(this);
        s.setChecked(on);
        r.addView(s);
        r.setOnClickListener(v -> s.toggle());
        parent.addView(r);
        return s;
    }

    @Override
    protected void onBuilt() {
        groupId = getIntent().getLongExtra(EXTRA_GROUP_ID, -1);
        question = field(R.string.poll_question_hint, 255, false);
        content.addView(header(R.string.poll_h_question));
        content.addView(question);
        description = field(R.string.poll_desc_hint, 1000, true);
        content.addView(description);

        content.addView(header(R.string.poll_h_options));
        optionsBox = new LinearLayout(this);
        optionsBox.setOrientation(LinearLayout.VERTICAL);
        content.addView(optionsBox);
        addOption(); addOption();
        addOpt = EconomyUi.button(this, getString(R.string.poll_add_option), false);
        LinearLayout.LayoutParams ao = new LinearLayout.LayoutParams(-1, EconomyUi.dp(this, 44));
        ao.setMargins(EconomyUi.dp(this, 14), EconomyUi.dp(this, 4), EconomyUi.dp(this, 14), EconomyUi.dp(this, 4));
        addOpt.setLayoutParams(ao);
        addOpt.setOnClickListener(v -> addOption());
        content.addView(addOpt);

        content.addView(header(R.string.poll_h_settings));
        swPublic = toggle(content, R.string.poll_set_public, false);
        swMulti = toggle(content, R.string.poll_set_multi, false);
        swAdd = toggle(content, R.string.poll_set_add, false);
        swRevote = toggle(content, R.string.poll_set_revote, true);
        swShuffle = toggle(content, R.string.poll_set_shuffle, false);
        swQuiz = toggle(content, R.string.poll_set_quiz, false);
        explanation = field(R.string.poll_expl_hint, 200, false);
        explanation.setVisibility(View.GONE);
        content.addView(explanation);
        swQuiz.setOnCheckedChangeListener((b, on) -> {
            explanation.setVisibility(on ? View.VISIBLE : View.GONE);
            for (CheckBox cb : correctBoxes) cb.setVisibility(on ? View.VISIBLE : View.GONE);
            if (on) { swAdd.setChecked(false); swRevote.setChecked(false); }
            swAdd.setEnabled(!on); swRevote.setEnabled(!on);
        });

        content.addView(header(R.string.poll_h_duration));
        spDuration = new Spinner(this);
        String[] names = {getString(R.string.poll_dur_none), getString(R.string.poll_dur_5m), getString(R.string.poll_dur_1h),
                getString(R.string.poll_dur_6h), getString(R.string.poll_dur_1d), getString(R.string.poll_dur_3d), getString(R.string.poll_dur_7d)};
        spDuration.setAdapter(new android.widget.ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.setMargins(EconomyUi.dp(this, 14), 0, EconomyUi.dp(this, 14), 0);
        spDuration.setLayoutParams(sl);
        content.addView(spDuration);

        create = EconomyUi.button(this, getString(R.string.poll_create_btn), true);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, EconomyUi.dp(this, 50));
        cl.setMargins(EconomyUi.dp(this, 14), EconomyUi.dp(this, 20), EconomyUi.dp(this, 14), EconomyUi.dp(this, 10));
        create.setLayoutParams(cl);
        create.setOnClickListener(v -> submit());
        AnimUtils.pressScale(create);
        content.addView(create);
    }

    private void addOption() {
        if (optionEdits.size() >= MAX_OPTS) return;
        final LinearLayout row = EconomyUi.row(this);
        final CheckBox cb = new CheckBox(this);
        cb.setVisibility(swQuiz != null && swQuiz.isChecked() ? View.VISIBLE : View.GONE);
        row.addView(cb);
        final EditText e = field(R.string.poll_option_hint, 100, false);
        ((LinearLayout.LayoutParams) e.getLayoutParams()).weight = 1f;
        ((LinearLayout.LayoutParams) e.getLayoutParams()).width = 0;
        row.addView(e);
        TextView x = EconomyUi.text(this, "✕", 16, R.color.text3, true);
        x.setPadding(EconomyUi.dp(this, 10), EconomyUi.dp(this, 10), EconomyUi.dp(this, 16), EconomyUi.dp(this, 10));
        x.setOnClickListener(v -> {
            if (optionEdits.size() <= 2) { e.setText(""); return; }
            optionEdits.remove(e); correctBoxes.remove(cb); optionsBox.removeView(row);
            if (addOpt != null) addOpt.setVisibility(View.VISIBLE);
        });
        row.addView(x);
        optionEdits.add(e); correctBoxes.add(cb);
        optionsBox.addView(row);
        if (optionEdits.size() >= MAX_OPTS && addOpt != null) addOpt.setVisibility(View.GONE);
        if (optionEdits.size() > 2) e.requestFocus();
    }

    private void submit() {
        if (sending) return;
        String q = question.getText().toString().trim();
        if (q.isEmpty()) { question.setError(getString(R.string.poll_err_question)); AnimUtils.shake(question); return; }
        try {
            JSONArray opts = new JSONArray();
            JSONArray correct = new JSONArray();
            int n = 0;
            for (int i = 0; i < optionEdits.size(); i++) {
                String t = optionEdits.get(i).getText().toString().trim();
                if (t.isEmpty()) continue;
                opts.put(t);
                if (swQuiz.isChecked() && correctBoxes.get(i).isChecked()) correct.put(n);
                n++;
            }
            if (n < 2) { EconomyUi.toast(this, getString(R.string.poll_err_options)); return; }
            if (swQuiz.isChecked() && correct.length() == 0) { EconomyUi.toast(this, getString(R.string.poll_err_correct)); return; }
            if (swQuiz.isChecked() && correct.length() > 1 && !swMulti.isChecked()) { EconomyUi.toast(this, getString(R.string.poll_err_correct_one)); return; }
            JSONObject b = new JSONObject();
            b.put("group_id", groupId);
            b.put("question", q);
            b.put("description", description.getText().toString().trim());
            b.put("options", opts);
            b.put("multiple", swMulti.isChecked());
            b.put("show_voters", swPublic.isChecked());
            b.put("allow_add", swAdd.isChecked());
            b.put("allow_revote", swRevote.isChecked());
            b.put("shuffle", swShuffle.isChecked());
            b.put("duration_s", DURATIONS[spDuration.getSelectedItemPosition()]);
            if (swQuiz.isChecked()) { b.put("quiz_correct", correct); b.put("explanation", explanation.getText().toString().trim()); }
            sending = true;
            create.setEnabled(false);
            Polls.create(api, b, (p, err) -> {
                sending = false;
                create.setEnabled(true);
                if (p == null) { EconomyUi.toast(this, err != null ? err : getString(R.string.poll_err_generic)); return; }
                setResult(RESULT_OK);
                finish();
                AnimUtils.back(this);
            });
        } catch (Exception e) {
            sending = false;
            EconomyUi.toast(this, getString(R.string.poll_err_generic));
        }
    }
}
