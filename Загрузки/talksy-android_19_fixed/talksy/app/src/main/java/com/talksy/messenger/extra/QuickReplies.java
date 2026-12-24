package com.talksy.messenger.extra;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.widget.EditText;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

/** Быстрые ответы: список своих фраз, вставляются в поле ввода долгим нажатием на скрепку. */
public final class QuickReplies {
    private QuickReplies() {}

    private static final String[] DEF = {"Привет! Я немного занят, отвечу позже", "Ок, договорились 👍", "Спасибо!", "Перезвоню чуть позже"};

    public static List<String> get(Context c) {
        List<String> out = new ArrayList<>();
        String raw = XPrefs.getStr(c, "qr", null);
        if (raw == null) { for (String s : DEF) out.add(s); return out; }
        JSONArray a = XPrefs.getArr(c, "qr");
        for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        return out;
    }

    public static void save(Context c, List<String> l) {
        JSONArray a = new JSONArray();
        for (String s : l) a.put(s);
        XPrefs.putArr(c, "qr", a);
        XAch.check(c);
    }

    public static void show(final Activity a, final EditText inp) {
        final List<String> l = get(a);
        final String[] items = new String[l.size() + 1];
        for (int i = 0; i < l.size(); i++) items[i] = l.get(i);
        items[l.size()] = "Изменить список…";
        new AlertDialog.Builder(a).setTitle("Быстрые ответы").setItems(items, (d, i) -> {
            if (i == l.size()) { XUi.open(a, QuickRepliesActivity.class); return; }
            String cur = inp.getText().toString();
            inp.setText(cur.isEmpty() ? l.get(i) : cur + " " + l.get(i));
            inp.setSelection(inp.getText().length());
        }).show();
    }
}
