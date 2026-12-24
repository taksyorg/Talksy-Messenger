package com.talksy.messenger.ui;

import android.graphics.Color;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.net.ApiClient;

import org.json.JSONObject;

/** Перевод валюты Talksy: крупная сумма, цифровая клавиатура, комментарий, кнопка «Отправить N». */
public class SendMoneyActivity extends BaseActivity {
    public static final String EXTRA_PEER_ID = "peer_id", EXTRA_PEER_NAME = "peer_name";
    private static final int MAX_DIGITS = 7;

    private ApiClient api;
    private long peerId;
    private String peerName;
    private final StringBuilder digits = new StringBuilder();
    private long balance = -1;
    private TextView amountView, balanceView;
    private EditText recipient, comment;
    private Button send;
    private boolean sending;
    private final String idemKey = java.util.UUID.randomUUID().toString();

    private int dp(int v) { return EconomyUi.dp(this, v); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        api = new ApiClient(this);
        peerId = getIntent().getLongExtra(EXTRA_PEER_ID, 0);
        peerName = getIntent().getStringExtra(EXTRA_PEER_NAME);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(EconomyUi.color(this, R.color.bg));
        root.setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView close = EconomyUi.text(this, "✕", 20, R.color.text1, true);
        close.setPadding(dp(8), dp(8), dp(16), dp(8));
        close.setOnClickListener(v -> { finish(); AnimUtils.back(this); });
        top.addView(close);
        TextView title = EconomyUi.text(this, peerId > 0 ? getString(R.string.sm_title_to, peerName == null ? "" : peerName) : getString(R.string.sm_title), 16, R.color.text1, true);
        top.addView(title);
        root.addView(top);

        recipient = new EditText(this);
        recipient.setHint(R.string.sm_recipient_hint);
        recipient.setSingleLine(true);
        recipient.setTextColor(EconomyUi.color(this, R.color.text1));
        recipient.setHintTextColor(EconomyUi.color(this, R.color.text3));
        recipient.setBackground(EconomyUi.round(this, EconomyUi.color(this, R.color.bg2), 12));
        recipient.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        rl.topMargin = dp(10);
        recipient.setLayoutParams(rl);
        recipient.setVisibility(peerId > 0 ? View.GONE : View.VISIBLE);
        root.addView(recipient);

        amountView = new TextView(this);
        amountView.setTextSize(46);
        amountView.setTypeface(amountView.getTypeface(), android.graphics.Typeface.BOLD);
        amountView.setTextColor(EconomyUi.color(this, R.color.text1));
        amountView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, 0, 1f);
        amountView.setLayoutParams(al);
        root.addView(amountView);

        balanceView = EconomyUi.text(this, "", 13, R.color.text2, false);
        balanceView.setGravity(Gravity.CENTER);
        root.addView(balanceView);

        comment = new EditText(this);
        comment.setHint(R.string.sm_comment_hint);
        comment.setSingleLine(true);
        comment.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});
        comment.setGravity(Gravity.CENTER);
        comment.setTextColor(EconomyUi.color(this, R.color.text1));
        comment.setHintTextColor(EconomyUi.color(this, R.color.text3));
        comment.setBackground(EconomyUi.round(this, EconomyUi.color(this, R.color.bg2), 20));
        comment.setPadding(dp(14), dp(8), dp(14), dp(8));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.setMargins(dp(40), dp(8), dp(40), dp(8));
        comment.setLayoutParams(cl);
        root.addView(comment);

        send = EconomyUi.button(this, "", true);
        send.setBackground(EconomyUi.round(this, 0xFF1E7BEA, 24));
        send.setTextSize(16);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, dp(52));
        sl.setMargins(0, dp(6), 0, dp(10));
        send.setLayoutParams(sl);
        send.setOnClickListener(v -> submit());
        AnimUtils.pressScale(send);
        root.addView(send);

        String[][] rows = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"", "0", "⌫"}};
        for (String[] row : rows) {
            LinearLayout r = new LinearLayout(this);
            for (final String k : row) {
                TextView key = EconomyUi.text(this, k, 24, R.color.text1, false);
                key.setGravity(Gravity.CENTER);
                if (!k.isEmpty()) {
                    key.setBackground(EconomyUi.round(this, EconomyUi.color(this, R.color.bg2), 12));
                    key.setOnClickListener(v -> press(k));
                    if ("⌫".equals(k)) key.setOnLongClickListener(v -> { digits.setLength(0); refresh(); return true; });
                    AnimUtils.pressScale(key);
                }
                LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(0, dp(54), 1f);
                kp.setMargins(dp(4), dp(4), dp(4), dp(4));
                r.addView(key, kp);
            }
            root.addView(r);
        }
        setContentView(root);
        refresh();
        api.economyGet("/economy/wallet", (ok, w, err) -> {
            if (ok && w != null) { balance = w.optLong("balance"); refresh(); }
        });
    }

    private void press(String k) {
        if ("⌫".equals(k)) { if (digits.length() > 0) digits.setLength(digits.length() - 1); }
        else if (digits.length() < MAX_DIGITS && !(digits.length() == 0 && "0".equals(k))) digits.append(k);
        refresh();
    }

    private long amount() { return digits.length() == 0 ? 0 : Long.parseLong(digits.toString()); }

    private void refresh() {
        long a = amount();
        amountView.setText(EconomyUi.price(this, a, 38));
        amountView.setAlpha(a == 0 ? 0.45f : 1f);
        balanceView.setText(balance < 0 ? "" : EconomyUi.icon(this, getString(R.string.sm_balance, EconomyUi.amount(balance)), 15));
        boolean over = balance >= 0 && a > balance;
        balanceView.setTextColor(over ? EconomyUi.color(this, R.color.err) : EconomyUi.color(this, R.color.text2));
        send.setText(a == 0 ? getString(R.string.sm_enter_amount) : EconomyUi.icon(this, getString(R.string.sm_send_n, EconomyUi.amount(a)), 18));
        send.setEnabled(a > 0 && !over && !sending);
        send.setAlpha(send.isEnabled() ? 1f : 0.5f);
    }

    private void submit() {
        if (sending || amount() <= 0) return;
        String to = peerId > 0 ? String.valueOf(peerId) : recipient.getText().toString().trim();
        if (to.isEmpty()) { recipient.setError(getString(R.string.sm_recipient_hint)); AnimUtils.shake(recipient); return; }
        sending = true; refresh();
        try {
            JSONObject body = new JSONObject();
            body.put("to", to); body.put("amount", amount());
            body.put("comment", comment.getText().toString().trim());
            body.put("idempotency_key", idemKey);
            api.economyPost("/economy/transfer", body, (ok, json, err) -> {
                sending = false;
                if (!ok || json == null) { refresh(); EconomyUi.toast(this, err != null ? err : getString(R.string.error_generic)); return; }
                EconomyUi.toast(this, getString(R.string.sm_sent));
                setResult(RESULT_OK);
                finish();
                AnimUtils.back(this);
            });
        } catch (Exception e) { sending = false; refresh(); }
    }
}
