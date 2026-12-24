package com.talksy.messenger.ui;

import android.app.Activity;
import android.text.InputType;
import android.widget.EditText;

import com.talksy.messenger.net.ApiClient;

import org.json.JSONObject;

public final class NumberChange {
    private NumberChange() {}

    public static void showMenu(Activity a, ApiClient api, String current, Runnable onChanged) {
        CharSequence[] items = {com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_82ae50e2), com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_4c763de9)};
        new TDialog.Builder(a).setTitle(current == null || current.isEmpty() ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_1bb3d154) : current).setItems(items, (d, which) -> {
            if (which == 0) NumbersUi.copy(a, "number", current == null ? "" : current);
            else askNew(a, api, onChanged);
        }).show();
    }

    private static void askNew(Activity a, ApiClient api, Runnable onChanged) {
        EditText number = NumbersUi.field(a, "+888 0000 0000", InputType.TYPE_CLASS_PHONE);
        EditText pw = NumbersUi.field(a, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_a2e54a73), NumbersUi.PASSWORD);
        EditText pin = NumbersUi.field(a, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_8eea520d), NumbersUi.PIN);
        android.widget.LinearLayout form = NumbersUi.form(a, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_16e43ee8)
                + com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_bcffc58c), number, pw, pin);
        new TDialog.Builder(a).setTitle(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_4c763de9)).setView(form)
                .setPositiveButton(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_9d809f88), (d, w) -> {
                    JSONObject b = new JSONObject();
                    try { b.put("number", number.getText().toString().trim()); b.put("password", pw.getText().toString()); b.put("pin", pin.getText().toString().trim()); }
                    catch (Exception ignored) {}
                    api.economyPost("/me/number/change", b, (ok, json, err) -> {
                        if (!ok) { EconomyUi.toast(a, err != null ? err : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_d6a077ef)); return; }
                        EconomyUi.toast(a, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_65dce25c));
                        if (onChanged != null) onChanged.run();
                    });
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }
}
