package com.talksy.messenger.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.ChatWallpaper;
import com.talksy.messenger.data.Str;
import com.talksy.messenger.data.WallpaperDrawable;

/** Предпросмотр фона на примере переписки: размытие, движение, узор с яркостью, «Установить» и ссылка для друзей. */
public class WallpaperPreviewActivity extends BaseActivity {
    public static final String EXTRA_ID = "id";

    private ChatWallpaper.Config cfg;
    private WallpaperDrawable drawable;
    private View stage;
    private View bar;

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Uri link = getIntent().getData();
        if (link != null && "wallpaper".equals(link.getHost())) cfg = ChatWallpaper.fromLink(link);
        else {
            cfg = ChatWallpaper.load(this);              // берём текущие параметры (размытие/узор…) как стартовые
            String id = getIntent().getStringExtra(EXTRA_ID);
            cfg.id = id == null ? ChatWallpaper.DEFAULT : id;
        }
        FrameLayout root = new FrameLayout(this);
        stage = new View(this);
        root.addView(stage, new FrameLayout.LayoutParams(-1, -1));
        rebuild();

        // примерная переписка
        LinearLayout chat = new LinearLayout(this);
        chat.setOrientation(LinearLayout.VERTICAL);
        chat.setPadding(dp(12), dp(110), dp(12), 0);
        chat.addView(bubble(Str.t(R.string.wpx_in), false));
        chat.addView(bubble(Str.t(R.string.wpx_out), true));
        root.addView(chat, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // верх: назад + ссылка
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(8), dp(34), dp(8), dp(8));
        TextView title = new TextView(this);
        title.setText(Str.t(R.string.wpx_preview)); title.setTextColor(Color.WHITE); title.setTextSize(17);
        title.setTypeface(null, android.graphics.Typeface.BOLD); title.setShadowLayer(8, 0, 0, 0x99000000);
        title.setPadding(dp(10), 0, 0, 0);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView share = pill("⤴");
        share.setOnClickListener(v -> shareLink());
        top.addView(share, new LinearLayout.LayoutParams(dp(44), dp(44)));
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // низ: переключатели и кнопки
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(14), dp(12), dp(14), dp(18));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xEE000000, 0x00000000});
        bottom.setBackground(bg);
        bar = bottom;
        boolean image = drawable != null && drawable.hasImage();
        LinearLayout toggles = new LinearLayout(this);
        toggles.setGravity(Gravity.CENTER);
        if (image) toggles.addView(toggle(Str.t(R.string.wpx_blur), cfg.blur, on -> { cfg.blur = on; drawable.setBlur(on); }));
        toggles.addView(toggle(Str.t(R.string.wpx_motion), cfg.motion, on -> { cfg.motion = on; drawable.setMotion(on); if (on) ChatWallpaper.attachMotion(stage, drawable); }));
        toggles.addView(toggle(Str.t(R.string.wpx_pattern), cfg.pattern, on -> { cfg.pattern = on; drawable.setPattern(on); }));
        bottom.addView(toggles);
        SeekBar sb = new SeekBar(this);
        sb.setMax(100); sb.setProgress(cfg.intensity);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { cfg.intensity = p; drawable.setIntensity(p); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(8);
        TextView sl = new TextView(this);
        sl.setText(Str.t(R.string.wpx_intensity)); sl.setTextColor(0xCCFFFFFF); sl.setTextSize(12); sl.setPadding(dp(6), dp(6), 0, 0);
        bottom.addView(sl);
        bottom.addView(sb, slp);
        LinearLayout btns = new LinearLayout(this);
        Button cancel = new Button(this), set = new Button(this);
        cancel.setText(android.R.string.cancel); set.setText(Str.t(R.string.wpx_set));
        for (Button x : new Button[]{cancel, set}) { x.setTextColor(Color.WHITE); x.setAllCaps(false); }
        cancel.setBackground(round(0x55000000)); set.setBackground(round(0xFF1E7BEA));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, dp(48), 1f);
        bl.setMargins(dp(4), dp(10), dp(4), 0);
        btns.addView(cancel, bl); btns.addView(set, new LinearLayout.LayoutParams(bl));
        bottom.addView(btns);
        cancel.setOnClickListener(v -> finish());
        set.setOnClickListener(v -> {
            if (ChatWallpaper.CUSTOM_TMP.equals(cfg.id)) { ChatWallpaper.commitTmp(this); cfg.id = ChatWallpaper.CUSTOM; }
            ChatWallpaper.save(this, cfg);
            Toast.makeText(this, R.string.wallpaper_saved, Toast.LENGTH_SHORT).show();
            finish();
        });
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);
    }

    private void rebuild() {
        drawable = ChatWallpaper.build(this, cfg);
        if (drawable == null) { stage.setBackgroundColor(getColor(R.color.bg)); drawable = new WallpaperDrawable(this, null, new android.graphics.drawable.ColorDrawable(getColor(R.color.bg)), true); }
        stage.setBackground(drawable);
        if (cfg.motion) ChatWallpaper.attachMotion(stage, drawable);
    }

    private GradientDrawable round(int color) {
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(24)); g.setColor(color); return g;
    }

    private TextView pill(String t) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextColor(Color.WHITE); v.setTextSize(20); v.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(0x55000000);
        v.setBackground(g);
        return v;
    }

    private View bubble(String text, boolean out) {
        TextView t = new TextView(this);
        t.setText(text); t.setTextSize(15);
        t.setTextColor(out ? Color.WHITE : 0xFF111111);
        t.setPadding(dp(14), dp(9), dp(14), dp(9));
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(16));
        g.setColor(out ? 0xFF2F80ED : 0xFFFFFFFF);
        t.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = out ? Gravity.END : Gravity.START;
        lp.bottomMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    private interface OnToggle { void on(boolean v); }

    private View toggle(String label, boolean initial, OnToggle cb) {
        final TextView t = new TextView(this);
        t.setText(label); t.setTextSize(14); t.setGravity(Gravity.CENTER);
        t.setPadding(dp(16), dp(9), dp(16), dp(9));
        final boolean[] on = {initial};
        final Runnable paint = () -> { t.setTextColor(on[0] ? Color.WHITE : 0xDDFFFFFF); t.setBackground(round(on[0] ? 0xFF1E7BEA : 0x66000000)); t.setText((on[0] ? "✓ " : "") + label); };
        paint.run();
        t.setOnClickListener(v -> { on[0] = !on[0]; paint.run(); cb.on(on[0]); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(4), 0, dp(4), 0);
        t.setLayoutParams(lp);
        return t;
    }

    private void shareLink() {
        String link = ChatWallpaper.shareLink(cfg);
        if (link == null) { Toast.makeText(this, Str.t(R.string.wpx_no_share), Toast.LENGTH_LONG).show(); return; }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("wallpaper", link));
        Toast.makeText(this, Str.t(R.string.wpx_link_copied), Toast.LENGTH_SHORT).show();
    }
}
