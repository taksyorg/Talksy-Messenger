package com.talksy.messenger.extra;

import android.app.Activity;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;

/** Подключается к полю ввода чатов: автозамена (->, (c), :shrug: и т. д.) и быстрые ответы по долгому нажатию на скрепку. */
public final class ChatExtras {
    private ChatExtras() {}

    private static final String[][] PAIRS = {
            {":shrug:", "¯\\_(ツ)_/¯"}, {"(c)", "©"}, {"(r)", "®"}, {":tm:", "™"}, {"->", "→"}, {"<-", "←"},
            {"...", "…"}, {"--", "—"}, {"+-", "±"}, {"!=", "≠"}, {"<=", "≤"}, {">=", "≥"},
            {":heart:", "❤️"}, {":fire:", "🔥"}, {":ok:", "👌"}};

    public static void attach(final Activity a, final EditText inp, View attachBtn) {
        if (inp == null) return;
        inp.addTextChangedListener(new TextWatcher() {
            private boolean busy;
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                if (busy || !XPrefs.getBool(a, "x_ar", true)) return;
                int len = s.length();
                if (len < 3 || s.charAt(len - 1) != ' ') return;
                String head = s.subSequence(0, len - 1).toString();
                for (String[] pr : PAIRS) {
                    if (!head.endsWith(pr[0])) continue;
                    int before = head.length() - pr[0].length();
                    if (before > 0 && !Character.isWhitespace(head.charAt(before - 1))) continue;
                    busy = true;
                    try { s.replace(before, len - 1, pr[1]); } finally { busy = false; }
                    break;
                }
            }
        });
        if (attachBtn != null) {
            attachBtn.setOnLongClickListener(v -> { QuickReplies.show(a, inp); return true; });
        }
    }
}
