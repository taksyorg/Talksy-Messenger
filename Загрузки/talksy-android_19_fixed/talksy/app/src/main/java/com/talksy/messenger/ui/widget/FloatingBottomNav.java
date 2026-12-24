package com.talksy.messenger.ui.widget;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.AbsListView;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.Prefs;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.AvatarLoader;
import com.talksy.messenger.ui.ChatsActivity;
import com.talksy.messenger.ui.NewChatActivity;
import com.talksy.messenger.ui.ProfileActivity;
import com.talksy.messenger.ui.SettingsActivity;

/**
 * Нижний «островок» Talksy: стеклянная капсула, выбранный пункт раскрывается цветным пузырём с подписью,
 * пузырь плавно переезжает между экранами, у «Чатов» бейдж непрочитанных, у «Профиля» — ваша аватарка.
 */
public final class FloatingBottomNav {
    private FloatingBottomNav() {}

    public static final String TAG = "floating_nav";
    public static final String EXTRA_FROM_NAV = "from_nav";
    private static int lastIndex = -1;

    private static final int[] ICONS = {R.drawable.ic_nav_chats, R.drawable.ic_nav_feed, R.drawable.ic_tk_contact_card, R.drawable.ic_tk_settings, R.drawable.ic_nav_person};
    private static final int[] LABELS = {R.string.nav_chats, R.string.nav_feed, R.string.nav_contacts, R.string.nav_settings, R.string.nav_profile};

    public static void attach(final Activity a, final int selected) {
        final ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null || content.findViewWithTag(TAG) != null) return;
        final int dp6 = SettingsUi.dp(a, 6);
        final int accent = ContextCompat.getColor(a, R.color.accent);
        final int idle = ContextCompat.getColor(a, R.color.text2);

        final LinearLayout pill = new LinearLayout(a);
        pill.setTag(TAG);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp6, dp6, dp6, dp6);
        // Раньше тут была своя отдельная, более слабая копия "стекла" (альфа ~42%/58% без блика) —
        // из-за этого нижний островок выглядел тусклее, чем шапка чата после апдейта LiquidGlass.
        // Теперь остров использует ту же улучшенную поверхность (плотнее + глянцевый блик сверху).
        pill.setBackground(com.talksy.messenger.data.LiquidGlass.buildGlassSurface(a, 34f));
        pill.setElevation(SettingsUi.dp(a, 16));
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            pill.setOutlineSpotShadowColor(ColorUtils.setAlphaComponent(accent, 0xAA));
            pill.setOutlineAmbientShadowColor(0x66000000);
        }

        final LinearLayout[] items = new LinearLayout[5];
        final ImageView[] icons = new ImageView[5];
        final TextView[] labels = new TextView[5];
        final GradientDrawable[] bubbles = new GradientDrawable[5];
        final int[] labelW = new int[5];
        final boolean[] avatarLoaded = {false};

        for (int i = 0; i < 5; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(a);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(SettingsUi.dp(a, 11), 0, SettingsUi.dp(a, 11), 0);
            GradientDrawable bubble = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{accent, ContextCompat.getColor(a, R.color.accent2)});
            bubble.setCornerRadius(SettingsUi.dp(a, 26));
            item.setBackground(bubble);
            bubbles[i] = bubble;

            FrameLayout box = new FrameLayout(a);
            ImageView ic = new ImageView(a);
            ic.setImageResource(ICONS[i]);
            ic.setScaleType(ImageView.ScaleType.FIT_CENTER);
            box.addView(ic, new FrameLayout.LayoutParams(SettingsUi.dp(a, 24), SettingsUi.dp(a, 24), Gravity.CENTER));
            TextView badge = new TextView(a);
            badge.setTag("badge" + i);
            badge.setTextColor(Color.WHITE);
            badge.setTextSize(9);
            badge.setTypeface(badge.getTypeface(), Typeface.BOLD);
            badge.setGravity(Gravity.CENTER);
            badge.setVisibility(View.GONE);
            GradientDrawable bb = new GradientDrawable();
            bb.setShape(GradientDrawable.OVAL);
            bb.setColor(0xFFEF4444);
            bb.setStroke(SettingsUi.dp(a, 1), ColorUtils.setAlphaComponent(ContextCompat.getColor(a, R.color.bg2), 0xFF));
            badge.setBackground(bb);
            badge.setPadding(SettingsUi.dp(a, 3), 0, SettingsUi.dp(a, 3), 0);
            FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, SettingsUi.dp(a, 15), Gravity.TOP | Gravity.END);
            bp.setMarginEnd(-SettingsUi.dp(a, 6)); bp.topMargin = -SettingsUi.dp(a, 3);
            badge.setMinWidth(SettingsUi.dp(a, 15));
            box.addView(badge, bp);
            item.addView(box, new LinearLayout.LayoutParams(SettingsUi.dp(a, 24), SettingsUi.dp(a, 24)));

            TextView lb = new TextView(a);
            lb.setText(LABELS[i]);
            lb.setTextSize(13);
            lb.setSingleLine(true);
            lb.setTypeface(lb.getTypeface(), Typeface.BOLD);
            lb.setTextColor(Color.WHITE);
            labelW[i] = (int) lb.getPaint().measureText(a.getString(LABELS[i])) + 2;
            item.addView(lb, new LinearLayout.LayoutParams(0, -2));

            AnimUtils.pressScale(item);
            item.setOnClickListener(v -> go(a, idx, selected));
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-2, SettingsUi.dp(a, 48));
            ip.setMargins(SettingsUi.dp(a, 1), 0, SettingsUi.dp(a, 1), 0);
            pill.addView(item, ip);
            items[i] = item; icons[i] = ic; labels[i] = lb;
        }

        final ProgressApplier apply = (idx, p) -> {
            bubbles[idx].setAlpha((int) (255 * p));
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) labels[idx].getLayoutParams();
            lp.width = (int) (labelW[idx] * p);
            lp.setMarginStart((int) (SettingsUi.dp(a, 7) * p));
            labels[idx].setLayoutParams(lp);
            labels[idx].setAlpha(p);
            if (!(idx == 4 && avatarLoaded[0])) {
                icons[idx].setColorFilter(ColorUtils.blendARGB(idle, Color.WHITE, p), PorterDuff.Mode.SRC_IN);
            } else {
                icons[idx].setAlpha(0.75f + 0.25f * p);
            }
        };
        final int from = lastIndex >= 0 && lastIndex != selected ? lastIndex : selected;
        for (int i = 0; i < 5; i++) apply.set(i, i == from ? 1f : 0f);
        lastIndex = selected;
        if (from != selected && AnimUtils.isEnabled(a)) {
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(420);
            va.setStartDelay(60);
            va.setInterpolator(new DecelerateInterpolator(1.6f));
            va.addUpdateListener(an -> {
                float f = (float) an.getAnimatedValue();
                apply.set(from, 1f - f);
                apply.set(selected, f);
            });
            va.start();
        } else {
            apply.set(from, 0f);
            apply.set(selected, 1f);
        }

        // аватарка вместо иконки профиля
        try {
            Prefs p = new Prefs(a);
            String url = p.get(Prefs.KEY_MY_AVATAR_URL, "");
            if (!url.isEmpty()) {
                String full = url.startsWith("http") ? url : new ApiClient(a).getBaseUrl() + url;
                AvatarLoader.loadRaw(full, 96, bmp -> {
                    if (bmp == null || a.isFinishing()) return;
                    ImageView iv = icons[4];
                    avatarLoaded[0] = true;
                    iv.clearColorFilter();
                    iv.setImageBitmap(bmp);
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    iv.setClipToOutline(true);
                    iv.setOutlineProvider(new android.view.ViewOutlineProvider() {
                        @Override public void getOutline(View v, android.graphics.Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
                    });
                    iv.setAlpha(selected == 4 ? 1f : 0.75f);
                });
            }
        } catch (Exception ignored) {}

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = SettingsUi.dp(a, 16);
        content.addView(pill, lp);
        padScrollables(content, SettingsUi.dp(a, 96));
    }

    private interface ProgressApplier { void set(int idx, float p); }

    public static void setBadge(Activity a, int idx, int count) {
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null) return;
        View pill = content.findViewWithTag(TAG);
        if (pill == null) return;
        View b = pill.findViewWithTag("badge" + idx);
        if (!(b instanceof TextView)) return;
        TextView t = (TextView) b;
        t.setText(count > 99 ? "99+" : String.valueOf(count));
        t.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
    }

    /** Прячет островок при прокрутке вниз и возвращает при прокрутке вверх. */
    public static void bindScroll(final Activity a, RecyclerView rv) {
        if (rv == null) return;
        rv.addOnScrollListener(new RecyclerView.OnScrollListener() {
            boolean hidden;
            @Override public void onScrolled(RecyclerView r, int dx, int dy) {
                ViewGroup content = a.findViewById(android.R.id.content);
                View pill = content == null ? null : content.findViewWithTag(TAG);
                if (pill == null) return;
                if (dy > 10 && !hidden) {
                    hidden = true;
                    pill.animate().translationY(SettingsUi.dp(a, 110)).setDuration(220).start();
                } else if (dy < -10 && hidden) {
                    hidden = false;
                    pill.animate().translationY(0).setDuration(240).start();
                }
            }
        });
    }

    private static void padScrollables(View v, int extra) {
        if (TAG.equals(v.getTag())) return;
        if (v instanceof ScrollView || v instanceof androidx.core.widget.NestedScrollView
                || v instanceof RecyclerView || v instanceof AbsListView) {
            ViewGroup g = (ViewGroup) v;
            g.setPadding(g.getPaddingLeft(), g.getPaddingTop(), g.getPaddingRight(), g.getPaddingBottom() + extra);
            g.setClipToPadding(false);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) padScrollables(g.getChildAt(i), extra);
        }
    }

    private static void go(Activity a, int idx, int selected) {
        if (idx == selected) return;
        Intent i;
        switch (idx) {
            case 0: i = new Intent(a, ChatsActivity.class); i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP); break;
            case 1: i = new Intent(a, com.talksy.messenger.extra.FeedActivity.class); break;
            case 2: i = new Intent(a, NewChatActivity.class); break;
            case 3: i = new Intent(a, SettingsActivity.class); break;
            default: i = new Intent(a, ProfileActivity.class); break;
        }
        i.putExtra(EXTRA_FROM_NAV, true);
        a.startActivity(i);
        a.overridePendingTransition(0, 0);
        if (!(a instanceof ChatsActivity) && idx != 0) a.finish();
    }
}
