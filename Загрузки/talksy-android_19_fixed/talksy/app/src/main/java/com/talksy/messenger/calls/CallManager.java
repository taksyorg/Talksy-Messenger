package com.talksy.messenger.calls;

import android.content.Context;
import android.util.Log;

import org.webrtc.AudioSource;
import org.webrtc.AudioTrack;
import org.webrtc.Camera2Enumerator;
import org.webrtc.CameraVideoCapturer;
import org.webrtc.DefaultVideoDecoderFactory;
import org.webrtc.DefaultVideoEncoderFactory;
import org.webrtc.EglBase;
import org.webrtc.IceCandidate;
import org.webrtc.RtpTransceiver;
import org.webrtc.MediaStreamTrack;
import org.webrtc.MediaConstraints;
import org.webrtc.MediaStream;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.RtpReceiver;
import org.webrtc.SdpObserver;
import org.webrtc.SessionDescription;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.SurfaceViewRenderer;
import org.webrtc.VideoCapturer;
import org.webrtc.VideoSource;
import org.webrtc.VideoTrack;

import java.util.ArrayList;
import java.util.List;

public class CallManager {
    private static final String TAG = "CallManager";

    public interface Listener {

        void onLocalDescription(SessionDescription sdp);

        void onIceCandidate(IceCandidate candidate);

        void onRemoteVideoTrack(VideoTrack track);
        void onConnectionStateChanged(PeerConnection.PeerConnectionState state);
        void onError(String message);
    }

    private final Context appContext;
    private final Listener listener;
    private final boolean videoEnabled;

    private EglBase eglBase;
    private PeerConnectionFactory factory;
    private PeerConnection peerConnection;

    private VideoCapturer videoCapturer;
    private SurfaceTextureHelper surfaceTextureHelper;
    private AudioTrack localAudioTrack;
    private VideoTrack localVideoTrack;

    private SurfaceViewRenderer localRenderer;
    private SurfaceViewRenderer remoteRenderer;

    public CallManager(Context ctx, boolean videoEnabled, Listener listener) {
        this.appContext = ctx.getApplicationContext();
        this.videoEnabled = videoEnabled;
        this.listener = listener;
    }

    public void start(List<PeerConnection.IceServer> iceServers) {
        PeerConnectionFactory.InitializationOptions initOptions =
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .createInitializationOptions();
        PeerConnectionFactory.initialize(initOptions);

        eglBase = EglBase.create();

        PeerConnectionFactory.Options options = new PeerConnectionFactory.Options();
        factory = PeerConnectionFactory.builder()
                .setOptions(options)
                .setVideoEncoderFactory(new DefaultVideoEncoderFactory(eglBase.getEglBaseContext(), true, true))
                .setVideoDecoderFactory(new DefaultVideoDecoderFactory(eglBase.getEglBaseContext()))
                .createPeerConnectionFactory();

        PeerConnection.RTCConfiguration rtcConfig = new PeerConnection.RTCConfiguration(iceServers);
        rtcConfig.sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN;
        rtcConfig.continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY;
        rtcConfig.bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE;
        rtcConfig.rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE;
        // медиа шифруется DTLS-SRTP; включаем AEAD-наборы AES-GCM и шифрование заголовков RTP (уровни звука не утекают)
        rtcConfig.cryptoOptions = org.webrtc.CryptoOptions.builder()
                .setEnableGcmCryptoSuites(true)
                .setEnableAes128Sha1_32CryptoCipher(false)
                .setEnableEncryptedRtpHeaderExtensions(true)
                .setRequireFrameEncryption(false)
                .createCryptoOptions();
        // «Скрыть IP»: всё идёт только через TURN-сервер, собеседник не видит ваш адрес
        if (new com.talksy.messenger.data.Prefs(appContext).getBool("call_relay_only", false))
            rtcConfig.iceTransportsType = PeerConnection.IceTransportsType.RELAY;

        peerConnection = factory.createPeerConnection(rtcConfig, new PeerConnection.Observer() {
            @Override public void onIceCandidate(IceCandidate candidate) {
                listener.onIceCandidate(candidate);
            }
            @Override public void onAddStream(MediaStream stream) {
                if (!stream.videoTracks.isEmpty()) {
                    listener.onRemoteVideoTrack(stream.videoTracks.get(0));
                }
            }
            @Override public void onTrack(RtpTransceiver transceiver) {
                MediaStreamTrack track = transceiver.getReceiver().track();
                if (track instanceof VideoTrack) {
                    listener.onRemoteVideoTrack((VideoTrack) track);
                }
            }
            @Override public void onConnectionChange(PeerConnection.PeerConnectionState state) {
                listener.onConnectionStateChanged(state);
            }
            @Override public void onIceConnectionChange(PeerConnection.IceConnectionState s) { }
            @Override public void onIceConnectionReceivingChange(boolean b) { }
            @Override public void onIceGatheringChange(PeerConnection.IceGatheringState s) { }
            @Override public void onIceCandidatesRemoved(IceCandidate[] candidates) { }
            @Override public void onSignalingChange(PeerConnection.SignalingState s) { }
            @Override public void onAddTrack(RtpReceiver receiver, MediaStream[] streams) { }
            @Override public void onRemoveStream(MediaStream stream) { }
            @Override public void onDataChannel(org.webrtc.DataChannel channel) { }
            @Override public void onRenegotiationNeeded() { }
        });

        if (peerConnection == null) {
            listener.onError(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_ea49322a));
            return;
        }

        setupLocalMedia();
    }

    private void setupLocalMedia() {
        MediaConstraints audioC = new MediaConstraints();
        for (String c : new String[]{"googEchoCancellation", "googEchoCancellation2", "googNoiseSuppression", "googNoiseSuppression2",
                "googAutoGainControl", "googHighpassFilter", "googTypingNoiseDetection"})
            audioC.optional.add(new MediaConstraints.KeyValuePair(c, "true"));
        AudioSource audioSource = factory.createAudioSource(audioC);
        localAudioTrack = factory.createAudioTrack("audio0", audioSource);
        peerConnection.addTrack(localAudioTrack);

        if (videoEnabled) {
            videoCapturer = createCameraCapturer();
            if (videoCapturer != null) {
                surfaceTextureHelper = SurfaceTextureHelper.create("CaptureThread", eglBase.getEglBaseContext());
                VideoSource videoSource = factory.createVideoSource(false);
                videoCapturer.initialize(surfaceTextureHelper, appContext, videoSource.getCapturerObserver());
                videoCapturer.startCapture(1280, 720, 30);

                localVideoTrack = factory.createVideoTrack("video0", videoSource);
                if (localRenderer != null) localVideoTrack.addSink(localRenderer);
                peerConnection.addTrack(localVideoTrack);
            }
        }
    }

    private VideoCapturer createCameraCapturer() {
        Camera2Enumerator enumerator = new Camera2Enumerator(appContext);
        String[] names = enumerator.getDeviceNames();

        for (String name : names) {
            if (enumerator.isFrontFacing(name)) {
                CameraVideoCapturer capturer = enumerator.createCapturer(name, null);
                if (capturer != null) return capturer;
            }
        }
        for (String name : names) {
            CameraVideoCapturer capturer = enumerator.createCapturer(name, null);
            if (capturer != null) return capturer;
        }
        return null;
    }

    private boolean localInit, remoteInit, disposed, remoteDescSet;
    private final List<IceCandidate> pendingCandidates = new ArrayList<>();

    public void setLocalRenderer(SurfaceViewRenderer view) {
        if (disposed || eglBase == null) return;
        if (this.localRenderer != null && this.localRenderer != view) {
            try { if (localVideoTrack != null) localVideoTrack.removeSink(this.localRenderer); this.localRenderer.release(); } catch (Exception ignored) { }
            localInit = false;
        }
        this.localRenderer = view;
        if (!localInit) { try { view.init(eglBase.getEglBaseContext(), null); } catch (IllegalStateException ignored) { } localInit = true; }
        view.setMirror(true);
        if (localVideoTrack != null) localVideoTrack.addSink(view);
    }

    public void setRemoteRenderer(SurfaceViewRenderer view) {
        if (disposed || eglBase == null) return;
        if (this.remoteRenderer != null && this.remoteRenderer != view) {
            try { this.remoteRenderer.release(); } catch (Exception ignored) { }
            remoteInit = false;
        }
        this.remoteRenderer = view;
        if (!remoteInit) { try { view.init(eglBase.getEglBaseContext(), null); } catch (IllegalStateException ignored) { } remoteInit = true; }
    }

    public void createOffer() {
        MediaConstraints constraints = new MediaConstraints();
        peerConnection.createOffer(new SimpleSdpObserver() {
            @Override public void onCreateSuccess(SessionDescription sdp) {
                peerConnection.setLocalDescription(new SimpleSdpObserver(), sdp);
                listener.onLocalDescription(sdp);
            }
            @Override public void onCreateFailure(String error) {
                listener.onError(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_2f5f65b6) + error);
            }
        }, constraints);
    }

    public void createAnswer() {
        MediaConstraints constraints = new MediaConstraints();
        peerConnection.createAnswer(new SimpleSdpObserver() {
            @Override public void onCreateSuccess(SessionDescription sdp) {
                peerConnection.setLocalDescription(new SimpleSdpObserver(), sdp);
                listener.onLocalDescription(sdp);
            }
            @Override public void onCreateFailure(String error) {
                listener.onError(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_d8f53224) + error);
            }
        }, constraints);
    }

    public void setRemoteDescription(SessionDescription.Type type, String sdp) {
        if (peerConnection == null) return;
        peerConnection.setRemoteDescription(new SimpleSdpObserver() {
            @Override public void onSetSuccess() {
                remoteDescSet = true;
                if (type == SessionDescription.Type.OFFER) createAnswer();   // answer только после применения offer, иначе «звонок не соединяется»
                synchronized (pendingCandidates) {
                    for (IceCandidate c : pendingCandidates) { try { peerConnection.addIceCandidate(c); } catch (Exception e) { Log.w(TAG, "late ICE", e); } }
                    pendingCandidates.clear();
                }
            }
            @Override public void onSetFailure(String error) {
                listener.onError("Не удалось применить описание собеседника: " + error);
            }
        }, new SessionDescription(type, sdp));
    }

    /** Пересоздать ICE при смене сети/потере пакетов: вызывающая сторона отправляет новый offer (iceRestart). */
    public void restartIce() {
        if (peerConnection == null || disposed) return;
        try { peerConnection.restartIce(); } catch (Exception e) { Log.w(TAG, "restartIce", e); }
    }

    public void addIceCandidate(String sdpMid, int sdpMLineIndex, String candidate) {
        if (peerConnection == null || disposed) return;
        IceCandidate c = new IceCandidate(sdpMid, sdpMLineIndex, candidate);
        synchronized (pendingCandidates) {
            if (!remoteDescSet) { pendingCandidates.add(c); return; }   // кандидат пришёл раньше offer/answer — не теряем
        }
        try { peerConnection.addIceCandidate(c); } catch (Exception e) { Log.w(TAG, "addIceCandidate", e); }
    }

    public void setMicMuted(boolean muted) {
        if (localAudioTrack != null) localAudioTrack.setEnabled(!muted);
    }

    public void setCameraEnabled(boolean enabled) {
        if (localVideoTrack != null) localVideoTrack.setEnabled(enabled);
    }

    /** Качество связи по статистике WebRTC: rtt (мс), потери (%) и уровень 0..3 (0 — нет данных). */
    public interface QualityCb { void on(int level, int rttMs, int lossPct, boolean relayed); }

    public void getQuality(QualityCb cb) {
        if (peerConnection == null) return;
        try {
            peerConnection.getStats(report -> {
                double rtt = -1; long lost = 0, recv = 0; boolean relayed = false;
                String selected = null;
                for (org.webrtc.RTCStats st : report.getStatsMap().values()) {
                    java.util.Map<String, Object> m = st.getMembers();
                    if ("transport".equals(st.getType()) && m.get("selectedCandidatePairId") != null) selected = String.valueOf(m.get("selectedCandidatePairId"));
                }
                for (org.webrtc.RTCStats st : report.getStatsMap().values()) {
                    java.util.Map<String, Object> m = st.getMembers();
                    String t = st.getType();
                    if ("candidate-pair".equals(t) && (st.getId().equals(selected) || Boolean.TRUE.equals(m.get("nominated")) && selected == null)) {
                        Object r = m.get("currentRoundTripTime");
                        if (r instanceof Number) rtt = ((Number) r).doubleValue() * 1000;
                        Object lc = m.get("localCandidateId");
                        org.webrtc.RTCStats lcs = lc == null ? null : report.getStatsMap().get(String.valueOf(lc));
                        if (lcs != null && "relay".equals(String.valueOf(lcs.getMembers().get("candidateType")))) relayed = true;
                    } else if ("inbound-rtp".equals(t)) {
                        Object l = m.get("packetsLost"), r = m.get("packetsReceived");
                        if (l instanceof Number) lost += ((Number) l).longValue();
                        if (r instanceof Number) recv += ((Number) r).longValue();
                    }
                }
                int loss = recv + lost > 0 ? (int) Math.round(lost * 100.0 / (recv + lost)) : 0;
                int level = rtt < 0 ? 0 : (rtt < 150 && loss < 3) ? 3 : (rtt < 350 && loss < 8) ? 2 : 1;
                cb.on(level, rtt < 0 ? 0 : (int) Math.round(rtt), loss, relayed);
            });
        } catch (Throwable ignored) {}
    }

    public void switchCamera() {
        if (videoCapturer instanceof CameraVideoCapturer) {
            ((CameraVideoCapturer) videoCapturer).switchCamera(null);
        }
    }

    public synchronized void dispose() {
        if (disposed) return;
        disposed = true;
        try { if (localVideoTrack != null && localRenderer != null) localVideoTrack.removeSink(localRenderer); } catch (Exception ignored) { }
        try { if (videoCapturer != null) { videoCapturer.stopCapture(); videoCapturer.dispose(); } } catch (Exception e) { Log.w(TAG, "dispose videoCapturer", e); }
        try { if (localRenderer != null) localRenderer.release(); } catch (Exception ignored) { }
        try { if (remoteRenderer != null) remoteRenderer.release(); } catch (Exception ignored) { }
        try { if (peerConnection != null) { peerConnection.close(); peerConnection.dispose(); } } catch (Exception e) { Log.w(TAG, "pc", e); }
        try { if (surfaceTextureHelper != null) surfaceTextureHelper.dispose(); } catch (Exception ignored) { }
        try { if (factory != null) factory.dispose(); } catch (Exception ignored) { }
        try { if (eglBase != null) eglBase.release(); } catch (Exception ignored) { }
        peerConnection = null; factory = null; eglBase = null;
    }

    public static List<PeerConnection.IceServer> defaultIceServers(String turnUrl, String turnUser, String turnPass) {
        List<PeerConnection.IceServer> servers = new ArrayList<>();
        servers.add(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer());
        servers.add(PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer());
        if (turnUrl != null && !turnUrl.isEmpty()) {
            PeerConnection.IceServer.Builder b = PeerConnection.IceServer.builder(turnUrl);
            if (turnUser != null && !turnUser.isEmpty()) b.setUsername(turnUser).setPassword(turnPass);
            servers.add(b.createIceServer());
        }
        return servers;
    }

    private static class SimpleSdpObserver implements SdpObserver {
        @Override public void onCreateSuccess(SessionDescription sessionDescription) { }
        @Override public void onSetSuccess() { }
        @Override public void onCreateFailure(String s) { }
        @Override public void onSetFailure(String s) { }
    }
}
