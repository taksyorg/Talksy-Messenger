package com.talksy.messenger.ui.widget;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.talksy.messenger.ui.EconomyUi;

import java.util.Random;

/**
 * Карточка кошелька в стиле «банковской карты»: сине-голубой градиент, мягкий блик, мерцающие искры,
 * чип, баланс крупно, подпись владельца. Блик медленно плывёт (отключается, если анимации выключены системой).
 */
public class WalletCardView extends FrameLayout {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float[] sx = new float[26], sy = new float[26], sp = new float[26], sr = new float[26];
    private float t; // 0..1 фаза
    private ValueAnimator anim;
    private final TextView balance, label, holder, hint;
    private Bitmap crystal;
    private final Camera cam = new Camera();
    private final Matrix cm = new Matrix();
    private final Paint cp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final android.os.Handler flipH = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable flipTick = new Runnable() {
        @Override public void run() {
            flip();
            flipH.postDelayed(this, 7000 + (long) (Math.random() * 4000));
        }
    };

    public WalletCardView(Context c) {
        super(c);
        setWillNotDraw(false);
        int d = EconomyUi.dp(c, 1);
        Random rnd = new Random(7);
        for (int i = 0; i < sx.length; i++) { sx[i] = rnd.nextFloat(); sy[i] = rnd.nextFloat(); sp[i] = rnd.nextFloat(); sr[i] = 0.6f + rnd.nextFloat() * 1.6f; }
        setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), EconomyUi.dp(c, 22)); }
        });
        setClipToOutline(true);
        setCameraDistance(EconomyUi.dp(c, 1) * 9000f);
        setOnClickListener(v -> flip());
        setElevation(EconomyUi.dp(c, 6));
        setPadding(EconomyUi.dp(c, 22), EconomyUi.dp(c, 20), EconomyUi.dp(c, 22), EconomyUi.dp(c, 18));

        label = new TextView(c);
        label.setTextColor(0xCCFFFFFF); label.setTextSize(13);
        addView(label, lp(Gravity.TOP | Gravity.START, 0, 0));
        hint = new TextView(c);
        hint.setTextColor(0x99FFFFFF); hint.setTextSize(12);
        addView(hint, lp(Gravity.START | Gravity.CENTER_VERTICAL, 0, EconomyUi.dp(c, 30)));
        balance = new TextView(c);
        balance.setTextColor(Color.WHITE); balance.setTextSize(34);
        balance.setTypeface(balance.getTypeface(), android.graphics.Typeface.BOLD);
        balance.setShadowLayer(d * 3, 0, d, 0x40000000);
        addView(balance, lp(Gravity.START | Gravity.CENTER_VERTICAL, 0, 0));
        holder = new TextView(c);
        holder.setTextColor(0xB3FFFFFF); holder.setTextSize(12);
        holder.setLetterSpacing(0.16f);
        holder.setTypeface(android.graphics.Typeface.MONOSPACE);
        addView(holder, lp(Gravity.BOTTOM | Gravity.START, 0, 0));
    }

    private static FrameLayout.LayoutParams lp(int g, int l, int topShift) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, g);
        p.topMargin = topShift;
        return p;
    }

    public void set(CharSequence name, CharSequence bal, CharSequence holderText, CharSequence sub) {
        label.setText(name);
        balance.setText(bal);
        holder.setText(holderText);
        hint.setText(sub);
    }

    private boolean backFace;
    private float sheen = -1f;          // 0..1 — положение блика во время переворота, -1 — нет
    private ValueAnimator flipAnim;

    /** Полный оборот на 360° вокруг вертикальной оси: плавный разгон, лёгкое «отдаление», блик, на обороте — логотип. */
    public void flip() {
        if (!ValueAnimator.areAnimatorsEnabled() || getWidth() == 0) return;
        if (flipAnim != null && flipAnim.isRunning()) return;
        flipAnim = ValueAnimator.ofFloat(0f, 360f);
        flipAnim.setDuration(1500);
        flipAnim.setInterpolator(new android.view.animation.PathInterpolator(0.55f, 0f, 0.25f, 1f));
        flipAnim.addUpdateListener(a -> {
            float ang = (float) a.getAnimatedValue();
            setRotationY(ang);
            float k = 1f - 0.09f * (float) Math.sin(Math.PI * ang / 360.0);
            setScaleX(k); setScaleY(k);
            sheen = ang / 360f;
            boolean back = ang > 90f && ang < 270f;
            if (back != backFace) {
                backFace = back;
                int vis = back ? View.INVISIBLE : View.VISIBLE;
                label.setVisibility(vis); hint.setVisibility(vis); balance.setVisibility(vis); holder.setVisibility(vis);
            }
            invalidate();
        });
        flipAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator an) { resetFlip(); }
            @Override public void onAnimationCancel(android.animation.Animator an) { resetFlip(); }
        });
        flipAnim.start();
    }

    private void resetFlip() {
        setRotationY(0f); setScaleX(1f); setScaleY(1f);
        sheen = -1f;
        backFace = false;
        label.setVisibility(View.VISIBLE); hint.setVisibility(View.VISIBLE); balance.setVisibility(View.VISIBLE); holder.setVisibility(View.VISIBLE);
        invalidate();
    }

    /** Оборотная сторона: тёмный градиент, крупный кристалл и «TALKSY». Рисуется зеркально, чтобы при развороте читалась верно. */
    private void drawBack(Canvas c, int w, int h) {
        p.setShader(new LinearGradient(0, 0, w, h, new int[]{0xFF0F2A5C, 0xFF1B4FB0, 0xFF0E1E45}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        r.set(0, 0, w, h);
        c.drawRect(r, p);
        p.setShader(new RadialGradient(w / 2f, h / 2f, w * 0.55f, 0x553FA9FF, 0x00000000, Shader.TileMode.CLAMP));
        c.drawRect(r, p);
        p.setShader(null);
        c.save();
        c.scale(-1f, 1f, w / 2f, h / 2f);
        Bitmap bm = crystal();
        if (bm != null) {
            float size = h * 0.5f;
            cp.setAlpha(235);
            c.drawBitmap(bm, null, new RectF(w / 2f - size / 2f, h * 0.18f, w / 2f + size / 2f, h * 0.18f + size), cp);
        }
        p.setColor(0xCCFFFFFF);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(EconomyUi.dp(getContext(), 15));
        p.setLetterSpacing(0.35f);
        p.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD));
        c.drawText("TALKSY", w / 2f, h * 0.88f, p);
        p.setLetterSpacing(0f);
        c.restore();
    }

    private Bitmap crystal() {
        if (crystal == null) {
            int id = EconomyUi.resId(getContext(), "eco_currency");
            if (id != 0) crystal = android.graphics.BitmapFactory.decodeResource(getResources(), id);
        }
        return crystal;
    }

    @Override protected void onMeasure(int w, int h) {
        super.onMeasure(w, MeasureSpec.makeMeasureSpec(Math.round(MeasureSpec.getSize(w) * 0.60f), MeasureSpec.EXACTLY));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(9000); anim.setRepeatCount(ValueAnimator.INFINITE); anim.setInterpolator(null);
        anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
        if (ValueAnimator.areAnimatorsEnabled()) { anim.start(); flipH.postDelayed(flipTick, 4500); }
    }

    @Override protected void onDetachedFromWindow() {
        if (anim != null) anim.cancel();
        flipH.removeCallbacksAndMessages(null);
        if (flipAnim != null) flipAnim.cancel();
        resetFlip();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (backFace) { drawBack(c, w, h); return; }
        p.setShader(new LinearGradient(0, 0, w, h, new int[]{0xFF38B6FF, 0xFF1E7BEA, 0xFF1557C9}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        r.set(0, 0, w, h);
        c.drawRect(r, p);
        // плывущий блик
        float gx = w * (0.15f + 0.7f * (float) (0.5 + 0.5 * Math.sin(t * 2 * Math.PI)));
        p.setShader(new RadialGradient(gx, h * 0.15f, w * 0.7f, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRect(r, p);
        p.setShader(new RadialGradient(w * 0.95f, h * 1.05f, w * 0.55f, 0x4400111F, 0x00000000, Shader.TileMode.CLAMP));
        c.drawRect(r, p);
        // искры
        p.setShader(null);
        for (int i = 0; i < sx.length; i++) {
            float a = (float) (0.5 + 0.5 * Math.sin((t + sp[i]) * 2 * Math.PI));
            p.setColor(Color.argb((int) (30 + 150 * a * a), 255, 255, 255));
            c.drawCircle(sx[i] * w, sy[i] * h, EconomyUi.dp(getContext(), 1) * sr[i], p);
        }
        // блик, пробегающий по карточке во время переворота
        if (sheen >= 0f) {
            float cx0 = -w * 0.3f + sheen * w * 1.6f;
            p.setShader(new LinearGradient(cx0 - w * 0.18f, 0, cx0 + w * 0.18f, h * 0.5f, new int[]{0x00FFFFFF, 0x55FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
        }
        // кристалл-валюта: вращается вокруг своей вертикальной оси и слегка парит
        Bitmap bm = crystal();
        if (bm != null) {
            float size = EconomyUi.dp(getContext(), 64);
            float cx = w - getPaddingRight() - size / 2f, cy = getPaddingTop() + size / 2f - EconomyUi.dp(getContext(), 2);
            float ang = (android.os.SystemClock.uptimeMillis() % 4200L) / 4200f * 360f;
            float bob = (float) Math.sin(ang * Math.PI / 180.0 * 0.5) * EconomyUi.dp(getContext(), 2);
            float face = Math.abs((float) Math.cos(Math.toRadians(ang)));
            // мягкое свечение под кристаллом
            p.setShader(new RadialGradient(cx, cy + bob, size * 0.75f, 0x55BFE6FF, 0x00BFE6FF, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy + bob, size * 0.75f, p);
            p.setShader(null);
            c.save();
            cam.save();
            cam.rotateY(ang);
            cam.getMatrix(cm);
            cam.restore();
            cm.preTranslate(-cx, -(cy + bob));
            cm.postTranslate(cx, cy + bob);
            c.concat(cm);
            cp.setAlpha((int) (255 * (0.62f + 0.38f * face)));
            c.drawBitmap(bm, null, new RectF(cx - size / 2f, cy + bob - size / 2f, cx + size / 2f, cy + bob + size / 2f), cp);
            c.restore();
        }
        p.setStyle(Paint.Style.FILL);
    }
}
