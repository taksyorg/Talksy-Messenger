package com.talksy.messenger.ui;

import android.content.Intent;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;

import org.json.JSONArray;
import org.json.JSONObject;

public class WalletActivity extends EconomyScreen {

    @Override protected String screenTitle() { return "Wallet"; }

    @Override protected void onBuilt() { }

    @Override
    protected void onResume() {
        super.onResume();
        EconomyUi.loadConfig(api, this::load);
    }

    private void load() {
        api.economyGet("/economy/wallet", (ok, w, err) -> {
            if (!ok) { content.removeAllViews(); content.addView(EconomyUi.text(this, err != null ? err : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_72aecd9a), 14, R.color.err, false)); return; }
            api.economyGet("/economy/transactions", (ok2, t, err2) -> render(w, ok2 ? t : null));
        });
    }

    private void render(JSONObject w, JSONObject tx) {
        content.removeAllViews();

        // карточка кошелька в стиле «банковской карты» + две крупные кнопки
        long uid = 0;
        try { uid = Long.parseLong(new com.talksy.messenger.data.Prefs(this).get(com.talksy.messenger.data.Prefs.KEY_USER_ID, "0")); } catch (Exception ignored) { }
        com.talksy.messenger.ui.widget.WalletCardView card = new com.talksy.messenger.ui.widget.WalletCardView(this);
        card.set(EconomyUi.name, EconomyUi.price(this, w.optLong("balance"), 30),
                String.format(java.util.Locale.US, "TALKSY  ID %06d", uid), getString(R.string.wallet_card_hint));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.setMargins(EconomyUi.dp(this, 16), EconomyUi.dp(this, 10), EconomyUi.dp(this, 16), EconomyUi.dp(this, 12));
        card.setLayoutParams(clp);
        content.addView(card);

        LinearLayout btns = EconomyUi.row(this);
        btns.setPadding(EconomyUi.dp(this, 16), 0, EconomyUi.dp(this, 16), EconomyUi.dp(this, 6));
        Button shop = EconomyUi.button(this, getString(R.string.wallet_send), true);
        shop.setBackground(EconomyUi.round(this, 0xFF1E7BEA, 24));
        for (Button bt : new Button[]{shop}) {
            // Пополнение баланса временно скрыто по просьбе — кнопка "Отправить" занимает всю строку.
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, EconomyUi.dp(this, 48), 1f);
            bl.setMargins(EconomyUi.dp(this, 4), 0, EconomyUi.dp(this, 4), 0);
            bt.setLayoutParams(bl);
            bt.setStateListAnimator(null);
            AnimUtils.pressScale(bt);
            btns.addView(bt);
        }
        shop.setOnClickListener(v -> { startActivity(new Intent(this, SendMoneyActivity.class)); AnimUtils.forward(this); });
        content.addView(btns);

        // три преимущества, как на экране кошелька Telegram
        LinearLayout perks = new LinearLayout(this);
        perks.setOrientation(LinearLayout.VERTICAL);
        perks.setPadding(EconomyUi.dp(this, 24), EconomyUi.dp(this, 14), EconomyUi.dp(this, 24), EconomyUi.dp(this, 6));
        perks.addView(perk("gift", getString(R.string.wallet_perk1_t), getString(R.string.wallet_perk1_s)));
        perks.addView(perk("security_check", getString(R.string.wallet_perk2_t), getString(R.string.wallet_perk2_s)));
        perks.addView(perk("verified", getString(R.string.wallet_perk3_t), getString(R.string.wallet_perk3_s)));
        content.addView(perks);

        content.addView(navRow("store", com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_3cf54618), com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_0e16d35c), StoreActivity.class));
        // Строка «Talksy Premium» в кошельке временно скрыта по просьбе (покупка премиума пока не
        // показывается в интерфейсе). Экран PremiumActivity и серверная логика не тронуты.

        JSONObject cr = w.optJSONObject("creator");
        if (cr != null && cr.optLong("total") > 0) {
            LinearLayout c = EconomyUi.card(this);
            c.addView(EconomyUi.text(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_8f923c74), 15, R.color.text1, true));
            c.addView(EconomyUi.text(this, android.text.TextUtils.concat(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_fd5c30cc), EconomyUi.price(this, cr.optLong("available"))), 14, R.color.text1, false));
            c.addView(EconomyUi.text(this, android.text.TextUtils.concat(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_7d26ee5b), EconomyUi.price(this, cr.optLong("pending"))), 14, R.color.text2, false));
            c.addView(EconomyUi.text(this, android.text.TextUtils.concat(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_522914d1), EconomyUi.price(this, cr.optLong("total"))), 14, R.color.text2, false));
            content.addView(c);
        }

        TextView h = EconomyUi.text(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_8d5f3afb), 14, R.color.text2, true);
        h.setPadding(EconomyUi.dp(this, 20), EconomyUi.dp(this, 14), 0, EconomyUi.dp(this, 4));
        content.addView(h);
        JSONArray arr = tx == null ? null : tx.optJSONArray("transactions");
        if (arr == null || arr.length() == 0) {
            TextView e = EconomyUi.text(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_31b96e20), 13, R.color.text3, false);
            e.setPadding(EconomyUi.dp(this, 20), EconomyUi.dp(this, 8), 0, 0);
            content.addView(e);
            return;
        }
        LinearLayout list = EconomyUi.card(this);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject t = arr.optJSONObject(i);
            LinearLayout r = EconomyUi.row(this);
            r.setPadding(0, EconomyUi.dp(this, 8), 0, EconomyUi.dp(this, 8));
            android.widget.ImageView ic = EconomyUi.imageBox(this, 34);
            com.talksy.messenger.data.IconManager.set(ic, EconomyUi.txIcon(t.optString("type")));
            r.addView(ic);
            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.setPadding(EconomyUi.dp(this, 8), 0, 0, 0);
            left.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1f));
            left.addView(EconomyUi.text(this, EconomyUi.txTitle(t.optString("type")), 14, R.color.text1, false));
            left.addView(EconomyUi.text(this, EconomyUi.date(t.optDouble("time")), 11, R.color.text3, false));
            r.addView(left);
            long amt = t.optLong("amount");
            TextView a = EconomyUi.text(this, amt == 0 ? "" : EconomyUi.signedPrice(this, amt), 14, R.color.text1, true);
            a.setTextColor(amt > 0 ? EconomyUi.color(this, R.color.ok) : EconomyUi.color(this, R.color.text1));
            r.addView(a);
            list.addView(r);
        }
        content.addView(list);
    }

    private View perk(String icon, String title, String sub) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(0, EconomyUi.dp(this, 7), 0, EconomyUi.dp(this, 7));
        android.widget.ImageView ic = EconomyUi.imageBox(this, 30);
        com.talksy.messenger.data.IconManager.set(ic, icon);
        ic.setColorFilter(0xFF1E7BEA);
        r.addView(ic);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(EconomyUi.dp(this, 12), 0, 0, 0);
        col.addView(EconomyUi.text(this, title, 15, R.color.text1, true));
        col.addView(EconomyUi.text(this, sub, 13, R.color.text2, false));
        r.addView(col);
        return r;
    }

    private View navRow(String icon, String title, String sub, Class<?> target) {
        LinearLayout c = EconomyUi.card(this);
        c.setClickable(true);
        LinearLayout r = EconomyUi.row(this);
        android.widget.ImageView ic = EconomyUi.imageBox(this, 36);
        com.talksy.messenger.data.IconManager.set(ic, icon);
        r.addView(ic);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(EconomyUi.dp(this, 10), 0, 0, 0);
        col.addView(EconomyUi.text(this, title, 15, R.color.text1, true));
        col.addView(EconomyUi.text(this, sub, 12, R.color.text2, false));
        r.addView(col);
        c.addView(r);
        c.setOnClickListener(v -> { startActivity(new Intent(this, target)); AnimUtils.forward(this); });
        AnimUtils.pressScale(c);
        return c;
    }

    private void showTopup() {
        if (!EconomyUi.devMode || EconomyUi.paymentsEnabled) {
            startActivity(new Intent(this, PaymentsActivity.class));
            AnimUtils.forward(this);
            return;
        }
        if (!EconomyUi.devMode || EconomyUi.topupPackages.length == 0) {
            new TDialog.Builder(this).setTitle(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_f6aedd80))
                    .setMessage(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_452f9d27))
                    .setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        CharSequence[] items = new CharSequence[EconomyUi.topupPackages.length];
        for (int i = 0; i < items.length; i++) items[i] = EconomyUi.amount(EconomyUi.topupPackages[i]);
        new TDialog.Builder(this).setTitle(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_b5ed81ba))
                .setItems(items, (d, which) -> {
                    JSONObject b = new JSONObject();
                    try { b.put("amount", EconomyUi.topupPackages[which]); b.put("idempotency_key", EconomyUi.newKey()); } catch (Exception ignored) {}
                    api.economyPost("/economy/dev/topup", b, (ok, json, err) -> {
                        if (ok) load(); else EconomyUi.toast(this, err);
                    });
                }).show();
    }
}
