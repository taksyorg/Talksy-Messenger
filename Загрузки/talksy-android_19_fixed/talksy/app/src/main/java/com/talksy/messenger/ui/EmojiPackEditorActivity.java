package com.talksy.messenger.ui;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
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
import com.talksy.messenger.data.CustomEmoji;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.ui.widget.SettingsUi;
import com.talksy.messenger.ui.widget.SquareCropView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

/** «Мои эмодзи»: создать пак, загрузить квадратную картинку (с подгонкой), удалить. */
public class EmojiPackEditorActivity extends BaseActivity {
    private ApiClient api;
    private LinearLayout list;
    private long uploadPackId = -1;

    private final ActivityResultLauncher<String> pick =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> { if (uri != null) crop(uri); });

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        api = new ApiClient(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ContextCompat.getColor(this, R.color.bg));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        int d8 = SettingsUi.dp(this, 8);
        bar.setPadding(d8, d8 - 2, d8, d8 - 2);
        android.widget.ImageButton back = new android.widget.ImageButton(this);
        back.setBackgroundResource(R.drawable.ripple_item_round);
        back.setImageResource(R.drawable.ic_back);
        back.setOnClickListener(v -> { finish(); AnimUtils.back(this); });
        bar.addView(back, new LinearLayout.LayoutParams(SettingsUi.dp(this, 44), SettingsUi.dp(this, 44)));
        TextView t = new TextView(this);
        t.setText(R.string.ce_title);
        t.setTextSize(19);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setTextColor(ContextCompat.getColor(this, R.color.text1));
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView add = new TextView(this);
        add.setText(R.string.ce_new_pack);
        add.setTextColor(ContextCompat.getColor(this, R.color.accent));
        add.setTextSize(15);
        add.setTypeface(add.getTypeface(), Typeface.BOLD);
        add.setPadding(d8 * 2, d8, d8 * 2, d8);
        add.setOnClickListener(v -> newPack());
        bar.addView(add);
        root.addView(bar);
        ScrollView sv = new ScrollView(this);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(SettingsUi.dp(this, 14), d8, SettingsUi.dp(this, 14), SettingsUi.dp(this, 24));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        load();
    }

    private void load() {
        CustomEmoji.loadPacks(api, (ok, packs, err) -> {
            if (isFinishing()) return;
            list.removeAllViews();
            if (!ok) { Toast.makeText(this, err != null ? err : getString(R.string.tip_failed), Toast.LENGTH_LONG).show(); return; }
            if (packs.isEmpty()) {
                TextView e = new TextView(this);
                e.setText(R.string.ce_empty);
                e.setGravity(Gravity.CENTER);
                e.setTextColor(ContextCompat.getColor(this, R.color.text2));
                e.setPadding(0, SettingsUi.dp(this, 40), 0, 0);
                list.addView(e);
                return;
            }
            long me = com.talksy.messenger.data.Accounts.currentUserId(this);
            for (CustomEmoji.Pack p : packs) list.addView(packView(p, p.ownerId == me));
        });
    }

    private View packView(CustomEmoji.Pack p, boolean mine) {
        LinearLayout card = SettingsUi.card(this);
        card.setPadding(SettingsUi.dp(this, 12), SettingsUi.dp(this, 12), SettingsUi.dp(this, 12), SettingsUi.dp(this, 12));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView prev = new ImageView(this);
        prev.setScaleType(ImageView.ScaleType.FIT_CENTER);
        head.addView(prev, new LinearLayout.LayoutParams(SettingsUi.dp(this, 40), SettingsUi.dp(this, 40)));
        CustomEmoji.loadUrl(this, p.previewUrl, bmp -> prev.setImageBitmap(bmp));   // превью = первая эмодзи
        TextView name = new TextView(this);
        name.setText(p.title + "  ·  " + p.items.size());
        name.setTextSize(16);
        name.setTypeface(name.getTypeface(), Typeface.BOLD);
        name.setTextColor(ContextCompat.getColor(this, R.color.text1));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1f);
        np.setMarginStart(SettingsUi.dp(this, 12));
        head.addView(name, np);
        if (mine) {
            TextView del = new TextView(this);
            del.setText("🗑");
            del.setTextSize(20);
            del.setPadding(SettingsUi.dp(this, 10), 0, SettingsUi.dp(this, 4), 0);
            del.setOnClickListener(v -> new TDialog.Builder(this).setTitle(R.string.ce_delete_pack)
                    .setPositiveButton(R.string.ce_delete, (dd, w) -> CustomEmoji.deletePack(api, p.id, (ok, j, e) -> load()))
                    .setNegativeButton(R.string.cancel, null).show());
            head.addView(del);
        }
        card.addView(head);
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(6);
        int cell = (getResources().getDisplayMetrics().widthPixels - SettingsUi.dp(this, 28 + 24)) / 6;
        for (CustomEmoji.Item it : p.items) {
            ImageView iv = new ImageView(this);
            iv.setPadding(SettingsUi.dp(this, 6), SettingsUi.dp(this, 6), SettingsUi.dp(this, 6), SettingsUi.dp(this, 6));
            grid.addView(iv, new GridLayout.LayoutParams(new android.view.ViewGroup.LayoutParams(cell, cell)));
            CustomEmoji.loadUrl(this, it.url, bmp -> iv.setImageBitmap(bmp));
            if (mine) iv.setOnLongClickListener(v -> {
                new TDialog.Builder(this).setTitle(R.string.ce_delete_one)
                        .setPositiveButton(R.string.ce_delete, (dd, w) -> CustomEmoji.removeFromPack(api, p.id, it.id, (ok, j, e) -> load()))
                        .setNegativeButton(R.string.cancel, null).show();
                return true;
            });
        }
        if (mine) {
            TextView plus = new TextView(this);
            plus.setText("＋");
            plus.setTextSize(26);
            plus.setGravity(Gravity.CENTER);
            plus.setTextColor(ContextCompat.getColor(this, R.color.accent));
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(SettingsUi.dp(this, 12));
            g.setStroke(SettingsUi.dp(this, 1), ContextCompat.getColor(this, R.color.accent));
            plus.setBackground(g);
            AnimUtils.pressScale(plus);
            plus.setOnClickListener(v -> { uploadPackId = p.id; pick.launch("image/*"); });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(new android.view.ViewGroup.LayoutParams(cell - SettingsUi.dp(this, 8), cell - SettingsUi.dp(this, 8)));
            lp.setMargins(SettingsUi.dp(this, 4), SettingsUi.dp(this, 4), SettingsUi.dp(this, 4), SettingsUi.dp(this, 4));
            grid.addView(plus, lp);
        }
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, -2);
        gp.topMargin = SettingsUi.dp(this, 10);
        card.addView(grid, gp);
        return card;
    }

    private void newPack() {
        EditText et = new EditText(this);
        et.setHint(R.string.ce_pack_name);
        et.setSingleLine();
        LinearLayout box = new LinearLayout(this);
        int p = SettingsUi.dp(this, 20);
        box.setPadding(p, p / 2, p, 0);
        box.addView(et, new LinearLayout.LayoutParams(-1, -2));
        new TDialog.Builder(this).setTitle(R.string.ce_new_pack).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String s = et.getText().toString().trim();
                    if (s.isEmpty()) return;
                    CustomEmoji.createPack(api, s, (ok, packs, err) -> {
                        if (!ok) Toast.makeText(this, err != null ? err : getString(R.string.tip_failed), Toast.LENGTH_LONG).show();
                        load();
                    });
                }).setNegativeButton(R.string.cancel, null).show();
    }

    /** Диалог с рамкой: двигаем/масштабируем, кнопки «Вписать» и «Заполнить». */
    private void crop(Uri uri) {
        if (isAnimated(uri)) { uploadAnimated(uri); return; }
        Bitmap src;
        try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            java.io.InputStream in2 = getContentResolver().openInputStream(uri);
            android.graphics.BitmapFactory.decodeStream(in2, null, o);
            if (in2 != null) in2.close();
            int s = 1;
            while (o.outWidth / s > 1600 || o.outHeight / s > 1600) s *= 2;
            o = new android.graphics.BitmapFactory.Options();
            o.inSampleSize = s;
            src = android.graphics.BitmapFactory.decodeStream(in, null, o);
        } catch (Exception e) { src = null; }
        if (src == null) { Toast.makeText(this, R.string.file_open_failed, Toast.LENGTH_SHORT).show(); return; }
        final Bitmap bitmap = src;
        SquareCropView cv = new SquareCropView(this);
        cv.setBitmap(bitmap);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(cv, new LinearLayout.LayoutParams(-1, SettingsUi.dp(this, 320)));
        TextView toggle = new TextView(this);
        toggle.setText(R.string.ce_fill);
        toggle.setGravity(Gravity.CENTER);
        toggle.setTextColor(ContextCompat.getColor(this, R.color.accent));
        toggle.setPadding(0, SettingsUi.dp(this, 10), 0, SettingsUi.dp(this, 4));
        toggle.setOnClickListener(v -> { cv.reset(!cv.isContain()); toggle.setText(cv.isContain() ? R.string.ce_fill : R.string.ce_fit); });
        box.addView(toggle);
        new TDialog.Builder(this).setTitle(R.string.ce_crop_title).setView(box)
                .setPositiveButton(R.string.save, (d, w) -> upload(cv.result(256)))
                .setNegativeButton(R.string.cancel, null).show();
    }

    /** GIF / анимированный WebP / APNG: загружаем как есть (без обрезки), до 1 МБ. */
    private boolean isAnimated(Uri uri) {
        try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) return false;
            byte[] b = new byte[600];
            int n = in.read(b);
            return com.talksy.messenger.data.EmojiAnim.isAnimatedBytes(b, n);
        } catch (Exception e) { return false; }
    }

    private void uploadAnimated(Uri uri) {
        if (uploadPackId < 0) return;
        final long packId = uploadPackId;
        try {
            File f = File.createTempFile("emoji", ".bin", getCacheDir());
            long total = 0;
            byte[] head = new byte[12];
            try (java.io.InputStream in = getContentResolver().openInputStream(uri); FileOutputStream out = new FileOutputStream(f)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (total == 0) System.arraycopy(buf, 0, head, 0, Math.min(12, n));
                    total += n;
                    if (total > 1024 * 1024) { f.delete(); Toast.makeText(this, R.string.ce_anim_big, Toast.LENGTH_LONG).show(); return; }
                    out.write(buf, 0, n);
                }
            }
            final String ext, mime;
            if (head[0] == 'G') { ext = "gif"; mime = "image/gif"; }
            else if (head[0] == 'R') { ext = "webp"; mime = "image/webp"; }
            else { ext = "png"; mime = "image/png"; }
            final long size = total;
            api.uploadMediaStream(Uri.fromFile(f), "emoji." + ext, mime, size, null, null, (ok, media, err) -> {
                f.delete();
                if (!ok || media == null) { Toast.makeText(this, err != null ? err : getString(R.string.tip_failed), Toast.LENGTH_LONG).show(); return; }
                CustomEmoji.addToPack(api, packId, media.url, (ok2, j, e2) -> {
                    if (!ok2) Toast.makeText(this, e2 != null ? e2 : getString(R.string.tip_failed), Toast.LENGTH_LONG).show();
                    load();
                });
            });
        } catch (Exception e) {
            Toast.makeText(this, R.string.tip_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void upload(Bitmap bmp) {
        if (bmp == null || uploadPackId < 0) return;
        final long packId = uploadPackId;
        try {
            File f = File.createTempFile("emoji", ".png", getCacheDir());
            try (FileOutputStream out = new FileOutputStream(f)) { bmp.compress(Bitmap.CompressFormat.PNG, 100, out); }
            api.uploadMediaStream(Uri.fromFile(f), "emoji.png", "image/png", f.length(), null, null, (ok, media, err) -> {
                f.delete();
                if (!ok || media == null) { Toast.makeText(this, err != null ? err : getString(R.string.tip_failed), Toast.LENGTH_LONG).show(); return; }
                CustomEmoji.addToPack(api, packId, media.url, (ok2, j, e2) -> {
                    if (!ok2) Toast.makeText(this, e2 != null ? e2 : getString(R.string.tip_failed), Toast.LENGTH_LONG).show();
                    load();
                });
            });
        } catch (Exception e) {
            Toast.makeText(this, R.string.tip_failed, Toast.LENGTH_SHORT).show();
        }
    }
}
