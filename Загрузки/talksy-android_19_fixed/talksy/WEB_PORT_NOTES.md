# Перенос функций веб-версии в Android

Новый пакет `app/src/main/java/com/talksy/messenger/extra/`:
- `FeedActivity` — вкладка «Лента» (посты каналов), в нижней панели второй пункт после «Чатов».
- `Snow`, `SnowSettingsActivity`, `SnowGameActivity` — снегопад, сугробы, ловля снежинок, снеговик со званиями, ежедневный бонус, мини-игра.
- `ScreenTime`, `ScreenTimeActivity` — время в приложении: кольцо цели, график за 7 дней, дневной лимит.
- `NotesActivity` — заметки.
- `QuickReplies`, `QuickRepliesActivity`, `ChatExtras` — быстрые ответы (долгое нажатие на скрепку в чате) и автозамена в поле ввода.
- `XAch`, `AchievementsActivity` — достижения.

Изменённые существующие файлы: `BaseActivity` (снег и учёт времени), `FloatingBottomNav` (5 пунктов), `NewChatActivity`/`SettingsActivity`/`ProfileActivity`
(индексы вкладок), `ChatActivity`/`GroupChatActivity` (одна строка `ChatExtras.attach`), `SettingsActivity` (карточка с новыми экранами),
`AndroidManifest.xml`, `strings.xml` (`nav_feed`), `drawable/ic_nav_feed.xml`.

Код не компилировался в среде разработки (нет Android SDK): перед релизом соберите проект.
