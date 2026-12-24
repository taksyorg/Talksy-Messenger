package com.talksy.messenger.ui;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.BadgeStore;
import com.talksy.messenger.data.Badges;
import com.talksy.messenger.data.IconManager;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.AvatarLoader;
import com.talksy.messenger.ui.widget.SettingsUi;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class AdminPanelActivity extends BaseActivity {

    private ApiClient api;
    private LinearLayout statsGrid;
    private LinearLayout listBox;
    private TextView btnMore;
    private EditText inpSearch;
    private final List<TextView> chips = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;
    private String filter = "";
    private int offset = 0;
    private int loadToken = 0;

    private final String[] filterKeys = {"", "online", "badged", "banned"};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        api = new ApiClient(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(ContextCompat.getColor(this, R.color.bg));
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(buildHeader());

        statsGrid = new LinearLayout(this);
        statsGrid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.setMargins(dp(14), dp(16), dp(14), 0);
        root.addView(statsGrid, sp);

        root.addView(buildSearch());
        root.addView(buildChips());

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(14), dp(6), dp(14), 0);
        root.addView(listBox, lp);

        btnMore = new TextView(this);
        btnMore.setText(R.string.admin_more);
        btnMore.setGravity(Gravity.CENTER);
        btnMore.setTextColor(ContextCompat.getColor(this, R.color.accent));
        btnMore.setTextSize(14);
        btnMore.setTypeface(btnMore.getTypeface(), Typeface.BOLD);
        btnMore.setPadding(0, dp(14), 0, dp(14));
        btnMore.setVisibility(View.GONE);
        btnMore.setOnClickListener(v -> loadUsers(false));
        root.addView(btnMore, new LinearLayout.LayoutParams(-1, -2));
        root.addView(new View(this), new LinearLayout.LayoutParams(-1, dp(30)));

        setContentView(scroll);
        loadStats();
        loadUsers(true);
    }

    private int dp(float v) { return SettingsUi.dp(this, v); }

    private int col(int res) { return ContextCompat.getColor(this, res); }

    private GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private View buildHeader() {
        FrameLayout wrap = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{col(R.color.accent), col(R.color.accent2), 0xFFC026D3});
        float r = dp(30);
        g.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        wrap.setBackground(g);

        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        in.setPadding(dp(18), dp(40), dp(18), dp(26));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(Color.WHITE);
        back.setPadding(dp(8), dp(8), dp(8), dp(8));
        back.setBackground(round(0x33FFFFFF, 20));
        back.setOnClickListener(v -> { finish(); AnimUtils.back(this); });
        AnimUtils.pressScale(back);
        top.addView(back, new LinearLayout.LayoutParams(dp(40), dp(40)));
        View sp = new View(this);
        top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView live = new TextView(this);
        live.setText("● LIVE");
        live.setTextColor(Color.WHITE);
        live.setTextSize(11);
        live.setTypeface(live.getTypeface(), Typeface.BOLD);
        live.setPadding(dp(10), dp(5), dp(10), dp(5));
        live.setBackground(round(0x33FFFFFF, 12));
        top.addView(live);
        in.addView(top, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.topMargin = dp(16);
        TextView ic = new TextView(this);
        ic.setGravity(Gravity.CENTER);
        ic.setBackground(round(0x33FFFFFF, 18));
        IconManager.set(ic, "security_check", 30, Color.WHITE);
        row.addView(ic, new LinearLayout.LayoutParams(dp(58), dp(58)));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(R.string.admin_title);
        t.setTextColor(Color.WHITE);
        t.setTextSize(24);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        tx.addView(t);
        TextView s = new TextView(this);
        s.setText(R.string.admin_subtitle);
        s.setTextColor(0xCCFFFFFF);
        s.setTextSize(13);
        tx.addView(s);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.setMarginStart(dp(14));
        row.addView(tx, tp);
        in.addView(row, rp);

        wrap.addView(in, new FrameLayout.LayoutParams(-1, -2));
        return wrap;
    }

    private View buildSearch() {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(round(col(R.color.bg3), 16));
        box.setPadding(dp(14), 0, dp(14), 0);
        TextView ic = new TextView(this);
        IconManager.set(ic, "search", 20, col(R.color.text3));
        box.addView(ic);
        inpSearch = new EditText(this);
        inpSearch.setBackground(null);
        inpSearch.setHint(R.string.admin_search_hint);
        inpSearch.setSingleLine(true);
        inpSearch.setInputType(InputType.TYPE_CLASS_TEXT);
        inpSearch.setTextColor(col(R.color.text1));
        inpSearch.setHintTextColor(col(R.color.text3));
        inpSearch.setTextSize(15);
        inpSearch.setPadding(dp(10), dp(14), 0, dp(14));
        inpSearch.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) {
                if (pendingSearch != null) handler.removeCallbacks(pendingSearch);
                pendingSearch = () -> loadUsers(true);
                handler.postDelayed(pendingSearch, 350);
            }
        });
        box.addView(inpSearch, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(14), dp(18), dp(14), 0);
        box.setLayoutParams(lp);
        return box;
    }

    private View buildChips() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(14), dp(12), dp(14), dp(6));
        int[] names = {R.string.admin_f_all, R.string.admin_f_online, R.string.admin_f_badged, R.string.admin_f_banned};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView c = new TextView(this);
            c.setText(names[i]);
            c.setTextSize(13);
            c.setTypeface(c.getTypeface(), Typeface.BOLD);
            c.setPadding(dp(16), dp(8), dp(16), dp(8));
            c.setOnClickListener(v -> { filter = filterKeys[idx]; paintChips(); loadUsers(true); });
            AnimUtils.pressScale(c);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginEnd(dp(8));
            row.addView(c, lp);
            chips.add(c);
        }
        paintChips();
        hs.addView(row);
        return hs;
    }

    private void paintChips() {
        for (int i = 0; i < chips.size(); i++) {
            boolean on = filterKeys[i].equals(filter);
            TextView c = chips.get(i);
            c.setBackground(round(on ? col(R.color.accent) : col(R.color.bg3), 18));
            c.setTextColor(on ? Color.WHITE : col(R.color.text2));
        }
    }

    private void loadStats() {
        api.supportGet("/badges/admin/stats", (ok, json, err) -> {
            if (!ok || json == null) {
                Toast.makeText(this, err == null ? "" : err, Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            JSONObject s = json.optJSONObject("stats");
            if (s == null) return;
            statsGrid.removeAllViews();
            Object[][] cells = {
                    {"group", R.string.admin_st_users, s.optInt("users"), 0xFF6366F1},
                    {"pending", R.string.admin_st_online, s.optInt("online"), 0xFF16A34A},
                    {"add_contact", R.string.admin_st_new, s.optInt("new_today"), 0xFF06B6D4},
                    {"block_user", R.string.admin_st_banned, s.optInt("banned"), 0xFFDC2626},
                    {"send", R.string.admin_st_messages, s.optInt("messages_today"), 0xFFEA580C},
                    {"premium_star", R.string.admin_st_badges, s.optInt("badges_granted"), 0xFFC026D3}
            };
            for (int i = 0; i < cells.length; i += 2) {
                LinearLayout row = new LinearLayout(this);
                for (int j = i; j < i + 2; j++) {
                    View card = statCard((String) cells[j][0], (Integer) cells[j][1], (Integer) cells[j][2], (Integer) cells[j][3]);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
                    lp.setMargins(j % 2 == 0 ? 0 : dp(5), dp(5), j % 2 == 0 ? dp(5) : 0, dp(5));
                    row.addView(card, lp);
                }
                statsGrid.addView(row);
            }
            for (int r = 0; r < statsGrid.getChildCount(); r++) {
                ViewGroup rowG = (ViewGroup) statsGrid.getChildAt(r);
                
            }
        });
    }

    private View statCard(String icon, int label, int value, int color) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        c.setBackground(round(col(R.color.bg3), 20));
        TextView ic = new TextView(this);
        ic.setGravity(Gravity.CENTER);
        ic.setBackground(round((color & 0x00FFFFFF) | 0x26000000, 12));
        IconManager.set(ic, icon, 18, color);
        c.addView(ic, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView v = new TextView(this);
        v.setText(String.valueOf(value));
        v.setTextColor(col(R.color.text1));
        v.setTextSize(26);
        v.setTypeface(v.getTypeface(), Typeface.BOLD);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-2, -2);
        vp.topMargin = dp(10);
        c.addView(v, vp);
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(col(R.color.text2));
        l.setTextSize(12);
        c.addView(l);
        return c;
    }

    private void loadUsers(boolean reset) {
        if (reset) { offset = 0; listBox.removeAllViews(); }
        final int token = ++loadToken;
        String q = inpSearch.getText().toString().trim();
        String path = "/badges/admin/users?offset=" + offset + "&filter=" + filter + "&q=" + android.net.Uri.encode(q);
        api.supportGet(path, (ok, json, err) -> {
            if (token != loadToken) return;
            if (!ok || json == null) { Toast.makeText(this, err == null ? "" : err, Toast.LENGTH_SHORT).show(); return; }
            JSONArray arr = json.optJSONArray("users");
            int n = arr == null ? 0 : arr.length();
            if (n == 0 && offset == 0) {
                TextView e = new TextView(this);
                e.setText(R.string.admin_none);
                e.setGravity(Gravity.CENTER);
                e.setTextColor(col(R.color.text3));
                e.setPadding(0, dp(40), 0, dp(40));
                listBox.addView(e);
            }
            for (int i = 0; i < n; i++) {
                JSONObject u = arr.optJSONObject(i);
                if (u == null) continue;
                cacheBadges(u);
                View uc = userCard(u);
                listBox.addView(uc);
            }
            offset += n;
            btnMore.setVisibility(n >= 30 ? View.VISIBLE : View.GONE);
        });
    }

    private void cacheBadges(JSONObject u) {
        JSONArray b = u.optJSONArray("badges");
        List<String> l = new ArrayList<>();
        if (b != null) for (int i = 0; i < b.length(); i++) l.add(b.optString(i));
        BadgeStore.put(u.optLong("id"), l);
    }

    private View avatar(JSONObject u, int sizeDp) {
        FrameLayout f = new FrameLayout(this);
        int color;
        try { color = Color.parseColor(u.optString("color", "#6366F1")); } catch (Exception e) { color = col(R.color.accent); }
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        f.setBackground(g);
        TextView init = new TextView(this);
        String nm = u.optString("name", "?").trim();
        init.setText(nm.isEmpty() ? "?" : nm.substring(0, nm.offsetByCodePoints(0, 1)).toUpperCase());
        init.setTextColor(Color.WHITE);
        init.setTextSize(sizeDp / 2.6f);
        init.setTypeface(init.getTypeface(), Typeface.BOLD);
        init.setGravity(Gravity.CENTER);
        f.addView(init, new FrameLayout.LayoutParams(-1, -1));
        final ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setVisibility(View.GONE);
        f.addView(img, new FrameLayout.LayoutParams(-1, -1));
        f.setClipToOutline(true);
        f.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        String url = u.optString("avatar_url", "");
        if (!url.isEmpty()) {
            AvatarLoader.load(api.getBaseUrl() + url, bmp -> { img.setImageBitmap(bmp); img.setVisibility(View.VISIBLE); });
        }
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return f;
    }

    private String seen(JSONObject u) {
        double ls = u.optDouble("last_seen", 0);
        if (ls <= 0) return "—";
        long diff = System.currentTimeMillis() / 1000 - (long) ls;
        if (diff < 300) return getString(R.string.admin_online_now);
        return new java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault()).format(new java.util.Date((long) (ls * 1000)));
    }

    private View userCard(JSONObject u) {
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(12), dp(12), dp(12), dp(12));
        c.setBackground(round(col(R.color.bg3), 20));
        c.addView(avatar(u, 48));

        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        name.setTextColor(col(R.color.text1));
        name.setTextSize(15);
        name.setTypeface(name.getTypeface(), Typeface.BOLD);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setText(BadgeStore.decorate(this, u.optString("name", "—"), BadgeStore.cached(u.optLong("id")), 4, 15));
        tx.addView(name);
        TextView sub = new TextView(this);
        sub.setTextColor(col(R.color.text2));
        sub.setTextSize(12);
        sub.setSingleLine(true);
        sub.setText(u.optString("handle") + " · ID " + u.optLong("id") + " · " + seen(u));
        tx.addView(sub);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.setMarginStart(dp(12));
        c.addView(tx, tp);

        if (u.optBoolean("banned")) {
            TextView b = new TextView(this);
            b.setText(R.string.support_banned);
            b.setTextColor(col(R.color.err));
            b.setTextSize(11);
            b.setTypeface(b.getTypeface(), Typeface.BOLD);
            b.setPadding(dp(8), dp(3), dp(8), dp(3));
            b.setBackground(round(0x26DC2626, 10));
            c.addView(b);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        c.setLayoutParams(lp);
        AnimUtils.pressScale(c);
        c.setOnClickListener(v -> openUser(u.optLong("id")));
        return c;
    }

    private void openUser(long uid) {
        api.supportGet("/badges/admin/user/" + uid, (ok, json, err) -> {
            if (!ok || json == null) { Toast.makeText(this, err == null ? "" : err, Toast.LENGTH_SHORT).show(); return; }
            JSONObject u = json.optJSONObject("user");
            if (u != null) showSheet(u);
        });
    }

    private void showSheet(JSONObject u) {
        final long uid = u.optLong("id");
        final boolean banned = u.optBoolean("banned");
        final Set<String> selected = new LinkedHashSet<>();
        JSONArray cur = u.optJSONArray("badges");
        if (cur != null) for (int i = 0; i < cur.length(); i++) selected.add(cur.optString(i));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(10), dp(18), dp(24));

        View grab = new View(this);
        grab.setBackground(round(col(R.color.s3), 3));
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(dp(40), dp(5));
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.bottomMargin = dp(16);
        box.addView(grab, gp);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(avatar(u, 64));
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        TextView nm = new TextView(this);
        nm.setTextColor(col(R.color.text1));
        nm.setTextSize(19);
        nm.setTypeface(nm.getTypeface(), Typeface.BOLD);
        nm.setText(u.optString("name"));
        ht.addView(nm);
        TextView hs = new TextView(this);
        hs.setTextColor(col(R.color.text2));
        hs.setTextSize(13);
        hs.setText(u.optString("handle") + " · ID " + uid);
        ht.addView(hs);
        TextView st = new TextView(this);
        st.setTextColor(col(R.color.text3));
        st.setTextSize(12);
        st.setText(getString(R.string.admin_seen) + ": " + seen(u) + " · " + getString(R.string.support_info_messages) + ": " + u.optInt("messages_sent"));
        ht.addView(st);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(0, -2, 1f);
        hp.setMarginStart(dp(14));
        head.addView(ht, hp);
        box.addView(head);

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);
        meta.setBackground(round(col(R.color.bg3), 16));
        meta.setPadding(dp(14), dp(10), dp(14), dp(10));
        addMeta(meta, "Email", u.optString("email"));
        addMeta(meta, getString(R.string.support_info_phone), u.optString("phone"));
        if (banned) addMeta(meta, getString(R.string.support_banned), u.optString("ban_reason"));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2);
        mp.topMargin = dp(14);
        box.addView(meta, mp);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView bt = new TextView(this);
        bt.setText(R.string.admin_badges);
        bt.setTextColor(col(R.color.text1));
        bt.setTextSize(16);
        bt.setTypeface(bt.getTypeface(), Typeface.BOLD);
        titleRow.addView(bt, new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView counter = new TextView(this);
        counter.setTextColor(col(R.color.accent));
        counter.setTextSize(13);
        counter.setTypeface(counter.getTypeface(), Typeface.BOLD);
        titleRow.addView(counter);
        LinearLayout.LayoutParams trp = new LinearLayout.LayoutParams(-1, -2);
        trp.topMargin = dp(20);
        trp.bottomMargin = dp(8);
        box.addView(titleRow, trp);

        final List<View> tiles = new ArrayList<>();
        final Runnable refresh = () -> {
            counter.setText(getString(R.string.admin_selected, selected.size(), Badges.ALL.size()));
            for (int i = 0; i < tiles.size(); i++) paintTile(tiles.get(i), selected.contains(Badges.ALL.get(i)));
        };
        for (int i = 0; i < Badges.ALL.size(); i += 3) {
            LinearLayout row = new LinearLayout(this);
            for (int j = i; j < i + 3 && j < Badges.ALL.size(); j++) {
                final String id = Badges.ALL.get(j);
                View tile = badgeTile(id);
                tile.setOnClickListener(v -> {
                    if (!selected.remove(id)) selected.add(id);
                    refresh.run();
                });
                AnimUtils.pressScale(tile);
                tiles.add(tile);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(92), 1f);
                lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                row.addView(tile, lp);
            }
            box.addView(row);
        }
        refresh.run();

        final BottomSheetDialog[] holder = new BottomSheetDialog[1];

        TextView save = actionBtn(getString(R.string.admin_save), true);
        save.setOnClickListener(v -> {
            JSONObject body = new JSONObject();
            try {
                body.put("user_id", uid);
                body.put("badges", new JSONArray(new ArrayList<>(selected)));
            } catch (Exception ignored) {}
            api.supportPost("/badges/admin/set", body, (ok, json, err) -> {
                if (!ok) { Toast.makeText(this, err == null ? "" : err, Toast.LENGTH_LONG).show(); return; }
                BadgeStore.put(uid, new ArrayList<>(selected));
                Toast.makeText(this, R.string.admin_saved, Toast.LENGTH_SHORT).show();
                holder[0].dismiss();
                loadStats();
                loadUsers(true);
            });
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, dp(50));
        sp.topMargin = dp(14);
        box.addView(save, sp);

        TextView clear = actionBtn(getString(R.string.admin_clear), false);
        clear.setOnClickListener(v -> { selected.clear(); refresh.run(); });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, dp(46));
        cp.topMargin = dp(8);
        box.addView(clear, cp);

        LinearLayout acts = new LinearLayout(this);
        TextView write = actionBtn(getString(R.string.admin_message), false);
        write.setOnClickListener(v -> {
            holder[0].dismiss();
            Intent i = new Intent(this, ChatActivity.class);
            i.putExtra("peer_id", uid);
            i.putExtra("peer_name", u.optString("name"));
            i.putExtra("peer_color", u.optString("color", "#6366F1"));
            startActivity(i);
            AnimUtils.forward(this);
        });
        TextView logout = actionBtn(getString(R.string.support_act_logout), false);
        logout.setOnClickListener(v -> new TDialog.Builder(this).setTitle(R.string.support_act_logout)
                .setPositiveButton(android.R.string.ok, (d, w) -> userAction("/support/staff/logout", uid, null, holder[0]))
                .setNegativeButton(android.R.string.cancel, null).show());
        acts.addView(write, new LinearLayout.LayoutParams(0, dp(46), 1f));
        View gap = new View(this);
        acts.addView(gap, new LinearLayout.LayoutParams(dp(8), 1));
        acts.addView(logout, new LinearLayout.LayoutParams(0, dp(46), 1f));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, -2);
        ap.topMargin = dp(8);
        box.addView(acts, ap);

        if (!u.optBoolean("is_staff")) {
            TextView ban = actionBtn(getString(banned ? R.string.support_act_unban : R.string.support_act_ban), false);
            ban.setTextColor(banned ? col(R.color.ok) : col(R.color.err));
            ban.setOnClickListener(v -> {
                if (banned) { userAction("/support/staff/unban", uid, null, holder[0]); return; }
                final EditText reason = new EditText(this);
                reason.setHint(R.string.admin_ban_reason);
                reason.setTextColor(col(R.color.text1));
                reason.setHintTextColor(col(R.color.text3));
                FrameLayout fl = new FrameLayout(this);
                fl.setPadding(dp(22), dp(8), dp(22), 0);
                fl.addView(reason);
                new TDialog.Builder(this).setTitle(R.string.support_act_ban).setView(fl)
                        .setPositiveButton(android.R.string.ok, (d, w) -> userAction("/support/staff/ban", uid, reason.getText().toString().trim(), holder[0]))
                        .setNegativeButton(android.R.string.cancel, null).show();
            });
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(46));
            bp.topMargin = dp(8);
            box.addView(ban, bp);
        }

        holder[0] = EconomyUi.sheet(this, box);
    }

    private void userAction(String path, long uid, String reason, BottomSheetDialog d) {
        JSONObject body = new JSONObject();
        try {
            body.put("user_id", uid);
            if (reason != null) body.put("reason", reason);
        } catch (Exception ignored) {}
        api.supportPost(path, body, (ok, json, err) -> {
            Toast.makeText(this, ok ? getString(R.string.support_done) : (err == null ? "" : err), Toast.LENGTH_SHORT).show();
            if (ok) { if (d != null) d.dismiss(); loadStats(); loadUsers(true); }
        });
    }

    private void addMeta(LinearLayout parent, String k, String v) {
        if (v == null || v.isEmpty()) return;
        TextView t = new TextView(this);
        t.setTextSize(13);
        t.setTextColor(col(R.color.text1));
        t.setPadding(0, dp(3), 0, dp(3));
        t.setText(k + ":  " + v);
        parent.addView(t);
    }

    private TextView actionBtn(String text, boolean primary) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(14);
        b.setTypeface(b.getTypeface(), Typeface.BOLD);
        b.setTextColor(primary ? Color.WHITE : col(R.color.text1));
        if (primary) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{col(R.color.accent), col(R.color.accent2)});
            g.setCornerRadius(dp(16));
            b.setBackground(g);
        } else {
            b.setBackground(round(col(R.color.bg3), 16));
        }
        AnimUtils.pressScale(b);
        return b;
    }

    private View badgeTile(String id) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(4), dp(8), dp(4), dp(8));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(IconManager.get(this, Badges.icon(id), 36, IconManager.tint(this)));
        t.addView(iv, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView l = new TextView(this);
        l.setText(Badges.name(id));
        l.setGravity(Gravity.CENTER);
        l.setTextSize(10);
        l.setMaxLines(2);
        l.setEllipsize(android.text.TextUtils.TruncateAt.END);
        l.setTextColor(col(R.color.text2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        t.addView(l, lp);
        return t;
    }

    private void paintTile(View t, boolean on) {
        GradientDrawable g = round(on ? 0x266366F1 : col(R.color.bg3), 16);
        if (on) g.setStroke(dp(2), col(R.color.accent));
        t.setBackground(g);
        ViewGroup vg = (ViewGroup) t;
        ((TextView) vg.getChildAt(1)).setTextColor(on ? col(R.color.accent) : col(R.color.text2));
    }
}
