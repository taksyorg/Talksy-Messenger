package com.talksy.messenger.ui;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.calls.GroupCallSession;
import com.talksy.messenger.data.GroupCalls;
import com.talksy.messenger.net.ApiClient;

import org.webrtc.SurfaceViewRenderer;
import org.webrtc.VideoTrack;

import java.util.ArrayList;
import java.util.List;

/**
 * Экран группового звонка: видео говорящего сверху, список участников с индикатором «говорит», чат и реакции поверх,
 * внизу динамик / видео / микрофон / сообщение / выйти. В альбомной ориентации видео слева, участники справа.
 */
public class GroupCallActivity extends BaseActivity implements GroupCallSession.Ui {
    public static final String EXTRA_GROUP_ID = "group_id", EXTRA_GROUP_NAME = "group_name", EXTRA_ROLE = "my_role", EXTRA_VIDEO = "video";
    private static final int REQ_PERM = 7711;
    private static final int BG = 0xFF0E1621, PANEL = 0xFF17212B, BLUE = 0xFF2B8CFF, GREEN = 0xFF2FD07A, RED = 0xFFE0453A;

    private long groupId;
    private String groupName, myRole;
    private boolean wantVideo;
    private GroupCallSession s;
    private ApiClient api;

    private LinearLayout root, body, listBox, chatBox, inputRow, controls;
    private FrameLayout videoBox;
    private SurfaceViewRenderer spot, self;
    private TextView title, subtitle, spotLabel;
    private EditText input;
    private View btnMic, btnVideo, btnSpeaker, btnChat;
    private TextView micIcon, micLabel;
    private boolean speakerOn = true, chatOpen, spotInit, selfInit;
    private VideoTrack spotTrack, selfTrack;
    private long spotUid = -1;

    private int dp(int v) { return EconomyUi.dp(this, v); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        api = new ApiClient(this);
        groupId = getIntent().getLongExtra(EXTRA_GROUP_ID, 0);
        groupName = getIntent().getStringExtra(EXTRA_GROUP_NAME);
        myRole = getIntent().getStringExtra(EXTRA_ROLE);
        wantVideo = getIntent().getBooleanExtra(EXTRA_VIDEO, false);
        buildUi();
        s = GroupCallSession.current();
        if (s != null && s.groupId == groupId) { attach(); return; }
        if (s != null && groupId == 0) { groupId = s.groupId; groupName = s.groupName; attach(); return; }
        ensurePermissionsThenJoin();
    }

    // ---------------- запуск ----------------
    private void ensurePermissionsThenJoin() {
        List<String> need = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.RECORD_AUDIO);
        if (wantVideo && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.CAMERA);
        if (android.os.Build.VERSION.SDK_INT >= 31 && ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.BLUETOOTH_CONNECT);
        if (need.isEmpty()) joinNow(); else ActivityCompat.requestPermissions(this, need.toArray(new String[0]), REQ_PERM);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == REQ_PERM + 1) {
            if (s != null && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) s.toggleVideo();
            return;
        }
        if (code != REQ_PERM) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, R.string.gc_need_mic, Toast.LENGTH_LONG).show(); finish(); return;
        }
        joinNow();
    }

    private void joinNow() {
        subtitle.setText(R.string.gc_connecting);
        GroupCalls.start(api, groupId, wantVideo, (info, err) -> {
            if (info == null) { fail(err); return; }
            GroupCallSession.join(this, info.id, groupId, groupName == null ? "" : groupName, (sess, e) -> {
                if (sess == null) { fail(e); return; }
                sess.creatorId = info.creatorId;
                s = sess;
                attach();
                if (wantVideo) s.toggleVideo();
            });
        });
    }

    private void fail(String err) {
        Toast.makeText(this, err != null ? err : getString(R.string.error_generic), Toast.LENGTH_LONG).show();
        finish();
    }

    private void attach() {
        s.setUi(this);
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        am.setMode(AudioManager.MODE_IN_COMMUNICATION);
        am.setSpeakerphoneOn(speakerOn);
        onChanged();
    }

    // ---------------- интерфейс ----------------
    private void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(8), dp(6), dp(8), dp(6));
        TextView down = icon("▾", 22);
        down.setOnClickListener(v -> { finish(); });
        head.addView(down);
        LinearLayout tcol = new LinearLayout(this);
        tcol.setOrientation(LinearLayout.VERTICAL);
        tcol.setGravity(Gravity.CENTER);
        title = new TextView(this); title.setTextColor(Color.WHITE); title.setTextSize(16); title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setSingleLine(true); title.setText(groupName == null ? "" : groupName);
        subtitle = new TextView(this); subtitle.setTextColor(0xFF8FA0B3); subtitle.setTextSize(12);
        tcol.addView(title); tcol.addView(subtitle);
        head.addView(tcol, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView more = icon("⋯", 22);
        more.setOnClickListener(v -> showMenu());
        head.addView(more);
        root.addView(head);

        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));

        videoBox = new FrameLayout(this);
        videoBox.setBackgroundColor(Color.BLACK);
        videoBox.setVisibility(View.GONE);
        spot = new SurfaceViewRenderer(this);
        videoBox.addView(spot, new FrameLayout.LayoutParams(-1, -1));
        spotLabel = new TextView(this); spotLabel.setTextColor(Color.WHITE); spotLabel.setTextSize(13);
        spotLabel.setShadowLayer(4, 0, 1, Color.BLACK);
        FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        ll.setMargins(dp(10), 0, 0, dp(8));
        videoBox.addView(spotLabel, ll);
        self = new SurfaceViewRenderer(this);
        self.setVisibility(View.GONE);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(dp(84), dp(116), Gravity.TOP | Gravity.END);
        sp.setMargins(0, dp(8), dp(8), 0);
        self.setZOrderMediaOverlay(true);
        videoBox.addView(self, sp);
        self.setOnClickListener(v -> { if (s != null) s.manager().switchCamera(); });

        ScrollView sv = new ScrollView(this);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(8), dp(4), dp(8), dp(4));
        sv.addView(listBox);
        FrameLayout listFrame = new FrameLayout(this);
        listFrame.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        chatBox = new LinearLayout(this);
        chatBox.setOrientation(LinearLayout.VERTICAL);
        chatBox.setPadding(dp(10), 0, dp(10), dp(4));
        listFrame.addView(chatBox, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        listFrame.setTag("listFrame");

        body.addView(videoBox, new LinearLayout.LayoutParams(-1, dp(240)));
        body.addView(listFrame, new LinearLayout.LayoutParams(-1, 0, 1f));

        inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.VERTICAL);
        inputRow.setBackgroundColor(PANEL);
        inputRow.setPadding(dp(10), dp(6), dp(10), dp(6));
        inputRow.setVisibility(View.GONE);
        LinearLayout emojis = new LinearLayout(this);
        for (String e : new String[]{"👍", "👎", "❤️", "🔥", "🎉", "😂", "😮", "👏"}) {
            TextView t = new TextView(this); t.setText(e); t.setTextSize(24); t.setPadding(dp(8), dp(4), dp(8), dp(4));
            t.setOnClickListener(v -> { if (s != null) s.sendChat(e, true); });
            emojis.addView(t);
        }
        inputRow.addView(emojis);
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        input = new EditText(this);
        input.setHint(R.string.gc_message_hint); input.setHintTextColor(0xFF6B7C8F); input.setTextColor(Color.WHITE); input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(200)});
        line.addView(input, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView send = icon("➤", 22); send.setTextColor(BLUE);
        send.setOnClickListener(v -> sendText());
        line.addView(send);
        inputRow.addView(line);
        root.addView(inputRow);

        controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(dp(6), dp(8), dp(6), dp(14));
        btnSpeaker = control("🔊", R.string.gc_speaker, 0xFF1F2C3A, v -> toggleSpeaker());
        btnVideo = control("🎥", R.string.gc_video, 0xFF1F2C3A, v -> toggleVideo());
        btnMic = control("🎤", R.string.gc_unmute, BLUE, v -> { if (s != null) s.toggleMute(); });
        btnChat = control("💬", R.string.gc_message, 0xFF1F2C3A, v -> toggleChat());
        View leave = control("✕", R.string.gc_leave, RED, v -> leaveCall());
        for (View c : new View[]{btnSpeaker, btnVideo, btnMic, btnChat, leave}) controls.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
        micIcon = (TextView) ((LinearLayout) btnMic).getChildAt(0);
        micLabel = (TextView) ((LinearLayout) btnMic).getChildAt(1);
        root.addView(controls);
        setContentView(root);
        applyOrientation();
    }

    private TextView icon(String t, int sp) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextSize(sp); v.setTextColor(Color.WHITE);
        v.setPadding(dp(12), dp(8), dp(12), dp(8));
        return v;
    }

    private View control(String glyph, int label, int fill, View.OnClickListener l) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        TextView g = new TextView(this);
        g.setText(glyph); g.setTextSize(22); g.setGravity(Gravity.CENTER); g.setTextColor(Color.WHITE);
        int size = dp(label == R.string.gc_unmute ? 66 : 52);
        GradientDrawable d = new GradientDrawable(); d.setShape(GradientDrawable.OVAL); d.setColor(fill);
        g.setBackground(d);
        c.addView(g, new LinearLayout.LayoutParams(size, size));
        TextView t = new TextView(this);
        t.setText(label); t.setTextSize(11); t.setTextColor(0xFFB7C4D1); t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(4), 0, 0);
        c.addView(t);
        c.setOnClickListener(l);
        com.talksy.messenger.data.AnimUtils.pressScale(c);
        return c;
    }

    private void tint(View control, int fill, String glyph, int labelRes) {
        TextView g = (TextView) ((LinearLayout) control).getChildAt(0);
        TextView t = (TextView) ((LinearLayout) control).getChildAt(1);
        ((GradientDrawable) g.getBackground()).setColor(fill);
        if (glyph != null) g.setText(glyph);
        if (labelRes != 0) t.setText(labelRes);
    }

    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); applyOrientation(); }

    private void applyOrientation() {
        boolean land = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        body.setOrientation(land ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        View listFrame = body.findViewWithTag("listFrame");
        if (land) {
            videoBox.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 0.62f));
            listFrame.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 0.38f));
        } else {
            videoBox.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(240)));
            listFrame.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1f));
        }
    }

    // ---------------- действия ----------------
    private void toggleSpeaker() {
        speakerOn = !speakerOn;
        ((AudioManager) getSystemService(Context.AUDIO_SERVICE)).setSpeakerphoneOn(speakerOn);
        tint(btnSpeaker, speakerOn ? BLUE : 0xFF1F2C3A, speakerOn ? "🔊" : "📞", 0);
    }

    private void toggleVideo() {
        if (s == null) return;
        if (!s.video && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            wantVideo = true;
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQ_PERM + 1);
            return;
        }
        if (!s.toggleVideo()) Toast.makeText(this, R.string.gc_video_stage_full, Toast.LENGTH_LONG).show();
    }

    private void toggleChat() {
        chatOpen = !chatOpen;
        inputRow.setVisibility(chatOpen ? View.VISIBLE : View.GONE);
        tint(btnChat, chatOpen ? BLUE : 0xFF1F2C3A, null, 0);
        if (chatOpen) { input.requestFocus(); }
        renderChat();
    }

    private void sendText() {
        String t = input.getText().toString().trim();
        if (t.isEmpty() || s == null) return;
        s.sendChat(t, false);
        input.setText("");
    }

    private void leaveCall() {
        if (s != null) s.leave();
        finish();
    }

    private boolean iAmModerator() {
        return s != null && (s.myId == s.creatorId || "owner".equals(myRole) || "admin".equals(myRole));
    }

    private void showMenu() {
        if (s == null) return;
        List<CharSequence> items = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        items.add(getString(s.hand ? R.string.gc_hand_down : R.string.gc_hand_up)); acts.add(() -> s.toggleHand());
        items.add(getString(R.string.gc_flip_camera)); acts.add(() -> s.manager().switchCamera());
        if (iAmModerator()) { items.add(getString(R.string.gc_end_all)); acts.add(() -> { s.endForAll(); finish(); }); }
        new TDialog.Builder(this).setTitle(R.string.gc_options)
                .setItems(items.toArray(new CharSequence[0]), (d, w) -> acts.get(w).run()).show();
    }

    private void memberMenu(final GroupCalls.Member m) {
        if (s == null || m.id == s.myId) return;
        List<CharSequence> items = new ArrayList<>();
        List<Runnable> acts = new ArrayList<>();
        items.add(getString(s.pinned == m.id ? R.string.gc_unpin : R.string.gc_pin)); acts.add(() -> s.pin(m.id));
        if (iAmModerator()) {
            items.add(getString(R.string.gc_mute_user)); acts.add(() -> s.moderate(m.id, "mute", false));
            items.add(getString(R.string.gc_remove_user)); acts.add(() -> s.moderate(m.id, "kick", false));
        }
        new TDialog.Builder(this).setTitle(m.name).setItems(items.toArray(new CharSequence[0]), (d, w) -> acts.get(w).run()).show();
    }

    // ---------------- Ui от сессии ----------------
    @Override public void onEnded(String reason) {
        if (isFinishing()) return;
        if ("kicked".equals(reason)) Toast.makeText(this, R.string.gc_kicked, Toast.LENGTH_LONG).show();
        else if ("ended".equals(reason)) Toast.makeText(this, R.string.gc_ended, Toast.LENGTH_SHORT).show();
        finish();
    }

    @Override public void onReaction(long userId, String emoji) {
        if (isFinishing()) return;
        TextView t = new TextView(this);
        t.setText(emoji); t.setTextSize(34);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        int w = root.getWidth() == 0 ? dp(300) : root.getWidth();
        lp.leftMargin = (int) (w * (0.1 + Math.random() * 0.75));
        lp.bottomMargin = dp(90);
        ((ViewGroup) getWindow().getDecorView().findViewById(android.R.id.content)).addView(t, lp);
        t.animate().translationY(-dp(260)).alpha(0f).scaleX(1.4f).scaleY(1.4f).setDuration(1700)
                .withEndAction(() -> ((ViewGroup) t.getParent()).removeView(t)).start();
    }

    @Override public void onChanged() {
        if (s == null || isFinishing()) return;
        int n = s.members.size();
        title.setText(s.groupName);
        subtitle.setText(s.reconnecting ? getString(R.string.gc_reconnecting)
                : getResources().getQuantityString(R.plurals.gc_participants, n, n) + " · " + (s.allEncrypted ? "🔒 " + getString(R.string.gc_encrypted) : getString(R.string.gc_partly_encrypted)));
        // кнопки
        if (s.forcedMuted) tint(btnMic, 0xFF5A6572, "🔇", R.string.gc_muted_by_mod);
        else tint(btnMic, s.muted ? BLUE : GREEN, s.muted ? "🎤" : "🎙", s.muted ? R.string.gc_unmute : R.string.gc_mute);
        tint(btnVideo, s.video ? BLUE : 0xFF1F2C3A, s.video ? "📹" : "🎥", 0);
        renderList();
        renderVideo();
        renderChat();
    }

    private void renderList() {
        listBox.removeAllViews();
        List<GroupCalls.Member> order = new ArrayList<>(s.members);
        // поднятая рука — наверх (стабильная сортировка), чтобы в большом звонке было видно, кто просит слово
        java.util.Collections.sort(order, (a, b) -> Boolean.compare(b.id == s.myId ? s.hand : b.hand, a.id == s.myId ? s.hand : a.hand));
        for (final GroupCalls.Member m : order) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(7), dp(8), dp(7));
            boolean speaking = s.isSpeaking(m.id) && !(m.id == s.myId ? s.muted : m.muted);
            TextView av = new TextView(this);
            av.setGravity(Gravity.CENTER); av.setTextColor(Color.WHITE); av.setTextSize(16);
            av.setText(m.name.isEmpty() ? "?" : m.name.substring(0, m.name.offsetByCodePoints(0, 1)).toUpperCase());
            GradientDrawable ag = new GradientDrawable(); ag.setShape(GradientDrawable.OVAL);
            int col; try { col = Color.parseColor(m.color); } catch (Exception e) { col = 0xFF6366F1; }
            ag.setColor(col);
            if (speaking) ag.setStroke(dp(3), GREEN);
            av.setBackground(ag);
            row.addView(av, new LinearLayout.LayoutParams(dp(42), dp(42)));
            LinearLayout col2 = new LinearLayout(this);
            col2.setOrientation(LinearLayout.VERTICAL);
            col2.setPadding(dp(12), 0, 0, 0);
            TextView nm = new TextView(this); nm.setText(m.name + (m.id == s.myId ? "" : "")); nm.setTextColor(Color.WHITE); nm.setTextSize(15);
            TextView st = new TextView(this); st.setTextSize(12);
            boolean mutedNow = m.id == s.myId ? s.muted : m.muted;
            String stText = m.id == s.myId ? getString(R.string.gc_you) : (speaking ? getString(R.string.gc_speaking) : getString(R.string.gc_listening));
            if (m.id != s.myId && s.peerStates.get(m.id) == org.webrtc.PeerConnection.PeerConnectionState.FAILED) stText = getString(R.string.gc_conn_failed);
            else if (m.id != s.myId && !s.peerStates.containsKey(m.id)) stText = getString(R.string.gc_connecting_short);
            st.setText(speaking && m.id == s.myId ? getString(R.string.gc_speaking) : stText);
            st.setTextColor(speaking ? GREEN : 0xFF8FA0B3);
            col2.addView(nm); col2.addView(st);
            row.addView(col2, new LinearLayout.LayoutParams(0, -2, 1f));
            StringBuilder icons = new StringBuilder();
            if ((m.id == s.myId ? s.hand : m.hand)) icons.append("✋ ");
            if (m.id == s.myId ? s.video : m.video) icons.append("📹 ");
            icons.append(mutedNow ? "🔇" : "🎙");
            TextView ic = new TextView(this); ic.setText(icons); ic.setTextSize(15); ic.setTextColor(mutedNow ? 0xFF6B7C8F : GREEN);
            row.addView(ic);
            row.setOnClickListener(v -> memberMenu(m));
            row.setOnLongClickListener(v -> { memberMenu(m); return true; });
            if (speaking) { GradientDrawable rb = new GradientDrawable(); rb.setCornerRadius(dp(10)); rb.setColor(0x222FD07A); row.setBackground(rb); }
            listBox.addView(row);
        }
    }

    /** Выбирает, чьё видео показать сверху: закреплённый, иначе говорящий с видео, иначе любой с видео. */
    private void renderVideo() {
        long target = -1;
        if (s.pinned != 0 && s.remoteVideos.containsKey(s.pinned) && videoOf(s.pinned)) target = s.pinned;
        if (target < 0) for (GroupCalls.Member m : s.members) if (m.id != s.myId && m.video && s.remoteVideos.containsKey(m.id) && s.isSpeaking(m.id)) { target = m.id; break; }
        if (target < 0) for (GroupCalls.Member m : s.members) if (m.id != s.myId && m.video && s.remoteVideos.containsKey(m.id)) { target = m.id; break; }
        boolean showSelf = s.video && s.manager() != null;
        if (target < 0 && showSelf) target = s.myId;
        videoBox.setVisibility(target < 0 ? View.GONE : View.VISIBLE);
        if (target < 0) { detachSpot(); spotUid = -1; return; }
        if (!spotInit) { s.manager().initRenderer(spot, false); spotInit = true; }
        VideoTrack want = target == s.myId ? s.manager().localVideo() : s.remoteVideos.get(target);
        if (want != spotTrack || spotUid != target) {
            detachSpot();
            spotTrack = want; spotUid = target;
            spot.setMirror(target == s.myId && s.manager().isFront());
            if (spotTrack != null) spotTrack.addSink(spot);
        }
        GroupCalls.Member tm = s.member(target);
        spotLabel.setText(tm == null ? "" : tm.name);
        // свой предпросмотр — маленьким окном, если сверху чужое видео
        if (showSelf && target != s.myId) {
            if (!selfInit) { s.manager().initRenderer(self, true); selfInit = true; }
            if (selfTrack != s.manager().localVideo()) { if (selfTrack != null) selfTrack.removeSink(self); selfTrack = s.manager().localVideo(); selfTrack.addSink(self); }
            self.setMirror(s.manager().isFront());
            self.setVisibility(View.VISIBLE);
        } else {
            if (selfTrack != null) { selfTrack.removeSink(self); selfTrack = null; }
            self.setVisibility(View.GONE);
        }
    }

    private boolean videoOf(long uid) { GroupCalls.Member m = s.member(uid); return m != null && m.video; }

    private void detachSpot() { if (spotTrack != null) { try { spotTrack.removeSink(spot); } catch (Exception ignored) { } spotTrack = null; } }

    private void renderChat() {
        chatBox.removeAllViews();
        long now = System.currentTimeMillis();
        int shown = 0;
        for (int i = s.chat.size() - 1; i >= 0 && shown < (chatOpen ? 8 : 4); i--) {
            GroupCallSession.ChatItem c = s.chat.get(i);
            if (!chatOpen && now - c.at > 9000) break;
            TextView t = new TextView(this);
            t.setText(c.name + "  " + c.text);
            t.setTextColor(Color.WHITE); t.setTextSize(13);
            t.setPadding(dp(10), dp(5), dp(10), dp(5));
            GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(14)); g.setColor(0xCC2A3947);
            t.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.topMargin = dp(3);
            chatBox.addView(t, 0, lp);
            shown++;
        }
    }

    @Override protected void onResume() {
        super.onResume();
        GroupCallSession cur = GroupCallSession.current();
        if (cur != null && (s == null || cur == s)) { s = cur; s.setUi(this); onChanged(); }
    }

    @Override protected void onDestroy() {
        if (s != null) s.setUi(null);
        detachSpot();
        if (selfTrack != null) { try { selfTrack.removeSink(self); } catch (Exception ignored) { } }
        if (spotInit) try { spot.release(); } catch (Exception ignored) { }
        if (selfInit) try { self.release(); } catch (Exception ignored) { }
        super.onDestroy();
    }
}
