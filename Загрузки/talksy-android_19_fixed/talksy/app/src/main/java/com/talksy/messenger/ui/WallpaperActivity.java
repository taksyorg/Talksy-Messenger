package com.talksy.messenger.ui;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.ChatWallpaper;
import com.talksy.messenger.data.Str;
import com.talksy.messenger.data.WallpaperDrawable;

/** Галерея фонов чата, как в Telegram: из галереи, свой цвет, градиенты, цвета и готовые сцены; тап открывает предпросмотр. */
public class WallpaperActivity extends BaseActivity {
    private ScrollView scroll;
    private LinearLayout content;

    private final ActivityResultLauncher<String> pick =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> { if (uri != null) onPicked(uri); });

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ContextCompat.getColor(this, R.color.bg));
        // верхняя панель
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(30), dp(12), dp(6));
        TextView back = new TextView(this);
        back.setText("‹"); back.setTextSize(34); back.setGravity(Gravity.CENTER);
        back.setTextColor(ContextCompat.getColor(this, R.color.text1));
        back.setOnClickListener(v -> finish());
        bar.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView t = new TextView(this);
        t.setText(Str.t(R.string.wpx_title)); t.setTextSize(20); t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setTextColor(ContextCompat.getColor(this, R.color.text1));
        bar.addView(t);
        root.addView(bar);
        scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(4), dp(14), dp(24));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        build();
    }

    @Override protected void onResume() { super.onResume(); if (content != null) build(); }

    private TextView header(String s) {
        TextView h = new TextView(this);
        h.setText(s); h.setTextSize(13); h.setTypeface(null, android.graphics.Typeface.BOLD);
        h.setTextColor(ContextCompat.getColor(this, R.color.accent));
        h.setPadding(dp(4), dp(16), 0, dp(8));
        return h;
    }

    private View action(String icon, String label, View.OnClickListener l) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(10), dp(12), dp(10), dp(12));
        TextView ic = new TextView(this);
        ic.setText(icon); ic.setTextSize(20); ic.setGravity(Gravity.CENTER);
        ic.setTextColor(ContextCompat.getColor(this, R.color.accent));
        r.addView(ic, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView tv = new TextView(this);
        tv.setText(label); tv.setTextSize(16);
        tv.setTextColor(ContextCompat.getColor(this, R.color.accent));
        tv.setPadding(dp(12), 0, 0, 0);
        r.addView(tv);
        r.setOnClickListener(l);
        AnimUtils.pressScale(r);
        return r;
    }

    private void build() {
        content.removeAllViews();
        final String cur = ChatWallpaper.load(this).id;
        content.addView(action("🖼", Str.t(R.string.wpx_gallery), v -> pick.launch("image/*")));
        content.addView(action("🎨", Str.t(R.string.wpx_my_color), v -> colorDialog()));
        content.addView(header(Str.t(R.string.wpx_scenes)));
        java.util.List<String> scenes = new java.util.ArrayList<>();
        scenes.add(ChatWallpaper.DEFAULT);
        for (String p : ChatWallpaper.PRESETS) scenes.add(p);
        if (ChatWallpaper.customFile(this).exists()) scenes.add(ChatWallpaper.CUSTOM);
        content.addView(grid(scenes, cur));
        content.addView(header(Str.t(R.string.wpx_gradients)));
        content.addView(grid(java.util.Arrays.asList(ChatWallpaper.GRADIENTS), cur));
        content.addView(header(Str.t(R.string.wpx_solid)));
        content.addView(grid(java.util.Arrays.asList(ChatWallpaper.COLORS), cur));
    }

    private View grid(java.util.List<String> ids, String selected) {
        GridLayout g = new GridLayout(this);
        g.setColumnCount(3);
        int w = getResources().getDisplayMetrics().widthPixels - dp(28);
        int cell = w / 3;
        for (final String id : ids) {
            FrameLayout tile = new FrameLayout(this);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = cell; lp.height = (int) (cell * 1.35f);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            lp.width = cell - dp(6);
            tile.setLayoutParams(lp);
            View v = new View(this);
            ChatWallpaper.Config c = new ChatWallpaper.Config();
            c.id = id;
            WallpaperDrawable d = ChatWallpaper.build(this, c);
            if (d != null) v.setBackground(d); else v.setBackgroundColor(ContextCompat.getColor(this, R.color.bg3));
            tile.addView(v, new FrameLayout.LayoutParams(-1, -1));
            v.setClipToOutline(true);
            v.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View x, android.graphics.Outline o) { o.setRoundRect(0, 0, x.getWidth(), x.getHeight(), dp(14)); }
            });
            if (ChatWallpaper.DEFAULT.equals(id)) {
                TextView l = new TextView(this);
                l.setText(Str.t(R.string.wallpaper_default)); l.setGravity(Gravity.CENTER); l.setTextSize(12);
                l.setTextColor(ContextCompat.getColor(this, R.color.text2));
                tile.addView(l, new FrameLayout.LayoutParams(-1, -1));
            }
            if (id.equals(selected)) {
                TextView ck = new TextView(this);
                ck.setText("✓"); ck.setTextColor(Color.WHITE); ck.setTextSize(15); ck.setGravity(Gravity.CENTER);
                GradientDrawable cg = new GradientDrawable(); cg.setShape(GradientDrawable.OVAL); cg.setColor(ContextCompat.getColor(this, R.color.accent));
                cg.setStroke(dp(2), Color.WHITE);
                ck.setBackground(cg);
                FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.TOP | Gravity.END);
                cl.setMargins(0, dp(8), dp(8), 0);
                tile.addView(ck, cl);
            }
            tile.setOnClickListener(x -> openPreview(id));
            AnimUtils.pressScale(tile);
            g.addView(tile);
        }
        return g;
    }

    private void openPreview(String id) {
        startActivity(new Intent(this, WallpaperPreviewActivity.class).putExtra(WallpaperPreviewActivity.EXTRA_ID, id));
        AnimUtils.forward(this);
    }

    private void onPicked(Uri uri) {
        Toast.makeText(this, Str.t(R.string.wpx_loading), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            final boolean ok = ChatWallpaper.saveTemp(this, uri);
            runOnUiThread(() -> {
                if (!ok) { Toast.makeText(this, R.string.image_read_failed, Toast.LENGTH_SHORT).show(); return; }
                openPreview(ChatWallpaper.CUSTOM_TMP);
            });
        }).start();
    }

    /** Свой цвет: три ползунка (оттенок, насыщенность, яркость) с живым образцом. */
    private void colorDialog() {
        final float[] hsv = {210f, 0.35f, 0.9f};
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), 0);
        final View sw = new View(this);
        box.addView(sw, new LinearLayout.LayoutParams(-1, dp(90)));
        final Runnable upd = () -> {
            GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(16)); g.setColor(Color.HSVToColor(hsv));
            sw.setBackground(g);
        };
        upd.run();
        String[] names = {Str.t(R.string.wpx_hue), Str.t(R.string.wpx_sat), Str.t(R.string.wpx_val)};
        int[] max = {360, 100, 100};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView l = new TextView(this);
            l.setText(names[i]); l.setTextSize(13);
            l.setTextColor(ContextCompat.getColor(this, R.color.text2));
            l.setPadding(0, dp(10), 0, 0);
            box.addView(l);
            SeekBar sb = new SeekBar(this);
            sb.setMax(max[i]);
            sb.setProgress(idx == 0 ? (int) hsv[0] : (int) (hsv[idx] * 100));
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int p, boolean u) { hsv[idx] = idx == 0 ? p : p / 100f; upd.run(); }
                @Override public void onStartTrackingTouch(SeekBar s) {}
                @Override public void onStopTrackingTouch(SeekBar s) {}
            });
            box.addView(sb);
        }
        new TDialog.Builder(this).setTitle(Str.t(R.string.wpx_my_color)).setView(box)
                .setPositiveButton(Str.t(R.string.wpx_preview_btn), (d, w) ->
                        openPreview("c:" + String.format("%06X", Color.HSVToColor(hsv) & 0xFFFFFF)))
                .setNegativeButton(android.R.string.cancel, null).show();
    }
}
