package com.talksy.messenger.extra;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.ui.widget.SettingsUi;

/** Общие кусочки интерфейса для новых экранов: шапка, переключатели, выбор из списка, ввод текста. */
public final class XUi {
    private XUi() {}

    public interface Str { void on(String s); }

    /** Ставит экран «шапка + прокрутка» и возвращает контейнер для содержимого. */
    public static LinearLayout page(final Activity a, String titleText) {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ContextCompat.getColor(a, R.color.bg));

        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(SettingsUi.dp(a, 6), 0, 0, 0);
        bar.setBackgroundColor(ContextCompat.getColor(a, R.color.bg2));
        bar.setElevation(SettingsUi.dp(a, 2));
        ImageButton back = new ImageButton(a);
        back.setBackgroundResource(R.drawable.ripple_item_round);
        back.setImageResource(R.drawable.ic_back);
        back.setOnClickListener(v -> { a.finish(); AnimUtils.back(a); });
        AnimUtils.pressScale(back);
        bar.addView(back, new LinearLayout.LayoutParams(SettingsUi.dp(a, 40), SettingsUi.dp(a, 40)));
        TextView title = new TextView(a);
        title.setText(titleText);
        title.setTextColor(ContextCompat.getColor(a, R.color.text1));
        title.setTextSize(16);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.setMarginStart(SettingsUi.dp(a, 8));
        bar.addView(title, tlp);
        root.addView(bar, new LinearLayout.LayoutParams(-1, SettingsUi.dp(a, 58)));

        ScrollView scroll = new ScrollView(a);
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = SettingsUi.dp(a, 14);
        list.setPadding(pad, pad, pad, pad * 2);
        scroll.addView(list, new ViewGroup.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        a.setContentView(root);
        return list;
    }

    public static SettingsUi.Row switchRow(Context c, String icon, String title, String sub, boolean on,
                                           android.widget.CompoundButton.OnCheckedChangeListener l) {
        final Switch sw = new Switch(c);
        sw.setChecked(on);
        final SettingsUi.Row r = SettingsUi.styledRow(c, icon, title, sub, sw, null);
        r.view.setClickable(true);
        r.view.setOnClickListener(v -> sw.toggle());
        sw.setOnCheckedChangeListener(l);
        return r;
    }

    /** Строка с выбором из списка; значение хранится в XPrefs под ключом key. */
    public static SettingsUi.Row choiceRow(final Activity a, final String title, final String[] labels, final String[] vals,
                                           final String key, final String def, final Runnable after) {
        String cur = XPrefs.getStr(a, key, def);
        String shown = labels[0];
        for (int i = 0; i < vals.length; i++) if (vals[i].equals(cur)) shown = labels[i];
        final SettingsUi.Row r = SettingsUi.row(a, null, title, null, shown, null);
        r.view.setOnClickListener(v -> new AlertDialog.Builder(a).setTitle(title).setItems(labels, (d, i) -> {
            XPrefs.putStr(a, key, vals[i]);
            r.value.setText(labels[i]);
            if (after != null) after.run();
        }).show());
        return r;
    }

    public static void input(Activity a, String title, String hint, String init, boolean multi, final Str cb) {
        final EditText et = new EditText(a);
        et.setHint(hint);
        if (init != null) et.setText(init);
        int type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES;
        if (multi) { type |= InputType.TYPE_TEXT_FLAG_MULTI_LINE; et.setMinLines(3); et.setGravity(Gravity.TOP | Gravity.START); }
        et.setInputType(type);
        FrameLayout fl = new FrameLayout(a);
        int p = SettingsUi.dp(a, 20);
        fl.setPadding(p, SettingsUi.dp(a, 8), p, 0);
        fl.addView(et, new FrameLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(a).setTitle(title).setView(fl)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> cb.on(et.getText().toString().trim()))
                .show();
    }

    public static String dur(int sec) {
        int h = sec / 3600, m = (sec % 3600) / 60;
        if (h > 0) return h + " ч " + m + " мин";
        if (m > 0) return m + " мин";
        return sec + " сек";
    }

    public static void open(Activity a, Class<?> cls) {
        a.startActivity(new android.content.Intent(a, cls));
        AnimUtils.forward(a);
    }
}
