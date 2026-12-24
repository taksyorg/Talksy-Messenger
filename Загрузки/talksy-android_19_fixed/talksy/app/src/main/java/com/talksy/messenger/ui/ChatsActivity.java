package com.talksy.messenger.ui;

import android.Manifest;
import com.talksy.messenger.ui.TDialog;
import android.content.Intent;
import com.talksy.messenger.sync.LocalDb;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.animation.ValueAnimator;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.R;
import com.talksy.messenger.adapters.ChatListItemAdapter;
import com.talksy.messenger.adapters.SearchResultAdapter;
import com.talksy.messenger.data.Prefs;
import com.talksy.messenger.data.model.Chat;
import com.talksy.messenger.data.model.ChatListItem;
import com.talksy.messenger.data.model.Group;
import com.talksy.messenger.data.model.SearchItem;
import com.talksy.messenger.data.model.StoryGroup;
import com.talksy.messenger.net.AvatarLoader;
import com.talksy.messenger.net.MediaUploader;
import com.talksy.messenger.data.model.User;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.MessagePollService;

import java.util.ArrayList;
import java.util.List;

public class ChatsActivity extends BaseActivity {

    private static final long POLL_INTERVAL_MS = 4000;

    private RecyclerView rvList;
    private android.view.View emptyState;
    private EditText inpSearch;

    private ChatListItemAdapter listAdapter;
    private final List<ChatListItem> listItems = new ArrayList<>();

    private SearchResultAdapter searchAdapter;
    private final List<SearchItem> searchItems = new ArrayList<>();

    private ApiClient apiClient;
    private boolean searchMode = false;
    private boolean firstListLoad = true;

    private final Handler pollHandler = new Handler(Looper.getMainLooper());
    public static final String EXTRA_ADD_STORY = "add_story";
    private android.widget.LinearLayout bottomStack, invitesBanner, miniBar;
    private int pendingInvites = 0;
    private final Runnable pollRunnable = new Runnable() {
        @Override public void run() {
            if (!searchMode) reloadList();
            checkIncomingCall();
            if (storiesExpanded) reloadStories();
            pollHandler.postDelayed(this, POLL_INTERVAL_MS);
        }
    };

    private void checkIncomingCall() {

        if (com.talksy.messenger.ui.CallActivity.isShowing) return;
        apiClient.getIncomingCall((ok, call, error) -> {
            if (ok && call != null && !com.talksy.messenger.ui.CallActivity.isShowing) {
                Intent i = new Intent(this, com.talksy.messenger.ui.CallActivity.class);
                i.putExtra(com.talksy.messenger.ui.CallActivity.EXTRA_MODE, com.talksy.messenger.ui.CallActivity.MODE_INCOMING);
                i.putExtra(com.talksy.messenger.ui.CallActivity.EXTRA_CALL_ID, call.id);
                i.putExtra(com.talksy.messenger.ui.CallActivity.EXTRA_PEER_ID, call.callerId);
                i.putExtra(com.talksy.messenger.ui.CallActivity.EXTRA_PEER_NAME, call.callerName);
                i.putExtra(com.talksy.messenger.ui.CallActivity.EXTRA_PEER_COLOR, call.callerColor);
                i.putExtra(com.talksy.messenger.ui.CallActivity.EXTRA_VIDEO, "video".equals(call.callType));
                startActivity(i);
            }
        });
    }

    private static final int STORIES_HEIGHT_DP = 104;
    private boolean storiesExpanded = false;
    private ApiClient.StoriesFeed storiesFeed;
    private ValueAnimator storiesAnimator;

    private final ActivityResultLauncher<String> pickStoryMedia =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) publishStory(uri);
            });

    private final ActivityResultLauncher<Intent> storyCamera =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
                if (r.getResultCode() == RESULT_OK && r.getData() != null && r.getData().getData() != null) publishStory(r.getData().getData());
            });

    private final Handler debounceHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;

    private final ActivityResultLauncher<String> requestNotifPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) MessagePollService.start(this);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chats);

        apiClient = new ApiClient(this);
        UpdateChecker.checkOnStart(this);
        apiClient.economyGet("/me/phone-status", (okP, st, errP) -> {
            if (okP && st != null && st.optBoolean("required") && !st.optBoolean("verified")) {
                startActivity(new Intent(this, com.talksy.messenger.auth.PhoneVerifyActivity.class));
                finish();
            }
        });

        rvList = findViewById(R.id.rv_chats);
        emptyState = findViewById(R.id.empty_state);
        ImageButton btnNewChat = findViewById(R.id.btn_new_chat);
        com.talksy.messenger.data.LiquidGlass.applyPanel(findViewById(R.id.top_bar), 0f);
        ImageButton btnProfile = findViewById(R.id.btn_profile);
        ImageButton btnSettings = findViewById(R.id.btn_settings);
        AnimUtils.pressScale(btnNewChat);
        AnimUtils.pressScale(btnProfile);
        AnimUtils.pressScale(btnSettings);
        com.talksy.messenger.data.Accounts.rememberCurrent(this);
        btnProfile.setOnLongClickListener(v -> {
            com.talksy.messenger.data.AccountSwitcher.show(this);
            return true;
        });
        inpSearch = findViewById(R.id.inp_search);

        rvList.setLayoutManager(new LinearLayoutManager(this));
        listAdapter = new ChatListItemAdapter(listItems, apiClient.getBaseUrl(), this::openItem, this::showItemMenu);
        searchAdapter = new SearchResultAdapter(searchItems, apiClient.getBaseUrl(), this::openSearchItem);
        rvList.setAdapter(listAdapter);
        rvList.setItemAnimator(null);

        btnNewChat.setOnClickListener(v -> { if (AnimUtils.isEnabled(this)) AnimUtils.wiggle(btnNewChat); showCreateMenu(); });
        btnSettings.setOnClickListener(v -> { startActivity(new Intent(this, SettingsActivity.class)); AnimUtils.forward(this); });
        btnProfile.setOnClickListener(v -> { startActivity(new Intent(this, ProfileActivity.class)); AnimUtils.forward(this); });

        setupProfileAvatar(btnProfile);
        startNotificationServiceIfEnabled();
        ensureEncryptionKeyReady();

        inpSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { scheduleSearch(s.toString()); }
            @Override public void afterTextChanged(Editable s) {}
        });

        setupStories();
        buildTabs();
        com.talksy.messenger.ui.widget.FloatingBottomNav.attach(this, 0);
        com.talksy.messenger.ui.widget.FloatingBottomNav.bindScroll(this, rvList);
        View fabNew = findViewById(R.id.btn_new_chat);
        if (fabNew != null && fabNew.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams) {
            android.view.ViewGroup.MarginLayoutParams fm = (android.view.ViewGroup.MarginLayoutParams) fabNew.getLayoutParams();
            fm.bottomMargin += com.talksy.messenger.ui.widget.SettingsUi.dp(this, 84);
            fabNew.setLayoutParams(fm);
        }
    }

    private void setupStories() {
        View.OnTouchListener pull = new View.OnTouchListener() {
            float startY;
            boolean atTop;
            @Override public boolean onTouch(View v, MotionEvent e) {
                float dp = getResources().getDisplayMetrics().density;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startY = e.getY();
                        atTop = !rvList.canScrollVertically(-1);
                        break;
                    case MotionEvent.ACTION_MOVE: {
                        float dy = e.getY() - startY;
                        if (!storiesExpanded && atTop && dy > 56 * dp) {
                            setStoriesExpanded(true);
                            atTop = false;
                        } else if (storiesExpanded && dy < -40 * dp && !rvList.canScrollVertically(-1)) {
                            setStoriesExpanded(false);
                        }
                        break;
                    }
                    default:
                        break;
                }
                return false;
            }
        };
        rvList.setOnTouchListener(pull);
        emptyState.setOnTouchListener(pull);

        rvList.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView rv, int dx, int dy) {
                if (storiesExpanded && dy > 8) setStoriesExpanded(false);
            }
        });

        findViewById(R.id.txt_logo).setOnClickListener(v -> setStoriesExpanded(!storiesExpanded));

        buildBottomStack();
    }

    private void setStoriesExpanded(boolean expand) {
        if (expand == storiesExpanded) return;
        storiesExpanded = expand;
        final View bar = findViewById(R.id.stories_bar);
        final View logo = findViewById(R.id.txt_logo);
        final float density = getResources().getDisplayMetrics().density;
        final int target = expand ? (int) (STORIES_HEIGHT_DP * density) : 0;
        final int from = bar.getLayoutParams().height;
        final long duration = AnimUtils.isEnabled(this) ? 240 : 0;

        if (storiesAnimator != null) storiesAnimator.cancel();
        storiesAnimator = ValueAnimator.ofInt(from, target);
        storiesAnimator.setDuration(duration);
        storiesAnimator.addUpdateListener(a -> {
            bar.getLayoutParams().height = (Integer) a.getAnimatedValue();
            bar.requestLayout();
        });
        storiesAnimator.start();

        logo.animate().alpha(expand ? 0f : 1f).setDuration(duration).start();
        bar.animate().alpha(expand ? 1f : 0f).setDuration(duration).start();

        if (expand) reloadStories();
    }

    private void reloadStories() {
        if (!apiClient.isConfigured()) return;
        apiClient.getStories((ok, feed, error) -> {
            if (!ok || feed == null) return;
            storiesFeed = feed;
            renderStories();
        });
    }

    private void renderStories() {
        LinearLayout row = findViewById(R.id.stories_row);
        row.removeAllViews();
        if (storiesFeed == null) return;
        row.addView(buildStoryItem(storiesFeed.mine, true));
        for (StoryGroup g : storiesFeed.users) row.addView(buildStoryItem(g, false));
    }

    private View buildStoryItem(final StoryGroup g, final boolean own) {
        final float dp = getResources().getDisplayMetrics().density;
        final int accent = ContextCompat.getColor(this, R.color.accent);
        boolean hasStories = !g.stories.isEmpty();

        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        item.setMinimumWidth((int) (78 * dp));
        item.setPadding(0, (int) (8 * dp), 0, (int) (4 * dp));

        item.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        int boxSize = (int) (64 * dp);
        FrameLayout box = new FrameLayout(this);
        GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(boxSize * 0.3f);
        ring.setColor(Color.TRANSPARENT);
        int ringColor = !hasStories ? Color.TRANSPARENT : (g.allViewed ? 0xFF8A94A6 : accent);
        ring.setStroke((int) (2.5f * dp), ringColor);
        box.setBackground(ring);

        int inner = (int) (54 * dp);
        TextView initials = new TextView(this);
        initials.setGravity(Gravity.CENTER);
        initials.setTextColor(Color.WHITE);
        initials.setTextSize(18);
        initials.setTypeface(null, Typeface.BOLD);
        initials.setBackgroundResource(R.drawable.bg_avatar);
        String nm = g.name == null ? "" : g.name;
        initials.setText(nm.isEmpty() ? "?" : nm.substring(0, 1).toUpperCase());
        try { initials.getBackground().setTint(Color.parseColor(g.color)); } catch (Exception ignored) { }
        box.addView(initials, new FrameLayout.LayoutParams(inner, inner, Gravity.CENTER));

        final ImageView img = new ImageView(this);
        img.setVisibility(View.GONE);
        box.addView(img, new FrameLayout.LayoutParams(inner, inner, Gravity.CENTER));
        if (g.avatarUrl != null && !g.avatarUrl.isEmpty()) {
            AvatarLoader.load(apiClient.getBaseUrl() + g.avatarUrl, bmp -> {
                img.setImageBitmap(bmp);
                img.setVisibility(View.VISIBLE);
            });
        }

        if (own) {
            TextView plus = new TextView(this);
            plus.setText("+");
            plus.setGravity(Gravity.CENTER);
            plus.setTextColor(Color.WHITE);
            plus.setTextSize(16);
            plus.setTypeface(null, Typeface.BOLD);
            GradientDrawable plusBg = new GradientDrawable();
            plusBg.setShape(GradientDrawable.OVAL);
            plusBg.setColor(accent);
            plusBg.setStroke((int) (2 * dp), ContextCompat.getColor(this, R.color.bg2));
            plus.setBackground(plusBg);
            int ps = (int) (22 * dp);
            box.addView(plus, new FrameLayout.LayoutParams(ps, ps, Gravity.BOTTOM | Gravity.END));
            plus.setOnClickListener(v -> startStoryCreation());
        }
        item.addView(box, new LinearLayout.LayoutParams(boxSize, boxSize));

        TextView label = new TextView(this);
        label.setText(own ? getString(R.string.story_you) : nm);
        label.setTextColor(ContextCompat.getColor(this, R.color.text1));
        label.setTextSize(11);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        label.setMaxWidth((int) (72 * dp));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = (int) (4 * dp);
        item.addView(label, llp);

        item.setOnClickListener(v -> openStories(g, own));
        return item;
    }

    private void openStories(StoryGroup g, boolean own) {
        if (g.stories.isEmpty()) {
            if (own) startStoryCreation();
            return;
        }
        int n = g.stories.size();
        long[] ids = new long[n];
        String[] urls = new String[n];
        String[] types = new String[n];
        long[] times = new long[n];
        String[] privacy = new String[n];
        int start = -1;
        for (int i = 0; i < n; i++) {
            StoryGroup.Story s = g.stories.get(i);
            ids[i] = s.id;
            urls[i] = s.mediaUrl;
            types[i] = s.mediaType;
            times[i] = s.createdAtMs;
            privacy[i] = s.privacy;
            if (start < 0 && !s.viewed) start = i;
        }
        Intent intent = new Intent(this, StoryViewerActivity.class);
        intent.putExtra(StoryViewerActivity.EXTRA_USER_ID, g.userId);
        intent.putExtra(StoryViewerActivity.EXTRA_USER_NAME, own ? getString(R.string.story_you) : g.name);
        intent.putExtra(StoryViewerActivity.EXTRA_USER_COLOR, g.color);
        intent.putExtra(StoryViewerActivity.EXTRA_USER_AVATAR, g.avatarUrl);
        intent.putExtra(StoryViewerActivity.EXTRA_OWN, own);
        intent.putExtra(StoryViewerActivity.EXTRA_IDS, ids);
        intent.putExtra(StoryViewerActivity.EXTRA_URLS, urls);
        intent.putExtra(StoryViewerActivity.EXTRA_TYPES, types);
        intent.putExtra(StoryViewerActivity.EXTRA_TIMES, times);
        intent.putExtra(StoryViewerActivity.EXTRA_PRIVACY, privacy);
        intent.putExtra(StoryViewerActivity.EXTRA_START, Math.max(0, start));
        startActivity(intent);
    }

    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    private void buildBottomStack() {
        android.widget.FrameLayout content = findViewById(android.R.id.content);
        bottomStack = new android.widget.LinearLayout(this);
        bottomStack.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.BOTTOM);
        lp.setMargins(com.talksy.messenger.ui.widget.SettingsUi.dp(this, 16), 0, com.talksy.messenger.ui.widget.SettingsUi.dp(this, 16),
                com.talksy.messenger.ui.widget.SettingsUi.dp(this, 96));
        content.addView(bottomStack, lp);

        invitesBanner = pill(R.string.invites_banner, "add_contact", v -> startActivity(new android.content.Intent(this, InvitesActivity.class)));
        miniBar = pill(0, "mini_app", v -> startActivity(new android.content.Intent(this, MiniAppActivity.class).putExtra(MiniAppActivity.EXTRA_RESTORE, true)));
        bottomStack.addView(invitesBanner); bottomStack.addView(miniBar);
        invitesBanner.setVisibility(android.view.View.GONE); miniBar.setVisibility(android.view.View.GONE);

        android.widget.ImageView x = new android.widget.ImageView(this);
        com.talksy.messenger.data.IconManager.set(x, "close");
        x.setOnClickListener(v -> com.talksy.messenger.ui.MiniAppHost.close());
        miniBar.addView(x, 0, new android.widget.LinearLayout.LayoutParams(com.talksy.messenger.ui.widget.SettingsUi.dp(this, 22), com.talksy.messenger.ui.widget.SettingsUi.dp(this, 22)));
        android.widget.ImageView up = new android.widget.ImageView(this);
        up.setImageResource(R.drawable.ic_chevron_up);
        miniBar.addView(up, new android.widget.LinearLayout.LayoutParams(com.talksy.messenger.ui.widget.SettingsUi.dp(this, 22), com.talksy.messenger.ui.widget.SettingsUi.dp(this, 22)));
    }

    private android.widget.LinearLayout pill(int textRes, String icon, android.view.View.OnClickListener click) {
        android.widget.LinearLayout p = new android.widget.LinearLayout(this);
        p.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int pad = com.talksy.messenger.ui.widget.SettingsUi.dp(this, 14);
        p.setPadding(pad, pad / 2, pad, pad / 2);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(com.talksy.messenger.ui.widget.SettingsUi.dp(this, 24));
        g.setColor(androidx.core.content.ContextCompat.getColor(this, R.color.bg2));
        g.setStroke(1, androidx.core.content.ContextCompat.getColor(this, R.color.bg3));
        p.setBackground(g);
        p.setElevation(com.talksy.messenger.ui.widget.SettingsUi.dp(this, 4));
        android.widget.TextView t = new android.widget.TextView(this);
        t.setTag("label");
        if (textRes != 0) t.setText(textRes);
        t.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.text1)); t.setTextSize(14);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setPadding(pad / 2, 0, 0, 0);
        p.addView(t, new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        p.setOnClickListener(click);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, com.talksy.messenger.ui.widget.SettingsUi.dp(this, 46));
        lp.bottomMargin = com.talksy.messenger.ui.widget.SettingsUi.dp(this, 6);
        p.setLayoutParams(lp);
        return p;
    }

    private void updateBottomStack() {
        if (bottomStack == null) return;
        boolean mini = com.talksy.messenger.ui.MiniAppHost.isMinimized();
        miniBar.setVisibility(mini ? android.view.View.VISIBLE : android.view.View.GONE);
        if (mini) ((android.widget.TextView) miniBar.findViewWithTag("label")).setText(com.talksy.messenger.ui.MiniAppHost.get().title == null ? getString(R.string.miniapp_default_title) : com.talksy.messenger.ui.MiniAppHost.get().title);
        invitesBanner.setVisibility(pendingInvites > 0 ? android.view.View.VISIBLE : android.view.View.GONE);
        if (pendingInvites > 0) ((android.widget.TextView) invitesBanner.findViewWithTag("label")).setText(getString(R.string.invites_banner, pendingInvites));
    }

    private void loadInvites() {
        apiClient.getGroupInvites((ok, list, err) -> {
            pendingInvites = ok && list != null ? list.size() : 0;
            updateBottomStack();
        });
    }

    private void startStoryCreation() {
        if (storiesFeed != null && storiesFeed.mine.stories.size() >= 3) {
            Toast.makeText(this, R.string.story_limit, Toast.LENGTH_LONG).show();
            return;
        }
        new TDialog.Builder(this)
                .setItems(new CharSequence[]{com.talksy.messenger.data.Str.t(R.string.sc_camera), getString(R.string.story_photo), getString(R.string.story_video)},
                        (dialog, which) -> {
                            if (which == 0) storyCamera.launch(new Intent(this, StoryCameraActivity.class));
                            else pickStoryMedia.launch(which == 1 ? "image/*" : "video/*");
                        })
                .show();
    }

    /** Сначала выбираем аудиторию, потом загружаем и публикуем. */
    private void publishStory(android.net.Uri uri) {
        StoryAudienceSheet.show(this, apiClient, null, com.talksy.messenger.data.Str.t(R.string.sa_publish),
                (mode, allowed) -> publishStory(uri, mode, allowed));
    }

    private void publishStory(android.net.Uri uri, String mode, java.util.List<Long> allowed) {
        final MediaUploader.FileInfo info = MediaUploader.describe(this, uri);
        if (info.size > MediaUploader.MAX_FILE_BYTES) {
            Toast.makeText(this, getString(R.string.upload_too_big, MediaUploader.MAX_FILE_BYTES / (1024 * 1024)),
                    Toast.LENGTH_LONG).show();
            return;
        }
        final java.util.concurrent.atomic.AtomicBoolean cancelled = new java.util.concurrent.atomic.AtomicBoolean(false);
        final UploadProgressDialog dlg = new UploadProgressDialog(this, info.name, () -> cancelled.set(true));
        dlg.show();
        apiClient.uploadMediaStream(uri, info.name, info.mime, info.size, dlg::update, cancelled,
                (ok, media, error) -> {
                    if (!ok || media == null) {
                        dlg.dismiss();
                        if (!cancelled.get()) {
                            Toast.makeText(this, error != null ? error : getString(R.string.file_upload_failed),
                                    Toast.LENGTH_LONG).show();
                        }
                        return;
                    }
                    apiClient.createStory(media, mode, allowed, (ok2, v, error2) -> {
                        dlg.dismiss();
                        if (ok2) {
                            Toast.makeText(this, R.string.story_published, Toast.LENGTH_SHORT).show();
                            reloadStories();
                        } else {
                            Toast.makeText(this, error2 != null ? error2 : getString(R.string.error_generic),
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                });
    }

    private void showCreateMenu() {
        new TDialog.Builder(this)
                .setItems(new CharSequence[]{getString(R.string.fab_new_chat), getString(R.string.fab_new_group), getString(R.string.fab_new_channel), getString(R.string.fab_new_secret)}, (dialog, which) -> {
                    if (which == 0) {
                        startActivity(new Intent(this, NewChatActivity.class));
                    } else if (which == 2) {
                        startActivity(new Intent(this, CreateGroupActivity.class).putExtra(CreateGroupActivity.EXTRA_IS_CHANNEL, true));
                    } else if (which == 3) {
                        Intent si = new Intent(this, NewChatActivity.class);
                        si.putExtra("secret", true);
                        startActivity(si);
                    } else {
                        startActivity(new Intent(this, CreateGroupActivity.class));
                    }
                    AnimUtils.forward(this);
                })
                .show();
    }

    private void startNotificationServiceIfEnabled() {
        Prefs prefs = new Prefs(this);
        if (!prefs.getBool(Prefs.KEY_NOTIFICATIONS_ENABLED, true)) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                MessagePollService.start(this);
            } else {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        } else {
            MessagePollService.start(this);
        }
    }

    private static final String CRYPTO_TAG = "TalksyCrypto";

    private void ensureEncryptionKeyReady() {
        new Thread(() -> {
            try {
                com.talksy.messenger.net.CryptoManager.ensureKeyPairExists();
                Prefs prefs = new Prefs(this);
                if (!prefs.getBool("public_key_uploaded", false)) {
                    String pub = com.talksy.messenger.net.CryptoManager.getMyPublicKeyBase64();
                    apiClient.uploadPublicKey(pub, (ok, d, e) -> {
                        if (ok) {
                            prefs.putBool("public_key_uploaded", true);
                        } else {
                            android.util.Log.e(CRYPTO_TAG, getString(R.string.pubkey_upload_failed) + e);
                            showCryptoErrorDialog(getString(R.string.pubkey_not_uploaded), String.valueOf(e));
                        }
                    });
                }
            } catch (Exception ex) {

                android.util.Log.e(CRYPTO_TAG, getString(R.string.keygen_failed), ex);
                showCryptoErrorDialog(getString(R.string.keygen_create_failed), android.util.Log.getStackTraceString(ex));
            }
        }).start();
    }

    private long lastCryptoErrorDialogAt = 0;
    private void showCryptoErrorDialog(String title, String details) {
        long now = System.currentTimeMillis();
        if (now - lastCryptoErrorDialogAt < 10000) return;
        lastCryptoErrorDialogAt = now;
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            TextView tv = new TextView(this);
            tv.setText(details);
            tv.setTextIsSelectable(true);
            int pad = (int) (16 * getResources().getDisplayMetrics().density);
            tv.setPadding(pad, pad, pad, pad);
            android.widget.ScrollView scroll = new android.widget.ScrollView(this);
            scroll.addView(tv);
            new TDialog.Builder(this)
                    .setTitle(title)
                    .setView(scroll)
                    .setPositiveButton(getString(R.string.ok), null)
                    .show();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        setupProfileAvatar(findViewById(R.id.btn_profile));
        if (!searchMode) reloadList();
        ensureEncryptionKeyReady();
        updateTabs();
        refreshExtras(true);
        reloadStories();
        com.talksy.messenger.ui.MiniAppHost.setOnChange(this::updateBottomStack);
        updateBottomStack();
        loadInvites();
        if (getIntent().getBooleanExtra(EXTRA_ADD_STORY, false)) { getIntent().removeExtra(EXTRA_ADD_STORY); startStoryCreation(); }
        pollHandler.postDelayed(pollRunnable, POLL_INTERVAL_MS);
    }

    @Override
    protected void onPause() {
        super.onPause();
        pollHandler.removeCallbacks(pollRunnable);
        com.talksy.messenger.ui.MiniAppHost.setOnChange(null);
    }

    private void setupProfileAvatar(ImageButton btnProfile) {
        try {
            String color = new Prefs(this).get(Prefs.KEY_MY_COLOR, "#6366F1");
            btnProfile.getBackground().setTint(Color.parseColor(color));
        } catch (Exception ignored) {}
    }

    private boolean sameChatListSignature(List<ChatListItem> a, List<ChatListItem> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            ChatListItem x = a.get(i), y = b.get(i);
            if (x.id != y.id || x.isGroup != y.isGroup || x.lastMessageTime != y.lastMessageTime
                    || x.unreadCount != y.unreadCount || x.pinned != y.pinned || x.muted != y.muted
                    || !java.util.Objects.equals(x.name, y.name)
                    || !java.util.Objects.equals(x.lastMessage, y.lastMessage)) return false;
        }
        return true;
    }

    private List<ChatListItem> filterSecret(List<ChatListItem> in) {
        if (in == null) return null;
        List<ChatListItem> out = new ArrayList<>(in.size());
        for (ChatListItem it : in) {
            if (tab == 1) {
                if (!it.isGroup && com.talksy.messenger.data.SecretChats.isSecret(this, it.id)) out.add(it);
                continue;
            }
            if (!it.isGroup && com.talksy.messenger.data.SecretChats.hiddenFromMain(this, it.id)) continue;
            if (it.favorites) continue;
            out.add(it);
        }
        if (tab == 0 && !searchMode) {
            out.add(favoritesItem());
            java.util.Collections.sort(out, (a, b) -> {
                if (a.pinned != b.pinned) return a.pinned ? -1 : 1;
                return Long.compare(b.lastMessageTime, a.lastMessageTime);
            });
        }
        return out;
    }

    /** «Избранное» как обычный чат: время и текст берутся из последней записи, позиция в списке по времени. */
    private ChatListItem favoritesItem() {
        ChatListItem f = new ChatListItem();
        f.id = ChatListItem.FAVORITES_ID;
        f.favorites = true;
        f.isGroup = false;
        f.name = getString(R.string.favorites_title);
        f.colorHex = "#2F80ED";
        f.pinned = com.talksy.messenger.data.Favorites.isPinned(this);
        java.util.List<com.talksy.messenger.data.Favorites.Item> favs = com.talksy.messenger.data.Favorites.list(this);
        if (favs.isEmpty()) {
            f.lastMessage = getString(R.string.fav_row_empty);
            f.lastMessageTime = 0;
        } else {
            com.talksy.messenger.data.Favorites.Item x = favs.get(0);
            String t = x.text != null && !x.text.isEmpty() ? x.text : (x.mediaName != null && !x.mediaName.isEmpty() ? x.mediaName : getString(R.string.attach_file));
            f.lastMessage = t.replace('\n', ' ');
            f.lastMessageTime = com.talksy.messenger.data.Favorites.lastTime(this);
        }
        return f;
    }

    // ---- вкладки «Все чаты» / «Секретные», плашки и служебные чаты ----

    private int tab = 0;
    private final android.widget.LinearLayout[] tabBox = new android.widget.LinearLayout[2];
    private final TextView[] tabLabel = new TextView[2];
    private final TextView[] tabBadge = new TextView[2];
    private final int[] tabCount = new int[2];
    private android.widget.LinearLayout serviceBox, cardsHolder, secretBox, bdayHolder;
    private long lastExtras;
    private android.view.View tabBarView;

    private void setSearchChrome(boolean searching) {
        if (tabBarView == null) return;
        tabBarView.setVisibility(searching ? View.GONE : View.VISIBLE);
        serviceBox.setVisibility(searching || tab != 0 ? View.GONE : View.VISIBLE);
        secretBox.setVisibility(searching || tab != 1 ? View.GONE : View.VISIBLE);
    }

    private int dpx(float v) { return com.talksy.messenger.ui.widget.SettingsUi.dp(this, v); }

    private android.widget.LinearLayout makeTab(int idx, String title) {
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setGravity(android.view.Gravity.CENTER);
        box.setPadding(dpx(8), dpx(9), dpx(8), dpx(9));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(14);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        t.setSingleLine(true);
        box.addView(t);
        TextView bd = new TextView(this);
        bd.setTextSize(11);
        bd.setTextColor(android.graphics.Color.WHITE);
        bd.setTypeface(bd.getTypeface(), android.graphics.Typeface.BOLD);
        bd.setGravity(android.view.Gravity.CENTER);
        bd.setPadding(dpx(7), dpx(1), dpx(7), dpx(1));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(dpx(10));
        g.setColor(ContextCompat.getColor(this, R.color.accent));
        bd.setBackground(g);
        bd.setVisibility(View.GONE);
        android.widget.LinearLayout.LayoutParams bp = new android.widget.LinearLayout.LayoutParams(-2, -2);
        bp.setMarginStart(dpx(8));
        box.addView(bd, bp);
        tabLabel[idx] = t;
        tabBadge[idx] = bd;
        tabBox[idx] = box;
        box.setOnClickListener(v -> switchTab(idx));
        return box;
    }

    private void styleTabs() {
        int accent = ContextCompat.getColor(this, R.color.accent);
        for (int i = 0; i < 2; i++) {
            if (tabBox[i] == null) continue;
            boolean sel = i == tab;
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setCornerRadius(dpx(20));
            g.setColor(sel ? ((accent & 0x00FFFFFF) | 0x33000000) : 0);
            tabBox[i].setBackground(g);
            tabLabel[i].setTextColor(sel ? accent : ContextCompat.getColor(this, R.color.text2));
        }
    }

    private void updateTabs() {
        if (tabBox[0] == null) return;
        int cnt = 0;
        for (ChatListItem it : listItems) if (it.unreadCount > 0 && !it.muted) cnt++;
        tabCount[tab] = cnt;
        for (int i = 0; i < 2; i++) {
            int n = tabCount[i];
            tabBadge[i].setText(n > 99 ? "99+" : String.valueOf(n));
            tabBadge[i].setVisibility(n > 0 ? View.VISIBLE : View.GONE);
        }
        com.talksy.messenger.ui.widget.FloatingBottomNav.setBadge(this, 0, tabCount[0] + tabCount[1]);
    }

    private android.widget.LinearLayout buildServiceRow(String title, String icon, int c1, int c2, TextView[] sub, TextView[] badge) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(this);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(dpx(12), dpx(9), dpx(12), dpx(9));
        row.setBackgroundResource(R.drawable.ripple_item);
        TextView ic = new TextView(this);
        ic.setGravity(android.view.Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{c1, c2});
        g.setCornerRadius(dpx(21));
        ic.setBackground(g);
        com.talksy.messenger.data.IconManager.set(ic, icon, 22, android.graphics.Color.WHITE);
        row.addView(ic, new android.widget.LinearLayout.LayoutParams(dpx(42), dpx(42)));
        android.widget.LinearLayout tx = new android.widget.LinearLayout(this);
        tx.setOrientation(android.widget.LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(ContextCompat.getColor(this, R.color.text1));
        t.setTextSize(15);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        tx.addView(t);
        TextView st = new TextView(this);
        st.setTextColor(ContextCompat.getColor(this, R.color.text2));
        st.setTextSize(13);
        st.setSingleLine(true);
        st.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tx.addView(st);
        android.widget.LinearLayout.LayoutParams tp = new android.widget.LinearLayout.LayoutParams(0, -2, 1f);
        tp.setMarginStart(dpx(11));
        row.addView(tx, tp);
        TextView bd = new TextView(this);
        bd.setTextSize(12);
        bd.setTextColor(android.graphics.Color.WHITE);
        bd.setTypeface(bd.getTypeface(), android.graphics.Typeface.BOLD);
        bd.setGravity(android.view.Gravity.CENTER);
        bd.setMinWidth(dpx(22));
        bd.setPadding(dpx(7), dpx(2), dpx(7), dpx(2));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dpx(12));
        bg.setColor(ContextCompat.getColor(this, R.color.accent));
        bd.setBackground(bg);
        bd.setVisibility(View.GONE);
        row.addView(bd);
        sub[0] = st;
        badge[0] = bd;
        AnimUtils.pressScale(row);
        return row;
    }

    private void buildTabs() {
        View anchor = findViewById(R.id.row_archive_preview);
        if (anchor == null || !(anchor.getParent() instanceof android.view.ViewGroup)) return;
        android.view.ViewGroup parent = (android.view.ViewGroup) anchor.getParent();
        int at = parent.indexOfChild(anchor);

        android.widget.LinearLayout bar = new android.widget.LinearLayout(this);
        bar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        bar.setBackgroundResource(R.drawable.bg_pill);
        bar.setPadding(dpx(4), dpx(4), dpx(4), dpx(4));
        bar.addView(makeTab(0, getString(R.string.tab_all_chats)), new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        bar.addView(makeTab(1, getString(R.string.tab_secret)), new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.LinearLayout.LayoutParams bp = new android.widget.LinearLayout.LayoutParams(-1, -2);
        bp.setMargins(dpx(12), dpx(8), dpx(12), 0);
        parent.addView(bar, at++, bp);
        tabBarView = bar;
        styleTabs();

        serviceBox = new android.widget.LinearLayout(this);
        serviceBox.setOrientation(android.widget.LinearLayout.VERTICAL);
        bdayHolder = new android.widget.LinearLayout(this);
        bdayHolder.setOrientation(android.widget.LinearLayout.VERTICAL);
        bdayHolder.setVisibility(View.GONE);
        serviceBox.addView(bdayHolder, new android.widget.LinearLayout.LayoutParams(-1, -2));
        cardsHolder = new android.widget.LinearLayout(this);
        cardsHolder.setOrientation(android.widget.LinearLayout.VERTICAL);
        cardsHolder.setVisibility(View.GONE);
        serviceBox.addView(cardsHolder, new android.widget.LinearLayout.LayoutParams(-1, -2));

        TextView[] sub = new TextView[1], badge = new TextView[1];
        parent.addView(serviceBox, at++, new android.view.ViewGroup.LayoutParams(-1, -2));

        secretBox = new android.widget.LinearLayout(this);
        secretBox.setOrientation(android.widget.LinearLayout.VERTICAL);
        secretBox.setVisibility(View.GONE);
        android.widget.LinearLayout nw = buildServiceRow(getString(R.string.fab_new_secret), "secure_chat", 0xFF22C55E, 0xFF059669, sub, badge);
        sub[0].setText(R.string.secret_tab_hint);
        nw.setOnClickListener(v -> {
            Intent i = new Intent(this, NewChatActivity.class);
            i.putExtra("secret", true);
            startActivity(i);
            AnimUtils.forward(this);
        });
        secretBox.addView(nw, new android.widget.LinearLayout.LayoutParams(-1, -2));
        parent.addView(secretBox, at, new android.view.ViewGroup.LayoutParams(-1, -2));
        refreshService();
    }

    private void switchTab(int t) {
        if (t == tab) return;
        tab = t;
        styleTabs();
        serviceBox.setVisibility(t == 0 ? View.VISIBLE : View.GONE);
        secretBox.setVisibility(t == 1 ? View.VISIBLE : View.GONE);
        listItems.clear();
        listAdapter.notifyDataSetChanged();
        updateTabs();
        reloadList();
    }

    private void refreshService() {
        // строки «Избранное» и «Уведомления» больше не закреплены над списком
    }

    /** Служебные данные: уведомления, плашки безопасности. Запросы идут не чаще раза в 20 секунд. */
    private boolean celebrating;

    /** Праздничное поздравление для именинника: открывается один раз, как только рассылка дошла до устройства. */
    private void maybeCelebrate() {
        if (celebrating || isFinishing()) return;
        com.talksy.messenger.data.Notices.Item it = com.talksy.messenger.data.Notices.pendingCelebration(this);
        if (it == null) return;
        celebrating = true;
        if (it.secret) CelebrationActivity.launch(this, it.id, "", getString(R.string.celebrate_secret_body), it.age, it.username, it.giftId, false);
        else CelebrationActivity.launch(this, it.id, it.title, it.body, it.age, it.username, it.giftId, false);
        pollHandler.postDelayed(() -> celebrating = false, 3000);
    }

    private void refreshExtras(boolean force) {
        refreshService();
        maybeCelebrate();
        if (cardsHolder != null) {
            com.talksy.messenger.ui.widget.NoticeCards.refresh(this, apiClient, cardsHolder, force);
        }
        if (bdayHolder != null) com.talksy.messenger.ui.widget.BirthdayStrip.refresh(this, apiClient, bdayHolder, force);
        long now = System.currentTimeMillis();
        if (!force && now - lastExtras < 20_000) return;
        lastExtras = now;
        com.talksy.messenger.data.Notices.refresh(this, apiClient, () -> { if (!isFinishing()) { refreshService(); maybeCelebrate(); } });
    }

    private void refreshSecretRow() {
        updateTabs();
        refreshExtras(false);
    }

    private void reloadList() {
        com.talksy.messenger.sync.LegacySync.get(this).run();

        try {
            LocalDb local = LocalDb.get(this);

            com.talksy.messenger.data.SecretChats.discover(this);
            List<ChatListItem> cached = filterSecret(local.getChatList(false));

            if (cached != null && !cached.isEmpty()) {
                listItems.clear();
                listItems.addAll(cached);
                listAdapter.notifyDataSetChanged();
                showEmpty(false);
            }

        } catch (Exception e) {
            e.printStackTrace();
        }

        if (!apiClient.isConfigured()) {
            showEmpty(listItems.isEmpty());
            return;
        }

        apiClient.getChats((okC, chats, errC) -> apiClient.getMyGroups((okG, groups, errG) -> {

            List<ChatListItem> merged = new ArrayList<>();

            if (okC && chats != null) {
                for (Chat c : chats) {
                    merged.add(ChatListItem.fromChat(c));

                    android.util.Log.d(
                            "TALKSY_DEBUG",
                            "CHAT id=" + c.peerUserId +
                            " name=" + c.peerName +
                            " avatar=" + c.peerAvatarUrl +
                            " last=" + c.lastMessage
                    );

                }
            }

            LocalDb local = LocalDb.get(this);

            // если один из двух запросов не удался — берём эту часть списка из локальной БД, а не теряем её
            if (!(okC && chats != null) || !(okG && groups != null)) {
                try {
                    for (ChatListItem it : local.getChatList(false)) {
                        if (it.isGroup ? !(okG && groups != null) : !(okC && chats != null)) merged.add(it);
                    }
                } catch (Exception ignored) {}
            }

            if ((okC && chats != null) || (okG && groups != null)) {
                local.seedLegacyChats(okC ? chats : null, okG ? groups : null, false);
            }

            if (okG && groups != null) {

                for (Group g : groups) {
                    merged.add(ChatListItem.fromGroup(g));

                    android.util.Log.d(
                            "TALKSY_DEBUG",
                            "GROUP id=" + g.id +
                            " name=" + g.name +
                            " avatar=" + g.avatarUrl +
                            " last=" + g.lastMessage
                    );
                }
            }

            com.talksy.messenger.data.SecretChats.discover(this);
            merged = filterSecret(merged);
            refreshSecretRow();

            java.util.HashSet<String> seenChats = new java.util.HashSet<>();
            java.util.List<ChatListItem> uniqueMerged = new java.util.ArrayList<>();

            for (ChatListItem item : merged) {
                String key = item.hashCode() + "";
                if (seenChats.add(key)) {
                    uniqueMerged.add(item);
                }
            }

            merged = uniqueMerged;

            merged.sort((a, b) -> {
                if (a.pinned != b.pinned)
                    return a.pinned ? -1 : 1;

                return Long.compare(b.lastMessageTime, a.lastMessageTime);
            });

            java.util.LinkedHashMap<String, ChatListItem> unique = new java.util.LinkedHashMap<>();

            for (ChatListItem item : merged) {
                String key;

                key = (item.isGroup ? "group:" : "user:") + item.id;

                unique.put(key, item);
            }

            merged.clear();
            merged.addAll(unique.values());

            android.util.Log.d(
                    "TALKSY_DEBUG",
                    "FINAL LIST SIZE=" + merged.size()
            );

            android.util.Log.d(
                    "TALKSY_DEBUG",
                    "DEDUP SIZE=" + merged.size()
            );

            if (!sameChatListSignature(listItems, merged)) {

                android.util.Log.d(
                        "TALKSY_DEBUG",
                        "SERVER MERGED SIZE=" + merged.size()
                        + " OLD SIZE=" + listItems.size()
                );

                if (merged.isEmpty() && !listItems.isEmpty()) {
                    android.util.Log.d(
                            "TALKSY_DEBUG",
                            "IGNORE EMPTY SERVER LIST"
                    );
                } else {

                    java.util.HashSet<String> current = new java.util.HashSet<>();

                    for (ChatListItem item : merged) {
                        current.add(item.hashCode() + "");
                    }

                    listItems.clear();
                    listItems.addAll(merged);

                    listAdapter.notifyDataSetChanged();
                }
            }

            showEmpty(listItems.isEmpty());

        }));

        loadArchivePreview();
    }

    private void loadArchivePreview() {
        android.view.View rowArchive = findViewById(R.id.row_archive_preview);
        TextView txtPreview = findViewById(R.id.txt_archive_preview);
        TextView txtCount = findViewById(R.id.txt_archive_count);

        apiClient.getChats(true, (okC, chats, errC) -> apiClient.getMyGroups(true, (okG, groups, errG) -> {
            List<String> names = new ArrayList<>();
            int count = 0;
            if (okC && chats != null) { for (Chat c : chats) names.add(c.peerName); count += chats.size(); }
            if (okG && groups != null) { for (Group g : groups) names.add(g.name); count += groups.size(); }

            if (count == 0) {
                rowArchive.setVisibility(android.view.View.GONE);
                return;
            }
            rowArchive.setVisibility(android.view.View.VISIBLE);
            txtPreview.setText(android.text.TextUtils.join(", ", names));
            txtCount.setText(String.valueOf(count));
            rowArchive.setOnClickListener(v -> {
                startActivity(new Intent(this, ArchivedActivity.class));
                AnimUtils.forward(this);
            });
        }));
    }

    private void showEmpty(boolean empty) {
        updateTabs();
        emptyState.setVisibility(empty ? android.view.View.VISIBLE : android.view.View.GONE);
        rvList.setVisibility(android.view.View.VISIBLE);
    }

    private void openItem(ChatListItem it) {
        if (it.favorites) {
            startActivity(new Intent(this, FavoritesActivity.class));
            AnimUtils.forward(this);
            return;
        }
        if (it.isGroup) {
            Intent i = new Intent(this, GroupChatActivity.class);
            i.putExtra("group_id", it.id);
            i.putExtra("group_name", it.name);
            i.putExtra("my_role", it.myRole);
            i.putExtra("admin_only_mode", it.adminOnlyMode);
            startActivity(i);
        } else {
            Intent i = new Intent(this, ChatActivity.class);
            i.putExtra("peer_id", it.id);
            i.putExtra("peer_name", it.name);
            i.putExtra("peer_color", it.colorHex);
            i.putExtra("peer_avatar_url", it.avatarUrl);
            if (tab == 1) i.putExtra("secret", true);
            startActivity(i);
        }
        AnimUtils.forward(this);
    }

    private void showItemMenu(ChatListItem it) {
        if (it.favorites) {
            new TDialog.Builder(this)
                    .setTitle(it.name)
                    .setItems(new CharSequence[]{it.pinned ? getString(R.string.chat_unpin) : getString(R.string.chat_pin)}, (dialog, which) -> {
                        com.talksy.messenger.data.Favorites.setPinned(this, !it.pinned);
                        reloadList();
                    })
                    .show();
            return;
        }
        if (tab == 1 && !it.isGroup) {
            new TDialog.Builder(this)
                    .setTitle(it.name)
                    .setItems(new CharSequence[]{getString(R.string.secret_delete)}, (dialog, which) -> {
                        com.talksy.messenger.data.SecretChats.remove(this, it.id);
                        reloadList();
                    })
                    .show();
            return;
        }
        String peerType = it.isGroup ? "group" : "user";
        java.util.List<String> options = new java.util.ArrayList<>(java.util.Arrays.asList(
                it.pinned ? getString(R.string.chat_unpin) : getString(R.string.chat_pin),
                getString(R.string.chat_archive),
                it.muted ? getString(R.string.notif_enable) : getString(R.string.notif_disable)));
        int deleteIndex = -1;
        if (!it.isGroup) { deleteIndex = options.size(); options.add(getString(R.string.chat_delete)); }
        final int delIdx = deleteIndex;
        new TDialog.Builder(this)
                .setTitle(it.name)
                .setItems(options.toArray(new CharSequence[0]), (dialog, which) -> {
                    if (which == 0) {
                        apiClient.setChatState(peerType, it.id, !it.pinned, null, null, (ok, d, e) -> reloadList());
                    } else if (which == 1) {
                        apiClient.setChatState(peerType, it.id, null, true, null, (ok, d, e) -> reloadList());
                    } else if (which == 2) {
                        apiClient.setChatState(peerType, it.id, null, null, !it.muted, (ok, d, e) -> reloadList());
                    } else if (which == delIdx) {
                        confirmDeleteChat(it);
                    }
                })
                .show();
    }

    private void confirmDeleteChat(ChatListItem it) {
        CharSequence[] opts = {getString(R.string.chat_delete_for_me), getString(R.string.chat_delete_for_everyone)};
        new TDialog.Builder(this)
                .setTitle(R.string.chat_delete)
                .setItems(opts, (d, which) -> apiClient.deleteChat(it.id, which == 1, (ok, v, e) -> {
                    if (ok) reloadList();
                    else Toast.makeText(this, e != null ? e : getString(R.string.error_generic), Toast.LENGTH_LONG).show();
                }))
                .show();
    }

    private void scheduleSearch(String query) {
        if (pendingSearch != null) debounceHandler.removeCallbacks(pendingSearch);
        pendingSearch = () -> runSearch(query);
        debounceHandler.postDelayed(pendingSearch, 350);
    }

    private void runSearch(String query) {
        String q = query.trim();
        if (EasterEggs.handle(this, q)) { inpSearch.setText(""); return; }
        if (q.isEmpty()) {
            searchMode = false;
            setSearchChrome(false);
            rvList.setAdapter(listAdapter);
            reloadList();
            return;
        }
        searchMode = true;
        setSearchChrome(true);

        apiClient.searchUsers(q, (okU, users, errU) -> apiClient.searchGroups(q, (okG, groups, errG) -> {
            searchItems.clear();
            if (okU && users != null) for (User u : users) searchItems.add(SearchItem.fromUser(u));
            if (okG && groups != null) for (Group g : groups) searchItems.add(SearchItem.fromGroup(g));
            rvList.setAdapter(searchAdapter);
            searchAdapter.notifyDataSetChanged();
            showEmpty(searchItems.isEmpty());
            if (searchItems.isEmpty()) android.widget.Toast.makeText(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_133fdd2a), android.widget.Toast.LENGTH_SHORT).show();
        }));
    }

    private void openSearchItem(SearchItem it) {
        if (it.isGroup) {
            if (it.myRole != null) {
                Intent i = new Intent(this, GroupChatActivity.class);
                i.putExtra("group_id", it.id);
                i.putExtra("group_name", it.name);
                i.putExtra("my_role", it.myRole);
                startActivity(i);
                AnimUtils.forward(this);
            } else {

                Intent i = new Intent(this, GroupChatActivity.class);
                i.putExtra("group_id", it.id);
                i.putExtra("group_name", it.name);
                startActivity(i);
                AnimUtils.forward(this);
            }
        } else {
            Intent i = new Intent(this, ChatActivity.class);
            i.putExtra("peer_id", it.id);
            i.putExtra("peer_name", it.name);
            i.putExtra("peer_color", it.colorHex);
            i.putExtra("peer_avatar_url", it.avatarUrl);
            startActivity(i);
            AnimUtils.forward(this);
        }
    }
}
