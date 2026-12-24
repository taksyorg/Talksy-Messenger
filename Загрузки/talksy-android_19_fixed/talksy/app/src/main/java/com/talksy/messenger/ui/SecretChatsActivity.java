package com.talksy.messenger.ui;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.IconManager;
import com.talksy.messenger.data.SecretChats;
import com.talksy.messenger.data.model.ChatListItem;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.AvatarLoader;
import com.talksy.messenger.sync.LocalDb;
import com.talksy.messenger.ui.widget.SettingsUi;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SecretChatsActivity extends BaseActivity {

    private LinearLayout listBox;
    private ApiClient api;
    private TextView lockIcon;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        api = new ApiClient(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(ContextCompat.getColor(this, R.color.bg));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root, new ViewGroup.LayoutParams(-1, -2));

        root.addView(header());
        root.addView(infoCard());

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(14), dp(10), dp(14), 0);
        root.addView(listBox, lp);

        TextView add = new TextView(this);
        add.setText(R.string.fab_new_secret);
        add.setGravity(Gravity.CENTER);
        add.setTextColor(Color.WHITE);
        add.setTextSize(15);
        add.setTypeface(add.getTypeface(), Typeface.BOLD);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF22C55E, 0xFF0EA5E9});
        g.setCornerRadius(dp(18));
        add.setBackground(g);
        add.setElevation(dp(6));
        AnimUtils.pressScale(add);
        add.setOnClickListener(v -> {
            Intent i = new Intent(this, NewChatActivity.class);
            i.putExtra("secret", true);
            startActivity(i);
            AnimUtils.forward(this);
        });
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, dp(54));
        ap.setMargins(dp(14), dp(18), dp(14), dp(30));
        root.addView(add, ap);

        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
        if (lockIcon != null) {
            lockIcon.animate().cancel();
            pulse(lockIcon);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (lockIcon != null) lockIcon.animate().cancel();
    }

    private void pulse(final View v) {
        v.animate().scaleX(1.12f).scaleY(1.12f).setDuration(900).setInterpolator(new AccelerateDecelerateInterpolator())
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(900).setInterpolator(new AccelerateDecelerateInterpolator())
                        .withEndAction(() -> pulse(v)).start()).start();
    }

    private int dp(float v) { return SettingsUi.dp(this, v); }

    private int col(int r) { return ContextCompat.getColor(this, r); }

    private GradientDrawable round(int c, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(c);
        g.setCornerRadius(dp(r));
        return g;
    }

    private View header() {
        FrameLayout wrap = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF16A34A, 0xFF059669, 0xFF0EA5E9});
        float r = dp(32);
        g.setCornerRadii(new float[]{0, 0, 0, 0, r, r, r, r});
        wrap.setBackground(g);
        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        in.setGravity(Gravity.CENTER_HORIZONTAL);
        in.setPadding(dp(18), dp(40), dp(18), dp(28));

        LinearLayout top = new LinearLayout(this);
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(Color.WHITE);
        back.setPadding(dp(8), dp(8), dp(8), dp(8));
        back.setBackground(round(0x33FFFFFF, 20));
        back.setOnClickListener(v -> { finish(); AnimUtils.back(this); });
        AnimUtils.pressScale(back);
        top.addView(back, new LinearLayout.LayoutParams(dp(40), dp(40)));
        in.addView(top, new LinearLayout.LayoutParams(-1, -2));

        lockIcon = new TextView(this);
        lockIcon.setGravity(Gravity.CENTER);
        GradientDrawable lg = new GradientDrawable();
        lg.setShape(GradientDrawable.OVAL);
        lg.setColor(0x33FFFFFF);
        lg.setStroke(dp(2), 0x66FFFFFF);
        lockIcon.setBackground(lg);
        IconManager.set(lockIcon, "secure_chat", 38, Color.WHITE);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(84), dp(84));
        ip.topMargin = dp(6);
        in.addView(lockIcon, ip);

        TextView t = new TextView(this);
        t.setText(R.string.secret_chats_title);
        t.setTextColor(Color.WHITE);
        t.setTextSize(24);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = dp(14);
        in.addView(t, tp);
        TextView s = new TextView(this);
        s.setText(R.string.secret_header_sub);
        s.setTextColor(0xDDFFFFFF);
        s.setTextSize(13);
        s.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.topMargin = dp(4);
        in.addView(s, sp);
        wrap.addView(in, new FrameLayout.LayoutParams(-1, -2));
        return wrap;
    }

    private View infoCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(col(R.color.bg3), 22));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        int[] texts = {R.string.secret_info_1, R.string.secret_info_2, R.string.secret_info_3};
        String[] icons = {"e2e_key", "devices", "delete"};
        for (int i = 0; i < texts.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(7), 0, dp(7));
            TextView ic = new TextView(this);
            ic.setGravity(Gravity.CENTER);
            ic.setBackground(round(0x2622C55E, 12));
            IconManager.set(ic, icons[i], 18, 0xFF22C55E);
            row.addView(ic, new LinearLayout.LayoutParams(dp(36), dp(36)));
            TextView t = new TextView(this);
            t.setText(texts[i]);
            t.setTextColor(col(R.color.text1));
            t.setTextSize(13);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
            tp.setMarginStart(dp(12));
            row.addView(t, tp);
            card.addView(row);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(14), dp(16), dp(14), 0);
        card.setLayoutParams(lp);
        return card;
    }

    private void render() {
        listBox.removeAllViews();
        List<Long> peers = SecretChats.peers(this);
        Map<Long, ChatListItem> known = new HashMap<>();
        try {
            for (ChatListItem it : LocalDb.get(this).getChatList(false)) if (!it.isGroup) known.put(it.id, it);
        } catch (Exception ignored) {}
        if (peers.isEmpty()) {
            TextView e = new TextView(this);
            e.setText(R.string.secret_empty);
            e.setGravity(Gravity.CENTER);
            e.setTextColor(col(R.color.text3));
            e.setTextSize(14);
            e.setPadding(dp(20), dp(40), dp(20), dp(20));
            listBox.addView(e);
            return;
        }
        for (int i = 0; i < peers.size(); i++) {
            long id = peers.get(i);
            ChatListItem it = known.get(id);
            View card = card(id, it);
            listBox.addView(card);
        }
    }

    private View card(final long id, final ChatListItem it) {
        final String name = it != null && it.name != null ? it.name : "ID " + id;
        final String color = it != null && it.colorHex != null ? it.colorHex : "#6366F1";
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable bg = round(col(R.color.bg3), 20);
        bg.setStroke(dp(1), 0x3322C55E);
        c.setBackground(bg);

        FrameLayout av = new FrameLayout(this);
        GradientDrawable og = new GradientDrawable();
        og.setShape(GradientDrawable.OVAL);
        try { og.setColor(Color.parseColor(color)); } catch (Exception e) { og.setColor(col(R.color.accent)); }
        av.setBackground(og);
        TextView init = new TextView(this);
        init.setText(name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase());
        init.setTextColor(Color.WHITE);
        init.setTextSize(18);
        init.setTypeface(init.getTypeface(), Typeface.BOLD);
        init.setGravity(Gravity.CENTER);
        av.addView(init, new FrameLayout.LayoutParams(-1, -1));
        final ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setVisibility(View.GONE);
        av.addView(img, new FrameLayout.LayoutParams(-1, -1));
        av.setClipToOutline(true);
        av.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        if (it != null && it.avatarUrl != null && !it.avatarUrl.isEmpty()) {
            AvatarLoader.load(api.getBaseUrl() + it.avatarUrl, bmp -> { img.setImageBitmap(bmp); img.setVisibility(View.VISIBLE); });
        }
        c.addView(av, new LinearLayout.LayoutParams(dp(50), dp(50)));

        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView n = new TextView(this);
        n.setText(IconManager.prefix(this, "secure_chat", name, 0xFF22C55E, 15));
        n.setTextColor(col(R.color.text1));
        n.setTextSize(15);
        n.setTypeface(n.getTypeface(), Typeface.BOLD);
        n.setSingleLine(true);
        tx.addView(n);
        TextView sub = new TextView(this);
        sub.setText(R.string.secret_card_sub);
        sub.setTextColor(0xFF22C55E);
        sub.setTextSize(12);
        tx.addView(sub);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.setMarginStart(dp(12));
        c.addView(tx, tp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        c.setLayoutParams(lp);
        AnimUtils.pressScale(c);
        c.setOnClickListener(v -> {
            Intent i = new Intent(this, ChatActivity.class);
            i.putExtra("secret", true);
            i.putExtra("peer_id", id);
            i.putExtra("peer_name", name);
            i.putExtra("peer_color", color);
            if (it != null) i.putExtra("peer_avatar_url", it.avatarUrl);
            startActivity(i);
            AnimUtils.forward(this);
        });
        c.setOnLongClickListener(v -> {
            new TDialog.Builder(this).setTitle(name).setMessage(R.string.secret_delete_msg)
                    .setPositiveButton(R.string.secret_delete, (d, w) -> {
                        c.animate().alpha(0f).translationX(dp(120)).setDuration(300).withEndAction(() -> {
                            SecretChats.remove(this, id);
                            render();
                        }).start();
                    })
                    .setNegativeButton(android.R.string.cancel, null).show();
            return true;
        });
        return c;
    }
}
