package com.talksy.messenger.ui;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.IconManager;
import com.talksy.messenger.data.Prefs;
import com.talksy.messenger.ui.widget.SettingsUi;

import java.util.ArrayList;
import java.util.List;

final class SettingsRedesign {
    private SettingsRedesign() {}

    private static final int[][] PALETTE = {
            {0xFF6366F1, 0xFF8B5CF6}, {0xFF06B6D4, 0xFF3B82F6}, {0xFF22C55E, 0xFF059669},
            {0xFFF97316, 0xFFEF4444}, {0xFFEC4899, 0xFFC026D3}, {0xFFEAB308, 0xFFF97316}
    };

    private static final class Section {
        TextView header;
        ViewGroup card;
        boolean wasGone;
        boolean collapsible;
        boolean open = true;
        String title = "";
        List<View> rows = new ArrayList<>();
        List<View> dividers = new ArrayList<>();
        java.util.Set<View> goneRows = new java.util.HashSet<>();
        java.util.Set<View> goneDividers = new java.util.HashSet<>();
    }

    private static int dp(Activity a, float v) { return SettingsUi.dp(a, v); }

    static void apply(final Activity a, final LinearLayout root) { apply(a, root, null, true, true); }

    /** tiles != null: главный экран-«хаб» — карточки скрыты, виден только tiles; поиск находит любые функции. */
    static void apply(final Activity a, final LinearLayout root, final View tiles, boolean hero, boolean footer) {
        if (root == null || root.getTag() != null) return;
        root.setTag("redesigned");
        final List<Section> sections = new ArrayList<>();
        Section pendingHeader = null;
        int colorIdx = 0;
        for (int i = 0; i < root.getChildCount(); i++) {
            View v = root.getChildAt(i);
            if (v instanceof TextView && !(v instanceof EditText) && v.getClass() == TextView.class
                    && ((TextView) v).getText().length() < 40 && v.getTag() == null && isHeader((TextView) v)) {
                pendingHeader = new Section();
                pendingHeader.header = (TextView) v;
                pendingHeader.title = ((TextView) v).getText().toString();
                continue;
            }
            if (v instanceof LinearLayout && ((LinearLayout) v).getOrientation() == LinearLayout.VERTICAL && isCard((LinearLayout) v)) {
                Section s = pendingHeader != null ? pendingHeader : new Section();
                pendingHeader = null;
                s.card = (ViewGroup) v;
                s.wasGone = v.getVisibility() == View.GONE;
                s.collapsible = s.header != null;
                collect(s, a);
                styleIcons(a, s, PALETTE[colorIdx++ % PALETTE.length]);
                sections.add(s);
            } else {
                pendingHeader = null;
            }
        }
        for (final Section s : sections) {
            if (s.header == null) continue;
            s.open = true;
            s.collapsible = false;
            decorateHeader(a, s);
            s.header.setOnClickListener(null);
            s.header.setClickable(false);
        }
        if (tiles != null) {
            for (int i = 0; i < root.getChildCount(); i++) root.getChildAt(i).setVisibility(View.GONE);
        }
        if (footer) root.addView(buildFooter(a));
        root.addView(buildSearch(a, root, sections, tiles), 0);
        if (hero) root.addView(buildHero(a), 0);
        if (tiles != null) {
            if (tiles.getParent() instanceof ViewGroup) ((ViewGroup) tiles.getParent()).removeView(tiles);
            root.addView(tiles, hero ? 2 : 1);
        }
    }

    private static boolean isHeader(TextView t) {
        return t.getTypeface() != null && t.getTypeface().isBold() && !t.isClickable();
    }

    private static boolean isCard(LinearLayout l) {
        return l.getChildCount() > 0;
    }

    private static void collect(Section s, Activity a) {
        for (int i = 0; i < s.card.getChildCount(); i++) {
            View c = s.card.getChildAt(i);
            if (c.getLayoutParams() != null && c.getLayoutParams().height == dp(a, 1) && !(c instanceof ViewGroup)) s.dividers.add(c);
            else s.rows.add(c);
            if (c.getVisibility() == View.GONE) {
                if (s.rows.contains(c)) s.goneRows.add(c); else s.goneDividers.add(c);
            }
        }
    }

    private static void styleIcons(Activity a, Section s, int[] g) {
        for (View row : s.rows) styleIcon(a, row, g);
    }

    static void styleIcon(Activity a, View row, int[] g) {
        if (!(row instanceof ViewGroup)) return;
        ViewGroup r = (ViewGroup) row;
        for (int i = 0; i < r.getChildCount(); i++) {
            View c = r.getChildAt(i);
            if (c instanceof ImageView && c.getLayoutParams() != null && c.getLayoutParams().width == dp(a, 32)) {
                ImageView iv = (ImageView) c;
                GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, g);
                bg.setCornerRadius(dp(a, 11));
                iv.setBackground(bg);
                iv.setColorFilter(Color.WHITE);
                iv.setImageTintList(null);
                ViewGroup.LayoutParams lp = iv.getLayoutParams();
                lp.width = dp(a, 36);
                lp.height = dp(a, 36);
                iv.setLayoutParams(lp);
                iv.setPadding(dp(a, 8), dp(a, 8), dp(a, 8), dp(a, 8));
            }
        }
    }

    private static void decorateHeader(Activity a, Section s) {
        s.header.setText(s.title.replace("▾  ", "").replace("▸  ", "").toUpperCase());
        s.header.setTextSize(12);
        s.header.setLetterSpacing(0.06f);
        s.header.setTextColor(ContextCompat.getColor(a, R.color.text2));
        s.header.setPadding(dp(a, 4), dp(a, 8), dp(a, 4), dp(a, 8));
    }

    private static void toggle(LinearLayout root, Section s) {
        s.open = !s.open;
        TransitionManager.beginDelayedTransition(root, new AutoTransition().setDuration(260));
        s.card.setVisibility(s.open && !s.wasGone ? View.VISIBLE : View.GONE);
        decorateHeader((Activity) root.getContext(), s);
    }

    private static View buildHero(final Activity a) {
        Prefs p = new Prefs(a);
        LinearLayout hero = new LinearLayout(a);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(dp(a, 12), dp(a, 14), dp(a, 12), dp(a, 14));
        final ImageView av = new ImageView(a);
        av.setScaleType(ImageView.ScaleType.CENTER_CROP);
        String name = p.get(Prefs.KEY_MY_NAME, "");
        GradientDrawable ag = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{ContextCompat.getColor(a, R.color.accent), 0xFFC026D3});
        ag.setShape(GradientDrawable.OVAL);
        av.setBackground(ag);
        av.setClipToOutline(true);
        av.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        hero.addView(av, new LinearLayout.LayoutParams(dp(a, 96), dp(a, 96)));
        final TextView letter = new TextView(a);
        // буква поверх, пока нет фото
        FrameLayout box = new FrameLayout(a);
        hero.removeView(av);
        box.addView(av, new FrameLayout.LayoutParams(dp(a, 96), dp(a, 96)));
        letter.setText(name.trim().isEmpty() ? "?" : name.trim().substring(0, name.trim().offsetByCodePoints(0, 1)).toUpperCase());
        letter.setGravity(Gravity.CENTER);
        letter.setTextColor(Color.WHITE);
        letter.setTextSize(38);
        letter.setTypeface(letter.getTypeface(), Typeface.BOLD);
        box.addView(letter, new FrameLayout.LayoutParams(dp(a, 96), dp(a, 96)));
        hero.addView(box, new LinearLayout.LayoutParams(dp(a, 96), dp(a, 96)));
        String url = p.get(Prefs.KEY_MY_AVATAR_URL, "");
        if (!url.isEmpty()) {
            String full = url.startsWith("http") ? url : new com.talksy.messenger.net.ApiClient(a).getBaseUrl() + url;
            com.talksy.messenger.net.AvatarLoader.loadRaw(full, 256, bmp -> { if (bmp != null) { av.setImageBitmap(bmp); letter.setVisibility(View.GONE); } });
        }
        TextView n = new TextView(a);
        n.setText(name.isEmpty() ? a.getString(R.string.settings_hero_profile) : name);
        n.setTextColor(ContextCompat.getColor(a, R.color.text1));
        n.setTextSize(22);
        n.setTypeface(n.getTypeface(), Typeface.BOLD);
        n.setSingleLine(true);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-2, -2);
        np.topMargin = dp(a, 10);
        hero.addView(n, np);
        final TextView sub = new TextView(a);
        String handle = p.get(Prefs.KEY_MY_HANDLE, "");
        String phone = p.get(Prefs.KEY_PHONE, "");
        sub.setText(joinSub(phone, handle));
        sub.setTextColor(ContextCompat.getColor(a, R.color.text2));
        sub.setTextSize(14);
        hero.addView(sub);
        final String myId = p.get(Prefs.KEY_USER_ID, "");
        if (!myId.isEmpty() && !"0".equals(myId)) {
            TextView idv = new TextView(a);
            idv.setText(a.getString(R.string.my_id_line, myId));
            idv.setTextColor(ContextCompat.getColor(a, R.color.accent));
            idv.setTextSize(13);
            idv.setPadding(dp(a, 12), dp(a, 6), dp(a, 12), dp(a, 2));
            idv.setOnClickListener(v -> {
                ((android.content.ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("id", myId));
                android.widget.Toast.makeText(a, R.string.my_id_copied, android.widget.Toast.LENGTH_SHORT).show();
            });
            hero.addView(idv);
        }
        new com.talksy.messenger.net.ApiClient(a).getProfile((ok, user, err) -> {
            if (!ok || user == null || a.isFinishing()) return;
            sub.setText(joinSub(user.phone == null ? phone : user.phone, user.handle == null ? handle : user.handle));
        });
        hero.setOnClickListener(v -> { a.startActivity(new Intent(a, ProfileActivity.class)); AnimUtils.forward(a); });
        AnimUtils.press(hero);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(a, 8);
        hero.setLayoutParams(lp);
        return hero;
    }

    private static String joinSub(String phone, String handle) {
        String h = handle == null ? "" : handle;
        if (!h.isEmpty() && !h.startsWith("@")) h = "@" + h;
        if (phone == null || phone.isEmpty()) return h;
        return h.isEmpty() ? phone : phone + " • " + h;
    }

    private static View buildFooter(Activity a) {
        TextView f = new TextView(a);
        String v = "";
        try { v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignored) {}
        f.setText(a.getString(R.string.settings_footer, v));
        f.setGravity(Gravity.CENTER);
        f.setTextSize(12);
        f.setTextColor(ContextCompat.getColor(a, R.color.text3));
        f.setPadding(0, dp(a, 18), 0, dp(a, 24));
        return f;
    }

    private static View buildSearch(final Activity a, final LinearLayout root, final List<Section> sections, final View tiles) {
        LinearLayout box = new LinearLayout(a);
        box.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ContextCompat.getColor(a, R.color.bg3));
        bg.setCornerRadius(dp(a, 16));
        box.setBackground(bg);
        box.setPadding(dp(a, 14), 0, dp(a, 14), 0);
        TextView ic = new TextView(a);
        IconManager.set(ic, "search", 20, ContextCompat.getColor(a, R.color.text3));
        box.addView(ic);
        EditText inp = new EditText(a);
        inp.setBackground(null);
        inp.setHint(R.string.settings_search_hint);
        inp.setSingleLine(true);
        inp.setTextColor(ContextCompat.getColor(a, R.color.text1));
        inp.setHintTextColor(ContextCompat.getColor(a, R.color.text3));
        inp.setTextSize(14);
        inp.setPadding(dp(a, 10), dp(a, 13), 0, dp(a, 13));
        box.addView(inp, new LinearLayout.LayoutParams(0, -2, 1f));
        inp.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            public void onTextChanged(CharSequence s, int x, int y, int z) {}
            public void afterTextChanged(Editable e) { filter(root, sections, tiles, e.toString().trim().toLowerCase()); }
        });
        box.setTag("search");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(a, 6);
        box.setLayoutParams(lp);
        return box;
    }

    private static void collectText(View v, StringBuilder sb) {
        if (v instanceof TextView) sb.append(((TextView) v).getText()).append(' ');
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectText(g.getChildAt(i), sb);
        }
    }

    private static void filter(LinearLayout root, List<Section> sections, View tiles, String q) {
        TransitionManager.beginDelayedTransition(root, new AutoTransition().setDuration(180));
        boolean hub = tiles != null;
        if (hub) tiles.setVisibility(q.isEmpty() ? View.VISIBLE : View.GONE);
        for (Section s : sections) {
            if (s.wasGone) continue;
            if (q.isEmpty()) {
                for (View r : s.rows) r.setVisibility(s.goneRows.contains(r) ? View.GONE : View.VISIBLE);
                for (View d : s.dividers) d.setVisibility(s.goneDividers.contains(d) ? View.GONE : View.VISIBLE);
                s.card.setVisibility(hub ? View.GONE : (!s.collapsible || s.open ? View.VISIBLE : View.GONE));
                if (s.header != null) s.header.setVisibility(hub ? View.GONE : View.VISIBLE);
                continue;
            }
            int shown = 0;
            for (View r : s.rows) {
                StringBuilder sb = new StringBuilder();
                collectText(r, sb);
                boolean hit = sb.toString().toLowerCase().contains(q);
                boolean allowed = hub ? r.getId() != R.id.row_who_can_write : !s.goneRows.contains(r);
                hit = hit && allowed;
                r.setVisibility(hit ? View.VISIBLE : View.GONE);
                if (hit) shown++;
            }
            for (View d : s.dividers) d.setVisibility(View.GONE);
            s.card.setVisibility(shown > 0 ? View.VISIBLE : View.GONE);
            if (s.header != null) s.header.setVisibility(shown > 0 ? View.VISIBLE : View.GONE);
        }
    }
}
