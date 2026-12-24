package com.talksy.messenger.ui;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.GiftAnim;
import com.talksy.messenger.data.Notices;
import com.talksy.messenger.ui.widget.FxView;
import com.talksy.messenger.ui.widget.SettingsUi;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Полноэкранное поздравление: подарок трясётся, взрывается салютом, летят конфетти и шарики,
 * возраст отсчитывается до нужного числа, текст печатается, внизу кнопка «Забрать подарок».
 */
public class CelebrationActivity extends BaseActivity {

    public static final String EXTRA_ID = "notice_id";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_BODY = "body";
    public static final String EXTRA_AGE = "age";
    public static final String EXTRA_USER = "username";
    public static final String EXTRA_GIFT = "gift_id";
    public static final String EXTRA_PREVIEW = "preview";

    public static void launch(Context c, long id, String title, String body, int age, String user, String gift, boolean preview) {
        Intent i = new Intent(c, CelebrationActivity.class);
        i.putExtra(EXTRA_ID, id);
        i.putExtra(EXTRA_TITLE, title);
        i.putExtra(EXTRA_BODY, body);
        i.putExtra(EXTRA_AGE, age);
        i.putExtra(EXTRA_USER, user);
        i.putExtra(EXTRA_GIFT, gift);
        i.putExtra(EXTRA_PREVIEW, preview);
        if (!(c instanceof android.app.Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        c.startActivity(i);
    }

    private final Handler h = new Handler(Looper.getMainLooper());
    private final List<Runnable> pending = new ArrayList<>();
    private final Random rnd = new Random();
    private FxView fx;
    private View flash;
    private ImageView gift;
    private TextView titleV, nameV, captionV, ageV, bodyV;
    private FrameLayout ring;
    private LinearLayout buttons;
    private boolean boomed;
    private boolean anim;
    private int age;
    private String body = "", giftId = "";

    private int dp(float v) { return SettingsUi.dp(this, v); }

    private void later(long ms, Runnable r) {
        pending.add(r);
        h.postDelayed(r, ms);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        anim = AnimUtils.isEnabled(this);

        Intent in = getIntent();
        String title = in.getStringExtra(EXTRA_TITLE);
        body = in.getStringExtra(EXTRA_BODY) == null ? "" : in.getStringExtra(EXTRA_BODY);
        age = in.getIntExtra(EXTRA_AGE, 0);
        String user = in.getStringExtra(EXTRA_USER);
        giftId = in.getStringExtra(EXTRA_GIFT) == null ? "" : in.getStringExtra(EXTRA_GIFT);
        if (!in.getBooleanExtra(EXTRA_PREVIEW, false)) {
            long id = in.getLongExtra(EXTRA_ID, 0);
            if (id != 0) Notices.markCelebrated(this, id);
        }

        FrameLayout root = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF1B0B3D, 0xFF4A1580, 0xFF0B1226});
        root.setBackground(bg);

        fx = new FxView(this);
        root.addView(fx, new FrameLayout.LayoutParams(-1, -1));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(24), dp(56), dp(24), dp(32));
        sv.addView(col, new FrameLayout.LayoutParams(-1, -2));
        root.addView(sv, new FrameLayout.LayoutParams(-1, -1));

        gift = new ImageView(this);
        int gid = getResources().getIdentifier("eco_gift_" + (giftId.isEmpty() ? "party_bomb" : giftId), "drawable", getPackageName());
        if (gid == 0) gid = getResources().getIdentifier("eco_gift_party_bomb", "drawable", getPackageName());
        gift.setImageResource(gid);
        col.addView(gift, new LinearLayout.LayoutParams(dp(220), dp(220)));

        titleV = text(title != null && !title.isEmpty() ? title : getString(R.string.celebrate_title_default), 30, true, Color.WHITE);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = dp(12);
        col.addView(titleV, tp);

        if (user != null && !user.isEmpty()) {
            nameV = text("@" + user.replace("@", ""), 22, true, 0xFFFFD60A);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-2, -2);
            np.topMargin = dp(4);
            col.addView(nameV, np);
        }

        if (age > 0) {
            captionV = text(getString(R.string.celebrate_age_caption), 14, false, 0xCCFFFFFF);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            cp.topMargin = dp(18);
            col.addView(captionV, cp);
            ring = new FrameLayout(this);
            GradientDrawable rg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFFFF595E, 0xFFFFD60A});
            rg.setShape(GradientDrawable.OVAL);
            ring.setBackground(rg);
            ageV = text("0", 52, true, Color.WHITE);
            ageV.setGravity(Gravity.CENTER);
            ring.addView(ageV, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(dp(112), dp(112));
            rp.topMargin = dp(8);
            col.addView(ring, rp);
        }

        bodyV = text("", 16, false, 0xEEFFFFFF);
        bodyV.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
        bp.topMargin = dp(18);
        col.addView(bodyV, bp);

        buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.VERTICAL);
        buttons.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView take = button(getString(giftId.isEmpty() ? R.string.celebrate_thanks : R.string.celebrate_take), true);
        take.setOnClickListener(v -> {
            if (!giftId.isEmpty()) {
                startActivity(new Intent(this, MyGiftsActivity.class));
                AnimUtils.forward(this);
            }
            finish();
        });
        TextView thanks = button(getString(R.string.celebrate_close), false);
        thanks.setOnClickListener(v -> { finish(); AnimUtils.back(this); });
        buttons.addView(take, new LinearLayout.LayoutParams(-1, dp(52)));
        LinearLayout.LayoutParams th = new LinearLayout.LayoutParams(-1, dp(48));
        th.topMargin = dp(8);
        if (!giftId.isEmpty()) buttons.addView(thanks, th);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = dp(24);
        col.addView(buttons, bl);

        flash = new View(this);
        flash.setBackgroundColor(Color.WHITE);
        flash.setAlpha(0f);
        flash.setClickable(false);
        root.addView(flash, new FrameLayout.LayoutParams(-1, -1));

        root.setOnClickListener(v -> { if (!boomed) boom(); });
        setContentView(root);

        for (View v : new View[]{titleV, nameV, captionV, ring, bodyV, buttons}) {
            if (v != null && anim) v.setAlpha(0f);
        }
        if (anim) {
            gift.setScaleX(0f);
            gift.setScaleY(0f);
            later(250, this::intro);
        } else {
            boomed = true;
            showAll();
        }
    }

    private TextView text(String s, int sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setShadowLayer(dp(6), 0, dp(2), 0x66000000);
        return t;
    }

    private TextView button(String s, boolean primary) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(16);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(primary ? 0xFF2A0B55 : Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(26));
        if (primary) g.setColor(0xFFFFD60A);
        else g.setColor(0x22FFFFFF);
        t.setBackground(g);
        AnimUtils.pressScale(t);
        return t;
    }

    private void intro() {
        gift.animate().scaleX(1f).scaleY(1f).setDuration(650).setInterpolator(new OvershootInterpolator(2.4f)).start();
        gift.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        later(850, () -> {
            if (boomed) return;
            ObjectAnimator shake = ObjectAnimator.ofPropertyValuesHolder(gift,
                    PropertyValuesHolder.ofKeyframe(View.ROTATION,
                            android.animation.Keyframe.ofFloat(0f, 0f), android.animation.Keyframe.ofFloat(0.12f, -10f),
                            android.animation.Keyframe.ofFloat(0.26f, 10f), android.animation.Keyframe.ofFloat(0.4f, -14f),
                            android.animation.Keyframe.ofFloat(0.55f, 14f), android.animation.Keyframe.ofFloat(0.7f, -8f),
                            android.animation.Keyframe.ofFloat(0.85f, 8f), android.animation.Keyframe.ofFloat(1f, 0f)),
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.14f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.14f));
            shake.setDuration(1100);
            shake.start();
            gift.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        });
        later(2050, () -> { if (!boomed) boom(); });
    }

    private void boom() {
        if (boomed) return;
        boomed = true;
        gift.animate().cancel();
        flash.animate().cancel();
        flash.setAlpha(0.85f);
        flash.animate().alpha(0f).setDuration(520).start();
        gift.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        float cx = fx.getWidth() / 2f, cy = dp(56) + dp(110);
        fx.burst(cx, cy, 70, true);
        int[] cols = {0xFFFFD60A, 0xFFFF595E, 0xFF4CC9F0, 0xFF7CFF6B, 0xFFFF82C8};
        for (int i = 0; i < 6; i++) {
            final int c = cols[i % cols.length];
            later(150 + i * 330, () -> fx.firework(fx.getWidth() * (0.15f + rnd.nextFloat() * 0.7f), dp(110) + rnd.nextFloat() * dp(260), c));
        }
        fx.setConfettiRain(true, 26f);
        fx.setBalloons(true, 1.4f);
        later(7000, () -> fx.setConfettiRain(false, 0));
        later(9000, () -> fx.setBalloons(false, 0));

        gift.setRotation(0f);
        gift.setScaleX(0.7f);
        gift.setScaleY(0.7f);
        gift.animate().scaleX(1f).scaleY(1f).setDuration(700).setInterpolator(new OvershootInterpolator(3.4f))
                .withEndAction(() -> GiftAnim.idle(gift)).start();

        reveal(titleV, 250);
        reveal(nameV, 650);
        if (ring != null) {
            reveal(captionV, 950);
            reveal(ring, 1050);
            later(1150, this::countAge);
        }
        long t = ring != null ? 2700 : 1200;
        later(t, this::typeBody);
        later(t + 1500, () -> reveal(buttons, 0));
    }

    private void reveal(View v, long delay) {
        if (v == null) return;
        v.setTranslationY(dp(36));
        v.setScaleX(0.85f);
        v.setScaleY(0.85f);
        later(delay, () -> v.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(520)
                .setInterpolator(new OvershootInterpolator(1.8f)).start());
    }

    private void countAge() {
        ValueAnimator a = ValueAnimator.ofInt(0, age);
        a.setDuration(Math.min(1700, 400 + age * 45L));
        a.setInterpolator(new DecelerateInterpolator(1.4f));
        a.addUpdateListener(an -> ageV.setText(String.valueOf((int) an.getAnimatedValue())));
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                ring.animate().scaleX(1.18f).scaleY(1.18f).setDuration(160).withEndAction(() ->
                        ring.animate().scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(new OvershootInterpolator(4f)).start()).start();
                int[] loc = new int[2], base = new int[2];
                ring.getLocationOnScreen(loc);
                fx.getLocationOnScreen(base);
                fx.burst(loc[0] - base[0] + ring.getWidth() / 2f, loc[1] - base[1] + ring.getHeight() / 2f, 40, true);
                ring.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            }
        });
        a.start();
    }

    private void typeBody() {
        if (body.isEmpty()) return;
        bodyV.setAlpha(1f);
        final int step = Math.max(1, body.length() / 140);
        final int[] pos = {0};
        Runnable r = new Runnable() {
            @Override public void run() {
                pos[0] = Math.min(body.length(), pos[0] + step);
                bodyV.setText(body.substring(0, pos[0]));
                if (pos[0] < body.length()) later(28, this);
            }
        };
        r.run();
    }

    private void showAll() {
        gift.setScaleX(1f);
        gift.setScaleY(1f);
        for (View v : new View[]{titleV, nameV, captionV, ring, bodyV, buttons}) if (v != null) v.setAlpha(1f);
        if (ageV != null) ageV.setText(String.valueOf(age));
        bodyV.setText(body);
    }

    @Override
    protected void onDestroy() {
        for (Runnable r : pending) h.removeCallbacks(r);
        pending.clear();
        if (fx != null) fx.clear();
        if (gift != null) GiftAnim.stop(gift);
        super.onDestroy();
    }
}
