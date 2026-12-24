package com.talksy.messenger.data;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.AlignmentSpan;
import android.text.style.BackgroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.LineBackgroundSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Разметка сообщений: заголовки, списки, цитаты, блоки кода, таблицы, формулы, жирный, курсив,
 * зачёркнутый и код в строке. Всё превращается в один Spannable для обычного TextView.
 * Таблицы рисуются рамкой из символов, поэтому широкие таблицы переносятся по строкам.
 */
public final class Markdown {
    private Markdown() {}

    private static final int FLAGS = Spannable.SPAN_EXCLUSIVE_EXCLUSIVE;
    private static final Pattern HEADING = Pattern.compile("^(#{1,3})\\s+(.+)$");
    private static final Pattern BULLET = Pattern.compile("^([\\s ]*)([-*•])\\s+(.+)$");
    private static final Pattern NUMBER = Pattern.compile("^([\\s ]*)(\\d{1,3})[.)]\\s+(.+)$");
    private static final Pattern TABLE_SEP = Pattern.compile("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$");
    private static final Pattern INLINE_MATH = Pattern.compile("\\$(?=\\S)([^$\\n]+?)(?<=\\S)\\$");
    private static final Pattern DETECT = Pattern.compile(
            "(^|\\n)\\s*(#{1,3}\\s|[-*•]\\s|\\d{1,3}[.)]\\s|>|```|\\||\\$\\$|\\\\\\[)"
                    + "|(?<![\\w*])\\*[^\\s*][^*\\n]*[^\\s*]\\*(?![\\w*])|\\*\\*[^\\n]+?\\*\\*|~~[^\\n]+?~~|`[^`\\n]+`|\\$(?=\\S)[^$\\n]+?(?<=\\S)\\$|\\\\\\(");

    private static float dp(float v) { return v * Resources.getSystem().getDisplayMetrics().density; }

    /** Вернёт стилизованный текст или null, если разметки в тексте нет. */
    public static CharSequence parse(String src, boolean outgoing) {
        if (src == null || src.isEmpty() || !DETECT.matcher(src).find()) return null;
        final int bar = outgoing ? 0xCCFFFFFF : 0xFF8F9BFF;
        final int tint = outgoing ? 0x33000000 : 0x26000000;

        String text = src.replace("⁠", "");
        String[] lines = text.split("\n", -1);
        SpannableStringBuilder out = new SpannableStringBuilder();
        int i = 0;
        boolean any = false;
        while (i < lines.length) {
            String line = lines[i];
            String tl = line.trim();
            int start = out.length();

            if (tl.startsWith("```")) {
                int j = i + 1;
                List<String> code = new ArrayList<>();
                while (j < lines.length && !lines[j].trim().startsWith("```")) { code.add(lines[j]); j++; }
                String body = join(code);
                if (body.isEmpty()) body = " ";
                out.append(body);
                out.setSpan(new TypefaceSpan("monospace"), start, out.length(), FLAGS);
                out.setSpan(new RelativeSizeSpan(0.9f), start, out.length(), FLAGS);
                end(out, start, new CodeBlock(tint));
                i = j + 1;
                any = true;
                newline(out, i < lines.length);
                continue;
            }

            if (tl.startsWith("$$") || tl.startsWith("\\[")) {
                String open = tl.startsWith("$$") ? "$$" : "\\[";
                String close = "$$".equals(open) ? "$$" : "\\]";
                StringBuilder tex = new StringBuilder();
                String rest = tl.substring(open.length());
                int j = i;
                boolean closed = false;
                while (true) {
                    int ci = rest.indexOf(close);
                    if (ci >= 0) { tex.append(rest, 0, ci); closed = true; break; }
                    tex.append(rest).append(' ');
                    j++;
                    if (j >= lines.length) break;
                    rest = lines[j].trim();
                }
                if (closed) {
                    CharSequence m = MathText.render(tex.toString());
                    out.append(m);
                    out.setSpan(new RelativeSizeSpan(1.3f), start, out.length(), FLAGS);
                    out.setSpan(new AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER), start, out.length(), FLAGS);
                    i = j + 1;
                    any = true;
                    newline(out, i < lines.length);
                    continue;
                }
            }

            if (tl.startsWith("|") && i + 1 < lines.length && TABLE_SEP.matcher(lines[i + 1]).matches()) {
                List<String[]> rows = new ArrayList<>();
                rows.add(cells(tl));
                int j = i + 2;
                while (j < lines.length && lines[j].trim().startsWith("|")) { rows.add(cells(lines[j].trim())); j++; }
                appendTable(out, rows);
                end(out, start, null);
                i = j;
                any = true;
                newline(out, i < lines.length);
                continue;
            }

            if (tl.startsWith(">")) {
                int j = i;
                List<String> q = new ArrayList<>();
                while (j < lines.length && lines[j].trim().startsWith(">")) {
                    String t = lines[j].trim().substring(1);
                    if (t.startsWith(" ")) t = t.substring(1);
                    q.add(t);
                    j++;
                }
                inline(out, join(q), outgoing);
                out.setSpan(new StyleSpan(Typeface.ITALIC), start, out.length(), FLAGS);
                end(out, start, new Quote(bar, tint));
                i = j;
                any = true;
                newline(out, i < lines.length);
                continue;
            }

            Matcher hm = HEADING.matcher(tl);
            if (hm.matches()) {
                int lvl = hm.group(1).length();
                inline(out, hm.group(2), outgoing);
                out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(), FLAGS);
                out.setSpan(new RelativeSizeSpan(lvl == 1 ? 1.3f : lvl == 2 ? 1.18f : 1.08f), start, out.length(), FLAGS);
                i++;
                any = true;
                newline(out, i < lines.length);
                continue;
            }

            Matcher bm = BULLET.matcher(line);
            Matcher nm = NUMBER.matcher(line);
            boolean isB = bm.matches(), isN = !isB && nm.matches();
            if (isB || isN) {
                Matcher m = isB ? bm : nm;
                int level = Math.min(3, level(m.group(1)));
                inline(out, m.group(3), outgoing);
                end(out, start, new Item(isB ? "•" : m.group(2) + ".", level));
                i++;
                any = true;
                newline(out, i < lines.length);
                continue;
            }

            // обычная строка
            if (tl.isEmpty()) {
                i++;
                newline(out, i < lines.length);
                continue;
            }
            inline(out, line, outgoing);
            i++;
            newline(out, i < lines.length);
        }
        if (!any && !hasInlineStyle(out)) return null;
        return out;
    }

    private static boolean hasInlineStyle(SpannableStringBuilder sb) {
        return sb.getSpans(0, sb.length(), Object.class).length > 0;
    }

    private static void newline(SpannableStringBuilder out, boolean more) {
        if (more) out.append('\n');
    }

    /** Применяет стиль абзаца ко всему блоку. */
    private static void end(SpannableStringBuilder out, int start, Object paragraphSpan) {
        if (paragraphSpan == null || out.length() <= start) return;
        out.setSpan(paragraphSpan, start, out.length(), FLAGS);
    }

    private static int level(String indent) {
        int n = 0;
        for (int k = 0; k < indent.length(); k++) {
            char c = indent.charAt(k);
            if (c == ' ' || c == '\t') n += 2;
            else n++;
        }
        return n / 2;
    }

    private static String join(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < l.size(); k++) { if (k > 0) sb.append('\n'); sb.append(l.get(k)); }
        return sb.toString();
    }

    private static String[] cells(String row) {
        String r = row.trim();
        if (r.startsWith("|")) r = r.substring(1);
        if (r.endsWith("|")) r = r.substring(0, r.length() - 1);
        String[] p = r.split("\\|", -1);
        for (int k = 0; k < p.length; k++) {
            p[k] = p[k].trim().replace("**", "").replace("~~", "").replace("`", "");
        }
        return p;
    }

    private static void appendTable(SpannableStringBuilder out, List<String[]> rows) {
        int cols = 0;
        for (String[] r : rows) cols = Math.max(cols, r.length);
        int[] w = new int[cols];
        for (String[] r : rows) for (int c = 0; c < r.length; c++) w[c] = Math.max(w[c], r[c].length());
        for (int c = 0; c < cols; c++) w[c] = Math.max(w[c], 1);
        int start = out.length();
        out.append(rule('┌', '┬', '┐', w)).append('\n');
        for (int r = 0; r < rows.size(); r++) {
            StringBuilder sb = new StringBuilder("│");
            for (int c = 0; c < cols; c++) {
                String t = c < rows.get(r).length ? rows.get(r)[c] : "";
                int pad = w[c] - t.length();
                int left = pad / 2;
                sb.append(' ');
                for (int k = 0; k < left; k++) sb.append(' ');
                sb.append(t);
                for (int k = 0; k < pad - left; k++) sb.append(' ');
                sb.append(" │");
            }
            out.append(sb).append('\n');
            if (r == 0) out.append(rule('├', '┼', '┤', w)).append('\n');
        }
        out.append(rule('└', '┴', '┘', w));
        out.setSpan(new TypefaceSpan("monospace"), start, out.length(), FLAGS);
        out.setSpan(new RelativeSizeSpan(0.82f), start, out.length(), FLAGS);
        // первая строка (заголовок таблицы) жирная
        int firstEnd = out.toString().indexOf('\n', start);
        int hs = out.toString().indexOf('\n', firstEnd + 1);
        if (hs > 0) {
            int he = out.toString().indexOf('\n', hs + 1);
            if (he > hs) out.setSpan(new StyleSpan(Typeface.BOLD), hs + 1, he, FLAGS);
        }
    }

    private static String rule(char l, char m, char r, int[] w) {
        StringBuilder sb = new StringBuilder().append(l);
        for (int c = 0; c < w.length; c++) {
            for (int k = 0; k < w[c] + 2; k++) sb.append('─');
            sb.append(c == w.length - 1 ? r : m);
        }
        return sb.toString();
    }

    /** Разметка внутри строки. */
    private static void inline(SpannableStringBuilder out, String s, boolean outgoing) {
        int n = s.length();
        int i = 0;
        while (i < n) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < n && s.charAt(i + 1) == '(') {
                int e = s.indexOf("\\)", i + 2);
                if (e > 0) { out.append(MathText.render(s.substring(i + 2, e))); i = e + 2; continue; }
            }
            if (c == '$') {
                Matcher m = INLINE_MATH.matcher(s);
                if (m.find(i) && m.start() == i) {
                    out.append(MathText.render(m.group(1)));
                    i = m.end();
                    continue;
                }
            }
            if (c == '`') {
                int e = s.indexOf('`', i + 1);
                if (e > i + 1) {
                    int st = out.length();
                    out.append(s, i + 1, e);
                    out.setSpan(new TypefaceSpan("monospace"), st, out.length(), FLAGS);
                    out.setSpan(new BackgroundColorSpan(outgoing ? 0x33000000 : 0x2E000000), st, out.length(), FLAGS);
                    i = e + 1;
                    continue;
                }
            }
            if (s.startsWith("**", i)) {
                int e = s.indexOf("**", i + 2);
                if (e > i + 2) {
                    int st = out.length();
                    inline(out, s.substring(i + 2, e), outgoing);
                    out.setSpan(new StyleSpan(Typeface.BOLD), st, out.length(), FLAGS);
                    i = e + 2;
                    continue;
                }
            }
            if (s.startsWith("~~", i)) {
                int e = s.indexOf("~~", i + 2);
                if (e > i + 2) {
                    int st = out.length();
                    inline(out, s.substring(i + 2, e), outgoing);
                    out.setSpan(new StrikethroughSpan(), st, out.length(), FLAGS);
                    i = e + 2;
                    continue;
                }
            }
            if (c == '*' && i + 1 < n && !Character.isWhitespace(s.charAt(i + 1)) && s.charAt(i + 1) != '*') {
                int e = s.indexOf('*', i + 1);
                if (e > i + 1 && !Character.isWhitespace(s.charAt(e - 1)) && (e + 1 >= n || s.charAt(e + 1) != '*')) {
                    int st = out.length();
                    inline(out, s.substring(i + 1, e), outgoing);
                    out.setSpan(new StyleSpan(Typeface.ITALIC), st, out.length(), FLAGS);
                    i = e + 1;
                    continue;
                }
            }
            out.append(c);
            i++;
        }
    }

    // ---- стили абзацев ----

    private static final class CodeBlock implements LeadingMarginSpan, LineBackgroundSpan {
        private final int tint;
        CodeBlock(int tint) { this.tint = tint; }
        @Override public int getLeadingMargin(boolean first) { return (int) dp(8); }
        @Override public void drawLeadingMargin(Canvas c, Paint p, int x, int dir, int top, int baseline, int bottom,
                                                CharSequence text, int start, int end, boolean first, Layout layout) {}
        @Override public void drawBackground(Canvas c, Paint p, int left, int right, int top, int baseline, int bottom,
                                             CharSequence text, int start, int end, int lnum) {
            int old = p.getColor();
            p.setColor(tint);
            c.drawRect(left, top, right, bottom, p);
            p.setColor(old);
        }
    }

    private static final class Quote implements LeadingMarginSpan, LineBackgroundSpan {
        private final int bar, tint;
        Quote(int bar, int tint) { this.bar = bar; this.tint = tint; }
        @Override public int getLeadingMargin(boolean first) { return (int) dp(14); }
        @Override public void drawLeadingMargin(Canvas c, Paint p, int x, int dir, int top, int baseline, int bottom,
                                                CharSequence text, int start, int end, boolean first, Layout layout) {
            int old = p.getColor();
            Paint.Style os = p.getStyle();
            p.setStyle(Paint.Style.FILL);
            p.setColor(bar);
            float w = dp(3);
            float x0 = dir > 0 ? x + dp(2) : x - dp(2) - w;
            c.drawRect(x0, top, x0 + w, bottom, p);
            p.setColor(old);
            p.setStyle(os);
        }
        @Override public void drawBackground(Canvas c, Paint p, int left, int right, int top, int baseline, int bottom,
                                             CharSequence text, int start, int end, int lnum) {
            int old = p.getColor();
            p.setColor(tint);
            c.drawRect(left, top, right, bottom, p);
            p.setColor(old);
        }
    }

    private static final class Item implements LeadingMarginSpan {
        private final String marker;
        private final int level;
        Item(String marker, int level) { this.marker = marker; this.level = level; }
        private float indent() { return dp(4) + level * dp(16); }
        @Override public int getLeadingMargin(boolean first) { return (int) (indent() + dp(22)); }
        @Override public void drawLeadingMargin(Canvas c, Paint p, int x, int dir, int top, int baseline, int bottom,
                                                CharSequence text, int start, int end, boolean first, Layout layout) {
            if (!first) return;
            float w = p.measureText(marker);
            float px = dir > 0 ? x + indent() + dp(18) - w : x - indent() - dp(18);
            c.drawText(marker, px, baseline, p);
        }
    }
}
