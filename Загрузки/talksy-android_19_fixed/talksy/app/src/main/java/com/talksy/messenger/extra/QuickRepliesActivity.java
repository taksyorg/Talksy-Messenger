package com.talksy.messenger.extra;

import android.app.AlertDialog;
import android.os.Bundle;
import android.widget.LinearLayout;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.ui.widget.SettingsUi;

import java.util.List;

/** Редактор быстрых ответов. */
public class QuickRepliesActivity extends BaseActivity {
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        list = XUi.page(this, "Быстрые ответы");
        draw();
    }

    private void draw() {
        list.removeAllViews();
        LinearLayout top = SettingsUi.card(this);
        top.addView(SettingsUi.styledRow(this, "add", "Добавить фразу", "Долгое нажатие на скрепку в чате открывает этот список", null, v ->
                XUi.input(this, "Новая фраза", "Текст", "", false, s -> {
                    if (s.isEmpty()) return;
                    List<String> l = QuickReplies.get(this);
                    l.add(s);
                    QuickReplies.save(this, l);
                    draw();
                })).view);
        list.addView(top);
        final List<String> l = QuickReplies.get(this);
        if (l.isEmpty()) { list.addView(SettingsUi.note(this, "Фраз нет. Добавьте первую.")); return; }
        LinearLayout card = SettingsUi.card(this);
        for (int i = 0; i < l.size(); i++) {
            final int idx = i;
            if (i > 0) SettingsUi.divider(card);
            SettingsUi.Row r = SettingsUi.row(this, null, l.get(i), null, "✕", v ->
                    new AlertDialog.Builder(this).setMessage("Удалить фразу?")
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(android.R.string.ok, (d, w) -> {
                                List<String> cur = QuickReplies.get(this);
                                if (idx < cur.size()) cur.remove(idx);
                                QuickReplies.save(this, cur);
                                draw();
                            }).show());
            r.title.setMaxLines(3);
            card.addView(r.view);
        }
        list.addView(card);
    }
}
