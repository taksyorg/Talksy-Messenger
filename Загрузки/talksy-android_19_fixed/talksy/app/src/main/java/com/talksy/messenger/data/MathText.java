package com.talksy.messenger.data;

import android.graphics.Typeface;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.SubscriptSpan;
import android.text.style.SuperscriptSpan;
import android.text.style.TypefaceSpan;

import java.util.HashMap;
import java.util.Map;

/**
 * Лёгкий рендер формул LaTeX в Spannable: степени, индексы, дроби, корни, греческие буквы
 * и популярные символы. Это не полный LaTeX: матрицы, окружения и сложная вёрстка не поддерживаются,
 * такие команды выводятся как обычный текст.
 */
public final class MathText {
    private MathText() {}

    private static final Map<String, String> SYM = new HashMap<>();
    static {
        String[][] t = {
            {"alpha", "α"}, {"beta", "β"}, {"gamma", "γ"}, {"delta", "δ"}, {"epsilon", "ε"}, {"varepsilon", "ε"},
            {"zeta", "ζ"}, {"eta", "η"}, {"theta", "θ"}, {"vartheta", "ϑ"}, {"iota", "ι"}, {"kappa", "κ"},
            {"lambda", "λ"}, {"mu", "μ"}, {"nu", "ν"}, {"xi", "ξ"}, {"pi", "π"}, {"rho", "ρ"}, {"sigma", "σ"},
            {"tau", "τ"}, {"upsilon", "υ"}, {"phi", "φ"}, {"varphi", "φ"}, {"chi", "χ"}, {"psi", "ψ"}, {"omega", "ω"},
            {"Gamma", "Γ"}, {"Delta", "Δ"}, {"Theta", "Θ"}, {"Lambda", "Λ"}, {"Xi", "Ξ"}, {"Pi", "Π"},
            {"Sigma", "Σ"}, {"Phi", "Φ"}, {"Psi", "Ψ"}, {"Omega", "Ω"},
            {"cdot", "·"}, {"times", "×"}, {"div", "÷"}, {"pm", "±"}, {"mp", "∓"}, {"ast", "∗"}, {"circ", "∘"},
            {"le", "≤"}, {"leq", "≤"}, {"ge", "≥"}, {"geq", "≥"}, {"ne", "≠"}, {"neq", "≠"}, {"approx", "≈"},
            {"equiv", "≡"}, {"sim", "∼"}, {"propto", "∝"}, {"ll", "≪"}, {"gg", "≫"},
            {"infty", "∞"}, {"partial", "∂"}, {"nabla", "∇"}, {"sum", "∑"}, {"prod", "∏"}, {"int", "∫"},
            {"oint", "∮"}, {"to", "→"}, {"rightarrow", "→"}, {"leftarrow", "←"}, {"leftrightarrow", "↔"},
            {"Rightarrow", "⇒"}, {"Leftarrow", "⇐"}, {"Leftrightarrow", "⇔"}, {"implies", "⇒"}, {"iff", "⇔"},
            {"in", "∈"}, {"notin", "∉"}, {"subset", "⊂"}, {"subseteq", "⊆"}, {"supset", "⊃"}, {"cup", "∪"},
            {"cap", "∩"}, {"emptyset", "∅"}, {"forall", "∀"}, {"exists", "∃"}, {"neg", "¬"}, {"land", "∧"},
            {"lor", "∨"}, {"angle", "∠"}, {"perp", "⊥"}, {"parallel", "∥"}, {"degree", "°"}, {"ldots", "…"},
            {"dots", "…"}, {"cdots", "⋯"}, {"prime", "′"}, {"hbar", "ℏ"}, {"ell", "ℓ"}, {"Re", "ℜ"}, {"Im", "ℑ"},
            {"mathbb{R}", "ℝ"}, {"langle", "⟨"}, {"rangle", "⟩"}, {"lfloor", "⌊"}, {"rfloor", "⌋"},
            {"lceil", "⌈"}, {"rceil", "⌉"}, {"quad", "  "}, {"qquad", "    "}
        };
        for (String[] p : t) SYM.put(p[0], p[1]);
    }

    private static final String[] FUNCS = {"sin", "cos", "tan", "cot", "sec", "csc", "log", "ln", "lg", "exp",
            "lim", "max", "min", "sup", "inf", "det", "gcd", "arcsin", "arccos", "arctan", "sinh", "cosh", "tanh", "mod"};

    private static final class Cur {
        final String s;
        int i;
        Cur(String s) { this.s = s; }
        boolean more() { return i < s.length(); }
        char peek() { return s.charAt(i); }
    }

    /** Формула в стилизованный текст. */
    public static CharSequence render(String tex) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        Cur c = new Cur(tex == null ? "" : tex.trim());
        try {
            parse(c, out, false, 0);
        } catch (RuntimeException e) {
            return tex;
        }
        out.setSpan(new TypefaceSpan("serif"), 0, out.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return out;
    }

    private static void parse(Cur c, SpannableStringBuilder out, boolean upright, int depth) {
        if (depth > 12) { out.append(c.s.substring(c.i)); c.i = c.s.length(); return; }
        while (c.more()) {
            char ch = c.peek();
            if (ch == '}') return;
            c.i++;
            switch (ch) {
                case '{': {
                    parse(c, out, upright, depth + 1);
                    if (c.more() && c.peek() == '}') c.i++;
                    break;
                }
                case '^': script(c, out, true, upright, depth); break;
                case '_': script(c, out, false, upright, depth); break;
                case '\\': command(c, out, upright, depth); break;
                case '~': out.append(' '); break;
                case '&': out.append("  "); break;
                case '-': out.append('−'); break;
                default: {
                    int st = out.length();
                    out.append(ch);
                    if (!upright && Character.isLetter(ch)) {
                        out.setSpan(new StyleSpan(Typeface.ITALIC), st, out.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
            }
        }
    }

    private static void script(Cur c, SpannableStringBuilder out, boolean sup, boolean upright, int depth) {
        int st = out.length();
        operand(c, out, upright, depth);
        int en = out.length();
        if (en <= st) return;
        out.setSpan(new RelativeSizeSpan(0.72f), st, en, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (sup) out.setSpan(new SuperscriptSpan(), st, en, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        else out.setSpan(new SubscriptSpan(), st, en, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    /** Один аргумент: группа в фигурных скобках, команда или один символ. */
    private static void operand(Cur c, SpannableStringBuilder out, boolean upright, int depth) {
        if (!c.more()) return;
        char ch = c.peek();
        if (ch == '{') {
            c.i++;
            parse(c, out, upright, depth + 1);
            if (c.more() && c.peek() == '}') c.i++;
        } else if (ch == '\\') {
            c.i++;
            command(c, out, upright, depth);
        } else {
            c.i++;
            int st = out.length();
            out.append(ch == '-' ? '−' : ch);
            if (!upright && Character.isLetter(ch)) {
                out.setSpan(new StyleSpan(Typeface.ITALIC), st, out.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }

    private static void command(Cur c, SpannableStringBuilder out, boolean upright, int depth) {
        if (!c.more()) { out.append('\\'); return; }
        char f = c.peek();
        if (!Character.isLetter(f)) {
            c.i++;
            if (f == ',' || f == ';' || f == ':' || f == ' ') out.append(' ');
            else if (f == '!') { /* узкий отрицательный пробел: пропускаем */ }
            else out.append(f);
            return;
        }
        int st = c.i;
        while (c.more() && Character.isLetter(c.peek())) c.i++;
        String name = c.s.substring(st, c.i);

        switch (name) {
            case "frac": case "dfrac": case "tfrac": {
                fraction(c, out, upright, depth);
                return;
            }
            case "sqrt": {
                String idx = null;
                if (c.more() && c.peek() == '[') {
                    int e = c.s.indexOf(']', c.i);
                    if (e > 0) { idx = c.s.substring(c.i + 1, e); c.i = e + 1; }
                }
                if (idx != null) {
                    int s0 = out.length();
                    out.append(idx);
                    out.setSpan(new RelativeSizeSpan(0.6f), s0, out.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new SuperscriptSpan(), s0, out.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                out.append('√');
                SpannableStringBuilder inner = new SpannableStringBuilder();
                operand(c, inner, upright, depth + 1);
                boolean wrap = inner.length() > 1;
                if (wrap) out.append('(');
                out.append(inner);
                if (wrap) out.append(')');
                return;
            }
            case "text": case "mathrm": case "operatorname": case "textrm": case "mbox": {
                operand(c, out, true, depth + 1);
                return;
            }
            case "mathbf": case "textbf": case "boldsymbol": {
                int s0 = out.length();
                operand(c, out, true, depth + 1);
                out.setSpan(new StyleSpan(Typeface.BOLD), s0, out.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                return;
            }
            case "mathit": case "textit": {
                operand(c, out, false, depth + 1);
                return;
            }
            case "mathbb": {
                int s0 = out.length();
                operand(c, out, true, depth + 1);
                String t = out.subSequence(s0, out.length()).toString();
                String r = "R".equals(t) ? "ℝ" : "N".equals(t) ? "ℕ" : "Z".equals(t) ? "ℤ" : "Q".equals(t) ? "ℚ" : "C".equals(t) ? "ℂ" : null;
                if (r != null) out.replace(s0, out.length(), r);
                return;
            }
            case "left": case "right": case "big": case "Big": case "bigg": case "Bigg": case "displaystyle": case "limits": {
                if (c.more() && c.peek() == '.') c.i++;
                return;
            }
            case "overline": case "bar": case "vec": case "hat": case "tilde": case "dot": {
                int s0 = out.length();
                operand(c, out, upright, depth + 1);
                if (out.length() > s0) {
                    String mark = "overline".equals(name) || "bar".equals(name) ? "̅" : "vec".equals(name) ? "⃗"
                            : "hat".equals(name) ? "̂" : "tilde".equals(name) ? "̃" : "̇";
                    out.insert(s0 + 1, mark);
                }
                return;
            }
            default:
        }
        for (String fn : FUNCS) {
            if (fn.equals(name)) { out.append(name); return; }
        }
        String sym = SYM.get(name);
        if (sym != null) { out.append(sym); return; }
        out.append(name);
    }

    private static void fraction(Cur c, SpannableStringBuilder out, boolean upright, int depth) {
        SpannableStringBuilder num = new SpannableStringBuilder();
        SpannableStringBuilder den = new SpannableStringBuilder();
        operand(c, num, upright, depth + 1);
        operand(c, den, upright, depth + 1);
        boolean wn = num.length() > 1, wd = den.length() > 1;
        int s0 = out.length();
        if (wn) out.append('(');
        out.append(num);
        if (wn) out.append(')');
        out.append('⁄');
        if (wd) out.append('(');
        out.append(den);
        if (wd) out.append(')');
        out.setSpan(new RelativeSizeSpan(0.92f), s0, out.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
}
