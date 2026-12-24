package com.talksy.messenger.data;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class Badges {
    private Badges() {}

    public static final List<String> ALL = Arrays.asList(
            "founder", "dev_team", "official_account", "official_app", "verified_channel", "verified_dev",
            "security", "moderator", "support", "community_manager", "premium", "sponsor", "partner",
            "content_partner", "elite", "veteran", "beta_tester", "early_access", "supporter",
            "special_access", "ai", "bot", "news", "international");

    private static final String[][] NAMES = {
            {"verified_channel", "Верифицированный канал", "Verified channel"},
            {"founder", "Создатель мессенджера", "Messenger founder"},
            {"dev_team", "Команда разработки", "Development team"},
            {"official_account", "Официальный аккаунт", "Official account"},
            {"sponsor", "Спонсор", "Sponsor"},
            {"premium", "Premium пользователь", "Premium user"},
            {"bot", "Бот", "Bot"},
            {"partner", "Партнёр", "Partner"},
            {"veteran", "Старый пользователь", "Veteran"},
            {"beta_tester", "Тестировщик (Beta)", "Beta tester"},
            {"moderator", "Модератор", "Moderator"},
            {"support", "Служба поддержки", "Support"},
            {"official_app", "Официальное приложение", "Official app"},
            {"security", "Команда безопасности", "Security team"},
            {"community_manager", "Менеджер сообщества", "Community manager"},
            {"verified_dev", "Проверенный разработчик", "Verified developer"},
            {"ai", "ИИ-ассистент", "AI assistant"},
            {"news", "Новостной канал", "News channel"},
            {"elite", "Элита сообщества", "Community elite"},
            {"content_partner", "Партнёр по контенту", "Content partner"},
            {"special_access", "Специальный доступ", "Special access"},
            {"early_access", "Ранний доступ", "Early access"},
            {"supporter", "Поддержка проекта", "Project supporter"},
            {"international", "Международный аккаунт", "International account"}
    };

    public static String name(String id) {
        boolean ru = Locale.getDefault().getLanguage().equals("ru")
                || Locale.getDefault().getLanguage().equals("uk")
                || Locale.getDefault().getLanguage().equals("ka");
        for (String[] n : NAMES) if (n[0].equals(id)) return ru ? n[1] : n[2];
        return id;
    }

    public static String icon(String id) {
        return "badge_" + id;
    }
}
