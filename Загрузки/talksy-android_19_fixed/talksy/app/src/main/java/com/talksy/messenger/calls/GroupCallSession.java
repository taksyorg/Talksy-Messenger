package com.talksy.messenger.calls;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import com.talksy.messenger.data.GroupCalls;
import com.talksy.messenger.net.ApiClient;

import org.webrtc.PeerConnection;
import org.webrtc.VideoTrack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Живой групповой звонок, не привязанный к экрану: можно свернуть звонок и вернуться. Опрашивает сервер, ведёт
 * сигналинг (SDP/ICE шифруются открытым ключом получателя), управляет GroupCallManager и состоянием участников.
 */
public final class GroupCallSession implements GroupCallManager.Listener {
    public interface Ui {
        void onChanged();
        void onReaction(long userId, String emoji);
        void onEnded(String reason);
    }

    public static final class ChatItem { public long id, userId; public String name, text; public long at; }

    private static GroupCallSession current;
    public static GroupCallSession current() { return current; }

    public static boolean isActive(long groupId) { return current != null && current.groupId == groupId && !current.ended; }

    private final Context app;
    private final ApiClient api;
    public final long callId, groupId;
    public final String groupName;
    public long myId, myJoinedAt;
    public long creatorId;
    public boolean muted = true, video, hand, forcedMuted, ended, reconnecting, allEncrypted = true;
    public final List<GroupCalls.Member> members = new ArrayList<>();
    public final Map<Long, Long> speakingUntil = new HashMap<>();
    public final Map<Long, PeerConnection.PeerConnectionState> peerStates = new HashMap<>();
    public final Map<Long, VideoTrack> remoteVideos = new HashMap<>();
    public final List<ChatItem> chat = new ArrayList<>();
    public long pinned;
    public long startedAtMs = System.currentTimeMillis();
    private final CallSignalCodec codec = new CallSignalCodec();
    private final Map<Long, String> keys = new HashMap<>();
    public int stageSize = 8;
    private GroupCallManager manager;
    private Ui ui;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService crypto = Executors.newSingleThreadExecutor();
    private final Set<Long> offered = new HashSet<>();
    private long lastSig, lastChat;
    private int offerSlot;
    private boolean polling;
    private int failures;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (ended) return;
            poll();
            main.postDelayed(this, members.size() > 12 ? 1000 : 700);
        }
    };

    private GroupCallSession(Context c, long callId, long groupId, String groupName) {
        this.app = c.getApplicationContext();
        this.api = new ApiClient(app);
        this.callId = callId; this.groupId = groupId; this.groupName = groupName;
    }

    public interface StartCb { void on(GroupCallSession s, String error); }

    /** Вступает в звонок. Вызывать после выдачи разрешений на микрофон. */
    public static void join(Context c, long callId, long groupId, String groupName, StartCb cb) {
        if (current != null && !current.ended) {
            if (current.callId == callId) { cb.on(current, null); return; }
            current.leave();
        }
        final GroupCallSession s = new GroupCallSession(c, callId, groupId, groupName);
        GroupCalls.join(s.api, callId, (members, myId, err) -> {
            if (members == null) { cb.on(null, err); return; }
            s.myId = myId;
            for (GroupCalls.Member m : members) if (m.id == myId) s.myJoinedAt = m.joinedAtMs;
            s.members.addAll(members);
            for (GroupCalls.Member m : members) if (m.publicKey != null && !m.publicKey.isEmpty()) s.keys.put(m.id, m.publicKey);
            current = s;
            s.startMedia();
            s.afterMembers();
            s.main.postDelayed(s.tick, 700);
            try { c.getApplicationContext().startService(new Intent(c.getApplicationContext(), GroupCallService.class)); } catch (Throwable ignored) { }
            cb.on(s, null);
        });
    }

    private void startMedia() {
        List<PeerConnection.IceServer> ice = CallManager.defaultIceServers(
                "turn:" + com.talksy.messenger.BuildConfig.TURN_HOST + ":3478?transport=udp",
                com.talksy.messenger.BuildConfig.TURN_USER, com.talksy.messenger.BuildConfig.TURN_PASS);
        ice.add(PeerConnection.IceServer.builder("turn:" + com.talksy.messenger.BuildConfig.TURN_HOST + ":3478?transport=tcp")
                .setUsername(com.talksy.messenger.BuildConfig.TURN_USER).setPassword(com.talksy.messenger.BuildConfig.TURN_PASS).createIceServer());
        manager = new GroupCallManager(app, ice, this);
        manager.start();
        manager.setMuted(true);
        GroupCalls.state(api, callId, "muted", true);
    }

    public GroupCallManager manager() { return manager; }
    public void setUi(Ui u) { this.ui = u; }
    private void changed() { if (ui != null) ui.onChanged(); }

    public GroupCalls.Member member(long id) {
        for (GroupCalls.Member m : members) if (m.id == id) return m;
        return null;
    }

    public boolean canModerate(Context c) {
        return myId == creatorId;
    }

    // ---- действия пользователя ----
    public void toggleMute() {
        if (muted && forcedMuted) return;
        muted = !muted;
        manager.setMuted(muted);
        GroupCalls.stateCb(api, callId, "muted", muted, (ok, e) -> { });
        changed();
    }

    public boolean toggleVideo() {
        if (!video && !canSendVideo()) return false;
        video = !video;
        manager.setVideoOn(video);
        GroupCalls.state(api, callId, "video", video);
        changed();
        return true;
    }

    public void toggleHand() {
        hand = !hand;
        GroupCalls.state(api, callId, "hand", hand);
        changed();
    }

    public void sendChat(String text, boolean reaction) { GroupCalls.chat(api, callId, text, reaction); }

    public void pin(long uid) { pinned = pinned == uid ? 0 : uid; changed(); }

    public void leave() {
        if (ended) return;
        GroupCalls.leave(api, callId);
        finish(null);
    }

    public void endForAll() {
        GroupCalls.end(api, callId, (ok, e) -> { });
        finish(null);
    }

    public void moderate(long uid, String action, boolean off) {
        GroupCalls.mod(api, callId, uid, action, off, (ok, e) -> { });
    }

    private void finish(String reason) {
        if (ended) return;
        ended = true;
        main.removeCallbacksAndMessages(null);
        if (manager != null) manager.dispose();
        crypto.shutdown();
        try { app.stopService(new Intent(app, GroupCallService.class)); } catch (Throwable ignored) { }
        try { android.media.AudioManager am = (android.media.AudioManager) app.getSystemService(Context.AUDIO_SERVICE); am.setSpeakerphoneOn(false); am.setMode(android.media.AudioManager.MODE_NORMAL); } catch (Throwable ignored) { }
        if (current == this) current = null;
        if (ui != null) ui.onEnded(reason);
    }

    // ---- опрос сервера ----
    private void poll() {
        if (polling) return;
        polling = true;
        StringBuilder have = new StringBuilder();
        for (Map.Entry<Long, String> e : keys.entrySet()) { if (have.length() > 0) have.append(','); have.append(e.getKey()); }
        GroupCalls.poll(api, callId, lastSig, lastChat, have.toString(), (p, err) -> {
            polling = false;
            if (ended) return;
            if (p == null) {
                failures++;
                reconnecting = failures >= 3;
                if (failures > 60) finish("connection");
                else changed();
                return;
            }
            failures = 0; reconnecting = false;
            if (p.ended) { finish("ended"); return; }
            if (p.kicked) { finish("kicked"); return; }
            creatorId = p.creatorId;
            if (p.forcedMuted && !forcedMuted) { forcedMuted = true; if (!muted) { muted = true; manager.setMuted(true); } }
            if (!p.forcedMuted) forcedMuted = false;
            stageSize = p.stage;
            for (GroupCalls.Member m : p.members) {
                if (m.publicKey != null && !m.publicKey.isEmpty()) keys.put(m.id, m.publicKey);
                else if (keys.containsKey(m.id)) m.publicKey = keys.get(m.id);
            }
            members.clear(); members.addAll(p.members);
            afterMembers();
            for (GroupCalls.Signal s : p.signals) { lastSig = Math.max(lastSig, s.id); handleSignal(s); }
            for (GroupCalls.Chat c : p.chat) {
                lastChat = Math.max(lastChat, c.id);
                if ("reaction".equals(c.kind)) { if (ui != null) ui.onReaction(c.userId, c.text); continue; }
                ChatItem it = new ChatItem();
                it.id = c.id; it.userId = c.userId; it.text = c.text; it.at = System.currentTimeMillis();
                GroupCalls.Member m = member(c.userId);
                it.name = m == null ? "" : m.name;
                chat.add(it);
                if (chat.size() > 60) chat.remove(0);
            }
            changed();
        });
    }

    private void afterMembers() {
        Set<Long> present = new HashSet<>();
        for (GroupCalls.Member m : members) {
            if (m.id == myId) continue;
            present.add(m.id);
            // новичок звонит всем, кто пришёл раньше него; остальные ждут его offer
            if (m.joinedAtMs < myJoinedAt && !manager.hasPeer(m.id) && offered.add(m.id)) {
                final long uid = m.id;
                // при 30 участниках 29 предложений разом нагрузили бы телефон: растягиваем по 140 мс
                main.postDelayed(() -> { if (!ended && offered.contains(uid) && !manager.hasPeer(uid)) manager.offerTo(uid); }, offerSlot++ * 140L);
            }
            if (m.publicKey == null || m.publicKey.isEmpty()) allEncrypted = false;
        }
        applyPolicy();
        for (Long id : new ArrayList<>(offered)) if (!present.contains(id)) { offered.remove(id); codec.forgetPeer(id); manager.removePeer(id); }
        for (Long id : new ArrayList<>(peerStates.keySet())) if (!present.contains(id)) { peerStates.remove(id); remoteVideos.remove(id); manager.removePeer(id); }
    }

    // ---- «сцена»: видео только между первыми stageSize участниками, остальным — звук ----
    public boolean onStage(long uid) {
        List<GroupCalls.Member> sorted = new ArrayList<>(members);
        java.util.Collections.sort(sorted, (a, b) -> a.joinedAtMs != b.joinedAtMs ? Long.compare(a.joinedAtMs, b.joinedAtMs) : Long.compare(a.id, b.id));
        for (int i = 0; i < sorted.size() && i < stageSize; i++) if (sorted.get(i).id == uid) return true;
        return false;
    }

    public boolean canSendVideo() { return onStage(myId); }

    private String lastPolicy = "";
    private void applyPolicy() {
        if (manager == null) return;
        java.util.Set<Long> videoPeers = new HashSet<>();
        boolean meOn = onStage(myId);
        for (GroupCalls.Member m : members) if (m.id != myId && meOn && onStage(m.id)) videoPeers.add(m.id);
        String key = videoPeers.toString() + "|" + members.size();
        if (key.equals(lastPolicy)) return;
        lastPolicy = key;
        manager.applyPolicy(videoPeers, members.size());
        if (!meOn && video) { video = false; manager.setVideoOn(false); GroupCalls.state(api, callId, "video", false); }
    }

    // ---- сигналы: шифруем ключом сессии пары (RSA один раз), сами сигналы — AES-GCM ----
    @Override public void onSignal(final long userId, final String kind, final String json) {
        final GroupCalls.Member m = member(userId);
        final String key = m == null ? null : m.publicKey;
        crypto.execute(() -> {
            String payload;
            try {
                payload = key != null && !key.isEmpty() ? "s:" + codec.encryptSession(userId, json, key) : "p:" + json;
            } catch (Exception e) { payload = "p:" + json; }
            final String fin = payload;
            main.post(() -> { if (!ended) GroupCalls.signal(api, callId, userId, kind, fin); });
        });
    }

    private void handleSignal(final GroupCalls.Signal s) {
        crypto.execute(() -> {
            String plain = null;
            try {
                if (s.payload.startsWith("s:")) plain = codec.decryptSession(s.payload.substring(2));
                else if (s.payload.startsWith("e:")) plain = CallSignalCodec.decrypt(s.payload.substring(2));
                else if (s.payload.startsWith("p:")) plain = s.payload.substring(2);
            } catch (Exception ignored) { }
            final String fin = plain;
            if (fin != null) main.post(() -> { if (!ended) manager.onSignal(s.from, s.kind, fin); });
        });
    }

    @Override public void onRemoteVideo(long userId, VideoTrack track) {
        if (track == null) remoteVideos.remove(userId); else remoteVideos.put(userId, track);
        changed();
    }

    @Override public void onPeerState(long userId, PeerConnection.PeerConnectionState state) {
        peerStates.put(userId, state);
        if (state == PeerConnection.PeerConnectionState.FAILED) { offered.remove(userId); }
        changed();
    }

    @Override public void onLevels(Map<Long, Float> levels) {
        long now = System.currentTimeMillis();
        for (Map.Entry<Long, Float> e : levels.entrySet()) {
            long uid = e.getKey() == 0L ? myId : e.getKey();
            if (uid == myId && muted) continue;
            if (e.getValue() > 0.02f) speakingUntil.put(uid, now + manager.levelsInterval() + 300);
        }
        changed();
    }

    @Override public void onError(String message) { }

    public boolean isSpeaking(long uid) {
        Long t = speakingUntil.get(uid);
        return t != null && t > System.currentTimeMillis();
    }
}
