package com.talksy.messenger.auth;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.Prefs;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.ChatsActivity;
import com.talksy.messenger.ui.EconomyUi;
import com.talksy.messenger.ui.NumbersUi;

public class NumberLoginActivity extends BaseActivity {
    private ApiClient api;
    private EditText inpNumber, inpPassword, inpPin;
    private TextView txtError;
    private Button btn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        api = new ApiClient(this);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackgroundColor(EconomyUi.color(this, R.color.bg));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        int pad = EconomyUi.dp(this, 28);
        col.setPadding(pad, pad, pad, pad);
        sv.addView(col);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundResource(R.drawable.bg_panel);
        panel.setPadding(EconomyUi.dp(this, 24), EconomyUi.dp(this, 24), EconomyUi.dp(this, 24), EconomyUi.dp(this, 24));
        col.addView(panel, new LinearLayout.LayoutParams(-1, -2));

        panel.addView(EconomyUi.text(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_6a629328), 19, R.color.text1, true));
        TextView sub = EconomyUi.text(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_48b16cb6), 13, R.color.text2, false);
        sub.setPadding(0, EconomyUi.dp(this, 4), 0, EconomyUi.dp(this, 10));
        panel.addView(sub);

        inpNumber = NumbersUi.field(this, "+888 0000 0000", InputType.TYPE_CLASS_PHONE);
        inpPassword = NumbersUi.field(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_14f7c63c), NumbersUi.PASSWORD);
        inpPin = NumbersUi.field(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_18e18c71), NumbersUi.PIN);
        inpPin.setVisibility(android.view.View.GONE);
        panel.addView(inpNumber);
        panel.addView(inpPassword);
        panel.addView(inpPin);

        txtError = EconomyUi.text(this, "", 12, R.color.err, false);
        txtError.setGravity(Gravity.CENTER);
        txtError.setVisibility(android.view.View.GONE);
        txtError.setPadding(0, EconomyUi.dp(this, 8), 0, 0);
        panel.addView(txtError);

        btn = EconomyUi.button(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_939e95a1), true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, EconomyUi.dp(this, 48));
        lp.topMargin = EconomyUi.dp(this, 14);
        btn.setLayoutParams(lp);
        btn.setOnClickListener(v -> submit());
        panel.addView(btn);

        TextView back = EconomyUi.text(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_a3c6a910), 13, R.color.accent, false);
        back.setGravity(Gravity.CENTER);
        back.setPadding(0, EconomyUi.dp(this, 16), 0, 0);
        back.setOnClickListener(v -> { finish(); AnimUtils.back(this); });
        panel.addView(back);

        setContentView(sv);
    }

    private void submit() {
        String number = inpNumber.getText().toString().trim();
        String pw = inpPassword.getText().toString();
        if (number.isEmpty() || pw.isEmpty()) { showError(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_971c8f96)); return; }
        btn.setEnabled(false);
        btn.setText(getString(R.string.checking));
        api.loginWithNumber(number, pw, inpPin.getText().toString().trim(), Build.MANUFACTURER + " " + Build.MODEL, (ok, json, err) -> {
            btn.setEnabled(true);
            btn.setText(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_939e95a1));
            if (ok) {
                new Prefs(this).putBool(Prefs.KEY_LOGGED_IN, true);
                Intent i = new Intent(this, ChatsActivity.class);
                i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(i);
                AnimUtils.forward(this);
                finish();
                return;
            }
            if (json != null && json.optBoolean("need_pin")) {
                inpPin.setVisibility(android.view.View.VISIBLE);
                inpPin.requestFocus();
                showError(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_466cf067));
                return;
            }
            showError(err != null ? err : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_9cc5725b));
        });
    }

    private void showError(String m) {
        txtError.setText(m);
        txtError.setVisibility(android.view.View.VISIBLE);
        com.talksy.messenger.data.AnimUtils.shake(txtError);
    }
}
