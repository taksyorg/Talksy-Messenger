package com.talksy.messenger.ui.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public class RangeSelectorView extends View {

    public interface Listener {
        void onRange(long startMs, long endMs, boolean startMoved, boolean fromUser, boolean finished);
    }

    private final List<Bitmap> thumbs = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint dim = new Paint();
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF strip = new RectF();
    private final Path clip = new Path();
    private final float d;
    private long duration = 1;
    private long start, end;
    private long maxLen = 3000, minLen = 500;
    private long playhead = -1;
    private Listener listener;
    private int mode;
    private float downX;
    private long downStart, downEnd;

    public RangeSelectorView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        dim.setColor(0xAA000000);
        border.setColor(0xFF6366F1);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(3f * d);
        handle.setColor(0xFF6366F1);
        head.setColor(0xFFFFFFFF);
        head.setStrokeWidth(2f * d);
    }

    public void setListener(Listener l) { listener = l; }

    public void setup(long durationMs, long maxLenMs) {
        duration = Math.max(1, durationMs);
        maxLen = Math.max(200, maxLenMs);
        minLen = Math.min(500, duration);
        start = 0;
        end = Math.min(duration, maxLen);
        invalidate();
    }

    public void addThumb(Bitmap b) {
        thumbs.add(b);
        postInvalidate();
    }

    public long getStart() { return start; }

    public long getEnd() { return end; }

    public void setPlayhead(long ms) {
        playhead = ms;
        postInvalidate();
    }

    private float msToX(long ms) {
        return strip.left + (strip.width() * ms / (float) duration);
    }

    private long xToMs(float x) {
        float f = (x - strip.left) / Math.max(1f, strip.width());
        return Math.round(Math.max(0f, Math.min(1f, f)) * duration);
    }

    @Override
    protected void onDraw(Canvas c) {
        float hw = 14f * d;
        strip.set(hw, 6f * d, getWidth() - hw, getHeight() - 6f * d);
        float r = 10f * d;
        clip.reset();
        clip.addRoundRect(strip, r, r, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        c.drawColor(0xFF1E1E2A);
        if (!thumbs.isEmpty()) {
            float w = strip.width() / thumbs.size();
            for (int i = 0; i < thumbs.size(); i++) {
                Bitmap b = thumbs.get(i);
                RectF dst = new RectF(strip.left + i * w, strip.top, strip.left + (i + 1) * w + 1, strip.bottom);
                c.drawBitmap(b, null, dst, paint);
            }
        }
        float sx = msToX(start), ex = msToX(end);
        c.drawRect(strip.left, strip.top, sx, strip.bottom, dim);
        c.drawRect(ex, strip.top, strip.right, strip.bottom, dim);
        c.restore();
        RectF sel = new RectF(sx, strip.top, ex, strip.bottom);
        c.drawRoundRect(sel, 6f * d, 6f * d, border);
        RectF l = new RectF(sx - hw / 2f, strip.top - 2f * d, sx + hw / 2f, strip.bottom + 2f * d);
        RectF rr = new RectF(ex - hw / 2f, strip.top - 2f * d, ex + hw / 2f, strip.bottom + 2f * d);
        c.drawRoundRect(l, 6f * d, 6f * d, handle);
        c.drawRoundRect(rr, 6f * d, 6f * d, handle);
        Paint grip = head;
        float gh = 14f * d, cy = getHeight() / 2f;
        c.drawLine(sx, cy - gh / 2, sx, cy + gh / 2, grip);
        c.drawLine(ex, cy - gh / 2, ex, cy + gh / 2, grip);
        if (playhead >= start && playhead <= end) {
            float px = msToX(playhead);
            c.drawLine(px, strip.top, px, strip.bottom, head);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                getParent().requestDisallowInterceptTouchEvent(true);
                float slop = 26f * d;
                float sx = msToX(start), ex = msToX(end);
                if (Math.abs(x - sx) <= slop && Math.abs(x - sx) <= Math.abs(x - ex)) mode = 1;
                else if (Math.abs(x - ex) <= slop) mode = 2;
                else if (x > sx && x < ex) mode = 3;
                else mode = 0;
                downX = x;
                downStart = start;
                downEnd = end;
                return mode != 0;
            }
            case MotionEvent.ACTION_MOVE: {
                if (mode == 0) return false;
                long delta = xToMs(strip.left + (x - downX)) - xToMs(strip.left);
                if (mode == 1) {
                    long ns = downStart + delta;
                    ns = Math.max(Math.max(0, downEnd - maxLen), Math.min(ns, downEnd - minLen));
                    start = ns;
                    end = downEnd;
                } else if (mode == 2) {
                    long ne = downEnd + delta;
                    ne = Math.min(Math.min(duration, downStart + maxLen), Math.max(ne, downStart + minLen));
                    end = ne;
                    start = downStart;
                } else {
                    long len = downEnd - downStart;
                    long ns = Math.max(0, Math.min(downStart + delta, duration - len));
                    start = ns;
                    end = ns + len;
                }
                invalidate();
                if (listener != null) listener.onRange(start, end, mode != 2, true, false);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (mode != 0 && listener != null) listener.onRange(start, end, mode != 2, true, true);
                mode = 0;
                return true;
        }
        return false;
    }
}
