package com.talksy.messenger.ui.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import com.talksy.messenger.data.GiftUpgrades;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.EconomyUi;

import org.json.JSONObject;

/** Карточка коллекционного подарка: радиальный фон, медленно плывущий узор из символа и подарок с оттенком «модели». */
public class CollectibleCard extends FrameLayout {

    private static final class Backdrop extends View {
        int center = 0xFF6A5ACD, edge = 0xFF2B2060, ink = 0xFFFFFFFF;
        String glyph = "★";
        float phase;
        final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        ValueAnimator anim;

        Backdrop(Context c) { super(c); tp.setTextAlign(Paint.Align.CENTER); }

        void set(int center, int edge, int ink, String glyph) {
            this.center = center; this.edge = edge; this.ink = ink; this.glyph = glyph == null || glyph.isEmpty() ? "★" : glyph;
            bg.setShader(null);
            invalidate();
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(14000);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setInterpolator(new android.view.animation.LinearInterpolator());
            anim.addUpdateListener(a -> { phase = (float) a.getAnimatedValue(); invalidate(); });
            anim.start();
        }

        @Override protected void onDetachedFromWindow() {
            if (anim != null) anim.cancel();
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0) return;
            float cx = w / 2f, cy = h / 2f, rad = (float) Math.hypot(w, h) * 0.62f;
            bg.setShader(new RadialGradient(cx, cy, rad, center, edge, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, bg);
            // узор: три кольца символов, вращаются в разные стороны
            float unit = Math.min(w, h);
            int[] counts = {8, 12, 16};
            float[] radii = {0.30f, 0.46f, 0.64f};
            float[] sizes = {0.10f, 0.085f, 0.07f};
            for (int ring = 0; ring < 3; ring++) {
                tp.setTextSize(unit * sizes[ring]);
                tp.setColor(ink);
                tp.setAlpha(ring == 0 ? 70 : ring == 1 ? 50 : 32);
                float dir = ring % 2 == 0 ? 1f : -1f;
                for (int i = 0; i < counts[ring]; i++) {
                    double ang = (i / (double) counts[ring] + phase * dir * (0.5 + ring * 0.25)) * Math.PI * 2;
                    float x = cx + (float) Math.cos(ang) * unit * radii[ring] * (w / unit) * 0.62f;
                    float y = cy + (float) Math.sin(ang) * unit * radii[ring] * 0.9f;
                    c.drawText(glyph, x, y + tp.getTextSize() * 0.35f, tp);
                }
            }
            // блик
            float sx = (phase * 2f - 0.5f) * w * 1.6f;
            sheen.setShader(new LinearGradient(sx - w * 0.2f, 0, sx + w * 0.2f, h * 0.4f, 0x00FFFFFF, 0x22FFFFFF, Shader.TileMode.MIRROR));
            c.drawRect(0, 0, w, h, sheen);
        }
    }

    /** ImageView, который не даёт сбросить оттенок модели, когда картинка подарка догрузилась. */
    public static final class HueImage extends ImageView {
        private ColorFilter keep;
        public HueImage(Context c) { super(c); }
        public void setHue(float deg) {
            if (deg == 0f) { keep = null; super.setColorFilter(null); return; }
            double r = Math.toRadians(deg);
            float cos = (float) Math.cos(r), sin = (float) Math.sin(r);
            ColorMatrix m = new ColorMatrix(new float[]{
                    .213f + cos * .787f - sin * .213f, .715f - cos * .715f - sin * .715f, .072f - cos * .072f + sin * .928f, 0, 0,
                    .213f - cos * .213f + sin * .143f, .715f + cos * .285f + sin * .140f, .072f - cos * .072f - sin * .283f, 0, 0,
                    .213f - cos * .213f - sin * .787f, .715f - cos * .715f + sin * .715f, .072f + cos * .928f + sin * .072f, 0, 0,
                    0, 0, 0, 1, 0});
            keep = new ColorMatrixColorFilter(m);
            super.setColorFilter(keep);
        }
        @Override public void setColorFilter(ColorFilter f) { super.setColorFilter(f == null && keep != null ? keep : f); }
    }

    private final android.os.Handler flipH = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable flipTick = new Runnable() {
        @Override public void run() {
            if (android.animation.ValueAnimator.areAnimatorsEnabled() && getWidth() > 0) {
                animate().cancel(); setRotationY(0f);
                animate().rotationY(360f).setDuration(1000).withEndAction(() -> setRotationY(0f)).start();
            }
            flipH.postDelayed(this, 8000 + (long) (Math.random() * 5000));
        }
    };

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        setCameraDistance(getResources().getDisplayMetrics().density * 9000f);
        flipH.postDelayed(flipTick, 5000);
    }

    @Override protected void onDetachedFromWindow() {
        flipH.removeCallbacksAndMessages(null);
        animate().cancel(); setRotationY(0f);
        super.onDetachedFromWindow();
    }

    private final Backdrop backdrop;
    private final HueImage image;

    public CollectibleCard(Context c, int heightDp, int giftSizeDp) {
        super(c);
        setClipToOutline(true);
        setBackground(null);
        setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), EconomyUi.dp(c, 20)); }
        });
        backdrop = new Backdrop(c);
        addView(backdrop, new LayoutParams(-1, -1));
        image = new HueImage(c);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LayoutParams lp = new LayoutParams(EconomyUi.dp(c, giftSizeDp), EconomyUi.dp(c, giftSizeDp), Gravity.CENTER);
        addView(image, lp);
        setLayoutParams(new android.widget.LinearLayout.LayoutParams(-1, EconomyUi.dp(c, heightDp)));
    }

    public ImageView giftImageView() { return image; }

    /** up = {model:{hue}, backdrop:{center,edge,text}, symbol:{glyph}} — как в ответе сервера. */
    public void bind(JSONObject up) {
        if (up == null) return;
        JSONObject m = up.optJSONObject("model"), b = up.optJSONObject("backdrop"), s = up.optJSONObject("symbol");
        image.setHue(m == null ? 0f : (float) m.optDouble("hue", 0));
        if (b != null) backdrop.set(GiftUpgrades.parse(b.optString("center"), 0xFF6A5ACD), GiftUpgrades.parse(b.optString("edge"), 0xFF2B2060),
                GiftUpgrades.parse(b.optString("text"), 0xFFFFFFFF), s == null ? "★" : s.optString("glyph", "★"));
        else if (s != null) backdrop.set(backdrop.center, backdrop.edge, backdrop.ink, s.optString("glyph", "★"));
    }

    public void bindGift(ApiClient api, String giftId, String imageUrl) {
        EconomyUi.giftImage(getContext(), image, api, giftId, imageUrl);
    }
}
