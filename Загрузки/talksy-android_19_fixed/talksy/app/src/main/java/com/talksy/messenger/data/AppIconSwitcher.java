package com.talksy.messenger.data;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import com.talksy.messenger.R;

/**
 * Переключатель значка приложения на главном экране (Настройки → Оформление → Значок приложения).
 * Работает через activity-alias в AndroidManifest.xml: все три записи (основная активность
 * .SplashActivity + два алиаса .IconMidnight/.IconViolet) ведут на один и тот же экран,
 * но только одна из них включена как значок-лаунчер в любой момент времени.
 * Android применяет новый значок не мгновенно — обычно после возврата на главный экран
 * или перезапуска приложения, это системное поведение, а не баг.
 */
public final class AppIconSwitcher {
    private AppIconSwitcher() {}

    public static final String DEFAULT = "default";
    public static final String MIDNIGHT = "midnight";
    public static final String VIOLET = "violet";

    private static final String ALIAS_DEFAULT = ".SplashActivity";
    private static final String ALIAS_MIDNIGHT = ".IconMidnight";
    private static final String ALIAS_VIOLET = ".IconViolet";

    public static String current(Context c) {
        return new Prefs(c).get(Prefs.KEY_APP_ICON, DEFAULT);
    }

    public static CharSequence label(Context c, String variant) {
        if (MIDNIGHT.equals(variant)) return c.getString(R.string.app_icon_dark);
        if (VIOLET.equals(variant)) return c.getString(R.string.app_icon_mono);
        return c.getString(R.string.app_icon_default);
    }

    /** Переключает включённый activity-alias и запоминает выбор. Применяется системой не мгновенно. */
    public static void apply(Context appContext, String variant) {
        PackageManager pm = appContext.getPackageManager();
        String pkg = appContext.getPackageName();
        setAliasEnabled(pm, pkg, ALIAS_DEFAULT, DEFAULT.equals(variant));
        setAliasEnabled(pm, pkg, ALIAS_MIDNIGHT, MIDNIGHT.equals(variant));
        setAliasEnabled(pm, pkg, ALIAS_VIOLET, VIOLET.equals(variant));
        new Prefs(appContext).put(Prefs.KEY_APP_ICON, variant);
    }

    private static void setAliasEnabled(PackageManager pm, String pkg, String aliasName, boolean enabled) {
        ComponentName cn = new ComponentName(pkg, pkg + aliasName);
        int state = enabled ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
        pm.setComponentEnabledSetting(cn, state, PackageManager.DONT_KILL_APP);
    }
}
