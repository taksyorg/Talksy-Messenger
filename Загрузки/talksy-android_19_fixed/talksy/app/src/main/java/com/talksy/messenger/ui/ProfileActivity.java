package com.talksy.messenger.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.R;
import com.talksy.messenger.auth.EmailActivity;
import com.talksy.messenger.data.Prefs;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.AvatarLoader;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class ProfileActivity extends BaseActivity {
    @Override protected boolean listensForCalls() { return true; }

    private Prefs prefs;
    private ApiClient apiClient;
    private TextView avatarInitials;
    private ImageView avatarImg;

    private final ActivityResultLauncher<String> pickImage =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) openEditor(uri, "image");
            });
    private final ActivityResultLauncher<String> pickVideo =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) openEditor(uri, "video");
            });
    private final ActivityResultLauncher<Intent> editor =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), res -> {
                if (res.getResultCode() == RESULT_OK && res.getData() != null) onEdited(res.getData());
            });
    private final ActivityResultLauncher<String> pickAudio =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) uploadAudioTrack(uri);
            });
    private AvatarVideo avatarVideo;

    // Канал и музыка профиля — эндпоинты уже на сервере (profile_extras.py), тут только UI.
    private TextView txtExtrasChannelValue, txtExtrasMusicValue;
    private com.talksy.messenger.data.model.ProfileExtras myExtras;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);
        com.talksy.messenger.ui.widget.FloatingBottomNav.attach(this, 4);
        findViewById(R.id.frame_avatar).post(() -> avatarVideo = AvatarVideo.attach(this, (android.view.ViewGroup) findViewById(R.id.frame_avatar), com.talksy.messenger.data.Accounts.currentUserId(this)));

        prefs = new Prefs(this);
        apiClient = new ApiClient(this);

        android.widget.LinearLayout pr = findViewById(R.id.profile_root);
        android.widget.LinearLayout giftsHolder = new android.widget.LinearLayout(this);
        giftsHolder.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams glp = new android.widget.LinearLayout.LayoutParams(-1, -2);
        glp.topMargin = EconomyUi.dp(this, 14);
        int at = pr.indexOfChild(findViewById(R.id.txt_change_photo)) + 1;
        pr.addView(giftsHolder, Math.max(0, at), glp);
        GiftFlow.attachSection(this, apiClient, giftsHolder, com.talksy.messenger.data.Accounts.currentUserId(this), true);

        addProfileExtrasSection(pr, pr.indexOfChild(giftsHolder) + 1);

        FrameLayout frameAvatar = findViewById(R.id.frame_avatar);
        avatarInitials = findViewById(R.id.txt_avatar);
        avatarImg = findViewById(R.id.img_avatar);
        com.talksy.messenger.data.AvatarShape.round(avatarImg);
        TextView txtChangePhoto = findViewById(R.id.txt_change_photo);
        EditText inpName = findViewById(R.id.inp_name);
        EditText inpHandle = findViewById(R.id.inp_handle);
        EditText inpBio = findViewById(R.id.inp_bio);
        TextView txtPhone = findViewById(R.id.txt_phone);
        TextView txtEmail = findViewById(R.id.txt_email);
        android.widget.Switch switchHidePhone = findViewById(R.id.switch_hide_phone);
        android.widget.Switch switchHideHandle = findViewById(R.id.switch_hide_handle);
        android.widget.Switch switchHideLastSeen = findViewById(R.id.switch_hide_last_seen);
        ImageButton btnBack = findViewById(R.id.btn_back);
        android.widget.Button btnSave = findViewById(R.id.btn_save);
        View btnLogout = findViewById(R.id.btn_logout_row);
        AnimUtils.pressScale(btnSave);
        AnimUtils.pressScale(btnLogout);

        String name = prefs.get(Prefs.KEY_MY_NAME, "");
        String handle = prefs.get(Prefs.KEY_MY_HANDLE, "");
        String bio = prefs.get(Prefs.KEY_MY_BIO, "");
        String color = prefs.get(Prefs.KEY_MY_COLOR, "#6366F1");
        String avatarUrl = prefs.get(Prefs.KEY_MY_AVATAR_URL, "");

        avatarInitials.setText(initials(name));
        try { avatarInitials.getBackground().setTint(Color.parseColor(color)); } catch (Exception ignored) {}
        if (!avatarUrl.isEmpty()) {
            AvatarLoader.load(apiClient.getBaseUrl() + avatarUrl, bmp -> {
                avatarImg.setImageBitmap(bmp);
                avatarImg.setVisibility(android.view.View.VISIBLE);
            });
        }

        inpName.setText(name);
        inpHandle.setText(handle);
        inpBio.setText(bio);
        txtPhone.setText(prefs.get(Prefs.KEY_PHONE, ""));
        txtEmail.setText(prefs.get(Prefs.KEY_EMAIL, ""));

        apiClient.getProfile((ok, user, error) -> {
            if (ok && user != null) {

                if (user.phone != null && !user.phone.isEmpty()) txtPhone.setText(user.phone);
                txtEmail.setText(user.email != null && !user.email.isEmpty() ? user.email : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_55b7369d));
                switchHidePhone.setChecked(user.hidePhone);
                switchHideHandle.setChecked(user.hideHandle);
                switchHideLastSeen.setChecked(user.hideLastSeen);
            }
        });

        View rowPhone = findViewById(R.id.row_phone);
        if (rowPhone != null) rowPhone.setOnClickListener(v -> NumberChange.showMenu(this, apiClient, txtPhone.getText().toString(), () -> recreate()));

        View.OnClickListener openPicker = v -> showPhotoMenu();
        frameAvatar.setOnClickListener(openPicker);
        txtChangePhoto.setOnClickListener(openPicker);

        btnBack.setOnClickListener(v -> { finish(); AnimUtils.back(this); });

        ImageButton btnQr = findViewById(R.id.btn_qr);
        if (btnQr != null) {
            btnQr.setOnClickListener(v -> showQrSheet(inpHandle.getText().toString()));
            AnimUtils.pressScale(btnQr);
        }


        for (int id : new int[]{R.id.switch_hide_phone, R.id.switch_hide_handle, R.id.switch_hide_last_seen}) {
            android.view.View sw = findViewById(id);
            if (sw != null && sw.getParent() instanceof android.view.View) ((android.view.View) sw.getParent()).setVisibility(android.view.View.GONE);
        }

        try {

            android.widget.LinearLayout profileRoot = findViewById(R.id.profile_root);
            long myId = com.talksy.messenger.data.Accounts.currentUserId(this);
            android.view.View logout = findViewById(R.id.row_logout);
            int logoutIndex = logout != null ? profileRoot.indexOfChild(logout) : -1;

            android.widget.LinearLayout holder = new android.widget.LinearLayout(this);
            holder.setOrientation(android.widget.LinearLayout.VERTICAL);

            profileRoot.addView(holder, logoutIndex >= 0 ? logoutIndex : profileRoot.getChildCount());

            com.talksy.messenger.ui.ProfileStories.attach(this, holder, myId, null, true);
            addBirthdayRow(holder);
            android.widget.TextView myBadges = new android.widget.TextView(this);
            myBadges.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.text1));
            myBadges.setTextSize(15);
            myBadges.setGravity(android.view.Gravity.CENTER);
            myBadges.setPadding(0, com.talksy.messenger.ui.widget.SettingsUi.dp(this, 10), 0, com.talksy.messenger.ui.widget.SettingsUi.dp(this, 10));
            holder.addView(myBadges, 0);
            myBadges.setVisibility(android.view.View.GONE);
            Runnable showMine = () -> {
                java.util.List<String> mine = com.talksy.messenger.data.BadgeStore.cached(myId);
                if (mine.isEmpty()) return;
                myBadges.setText(com.talksy.messenger.data.BadgeStore.decorate(this, getString(R.string.badges_mine) + " ", mine, 0, 22));
                myBadges.setVisibility(android.view.View.VISIBLE);
                myBadges.setOnClickListener(v -> com.talksy.messenger.data.BadgeStore.showList(this, getString(R.string.badges_mine), mine));
            };
            if (com.talksy.messenger.data.BadgeStore.has(myId)) showMine.run();
            else com.talksy.messenger.data.BadgeStore.load(this, myId, showMine);
        } catch (Throwable t) {
            android.util.Log.e("Talksy", "ProfileStories.attach failed", t);
        }
        AnimUtils.pressScale(frameAvatar);
        AnimUtils.pressScale(btnBack);

        btnSave.setOnClickListener(v -> {
            String newName = inpName.getText().toString().trim();
            String newHandle = inpHandle.getText().toString().trim();
            String newBio = inpBio.getText().toString().trim();
            boolean hidePhone = switchHidePhone.isChecked();
            boolean hideHandle = switchHideHandle.isChecked();
            boolean hideLastSeen = switchHideLastSeen.isChecked();

            btnSave.setEnabled(false);
            apiClient.updateProfile(newName, newHandle, newBio, null, hidePhone, hideHandle, hideLastSeen, (ok, user, error) -> {
                btnSave.setEnabled(true);
                if (ok) {
                    Toast.makeText(this, R.string.save, Toast.LENGTH_SHORT).show();
                    finish();
                } else {
                    Toast.makeText(this, error != null ? error : getString(R.string.profile_save_failed), Toast.LENGTH_LONG).show();
                }
            });
        });

        btnLogout.setOnClickListener(v -> new com.talksy.messenger.ui.TDialog.Builder(this)
                .setIcon(R.mipmap.ic_launcher)
                .setTitle(R.string.logout)
                .setMessage(R.string.logout_confirm)
                .setPositiveButton(R.string.logout, (d, w) -> {
                    com.talksy.messenger.net.MessagePollService.stop(this);
                    com.talksy.messenger.sync.SyncManager.get(this).stop();
                    com.talksy.messenger.sync.LocalDb.wipe(this);
                    prefs.clearSession();
                    com.talksy.messenger.data.Accounts.resetMemoryCaches();
                    Intent i = new Intent(this, EmailActivity.class);
                    i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                    AnimUtils.forward(this);
                    finish();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }

    // Настоящий сканируемый QR-код требует отдельной библиотеки (например, ZXing), которой
    // пока нет в проекте — показываем username текстом с кнопкой "Скопировать", как и в
    // профиле собеседника (UserProfileActivity).
    private void showQrSheet(String handle) {
        new com.talksy.messenger.ui.TDialog.Builder(this)
                .setTitle(R.string.profile_qr_title)
                .setMessage((handle == null ? "" : handle) + "\n\n" + getString(R.string.profile_qr_note))
                .setPositiveButton(R.string.profile_qr_copy, (d, w) -> {
                    android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("handle", handle));
                    Toast.makeText(this, R.string.profile_qr_copied, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void addProfileExtrasSection(android.widget.LinearLayout pr, int insertAt) {
        android.widget.LinearLayout card = EconomyUi.card(this);
        card.addView(EconomyUi.text(this, getString(R.string.profile_extras_section), 13, R.color.text2, true));
        android.widget.LinearLayout table = EconomyUi.table(this);
        card.addView(table);
        pr.addView(card, Math.max(0, insertAt));

        android.widget.LinearLayout rowChannel = EconomyUi.row(this);
        rowChannel.setPadding(EconomyUi.dp(this, 14), EconomyUi.dp(this, 12), EconomyUi.dp(this, 14), EconomyUi.dp(this, 12));
        rowChannel.setClickable(true); rowChannel.setFocusable(true);
        rowChannel.setBackground(androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ripple_item));
        android.widget.TextView tLabel1 = EconomyUi.text(this, getString(R.string.profile_channel_label), 14, R.color.text1, false);
        android.widget.LinearLayout.LayoutParams lp1 = new android.widget.LinearLayout.LayoutParams(0, -2, 1f);
        tLabel1.setLayoutParams(lp1);
        txtExtrasChannelValue = EconomyUi.text(this, "…", 13, R.color.text2, false);
        rowChannel.addView(tLabel1);
        rowChannel.addView(txtExtrasChannelValue);
        rowChannel.setOnClickListener(v -> showChannelPickerDialog());
        table.addView(rowChannel);

        View div = new View(this);
        div.setBackgroundColor(EconomyUi.color(this, R.color.bg4));
        table.addView(div, new android.widget.LinearLayout.LayoutParams(-1, 1));

        android.widget.LinearLayout rowMusic = EconomyUi.row(this);
        rowMusic.setPadding(EconomyUi.dp(this, 14), EconomyUi.dp(this, 12), EconomyUi.dp(this, 14), EconomyUi.dp(this, 12));
        rowMusic.setClickable(true); rowMusic.setFocusable(true);
        rowMusic.setBackground(androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ripple_item));
        android.widget.TextView tLabel2 = EconomyUi.text(this, getString(R.string.profile_music_now_playing), 14, R.color.text1, false);
        tLabel2.setLayoutParams(new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        txtExtrasMusicValue = EconomyUi.text(this, "…", 13, R.color.text2, false);
        rowMusic.addView(tLabel2);
        rowMusic.addView(txtExtrasMusicValue);
        rowMusic.setOnClickListener(v -> showMusicManagerDialog());
        table.addView(rowMusic);

        View div2 = new View(this);
        div2.setBackgroundColor(EconomyUi.color(this, R.color.bg4));
        table.addView(div2, new android.widget.LinearLayout.LayoutParams(-1, 1));

        android.widget.LinearLayout rowPrivacy = EconomyUi.row(this);
        rowPrivacy.setPadding(EconomyUi.dp(this, 14), EconomyUi.dp(this, 12), EconomyUi.dp(this, 14), EconomyUi.dp(this, 12));
        rowPrivacy.setClickable(true); rowPrivacy.setFocusable(true);
        rowPrivacy.setBackground(androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ripple_item));
        android.widget.TextView tLabel3 = EconomyUi.text(this, getString(R.string.profile_hide_channel) + " / " + getString(R.string.profile_hide_music), 12, R.color.text2, false);
        tLabel3.setLayoutParams(new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        rowPrivacy.addView(tLabel3);
        rowPrivacy.setOnClickListener(v -> showExtrasPrivacyDialog());
        table.addView(rowPrivacy);

        loadMyExtras();
    }

    private void loadMyExtras() {
        apiClient.getProfileExtras(com.talksy.messenger.data.Accounts.currentUserId(this), (ok, ex, err) -> {
            if (ex == null) return;
            myExtras = ex;
            refreshExtrasRows();
        });
    }

    private void refreshExtrasRows() {
        if (myExtras == null) return;
        txtExtrasChannelValue.setText(myExtras.channel != null ? myExtras.channel.name : getString(R.string.profile_channel_pick));
        if (!myExtras.music.isEmpty()) {
            com.talksy.messenger.data.model.ProfileExtras.Track t = myExtras.music.get(0);
            txtExtrasMusicValue.setText(t.title.isEmpty() ? t.url : t.title);
        } else {
            txtExtrasMusicValue.setText(R.string.profile_music_add);
        }
    }

    private void showChannelPickerDialog() {
        apiClient.getMyGroups(false, (ok, groups, err) -> {
            java.util.List<com.talksy.messenger.data.model.Group> owned = new java.util.ArrayList<>();
            if (groups != null) {
                for (com.talksy.messenger.data.model.Group g : groups) if (g.isChannel && g.canManage()) owned.add(g);
            }
            boolean hasLinked = myExtras != null && myExtras.channel != null;
            int extra = hasLinked ? 1 : 0;
            CharSequence[] items = new CharSequence[owned.size() + extra];
            for (int i = 0; i < owned.size(); i++) items[i] = owned.get(i).name;
            if (hasLinked) items[owned.size()] = getString(R.string.profile_channel_unlink);
            if (owned.isEmpty() && !hasLinked) {
                Toast.makeText(this, R.string.profile_channel_none_owned, Toast.LENGTH_LONG).show();
                return;
            }
            new com.talksy.messenger.ui.TDialog.Builder(this)
                    .setTitle(R.string.profile_channel_pick)
                    .setItems(items, (d, which) -> {
                        if (hasLinked && which == owned.size()) {
                            apiClient.setProfileChannel(null, (ok2, v, err2) -> {
                                Toast.makeText(this, ok2 ? getString(R.string.profile_channel_unlinked) : (err2 != null ? err2 : getString(R.string.error_generic)), Toast.LENGTH_LONG).show();
                                if (ok2) loadMyExtras();
                            });
                        } else {
                            long gid = owned.get(which).id;
                            apiClient.setProfileChannel(gid, (ok2, v, err2) -> {
                                Toast.makeText(this, ok2 ? getString(R.string.profile_channel_linked) : (err2 != null ? err2 : getString(R.string.error_generic)), Toast.LENGTH_LONG).show();
                                if (ok2) loadMyExtras();
                            });
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        });
    }

    private void showMusicManagerDialog() {
        boolean hasTrack = myExtras != null && !myExtras.music.isEmpty();
        java.util.List<CharSequence> opts = new java.util.ArrayList<>();
        opts.add(getString(R.string.profile_music_add));
        if (hasTrack) opts.add(getString(R.string.profile_music_remove));
        new com.talksy.messenger.ui.TDialog.Builder(this)
                .setTitle(R.string.profile_music_now_playing)
                .setItems(opts.toArray(new CharSequence[0]), (d, which) -> {
                    if (which == 0) {
                        Toast.makeText(this, R.string.profile_music_pick_file, Toast.LENGTH_SHORT).show();
                        pickAudio.launch("audio/*");
                    } else {
                        apiClient.removeProfileMusic(myExtras.music.get(0).id, (ok2, v, err2) -> {
                            Toast.makeText(this, ok2 ? getString(R.string.profile_music_removed) : (err2 != null ? err2 : getString(R.string.error_generic)), Toast.LENGTH_LONG).show();
                            if (ok2) loadMyExtras();
                        });
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void uploadAudioTrack(Uri uri) {
        Toast.makeText(this, R.string.profile_music_uploading, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                InputStream is = getContentResolver().openInputStream(uri);
                if (is == null) { runOnUiThread(() -> Toast.makeText(this, R.string.image_read_failed, Toast.LENGTH_SHORT).show()); return; }
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
                is.close();
                String base64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
                String filename = queryFileName(uri);
                String mime = getContentResolver().getType(uri);
                runOnUiThread(() -> apiClient.uploadMedia(base64, filename, mime == null ? "audio/mpeg" : mime, (ok, media, err) -> {
                    if (!ok || media == null) { Toast.makeText(this, err != null ? err : getString(R.string.error_generic), Toast.LENGTH_LONG).show(); return; }
                    promptTrackMeta(media.url, filename);
                }));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, R.string.error_generic, Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private String queryFileName(Uri uri) {
        String name = "track.mp3";
        try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) { String n = c.getString(idx); if (n != null && !n.isEmpty()) name = n; }
            }
        } catch (Exception ignored) {}
        return name;
    }

    private void promptTrackMeta(String url, String defaultTitle) {
        EditText inpTitle = new EditText(this);
        inpTitle.setHint(R.string.profile_music_now_playing);
        inpTitle.setText(defaultTitle);
        new com.talksy.messenger.ui.TDialog.Builder(this)
                .setTitle(R.string.profile_music_add)
                .setView(inpTitle)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String title = inpTitle.getText().toString().trim();
                    apiClient.addProfileMusic(url, title.isEmpty() ? defaultTitle : title, "", 0, (ok2, v, err2) -> {
                        Toast.makeText(this, ok2 ? getString(R.string.profile_music_added) : (err2 != null ? err2 : getString(R.string.error_generic)), Toast.LENGTH_LONG).show();
                        if (ok2) loadMyExtras();
                    });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showExtrasPrivacyDialog() {
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(EconomyUi.dp(this, 16), 0, EconomyUi.dp(this, 16), 0);
        android.widget.CheckBox cbChannel = new android.widget.CheckBox(this);
        cbChannel.setText(R.string.profile_hide_channel);
        cbChannel.setChecked(myExtras != null && myExtras.hideChannel);
        android.widget.CheckBox cbMusic = new android.widget.CheckBox(this);
        cbMusic.setText(R.string.profile_hide_music);
        cbMusic.setChecked(myExtras != null && myExtras.hideMusic);
        box.addView(cbChannel);
        box.addView(cbMusic);
        new com.talksy.messenger.ui.TDialog.Builder(this)
                .setTitle(R.string.profile_extras_section)
                .setView(box)
                .setPositiveButton(android.R.string.ok, (d, w) -> apiClient.setProfileExtrasPrivacy(null, cbMusic.isChecked(), cbChannel.isChecked(), (ok2, v, err2) -> loadMyExtras()))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showPhotoMenu() {
        CharSequence[] items = {getString(R.string.avatar_pick_photo), getString(R.string.avatar_pick_video), getString(R.string.avatar_remove_video)};
        new com.talksy.messenger.ui.TDialog.Builder(this).setTitle(R.string.avatar_menu_title).setItems(items, (d, which) -> {
            if (which == 0) pickImage.launch("image/*");
            else if (which == 1) pickVideo.launch("video/*");
            else removeVideo();
        }).show();
    }

    private void openEditor(Uri uri, String kind) {
        Intent i = new Intent(this, MediaEditorActivity.class);
        i.putExtra(MediaEditorActivity.EXTRA_URI, uri.toString());
        i.putExtra(MediaEditorActivity.EXTRA_KIND, kind);
        i.putExtra(MediaEditorActivity.EXTRA_MODE, "avatar");
        i.putExtra(MediaEditorActivity.EXTRA_MAX_MS, 10000L);
        i.putExtra(MediaEditorActivity.EXTRA_OUT, 512);
        editor.launch(i);
        AnimUtils.forward(this);
    }

    private void removeVideo() {
        org.json.JSONObject b = new org.json.JSONObject();
        try { b.put("url", ""); } catch (Exception ignored) {}
        apiClient.supportPost("/me/avatar_video", b, (ok, json, err) -> {
            if (avatarVideo != null) { avatarVideo.release(); avatarVideo = null; }
            Toast.makeText(this, ok ? getString(R.string.photo_updated) : (err != null ? err : getString(R.string.error_generic)), Toast.LENGTH_SHORT).show();
        });
    }

    private void onEdited(Intent data) {
        final String path = data.getStringExtra(MediaEditorActivity.RES_PATH);
        final String kind = data.getStringExtra(MediaEditorActivity.RES_KIND);
        final String thumb = data.getStringExtra(MediaEditorActivity.RES_THUMB);
        if (path == null) return;
        Toast.makeText(this, getString(R.string.uploading_photo), Toast.LENGTH_SHORT).show();
        final String still = "video".equals(kind) ? thumb : path;
        if (still == null) return;
        new Thread(() -> {
            try {
                Bitmap square = BitmapFactory.decodeFile(still);
                if (square == null) {
                    runOnUiThread(() -> Toast.makeText(this, getString(R.string.image_read_failed), Toast.LENGTH_SHORT).show());
                    return;
                }
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                square.compress(Bitmap.CompressFormat.JPEG, 85, bos);
                String base64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
                runOnUiThread(() -> apiClient.uploadAvatar(base64, (ok, user, error) -> {
                    if (!ok) {
                        Toast.makeText(this, error != null ? error : getString(R.string.photo_upload_failed), Toast.LENGTH_LONG).show();
                        return;
                    }
                    avatarImg.setImageBitmap(AvatarLoader.toRoundedSquare(square));
                    avatarImg.setVisibility(android.view.View.VISIBLE);
                    if ("video".equals(kind)) uploadVideo(path);
                    else {
                        removeVideoSilently();
                        Toast.makeText(this, getString(R.string.photo_updated), Toast.LENGTH_SHORT).show();
                    }
                }));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, getString(R.string.photo_process_error) + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void removeVideoSilently() {
        org.json.JSONObject b = new org.json.JSONObject();
        try { b.put("url", ""); } catch (Exception ignored) {}
        apiClient.supportPost("/me/avatar_video", b, (ok, json, err) -> {
            if (avatarVideo != null) { avatarVideo.release(); avatarVideo = null; }
        });
    }

    private void uploadVideo(final String path) {
        final Uri fu = Uri.fromFile(new java.io.File(path));
        final long size = new java.io.File(path).length();
        apiClient.uploadMediaStream(fu, "avatar.mp4", "video/mp4", size, (sent, total) -> {},
                new java.util.concurrent.atomic.AtomicBoolean(false), (ok, media, error) -> {
                    if (!ok || media == null) {
                        Toast.makeText(this, error != null ? error : getString(R.string.photo_upload_failed), Toast.LENGTH_LONG).show();
                        return;
                    }
                    org.json.JSONObject b = new org.json.JSONObject();
                    try { b.put("url", media.url); } catch (Exception ignored) {}
                    apiClient.supportPost("/me/avatar_video", b, (ok2, json, err) -> {
                        Toast.makeText(this, ok2 ? getString(R.string.photo_updated) : (err != null ? err : getString(R.string.photo_upload_failed)), Toast.LENGTH_SHORT).show();
                        if (ok2) {
                            if (avatarVideo != null) avatarVideo.release();
                            avatarVideo = AvatarVideo.attach(this, (android.view.ViewGroup) avatarImg.getParent(), com.talksy.messenger.data.Accounts.currentUserId(this));
                        }
                    });
                });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (avatarVideo != null) avatarVideo.release();
    }

    private Bitmap decodeSampled(Uri uri, int maxDim) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(is, null, bounds);
        }
        int sample = 1;
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) sample *= 2;

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(is, null, opts);
        }
    }

    private Bitmap centerCropSquare(Bitmap src, int targetSize) {
        int size = Math.min(src.getWidth(), src.getHeight());
        int x = (src.getWidth() - size) / 2;
        int y = (src.getHeight() - size) / 2;
        Bitmap cropped = Bitmap.createBitmap(src, x, y, size, size);
        return Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true);
    }

    private String initials(String name) {
        if (name == null || name.trim().isEmpty()) return "?";
        String[] p = name.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < p.length && i < 2; i++) if (!p[i].isEmpty()) sb.append(Character.toUpperCase(p[i].charAt(0)));
        return sb.toString();
    }

    private void addBirthdayRow(android.widget.LinearLayout holder) {
        android.widget.LinearLayout card = com.talksy.messenger.ui.widget.SettingsUi.card(this);
        com.talksy.messenger.ui.widget.SettingsUi.Row row = com.talksy.messenger.ui.widget.SettingsUi.row(this, "gift",
                getString(R.string.bday_row_title), null, getString(R.string.bday_row_empty), null);
        card.addView(row.view);
        holder.addView(card, 0);
        final com.talksy.messenger.data.Birthdays.Mine[] mine = {new com.talksy.messenger.data.Birthdays.Mine()};
        Runnable reload = new Runnable() {
            @Override public void run() {
                com.talksy.messenger.data.Birthdays.loadMine(apiClient, (ok, m) -> {
                    if (isFinishing() || !ok) return;
                    mine[0] = m;
                    row.value.setText(m.set ? com.talksy.messenger.data.Birthdays.format(ProfileActivity.this, m.day, m.month, m.year)
                            : getString(R.string.bday_row_empty));
                });
            }
        };
        row.view.setOnClickListener(v -> com.talksy.messenger.ui.BirthdaySheet.show(this, apiClient, mine[0], reload));
        reload.run();
    }
}
