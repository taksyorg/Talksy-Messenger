package com.talksy.messenger.ui;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.Favorites;
import com.talksy.messenger.data.IconManager;
import com.talksy.messenger.data.MessageTextUtils;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.FileOpener;
import com.talksy.messenger.ui.widget.SettingsUi;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * «Избранное» как обычный чат с самим собой: можно писать заметки (с абзацами и разметкой),
 * прикреплять файлы и сохранять сюда сообщения из других чатов.
 * Данные хранятся на устройстве отдельно для каждого аккаунта, файлы лежат на сервере.
 */
public class FavoritesActivity extends BaseActivity {

    private LinearLayout list;
    private ScrollView scroll;
    private TextView empty;
    private EditText input;
    private TextView sendBtn;
    private ApiClient api;
    private boolean animatedOnce;
    private AttachSheet attachSheet;
    private com.talksy.messenger.stickers.StickerPanel stickerPanel;
    private android.widget.FrameLayout stickerContainer;

    private int dp(float v) { return SettingsUi.dp(this, v); }

    private final ActivityResultLauncher<String> picker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::onFilePicked);

    private final ActivityResultLauncher<String[]> mediaPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), r -> {
                if (attachSheet != null) attachSheet.onPermissionResult();
            });

    private final ActivityResultLauncher<Intent> locationLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
                if (r.getResultCode() != RESULT_OK || r.getData() == null) return;
                Intent d = r.getData();
                try {
                    org.json.JSONObject o = new org.json.JSONObject().put("lat", d.getDoubleExtra("lat", 0)).put("lon", d.getDoubleExtra("lon", 0));
                    String title = d.getStringExtra("title");
                    if (title != null) o.put("title", title);
                    addSpecial(com.talksy.messenger.data.SpecialMessage.encode(com.talksy.messenger.data.SpecialMessage.LOC, o));
                } catch (Exception ignored) {}
            });

    private final ActivityResultLauncher<Intent> contactLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
                if (r.getResultCode() != RESULT_OK || r.getData() == null) return;
                try {
                    org.json.JSONObject o = new org.json.JSONObject().put("name", r.getData().getStringExtra("name")).put("phone", r.getData().getStringExtra("phone"));
                    addSpecial(com.talksy.messenger.data.SpecialMessage.encode(com.talksy.messenger.data.SpecialMessage.CONTACT, o));
                } catch (Exception ignored) {}
            });

    private final ActivityResultLauncher<Intent> articleLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
                if (r.getResultCode() != RESULT_OK || r.getData() == null) return;
                String payload = r.getData().getStringExtra(ArticleEditorActivity.EXTRA_PAYLOAD);
                if (payload != null) addSpecial(payload);
            });

    private final ActivityResultLauncher<String> audioLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::onFilePicked);

    private final ActivityResultLauncher<Intent> createStickerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), r -> {
                if (stickerPanel != null) stickerPanel.reloadPacks();
            });

    private void addSpecial(String payload) {
        Favorites.addNote(this, payload, null, null);
        render();
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        api = new ApiClient(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ContextCompat.getColor(this, R.color.bg));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(6), dp(8), dp(6));
        ImageButton back = new ImageButton(this);
        back.setBackgroundResource(R.drawable.ripple_item_round);
        back.setImageResource(R.drawable.ic_back);
        back.setOnClickListener(v -> { finish(); AnimUtils.back(this); });
        bar.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView logo = new TextView(this);
        logo.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF38BDF8, 0xFF2563EB});
        g.setShape(GradientDrawable.OVAL);
        logo.setBackground(g);
        IconManager.set(logo, "save", 20, Color.WHITE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
        lp.setMargins(dp(4), 0, dp(10), 0);
        bar.addView(logo, lp);
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText(R.string.favorites_title);
        title.setTextSize(18);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        title.setTextColor(ContextCompat.getColor(this, R.color.text1));
        tx.addView(title);
        TextView sub = new TextView(this);
        sub.setText(R.string.fav_chat_sub);
        sub.setTextSize(12);
        sub.setTextColor(ContextCompat.getColor(this, R.color.text2));
        tx.addView(sub);
        bar.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(bar);

        android.widget.FrameLayout body = new android.widget.FrameLayout(this);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(4), dp(12), dp(12));
        scroll.addView(list);
        body.addView(scroll);
        empty = new TextView(this);
        empty.setText(R.string.fav_chat_empty);
        empty.setGravity(Gravity.CENTER);
        empty.setTextColor(ContextCompat.getColor(this, R.color.text2));
        empty.setTextSize(15);
        empty.setPadding(dp(36), 0, dp(36), 0);
        body.addView(empty, new android.widget.FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));

        root.addView(composer());
        stickerContainer = new android.widget.FrameLayout(this);
        stickerContainer.setBackgroundColor(ContextCompat.getColor(this, R.color.bg2));
        stickerContainer.setVisibility(View.GONE);
        root.addView(stickerContainer, new LinearLayout.LayoutParams(-1, dp(300)));
        setContentView(root);
        setupStickerPanel();
    }

    private View composer() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.BOTTOM);
        row.setPadding(dp(8), dp(6), dp(8), dp(8));
        row.setBackgroundColor(ContextCompat.getColor(this, R.color.bg2));

        ImageButton attach = new ImageButton(this);
        attach.setBackgroundResource(R.drawable.ripple_item_round);
        attach.setImageDrawable(IconManager.get(this, "add", 24));
        attach.setOnClickListener(v -> showAttachMenu());
        row.addView(attach, new LinearLayout.LayoutParams(dp(44), dp(44)));

        input = new EditText(this);
        input.setHint(R.string.fav_chat_hint);
        input.setHintTextColor(ContextCompat.getColor(this, R.color.text2));
        input.setTextColor(ContextCompat.getColor(this, R.color.text1));
        input.setTextSize(16);
        input.setBackgroundResource(R.drawable.bg_pill);
        input.setPadding(dp(14), dp(10), dp(14), dp(10));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMaxLines(8);
        row.addView(input, new LinearLayout.LayoutParams(0, -2, 1f));

        ImageButton stk = new ImageButton(this);
        stk.setBackgroundResource(R.drawable.ripple_item_round);
        stk.setImageDrawable(IconManager.get(this, "sticker", 24));
        stk.setOnClickListener(v -> { if (stickerPanel != null) stickerPanel.toggle(); });
        row.addView(stk, new LinearLayout.LayoutParams(dp(44), dp(44)));

        sendBtn = new TextView(this);
        sendBtn.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(ContextCompat.getColor(this, R.color.accent));
        sendBtn.setBackground(g);
        IconManager.set(sendBtn, "send", 22, Color.WHITE);
        AnimUtils.pressScale(sendBtn);
        sendBtn.setOnClickListener(v -> sendNote());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(dp(44), dp(44));
        sp.setMarginStart(dp(6));
        row.addView(sendBtn, sp);
        return row;
    }

    private void showAttachMenu() {
        if (stickerPanel != null && stickerPanel.isShown()) stickerPanel.hide(false);
        attachSheet = new AttachSheet(this, new AttachSheet.Host() {
            @Override public void onMediaPicked(Uri uri, String mime) { onFilePicked(uri); }
            @Override public void onMediaPickedMany(java.util.List<Uri> uris) { for (Uri u : uris) onFilePicked(u); }
            @Override public void onPickFile() { picker.launch("*/*"); }
            @Override public void onPickLocation() { locationLauncher.launch(new Intent(FavoritesActivity.this, LocationPickerActivity.class)); }
            @Override public void onPickContact() { contactLauncher.launch(new Intent(FavoritesActivity.this, ContactPickerActivity.class)); }
            @Override public void onCreateArticle() { articleLauncher.launch(new Intent(FavoritesActivity.this, ArticleEditorActivity.class)); }
            @Override public void onPickAudio() { audioLauncher.launch("audio/*"); }
            @Override public void onRequestMediaPermission() { mediaPermLauncher.launch(AttachSheet.requiredPermissions()); }
            @Override public boolean hasTab(String key) { return !"gift".equals(key) && !"wallet".equals(key); }
        });
        attachSheet.show();
    }

    private void setupStickerPanel() {
        stickerPanel = new com.talksy.messenger.stickers.StickerPanel(this, stickerContainer, input, api,
                new com.talksy.messenger.stickers.StickerPanel.Host() {
                    @Override public void onStickerChosen(com.talksy.messenger.data.model.Sticker st) {
                        Favorites.addNote(FavoritesActivity.this, "", st.mediaUrl, "sticker", st.mediaType);
                        render();
                    }
                    @Override public void onCreateSticker(long packId) {
                        Intent i = new Intent(FavoritesActivity.this, com.talksy.messenger.stickers.StickerCreateActivity.class);
                        if (packId > 0) i.putExtra("pack_id", packId);
                        createStickerLauncher.launch(i);
                    }
                });
        final androidx.activity.OnBackPressedCallback backCb = new androidx.activity.OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() { stickerPanel.hide(false); }
        };
        getOnBackPressedDispatcher().addCallback(this, backCb);
        stickerPanel.setShownListener(backCb::setEnabled);
    }

    private void sendNote() {
        String text = MessageTextUtils.cleanOutgoing(input.getText().toString());
        if (text.isEmpty()) return;
        Favorites.addNote(this, text, null, null);
        input.setText("");
        render();
    }

    private void onFilePicked(Uri uri) {
        if (uri == null) return;
        String name = "file";
        long size = -1;
        try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME), si = c.getColumnIndex(OpenableColumns.SIZE);
                if (ni >= 0) name = c.getString(ni);
                if (si >= 0 && !c.isNull(si)) size = c.getLong(si);
            }
        } catch (Exception ignored) {}
        String mime = getContentResolver().getType(uri);
        if (mime == null) mime = "application/octet-stream";
        final String fname = name;
        Toast.makeText(this, R.string.fav_chat_uploading, Toast.LENGTH_SHORT).show();
        api.uploadMediaStream(uri, fname, mime, size, (sent, total) -> {}, new AtomicBoolean(false), (ok, media, err) -> {
            if (isFinishing()) return;
            if (!ok || media == null) {
                Toast.makeText(this, err != null ? err : getString(R.string.error_generic), Toast.LENGTH_LONG).show();
                return;
            }
            String caption = MessageTextUtils.cleanOutgoing(input.getText().toString());
            Favorites.addNote(this, caption, media.url, media.filename != null ? media.filename : fname, media.type);
            input.setText("");
            render();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        list.removeAllViews();
        List<Favorites.Item> items = new ArrayList<>(Favorites.list(this));
        Collections.reverse(items); // от старых к новым, как в чате
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        SimpleDateFormat time = new SimpleDateFormat("HH:mm", Locale.getDefault());
        long lastTs = 0;
        for (Favorites.Item it : items) {
            long ts = it.savedAt > 0 ? it.savedAt : it.time;
            if (lastTs == 0 || !com.talksy.messenger.ui.widget.DateDividers.sameDay(ts, lastTs)) {
                TextView chip = com.talksy.messenger.ui.widget.DateDividers.chip(this, com.talksy.messenger.ui.widget.DateDividers.label(this, ts));
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
                cp.gravity = Gravity.CENTER_HORIZONTAL;
                cp.setMargins(0, dp(10), 0, dp(4));
                list.addView(chip, cp);
            }
            lastTs = ts;
            list.addView(bubble(it, time.format(new Date(ts))));
        }
        
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private View bubble(Favorites.Item it, String time) {
        boolean mine = it.from == null || it.from.isEmpty();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(mine ? ContextCompat.getColor(this, R.color.accent) : ContextCompat.getColor(this, R.color.bg2));
        card.setBackground(bg);
        card.setPadding(dp(14), dp(9), dp(14), dp(7));
        int fg = mine ? Color.WHITE : ContextCompat.getColor(this, R.color.text1);

        if (!mine) {
            TextView from = new TextView(this);
            from.setText(getString(R.string.fav_chat_from, it.from));
            from.setTextSize(12);
            from.setTypeface(from.getTypeface(), Typeface.BOLD);
            from.setTextColor(ContextCompat.getColor(this, R.color.accent));
            card.addView(from);
        }
        final com.talksy.messenger.data.SpecialMessage special = com.talksy.messenger.data.SpecialMessage.parse(it.text);
        if (special != null) {
            com.talksy.messenger.ui.widget.SpecialCardView sc = new com.talksy.messenger.ui.widget.SpecialCardView(this);
            sc.bind(special, mine);
            card.addView(sc);
        } else if (it.text != null && !it.text.isEmpty()) {
            TextView t = new TextView(this);
            t.setText(it.text);
            t.setTextSize(16);
            t.setTextColor(fg);
            MessageTextUtils.render(t, api, mine);
            card.addView(t);
        }
        final String mt = it.mediaType == null ? "" : it.mediaType;
        if (it.mediaUrl != null && !it.mediaUrl.isEmpty() && (mt.equals("sticker_image") || mt.equals("image"))) {
            android.widget.ImageView iv = new android.widget.ImageView(this);
            boolean sticker = mt.equals("sticker_image");
            iv.setAdjustViewBounds(true);
            iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            card.addView(iv, new LinearLayout.LayoutParams(dp(sticker ? 150 : 240), sticker ? dp(150) : ViewGroup.LayoutParams.WRAP_CONTENT));
            com.talksy.messenger.net.AvatarLoader.loadRaw(api.getBaseUrl() + it.mediaUrl, sticker ? 400 : 900, bmp -> iv.setImageBitmap(bmp));
            iv.setOnClickListener(v -> FileOpener.downloadAndOpen(this, api.getBaseUrl() + it.mediaUrl, it.mediaName));
        } else if (it.mediaUrl != null && !it.mediaUrl.isEmpty() && mt.equals("sticker_video")) {
            final android.widget.VideoView vv = new android.widget.VideoView(this);
            card.addView(vv, new LinearLayout.LayoutParams(dp(150), dp(150)));
            final String url = api.getBaseUrl() + it.mediaUrl;
            vv.setOnPreparedListener(mp -> { mp.setLooping(true); mp.setVolume(0f, 0f); vv.start(); });
            com.talksy.messenger.net.MediaCache.withLocalPath(url, com.talksy.messenger.data.TrafficStats.CAT_STICKERS, path -> {
                if (path != null && !isFinishing()) vv.setVideoPath(path);
            });
        } else if (it.mediaUrl != null && !it.mediaUrl.isEmpty()) {
            TextView m = new TextView(this);
            m.setText(IconManager.prefix(this, "file",
                    it.mediaName == null || it.mediaName.isEmpty() ? getString(R.string.attach_file) : it.mediaName, fg, 16));
            m.setTextSize(15);
            m.setTextColor(fg);
            m.setPadding(0, dp(6), 0, dp(2));
            m.setOnClickListener(v -> FileOpener.downloadAndOpen(this, api.getBaseUrl() + it.mediaUrl, it.mediaName));
            card.addView(m);
        }
        TextView tm = new TextView(this);
        tm.setText(time);
        tm.setTextSize(11);
        tm.setTextColor(mine ? 0xCCFFFFFF : ContextCompat.getColor(this, R.color.text2));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.gravity = Gravity.END;
        card.addView(tm, tp);

        card.setOnLongClickListener(v -> {
            new TDialog.Builder(this)
                    .setMessage(R.string.favorites_remove_confirm)
                    .setPositiveButton(R.string.favorites_remove, (d, w) -> { Favorites.remove(this, it.id); render(); })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return true;
        });

        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
        cp.gravity = mine ? Gravity.END : Gravity.START;
        cp.topMargin = dp(4);
        cp.setMarginStart(mine ? dp(48) : 0);
        cp.setMarginEnd(mine ? 0 : dp(48));
        wrap.addView(card, cp);
        return wrap;
    }
}
