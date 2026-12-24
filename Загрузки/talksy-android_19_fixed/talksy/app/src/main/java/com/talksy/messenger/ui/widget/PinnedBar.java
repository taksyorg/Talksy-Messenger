package com.talksy.messenger.ui.widget;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.R;
import com.talksy.messenger.data.CustomEmoji;
import com.talksy.messenger.data.GroupTools;

import java.util.List;

/** Полоса закрепа под шапкой: цветной индикатор, заголовок «Закреплённое сообщение #N», текст; тап листает закрепы. */
public class PinnedBar extends LinearLayout {
    public interface OnOpen { void open(long messageId); }

    private final TextView title, text, counter;
    private final View accent;
    private List<GroupTools.Pin> pins;
    private int index;
    private OnOpen onOpen;

    public PinnedBar(Context c) {
        super(c);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setBackgroundColor(ContextCompat.getColor(c, R.color.bg2));
        int d = SettingsUi.dp(c, 10);
        setPadding(d + 2, d - 2, d + 2, d - 2);
        accent = new View(c);
        accent.setBackgroundColor(ContextCompat.getColor(c, R.color.accent));
        addView(accent, new LayoutParams(SettingsUi.dp(c, 3), SettingsUi.dp(c, 34)));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(VERTICAL);
        LayoutParams cp = new LayoutParams(0, -2, 1f);
        cp.setMarginStart(d);
        addView(col, cp);
        title = new TextView(c);
        title.setTextSize(12);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        title.setTextColor(ContextCompat.getColor(c, R.color.accent));
        col.addView(title);
        text = new TextView(c);
        text.setTextSize(13);
        text.setMaxLines(1);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.setTextColor(ContextCompat.getColor(c, R.color.text1));
        col.addView(text);
        counter = new TextView(c);
        counter.setTextSize(12);
        counter.setTextColor(ContextCompat.getColor(c, R.color.text2));
        addView(counter);
        setVisibility(GONE);
        setOnClickListener(v -> {
            if (pins == null || pins.isEmpty()) return;
            GroupTools.Pin p = pins.get(index);
            if (onOpen != null) onOpen.open(p.messageId);
            index = (index + 1) % pins.size();   // следующий тап — следующий закреп
            show();
        });
    }

    public void setOnOpen(OnOpen o) { onOpen = o; }

    public void setPins(List<GroupTools.Pin> list) {
        pins = list;
        if (list == null || list.isEmpty()) { setVisibility(GONE); return; }
        if (index >= list.size()) index = 0;
        boolean wasHidden = getVisibility() != VISIBLE;
        setVisibility(VISIBLE);
        show();
    }

    private void show() {
        GroupTools.Pin p = pins.get(index);
        title.setText(pins.size() > 1 ? getContext().getString(R.string.gt_pinned_n, index + 1) : getContext().getString(R.string.gt_pinned));
        String t = p.text == null || p.text.isEmpty() ? (p.encrypted ? getContext().getString(R.string.gt_pinned_encrypted)
                : (p.mediaType == null || p.mediaType.isEmpty() ? "" : getContext().getString(R.string.gt_pinned_media))) : CustomEmoji.plain(p.text);
        text.setText(t.replace('\n', ' '));
        counter.setText(pins.size() > 1 ? (index + 1) + "/" + pins.size() : "");
    }
}
