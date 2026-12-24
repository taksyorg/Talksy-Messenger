package com.talksy.messenger.ui;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.GiftUpgrades;
import com.talksy.messenger.data.Str;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.widget.CollectibleCard;

import org.json.JSONObject;

import java.util.Random;

/** «Улучшить подарок»: описание, подтверждение, рулетка вариантов и открытие результата. */
public final class GiftUpgradeSheet {
    private GiftUpgradeSheet() {}

    public interface Done { void on(JSONObject upgrade); }

    public static void show(Activity a, ApiClient api, JSONObject item, JSONObject info, Done done) {
        JSONObject g = item.optJSONObject("gift");
        final long itemId = item.optLong("item_id");
        final long price = info.optLong("price");
        final JSONObject options = info.optJSONObject("options");

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = EconomyUi.dp(a, 20);
        box.setPadding(p, p, p, p);

        CollectibleCard card = new CollectibleCard(a, 200, 130);
        card.bindGift(api, g.optString("id"), g.optString("image_url"));
        try {
            JSONObject neutral = new JSONObject("{\"model\":{\"hue\":0},\"backdrop\":{\"center\":\"#7C6BE0\",\"edge\":\"#30246B\",\"text\":\"#FFFFFF\"},\"symbol\":{\"glyph\":\"\\u2605\"}}");
            card.bind(neutral);
        } catch (Exception ignored) { }
        box.addView(card);

        TextView title = EconomyUi.text(a, Str.t(R.string.gu_title), 20, R.color.text1, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, EconomyUi.dp(a, 14), 0, EconomyUi.dp(a, 4));
        box.addView(title);
        TextView sub = EconomyUi.text(a, Str.t(R.string.gu_sub), 14, R.color.text2, false);
        sub.setGravity(Gravity.CENTER);
        box.addView(sub);

        LinearLayout feats = new LinearLayout(a);
        feats.setOrientation(LinearLayout.VERTICAL);
        feats.setPadding(0, EconomyUi.dp(a, 14), 0, 0);
        feats.addView(feature(a, Str.t(R.string.gu_f1_t), Str.t(R.string.gu_f1_d)));
        feats.addView(feature(a, Str.t(R.string.gu_f2_t), Str.t(R.string.gu_f2_d)));
        feats.addView(feature(a, Str.t(R.string.gu_f3_t), Str.t(R.string.gu_f3_d)));
        box.addView(feats);

        Button go = EconomyUi.button(a, android.text.TextUtils.concat(Str.t(R.string.gu_confirm), " · ", EconomyUi.price(a, price)), true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, EconomyUi.dp(a, 50));
        lp.topMargin = EconomyUi.dp(a, 16);
        box.addView(go, lp);
        AnimUtils.pressScale(go);

        final com.google.android.material.bottomsheet.BottomSheetDialog[] dlg = new com.google.android.material.bottomsheet.BottomSheetDialog[1];
        final String key = EconomyUi.newKey();
        final boolean[] busy = {false};
        final Handler h = new Handler(Looper.getMainLooper());
        final Random rnd = new Random();

        go.setOnClickListener(v -> {
            if (busy[0]) return;
            busy[0] = true;
            go.setEnabled(false);
            feats.animate().alpha(0f).setDuration(200).start();
            title.setText(Str.t(R.string.gu_rolling));
            sub.setText("");
            final long t0 = System.currentTimeMillis();
            final JSONObject[] result = {null};
            final String[] error = {null};
            final boolean[] finished = {false};

            // рулетка: быстро меняем фон/символ/модель, пока идёт запрос (минимум ~1.8 с)
            final Runnable[] tick = new Runnable[1];
            tick[0] = () -> {
                if (finished[0]) return;
                long el = System.currentTimeMillis() - t0;
                boolean ready = (result[0] != null || error[0] != null) && el > 1800;
                if (ready) {
                    finished[0] = true;
                    if (error[0] != null) {
                        EconomyUi.toast(a, error[0]);
                        AnimUtils.shake(card);
                        dlg[0].dismiss();
                        return;
                    }
                    card.bind(result[0]);
                    title.setText(g.optString("name") + " #" + result[0].optInt("number"));
                    sub.setText(Str.t(R.string.gu_done_sub));
                    feats.removeAllViews();
                    feats.setAlpha(1f);
                    feats.addView(attrRow(a, Str.t(R.string.gu_model), result[0].optJSONObject("model")));
                    feats.addView(attrRow(a, Str.t(R.string.gu_backdrop), result[0].optJSONObject("backdrop")));
                    feats.addView(attrRow(a, Str.t(R.string.gu_symbol), result[0].optJSONObject("symbol")));
                    go.setText(Str.t(R.string.gu_ready));
                    go.setEnabled(true);
                    go.setOnClickListener(x -> { dlg[0].dismiss(); });
                    if (done != null) done.on(result[0]);
                    return;
                }
                if (options != null) card.bind(GiftUpgrades.randomPreview(options, rnd));
                long delay = 60 + Math.min(el / 14, 120);
                h.postDelayed(tick[0], delay);
            };
            h.post(tick[0]);

            GiftUpgrades.upgrade(api, itemId, key, (ok, json, err) -> {
                if (ok && json != null) result[0] = json.optJSONObject("upgrade");
                if (result[0] == null) error[0] = err == null ? Str.t(R.string.gu_failed) : err;
            });
        });

        dlg[0] = EconomyUi.sheet(a, box);
        dlg[0].setOnDismissListener(d -> { busy[0] = false; h.removeCallbacksAndMessages(null); });
    }

    private static View feature(Activity a, String t, String d) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(0, EconomyUi.dp(a, 6), 0, EconomyUi.dp(a, 6));
        r.addView(EconomyUi.text(a, t, 15, R.color.text1, true));
        r.addView(EconomyUi.text(a, d, 13, R.color.text2, false));
        return r;
    }

    /** Строка «Модель  Космос  18%» — процент показывает, насколько редкий признак. */
    public static View attrRow(Activity a, String key, JSONObject o) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, EconomyUi.dp(a, 6), 0, EconomyUi.dp(a, 6));
        TextView k = EconomyUi.text(a, key, 14, R.color.text2, false);
        r.addView(k, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(EconomyUi.text(a, o == null ? "—" : o.optString("name"), 14, R.color.text1, true));
        if (o != null) {
            TextView chip = EconomyUi.text(a, GiftUpgrades.pct(o.optDouble("pct")), 11, R.color.accent, true);
            chip.setPadding(EconomyUi.dp(a, 8), EconomyUi.dp(a, 2), EconomyUi.dp(a, 8), EconomyUi.dp(a, 2));
            chip.setBackground(EconomyUi.round(a, EconomyUi.color(a, R.color.bg4), 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginStart(EconomyUi.dp(a, 8));
            r.addView(chip, lp);
        }
        return r;
    }
}
