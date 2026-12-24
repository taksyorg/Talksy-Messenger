package com.talksy.messenger.ui;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.adapters.ChatMediaAdapter;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.model.Message;
import com.talksy.messenger.data.model.StoryGroup;
import com.talksy.messenger.data.model.User;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.AvatarLoader;

import java.util.ArrayList;
import java.util.List;

public class UserProfileActivity extends BaseActivity {
    @Override protected boolean listensForCalls() { return true; }

    private static final int MAX_MEDIA_ITEMS = 15;

    private ApiClient apiClient;
    private long userId;
    private AvatarVideo avatarVideo;
    private String profileName = "";
    private String profileColor = "#6366F1";
    private android.media.MediaPlayer musicPlayer;
    private com.talksy.messenger.data.model.ProfileExtras.Track currentTrack;
    private android.widget.LinearLayout giftsHolder;
    private View giftButton;

    private void addGiftButton() {
        android.view.ViewGroup content = findViewById(android.R.id.content);
        View sv = content.getChildAt(0);
        content.removeView(sv);
        android.widget.FrameLayout fl = new android.widget.FrameLayout(this);
        fl.addView(sv, new android.widget.FrameLayout.LayoutParams(-1, -1));
        content.addView(fl, new android.view.ViewGroup.LayoutParams(-1, -1));
        if (sv instanceof android.view.ViewGroup && ((android.view.ViewGroup) sv).getChildCount() > 0) {
            View inner = ((android.view.ViewGroup) sv).getChildAt(0);
            inner.setPadding(inner.getPaddingLeft(), inner.getPaddingTop(), inner.getPaddingRight(), EconomyUi.dp(this, 90));
        }
        giftButton = GiftFlow.floatingGiftButton(this, userId, profileName);
        fl.addView(giftButton);
    }
    private boolean currentlyBlocked;
    private StoryGroup storyGroup;

    private final List<Message> mediaItems = new ArrayList<>();
    private ChatMediaAdapter mediaAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_user_profile);
        View upRoot = ((android.view.ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
        if (upRoot instanceof android.view.ViewGroup && ((android.view.ViewGroup) upRoot).getChildCount() > 0 && ((android.view.ViewGroup) upRoot).getChildAt(0) instanceof android.view.ViewGroup)
            upRoot = ((android.view.ViewGroup) upRoot).getChildAt(0);

        apiClient = new ApiClient(this);
        userId = getIntent().getLongExtra("user_id", -1);

        ImageButton btnBack = findViewById(R.id.btn_back);
        btnBack.setOnClickListener(v -> { finish(); AnimUtils.back(this); });

        android.view.View storiesCard = findViewById(R.id.card_stories);
        if (storiesCard != null && storiesCard.getParent() instanceof android.widget.LinearLayout) {
            android.widget.LinearLayout par = (android.widget.LinearLayout) storiesCard.getParent();
            android.widget.LinearLayout holder = new android.widget.LinearLayout(this);
            holder.setOrientation(android.widget.LinearLayout.VERTICAL);
            holder.setPadding(0, 0, 0, 12);
            par.addView(holder, par.indexOfChild(storiesCard) + 1);
            com.talksy.messenger.ui.ProfileStories.attach(this, holder, userId, getIntent().getStringExtra("user_name"), false);
            addBirthdayInfo(holder);
        }
        AnimUtils.pressScale(btnBack);

        findViewById(R.id.action_more).setOnClickListener(v -> showMoreActionsMenu());
        AnimUtils.pressScale(findViewById(R.id.action_more));

        findViewById(R.id.action_call).setOnClickListener(v -> startCall(false));
        AnimUtils.pressScale(findViewById(R.id.action_call));
        findViewById(R.id.action_video).setOnClickListener(v -> startCall(true));
        AnimUtils.pressScale(findViewById(R.id.action_video));

        findViewById(R.id.action_mute).setOnClickListener(v -> toggleMute());
        AnimUtils.pressScale(findViewById(R.id.action_mute));
        bindMuteButton();

        findViewById(R.id.action_search).setOnClickListener(v -> openChatForSearch());
        AnimUtils.pressScale(findViewById(R.id.action_search));

        findViewById(R.id.btn_qr).setOnClickListener(v -> showQrSheet());
        AnimUtils.pressScale(findViewById(R.id.btn_qr));

        RecyclerView recyclerMedia = findViewById(R.id.recycler_media);
        recyclerMedia.setLayoutManager(new GridLayoutManager(this, 3));
        mediaAdapter = new ChatMediaAdapter(mediaItems, apiClient.getBaseUrl(), this::openMedia);
        recyclerMedia.setAdapter(mediaAdapter);

        giftsHolder = findViewById(R.id.card_gifts);

        View cardAddBotToGroup = findViewById(R.id.card_add_bot_to_group);
        cardAddBotToGroup.setOnClickListener(v -> {
            Intent i = new Intent(this, MyGroupsActivity.class);
            i.putExtra(MyGroupsActivity.EXTRA_PICK_BOT_ID, userId);
            startActivity(i);
            AnimUtils.forward(this);
        });
        AnimUtils.pressScale(cardAddBotToGroup);

        prefillFromCache();
        load();
        loadMedia();
        loadStories();
    }

    private int loadAttempts = 0;
    private final android.os.Handler retryHandler = new android.os.Handler(android.os.Looper.getMainLooper());

    private android.content.SharedPreferences profileCache() { return getSharedPreferences(com.talksy.messenger.data.Accounts.scope(this, "profile_cache"), MODE_PRIVATE); }

    private void prefillFromCache() {
        try {
            String raw = profileCache().getString("u" + userId, null);
            org.json.JSONObject o = raw == null ? new org.json.JSONObject() : new org.json.JSONObject(raw);
            String name = o.optString("name", getIntent().getStringExtra("user_name"));
            if (name == null || name.isEmpty()) return;
            User u = new User();
            u.name = name; u.colorHex = o.optString("color", "#6366F1"); u.avatarUrl = o.optString("avatar", "");
            TextView txtAvatar = findViewById(R.id.txt_avatar);
            txtAvatar.setText(u.initials());
            try { txtAvatar.getBackground().setTint(Color.parseColor(u.colorHex)); } catch (Exception ignored) {}
            ((TextView) findViewById(R.id.txt_name)).setText(name);
            if (!u.avatarUrl.isEmpty()) {
                final android.widget.ImageView img = findViewById(R.id.img_avatar);
                com.talksy.messenger.data.AvatarShape.round(img);
                AvatarLoader.load(apiClient.getBaseUrl() + u.avatarUrl, bmp -> { img.setImageBitmap(bmp); img.setVisibility(View.VISIBLE); });
            }
        } catch (Exception ignored) { }
    }

    private void showMoreActionsMenu() {
        boolean isSecret = com.talksy.messenger.data.SecretChats.isSecret(this, userId);
        boolean copyForbidden = com.talksy.messenger.data.ChatPrivacy.isCopyForbidden(this, userId);
        java.util.List<String> items = new java.util.ArrayList<>();
        if (!isSecret) items.add(getString(R.string.profile_secret_chat));
        items.add(getString(R.string.profile_autodelete));
        items.add(copyForbidden ? getString(R.string.profile_forbid_copy_off) : getString(R.string.profile_forbid_copy));
        items.add(getString(R.string.profile_report));
        items.add(currentlyBlocked ? getString(R.string.unblock) : getString(R.string.block));
        new com.talksy.messenger.ui.TDialog.Builder(this)
                .setItems(items.toArray(new CharSequence[0]), (d, which) -> {
                    String picked = items.get(which);
                    if (picked.equals(getString(R.string.block)) || picked.equals(getString(R.string.unblock))) {
                        if (currentlyBlocked) {
                            apiClient.unblockUser(userId, (ok, dd, e) -> { if (ok) load(); });
                        } else {
                            apiClient.blockUser(userId, (ok, dd, e) -> { if (ok) load(); });
                        }
                    } else if (picked.equals(getString(R.string.profile_secret_chat))) {
                        com.talksy.messenger.data.SecretChats.open(this, userId);
                        Toast.makeText(this, R.string.profile_secret_chat_started, Toast.LENGTH_SHORT).show();
                        Intent i = new Intent(this, ChatActivity.class);
                        i.putExtra("peer_id", userId);
                        startActivity(i);
                        AnimUtils.forward(this);
                    } else if (picked.equals(getString(R.string.profile_autodelete))) {
                        showAutoDeleteDialog();
                    } else if (picked.equals(getString(R.string.profile_forbid_copy)) || picked.equals(getString(R.string.profile_forbid_copy_off))) {
                        boolean newState = !copyForbidden;
                        com.talksy.messenger.data.ChatPrivacy.setCopyForbidden(this, userId, newState);
                        Toast.makeText(this, newState ? R.string.profile_forbid_copy_on : R.string.profile_forbid_copy_off, Toast.LENGTH_SHORT).show();
                    } else if (picked.equals(getString(R.string.profile_report))) {
                        com.talksy.messenger.data.ChatPrivacy.setReported(this, userId);
                        Toast.makeText(this, R.string.profile_report_done, Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void showAutoDeleteDialog() {
        apiClient.getChatTtl(userId, (ok, current, err) -> {
            int cur = ok && current != null ? current : 0;
            int checked = com.talksy.messenger.data.ChatTtl.checkedIndex(cur);
            CharSequence[] labels = com.talksy.messenger.data.ChatTtl.labels(this);
            new com.talksy.messenger.ui.TDialog.Builder(this)
                    .setTitle(R.string.profile_autodelete)
                    .setSingleChoiceItems(labels, checked, (d, which) -> {
                        apiClient.setChatTtl(userId, com.talksy.messenger.data.ChatTtl.VALUES[which], (ok2, v, e2) -> {
                            d.dismiss();
                            Toast.makeText(this, ok2 ? R.string.ttl_saved : R.string.error_generic, Toast.LENGTH_SHORT).show();
                        });
                    })
                    .show();
        });
    }

    private void load() {
        apiClient.getUserProfile(userId, (ok, user, error) -> {
            if (!ok || user == null) {

                if (++loadAttempts < 4) { retryHandler.postDelayed(this::load, 1500L * loadAttempts); return; }
                Toast.makeText(this, error != null ? error : getString(R.string.profile_load_failed), Toast.LENGTH_SHORT).show();
                return;
            }
            try {
                profileCache().edit().putString("u" + userId, new org.json.JSONObject().put("name", user.name == null ? "" : user.name)
                        .put("color", user.colorHex == null ? "#6366F1" : user.colorHex).put("avatar", user.avatarUrl == null ? "" : user.avatarUrl).toString()).apply();
            } catch (Exception ignored) { }
            bind(user);
        });
    }

    @Override
    protected void onDestroy() {
        retryHandler.removeCallbacksAndMessages(null);
        if (avatarVideo != null) avatarVideo.release();
        if (musicPlayer != null) { try { musicPlayer.release(); } catch (Exception ignored) {} musicPlayer = null; }
        super.onDestroy();
    }

    private void bind(User user) {
        TextView txtAvatar = findViewById(R.id.txt_avatar);
        android.widget.ImageView imgAvatar = findViewById(R.id.img_avatar);
        com.talksy.messenger.data.AvatarShape.round(imgAvatar);
        TextView txtName = findViewById(R.id.txt_name);
        View rowHandle = findViewById(R.id.row_handle);
        TextView txtHandle = findViewById(R.id.txt_handle);
        View rowPhone = findViewById(R.id.row_phone);
        TextView txtPhone = findViewById(R.id.txt_phone);
        View rowBio = findViewById(R.id.row_bio);
        TextView txtBio = findViewById(R.id.txt_bio);
        TextView txtHiddenNote = findViewById(R.id.txt_hidden_note);

        txtAvatar.setText(user.initials());
        try { txtAvatar.getBackground().setTint(Color.parseColor(user.colorHex)); } catch (Exception ignored) {}
        if (user.avatarUrl != null && !user.avatarUrl.isEmpty()) {
            AvatarLoader.load(apiClient.getBaseUrl() + user.avatarUrl, bmp -> {
                imgAvatar.setImageBitmap(bmp);
                imgAvatar.setVisibility(View.VISIBLE);
            });
        }

        com.talksy.messenger.data.BadgeStore.bind(txtName, user.id, user.name, 0);
        if (avatarVideo == null && imgAvatar.getParent() instanceof android.view.ViewGroup) avatarVideo = AvatarVideo.attach(this, (android.view.ViewGroup) imgAvatar.getParent(), user.id);
        txtName.setOnClickListener(v -> {
            java.util.List<String> bl = com.talksy.messenger.data.BadgeStore.cached(user.id);
            if (!bl.isEmpty()) com.talksy.messenger.data.BadgeStore.showList(this, user.name, bl);
        });
        profileName = user.name;
        profileColor = user.colorHex == null ? "#6366F1" : user.colorHex;
        if (!user.isBot) loadProfileExtras();
        if (giftsHolder != null && !user.isBot) {
            GiftFlow.attachSection(this, apiClient, giftsHolder, userId, false);
            if (giftButton == null) addGiftButton();
        }
        TextView txtLastSeen = findViewById(R.id.txt_last_seen);
        txtLastSeen.setText(user.isBot ? user.botSubtitle(this) : user.lastSeenText(this));

        findViewById(R.id.card_gifts).setVisibility(user.isBot ? View.GONE : View.VISIBLE);
        findViewById(R.id.card_add_bot_to_group).setVisibility(user.isBot ? View.VISIBLE : View.GONE);

        boolean hasHandle = user.handle != null && !user.handle.isEmpty();
        boolean hasPhone = user.phone != null && !user.phone.isEmpty();
        boolean hasBio = user.bio != null && !user.bio.isEmpty();
        rowHandle.setVisibility(hasHandle ? View.VISIBLE : View.GONE);
        rowPhone.setVisibility(hasPhone ? View.VISIBLE : View.GONE);
        rowBio.setVisibility(hasBio ? View.VISIBLE : View.GONE);
        if (hasHandle) txtHandle.setText(user.handle);
        if (hasPhone) txtPhone.setText(user.phone);
        if (hasBio) txtBio.setText(user.bio);
        findViewById(R.id.btn_qr).setVisibility(hasHandle ? View.VISIBLE : View.GONE);
        txtHiddenNote.setVisibility((!hasHandle || !hasPhone) ? View.VISIBLE : View.GONE);

        findViewById(R.id.action_call).setVisibility(user.isBot ? View.GONE : View.VISIBLE);
        findViewById(R.id.action_video).setVisibility(user.isBot ? View.GONE : View.VISIBLE);

        currentlyBlocked = user.iBlockedThem;
    }

    private void startCall(boolean video) {
        Intent i = new Intent(this, CallActivity.class);
        i.putExtra(CallActivity.EXTRA_MODE, CallActivity.MODE_OUTGOING);
        i.putExtra(CallActivity.EXTRA_PEER_ID, userId);
        i.putExtra(CallActivity.EXTRA_PEER_NAME, profileName);
        i.putExtra(CallActivity.EXTRA_PEER_COLOR, profileColor);
        i.putExtra(CallActivity.EXTRA_VIDEO, video);
        startActivity(i);
    }

    private android.content.SharedPreferences mutePrefs() {
        return getSharedPreferences(com.talksy.messenger.data.Accounts.scope(this, "profile_mute_ui"), MODE_PRIVATE);
    }

    private void bindMuteButton() {
        boolean muted = mutePrefs().getBoolean("u" + userId, false);
        applyMuteIcon(muted);
    }

    private void applyMuteIcon(boolean muted) {
        android.widget.ImageView img = findViewById(R.id.img_mute);
        TextView txt = findViewById(R.id.txt_mute);
        img.setImageResource(muted ? R.drawable.ic_bell_off : R.drawable.ic_bell);
        txt.setText(muted ? R.string.profile_action_unmute : R.string.profile_action_mute);
    }

    // Состояние "звук вкл/выкл" хранится на сервере (как и для остальных чатов в списке,
    // см. ApiClient.setChatState) — здесь только кэшируем последнее известное значение,
    // чтобы сразу показать правильную иконку при открытии профиля.
    private void toggleMute() {
        boolean newMuted = !mutePrefs().getBoolean("u" + userId, false);
        apiClient.setChatState("user", userId, null, null, newMuted, (ok, d, e) -> {
            if (ok) {
                mutePrefs().edit().putBoolean("u" + userId, newMuted).apply();
                applyMuteIcon(newMuted);
                Toast.makeText(this, newMuted ? R.string.profile_muted_on : R.string.profile_muted_off, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, R.string.error_generic, Toast.LENGTH_SHORT).show();
            }
        });
    }

    // Полноценного поиска по переписке в приложении пока нет — открываем сам чат.
    // TODO: добавить поиск по локально закэшированным сообщениям чата.
    // Канал и музыка профиля — эндпоинты уже на сервере (profile_extras.py), тут только отображение.
    private void loadProfileExtras() {
        apiClient.getProfileExtras(userId, (ok, ex, err) -> {
            if (isFinishing() || isDestroyed() || ex == null) return;
            applyProfileExtras(ex);
        });
    }

    private void applyProfileExtras(com.talksy.messenger.data.model.ProfileExtras ex) {
        View cardChannel = findViewById(R.id.card_channel);
        View cardMusic = findViewById(R.id.card_music);

        if (ex.channel != null) {
            com.talksy.messenger.data.model.ProfileExtras.Channel ch = ex.channel;
            cardChannel.setVisibility(View.VISIBLE);
            TextView txtAv = findViewById(R.id.txt_channel_avatar);
            android.widget.ImageView imgAv = findViewById(R.id.img_channel_avatar);
            com.talksy.messenger.data.AvatarShape.round(imgAv);
            txtAv.setText(ch.name.isEmpty() ? "?" : ch.name.substring(0, 1).toUpperCase());
            if (ch.avatarUrl != null && !ch.avatarUrl.isEmpty()) {
                AvatarLoader.load(apiClient.getBaseUrl() + ch.avatarUrl, bmp -> {
                    imgAv.setImageBitmap(bmp);
                    imgAv.setVisibility(View.VISIBLE);
                });
            }
            ((TextView) findViewById(R.id.txt_channel_name)).setText(ch.name);
            ((TextView) findViewById(R.id.txt_channel_sub)).setText(getString(R.string.profile_channel_subscribers, ch.subscribers));
            findViewById(R.id.row_channel).setOnClickListener(v -> {
                Intent i = new Intent(this, GroupChatActivity.class);
                i.putExtra("group_id", ch.id);
                startActivity(i);
                AnimUtils.forward(this);
            });
        } else {
            cardChannel.setVisibility(View.GONE);
        }

        if (!ex.music.isEmpty()) {
            com.talksy.messenger.data.model.ProfileExtras.Track t = ex.music.get(0);
            currentTrack = t;
            cardMusic.setVisibility(View.VISIBLE);
            ((TextView) findViewById(R.id.txt_music_title)).setText(t.title.isEmpty() ? t.url : t.title);
            String artist = t.artist == null || t.artist.isEmpty() ? getString(R.string.profile_music_unknown_artist) : t.artist;
            ((TextView) findViewById(R.id.txt_music_artist)).setText(artist);
            ImageButton btnPlay = findViewById(R.id.btn_music_play);
            btnPlay.setImageResource(R.drawable.ic_play);
            btnPlay.setOnClickListener(v -> toggleMusicPlayback(t, btnPlay));
        } else {
            cardMusic.setVisibility(View.GONE);
        }
    }

    private void toggleMusicPlayback(com.talksy.messenger.data.model.ProfileExtras.Track t, ImageButton btnPlay) {
        if (musicPlayer != null) {
            boolean wasPlayingThis = currentTrack != null && currentTrack.id == t.id && musicPlayer.isPlaying();
            musicPlayer.release();
            musicPlayer = null;
            btnPlay.setImageResource(R.drawable.ic_play);
            if (wasPlayingThis) return; // просто остановили — повторное нажатие запустит заново
        }
        try {
            musicPlayer = new android.media.MediaPlayer();
            musicPlayer.setDataSource(apiClient.getBaseUrl() + t.url);
            musicPlayer.setOnCompletionListener(mp -> btnPlay.setImageResource(R.drawable.ic_play));
            musicPlayer.setOnPreparedListener(mp -> {
                mp.start();
                btnPlay.setImageResource(R.drawable.ic_pause);
            });
            musicPlayer.prepareAsync();
        } catch (Exception e) {
            Toast.makeText(this, R.string.error_generic, Toast.LENGTH_SHORT).show();
        }
    }

    private void openChatForSearch() {
        Toast.makeText(this, R.string.profile_search_stub, Toast.LENGTH_SHORT).show();
        Intent i = new Intent(this, ChatActivity.class);
        i.putExtra("peer_id", userId);
        i.putExtra("peer_name", profileName);
        startActivity(i);
        AnimUtils.forward(this);
    }

    // Настоящий сканируемый QR-код требует отдельной библиотеки (например, ZXing) —
    // её ещё не добавили в проект, поэтому пока даём ссылку текстом для копирования.
    private void showQrSheet() {
        TextView txtHandle = findViewById(R.id.txt_handle);
        String handle = txtHandle.getText() == null ? "" : txtHandle.getText().toString();
        new com.talksy.messenger.ui.TDialog.Builder(this)
                .setTitle(R.string.profile_qr_title)
                .setMessage(handle + "\n\n" + getString(R.string.profile_qr_note))
                .setPositiveButton(R.string.profile_qr_copy, (d, w) -> {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("handle", handle));
                    Toast.makeText(this, R.string.profile_qr_copied, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void loadMedia() {
        apiClient.getMessages(userId, 0, (ok, messages, error) -> {
            if (!ok || messages == null) return;
            mediaItems.clear();
            for (int i = messages.size() - 1; i >= 0 && mediaItems.size() < MAX_MEDIA_ITEMS; i--) {
                Message m = messages.get(i);
                if (m.media != null && (m.media.isImage() || m.media.isVideo())) mediaItems.add(m);
            }
            mediaAdapter.notifyDataSetChanged();
            findViewById(R.id.card_media).setVisibility(mediaItems.isEmpty() ? View.GONE : View.VISIBLE);
        });
    }

    private void openMedia(Message m) {
        if (m.media == null) return;
        if (m.media.isVideo()) {
            com.talksy.messenger.net.FileOpener.downloadAndOpen(this, apiClient.getBaseUrl() + m.media.url, m.media.filename);
            return;
        }
        Intent i = new Intent(this, FullscreenImageActivity.class);
        i.putExtra("image_url", apiClient.getBaseUrl() + m.media.url);
        startActivity(i);
    }

    private void loadStories() {
        apiClient.getStories((ok, feed, error) -> {
            if (!ok || feed == null) return;
            storyGroup = null;
            for (StoryGroup g : feed.users) {
                if (g.userId == userId && !g.stories.isEmpty()) { storyGroup = g; break; }
            }
            View card = findViewById(R.id.card_stories);
            if (storyGroup == null) { card.setVisibility(View.GONE); return; }
            card.setVisibility(View.VISIBLE);
            bindStoryHighlight(storyGroup);
        });
    }

    private void bindStoryHighlight(StoryGroup g) {
        TextView txtAvatar = findViewById(R.id.txt_story_avatar);
        android.widget.ImageView imgAvatar = findViewById(R.id.img_story_avatar);
        android.widget.FrameLayout ringFrame = findViewById(R.id.frame_story_ring);
        View row = findViewById(R.id.row_story_highlight);

        String nm = g.name == null ? "" : g.name;
        txtAvatar.setText(nm.isEmpty() ? "?" : nm.substring(0, 1).toUpperCase());
        try { txtAvatar.getBackground().setTint(Color.parseColor(g.color)); } catch (Exception ignored) {}
        if (g.avatarUrl != null && !g.avatarUrl.isEmpty()) {
            AvatarLoader.load(apiClient.getBaseUrl() + g.avatarUrl, bmp -> {
                imgAvatar.setImageBitmap(bmp);
                imgAvatar.setVisibility(View.VISIBLE);
            });
        }

        android.graphics.drawable.GradientDrawable ring = new android.graphics.drawable.GradientDrawable();
        float dp = getResources().getDisplayMetrics().density;
        ring.setCornerRadius(60 * dp * 0.5f);
        ring.setColor(Color.TRANSPARENT);
        ring.setStroke((int) (2.5f * dp), g.allViewed ? 0xFF8A94A6 : androidx.core.content.ContextCompat.getColor(this, R.color.accent));
        ringFrame.setBackground(ring);

        AnimUtils.pressScale(row);
        row.setOnClickListener(v -> openStoryViewer(g));
    }

    private void openStoryViewer(StoryGroup g) {
        int n = g.stories.size();
        long[] ids = new long[n];
        String[] urls = new String[n];
        String[] types = new String[n];
        long[] times = new long[n];
        int start = -1;
        for (int i = 0; i < n; i++) {
            StoryGroup.Story s = g.stories.get(i);
            ids[i] = s.id;
            urls[i] = s.mediaUrl;
            types[i] = s.mediaType;
            times[i] = s.createdAtMs;
            if (start < 0 && !s.viewed) start = i;
        }
        Intent intent = new Intent(this, StoryViewerActivity.class);
        intent.putExtra(StoryViewerActivity.EXTRA_USER_ID, g.userId);
        intent.putExtra(StoryViewerActivity.EXTRA_USER_NAME, g.name);
        intent.putExtra(StoryViewerActivity.EXTRA_USER_COLOR, g.color);
        intent.putExtra(StoryViewerActivity.EXTRA_USER_AVATAR, g.avatarUrl);
        intent.putExtra(StoryViewerActivity.EXTRA_OWN, false);
        intent.putExtra(StoryViewerActivity.EXTRA_IDS, ids);
        intent.putExtra(StoryViewerActivity.EXTRA_URLS, urls);
        intent.putExtra(StoryViewerActivity.EXTRA_TYPES, types);
        intent.putExtra(StoryViewerActivity.EXTRA_TIMES, times);
        intent.putExtra(StoryViewerActivity.EXTRA_START, Math.max(0, start));
        startActivity(intent);
    }

    private void addBirthdayInfo(android.widget.LinearLayout holder) {
        com.talksy.messenger.data.Birthdays.loadUser(apiClient, userId, (visible, today, age, day, month, year) -> {
            if (isFinishing() || !visible) return;
            android.widget.LinearLayout card = com.talksy.messenger.ui.widget.SettingsUi.card(this);
            String val = today ? getString(R.string.bday_row_today)
                    : com.talksy.messenger.data.Birthdays.format(this, day, month, year);
            com.talksy.messenger.ui.widget.SettingsUi.Row row = com.talksy.messenger.ui.widget.SettingsUi.row(this, "gift",
                    getString(R.string.bday_row_title), null, val, null);
            card.addView(row.view);
            if (today) {
                row.view.setOnClickListener(v -> GiftFlow.openShop(this, userId, profileName));
            }
            holder.addView(card, 0);
        });
    }
}
