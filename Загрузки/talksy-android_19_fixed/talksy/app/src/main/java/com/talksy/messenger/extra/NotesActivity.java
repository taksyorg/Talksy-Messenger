package com.talksy.messenger.extra;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.ui.widget.SettingsUi;

import org.json.JSONArray;
import org.json.JSONObject;

/** Личный блокнот на этом устройстве (как «Заметки» в веб-версии). */
public class NotesActivity extends BaseActivity {
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        list = XUi.page(this, "Заметки");
        draw();
    }

    public static void add(Context c, String text) {
        try {
            JSONArray old = XPrefs.getArr(c, "notes");
            JSONArray out = new JSONArray();
            JSONObject o = new JSONObject();
            o.put("id", System.currentTimeMillis());
            o.put("t", text);
            o.put("at", System.currentTimeMillis());
            out.put(o);
            for (int i = 0; i < old.length() && i < 199; i++) out.put(old.get(i));
            XPrefs.putArr(c, "notes", out);
            XAch.check(c);
        } catch (Exception ignored) { }
    }

    private void draw() {
        list.removeAllViews();
        LinearLayout top = SettingsUi.card(this);
        top.addView(SettingsUi.styledRow(this, "add", "Новая заметка", "Видна только вам", null,
                v -> XUi.input(this, "Новая заметка", "Текст", "", true, s -> { if (!s.isEmpty()) { add(this, s); draw(); } })).view);
        list.addView(top);
        final JSONArray a = XPrefs.getArr(this, "notes");
        if (a.length() == 0) {
            TextView n = SettingsUi.note(this, "Пока пусто. Сюда можно сохранить любой текст.");
            list.addView(n);
            return;
        }
        LinearLayout card = SettingsUi.card(this);
        for (int i = 0; i < a.length(); i++) {
            final JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            if (i > 0) SettingsUi.divider(card);
            String t = o.optString("t");
            SettingsUi.Row r = SettingsUi.row(this, null, t.length() > 160 ? t.substring(0, 160) + "…" : t, XPrefs.fmtDate(o.optLong("at")), null,
                    v -> menu(o));
            r.title.setMaxLines(4);
            card.addView(r.view);
        }
        list.addView(card);
    }

    private void menu(final JSONObject o) {
        new AlertDialog.Builder(this).setItems(new String[]{"Копировать", "Изменить", "Удалить"}, (d, which) -> {
            if (which == 0) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("note", o.optString("t")));
                Toast.makeText(this, "Скопировано", Toast.LENGTH_SHORT).show();
            } else if (which == 1) {
                XUi.input(this, "Изменить заметку", "Текст", o.optString("t"), true, s -> {
                    if (s.isEmpty()) return;
                    try { o.put("t", s); save(o); } catch (Exception ignored) { }
                    draw();
                });
            } else {
                JSONArray a = XPrefs.getArr(this, "notes"), out = new JSONArray();
                for (int i = 0; i < a.length(); i++) { JSONObject x = a.optJSONObject(i); if (x != null && x.optLong("id") != o.optLong("id")) out.put(x); }
                XPrefs.putArr(this, "notes", out);
                draw();
            }
        }).show();
    }

    private void save(JSONObject changed) {
        JSONArray a = XPrefs.getArr(this, "notes"), out = new JSONArray();
        for (int i = 0; i < a.length(); i++) { JSONObject x = a.optJSONObject(i); out.put(x != null && x.optLong("id") == changed.optLong("id") ? changed : x); }
        XPrefs.putArr(this, "notes", out);
    }
}
