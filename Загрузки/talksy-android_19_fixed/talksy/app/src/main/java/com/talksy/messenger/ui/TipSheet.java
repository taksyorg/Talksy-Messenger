package com.talksy.messenger.ui;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.widget.SettingsUi;

/** Шторка «отправить валюту автору поста»: слайдер, анонимно, лидеры, баланс. */
public final class TipSheet {
    private TipSheet() {}

    public interface OnSend { void send(long amount, boolean anonymous, boolean showLeader); }

    private static final int[] STEPS = {1, 5, 10, 25, 50, 100, 250, 500, 1000, 2500, 5000, 10000};

    public static void show(Activity a, ApiClient api, OnSend cb) {
        BottomSheetDialog d = new BottomSheetDialog(a);
        int pad = SettingsUi.dp(a, 20);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(ContextCompat.getColor(a, R.color.bg));

        android.widget.ImageView coin = EconomyUi.currencyIcon(a, 64);
        root.addView(coin);

        TextView title = new TextView(a);
        title.setText(R.string.tip_title);
        title.setTextSize(19);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        title.setTextColor(ContextCompat.getColor(a, R.color.text1));
        root.addView(title);

        TextView sub = new TextView(a);
        sub.setText(R.string.tip_sub);
        sub.setTextSize(13);
        sub.setGravity(Gravity.CENTER);
        sub.setTextColor(ContextCompat.getColor(a, R.color.text2));
        root.addView(sub);

        TextView big = new TextView(a);
        big.setTextSize(38);
        big.setTypeface(big.getTypeface(), Typeface.BOLD);
        big.setTextColor(0xFFF59E0B);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
        bp.topMargin = SettingsUi.dp(a, 12);
        root.addView(big, bp);

        SeekBar bar = new SeekBar(a);
        bar.setMax(STEPS.length - 1);
        bar.setProgress(5);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = SettingsUi.dp(a, 8);
        root.addView(bar, sp);

        TextView balance = new TextView(a);
        balance.setTextSize(13);
        balance.setTextColor(ContextCompat.getColor(a, R.color.text1));
        balance.setPadding(SettingsUi.dp(a, 14), SettingsUi.dp(a, 6), SettingsUi.dp(a, 14), SettingsUi.dp(a, 6));
        balance.setBackgroundResource(R.drawable.bg_pill);
        balance.setText(a.getString(R.string.tip_balance, "…"));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
        blp.topMargin = SettingsUi.dp(a, 8);
        root.addView(balance, blp);

        Switch anon = new Switch(a);
        anon.setText(R.string.tip_anonymous);
        anon.setTextColor(ContextCompat.getColor(a, R.color.text1));
        anon.setTextSize(15);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2);
        ap.topMargin = SettingsUi.dp(a, 16);
        root.addView(anon, ap);

        CheckBox leader = new CheckBox(a);
        leader.setText(R.string.tip_show_leader);
        leader.setTextColor(ContextCompat.getColor(a, R.color.text1));
        leader.setChecked(true);
        root.addView(leader, new LinearLayout.LayoutParams(-1, -2));
        anon.setOnCheckedChangeListener((b, on) -> {
            leader.setEnabled(!on);
            leader.setAlpha(on ? 0.4f : 1f);
        });

        TextView send = new TextView(a);
        send.setTextSize(16);
        send.setTypeface(send.getTypeface(), Typeface.BOLD);
        send.setTextColor(Color.WHITE);
        send.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFFF59E0B, 0xFFEF4444});
        g.setCornerRadius(SettingsUi.dp(a, 16));
        send.setBackground(g);
        AnimUtils.pressScale(send);
        LinearLayout.LayoutParams snp = new LinearLayout.LayoutParams(-1, SettingsUi.dp(a, 52));
        snp.topMargin = SettingsUi.dp(a, 12);
        root.addView(send, snp);

        final long[] bal = {-1};
        Runnable refresh = () -> {
            long v = STEPS[bar.getProgress()];
            big.setText(String.format(java.util.Locale.US, "%,d", v).replace(',', ' '));
            send.setText(EconomyUi.icon(a, a.getString(R.string.tip_send, EconomyUi.amount(v)), 18));
        };
        refresh.run();
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                refresh.run();
                if (fromUser && AnimUtils.isEnabled(a)) {
                    big.animate().cancel();
                    big.setScaleX(1.15f); big.setScaleY(1.15f);
                    big.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
                    coin.animate().cancel();
                    coin.setRotationY(0f);
                    coin.animate().rotationY(360f).setDuration(380).start();
                }
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });

        api.economyGet("/economy/wallet", (ok, w, err) -> {
            if (!ok || w == null) return;
            bal[0] = w.optLong("balance");
            balance.setText(EconomyUi.icon(a, a.getString(R.string.tip_balance, EconomyUi.amount(bal[0])), 15));
        });

        send.setOnClickListener(v -> {
            long amount = STEPS[bar.getProgress()];
            if (bal[0] >= 0 && amount > bal[0]) {
                Toast.makeText(a, R.string.tip_not_enough, Toast.LENGTH_SHORT).show();
                AnimUtils.shake(balance);
                return;
            }
            d.dismiss();
            if (cb != null) cb.send(amount, anon.isChecked(), leader.isChecked() && !anon.isChecked());
        });
        d.setContentView(root);
        d.show();
    }
}
