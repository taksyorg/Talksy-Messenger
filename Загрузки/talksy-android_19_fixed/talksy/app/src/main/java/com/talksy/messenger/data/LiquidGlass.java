package com.talksy.messenger.data;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.BlurMaskFilter;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.View;

public class LiquidGlass {

    private LiquidGlass() {}

    public static boolean isEnabled(Context ctx) {
        return new Prefs(ctx).getBool(Prefs.KEY_LIQUID_GLASS_ENABLED, true);
    }

    public static void setEnabled(Context ctx, boolean enabled) {
        new Prefs(ctx).putBool(Prefs.KEY_LIQUID_GLASS_ENABLED, enabled);
    }

    private static float dp(Context ctx, float v) {
        return v * ctx.getResources().getDisplayMetrics().density;
    }

    /** Радиусы по углам в порядке TL, TR, BR, BL (на все углы по 2 значения). */
    private static float[] radii(float tl, float tr, float br, float bl) {
        return new float[]{tl, tl, tr, tr, br, br, bl, bl};
    }

    private static int lighten(int c, float f) {
        return androidx.core.graphics.ColorUtils.blendARGB(c, Color.WHITE, f);
    }

    /**
     * «Стекло» v2: поверхность непрозрачная (под текстом никогда не просвечивают обои), объём даёт мягкий
     * вертикальный градиент, светлая кромка и тень. Читаемость текста гарантируется цветом, а не прозрачностью.
     */
    public static GradientDrawable buildSurface(Context ctx, Integer tintColor, float cornerDp, boolean dark) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(dp(ctx, cornerDp));
        int base = tintColor != null ? tintColor : androidx.core.content.ContextCompat.getColor(ctx, com.talksy.messenger.R.color.bg3);
        gd.setColors(new int[]{lighten(base, dark ? 0.07f : 0.45f), base});
        gd.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
        gd.setStroke((int) dp(ctx, 1f), dark ? Color.argb(46, 255, 255, 255) : Color.argb(36, 0, 0, 0));
        return gd;
    }

    /** Верхняя панель: сплошная, с большими скруглениями снизу. cornerDp = 0 — радиус по умолчанию. */
    public static void applyPanel(View v, float cornerDp) {
        if (v == null || !isEnabled(v.getContext())) return;
        Context c = v.getContext();
        boolean dark = isNightMode(c);
        float r = dp(c, cornerDp > 0 ? cornerDp : 24f);
        GradientDrawable gd = buildSurface(c, androidx.core.content.ContextCompat.getColor(c, com.talksy.messenger.R.color.bg2), 0f, dark);
        gd.setCornerRadii(radii(0, 0, r, r));
        v.setBackground(gd);
        v.setElevation(dp(c, 4f));
    }

    /**
     * Шапка чата «как в вебе»: НЕ сплошная плашка, а три отдельные плавающие стеклянные капсулы —
     * круглая кнопка «назад», по центру капсула с именем и статусом, и отдельная круглая аватарка
     * (плюс доп. кнопки справа от неё, если есть). Сама строка-контейнер остаётся прозрачной.
     */
    public static void applyChatHeader(View row, View back, View who, View avatarRing) {
        Context c = row != null ? row.getContext() : (back != null ? back.getContext() : who.getContext());
        if (row != null) row.setBackgroundColor(Color.TRANSPARENT);
        applyGlassCircle(back);
        applyGlassPill(who, 23f);
        applyGlassCircle(avatarRing);
    }

    // v2 стекла: раньше заливка была слишком слабой (0x6B/0x94 альфа) — на тёмных обоях это читалось
    // как "просто прозрачное и тусклое". Подняли непрозрачность заливки, добавили верхний "глянцевый"
    // блик (как на iOS — свет сверху, плавно гаснущий к середине) и более чёткую светлую кромку.
    private static int glassFill(Context c) {
        return isNightMode(c) ? Color.argb(0x8C, 0x6E, 0x6E, 0x78) : Color.argb(0xB0, 0xFF, 0xFF, 0xFF);
    }

    private static int glassStroke(Context c) {
        return isNightMode(c) ? Color.argb(66, 255, 255, 255) : Color.argb(46, 0, 0, 0);
    }

    private static int glassSheen(Context c) {
        return isNightMode(c) ? Color.argb(80, 255, 255, 255) : Color.argb(130, 255, 255, 255);
    }

    private static int glassRipple(Context c) {
        return isNightMode(c) ? Color.argb(60, 255, 255, 255) : Color.argb(40, 0, 0, 0);
    }

    /**
     * Публичная версия {@link #buildGlass} — та же заливка+кромка+блик, но для мест, которые сами
     * управляют тем, когда её накладывать (например, нижний островок навигации, у которого своя
     * логика видимости и который не должен зависеть от тумблера Liquid Glass).
     */
    public static Drawable buildGlassSurface(Context c, float cornerDp) {
        return buildGlass(c, false, cornerDp);
    }

    /** Заливка + светлая кромка + глянцевый блик сверху — общая "начинка" для круга и капсулы. */
    private static Drawable buildGlass(Context c, boolean oval, float cornerDp) {
        GradientDrawable fill = new GradientDrawable();
        fill.setShape(oval ? GradientDrawable.OVAL : GradientDrawable.RECTANGLE);
        if (!oval) fill.setCornerRadius(dp(c, cornerDp));
        fill.setColor(glassFill(c));
        fill.setStroke((int) dp(c, 1f), glassStroke(c));

        GradientDrawable sheen = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{glassSheen(c), Color.TRANSPARENT, Color.TRANSPARENT});
        sheen.setShape(oval ? GradientDrawable.OVAL : GradientDrawable.RECTANGLE);
        if (!oval) sheen.setCornerRadius(dp(c, cornerDp));

        return new LayerDrawable(new Drawable[]{fill, sheen});
    }

    /** Круглая «стеклянная» кнопка — как .gl.cbtn в вебе (назад, аватарка, скрепка, микрофон в покое). */
    public static void applyGlassCircle(View v) {
        applyGlassCircle(v, false);
    }

    /** То же самое, но с {@code force=true} рисуется всегда, независимо от тумблера Liquid Glass. */
    public static void applyGlassCircle(View v, boolean force) {
        if (v == null || (!force && !isEnabled(v.getContext()))) return;
        Context c = v.getContext();
        v.setBackground(wrapRipple(buildGlass(c, true, 0f), glassRipple(c)));
        v.setElevation(dp(c, 2.5f));
    }

    /** Стеклянная капсула — как .gl.who / .gl.pill в вебе (имя+статус, поле ввода). Подчиняется тумблеру Liquid Glass. */
    public static void applyGlassPill(View v, float cornerDp) {
        applyGlassPill(v, cornerDp, false);
    }

    /**
     * То же самое, но с {@code force=true} рисуется ВСЕГДА, независимо от тумблера Liquid Glass —
     * используется для капсулы «имя + статус» в шапке чата, которая должна выглядеть как на
     * референсе в любом случае, а не только когда у пользователя включено «стекло».
     */
    public static void applyGlassPill(View v, float cornerDp, boolean force) {
        if (v == null || (!force && !isEnabled(v.getContext()))) return;
        Context c = v.getContext();
        v.setBackground(buildGlass(c, false, cornerDp));
        v.setElevation(dp(c, 2.5f));
    }

    /** Сплошной акцентный круг — как .send в вебе (отправка, лок-отправка при записи). */
    public static void applySolidAccentCircle(View v) {
        if (v == null || !isEnabled(v.getContext())) return;
        Context c = v.getContext();
        int accent = androidx.core.content.ContextCompat.getColor(c, com.talksy.messenger.R.color.accent);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(accent);
        v.setBackground(wrapRipple(g, Color.argb(70, 255, 255, 255)));
        v.setElevation(dp(c, 2.5f));
    }

    /**
     * Композер чата «как в вебе»: скрепка и микрофон — стеклянные круги, поле ввода — стеклянная капсула,
     * кнопка отправки/лок-отправки — сплошной акцентный круг (без градиента, как в iOS-скине веба).
     */
    public static void applyComposer(View attach, View inputPill, View mic, View send, View lockSend) {
        applyGlassCircle(attach);
        applyGlassPill(inputPill, 23f);
        applyGlassCircle(mic);
        applySolidAccentCircle(send);
        applySolidAccentCircle(lockSend);
    }

    private static Drawable wrapRipple(Drawable base, int rippleColor) {
        if (Build.VERSION.SDK_INT >= 21) {
            return new RippleDrawable(ColorStateList.valueOf(rippleColor), base, null);
        }
        return base;
    }

    /**
     * Пузырь сообщения: крупные скругления (24dp), «хвостик» 8dp со стороны автора, сплошная заливка.
     * Своё — градиент акцентного цвета с белым текстом, чужое — сплошная поверхность темы с основным цветом текста.
     */
    public static void applyBubble(View v, Integer tintColor, boolean outgoing) {
        if (v == null || !isEnabled(v.getContext())) return;
        Context c = v.getContext();
        boolean dark = isNightMode(c);
        float r = dp(c, BubbleRadius.VALUES[BubbleRadius.currentIndex(c)]), t = dp(c, 8f);
        GradientDrawable gd;
        if (outgoing) {
            int a1 = tintColor != null ? tintColor : androidx.core.content.ContextCompat.getColor(c, com.talksy.messenger.R.color.accent);
            int a2 = androidx.core.graphics.ColorUtils.blendARGB(a1, androidx.core.content.ContextCompat.getColor(c, com.talksy.messenger.R.color.accent2), 0.6f);
            gd = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{lighten(a1, 0.06f), a2});
            gd.setCornerRadii(radii(r, r, t, r));
        } else {
            int base = androidx.core.content.ContextCompat.getColor(c, com.talksy.messenger.R.color.s2);
            gd = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{lighten(base, dark ? 0.05f : 0.35f), base});
            gd.setCornerRadii(radii(r, r, r, t));
            gd.setStroke((int) dp(c, 1f), dark ? Color.argb(40, 255, 255, 255) : Color.argb(30, 0, 0, 0));
        }
        v.setBackground(gd);
        v.setElevation(dp(c, 1.5f));
        if (v instanceof android.widget.TextView) {
            android.widget.TextView tv = (android.widget.TextView) v;
            tv.setTextColor(outgoing ? Color.WHITE : androidx.core.content.ContextCompat.getColor(c, com.talksy.messenger.R.color.text1));
        }
    }

    /** Поле ввода: парящая сплошная капсула с отступами от краёв, чтобы под ней виднелись обои. */
    public static void applyInputCapsule(View v) {
        if (v == null || !isEnabled(v.getContext())) return;
        Context c = v.getContext();
        boolean dark = isNightMode(c);
        v.setBackground(buildSurface(c, androidx.core.content.ContextCompat.getColor(c, com.talksy.messenger.R.color.bg2), 30f, dark));
        v.setElevation(dp(c, 6f));
        if (!"glass_inset".equals(v.getTag(com.talksy.messenger.R.id.glass_inset_tag)) && v.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams) {
            android.view.ViewGroup.MarginLayoutParams lp = (android.view.ViewGroup.MarginLayoutParams) v.getLayoutParams();
            int m = (int) dp(c, 8f);
            lp.setMargins(m, lp.topMargin, m, m);
            v.setLayoutParams(lp);
            v.setTag(com.talksy.messenger.R.id.glass_inset_tag, "glass_inset");
        }
        if (v instanceof android.view.ViewGroup) ((android.view.ViewGroup) v).setClipToPadding(false);
    }

    private static boolean isNightMode(Context ctx) {
        int mode = ctx.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return mode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    public static void blur(View v, float radiusDp) {
        if (v == null) return;
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                float r = dp(v.getContext(), radiusDp);
                v.setRenderEffect(RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP));
            } catch (Throwable ignored) {

            }
        }
    }

    public static void clearBlur(View v) {
        if (v != null && Build.VERSION.SDK_INT >= 31) {
            try { v.setRenderEffect(null); } catch (Throwable ignored) {}
        }
    }

    /**
     * Шапка чата лежит поверх ленты сообщений, а не над ней: список занимает весь экран и
     * скроллится под капсулами. Чтобы первое сообщение не пряталось под шапкой, верхний отступ
     * списка всегда равен её реальной высоте (она меняется, когда появляется закреплённое сообщение).
     */
    public static void bindHeaderInset(final View header, final View list) {
        if (header == null || list == null) return;
        final int gap = Math.round(6 * header.getResources().getDisplayMetrics().density);
        header.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int top = (b - t) + gap;
            if (list.getPaddingTop() == top) return;
            list.setPadding(list.getPaddingLeft(), top, list.getPaddingRight(), list.getPaddingBottom());
        });
    }
}
