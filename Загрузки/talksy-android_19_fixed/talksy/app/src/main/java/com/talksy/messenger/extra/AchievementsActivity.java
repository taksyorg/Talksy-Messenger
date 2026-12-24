package com.talksy.messenger.extra;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.ui.widget.SettingsUi;

/** Достижения с прогрессом. */
public class AchievementsActivity extends BaseActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout list = XUi.page(this, "Достижения");
        XAch.check(this);
        int got = XPrefs.getArr(this, "ach").length();
        list.addView(SettingsUi.header(this, "Получено " + got + " из " + XAch.NAMES.length));
        LinearLayout card = SettingsUi.card(this);
        for (int i = 0; i < XAch.NAMES.length; i++) {
            int val = Math.min(XAch.value(this, i), XAch.GOAL[i]);
            boolean done = XAch.value(this, i) >= XAch.GOAL[i];
            if (i > 0) SettingsUi.divider(card);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            SettingsUi.Row r = SettingsUi.row(this, null, (done ? "🏆 " : "🔒 ") + XAch.NAMES[i],
                    XAch.DESC[i] + " · " + val + "/" + XAch.GOAL[i], null, null);
            r.view.setAlpha(done ? 1f : 0.65f);
            box.addView(r.view);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, SettingsUi.dp(this, 6));
            bp.setMargins(SettingsUi.dp(this, 14), 0, SettingsUi.dp(this, 14), SettingsUi.dp(this, 12));
            box.addView(new Bar(this, val / (float) XAch.GOAL[i]), bp);
            card.addView(box);
        }
        list.addView(card);
    }

    private static final class Bar extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float frac;

        Bar(Context c, float frac) { super(c); this.frac = frac; }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            p.setColor(0x38787880);
            rect.set(0, 0, w, h);
            c.drawRoundRect(rect, h / 2f, h / 2f, p);
            p.setColor(ContextCompat.getColor(getContext(), R.color.accent));
            rect.set(0, 0, Math.max(h, w * frac), h);
            if (frac > 0f) c.drawRoundRect(rect, h / 2f, h / 2f, p);
        }
    }
}
