package com.talksy.messenger.ui;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.core.content.ContextCompat;

import com.talksy.messenger.R;
import com.talksy.messenger.data.Prefs;
import com.talksy.messenger.ui.widget.SettingsUi;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Пользовательская раскладка вертикального списка пунктов: порядок и скрытые пункты хранятся в Prefs
 * ("ui_layout_&lt;screen&gt;") и применяются при каждом открытии экрана. Режим изменения: пункты дрожат,
 * перетаскиваются, «−» скрывает, «+» возвращает; «Готово» сохраняет, назад — отменяет.
 */
final class UiCustomizer {
    static final class Item {
        final String key;
        final View view;
        final BooleanSupplier available;
        Item(String key, View view, BooleanSupplier available) { this.key = key; this.view = view; this.available = available; }
        Item(String key, View view) { this(key, view, () -> true); }
    }

    private final Activity a;
    private final String screen;
    private final LinearLayout container;
    private final List<Item> items;
    private final Prefs prefs;
    private final List<String> order = new ArrayList<>();
    private final Set<String> hidden = new LinkedHashSet<>();
    private boolean editing;
    private View banner;
    private final Random rnd = new Random();
    private OnBackPressedCallback back;

    UiCustomizer(Activity a, String screen, LinearLayout container, List<Item> items) {
        this.a = a; this.screen = screen; this.container = container; this.items = items;
        this.prefs = new Prefs(a);
        load();
    }

    private String prefKey() { return "ui_layout_" + screen; }

    private void load() {
        try {
            JSONObject o = new JSONObject(prefs.get(prefKey(), "{}"));
            JSONArray ord = o.optJSONArray("order");
            if (ord != null) for (int i = 0; i < ord.length(); i++) order.add(ord.getString(i));
            JSONArray h = o.optJSONArray("hidden");
            if (h != null) for (int i = 0; i < h.length(); i++) hidden.add(h.getString(i));
        } catch (Exception ignored) {}
    }

    private void save() {
        try {
            JSONObject o = new JSONObject();
            o.put("order", new JSONArray(order));
            o.put("hidden", new JSONArray(hidden));
            prefs.put(prefKey(), o.toString());
        } catch (Exception ignored) {}
    }

    /** Пункты в сохранённом порядке; новые (которых нет в сохранении) идут в конец в исходном порядке. */
    private List<Item> sorted() {
        List<Item> out = new ArrayList<>();
        for (String k : order) for (Item it : items) if (it.key.equals(k) && !out.contains(it)) out.add(it);
        for (Item it : items) if (!out.contains(it)) out.add(it);
        return out;
    }

    private static void detach(View v) {
        if (v.getParent() instanceof ViewGroup) ((ViewGroup) v.getParent()).removeView(v);
    }

    /** Обычный режим: только видимые пункты в нужном порядке; долгое нажатие включает режим изменения. */
    void applyLayout() {
        if (editing) return;
        container.removeAllViews();
        boolean first = true;
        for (Item it : sorted()) {
            if (!it.available.getAsBoolean() || hidden.contains(it.key)) continue;
            detach(it.view);
            if (!first) SettingsUi.divider(container);
            first = false;
            container.addView(it.view);
            it.view.setOnLongClickListener(v -> { enterEdit(); return true; });
        }
        container.setVisibility(first ? View.GONE : View.VISIBLE);
    }

    static View editButton(final Activity a, final Runnable onClick) {
        TextView t = new TextView(a);
        t.setText(R.string.cz_edit);
        t.setTextColor(ContextCompat.getColor(a, R.color.accent));
        t.setTextSize(14);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, SettingsUi.dp(a, 14), 0, SettingsUi.dp(a, 14));
        t.setTag("cz_btn");
        t.setOnClickListener(v -> onClick.run());
        t.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return t;
    }

    boolean isEditing() { return editing; }

    void enterEdit() {
        if (editing) return;
        editing = true;
        container.removeAllViews();
        for (Item it : sorted()) {
            if (!it.available.getAsBoolean()) continue;
            it.view.setOnLongClickListener(null);
            detach(it.view);
            container.addView(makeFrame(it));
        }
        container.setVisibility(View.VISIBLE);
        LinearLayout root = a.findViewById(R.id.settings_root);
        if (root != null) {
            View s = root.findViewWithTag("search");
            if (s != null) s.setVisibility(View.GONE);
            View b = root.findViewWithTag("cz_btn");
            if (b != null) b.setVisibility(View.GONE);
            banner = buildBanner();
            root.addView(banner, 0);
        }
        if (a instanceof androidx.activity.ComponentActivity) {
            back = new OnBackPressedCallback(true) {
                @Override public void handleOnBackPressed() { a.recreate(); }
            };
            ((androidx.activity.ComponentActivity) a).getOnBackPressedDispatcher().addCallback((androidx.activity.ComponentActivity) a, back);
        }
    }

    private View buildBanner() {
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ContextCompat.getColor(a, R.color.bg3));
        bg.setCornerRadius(SettingsUi.dp(a, 16));
        bar.setBackground(bg);
        int p = SettingsUi.dp(a, 14);
        bar.setPadding(p, p, p, p);
        TextView hint = new TextView(a);
        hint.setText(R.string.cz_banner);
        hint.setTextColor(ContextCompat.getColor(a, R.color.text2));
        hint.setTextSize(13);
        bar.addView(hint);
        LinearLayout btns = new LinearLayout(a);
        btns.setGravity(Gravity.END);
        btns.setPadding(0, SettingsUi.dp(a, 10), 0, 0);
        btns.addView(pill(a.getString(R.string.cz_reset), false, v -> {
            prefs.put(prefKey(), "{}");
            a.recreate();
        }));
        View done = pill(a.getString(R.string.cz_done), true, v -> {
            order.clear();
            for (int i = 0; i < container.getChildCount(); i++) order.add(String.valueOf(container.getChildAt(i).getTag()));
            save();
            a.recreate();
        });
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-2, -2);
        dp.setMarginStart(SettingsUi.dp(a, 10));
        btns.addView(done, dp);
        bar.addView(btns);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = SettingsUi.dp(a, 12);
        bar.setLayoutParams(lp);
        return bar;
    }

    private TextView pill(String text, boolean primary, View.OnClickListener c) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(14);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(SettingsUi.dp(a, 18), SettingsUi.dp(a, 9), SettingsUi.dp(a, 18), SettingsUi.dp(a, 9));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(SettingsUi.dp(a, 20));
        g.setColor(primary ? ContextCompat.getColor(a, R.color.accent) : ContextCompat.getColor(a, R.color.bg2));
        t.setBackground(g);
        t.setTextColor(primary ? Color.WHITE : ContextCompat.getColor(a, R.color.text1));
        t.setOnClickListener(c);
        return t;
    }

    private View makeFrame(final Item it) {
        final FrameLayout frame = new FrameLayout(a) {
            @Override public boolean onInterceptTouchEvent(MotionEvent e) { return true; }
        };
        frame.setTag(it.key);
        frame.setPadding(SettingsUi.dp(a, 34), 0, 0, 0);
        frame.addView(it.view, new FrameLayout.LayoutParams(-1, -2));
        View line = new View(a);
        line.setBackgroundColor(ContextCompat.getColor(a, R.color.border1));
        FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(-1, Math.max(1, SettingsUi.dp(a, 1)), Gravity.BOTTOM);
        ll.setMarginStart(SettingsUi.dp(a, 56));
        frame.addView(line, ll);

        final TextView badge = new TextView(a);
        badge.setGravity(Gravity.CENTER);
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(16);
        badge.setTypeface(badge.getTypeface(), Typeface.BOLD);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(SettingsUi.dp(a, 22), SettingsUi.dp(a, 22), Gravity.CENTER_VERTICAL);
        bp.setMarginStart(SettingsUi.dp(a, 6));
        frame.addView(badge, bp);
        paintBadge(badge, it.view, hidden.contains(it.key));

        ObjectAnimator jig = ObjectAnimator.ofFloat(frame, View.ROTATION, -0.8f, 0.8f);
        jig.setDuration(110 + rnd.nextInt(60));
        jig.setRepeatMode(ObjectAnimator.REVERSE);
        jig.setRepeatCount(ObjectAnimator.INFINITE);
        jig.setStartDelay(rnd.nextInt(120));
        jig.start();

        final int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        final int badgeZone = SettingsUi.dp(a, 46);
        frame.setOnTouchListener(new View.OnTouchListener() {
            float startRaw;
            boolean dragging, tapCandidate;
            int from, target;

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startRaw = e.getRawY(); dragging = false;
                        tapCandidate = e.getX() < badgeZone;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dy = e.getRawY() - startRaw;
                        if (!dragging && Math.abs(dy) > slop) {
                            dragging = true;
                            from = target = container.indexOfChild(v);
                            v.setElevation(SettingsUi.dp(a, 8));
                            v.animate().scaleX(1.03f).scaleY(1.03f).setDuration(120).start();
                            if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                            v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                        }
                        if (dragging) {
                            v.setTranslationY(dy);
                            target = previewTarget(from, dy);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (dragging) {
                            drop(v, from, target, e.getRawY() - startRaw);
                        } else if (tapCandidate && e.getActionMasked() == MotionEvent.ACTION_UP) {
                            boolean nowHidden = !hidden.contains(it.key);
                            if (nowHidden) hidden.add(it.key); else hidden.remove(it.key);
                            paintBadge(badge, it.view, nowHidden);
                        }
                        dragging = false;
                        return true;
                }
                return true;
            }
        });
        return frame;
    }

    private void paintBadge(TextView badge, View row, boolean isHidden) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(isHidden ? 0xFF22C55E : 0xFFEF4444);
        badge.setBackground(g);
        badge.setText(isHidden ? "+" : "−");
        row.setAlpha(isHidden ? 0.35f : 1f);
    }

    private float natTop(int idx) {
        float top = 0;
        for (int k = 0; k < idx; k++) top += container.getChildAt(k).getHeight();
        return top;
    }

    /** Куда встанет перетаскиваемый пункт при данном смещении; соседи раздвигаются, сам список не меняется до отпускания. */
    private int previewTarget(int from, float dy) {
        View f = container.getChildAt(from);
        float h = f.getHeight();
        float center = natTop(from) + h / 2f + dy;
        int target = from;
        int n = container.getChildCount();
        for (int j = from + 1; j < n; j++) {
            float cj = natTop(j) + container.getChildAt(j).getHeight() / 2f;
            if (center > cj) target = j;
        }
        for (int j = from - 1; j >= 0; j--) {
            float cj = natTop(j) + container.getChildAt(j).getHeight() / 2f;
            if (center < cj) target = j;
        }
        for (int j = 0; j < n; j++) {
            if (j == from) continue;
            float shift = 0;
            if (target > from && j > from && j <= target) shift = -h;
            else if (target < from && j >= target && j < from) shift = h;
            container.getChildAt(j).animate().translationY(shift).setDuration(140).start();
        }
        return target;
    }

    private void drop(View frame, int from, int target, float dy) {
        float oldVisual = natTop(from) + dy;
        for (int j = 0; j < container.getChildCount(); j++) {
            View c = container.getChildAt(j);
            c.animate().cancel();
            if (c != frame) c.setTranslationY(0);
        }
        if (target != from) {
            container.removeView(frame);
            container.addView(frame, target);
        }
        float newNat = natTop(container.indexOfChild(frame));
        frame.setTranslationY(oldVisual - newNat);
        frame.animate().translationY(0).scaleX(1f).scaleY(1f).setDuration(170).withEndAction(() -> frame.setElevation(0)).start();
    }
}
