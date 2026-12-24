package com.talksy.messenger.ui;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;

import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.ui.widget.SettingsUi;

/** Главный экран настроек: ровно 7 пунктов, каждый открывает экран со всеми функциями группы. */
final class SettingsHub {
    private SettingsHub() {}

    static final int ACCOUNT = 1, PRIVACY = 2, CHATS = 3, LOOK = 4, DATA = 5, WALLET = 6, MORE = 7;

    private static final int[][] COLORS = {
            {0xFF6366F1, 0xFF8B5CF6}, {0xFF22C55E, 0xFF059669}, {0xFF06B6D4, 0xFF3B82F6}, {0xFFEC4899, 0xFFC026D3},
            {0xFFF97316, 0xFFEF4444}, {0xFFEAB308, 0xFFF97316}, {0xFF64748B, 0xFF334155}
    };
    private static final int[] IDS = {ACCOUNT, PRIVACY, CHATS, LOOK, DATA, WALLET, MORE};
    private static final String[] ICONS = {"contact_card", "security_check", "group", "themes", "data_sync", "tsc", "help"};
    private static final int[] TITLES = {R.string.hub_account, R.string.settings_privacy, R.string.hub_chats, R.string.hub_look,
            R.string.hub_data, R.string.hub_wallet, R.string.hub_more};
    private static final int[] SUBS = {R.string.hub_account_sub, R.string.hub_privacy_sub, R.string.hub_chats_sub, R.string.hub_look_sub,
            R.string.hub_data_sub, R.string.hub_wallet_sub, R.string.hub_more_sub};

    static int titleOf(int cat) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i] == cat) return TITLES[i];
        return R.string.settings;
    }

    static View tiles(final Activity a) {
        final LinearLayout card = SettingsUi.card(a);
        java.util.List<UiCustomizer.Item> items = new java.util.ArrayList<>();
        for (int i = 0; i < IDS.length; i++) {
            final int cat = IDS[i];
            SettingsUi.Row r = SettingsUi.styledRow(a, ICONS[i], a.getString(TITLES[i]), a.getString(SUBS[i]), null, v -> {
                Intent it = new Intent(a, SettingsActivity.class);
                if (cat == PRIVACY) it.putExtra(SettingsActivity.EXTRA_PRIVACY, true);
                else it.putExtra(SettingsActivity.EXTRA_CAT, cat);
                a.startActivity(it);
                AnimUtils.forward(a);
            });
            r.title.setTextSize(16);
            r.sub.setTextSize(12);
            r.view.setMinimumHeight(SettingsUi.dp(a, 64));
            SettingsRedesign.styleIcon(a, r.view, COLORS[i]);
            items.add(new UiCustomizer.Item("cat" + cat, r.view));
        }
        final UiCustomizer cz = new UiCustomizer(a, "hub", card, items);
        cz.applyLayout();
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cp = (LinearLayout.LayoutParams) card.getLayoutParams();
        cp.topMargin = SettingsUi.dp(a, 8);
        cp.bottomMargin = SettingsUi.dp(a, 4);
        wrap.addView(card, cp);
        wrap.addView(UiCustomizer.editButton(a, cz::enterEdit));
        wrap.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return wrap;
    }
}
