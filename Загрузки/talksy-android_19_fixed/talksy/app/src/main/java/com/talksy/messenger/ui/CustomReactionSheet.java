package com.talksy.messenger.ui;

import android.app.Activity;
import android.view.Gravity;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.CustomEmoji;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.widget.SettingsUi;

/** Выбор кастомной эмодзи в качестве реакции на сообщение. */
public final class CustomReactionSheet {
    private CustomReactionSheet() {}

    public interface Pick { void on(String reaction); }

    public static void show(Activity a, ApiClient api, Pick cb) {
        BottomSheetDialog d = new BottomSheetDialog(a);
        int pad = SettingsUi.dp(a, 14);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(ContextCompat.getColor(a, R.color.bg));
        TextView title = new TextView(a);
        title.setText(R.string.ce_reaction_title);
        title.setTextSize(18);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setTextColor(ContextCompat.getColor(a, R.color.text1));
        root.addView(title);
        ScrollView sv = new ScrollView(a);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        sv.addView(box);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, SettingsUi.dp(a, 320));
        sp.topMargin = pad / 2;
        root.addView(sv, sp);
        d.setContentView(root);
        d.show();
        CustomEmoji.loadPacks(api, (ok, packs, err) -> {
            if (a.isFinishing()) return;
            boolean any = false;
            int cell = (a.getResources().getDisplayMetrics().widthPixels - SettingsUi.dp(a, 28)) / 6;
            for (CustomEmoji.Pack p : packs) {
                if (p.items.isEmpty()) continue;
                any = true;
                TextView h = new TextView(a);
                h.setText(p.title);
                h.setTextSize(13);
                h.setTextColor(ContextCompat.getColor(a, R.color.text2));
                h.setPadding(0, pad / 2, 0, pad / 4);
                box.addView(h);
                GridLayout g = new GridLayout(a);
                g.setColumnCount(6);
                for (CustomEmoji.Item it : p.items) {
                    ImageView iv = new ImageView(a);
                    int q = SettingsUi.dp(a, 8);
                    iv.setPadding(q, q, q, q);
                    g.addView(iv, new GridLayout.LayoutParams(new android.view.ViewGroup.LayoutParams(cell, cell)));
                    CustomEmoji.loadUrl(a, it.url, bmp -> iv.setImageBitmap(bmp));
                    AnimUtils.pressScale(iv);
                    iv.setOnClickListener(v -> { d.dismiss(); cb.on(CustomEmoji.reactionToken(it.id)); });
                }
                box.addView(g);
            }
            if (!any) {
                TextView e = new TextView(a);
                e.setText(R.string.ce_reaction_empty);
                e.setGravity(Gravity.CENTER);
                e.setTextColor(ContextCompat.getColor(a, R.color.text2));
                e.setPadding(0, pad * 3, 0, 0);
                e.setOnClickListener(v -> { d.dismiss(); a.startActivity(new android.content.Intent(a, EmojiPackEditorActivity.class)); });
                box.addView(e);
            }
        });
    }
}
