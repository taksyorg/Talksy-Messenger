package com.talksy.messenger.extra;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.ui.widget.SettingsUi;

/** «Снег и игры»: переключатели, снеговик со званиями, ежедневный бонус и мини-игра. */
public class SnowSettingsActivity extends BaseActivity {
    private SnowmanView man;
    private TextView title, sub;
    private SettingsUi.Row bonusRow;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout list = XUi.page(this, "Снег и игры");

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        man = new SnowmanView(this);
        hero.addView(man, new LinearLayout.LayoutParams(SettingsUi.dp(this, 120), SettingsUi.dp(this, 150)));
        title = new TextView(this);
        title.setTextColor(ContextCompat.getColor(this, R.color.text1));
        title.setTextSize(18);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        hero.addView(title);
        sub = new TextView(this);
        sub.setTextColor(ContextCompat.getColor(this, R.color.text2));
        sub.setTextSize(13);
        sub.setPadding(0, SettingsUi.dp(this, 4), 0, SettingsUi.dp(this, 14));
        hero.addView(sub);
        list.addView(hero, new LinearLayout.LayoutParams(-1, -2));

        list.addView(SettingsUi.header(this, "Оформление"));
        LinearLayout c1 = SettingsUi.card(this);
        c1.addView(XUi.switchRow(this, "themes", "Снегопад", "Мягкий снег поверх приложения", XPrefs.getBool(this, "snow", true), (b, on) -> {
            XPrefs.putBool(this, "snow", on);
            if (on) Snow.attach(this); else Snow.detach(this);
        }).view);
        SettingsUi.divider(c1);
        c1.addView(XUi.switchRow(this, "themes", "Сугробы", "Снег копится внизу, тап — разгрести", XPrefs.getBool(this, "snow_drift", true),
                (b, on) -> { XPrefs.putBool(this, "snow_drift", on); Snow.detach(this); Snow.attach(this); }).view);
        SettingsUi.divider(c1);
        c1.addView(XUi.switchRow(this, "themes", "Ловить снежинки", "Тап по снежинке даёт очки и звания", XPrefs.getBool(this, "snow_catch", true),
                (b, on) -> { XPrefs.putBool(this, "snow_catch", on); Snow.detach(this); Snow.attach(this); }).view);
        SettingsUi.divider(c1);
        c1.addView(XUi.choiceRow(this, "Густота", new String[]{"Лёгкий", "Средний", "Густой"}, new String[]{"low", "mid", "high"}, "snow_d", "mid",
                () -> { Snow.detach(this); Snow.attach(this); }).view);
        list.addView(c1);

        list.addView(SettingsUi.header(this, "Игры и бонусы"));
        LinearLayout c2 = SettingsUi.card(this);
        bonusRow = SettingsUi.styledRow(this, "gift", "", "", null, v -> claimBonus());
        c2.addView(bonusRow.view);
        SettingsUi.divider(c2);
        c2.addView(SettingsUi.styledRow(this, "play", "Поймай снежинки",
                "30 секунд · рекорд " + XPrefs.getInt(this, "snow_rec", 0), null, v -> XUi.open(this, SnowGameActivity.class)).view);
        SettingsUi.divider(c2);
        c2.addView(SettingsUi.styledRow(this, "delete", "Начать снеговика заново", "Обнулить счётчик снежинок", null, v -> {
            XPrefs.putInt(this, "snow_caught", 0);
            refresh();
            Toast.makeText(this, "Счётчик сброшен", Toast.LENGTH_SHORT).show();
        }).view);
        list.addView(c2);
        refresh();
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    private void refresh() {
        int n = XPrefs.getInt(this, "snow_caught", 0), lv = Snow.level(n);
        man.level = lv;
        man.invalidate();
        title.setText(Snow.LEVELS[lv]);
        sub.setText("Поймано снежинок: " + n + (lv + 1 < Snow.LEVELS.length ? " · до «" + Snow.LEVELS[lv + 1] + "» ещё " + (Snow.LEVEL_AT[lv + 1] - n) : " · максимум"));
        boolean done = XPrefs.today().equals(XPrefs.getStr(this, "bonus_day", ""));
        bonusRow.title.setText(done ? "Бонус получен" : "Забрать ежедневный бонус");
        bonusRow.sub.setVisibility(View.VISIBLE);
        bonusRow.sub.setText("Серия: " + XPrefs.getInt(this, "snow_streak", 0) + " дн. · награда растёт каждый день");
    }

    private void claimBonus() {
        String today = XPrefs.today();
        if (today.equals(XPrefs.getStr(this, "bonus_day", ""))) { Toast.makeText(this, "Приходите завтра", Toast.LENGTH_SHORT).show(); return; }
        int st = XPrefs.dayAgo(1).equals(XPrefs.getStr(this, "bonus_day", "")) ? XPrefs.getInt(this, "snow_streak", 0) + 1 : 1;
        int gain = 5 + Math.min(st, 10) * 3;
        XPrefs.putInt(this, "snow_streak", st);
        XPrefs.putStr(this, "bonus_day", today);
        Toast.makeText(this, "🎁 +" + gain + " снежинок", Toast.LENGTH_SHORT).show();
        Snow.addCaught(this, gain);
        refresh();
    }

    /** Рисует снеговика, который «одевается» с ростом звания. */
    private static final class SnowmanView extends View {
        int level;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);

        SnowmanView(Context c) {
            super(c);
            line.setStyle(Paint.Style.STROKE);
            line.setColor(0xFF9BB7D8);
        }

        @Override protected void onDraw(Canvas c) {
            float s = getWidth() / 120f;
            line.setStrokeWidth(2 * s);
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(0x33789ABE);
            c.drawOval(18 * s, 136 * s, 102 * s, 148 * s, fill);
            fill.setColor(0xFFF4F8FF);
            float br = level >= 1 ? 32 : 18;
            c.drawCircle(60 * s, 108 * s, br * s, fill);
            c.drawCircle(60 * s, 108 * s, br * s, line);
            if (level >= 2) {
                c.drawCircle(60 * s, 68 * s, 24 * s, fill);
                c.drawCircle(60 * s, 68 * s, 24 * s, line);
                fill.setColor(0xFF333333);
                c.drawCircle(52 * s, 62 * s, 2.6f * s, fill);
                c.drawCircle(68 * s, 62 * s, 2.6f * s, fill);
                c.drawCircle(60 * s, 100 * s, 2.5f * s, fill);
                c.drawCircle(60 * s, 112 * s, 2.5f * s, fill);
                fill.setColor(0xFFFF8A3D);
                c.drawCircle(64 * s, 69 * s, 4 * s, fill);
            }
            if (level >= 3) {
                fill.setColor(0xFFE5484D);
                c.drawRoundRect(38 * s, 84 * s, 82 * s, 92 * s, 4 * s, 4 * s, fill);
                c.drawRoundRect(70 * s, 88 * s, 79 * s, 110 * s, 4 * s, 4 * s, fill);
            }
            if (level == 4) {
                fill.setColor(0xFF333333);
                c.drawRoundRect(40 * s, 38 * s, 80 * s, 44 * s, 3 * s, 3 * s, fill);
                c.drawRoundRect(46 * s, 16 * s, 74 * s, 42 * s, 3 * s, 3 * s, fill);
            }
            if (level >= 5) {
                fill.setColor(0xFFE5484D);
                c.drawRoundRect(38 * s, 36 * s, 82 * s, 50 * s, 6 * s, 6 * s, fill);
                c.drawCircle(60 * s, 30 * s, 20 * s, fill);
                fill.setColor(0xFFFFFFFF);
                c.drawCircle(60 * s, 8 * s, 6 * s, fill);
            }
        }
    }
}
