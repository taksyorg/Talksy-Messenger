package com.talksy.messenger.ui;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.ExifInterface;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.Effect;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.Crop;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.stickers.SquareCropView;
import com.talksy.messenger.ui.widget.RangeSelectorView;
import com.talksy.messenger.ui.widget.SettingsUi;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class MediaEditorActivity extends BaseActivity {

    public static final String EXTRA_URI = "uri";
    public static final String EXTRA_KIND = "kind";
    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_MAX_MS = "max_ms";
    public static final String EXTRA_OUT = "out";
    public static final String RES_PATH = "path";
    public static final String RES_THUMB = "thumb";
    public static final String RES_KIND = "kind";
    public static final String RES_DURATION = "duration";

    private final Handler main = new Handler(Looper.getMainLooper());
    private Uri uri;
    private boolean video;
    private boolean circle;
    private int outSize = 512;
    private long maxMs = 3000;

    private FrameLayout stage;
    private SquareCropView cropView;
    private TextureView texture;
    private MediaPlayer player;
    private boolean playerReady;
    private int vw, vh;
    private float zoom = 1f, tx, ty;
    private int stageSize;
    private long durationMs;
    private RangeSelectorView range;
    private TextView txtInfo;
    private View busy;
    private TextView btnDone;
    private ScaleGestureDetector scaler;
    private float lastX, lastY;
    private Transformer transformer;

    private final Runnable loop = new Runnable() {
        @Override public void run() {
            if (player != null && playerReady) {
                try {
                    long pos = player.getCurrentPosition();
                    range.setPlayhead(pos);
                    if (pos >= range.getEnd() - 30 || pos < range.getStart() - 200) player.seekTo((int) range.getStart());
                } catch (Exception ignored) {}
            }
            main.postDelayed(this, 40);
        }
    };

    private int dp(float v) { return SettingsUi.dp(this, v); }

    private int col(int r) { return ContextCompat.getColor(this, r); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String u = getIntent().getStringExtra(EXTRA_URI);
        if (u == null) { finish(); return; }
        uri = Uri.parse(u);
        video = "video".equals(getIntent().getStringExtra(EXTRA_KIND));
        circle = "avatar".equals(getIntent().getStringExtra(EXTRA_MODE));
        maxMs = getIntent().getLongExtra(EXTRA_MAX_MS, 3000);
        outSize = getIntent().getIntExtra(EXTRA_OUT, 512);

        FrameLayout rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(col(R.color.bg));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        rootFrame.addView(root, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(36), dp(14), dp(6));
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setPadding(dp(10), dp(10), dp(10), dp(10));
        back.setOnClickListener(v -> { setResult(RESULT_CANCELED); finish(); AnimUtils.back(this); });
        bar.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView title = new TextView(this);
        title.setText(video ? (circle ? R.string.editor_title_avatar_video : R.string.editor_title_sticker_video) : R.string.editor_title_photo);
        title.setTextColor(col(R.color.text1));
        title.setTextSize(18);
        title.setTypeface(title.getTypeface(), Typeface.BOLD);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        int screenW = getResources().getDisplayMetrics().widthPixels;
        stageSize = screenW - dp(32);
        stage = new FrameLayout(this);
        stage.setClipChildren(true);
        stage.setClipToOutline(true);
        GradientDrawable sg = new GradientDrawable();
        sg.setColor(0xFF000000);
        sg.setCornerRadius(dp(24));
        stage.setBackground(sg);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(stageSize, stageSize);
        sp.gravity = Gravity.CENTER_HORIZONTAL;
        sp.topMargin = dp(8);
        root.addView(stage, sp);

        View overlay = new MaskView(this);
        TextView hint = new TextView(this);
        hint.setText(R.string.editor_hint);
        hint.setTextColor(col(R.color.text2));
        hint.setTextSize(12);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = dp(10);

        if (video) {
            buildVideoStage();
            stage.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
            root.addView(hint, hp);
            range = new RangeSelectorView(this);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, dp(64));
            rp.setMargins(dp(8), dp(14), dp(8), 0);
            root.addView(range, rp);
            txtInfo = new TextView(this);
            txtInfo.setTextColor(col(R.color.text1));
            txtInfo.setTextSize(14);
            txtInfo.setGravity(Gravity.CENTER);
            txtInfo.setTypeface(txtInfo.getTypeface(), Typeface.BOLD);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
            ip.topMargin = dp(8);
            root.addView(txtInfo, ip);
            prepareVideo();
        } else {
            cropView = new SquareCropView(this, null);
            stage.addView(cropView, new FrameLayout.LayoutParams(-1, -1));
            stage.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
            root.addView(hint, hp);
            loadImage();
        }

        root.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1f));

        btnDone = new TextView(this);
        btnDone.setText(R.string.editor_done);
        btnDone.setGravity(Gravity.CENTER);
        btnDone.setTextColor(Color.WHITE);
        btnDone.setTextSize(16);
        btnDone.setTypeface(btnDone.getTypeface(), Typeface.BOLD);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{col(R.color.accent), col(R.color.accent2)});
        bg.setCornerRadius(dp(18));
        btnDone.setBackground(bg);
        AnimUtils.pressScale(btnDone);
        btnDone.setOnClickListener(v -> done());
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, dp(54));
        dp.setMargins(dp(16), dp(12), dp(16), dp(24));
        root.addView(btnDone, dp);

        busy = buildBusy();
        busy.setVisibility(View.GONE);
        rootFrame.addView(busy, new FrameLayout.LayoutParams(-1, -1));
        setContentView(rootFrame);
    }

    private View buildBusy() {
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundColor(0xCC000000);
        f.setClickable(true);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        ProgressBar pb = new ProgressBar(this);
        c.addView(pb, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView t = new TextView(this);
        t.setText(R.string.editor_processing);
        t.setTextColor(Color.WHITE);
        t.setTextSize(15);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, -2);
        tp.topMargin = dp(14);
        c.addView(t, tp);
        f.addView(c, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        return f;
    }

    private void setBusy(boolean b) {
        busy.setVisibility(b ? View.VISIBLE : View.GONE);
        btnDone.setEnabled(!b);
    }

    private void loadImage() {
        new Thread(() -> {
            Bitmap bmp = null;
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (InputStream is = getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(is, null, o); }
                int sample = 1;
                while (o.outWidth / sample > 2600 || o.outHeight / sample > 2600) sample *= 2;
                BitmapFactory.Options o2 = new BitmapFactory.Options();
                o2.inSampleSize = sample;
                try (InputStream is = getContentResolver().openInputStream(uri)) { bmp = BitmapFactory.decodeStream(is, null, o2); }
                int rot = 0;
                try (InputStream is = getContentResolver().openInputStream(uri)) {
                    int ori = new ExifInterface(is).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
                    if (ori == ExifInterface.ORIENTATION_ROTATE_90) rot = 90;
                    else if (ori == ExifInterface.ORIENTATION_ROTATE_180) rot = 180;
                    else if (ori == ExifInterface.ORIENTATION_ROTATE_270) rot = 270;
                } catch (Exception ignored) {}
                if (bmp != null && rot != 0) {
                    Matrix m = new Matrix();
                    m.postRotate(rot);
                    bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
                }
            } catch (Exception ignored) {}
            final Bitmap result = bmp;
            runOnUiThread(() -> {
                if (result == null) { Toast.makeText(this, R.string.image_read_failed, Toast.LENGTH_SHORT).show(); finish(); return; }
                cropView.setBitmap(result);
            });
        }).start();
    }

    private void buildVideoStage() {
        texture = new TextureView(this);
        stage.addView(texture, new FrameLayout.LayoutParams(stageSize, stageSize, Gravity.CENTER));
        scaler = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                zoom = Math.max(1f, Math.min(4f, zoom * d.getScaleFactor()));
                applyTransform();
                return true;
            }
        });
        stage.setOnTouchListener((v, e) -> {
            scaler.onTouchEvent(e);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: lastX = e.getX(); lastY = e.getY(); break;
                case MotionEvent.ACTION_MOVE:
                    if (!scaler.isInProgress() && e.getPointerCount() == 1) {
                        tx += e.getX() - lastX;
                        ty += e.getY() - lastY;
                        applyTransform();
                    }
                    lastX = e.getX();
                    lastY = e.getY();
                    break;
                case MotionEvent.ACTION_POINTER_UP:
                    lastX = e.getX(e.getActionIndex() == 0 ? 1 : 0);
                    lastY = e.getY(e.getActionIndex() == 0 ? 1 : 0);
                    break;
            }
            return true;
        });
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) { startPlayer(new Surface(st)); }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) { return true; }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture st) {}
        });
    }

    private void prepareVideo() {
        new Thread(() -> {
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            try {
                r.setDataSource(this, uri);
                String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                durationMs = d == null ? 0 : Long.parseLong(d);
                runOnUiThread(() -> {
                    if (durationMs <= 0) { Toast.makeText(this, R.string.editor_open_failed, Toast.LENGTH_SHORT).show(); finish(); return; }
                    range.setup(durationMs, maxMs);
                    updateInfo();
                    range.setListener((s, e, startMoved, user, fin) -> {
                        updateInfo();
                        if (player != null && playerReady) {
                            try { player.seekTo((int) (startMoved ? s : Math.max(s, e - 600))); } catch (Exception ignored) {}
                        }
                    });
                });
                int n = 9;
                int tw = Math.max(80, stageSize / n);
                for (int i = 0; i < n; i++) {
                    long at = durationMs * i / n * 1000L;
                    Bitmap b = r.getFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    if (b != null) {
                        int th = Math.max(1, b.getHeight() * tw / Math.max(1, b.getWidth()));
                        final Bitmap sc = Bitmap.createScaledBitmap(b, tw, Math.min(th, tw * 2), true);
                        runOnUiThread(() -> range.addThumb(sc));
                    }
                }
            } catch (Exception e) {
                runOnUiThread(() -> { Toast.makeText(this, R.string.editor_open_failed, Toast.LENGTH_SHORT).show(); finish(); });
            } finally {
                try { r.release(); } catch (Exception ignored) {}
            }
        }).start();
    }

    private void updateInfo() {
        long len = range.getEnd() - range.getStart();
        txtInfo.setText(getString(R.string.editor_range, len / 1000f, maxMs / 1000f));
    }

    private void startPlayer(Surface surface) {
        try {
            player = new MediaPlayer();
            player.setDataSource(this, uri);
            player.setSurface(surface);
            player.setVolume(0f, 0f);
            player.setOnPreparedListener(mp -> {
                vw = mp.getVideoWidth();
                vh = mp.getVideoHeight();
                playerReady = true;
                applyTransform();
                mp.seekTo((int) range.getStart());
                mp.start();
                main.post(loop);
            });
            player.setOnErrorListener((mp, w, e) -> true);
            player.prepareAsync();
        } catch (Exception e) {
            Toast.makeText(this, R.string.editor_open_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void applyTransform() {
        if (vw <= 0 || vh <= 0) return;
        float k = stageSize / (float) Math.min(vw, vh);
        float w = vw * k, h = vh * k;
        ViewGroup.LayoutParams lp = texture.getLayoutParams();
        if (lp.width != Math.round(w) || lp.height != Math.round(h)) {
            lp.width = Math.round(w);
            lp.height = Math.round(h);
            texture.setLayoutParams(lp);
        }
        float maxX = Math.max(0f, (w * zoom - stageSize) / 2f);
        float maxY = Math.max(0f, (h * zoom - stageSize) / 2f);
        tx = Math.max(-maxX, Math.min(maxX, tx));
        ty = Math.max(-maxY, Math.min(maxY, ty));
        texture.setPivotX(w / 2f);
        texture.setPivotY(h / 2f);
        texture.setScaleX(zoom);
        texture.setScaleY(zoom);
        texture.setTranslationX(tx);
        texture.setTranslationY(ty);
    }

    private void done() {
        if (!video) {
            if (cropView == null) return;
            setBusy(true);
            new Thread(() -> {
                try {
                    Bitmap sq = cropView.renderSquareBitmap(Math.max(512, outSize));
                    File f = new File(getCacheDir(), "edit_" + System.currentTimeMillis() + ".jpg");
                    try (FileOutputStream os = new FileOutputStream(f)) { sq.compress(Bitmap.CompressFormat.JPEG, 90, os); }
                    Intent r = new Intent();
                    r.putExtra(RES_PATH, f.getAbsolutePath());
                    r.putExtra(RES_KIND, "image");
                    runOnUiThread(() -> { setResult(RESULT_OK, r); finish(); AnimUtils.back(this); });
                } catch (Exception e) {
                    runOnUiThread(() -> { setBusy(false); Toast.makeText(this, R.string.photo_process_error, Toast.LENGTH_SHORT).show(); });
                }
            }).start();
            return;
        }
        if (!playerReady || vw <= 0) return;
        exportVideo();
    }

    @androidx.annotation.OptIn(markerClass = UnstableApi.class)
    private void exportVideo() {
        setBusy(true);
        try { if (player != null) player.pause(); } catch (Exception ignored) {}
        final long s = range.getStart(), e = range.getEnd();
        float k = stageSize / (float) Math.min(vw, vh);
        float wd = vw * k * zoom, hd = vh * k * zoom;
        float half = stageSize / 2f;
        float uL = 0.5f + (-half - tx) / wd, uR = 0.5f + (half - tx) / wd;
        float vT = 0.5f + (-half - ty) / hd, vB = 0.5f + (half - ty) / hd;
        float left = clampN(2f * uL - 1f), right = clampN(2f * uR - 1f);
        float top = clampN(1f - 2f * vT), bottom = clampN(1f - 2f * vB);
        final File out = new File(getCacheDir(), "edit_" + System.currentTimeMillis() + ".mp4");
        try {
            MediaItem item = new MediaItem.Builder().setUri(uri)
                    .setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(s).setEndPositionMs(e).build())
                    .build();
            List<Effect> fx = new ArrayList<>();
            fx.add(new Crop(left, right, bottom, top));
            fx.add(Presentation.createForWidthAndHeight(outSize, outSize, Presentation.LAYOUT_SCALE_TO_FIT));
            EditedMediaItem edited = new EditedMediaItem.Builder(item)
                    .setRemoveAudio(true)
                    .setEffects(new Effects(new ArrayList<AudioProcessor>(), fx))
                    .build();
            transformer = new Transformer.Builder(this)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .addListener(new Transformer.Listener() {
                        @Override public void onCompleted(Composition composition, ExportResult result) {
                            finishVideo(out, e - s);
                        }
                        @Override public void onError(Composition composition, ExportResult result, ExportException ex) {
                            setBusy(false);
                            Toast.makeText(MediaEditorActivity.this, getString(R.string.editor_export_failed), Toast.LENGTH_LONG).show();
                        }
                    }).build();
            transformer.start(edited, out.getAbsolutePath());
        } catch (Throwable t) {
            setBusy(false);
            Toast.makeText(this, R.string.editor_export_failed, Toast.LENGTH_LONG).show();
        }
    }

    private float clampN(float v) { return Math.max(-1f, Math.min(1f, v)); }

    private void finishVideo(final File out, final long len) {
        new Thread(() -> {
            String thumbPath = null;
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            try {
                r.setDataSource(out.getAbsolutePath());
                Bitmap b = r.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (b != null) {
                    Bitmap sq = Bitmap.createScaledBitmap(b, 512, 512, true);
                    File tf = new File(getCacheDir(), "edit_thumb_" + System.currentTimeMillis() + ".jpg");
                    try (FileOutputStream os = new FileOutputStream(tf)) { sq.compress(Bitmap.CompressFormat.JPEG, 88, os); }
                    thumbPath = tf.getAbsolutePath();
                }
            } catch (Exception ignored) {
            } finally {
                try { r.release(); } catch (Exception ignored) {}
            }
            final String tp = thumbPath;
            runOnUiThread(() -> {
                Intent res = new Intent();
                res.putExtra(RES_PATH, out.getAbsolutePath());
                res.putExtra(RES_KIND, "video");
                res.putExtra(RES_DURATION, len);
                if (tp != null) res.putExtra(RES_THUMB, tp);
                setResult(RESULT_OK, res);
                finish();
                AnimUtils.back(this);
            });
        }).start();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try { if (player != null && player.isPlaying()) player.pause(); } catch (Exception ignored) {}
    }

    @Override
    protected void onResume() {
        super.onResume();
        try { if (player != null && playerReady && !busyShown()) player.start(); } catch (Exception ignored) {}
    }

    private boolean busyShown() { return busy != null && busy.getVisibility() == View.VISIBLE; }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        main.removeCallbacks(loop);
        try { if (transformer != null) transformer.cancel(); } catch (Throwable ignored) {}
        try { if (player != null) { player.release(); player = null; } } catch (Exception ignored) {}
    }

    private class MaskView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);

        MaskView(android.content.Context c) {
            super(c);
            setLayerType(LAYER_TYPE_HARDWARE, null);
            paint.setColor(0x99000000);
            line.setStyle(Paint.Style.STROKE);
            line.setColor(0xFFFFFFFF);
            line.setStrokeWidth(2f * getResources().getDisplayMetrics().density);
            setClickable(false);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (circle) {
                int sc = c.saveLayer(0, 0, w, h, null);
                c.drawRect(0, 0, w, h, paint);
                Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
                clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
                c.drawCircle(w / 2f, h / 2f, Math.min(w, h) / 2f - 2f, clear);
                c.restoreToCount(sc);
                c.drawCircle(w / 2f, h / 2f, Math.min(w, h) / 2f - 2f, line);
            } else {
                Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
                grid.setColor(0x55FFFFFF);
                grid.setStrokeWidth(1f);
                for (int i = 1; i < 3; i++) {
                    c.drawLine(w * i / 3f, 0, w * i / 3f, h, grid);
                    c.drawLine(0, h * i / 3f, w, h * i / 3f, grid);
                }
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) { return false; }
    }
}
