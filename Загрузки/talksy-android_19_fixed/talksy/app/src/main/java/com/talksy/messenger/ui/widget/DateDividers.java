package com.talksy.messenger.ui.widget;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.format.DateFormat;
import android.view.View;

import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.talksy.messenger.R;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Разделители по дням в списке сообщений: «Сегодня», «Вчера», «1 сентября», «1 сентября 2025».
 * Рисуются декоратором, поэтому адаптеры чатов не меняются: нужно лишь сказать, какое время у позиции.
 */
public class DateDividers extends RecyclerView.ItemDecoration {

    public interface TimeAt { long timeAt(int position); }

    private final Context ctx;
    private final TimeAt times;
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tx = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int height, padX, padY;
    private final float density;
    private long lastScrollMs;
    private boolean listening;

    public DateDividers(Context ctx, TimeAt times) {
        this.ctx = ctx;
        this.times = times;
        density = ctx.getResources().getDisplayMetrics().density;
        height = (int) (44 * density);
        padX = (int) (16 * density);
        padY = (int) (6 * density);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(density);
        line.setStrokeWidth(density);
        tx.setColor(0xFFFFFFFF);
        tx.setTextSize(12.5f * ctx.getResources().getDisplayMetrics().scaledDensity);
        tx.setTextAlign(Paint.Align.CENTER);
        tx.setFakeBoldText(true);
        tx.setLetterSpacing(0.03f);
    }

    /** Рисует «таблетку» даты с градиентом, обводкой и тонкими линиями по бокам. alpha 0..1, scale 0..1+. */
    private void drawPill(Canvas c, float cx, float cy, String s, float alpha, float scale, boolean withLines, int parentW) {
        if (alpha <= 0.01f) return;
        float w = tx.measureText(s) + padX * 2;
        float h = tx.getTextSize() + padY * 2;
        c.save();
        c.scale(scale, scale, cx, cy);
        int a = (int) (255 * Math.min(1f, alpha));
        if (withLines) {
            float gap = 10 * density, edge = 16 * density;
            line.setShader(new LinearGradient(edge, 0, cx - w / 2 - gap, 0, 0x00808890, 0x66808890, Shader.TileMode.CLAMP));
            line.setAlpha(a);
            c.drawLine(edge, cy, cx - w / 2 - gap, cy, line);
            line.setShader(new LinearGradient(cx + w / 2 + gap, 0, parentW - edge, 0, 0x66808890, 0x00808890, Shader.TileMode.CLAMP));
            line.setAlpha(a);
            c.drawLine(cx + w / 2 + gap, cy, parentW - edge, cy, line);
        }
        rect.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2);
        int c1 = ContextCompat.getColor(ctx, R.color.accent), c2 = ContextCompat.getColor(ctx, R.color.accent2);
        bg.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom, (c1 & 0x00FFFFFF) | 0xCC000000, (c2 & 0x00FFFFFF) | 0xCC000000, Shader.TileMode.CLAMP));
        bg.setAlpha(a);
        c.drawRoundRect(rect, h / 2, h / 2, bg);
        border.setColor(0x55FFFFFF);
        border.setAlpha((int) (0x55 * Math.min(1f, alpha)));
        c.drawRoundRect(rect, h / 2, h / 2, border);
        tx.setAlpha(a);
        Paint.FontMetrics fm = tx.getFontMetrics();
        c.drawText(s, cx, rect.centerY() - (fm.ascent + fm.descent) / 2f, tx);
        c.restore();
    }

    public static boolean sameDay(long a, long b) {
        Calendar x = Calendar.getInstance(), y = Calendar.getInstance();
        x.setTimeInMillis(a);
        y.setTimeInMillis(b);
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR);
    }

    public static String label(Context c, long ts) {
        long now = System.currentTimeMillis();
        if (sameDay(ts, now)) return c.getString(R.string.date_today);
        if (sameDay(ts, now - 24L * 3600 * 1000)) return c.getString(R.string.date_yesterday);
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance();
        a.setTimeInMillis(ts);
        boolean sameYear = a.get(Calendar.YEAR) == b.get(Calendar.YEAR);
        String pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), sameYear ? "dMMMM" : "dMMMMyyyy");
        return new SimpleDateFormat(pattern, Locale.getDefault()).format(new Date(ts));
    }

    private boolean needsDivider(int pos) {
        if (pos < 0) return false;
        long t = times.timeAt(pos);
        if (t <= 0) return false;
        if (pos == 0) return true;
        long p = times.timeAt(pos - 1);
        return p <= 0 || !sameDay(t, p);
    }

    @Override
    public void getItemOffsets(Rect out, View view, RecyclerView parent, RecyclerView.State state) {
        int pos = parent.getChildAdapterPosition(view);
        if (needsDivider(pos)) out.top = height;
    }

    @Override
    public void onDraw(Canvas c, RecyclerView parent, RecyclerView.State state) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View v = parent.getChildAt(i);
            int pos = parent.getChildAdapterPosition(v);
            if (!needsDivider(pos)) continue;
            String s = label(ctx, times.timeAt(pos));
            float cx = parent.getWidth() / 2f;
            float cy = parent.getLayoutManager().getDecoratedTop(v) + v.getTranslationY() + height / 2f;
            float a = v.getAlpha();
            // пружинистое появление: растёт вместе с проявлением сообщения
            drawPill(c, cx, cy, s, a, 0.82f + 0.18f * a, true, parent.getWidth());
        }
    }

    /** Плавающая дата сверху: показывается при прокрутке и плавно гаснет. */
    @Override
    public void onDrawOver(Canvas c, RecyclerView parent, RecyclerView.State state) {
        if (!listening) {
            listening = true;
            parent.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override public void onScrolled(RecyclerView rv, int dx, int dy) { if (dy != 0) { lastScrollMs = System.currentTimeMillis(); rv.invalidate(); } }
            });
        }
        long idle = System.currentTimeMillis() - lastScrollMs;
        if (lastScrollMs == 0 || idle > 1500 || parent.getChildCount() == 0) return;
        float alpha = idle < 900 ? 1f : 1f - (idle - 900) / 600f;
        View first = parent.getChildAt(0);
        int pos = parent.getChildAdapterPosition(first);
        if (pos < 0) return;
        // если собственный разделитель этого дня ещё виден вверху, плавающий не нужен
        int top = parent.getLayoutManager().getDecoratedTop(first);
        if (needsDivider(pos) && top > -height / 2) return;
        long t = times.timeAt(pos);
        if (t <= 0) return;
        drawPill(c, parent.getWidth() / 2f, 8 * density + (tx.getTextSize() + padY * 2) / 2f, label(ctx, t), alpha, 1f, false, parent.getWidth());
        parent.postInvalidateOnAnimation();
    }

    /** Та же «таблетка» как обычный View (для экранов без RecyclerView, например «Уведомления»). */
    public static android.widget.TextView chip(Context c, String text) {
        android.widget.TextView t = new android.widget.TextView(c);
        t.setText(text);
        t.setTextSize(12.5f);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(android.view.Gravity.CENTER);
        float d = c.getResources().getDisplayMetrics().density;
        t.setPadding((int) (16 * d), (int) (6 * d), (int) (16 * d), (int) (6 * d));
        int c1 = ContextCompat.getColor(c, R.color.accent), c2 = ContextCompat.getColor(c, R.color.accent2);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{(c1 & 0x00FFFFFF) | 0xCC000000, (c2 & 0x00FFFFFF) | 0xCC000000});
        g.setCornerRadius(100 * d);
        g.setStroke((int) Math.max(1, d), 0x55FFFFFF);
        t.setBackground(g);
        t.setElevation(3 * d);
        return t;
    }
}
