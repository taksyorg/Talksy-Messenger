package com.talksy.messenger.ui;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.Birthdays;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.widget.SettingsUi;

import java.util.Calendar;
import java.util.Locale;

/** Шторка выбора дня рождения: колёса день / месяц / год и приватность. */
public final class BirthdaySheet {
    private BirthdaySheet() {}

    private static final String[] MODES = {"contacts", "everyone", "nobody"};

    public static void show(Activity a, ApiClient api, Birthdays.Mine cur, Runnable onChanged) {
        BottomSheetDialog d = new BottomSheetDialog(a);
        int pad = SettingsUi.dp(a, 20);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(ContextCompat.getColor(a, R.color.bg));

        TextView cake = new TextView(a);
        cake.setText("🎂");
        cake.setTextSize(44);
        root.addView(cake);
        TextView title = new TextView(a);
        title.setText(R.string.bday_sheet_title);
        title.setTextSize(20);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        title.setTextColor(ContextCompat.getColor(a, R.color.text1));
        root.addView(title);

        Calendar now = Calendar.getInstance();
        int thisYear = now.get(Calendar.YEAR);
        final int[] state = {cur.set ? cur.day : now.get(Calendar.DAY_OF_MONTH), cur.set ? cur.month : now.get(Calendar.MONTH) + 1};
        // годы: 0 = «без года», далее от текущего вниз до 1920
        final int yearsCount = thisYear - 1920 + 2;
        String[] yearLabels = new String[yearsCount];
        yearLabels[0] = a.getString(R.string.bday_no_year);
        for (int i = 1; i < yearsCount; i++) yearLabels[i] = String.valueOf(thisYear - (i - 1));
        String[] months = new String[12];
        java.text.SimpleDateFormat mf = new java.text.SimpleDateFormat("LLLL", Locale.getDefault());
        Calendar mc = Calendar.getInstance();
        for (int i = 0; i < 12; i++) { mc.set(2000, i, 1); months[i] = mf.format(mc.getTime()); }

        LinearLayout wheels = new LinearLayout(a);
        wheels.setGravity(Gravity.CENTER);
        NumberPicker pd = new NumberPicker(a), pm = new NumberPicker(a), py = new NumberPicker(a);
        pd.setMinValue(1); pd.setMaxValue(31); pd.setValue(state[0]);
        pm.setMinValue(0); pm.setMaxValue(11); pm.setDisplayedValues(months); pm.setValue(state[1] - 1);
        py.setMinValue(0); py.setMaxValue(yearsCount - 1); py.setDisplayedValues(yearLabels);
        py.setValue(cur.set && cur.year != null ? Math.max(1, Math.min(yearsCount - 1, thisYear - cur.year + 1)) : 0);
        for (NumberPicker p : new NumberPicker[]{pd, pm, py}) {
            p.setWrapSelectorWheel(p != py);
            p.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        }
        Runnable fixDays = () -> {
            Integer y = py.getValue() == 0 ? null : thisYear - (py.getValue() - 1);
            int max = Birthdays.maxDay(pm.getValue() + 1, y == null ? Integer.valueOf(2000) : y);
            pd.setMaxValue(max);
        };
        pm.setOnValueChangedListener((p, o, n) -> fixDays.run());
        py.setOnValueChangedListener((p, o, n) -> fixDays.run());
        fixDays.run();
        wheels.addView(pd, new LinearLayout.LayoutParams(0, -2, 1f));
        wheels.addView(pm, new LinearLayout.LayoutParams(0, -2, 2f));
        wheels.addView(py, new LinearLayout.LayoutParams(0, -2, 1.5f));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-1, -2);
        wp.topMargin = SettingsUi.dp(a, 12);
        root.addView(wheels, wp);

        // подпись про приватность
        final String[] privacy = {cur.privacy == null ? "contacts" : cur.privacy};
        TextView note = new TextView(a);
        note.setTextSize(13);
        note.setGravity(Gravity.CENTER);
        note.setTextColor(ContextCompat.getColor(a, R.color.text2));
        Runnable setNote = () -> {
            int res = "everyone".equals(privacy[0]) ? R.string.bday_priv_note_everyone
                    : "nobody".equals(privacy[0]) ? R.string.bday_priv_note_nobody : R.string.bday_priv_note_contacts;
            String full = a.getString(res) + " " + a.getString(R.string.bday_priv_change);
            android.text.SpannableString sp = new android.text.SpannableString(full);
            int from = full.length() - a.getString(R.string.bday_priv_change).length();
            sp.setSpan(new android.text.style.ForegroundColorSpan(ContextCompat.getColor(a, R.color.accent)), from, full.length(), 0);
            note.setText(sp);
        };
        setNote.run();
        note.setOnClickListener(v -> {
            String[] labels = {a.getString(R.string.bday_priv_contacts), a.getString(R.string.bday_priv_everyone), a.getString(R.string.bday_priv_nobody)};
            int sel = 0;
            for (int i = 0; i < MODES.length; i++) if (MODES[i].equals(privacy[0])) sel = i;
            new TDialog.Builder(a).setTitle(R.string.bday_priv_title)
                    .setSingleChoiceItems(labels, sel, (dd, which) -> { privacy[0] = MODES[which]; setNote.run(); dd.dismiss(); })
                    .setNegativeButton(R.string.cancel, null).show();
        });
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = SettingsUi.dp(a, 14);
        root.addView(note, np);

        TextView save = new TextView(a);
        save.setText(R.string.save);
        save.setTextSize(16);
        save.setTypeface(save.getTypeface(), Typeface.BOLD);
        save.setTextColor(Color.WHITE);
        save.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFFEC4899, 0xFFF97316});
        g.setCornerRadius(SettingsUi.dp(a, 16));
        save.setBackground(g);
        AnimUtils.pressScale(save);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, SettingsUi.dp(a, 52));
        sp.topMargin = SettingsUi.dp(a, 16);
        root.addView(save, sp);
        save.setOnClickListener(v -> {
            int day = pd.getValue(), month = pm.getValue() + 1;
            Integer year = py.getValue() == 0 ? null : thisYear - (py.getValue() - 1);
            save.setEnabled(false);
            Birthdays.save(a, api, day, month, year, privacy[0], (ok, json, err) -> {
                save.setEnabled(true);
                if (!ok) { Toast.makeText(a, err != null ? err : a.getString(R.string.profile_save_failed), Toast.LENGTH_LONG).show(); return; }
                d.dismiss();
                if (onChanged != null) onChanged.run();
            });
        });

        if (cur.set) {
            TextView del = new TextView(a);
            del.setText(R.string.bday_remove);
            del.setTextSize(14);
            del.setTextColor(0xFFFF5C6C);
            del.setGravity(Gravity.CENTER);
            del.setPadding(0, SettingsUi.dp(a, 12), 0, SettingsUi.dp(a, 4));
            del.setOnClickListener(v -> Birthdays.clear(api, (ok, json, err) -> {
                if (!ok) return;
                d.dismiss();
                if (onChanged != null) onChanged.run();
            }));
            root.addView(del);
        }
        d.setContentView(root);
        d.show();
    }
}
