package com.talksy.messenger.ui;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.talksy.messenger.R;
import com.talksy.messenger.data.StoryPrivacy;
import com.talksy.messenger.data.Str;
import com.talksy.messenger.data.model.Chat;
import com.talksy.messenger.net.ApiClient;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** «Кто увидит историю»: Контакты / Близкие друзья / Выбранные контакты. Для близких друзей список сохраняется на сервере. */
public final class StoryAudienceSheet {
    private StoryAudienceSheet() {}

    public interface Result { void on(String mode, List<Long> allowed); }

    private static String last = StoryPrivacy.CONTACTS;
    private static final List<Long> lastAllowed = new ArrayList<>();

    private static int dp(Activity a, int v) { return EconomyUi.dp(a, v); }

    /** actionLabel — подпись кнопки («Опубликовать» / «Сохранить»). */
    public static void show(Activity a, ApiClient api, String current, String actionLabel, Result cb) {
        final String[] mode = {current != null ? current : last};
        final List<Long> allowed = new ArrayList<>(lastAllowed);
        final int[] closeCount = {0};

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(a, 20);
        box.setPadding(p, dp(a, 22), p, p);
        TextView title = EconomyUi.text(a, Str.t(R.string.sa_title), 20, R.color.text1, true);
        title.setPadding(0, 0, 0, dp(a, 10));
        box.addView(title);

        final String[] modes = {StoryPrivacy.CONTACTS, StoryPrivacy.CLOSE, StoryPrivacy.SELECTED};
        final String[] names = {Str.t(R.string.sa_contacts), Str.t(R.string.sa_close), Str.t(R.string.sa_selected)};
        final String[] descs = {Str.t(R.string.sa_contacts_d), Str.t(R.string.sa_close_d), Str.t(R.string.sa_selected_d)};
        final int[] colors = {0xFF4DA3FF, 0xFF37D67A, 0xFFB58BFF};
        final String[] icons = {"👥", "⭐", "✔"};
        final TextView[] sub = new TextView[3];
        final View[] rows = new View[3];
        final CheckBox[] radios = new CheckBox[3];
        final Runnable[] refresh = new Runnable[1];

        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(a, 10), dp(a, 10), dp(a, 10), dp(a, 10));
            TextView ic = new TextView(a);
            ic.setText(icons[i]); ic.setTextColor(Color.WHITE); ic.setTextSize(18); ic.setGravity(Gravity.CENTER);
            GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(colors[i]);
            ic.setBackground(g);
            row.addView(ic, new LinearLayout.LayoutParams(dp(a, 42), dp(a, 42)));
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(a, 12), 0, dp(a, 8), 0);
            col.addView(EconomyUi.text(a, names[i], 16, R.color.text1, true));
            sub[i] = EconomyUi.text(a, descs[i], 12, R.color.text2, false);
            col.addView(sub[i]);
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            CheckBox rb = new CheckBox(a);
            rb.setClickable(false);
            radios[i] = rb;
            row.addView(rb);
            row.setOnClickListener(v -> {
                mode[0] = modes[idx];
                if (idx == 1) editClose(a, api, n -> { closeCount[0] = n; refresh[0].run(); });
                else if (idx == 2) pickPeople(a, api, Str.t(R.string.sa_pick_title), allowed, ids -> { allowed.clear(); allowed.addAll(ids); refresh[0].run(); });
                refresh[0].run();
            });
            rows[i] = row;
            box.addView(row);
        }
        refresh[0] = () -> {
            for (int i = 0; i < 3; i++) {
                radios[i].setChecked(modes[i].equals(mode[0]));
                GradientDrawable bg = new GradientDrawable(); bg.setCornerRadius(dp(a, 14));
                bg.setColor(modes[i].equals(mode[0]) ? 0x1F4DA3FF : 0x00000000);
                rows[i].setBackground(bg);
            }
            sub[1].setText(closeCount[0] > 0 ? Str.t(R.string.sa_count, closeCount[0]) : descs[1]);
            sub[2].setText(allowed.size() > 0 ? Str.t(R.string.sa_count, allowed.size()) : descs[2]);
        };
        refresh[0].run();
        StoryPrivacy.closeFriends(api, (ok, list, e) -> { if (ok) { closeCount[0] = list.size(); refresh[0].run(); } });

        android.widget.Button go = EconomyUi.button(a, actionLabel, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(a, 50));
        lp.topMargin = dp(a, 14);
        box.addView(go, lp);
        final BottomSheetDialog[] dlg = new BottomSheetDialog[1];
        go.setOnClickListener(v -> {
            if (StoryPrivacy.SELECTED.equals(mode[0]) && allowed.isEmpty()) { EconomyUi.toast(a, Str.t(R.string.sa_need_people)); return; }
            if (StoryPrivacy.CLOSE.equals(mode[0]) && closeCount[0] == 0) { EconomyUi.toast(a, Str.t(R.string.sa_need_close)); return; }
            last = mode[0];
            lastAllowed.clear(); lastAllowed.addAll(allowed);
            dlg[0].dismiss();
            cb.on(mode[0], StoryPrivacy.SELECTED.equals(mode[0]) ? new ArrayList<>(allowed) : new ArrayList<Long>());
        });
        dlg[0] = EconomyUi.sheet(a, box);
    }

    private interface CountCb { void on(int n); }
    private interface IdsCb { void on(List<Long> ids); }

    private static void editClose(Activity a, ApiClient api, CountCb done) {
        StoryPrivacy.closeFriends(api, (ok, list, e) -> {
            final List<Long> before = new ArrayList<>();
            for (StoryPrivacy.Person pr : list) before.add(pr.id);
            pickPeople(a, api, Str.t(R.string.sa_close_title), before, ids -> {
                List<Long> add = new ArrayList<>(ids), remove = new ArrayList<>(before);
                add.removeAll(before); remove.removeAll(ids);
                StoryPrivacy.setCloseFriends(api, add, remove, (ok2, j, e2) -> {
                    if (!ok2) { EconomyUi.toast(a, e2); return; }
                    done.on(j != null ? j.optInt("count", ids.size()) : ids.size());
                });
            });
        });
    }

    /** Список собеседников с галочками и поиском. */
    private static void pickPeople(Activity a, ApiClient api, String title, List<Long> selected, IdsCb done) {
        api.getChats((ok, chats, err) -> {
            if (!ok || chats == null) { EconomyUi.toast(a, err); return; }
            final Map<Long, String> people = new LinkedHashMap<>();
            for (Chat c : chats) if (c.peerUserId > 0 && c.peerName != null && !c.peerName.isEmpty()) people.put(c.peerUserId, c.peerName);
            final Set<Long> sel = new HashSet<>(selected);
            LinearLayout box = new LinearLayout(a);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(a, 16), dp(a, 8), dp(a, 16), 0);
            EditText search = new EditText(a);
            search.setHint(Str.t(R.string.sa_search));
            search.setSingleLine(true);
            box.addView(search);
            final LinearLayout list = new LinearLayout(a);
            list.setOrientation(LinearLayout.VERTICAL);
            ScrollView sv = new ScrollView(a);
            sv.addView(list);
            box.addView(sv, new LinearLayout.LayoutParams(-1, dp(a, 360)));
            final Runnable[] fill = new Runnable[1];
            fill[0] = () -> {
                list.removeAllViews();
                String q = search.getText().toString().trim().toLowerCase();
                for (Map.Entry<Long, String> e : people.entrySet()) {
                    if (!q.isEmpty() && !e.getValue().toLowerCase().contains(q)) continue;
                    CheckBox cb = new CheckBox(a);
                    cb.setText(e.getValue());
                    cb.setTextSize(16);
                    cb.setChecked(sel.contains(e.getKey()));
                    cb.setPadding(dp(a, 6), dp(a, 8), 0, dp(a, 8));
                    final long id = e.getKey();
                    cb.setOnCheckedChangeListener((b, on) -> { if (on) sel.add(id); else sel.remove(id); });
                    list.addView(cb);
                }
            };
            fill[0].run();
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
                @Override public void onTextChanged(CharSequence s, int x, int y, int z) { fill[0].run(); }
                @Override public void afterTextChanged(Editable s) {}
            });
            new TDialog.Builder(a).setTitle(title).setView(box)
                    .setPositiveButton(R.string.save, (d, w) -> done.on(new ArrayList<>(sel)))
                    .setNegativeButton(R.string.cancel, null).show();
        });
    }
}
