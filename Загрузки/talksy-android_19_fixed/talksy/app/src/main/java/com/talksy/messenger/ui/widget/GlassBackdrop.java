package com.talksy.messenger.ui.widget;

import android.annotation.TargetApi;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewTreeObserver;

/**
 * Матовое стекло для капсул шапки: под капсулой рисуется размытая копия того, что лежит за ней
 * (обои и лента сообщений), а сверху лёгкая тонировка с обводкой. Размытие доступно с Android 12,
 * на старых версиях остаётся полупрозрачная заливка, сквозь которую сообщения тоже видны.
 */
public final class GlassBackdrop extends Drawable {

    private static final float BLUR_DP = 14f;

    private final View host;
    private final View source;
    private final View wallpaper;
    private final float corner;
    private final float blurPx;
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final RectF box = new RectF();
    private final int[] hostAt = new int[2];
    private final int[] at = new int[2];
    private Object node;
    private boolean recording;
    private boolean blurFailed;

    private GlassBackdrop(View host, View source, View wallpaper, float cornerDp) {
        float density = host.getResources().getDisplayMetrics().density;
        this.host = host;
        this.source = source;
        this.wallpaper = wallpaper;
        this.corner = cornerDp * density;
        this.blurPx = BLUR_DP * density;
        boolean night = (host.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        tint.setColor(night ? 0x662C2C36 : 0x99FFFFFF);
        stroke.setColor(night ? 0x38FFFFFF : 0x24000000);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(density);
    }

    /** Ставит стеклянный фон с риплом и обновляет его, когда лента за капсулой прокручивается. */
    public static void attach(View host, View source, View wallpaper, float cornerDp) {
        if (host == null || source == null) return;
        GlassBackdrop glass = new GlassBackdrop(host, source, wallpaper, cornerDp);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(glass.corner);
        host.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), glass, mask));

        final ViewTreeObserver.OnScrollChangedListener onScroll = glass::invalidateSelf;
        final ViewTreeObserver.OnGlobalLayoutListener onLayout = glass::invalidateSelf;
        View.OnAttachStateChangeListener watcher = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                v.getViewTreeObserver().addOnScrollChangedListener(onScroll);
                v.getViewTreeObserver().addOnGlobalLayoutListener(onLayout);
            }
            @Override public void onViewDetachedFromWindow(View v) {
                v.getViewTreeObserver().removeOnScrollChangedListener(onScroll);
                v.getViewTreeObserver().removeOnGlobalLayoutListener(onLayout);
            }
        };
        host.addOnAttachStateChangeListener(watcher);
        if (host.isAttachedToWindow()) watcher.onViewAttachedToWindow(host);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty()) return;
        box.set(b);
        float radius = Math.min(corner, b.height() / 2f);
        clip.reset();
        clip.addRoundRect(box, radius, radius, Path.Direction.CW);

        if (Build.VERSION.SDK_INT >= 31 && !blurFailed && !recording && canvas.isHardwareAccelerated()) {
            int save = canvas.save();
            canvas.clipPath(clip);
            drawBlur(canvas, b.width(), b.height());
            canvas.restoreToCount(save);
        }
        canvas.drawPath(clip, tint);
        canvas.drawPath(clip, stroke);
    }

    @TargetApi(31)
    private void drawBlur(Canvas canvas, int width, int height) {
        // Запас по краям, чтобы размытие не темнело у границы капсулы.
        int pad = Math.round(blurPx * 2);
        if (node == null) node = new RenderNode("glass");
        RenderNode blur = (RenderNode) node;
        blur.setPosition(-pad, -pad, width + pad, height + pad);
        recording = true;
        try {
            host.getLocationInWindow(hostAt);
            Canvas c = blur.beginRecording();
            try {
                c.translate(pad, pad);
                if (wallpaper != null && wallpaper.getBackground() != null) drawShifted(c, wallpaper, true);
                drawShifted(c, source, false);
            } finally {
                blur.endRecording();
            }
            blur.setRenderEffect(RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP));
            canvas.drawRenderNode(blur);
        } catch (RuntimeException e) {
            blurFailed = true;
            android.util.Log.w("GlassBackdrop", "blur disabled", e);
        } finally {
            recording = false;
        }
    }

    private void drawShifted(Canvas c, View view, boolean backgroundOnly) {
        view.getLocationInWindow(at);
        int save = c.save();
        c.translate(at[0] - hostAt[0], at[1] - hostAt[1]);
        if (backgroundOnly) view.getBackground().draw(c);
        else view.draw(c);
        c.restoreToCount(save);
    }

    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter filter) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
