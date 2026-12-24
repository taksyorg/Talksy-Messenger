package com.talksy.messenger.ui;

import android.content.Context;

import com.talksy.messenger.R;

import java.util.ArrayList;
import java.util.List;

public final class SupportFaq {
    private SupportFaq() {}

    public static final class Item {
        public final String question;
        public final String answer;
        Item(String q, String a) { question = q; answer = a; }
    }

    public static List<Item> items(Context c) {
        List<Item> l = new ArrayList<>();
        int[] q = {R.string.faq_q1, R.string.faq_q2, R.string.faq_q3, R.string.faq_q4, R.string.faq_q5,
                R.string.faq_q6, R.string.faq_q7, R.string.faq_q8, R.string.faq_q9, R.string.faq_q10};
        int[] a = {R.string.faq_a1, R.string.faq_a2, R.string.faq_a3, R.string.faq_a4, R.string.faq_a5,
                R.string.faq_a6, R.string.faq_a7, R.string.faq_a8, R.string.faq_a9, R.string.faq_a10};
        for (int i = 0; i < q.length; i++) l.add(new Item(c.getString(q[i]), c.getString(a[i])));
        return l;
    }
}
