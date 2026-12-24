package com.talksy.messenger.calls;

import android.content.Context;

import org.json.JSONObject;
import org.webrtc.AudioSource;
import org.webrtc.AudioTrack;
import org.webrtc.Camera2Enumerator;
import org.webrtc.CameraVideoCapturer;
import org.webrtc.DefaultVideoDecoderFactory;
import org.webrtc.DefaultVideoEncoderFactory;
import org.webrtc.EglBase;
import org.webrtc.IceCandidate;
import org.webrtc.MediaConstraints;
import org.webrtc.MediaStreamTrack;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.RtpTransceiver;
import org.webrtc.SdpObserver;
import org.webrtc.SessionDescription;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.SurfaceViewRenderer;
import org.webrtc.VideoCapturer;
import org.webrtc.VideoSource;
import org.webrtc.VideoTrack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Групповой звонок «каждый с каждым»: по одному PeerConnection на каждого участника, общий локальный звук и видео.
 * Медиа шифруется DTLS-SRTP (AES-GCM) напрямую между участниками. Сигналы наружу отдаются открытым JSON,
 * шифрование сигналов для сервера делает GroupCallSession.
 */
public class GroupCallManager {
    public interface Listener {
        void onSignal(long userId, String kind, String json);
        void onRemoteVideo(long userId, VideoTrack track);
        void onPeerState(long userId, PeerConnection.PeerConnectionState state);
        /** Уровни звука 0..1 по участникам (свой — под ключом 0). */
        void onLevels(Map<Long, Float> levels);
        void onError(String message);
    }

    private static final class Peer {
        PeerConnection pc;
        final List<IceCandidate> pending = new ArrayList<>();
        boolean remoteSet;
        VideoTrack remoteVideo;
        org.webrtc.RtpSender audioSender, videoSender;
    }

    private final Context app;
    private final Listener listener;
    private final List<PeerConnection.IceServer> ice;
    private EglBase egl;
    private PeerConnectionFactory factory;
    private AudioTrack audio;
    private VideoTrack video;
    private VideoSource videoSource;
    private VideoCapturer capturer;
    private SurfaceTextureHelper stHelper;
    private boolean capturing, frontCamera = true;
    private final Map<Long, Peer> peers = new HashMap<>();
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean disposed;
    private final Runnable levelsTick = new Runnable() {
        @Override public void run() {
            if (disposed) return;
            pollLevels();
            main.postDelayed(this, levelsMs);
        }
    };

    public GroupCallManager(Context ctx, List<PeerConnection.IceServer> ice, Listener l) {
        this.app = ctx.getApplicationContext();
        this.ice = ice;
        this.listener = l;
    }

    public EglBase.Context eglContext() { return egl == null ? null : egl.getEglBaseContext(); }

    public void start() {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(app).createInitializationOptions());
        egl = EglBase.create();
        factory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(new DefaultVideoEncoderFactory(egl.getEglBaseContext(), true, true))
                .setVideoDecoderFactory(new DefaultVideoDecoderFactory(egl.getEglBaseContext()))
                .createPeerConnectionFactory();
        MediaConstraints ac = new MediaConstraints();
        for (String c : new String[]{"googEchoCancellation", "googEchoCancellation2", "googNoiseSuppression", "googNoiseSuppression2",
                "googAutoGainControl", "googHighpassFilter"})
            ac.optional.add(new MediaConstraints.KeyValuePair(c, "true"));
        AudioSource src = factory.createAudioSource(ac);
        audio = factory.createAudioTrack("ga0", src);
        videoSource = factory.createVideoSource(false);
        video = factory.createVideoTrack("gv0", videoSource);
        main.postDelayed(levelsTick, 600);
    }

    private PeerConnection.RTCConfiguration config() {
        PeerConnection.RTCConfiguration c = new PeerConnection.RTCConfiguration(ice);
        c.sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN;
        c.continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY;
        c.bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE;
        c.rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE;
        c.cryptoOptions = org.webrtc.CryptoOptions.builder()
                .setEnableGcmCryptoSuites(true).setEnableAes128Sha1_32CryptoCipher(false)
                .setEnableEncryptedRtpHeaderExtensions(true).setRequireFrameEncryption(false).createCryptoOptions();
        if (new com.talksy.messenger.data.Prefs(app).getBool("call_relay_only", false))
            c.iceTransportsType = PeerConnection.IceTransportsType.RELAY;
        return c;
    }

    private Peer ensurePeer(final long uid) {
        Peer p = peers.get(uid);
        if (p != null) return p;
        final Peer np = new Peer();
        np.pc = factory.createPeerConnection(config(), new PeerConnection.Observer() {
            @Override public void onIceCandidate(IceCandidate c) {
                try {
                    listener.onSignal(uid, "ice", new JSONObject().put("sdpMid", c.sdpMid).put("sdpMLineIndex", c.sdpMLineIndex).put("candidate", c.sdp).toString());
                } catch (Exception ignored) { }
            }
            @Override public void onTrack(RtpTransceiver t) {
                MediaStreamTrack tr = t.getReceiver().track();
                if (tr instanceof VideoTrack) { np.remoteVideo = (VideoTrack) tr; listener.onRemoteVideo(uid, np.remoteVideo); }
            }
            @Override public void onConnectionChange(PeerConnection.PeerConnectionState s) { listener.onPeerState(uid, s); }
            @Override public void onSignalingChange(PeerConnection.SignalingState s) { }
            @Override public void onIceConnectionChange(PeerConnection.IceConnectionState s) { }
            @Override public void onIceConnectionReceivingChange(boolean b) { }
            @Override public void onIceGatheringChange(PeerConnection.IceGatheringState s) { }
            @Override public void onIceCandidatesRemoved(IceCandidate[] c) { }
            @Override public void onAddStream(org.webrtc.MediaStream s) { }
            @Override public void onRemoveStream(org.webrtc.MediaStream s) { }
            @Override public void onDataChannel(org.webrtc.DataChannel d) { }
            @Override public void onRenegotiationNeeded() { }
            @Override public void onAddTrack(org.webrtc.RtpReceiver r, org.webrtc.MediaStream[] s) { }
        });
        if (np.pc == null) { listener.onError("PeerConnection"); return np; }
        np.audioSender = np.pc.addTrack(audio);
        np.videoSender = np.pc.addTrack(video);
        pushPolicy(uid, np);   // видео-дорожка есть всегда: включение камеры не требует пересогласования
        peers.put(uid, np);
        return np;
    }

    // ---- политика нагрузки: звук всем, видео только «сцене», битрейты под число участников ----
    private java.util.Set<Long> videoPeers = new java.util.HashSet<>();
    private int total = 1;
    private int levelsMs = 600;

    public int levelsInterval() { return levelsMs; }

    public void applyPolicy(java.util.Set<Long> videoPeers, int total) {
        this.videoPeers = new java.util.HashSet<>(videoPeers);
        this.total = total;
        levelsMs = total > 20 ? 1800 : total > 10 ? 1200 : 600;
        for (Map.Entry<Long, Peer> e : new HashMap<>(peers).entrySet()) pushPolicy(e.getKey(), e.getValue());
        updateCaptureQuality();
    }

    private void pushPolicy(long uid, Peer p) {
        try {
            if (p.audioSender != null) {
                org.webrtc.RtpParameters ap = p.audioSender.getParameters();
                if (!ap.encodings.isEmpty()) {
                    ap.encodings.get(0).maxBitrateBps = total > 16 ? 20000 : total > 8 ? 28000 : 40000;
                    p.audioSender.setParameters(ap);
                }
            }
            if (p.videoSender != null) {
                org.webrtc.RtpParameters vp = p.videoSender.getParameters();
                if (!vp.encodings.isEmpty()) {
                    int n = Math.max(1, videoPeers.size());
                    org.webrtc.RtpParameters.Encoding en = vp.encodings.get(0);
                    en.active = videoPeers.contains(uid);
                    en.maxBitrateBps = n <= 2 ? 900000 : n <= 4 ? 500000 : 280000;
                    en.scaleResolutionDownBy = n <= 2 ? 1.0 : 2.0;
                    p.videoSender.setParameters(vp);
                }
            }
        } catch (Throwable ignored) { }
    }

    private void updateCaptureQuality() {
        if (capturer == null || !capturing) return;
        int n = videoPeers.size();
        try { capturer.changeCaptureFormat(n <= 2 ? 960 : 640, n <= 2 ? 540 : 360, n <= 4 ? 24 : 15); } catch (Throwable ignored) { }
    }

    public boolean hasPeer(long uid) { return peers.containsKey(uid); }

    public void offerTo(final long uid) {
        final Peer p = ensurePeer(uid);
        if (p.pc == null) return;
        p.pc.createOffer(new Obs() {
            @Override public void onCreateSuccess(SessionDescription sdp) {
                p.pc.setLocalDescription(new Obs(), sdp);
                sendSdp(uid, "offer", sdp);
            }
            @Override public void onCreateFailure(String e) { listener.onError("offer: " + e); }
        }, new MediaConstraints());
    }

    private void sendSdp(long uid, String kind, SessionDescription sdp) {
        try { listener.onSignal(uid, kind, new JSONObject().put("sdp", sdp.description).toString()); } catch (Exception ignored) { }
    }

    public void onSignal(final long uid, String kind, String json) {
        if (disposed) return;
        try {
            JSONObject o = new JSONObject(json);
            final Peer p = ensurePeer(uid);
            if (p.pc == null) return;
            if ("offer".equals(kind)) {
                p.pc.setRemoteDescription(new Obs() {
                    @Override public void onSetSuccess() {
                        p.remoteSet = true;
                        flush(p);
                        p.pc.createAnswer(new Obs() {
                            @Override public void onCreateSuccess(SessionDescription sdp) {
                                p.pc.setLocalDescription(new Obs(), sdp);
                                sendSdp(uid, "answer", sdp);
                            }
                        }, new MediaConstraints());
                    }
                }, new SessionDescription(SessionDescription.Type.OFFER, o.getString("sdp")));
            } else if ("answer".equals(kind)) {
                p.pc.setRemoteDescription(new Obs() {
                    @Override public void onSetSuccess() { p.remoteSet = true; flush(p); }
                }, new SessionDescription(SessionDescription.Type.ANSWER, o.getString("sdp")));
            } else if ("ice".equals(kind)) {
                IceCandidate c = new IceCandidate(o.optString("sdpMid"), o.optInt("sdpMLineIndex"), o.getString("candidate"));
                if (p.remoteSet) p.pc.addIceCandidate(c); else p.pending.add(c);
            }
        } catch (Exception e) { listener.onError("signal: " + e.getMessage()); }
    }

    private void flush(Peer p) {
        for (IceCandidate c : p.pending) p.pc.addIceCandidate(c);
        p.pending.clear();
    }

    public void removePeer(long uid) {
        Peer p = peers.remove(uid);
        if (p != null && p.pc != null) { try { p.pc.close(); p.pc.dispose(); } catch (Exception ignored) { } }
        listener.onRemoteVideo(uid, null);
    }

    public void setMuted(boolean muted) { if (audio != null) audio.setEnabled(!muted); }

    public void setVideoOn(boolean on) {
        if (video == null) return;
        if (on && !capturing) {
            capturer = createCapturer();
            if (capturer == null) { listener.onError("camera"); return; }
            stHelper = SurfaceTextureHelper.create("GCapture", egl.getEglBaseContext());
            capturer.initialize(stHelper, app, videoSource.getCapturerObserver());
            capturer.startCapture(960, 540, 24);
            capturing = true;
        } else if (!on && capturing) {
            try { capturer.stopCapture(); } catch (Exception ignored) { }
            try { capturer.dispose(); } catch (Exception ignored) { }
            if (stHelper != null) stHelper.dispose();
            capturer = null; stHelper = null; capturing = false;
        }
        video.setEnabled(on);
    }

    public void switchCamera() {
        if (capturer instanceof CameraVideoCapturer) { ((CameraVideoCapturer) capturer).switchCamera(null); frontCamera = !frontCamera; }
    }

    public boolean isFront() { return frontCamera; }
    public VideoTrack localVideo() { return video; }

    private VideoCapturer createCapturer() {
        Camera2Enumerator en = new Camera2Enumerator(app);
        for (String n : en.getDeviceNames()) if (en.isFrontFacing(n)) { CameraVideoCapturer c = en.createCapturer(n, null); if (c != null) return c; }
        for (String n : en.getDeviceNames()) { CameraVideoCapturer c = en.createCapturer(n, null); if (c != null) return c; }
        return null;
    }

    public void initRenderer(SurfaceViewRenderer r, boolean mirror) {
        r.init(egl.getEglBaseContext(), null);
        r.setMirror(mirror);
        r.setEnableHardwareScaler(true);
    }

    // ---- уровни звука для «говорит» ----
    private void pollLevels() {
        final Map<Long, Float> out = new HashMap<>();
        final int[] left = {peers.size()};
        if (left[0] == 0) { listener.onLevels(out); return; }
        for (final Map.Entry<Long, Peer> en : new HashMap<>(peers).entrySet()) {
            final Peer p = en.getValue();
            if (p.pc == null) { left[0]--; continue; }
            try {
                p.pc.getStats(report -> {
                    float in = 0, local = 0;
                    for (org.webrtc.RTCStats st : report.getStatsMap().values()) {
                        Map<String, Object> m = st.getMembers();
                        if ("inbound-rtp".equals(st.getType()) && "audio".equals(String.valueOf(m.get("kind"))) && m.get("audioLevel") instanceof Number)
                            in = Math.max(in, ((Number) m.get("audioLevel")).floatValue());
                        else if ("media-source".equals(st.getType()) && "audio".equals(String.valueOf(m.get("kind"))) && m.get("audioLevel") instanceof Number)
                            local = Math.max(local, ((Number) m.get("audioLevel")).floatValue());
                    }
                    synchronized (out) {
                        out.put(en.getKey(), in);
                        Float prev = out.get(0L);
                        out.put(0L, prev == null ? local : Math.max(prev, local));
                        if (--left[0] <= 0) { final Map<Long, Float> res = new HashMap<>(out); main.post(() -> { if (!disposed) listener.onLevels(res); }); }
                    }
                });
            } catch (Throwable t) { synchronized (out) { left[0]--; } }
        }
    }

    public void dispose() {
        disposed = true;
        main.removeCallbacksAndMessages(null);
        for (Long id : new ArrayList<>(peers.keySet())) removePeer(id);
        try { if (capturer != null) { capturer.stopCapture(); capturer.dispose(); } } catch (Exception ignored) { }
        if (stHelper != null) stHelper.dispose();
        if (factory != null) factory.dispose();
        if (egl != null) egl.release();
    }

    private static class Obs implements SdpObserver {
        @Override public void onCreateSuccess(SessionDescription s) { }
        @Override public void onSetSuccess() { }
        @Override public void onCreateFailure(String s) { }
        @Override public void onSetFailure(String s) { }
    }
}
