package com.talksy.messenger.extra;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.model.Group;
import com.talksy.messenger.data.model.GroupMessage;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.AvatarLoader;
import com.talksy.messenger.ui.GroupChatActivity;
import com.talksy.messenger.ui.widget.FloatingBottomNav;
import com.talksy.messenger.ui.widget.SettingsUi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Лента: свежие посты из каналов, на которые вы подписаны (как вкладка «Лента» в веб-версии). */
public class FeedActivity extends BaseActivity {
    private static final class Post {
        Group g; GroupMessage m; long t;
    }

    private ApiClient api;
    private LinearLayout list;
    private LinearLayout chips;
    private final List<Post> posts = new ArrayList<>();
    private int filter;
    private boolean loading;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        api = new ApiClient(this);
        XPrefs.putInt(this, "feed_opened", XPrefs.getInt(this, "feed_opened", 0) + 1);
        XAch.check(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ContextCompat.getColor(this, R.color.bg));

        TextView title = new TextView(this);
        title.setText("Лента");
        title.setTextColor(ContextCompat.getColor(this, R.color.text1));
        title.setTextSize(24);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        title.setPadding(SettingsUi.dp(this, 18), SettingsUi.dp(this, 22), SettingsUi.dp(this, 18), SettingsUi.dp(this, 6));
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        chips = new LinearLayout(this);
        chips.setPadding(SettingsUi.dp(this, 14), 0, SettingsUi.dp(this, 14), SettingsUi.dp(this, 8));
        hs.addView(chips);
        root.addView(hs, new LinearLayout.LayoutParams(-1, -2));
        drawChips();

        ScrollView scroll = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = SettingsUi.dp(this, 14);
        list.setPadding(pad, pad / 2, pad, SettingsUi.dp(this, 120));
        scroll.addView(list, new ViewGroup.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        FloatingBottomNav.attach(this, 1);
        load();
    }

    private void drawChips() {
        chips.removeAllViews();
        String[] names = {"Все", "Видео", "Фото", "Текст"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView c = new TextView(this);
            c.setText(names[i]);
            c.setTextSize(14);
            c.setPadding(SettingsUi.dp(this, 16), SettingsUi.dp(this, 8), SettingsUi.dp(this, 16), SettingsUi.dp(this, 8));
            boolean on = i == filter;
            c.setTextColor(on ? Color.WHITE : ContextCompat.getColor(this, R.color.text1));
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(SettingsUi.dp(this, 18));
            g.setColor(on ? ContextCompat.getColor(this, R.color.accent) : ContextCompat.getColor(this, R.color.bg3));
            c.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginEnd(SettingsUi.dp(this, 8));
            c.setOnClickListener(v -> { filter = idx; drawChips(); render(); });
            AnimUtils.pressScale(c);
            chips.addView(c, lp);
        }
    }

    private void load() {
        if (loading) return;
        loading = true;
        list.removeAllViews();
        list.addView(SettingsUi.note(this, "Загружаю посты каналов…"));
        api.getMyGroups((ok, groups, err) -> {
            if (isFinishing()) return;
            if (!ok || groups == null) { loading = false; list.removeAllViews(); list.addView(SettingsUi.note(this, err != null ? err : "Не удалось загрузить")); return; }
            final List<Group> chans = new ArrayList<>();
            for (Group g : groups) if (g.isChannel && chans.size() < 15) chans.add(g);
            if (chans.isEmpty()) {
                loading = false;
                list.removeAllViews();
                list.addView(SettingsUi.note(this, "Вы пока не подписаны ни на один канал. Подпишитесь на каналы, и здесь появятся их посты."));
                return;
            }
            posts.clear();
            final int[] left = {chans.size()};
            long since = System.currentTimeMillis() - 14L * 86400000L;
            for (final Group g : chans) {
                api.getGroupMessages(g.id, since, (ok2, msgs, e2) -> {
                    if (ok2 && msgs != null) {
                        for (GroupMessage m : msgs) {
                            if (m.deletedForEveryone) continue;
                            boolean hasText = m.text != null && !m.text.trim().isEmpty();
                            if (!hasText && m.media == null) continue;
                            Post p = new Post();
                            p.g = g; p.m = m; p.t = m.time < 100000000000L ? m.time * 1000L : m.time;
                            posts.add(p);
                        }
                    }
                    if (--left[0] == 0 && !isFinishing()) {
                        loading = false;
                        Collections.sort(posts, new Comparator<Post>() {
                            @Override public int compare(Post a, Post b) { return Long.compare(b.t, a.t); }
                        });
                        render();
                    }
                });
            }
        });
    }

    private void render() {
        if (loading) return;
        list.removeAllViews();
        int shown = 0;
        for (Post p : posts) {
            boolean img = p.m.media != null && p.m.media.isImage();
            boolean vid = p.m.media != null && (p.m.media.isVideo() || p.m.media.isRound());
            if (filter == 1 && !vid) continue;
            if (filter == 2 && !img) continue;
            if (filter == 3 && (img || vid)) continue;
            list.addView(card(p, img, vid));
            if (++shown >= 60) break;
        }
        if (shown == 0) list.addView(SettingsUi.note(this, "Постов за последние две недели нет."));
        AnimUtils.cascade(list);
    }

    private static String ago(long t) {
        long s = Math.max(0, (System.currentTimeMillis() - t) / 1000);
        if (s < 60) return "только что";
        if (s < 3600) return (s / 60) + " мин назад";
        if (s < 86400) return (s / 3600) + " ч назад";
        return (s / 86400) + " дн. назад";
    }

    private View card(final Post p, boolean img, boolean vid) {
        LinearLayout card = SettingsUi.card(this);
        card.setPadding(SettingsUi.dp(this, 14), SettingsUi.dp(this, 12), SettingsUi.dp(this, 14), SettingsUi.dp(this, 12));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        final ImageView av = new ImageView(this);
        if (p.g.avatarUrl != null && !p.g.avatarUrl.isEmpty()) {
            AvatarLoader.load(api.getBaseUrl() + p.g.avatarUrl, bmp -> av.setImageBitmap(bmp));
        }
        head.addView(av, new LinearLayout.LayoutParams(SettingsUi.dp(this, 40), SettingsUi.dp(this, 40)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        name.setText(p.g.name);
        name.setTextColor(ContextCompat.getColor(this, R.color.text1));
        name.setTextSize(15);
        name.setTypeface(name.getTypeface(), Typeface.BOLD);
        col.addView(name);
        TextView when = new TextView(this);
        when.setText(ago(p.t));
        when.setTextColor(ContextCompat.getColor(this, R.color.text3));
        when.setTextSize(12);
        col.addView(when);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
        cp.setMarginStart(SettingsUi.dp(this, 10));
        head.addView(col, cp);
        card.addView(head);

        if (p.m.text != null && !p.m.text.trim().isEmpty()) {
            TextView t = new TextView(this);
            t.setText(p.m.text);
            t.setTextColor(ContextCompat.getColor(this, R.color.text1));
            t.setTextSize(15);
            t.setMaxLines(10);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(0, SettingsUi.dp(this, 10), 0, 0);
            card.addView(t);
        }
        if (img) {
            final ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(SettingsUi.dp(this, 14));
            bg.setColor(ContextCompat.getColor(this, R.color.bg3));
            iv.setBackground(bg);
            iv.setClipToOutline(true);
            AvatarLoader.loadRaw(api.getBaseUrl() + p.m.media.url, 1080, bmp -> iv.setImageBitmap(bmp));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, SettingsUi.dp(this, 230));
            lp.topMargin = SettingsUi.dp(this, 10);
            card.addView(iv, lp);
        } else if (vid) {
            FrameLayout box = new FrameLayout(this);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(SettingsUi.dp(this, 14));
            bg.setColor(0xFF10151F);
            box.setBackground(bg);
            TextView play = new TextView(this);
            play.setText("▶  Видео");
            play.setTextColor(Color.WHITE);
            play.setTextSize(18);
            box.addView(play, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, SettingsUi.dp(this, 200));
            lp.topMargin = SettingsUi.dp(this, 10);
            card.addView(box, lp);
        }
        TextView foot = new TextView(this);
        foot.setText("👁 " + p.m.views + "   💬 " + p.m.commentsCount + "     Открыть канал ›");
        foot.setTextColor(ContextCompat.getColor(this, R.color.text2));
        foot.setTextSize(13);
        foot.setPadding(0, SettingsUi.dp(this, 10), 0, 0);
        card.addView(foot);

        card.setClickable(true);
        card.setOnClickListener(v -> {
            Intent i = new Intent(this, GroupChatActivity.class);
            i.putExtra("group_id", p.g.id);
            i.putExtra("group_name", p.g.name);
            i.putExtra("my_role", p.g.myRole);
            i.putExtra("admin_only_mode", p.g.adminOnlyMode);
            startActivity(i);
            AnimUtils.forward(this);
        });
        AnimUtils.pressScale(card);
        return card;
    }
}
