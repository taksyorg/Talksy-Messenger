package com.talksy.messenger.ui.widget;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;

/** Общая настройка плавающей шапки для личных чатов, групп и каналов. */
public final class ChatHeader {

    private ChatHeader() { }

    public static void setup(Activity activity, View list) {
        ViewGroup header = activity.findViewById(R.id.header_overlay);
        View back = activity.findViewById(R.id.btn_back);
        View pill = activity.findViewById(R.id.who_pill);
        View avatar = activity.findViewById(R.id.avatar_ring);
        View root = (View) header.getParent().getParent();

        GlassBackdrop.attach(back, list, root, 22f);
        GlassBackdrop.attach(pill, list, root, 23f);
        keepListBelow(header, list);

        if (!AnimUtils.isEnabled(activity)) return;
        AnimUtils.press(back);
        AnimUtils.press(pill);
        AnimUtils.press(avatar);
    }

    /** Список занимает весь экран под шапкой, поэтому верхний отступ равен высоте шапки. */
    private static void keepListBelow(View header, View list) {
        final int gap = Math.round(6 * header.getResources().getDisplayMetrics().density);
        header.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            int top = (b - t) + gap;
            if (list.getPaddingTop() == top) return;
            list.setPadding(list.getPaddingLeft(), top, list.getPaddingRight(), list.getPaddingBottom());
        });
    }
}
