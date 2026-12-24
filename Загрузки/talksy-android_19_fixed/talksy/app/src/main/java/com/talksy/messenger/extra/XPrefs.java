package com.talksy.messenger.extra;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Небольшое хранилище для функций, перенесённых из веб-версии (снег, заметки, время в приложении и т. д.). */
public final class XPrefs {
    private XPrefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("talksy_x", Context.MODE_PRIVATE);
    }

    public static int getInt(Context c, String k, int d) { return sp(c).getInt(k, d); }
    public static void putInt(Context c, String k, int v) { sp(c).edit().putInt(k, v).apply(); }
    public static String getStr(Context c, String k, String d) { return sp(c).getString(k, d); }
    public static void putStr(Context c, String k, String v) { sp(c).edit().putString(k, v).apply(); }
    public static boolean getBool(Context c, String k, boolean d) { return sp(c).getBoolean(k, d); }
    public static void putBool(Context c, String k, boolean v) { sp(c).edit().putBoolean(k, v).apply(); }

    public static JSONArray getArr(Context c, String k) {
        try { return new JSONArray(getStr(c, k, "[]")); } catch (Exception e) { return new JSONArray(); }
    }
    public static void putArr(Context c, String k, JSONArray a) { putStr(c, k, a.toString()); }

    private static final SimpleDateFormat DAY = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    public static String today() { return dayAgo(0); }

    public static String dayAgo(int n) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -n);
        synchronized (DAY) { return DAY.format(cal.getTime()); }
    }

    public static String dayLabel(int n) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -n);
        return new SimpleDateFormat("EE", new Locale("ru")).format(cal.getTime());
    }

    public static String fmtDate(long millis) {
        return new SimpleDateFormat("d MMM, HH:mm", new Locale("ru")).format(new Date(millis));
    }
}
