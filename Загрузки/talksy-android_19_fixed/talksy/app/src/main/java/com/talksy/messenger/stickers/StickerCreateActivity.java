package com.talksy.messenger.stickers;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.data.model.MediaAttachment;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.MediaUploader;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.atomic.AtomicBoolean;

public class StickerCreateActivity extends BaseActivity {

    private ApiClient apiClient;
    private SquareCropView cropView;
    private VideoView videoPreview;
    private boolean isVideoMode;
    private Uri pickedVideoUri;
    private long pickedVideoDurationMs;

    private final ActivityResultLauncher<String> pickImage =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> { if (uri != null) onImagePicked(uri); });
    private final ActivityResultLauncher<String> pickVideo =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> { if (uri != null) onVideoPicked(uri); });
    private final ActivityResultLauncher<android.content.Intent> editVideo =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), res -> {
                if (res.getResultCode() != RESULT_OK || res.getData() == null) return;
                String path = res.getData().getStringExtra(com.talksy.messenger.ui.MediaEditorActivity.RES_PATH);
                long dur = res.getData().getLongExtra(com.talksy.messenger.ui.MediaEditorActivity.RES_DURATION, 0);
                if (path == null) return;
                pickedVideoUri = Uri.fromFile(new File(path));
                pickedVideoDurationMs = dur;
                isVideoMode = true;
                cropView.setVisibility(View.GONE);
                videoPreview.setVisibility(View.VISIBLE);
                videoPreview.setVideoURI(pickedVideoUri);
                videoPreview.setOnPreparedListener(mp -> { mp.setLooping(true); mp.setVolume(0f, 0f); videoPreview.start(); });
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sticker_create);
        apiClient = new ApiClient(this);

        cropView = findViewById(R.id.crop_view);
        videoPreview = findViewById(R.id.video_preview);
        ImageButton btnBack = findViewById(R.id.btn_back);
        Button btnPickImage = findViewById(R.id.btn_pick_image);
        Button btnPickVideo = findViewById(R.id.btn_pick_video);
        Button btnSave = findViewById(R.id.btn_save);
        EditText inpPackName = findViewById(R.id.inp_pack_name);

        long existingPackId = getIntent().getLongExtra("pack_id", -1);
        if (existingPackId > 0) {
            inpPackName.setVisibility(View.GONE);
        }

        btnBack.setOnClickListener(v -> { finish(); AnimUtils.back(this); });
        btnPickImage.setOnClickListener(v -> pickImage.launch("image/*"));
        btnPickVideo.setOnClickListener(v -> pickVideo.launch("video/*"));

        btnSave.setOnClickListener(v -> {
            if (!isVideoMode && cropView.getVisibility() != View.VISIBLE) {
                Toast.makeText(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_3b12fb9e), Toast.LENGTH_SHORT).show();
                return;
            }
            btnSave.setEnabled(false);
            if (existingPackId > 0) {
                saveSticker(existingPackId);
            } else {
                String newPackName = inpPackName.getText().toString().trim();
                if (newPackName.isEmpty()) {
                    btnSave.setEnabled(true);
                    Toast.makeText(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_89c2f472), Toast.LENGTH_SHORT).show();
                    return;
                }
                apiClient.createStickerPack(newPackName, (ok, pack, error) -> {
                    if (!ok || pack == null) {
                        btnSave.setEnabled(true);
                        Toast.makeText(this, error != null ? error : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_a891a570), Toast.LENGTH_LONG).show();
                        return;
                    }
                    saveSticker(pack.id);
                });
            }
        });
    }

    private void onImagePicked(Uri uri) {
        isVideoMode = false;
        videoPreview.setVisibility(View.GONE);
        cropView.setVisibility(View.VISIBLE);
        try {
            Bitmap bmp = MediaStore.Images.Media.getBitmap(getContentResolver(), uri);
            cropView.setBitmap(bmp);
        } catch (Exception e) {
            Toast.makeText(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_2543e7c8), Toast.LENGTH_SHORT).show();
        }
    }

    private void onVideoPicked(Uri uri) {
        android.content.Intent i = new android.content.Intent(this, com.talksy.messenger.ui.MediaEditorActivity.class);
        i.putExtra(com.talksy.messenger.ui.MediaEditorActivity.EXTRA_URI, uri.toString());
        i.putExtra(com.talksy.messenger.ui.MediaEditorActivity.EXTRA_KIND, "video");
        i.putExtra(com.talksy.messenger.ui.MediaEditorActivity.EXTRA_MODE, "sticker");
        i.putExtra(com.talksy.messenger.ui.MediaEditorActivity.EXTRA_MAX_MS, 3000L);
        i.putExtra(com.talksy.messenger.ui.MediaEditorActivity.EXTRA_OUT, 512);
        editVideo.launch(i);
        AnimUtils.forward(this);
    }

    private void saveSticker(long targetPackId) {
        if (isVideoMode && pickedVideoUri != null) {
            uploadAndAdd(targetPackId, pickedVideoUri, "video/mp4", "sticker_video", pickedVideoDurationMs);
            return;
        }
        Bitmap square = cropView.renderSquareBitmap(512);
        Bitmap rounded = roundCorners(square, 512 * 0.16f);
        File tmp = new File(getCacheDir(), "sticker_" + System.currentTimeMillis() + ".png");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            rounded.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (Exception e) {
            Toast.makeText(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_b79a1594), Toast.LENGTH_SHORT).show();
            return;
        }
        uploadAndAdd(targetPackId, Uri.fromFile(tmp), "image/png", "sticker_image", 0);
    }

    private void uploadAndAdd(long targetPackId, Uri fileUri, String mime, String mediaType, long durationMs) {
        MediaUploader.FileInfo info = MediaUploader.describe(this, fileUri);
        apiClient.uploadMediaStream(fileUri, info.name, mime, info.size,
                (sent, total) -> {},
                new AtomicBoolean(false),
                (ok, media, error) -> {
                    if (!ok || media == null) {
                        Toast.makeText(this, error != null ? error : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_6fb76081), Toast.LENGTH_LONG).show();
                        return;
                    }
                    apiClient.addStickerToPack(targetPackId, media.url, mediaType, durationMs, (ok2, sticker, error2) -> {
                        if (!ok2) {
                            Toast.makeText(this, error2 != null ? error2 : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_40ca8341), Toast.LENGTH_LONG).show();
                            return;
                        }
                        Toast.makeText(this, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_25c20b5a), Toast.LENGTH_SHORT).show();
                        setResult(RESULT_OK);
                        finish();
                    });
                });
    }

    private static Bitmap roundCorners(Bitmap src, float radiusPx) {
        Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        RectF rect = new RectF(0, 0, src.getWidth(), src.getHeight());
        canvas.drawRoundRect(rect, radiusPx, radiusPx, paint);
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(src, 0, 0, paint);
        return out;
    }
}
