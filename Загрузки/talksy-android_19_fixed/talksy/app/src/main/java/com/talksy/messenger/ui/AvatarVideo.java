package com.talksy.messenger.ui;

import android.content.Context;
import android.graphics.Outline;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

import com.talksy.messenger.data.TrafficStats;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.MediaCache;

import org.json.JSONObject;

public class AvatarVideo {

    private TextureView tv;
    private MediaPlayer mp;
    private boolean released;
    private ViewGroup holder;

    public static AvatarVideo attach(final Context ctx, final ViewGroup holder, final long userId) {
        final AvatarVideo av = new AvatarVideo();
        av.holder = holder;
        if (userId <= 0) return av;
        final ApiClient api = new ApiClient(ctx.getApplicationContext());
        api.supportGet("/avatars/video_of?ids=" + userId, (ok, json, err) -> {
            if (av.released || !ok || json == null) return;
            JSONObject m = json.optJSONObject("videos");
            String url = m == null ? "" : m.optString(String.valueOf(userId), "");
            if (url.isEmpty()) return;
            final String full = api.getBaseUrl() + url;
            MediaCache.withLocalPath(full, TrafficStats.CAT_OTHER, path -> {
                if (av.released || path == null) return;
                av.play(ctx, path);
            });
        });
        return av;
    }

    public void play(Context ctx, final String path) {
        if (released || holder == null) return;
        holder.setClipToOutline(true);
        holder.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        tv = new TextureView(ctx);
        tv.setAlpha(0f);
        holder.addView(tv, new FrameLayout.LayoutParams(-1, -1));
        tv.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                try {
                    mp = new MediaPlayer();
                    mp.setDataSource(path);
                    mp.setSurface(new Surface(st));
                    mp.setLooping(true);
                    mp.setVolume(0f, 0f);
                    mp.setOnPreparedListener(p -> { p.start(); if (tv != null) tv.animate().alpha(1f).setDuration(350).start(); });
                    mp.setOnErrorListener((p, a, b) -> true);
                    mp.prepareAsync();
                } catch (Exception ignored) {}
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) { return true; }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture st) {}
        });
    }

    public void release() {
        released = true;
        try { if (mp != null) { mp.release(); mp = null; } } catch (Exception ignored) {}
        try { if (holder != null && tv != null) holder.removeView(tv); } catch (Exception ignored) {}
    }
}
