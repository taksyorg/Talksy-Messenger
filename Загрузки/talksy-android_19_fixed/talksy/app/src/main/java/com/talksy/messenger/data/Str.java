package com.talksy.messenger.data;

import android.content.Context;

import com.talksy.messenger.SplashActivity;
import com.talksy.messenger.TalksyApp;

/** Строки из ресурсов там, где нет Context под рукой (с учётом выбранного в приложении языка). */
public final class Str {
    private Str() {}

    private static String cachedLang;
    private static Context cachedCtx;

    private static Context ctx() {
        Context app = TalksyApp.appContext();
        if (app == null) return null;
        String lang = new Prefs(app).get(Prefs.KEY_LANGUAGE, "en");
        if (cachedCtx == null || !lang.equals(cachedLang)) {
            cachedCtx = SplashActivity.LocaleHelper.wrap(app);
            cachedLang = lang;
        }
        return cachedCtx;
    }

    public static String t(int id) {
        Context c = ctx();
        return c == null ? "" : c.getString(id);
    }

    public static String t(int id, Object... args) {
        Context c = ctx();
        return c == null ? "" : c.getString(id, args);
    }
}
