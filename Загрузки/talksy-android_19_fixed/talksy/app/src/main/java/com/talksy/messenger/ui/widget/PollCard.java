package com.talksy.messenger.ui.widget;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.R;
import com.talksy.messenger.data.Polls;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.TDialog;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Отрисовка опроса внутри пузыря сообщения (см. SpecialCardView, тип poll). */
public final class PollCard {
    private PollCard() {}

    private static final Set<Long> LOADING = new HashSet<>();
    /** Незафиксированный выбор в опросах с несколькими ответами. */
    private static final Map<Long, Set<Long>> DRAFT = new HashMap<>();
    private static final long REFRESH_MS = 15_000;

    private static long myId(Context c) {
        try { return Long.parseLong(new com.talksy.messenger.data.Prefs(c).get(com.talksy.messenger.data.Prefs.KEY_USER_ID, "0")); }
        catch (Exception e) { return 0; }
    }

    private static int dp(Context c, float v) { return SettingsUi.dp(c, v); }

    private static TextView tv(Context c, CharSequence s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    public static void bind(final LinearLayout host, final long pollId, final boolean outgoing) {
        host.setTag(R.id.rv_messages, pollId);
        Polls.Poll p = Polls.cached(pollId);
        if (p == null) {
            int dim = outgoing ? 0xCCFFFFFF : ContextCompat.getColor(host.getContext(), R.color.text2);
            host.addView(tv(host.getContext(), host.getContext().getString(R.string.poll_loading), 14, dim, false));
        } else render(host, p, outgoing);
        if (p == null || System.currentTimeMillis() - p.fetchedAt > REFRESH_MS) refresh(host, pollId, outgoing);
    }

    private static void refresh(final LinearLayout host, final long pollId, final boolean outgoing) {
        if (!LOADING.add(pollId)) return;
        Polls.load(new ApiClient(host.getContext()), pollId, (np, err) -> {
            LOADING.remove(pollId);
            if (np == null) return;
            Object t = host.getTag(R.id.rv_messages);
            if (t instanceof Long && (Long) t == pollId) { host.removeAllViews(); render(host, np, outgoing); }
        });
    }

    private static void rerender(LinearLayout host, Polls.Poll p, boolean outgoing) {
        Object t = host.getTag(R.id.rv_messages);
        if (t instanceof Long && (Long) t == p.id) { host.removeAllViews(); render(host, p, outgoing); }
    }

    private static String left(Context c, double closesAt) {
        long s = (long) (closesAt - System.currentTimeMillis() / 1000.0);
        if (s <= 0) return "";
        long d = s / 86400, h = (s % 86400) / 3600, m = Math.max(1, (s % 3600) / 60);
        if (d > 0) return d + c.getString(R.string.poll_unit_d) + " " + h + c.getString(R.string.poll_unit_h);
        if (h > 0) return h + c.getString(R.string.poll_unit_h) + " " + m + c.getString(R.string.poll_unit_m);
        return m + c.getString(R.string.poll_unit_m);
    }

    private static void err(Context c, String e) {
        Toast.makeText(c, e != null && !e.isEmpty() ? e : c.getString(R.string.poll_err_generic), Toast.LENGTH_SHORT).show();
    }

    private static void render(final LinearLayout host, final Polls.Poll p, final boolean outgoing) {
        final Context c = host.getContext();
        final int fg = outgoing ? Color.WHITE : ContextCompat.getColor(c, R.color.text1);
        final int dim = outgoing ? 0xCCFFFFFF : ContextCompat.getColor(c, R.color.text2);
        final int accent = outgoing ? Color.WHITE : ContextCompat.getColor(c, R.color.accent);
        final long me = myId(c);
        final ApiClient api = new ApiClient(c);
        final boolean results = p.showResults();

        host.addView(tv(c, p.question, 16, fg, true));
        if (p.description != null && !p.description.isEmpty()) {
            TextView d = tv(c, p.description, 13, dim, false);
            d.setPadding(0, dp(c, 3), 0, 0);
            host.addView(d);
        }
        StringBuilder sub = new StringBuilder();
        sub.append(c.getString(p.quiz ? R.string.poll_quiz : (p.showVoters ? R.string.poll_public : R.string.poll_anon)));
        if (p.closed) sub.append(" · ").append(c.getString(R.string.poll_closed));
        else if (p.closesAt > 0) { String l = left(c, p.closesAt); if (!l.isEmpty()) sub.append(" · ").append(c.getString(R.string.poll_ends_in, l)); }
        TextView st = tv(c, sub, 12, dim, false);
        st.setPadding(0, dp(c, 3), 0, dp(c, 8));
        host.addView(st);

        // выбор в опросе с несколькими ответами: черновик, пока не нажали «Проголосовать»
        final Set<Long> draft;
        if (p.multiple && !p.closed) {
            Set<Long> d0 = DRAFT.get(p.id);
            if (d0 == null) { d0 = new HashSet<>(p.myVotes); DRAFT.put(p.id, d0); }
            draft = d0;
        } else draft = null;

        final boolean canTap = !p.closed;
        for (final Polls.Option o : Polls.ordered(p, me)) {
            final boolean mine = p.myVotes.contains(o.id);
            final boolean chosen = draft != null ? draft.contains(o.id) : mine;
            FrameLayout row = new FrameLayout(c);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(c, 5);
            row.setLayoutParams(rlp);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(c, 10));
            bg.setColor(outgoing ? 0x22FFFFFF : 0x12808080);
            row.setBackground(bg);

            if (results) { // полоса результата
                final int pct = p.totalVoters == 0 ? 0 : Math.round(100f * o.votes / p.totalVoters);
                final View bar = new View(c);
                GradientDrawable bd = new GradientDrawable();
                bd.setCornerRadius(dp(c, 10));
                int base = accent;
                if (p.quiz && o.correct != null) base = o.correct ? 0xFF2FA84F : (mine ? 0xFFE0453A : accent);
                bd.setColor((base & 0x00FFFFFF) | 0x40000000);
                bar.setBackground(bd);
                row.addView(bar, new FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT));
                row.post(() -> {
                    FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bar.getLayoutParams();
                    lp.width = Math.max(pct == 0 ? 0 : dp(c, 12), row.getWidth() * pct / 100);
                    bar.setLayoutParams(lp);
                });
            }

            LinearLayout inner = new LinearLayout(c);
            inner.setOrientation(LinearLayout.HORIZONTAL);
            inner.setGravity(Gravity.CENTER_VERTICAL);
            inner.setPadding(dp(c, 10), dp(c, 9), dp(c, 10), dp(c, 9));

            String mark;
            if (p.quiz && results && o.correct != null) mark = o.correct ? "✓" : (mine ? "✗" : "○");
            else if (results && !(p.multiple && !p.closed)) mark = mine ? "●" : "○";
            else mark = p.multiple ? (chosen ? "☑" : "☐") : (chosen ? "●" : "○");
            TextView mk = tv(c, mark, 16, chosen || mine ? accent : dim, true);
            mk.setMinWidth(dp(c, 24));
            inner.addView(mk);
            TextView label = tv(c, o.text, 15, fg, false);
            inner.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (results) {
                int pct = p.totalVoters == 0 ? 0 : Math.round(100f * o.votes / p.totalVoters);
                TextView pc = tv(c, pct + "%", 13, fg, true);
                pc.setPadding(dp(c, 8), 0, 0, 0);
                inner.addView(pc);
            }
            row.addView(inner);

            if (canTap) row.setOnClickListener(v -> {
                if (p.multiple) {
                    if (draft.contains(o.id)) draft.remove(o.id); else draft.add(o.id);
                    rerender(host, p, outgoing);
                } else {
                    if (mine && !p.allowRevote) return;
                    if (mine) return; // повторный тап по своему варианту ничего не меняет; отзыв — отдельной ссылкой
                    if (p.voted() && !p.allowRevote) { err(c, c.getString(R.string.poll_no_revote)); return; }
                    List<Long> sel = new ArrayList<>(); sel.add(o.id);
                    Polls.vote(api, p.id, sel, (np, e) -> { if (np == null) err(c, e); else rerender(host, np, outgoing); });
                }
            });
            if (results && p.showVoters && o.votes > 0) row.setOnLongClickListener(v -> { showVoters(c, api, p, o); return true; });
            host.addView(row);
        }

        // кнопки под вариантами
        if (p.multiple && !p.closed && draft != null) {
            boolean changed = !draft.equals(new HashSet<>(p.myVotes));
            if (changed) host.addView(action(c, c.getString(R.string.poll_vote_btn), accent, true, outgoing, v -> {
                Polls.vote(api, p.id, new ArrayList<>(draft), (np, e) -> {
                    if (np == null) { err(c, e); return; }
                    DRAFT.remove(p.id);
                    rerender(host, np, outgoing);
                });
            }));
        }
        if (!p.closed && p.allowAdd) host.addView(action(c, c.getString(R.string.poll_add_option), accent, false, outgoing, v -> {
            final EditText in = new EditText(c);
            in.setHint(c.getString(R.string.poll_add_hint));
            in.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
            new TDialog.Builder(c).setTitle(c.getString(R.string.poll_add_option)).setView(in)
                    .setPositiveButton(c.getString(R.string.save), (d, w) -> {
                        String t = in.getText().toString().trim();
                        if (t.isEmpty()) return;
                        Polls.addOption(api, p.id, t, (np, e) -> { if (np == null) err(c, e); else rerender(host, np, outgoing); });
                    }).setNegativeButton(android.R.string.cancel, null).show();
        }));
        if (!p.closed && p.voted() && p.allowRevote) host.addView(action(c, c.getString(R.string.poll_retract), dim, false, outgoing, v ->
                Polls.vote(api, p.id, new ArrayList<>(), (np, e) -> { if (np == null) err(c, e); else { DRAFT.remove(p.id); rerender(host, np, outgoing); } })));
        if (!p.closed && p.creatorId == me) host.addView(action(c, c.getString(R.string.poll_close), dim, false, outgoing, v ->
                new TDialog.Builder(c).setTitle(c.getString(R.string.poll_close)).setMessage(c.getString(R.string.poll_close_confirm))
                        .setPositiveButton(c.getString(R.string.poll_close), (d, w) ->
                                Polls.close(api, p.id, (np, e) -> { if (np == null) err(c, e); else rerender(host, np, outgoing); }))
                        .setNegativeButton(android.R.string.cancel, null).show()));

        if (p.quiz && results && p.explanation != null && !p.explanation.isEmpty()) {
            TextView ex = tv(c, "💡 " + p.explanation, 13, fg, false);
            ex.setPadding(0, dp(c, 6), 0, dp(c, 2));
            host.addView(ex);
        }
        String foot = c.getString(R.string.poll_voters_count, p.totalVoters)
                + (results && p.showVoters ? "  ·  " + c.getString(R.string.poll_hold_hint) : "");
        TextView f = tv(c, foot, 12, dim, false);
        f.setPadding(0, dp(c, 4), 0, 0);
        host.addView(f);
    }

    private static TextView action(Context c, String label, int color, boolean filled, boolean outgoing, View.OnClickListener l) {
        TextView b = tv(c, label, 13, filled ? (outgoing ? 0xFF3B3B55 : Color.WHITE) : color, true);
        b.setGravity(Gravity.CENTER);
        if (filled) {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(c, 10));
            g.setColor(outgoing ? Color.WHITE : color);
            b.setBackground(g);
        }
        b.setPadding(0, dp(c, 9), 0, dp(c, 9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 4);
        b.setLayoutParams(lp);
        b.setOnClickListener(l);
        return b;
    }

    private static void showVoters(final Context c, ApiClient api, Polls.Poll p, Polls.Option o) {
        Polls.voters(api, p.id, o.id, (names, e) -> {
            if (names == null) { err(c, e); return; }
            if (names.isEmpty()) { Toast.makeText(c, R.string.poll_no_voters, Toast.LENGTH_SHORT).show(); return; }
            new TDialog.Builder(c).setTitle(o.text + " · " + names.size())
                    .setItems(names.toArray(new CharSequence[0]), null)
                    .setNegativeButton(android.R.string.ok, null).show();
        });
    }
}
