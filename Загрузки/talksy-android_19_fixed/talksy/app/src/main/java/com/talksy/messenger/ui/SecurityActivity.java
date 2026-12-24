package com.talksy.messenger.ui;

import android.content.Intent;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;

import org.json.JSONArray;
import org.json.JSONObject;

public class SecurityActivity extends EconomyScreen {
    private JSONObject sec;

    @Override protected String screenTitle() { return com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_18ede0e5); }
    @Override protected void onBuilt() { }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        api.economyGet("/me/security", (ok, s, err) -> {
            if (!ok) { content.removeAllViews(); content.addView(EconomyUi.text(this, err != null ? err : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_badc6064), 14, R.color.err, false)); return; }
            sec = s;
            api.economyGet("/me/login-history", (ok2, h, err2) -> render(ok2 ? h : null));
        });
    }

    private LinearLayout actionRow(String title, String sub, View.OnClickListener click) {
        LinearLayout c = EconomyUi.card(this);
        c.setClickable(true);
        c.addView(EconomyUi.text(this, title, 15, R.color.text1, true));
        if (sub != null && !sub.isEmpty()) c.addView(EconomyUi.text(this, sub, 12, R.color.text2, false));
        c.setOnClickListener(click);
        AnimUtils.pressScale(c);
        return c;
    }

    private void render(JSONObject history) {
        content.removeAllViews();
        boolean anon = sec.optBoolean("is_anon");
        boolean hasPw = sec.optBoolean("has_password");
        boolean hasEmail = sec.optBoolean("has_email");
        String username = sec.isNull("username") ? "" : sec.optString("username", "");

        LinearLayout info = EconomyUi.card(this);
        info.addView(EconomyUi.text(this, anon ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_a373a13a) : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_5b16fcdd), 12, R.color.text2, false));
        info.addView(EconomyUi.text(this, sec.optString("phone", ""), 17, R.color.text1, true));
        info.addView(EconomyUi.text(this, hasEmail ? sec.optString("email") : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_5baa43aa), 12, R.color.text3, false));
        content.addView(info);

        content.addView(actionRow(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_a79f8a52), username.isEmpty() ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_6ddd51c3) : username,
                v -> UsernameDialog.show(this, api, username, this::load)));

        if (hasPw) content.addView(actionRow(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_5e4fa6bd), com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_1f20fb9e), v -> changePassword()));

        if (hasEmail) {
            if (hasPw) content.addView(actionRow(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_22b7eda8), sec.optString("email"), v -> removeEmail()));
        } else {
            content.addView(actionRow(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_a44fb641), com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_9fc7f41b), v -> addEmail()));
        }

        if (hasPw) {
            LinearLayout c = EconomyUi.card(this);
            LinearLayout r = EconomyUi.row(this);
            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            left.addView(EconomyUi.text(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_d907d2fd), 15, R.color.text1, true));
            left.addView(EconomyUi.text(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_fb663b25), 12, R.color.text2, false));
            r.addView(left);
            Switch sw = new Switch(this);
            sw.setChecked(sec.optBoolean("extra_protection"));
            sw.setOnClickListener(v -> toggleProtection(sw.isChecked(), sw));
            r.addView(sw);
            c.addView(r);
            content.addView(c);
        }

        content.addView(actionRow(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_06d146f2), com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_a64648ef), v -> {
            startActivity(new Intent(this, DevicesActivity.class)); AnimUtils.forward(this);
        }));

        TextView h = EconomyUi.text(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_4aa74dcc), 14, R.color.text2, true);
        h.setPadding(EconomyUi.dp(this, 20), EconomyUi.dp(this, 14), 0, EconomyUi.dp(this, 4));
        content.addView(h);
        JSONArray arr = history == null ? null : history.optJSONArray("history");
        if (arr == null || arr.length() == 0) {
            TextView e = EconomyUi.text(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_0f6f6452), 13, R.color.text3, false);
            e.setPadding(EconomyUi.dp(this, 20), EconomyUi.dp(this, 4), 0, 0);
            content.addView(e);
            return;
        }
        LinearLayout list = EconomyUi.card(this);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject x = arr.optJSONObject(i);
            boolean ok = x.optBoolean("success");
            LinearLayout r = EconomyUi.row(this);
            r.setPadding(0, EconomyUi.dp(this, 8), 0, EconomyUi.dp(this, 8));
            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            String device = x.optString("device");
            left.addView(EconomyUi.text(this, device.isEmpty() ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_57788257) : device, 14, R.color.text1, false));
            String place = x.optString("city") + (x.optString("country").isEmpty() ? "" : (x.optString("city").isEmpty() ? "" : ", ") + x.optString("country"));
            String line = EconomyUi.date(x.optDouble("time")) + (place.isEmpty() ? "" : " • " + place)
                    + (x.optString("ip").isEmpty() ? "" : " • " + x.optString("ip"));
            left.addView(EconomyUi.text(this, line, 11, R.color.text3, false));
            r.addView(left);
            TextView st = EconomyUi.text(this, ok ? ("number".equals(x.optString("kind")) ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_77df8996) : "e-mail") : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_4c67bd5b), 12,
                    ok ? R.color.text2 : R.color.err, true);
            st.setGravity(Gravity.END);
            r.addView(st);
            list.addView(r);
        }
        content.addView(list);
    }

    private void changePassword() {
        EditText old = NumbersUi.field(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_6cadf497), NumbersUi.PASSWORD);
        EditText n1 = NumbersUi.field(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_ec1edb2d), NumbersUi.PASSWORD);
        EditText n2 = NumbersUi.field(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_e32d8bb9), NumbersUi.PASSWORD);
        EditText pin = NumbersUi.field(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_8eea520d), NumbersUi.PIN);
        LinearLayout form = NumbersUi.form(this, "", old, n1, n2);
        if (sec.optBoolean("extra_protection")) form.addView(pin);
        new TDialog.Builder(this).setTitle(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_5e4fa6bd)).setView(form)
                .setPositiveButton(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_4864057d), (d, w) -> {
                    if (!n1.getText().toString().equals(n2.getText().toString())) { EconomyUi.toast(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_a73dc9b1)); return; }
                    JSONObject b = new JSONObject();
                    try {
                        b.put("old_password", old.getText().toString());
                        b.put("new_password", n1.getText().toString());
                        b.put("pin", pin.getText().toString());
                    } catch (Exception ignored) {}
                    api.economyPost("/me/password", b, (ok, json, err) -> {
                        EconomyUi.toast(this, ok ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_d39175aa) : (err != null ? err : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_72aecd9a)));
                        if (ok) load();
                    });
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void addEmail() {
        EditText email = NumbersUi.field(this, "E-mail", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        new TDialog.Builder(this).setTitle(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_a44fb641)).setView(NumbersUi.form(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_21b39a42), email))
                .setPositiveButton(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_52248103), (d, w) -> {
                    JSONObject b = new JSONObject();
                    try { b.put("email", email.getText().toString().trim()); } catch (Exception ignored) {}
                    api.economyPost("/me/email/request", b, (ok, json, err) -> {
                        if (ok) confirmEmail(); else EconomyUi.toast(this, err != null ? err : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_72aecd9a));
                    });
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void confirmEmail() {
        EditText code = NumbersUi.field(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_ce3c5d2a), InputType.TYPE_CLASS_NUMBER);
        new TDialog.Builder(this).setTitle(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_846aff70)).setView(NumbersUi.form(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_10ea0bb1), code))
                .setPositiveButton(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_0467ae4b), (d, w) -> {
                    JSONObject b = new JSONObject();
                    try { b.put("code", code.getText().toString().trim()); } catch (Exception ignored) {}
                    api.economyPost("/me/email/confirm", b, (ok, json, err) -> {
                        EconomyUi.toast(this, ok ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_b60b905a) : (err != null ? err : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_72aecd9a)));
                        if (ok) load();
                    });
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void removeEmail() {
        EditText pw = NumbersUi.field(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_14f7c63c), NumbersUi.PASSWORD);
        EditText pin = NumbersUi.field(this, "PIN", NumbersUi.PIN);
        LinearLayout form = NumbersUi.form(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_e10bac3f), pw);
        if (sec.optBoolean("extra_protection")) form.addView(pin);
        new TDialog.Builder(this).setTitle(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_22b7eda8)).setView(form)
                .setPositiveButton(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_86ea33ae), (d, w) -> {
                    JSONObject b = new JSONObject();
                    try { b.put("password", pw.getText().toString()); b.put("pin", pin.getText().toString()); } catch (Exception ignored) {}
                    api.economyPost("/me/email/remove", b, (ok, json, err) -> {
                        EconomyUi.toast(this, ok ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_511ad65b) : (err != null ? err : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_72aecd9a)));
                        if (ok) load();
                    });
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void toggleProtection(boolean enable, Switch sw) {
        EditText pw = NumbersUi.field(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_14f7c63c), NumbersUi.PASSWORD);
        EditText pin = NumbersUi.field(this, enable ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_49e0bedc) : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_a30b72ca), NumbersUi.PIN);
        new TDialog.Builder(this).setTitle(enable ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_6aa16318) : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_db491243))
                .setView(NumbersUi.form(this, enable ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_9e48e674) : "", pw, pin))
                .setCancelable(false)
                .setPositiveButton(enable ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_66be7e0c) : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_5ee528dc), (d, w) -> {
                    JSONObject b = new JSONObject();
                    try {
                        b.put("enable", enable);
                        b.put("password", pw.getText().toString());
                        if (enable) b.put("new_pin", pin.getText().toString()); else b.put("pin", pin.getText().toString());
                    } catch (Exception ignored) {}
                    api.economyPost("/me/protection", b, (ok, json, err) -> {
                        if (!ok) { EconomyUi.toast(this, err != null ? err : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_72aecd9a)); sw.setChecked(!enable); }
                        else load();
                    });
                })
                .setNegativeButton(android.R.string.cancel, (d, w) -> sw.setChecked(!enable)).show();
    }
}
