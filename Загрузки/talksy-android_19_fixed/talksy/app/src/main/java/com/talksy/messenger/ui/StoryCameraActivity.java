package com.talksy.messenger.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.FallbackStrategy;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.Str;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Камера для историй: тап — фото, удержание — видео до 30 с (кольцо прогресса), переворот, вспышка, таймер 3/10 с.
 * Результат: Intent с data=Uri файла и extra "video" (boolean).
 */
public class StoryCameraActivity extends BaseActivity {
    public static final String EXTRA_VIDEO = "video";
    private static final int MAX_VIDEO_MS = 30_000;

    private PreviewView preview;
    private ProcessCameraProvider provider;
    private Camera camera;
    private ImageCapture imageCapture;
    private VideoCapture<Recorder> videoCapture;
    private Recording recording;
    private boolean front = false, flash = false, audioOk = false;
    private int timerSec = 0;
    private ShutterView shutter;
    private TextView btnFlash, btnTimer, countdown, hint;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private long recStart;
    private boolean busy;

    private final ActivityResultLauncher<String[]> perms =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), r -> {
                if (!Boolean.TRUE.equals(r.get(Manifest.permission.CAMERA)) && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                    Toast.makeText(this, Str.t(R.string.sc_need_camera), Toast.LENGTH_LONG).show();
                    finish();
                    return;
                }
                startCamera();
            });

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private TextView pill(String t) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextColor(Color.WHITE); v.setTextSize(18); v.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL); g.setColor(0x55000000);
        v.setBackground(g);
        return v;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        preview = new PreviewView(this);
        preview.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        root.addView(preview, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12), dp(36), dp(12), 0);
        TextView close = pill("✕");
        close.setOnClickListener(v -> finish());
        top.addView(close, new LinearLayout.LayoutParams(dp(44), dp(44)));
        View sp = new View(this);
        top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        btnTimer = pill("⏱");
        btnTimer.setOnClickListener(v -> { timerSec = timerSec == 0 ? 3 : timerSec == 3 ? 10 : 0; btnTimer.setText(timerSec == 0 ? "⏱" : String.valueOf(timerSec)); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
        lp.setMarginEnd(dp(10));
        top.addView(btnTimer, lp);
        btnFlash = pill("⚡");
        btnFlash.setAlpha(0.6f);
        btnFlash.setOnClickListener(v -> { flash = !flash; btnFlash.setAlpha(flash ? 1f : 0.6f); btnFlash.setTextColor(flash ? 0xFFFFD84D : Color.WHITE); applyFlash(); });
        top.addView(btnFlash, new LinearLayout.LayoutParams(dp(44), dp(44)));
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        countdown = new TextView(this);
        countdown.setTextColor(Color.WHITE); countdown.setTextSize(96); countdown.setGravity(Gravity.CENTER);
        countdown.setShadowLayer(12, 0, 0, 0xAA000000);
        countdown.setVisibility(View.GONE);
        root.addView(countdown, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        hint = new TextView(this);
        hint.setText(Str.t(R.string.sc_hint));
        hint.setTextColor(0xCCFFFFFF); hint.setTextSize(13); hint.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        hlp.bottomMargin = dp(128);
        root.addView(hint, hlp);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER);
        bottom.setPadding(dp(24), 0, dp(24), dp(30));
        View l = new View(this);
        bottom.addView(l, new LinearLayout.LayoutParams(0, 1, 1f));
        shutter = new ShutterView(this);
        bottom.addView(shutter, new LinearLayout.LayoutParams(dp(84), dp(84)));
        FrameLayout flipWrap = new FrameLayout(this);
        TextView flip = pill("⟲");
        flip.setOnClickListener(v -> { front = !front; bind(); });
        flipWrap.addView(flip, new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER));
        bottom.addView(flipWrap, new LinearLayout.LayoutParams(0, dp(84), 1f));
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        setContentView(root);

        shutter.setOnTouchListener(new View.OnTouchListener() {
            long down; boolean longFired;
            final Runnable lp2 = () -> { longFired = true; startRecording(); };
            @SuppressLint("ClickableViewAccessibility")
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN: longFired = false; down = System.currentTimeMillis(); main.postDelayed(lp2, 400); shutter.setPressedState(true); return true;
                    case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                        main.removeCallbacks(lp2); shutter.setPressedState(false);
                        if (longFired) stopRecording(); else if (e.getAction() == MotionEvent.ACTION_UP) shootPhoto();
                        return true;
                }
                return false;
            }
        });

        boolean cam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        audioOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        if (cam) startCamera(); else perms.launch(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO});
    }

    private void startCamera() {
        audioOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        final com.google.common.util.concurrent.ListenableFuture<ProcessCameraProvider> f = ProcessCameraProvider.getInstance(this);
        f.addListener(() -> {
            try { provider = f.get(); bind(); } catch (Exception e) { Toast.makeText(this, Str.t(R.string.sc_failed), Toast.LENGTH_LONG).show(); finish(); }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bind() {
        if (provider == null) return;
        provider.unbindAll();
        CameraSelector sel = front ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA;
        Preview pv = new Preview.Builder().build();
        pv.setSurfaceProvider(preview.getSurfaceProvider());
        imageCapture = new ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build();
        Recorder rec = new Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))).build();
        videoCapture = VideoCapture.withOutput(rec);
        try {
            camera = provider.bindToLifecycle(this, sel, pv, imageCapture, videoCapture);
        } catch (Exception e) {
            // слабые устройства не тянут три потока: тогда без видео
            try { videoCapture = null; camera = provider.bindToLifecycle(this, sel, pv, imageCapture); }
            catch (Exception e2) { Toast.makeText(this, Str.t(R.string.sc_failed), Toast.LENGTH_LONG).show(); finish(); return; }
        }
        applyFlash();
    }

    private void applyFlash() {
        if (imageCapture != null) imageCapture.setFlashMode(flash ? ImageCapture.FLASH_MODE_ON : ImageCapture.FLASH_MODE_OFF);
    }

    private File outFile(String ext) { return new File(getCacheDir(), "story_" + System.currentTimeMillis() + ext); }

    private void shootPhoto() {
        if (busy || imageCapture == null) return;
        busy = true;
        if (timerSec <= 0) { takePhoto(); return; }
        countdown(timerSec, this::takePhoto);
    }

    private void countdown(int left, Runnable then) {
        if (left <= 0) { countdown.setVisibility(View.GONE); then.run(); return; }
        countdown.setVisibility(View.VISIBLE);
        countdown.setText(String.valueOf(left));
        countdown.setScaleX(1.4f); countdown.setScaleY(1.4f); countdown.setAlpha(1f);
        countdown.animate().scaleX(1f).scaleY(1f).alpha(0.4f).setDuration(900).start();
        main.postDelayed(() -> countdown(left - 1, then), 1000);
    }

    private void takePhoto() {
        final File f = outFile(".jpg");
        ImageCapture.Metadata md = new ImageCapture.Metadata();
        md.setReversedHorizontal(front);
        imageCapture.takePicture(new ImageCapture.OutputFileOptions.Builder(f).setMetadata(md).build(), io, new ImageCapture.OnImageSavedCallback() {
            @Override public void onImageSaved(ImageCapture.OutputFileResults r) { main.post(() -> done(f, false)); }
            @Override public void onError(ImageCaptureException e) { main.post(() -> { busy = false; Toast.makeText(StoryCameraActivity.this, Str.t(R.string.sc_failed), Toast.LENGTH_SHORT).show(); }); }
        });
    }

    @SuppressLint("MissingPermission")
    private void startRecording() {
        if (busy || videoCapture == null) { if (videoCapture == null) Toast.makeText(this, Str.t(R.string.sc_no_video), Toast.LENGTH_SHORT).show(); return; }
        busy = true;
        final File f = outFile(".mp4");
        androidx.camera.video.PendingRecording pr = videoCapture.getOutput().prepareRecording(this, new FileOutputOptions.Builder(f).build());
        if (audioOk) pr = pr.withAudioEnabled();
        if (flash && camera != null) camera.getCameraControl().enableTorch(true);
        hint.setVisibility(View.INVISIBLE);
        recStart = System.currentTimeMillis();
        recording = pr.start(ContextCompat.getMainExecutor(this), ev -> {
            if (ev instanceof VideoRecordEvent.Finalize) {
                VideoRecordEvent.Finalize fin = (VideoRecordEvent.Finalize) ev;
                if (camera != null) camera.getCameraControl().enableTorch(false);
                shutter.setProgress(0f);
                recording = null;
                if (fin.hasError() && (!f.exists() || f.length() < 1024)) {
                    busy = false;
                    hint.setVisibility(View.VISIBLE);
                    Toast.makeText(this, Str.t(R.string.sc_failed), Toast.LENGTH_SHORT).show();
                } else done(f, true);
            }
        });
        main.post(new Runnable() {
            @Override public void run() {
                if (recording == null) return;
                long el = System.currentTimeMillis() - recStart;
                shutter.setProgress(Math.min(1f, el / (float) MAX_VIDEO_MS));
                if (el >= MAX_VIDEO_MS) { stopRecording(); return; }
                main.postDelayed(this, 50);
            }
        });
    }

    private void stopRecording() {
        Recording r = recording;
        if (r != null) { r.stop(); }
    }

    private void done(File f, boolean video) {
        setResult(RESULT_OK, new Intent().setData(Uri.fromFile(f)).putExtra(EXTRA_VIDEO, video));
        finish();
    }

    @Override protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        try { if (recording != null) recording.stop(); } catch (Exception ignored) { }
        io.shutdown();
        super.onDestroy();
    }

    /** Кнопка-затвор: белое кольцо, красный круг при записи и дуга прогресса. */
    private static final class ShutterView extends View {
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG), core = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float progress; private boolean down;
        ShutterView(android.content.Context c) {
            super(c);
            ring.setStyle(Paint.Style.STROKE); ring.setColor(Color.WHITE);
            core.setColor(Color.WHITE);
            arc.setStyle(Paint.Style.STROKE); arc.setColor(0xFFFF3B4A); arc.setStrokeCap(Paint.Cap.ROUND);
        }
        void setProgress(float p) { progress = p; postInvalidate(); }
        void setPressedState(boolean d) { down = d; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), cx = w / 2f, r = w / 2f - 8;
            float sw = w * 0.07f;
            ring.setStrokeWidth(sw); arc.setStrokeWidth(sw);
            c.drawCircle(cx, cx, r, ring);
            boolean rec = progress > 0f;
            core.setColor(rec ? 0xFFFF3B4A : Color.WHITE);
            c.drawCircle(cx, cx, (down || rec) ? r * 0.62f : r * 0.78f, core);
            if (rec) c.drawArc(new RectF(cx - r, cx - r, cx + r, cx + r), -90, 360 * progress, false, arc);
        }
    }
}
