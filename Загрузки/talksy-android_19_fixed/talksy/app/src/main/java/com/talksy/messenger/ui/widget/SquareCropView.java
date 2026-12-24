package com.talksy.messenger.ui.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/** Квадратная рамка: картинку можно двигать и масштабировать; по умолчанию вписывается автоматически. */
public class SquareCropView extends View {
    private Bitmap bmp;
    private final Matrix m = new Matrix();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint shade = new Paint(), border = new Paint(Paint.ANTI_ALIAS_FLAG), checker = new Paint();
    private final RectF frame = new RectF();
    private float minScale = 1f, scale = 1f, lastX, lastY;
    private boolean fitContain;
    private final ScaleGestureDetector sg;

    public SquareCropView(Context c) {
        super(c);
        shade.setColor(0xAA000000);
        border.setStyle(Paint.Style.STROKE);
        border.setColor(Color.WHITE);
        border.setStrokeWidth(3f);
        checker.setColor(0x22FFFFFF);
        sg = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                float f = d.getScaleFactor();
                float ns = Math.max(minScale, Math.min(scale * f, minScale * 6f));
                f = ns / scale;
                scale = ns;
                m.postScale(f, f, d.getFocusX(), d.getFocusY());
                clamp();
                invalidate();
                return true;
            }
        });
    }

    public void setBitmap(Bitmap b) { bmp = b; reset(true); }

    /** true — вписать целиком (с прозрачными полями), false — заполнить рамку. */
    public void reset(boolean contain) {
        fitContain = contain;
        if (bmp == null || getWidth() == 0) { invalidate(); return; }
        float side = Math.min(getWidth(), getHeight()) * 0.88f;
        frame.set((getWidth() - side) / 2f, (getHeight() - side) / 2f, (getWidth() + side) / 2f, (getHeight() + side) / 2f);
        float sx = side / bmp.getWidth(), sy = side / bmp.getHeight();
        float fill = Math.max(sx, sy), fit = Math.min(sx, sy);
        minScale = fit;
        scale = contain ? fit : fill;
        m.reset();
        m.postScale(scale, scale);
        m.postTranslate(frame.centerX() - bmp.getWidth() * scale / 2f, frame.centerY() - bmp.getHeight() * scale / 2f);
        invalidate();
    }

    public boolean isContain() { return fitContain; }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { reset(fitContain); }

    private void clamp() {
        RectF r = new RectF(0, 0, bmp.getWidth(), bmp.getHeight());
        m.mapRect(r);
        float dx = 0, dy = 0;
        if (r.width() <= frame.width()) dx = frame.centerX() - r.centerX(); else { if (r.left > frame.left) dx = frame.left - r.left; if (r.right < frame.right) dx = frame.right - r.right; }
        if (r.height() <= frame.height()) dy = frame.centerY() - r.centerY(); else { if (r.top > frame.top) dy = frame.top - r.top; if (r.bottom < frame.bottom) dy = frame.bottom - r.bottom; }
        m.postTranslate(dx, dy);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (bmp == null) return false;
        sg.onTouchEvent(e);
        if (!sg.isInProgress()) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: lastX = e.getX(); lastY = e.getY(); getParent().requestDisallowInterceptTouchEvent(true); break;
                case MotionEvent.ACTION_MOVE: m.postTranslate(e.getX() - lastX, e.getY() - lastY); lastX = e.getX(); lastY = e.getY(); clamp(); invalidate(); break;
                default: break;
            }
        } else { lastX = e.getX(); lastY = e.getY(); }
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        if (bmp == null) return;
        c.drawBitmap(bmp, m, paint);
        c.drawRect(0, 0, getWidth(), frame.top, shade);
        c.drawRect(0, frame.bottom, getWidth(), getHeight(), shade);
        c.drawRect(0, frame.top, frame.left, frame.bottom, shade);
        c.drawRect(frame.right, frame.top, getWidth(), frame.bottom, shade);
        c.drawRoundRect(frame, 14f, 14f, border);
    }

    /** Итог: квадрат size×size с прозрачными полями, если картинка вписана целиком. */
    public Bitmap result(int size) {
        if (bmp == null) return null;
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Matrix t = new Matrix(m);
        t.postTranslate(-frame.left, -frame.top);
        float k = size / frame.width();
        t.postScale(k, k);
        c.drawBitmap(bmp, t, paint);
        return out;
    }
}
