package com.talksy.messenger.ui;

import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.R;
import com.talksy.messenger.net.ProxyManager;

public class ProxySettingsActivity extends BaseActivity {

    private ProxyManager proxyManager;

    private RadioGroup radioMode;
    private android.widget.RadioButton radioOff, radioSocks5, radioCustom;
    private View groupFields;
    private EditText inpHost, inpPort, inpUser, inpPass, inpSecret;
    private TextView lblUser, lblPass, lblSecret;
    private TextView txtResult, txtStatusTitle, txtStatusSub, txtPing;
    private View statusDot;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_proxy_settings);

        proxyManager = new ProxyManager(this);

        ImageButton btnBack = findViewById(R.id.btn_back);
        radioMode = findViewById(R.id.radio_mode);
        radioOff = findViewById(R.id.radio_off);
        radioSocks5 = findViewById(R.id.radio_socks5);
        radioCustom = findViewById(R.id.radio_custom);
        groupFields = findViewById(R.id.group_fields);
        inpHost = findViewById(R.id.inp_host);
        inpPort = findViewById(R.id.inp_port);
        inpUser = findViewById(R.id.inp_user);
        inpPass = findViewById(R.id.inp_pass);
        inpSecret = findViewById(R.id.inp_secret);
        lblUser = findViewById(R.id.lbl_user);
        lblPass = findViewById(R.id.lbl_pass);
        lblSecret = findViewById(R.id.lbl_secret);
        txtResult = findViewById(R.id.txt_result);
        txtStatusTitle = findViewById(R.id.txt_status_title);
        txtStatusSub = findViewById(R.id.txt_status_sub);
        txtPing = findViewById(R.id.txt_ping);
        statusDot = findViewById(R.id.status_dot);
        findViewById(R.id.btn_paste).setOnClickListener(v -> pasteLink());
        findViewById(R.id.btn_copy).setOnClickListener(v -> copyLink());
        Button btnTest = findViewById(R.id.btn_test);
        Button btnSave = findViewById(R.id.btn_save);

        btnBack.setOnClickListener(v -> { finish(); AnimUtils.back(this); });

        String mode = proxyManager.getMode();
        if (ProxyManager.MODE_SOCKS5.equals(mode)) radioSocks5.setChecked(true);
        else if (ProxyManager.MODE_CUSTOM.equals(mode)) radioCustom.setChecked(true);
        else radioOff.setChecked(true);

        inpHost.setText(proxyManager.getHost());
        if (proxyManager.getPort() > 0) inpPort.setText(String.valueOf(proxyManager.getPort()));
        inpUser.setText(proxyManager.getUser());
        inpPass.setText(proxyManager.getPass());
        inpSecret.setText(proxyManager.getSecret());

        updateFieldsVisibility();
        radioMode.setOnCheckedChangeListener((group, checkedId) -> { updateFieldsVisibility(); setStatus(selectedMode().equals(ProxyManager.MODE_OFF) ? 0 : 1, -1); });
        setStatus(ProxyManager.MODE_OFF.equals(mode) ? 0 : 1, -1);

        btnTest.setOnClickListener(v -> runTest());
        btnSave.setOnClickListener(v -> save(true));
        buildExtras(btnSave);

        // ссылка talksy://proxy?… открыта из браузера/чата
        android.net.Uri data = getIntent().getData();
        if (data != null) applyLink(data.toString());
        inpHost.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence a, int b, int c, int d) {}
            @Override public void onTextChanged(CharSequence a, int b, int c, int d) {}
            @Override public void afterTextChanged(android.text.Editable e) {
                String t = e.toString();
                if (t.startsWith("talksy://")) applyLink(t);
            }
        });
    }

    private void applyLink(String link) {
        ProxyManager.Parsed p = ProxyManager.parseLinkFull(link);
        if (p == null) return;
        if (ProxyManager.MODE_CUSTOM.equals(p.mode)) radioCustom.setChecked(true); else radioSocks5.setChecked(true);
        inpHost.setText(p.host);
        inpPort.setText(String.valueOf(p.port));
        inpUser.setText(p.user);
        inpPass.setText(p.pass);
        inpSecret.setText(p.secret);
        updateFieldsVisibility();
        setStatus(1, -1);
    }

    /** state: 0 выкл, 1 включён (не проверен), 2 проверка, 3 работает, 4 не отвечает. */
    private void setStatus(int state, long pingMs) {
        int color = state == 3 ? R.color.ok : state == 4 ? R.color.err : state == 0 ? R.color.text2 : R.color.accent;
        statusDot.getBackground().mutate().setColorFilter(getResources().getColor(color), android.graphics.PorterDuff.Mode.SRC_IN);
        txtStatusTitle.setText(state == 0 ? R.string.proxy_status_off : state == 2 ? R.string.proxy_status_checking
                : state == 4 ? R.string.proxy_status_bad : R.string.proxy_status_on);
        txtStatusSub.setText(state == 0 ? getString(R.string.proxy_status_off_sub)
                : inpHost.getText().toString().trim() + ":" + inpPort.getText().toString().trim());
        txtPing.setText(state == 3 && pingMs >= 0 ? pingMs + " мс" : "");
    }

    private void pasteLink() {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        CharSequence t = null;
        if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) t = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
        ProxyManager.Parsed p = ProxyManager.parseLinkFull(t == null ? null : t.toString());
        if (p == null) { Toast.makeText(this, R.string.proxy_bad_link, Toast.LENGTH_LONG).show(); return; }
        applyLink(t.toString());
        Toast.makeText(this, R.string.proxy_pasted, Toast.LENGTH_LONG).show();
    }

    private void copyLink() {
        int port = parsePort();
        String host = inpHost.getText().toString().trim();
        if (host.isEmpty() || port <= 0) { Toast.makeText(this, R.string.proxy_need_host, Toast.LENGTH_SHORT).show(); return; }
        String link = ProxyManager.buildLink(selectedMode(), host, port, inpUser.getText().toString().trim(),
                inpPass.getText().toString(), inpSecret.getText().toString().trim());
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("proxy", link));
        Toast.makeText(this, R.string.proxy_copied, Toast.LENGTH_LONG).show();
    }

    private void buildExtras(Button btnSave) {
        final float dp = getResources().getDisplayMetrics().density;
        android.view.ViewGroup parent = (android.view.ViewGroup) btnSave.getParent();
        int at = parent.indexOfChild(btnSave);
        int muted = androidx.core.content.ContextCompat.getColor(this, R.color.text2);

        TextView note = new TextView(this);
        note.setText(proxyManager.baseUrlIsHttps() ? getString(R.string.proxy_privacy_note) + "\n" + getString(R.string.proxy_link_hint)
                : getString(R.string.proxy_http_warning));
        note.setTextColor(proxyManager.baseUrlIsHttps() ? muted : 0xFFF59E0B);
        note.setTextSize(12.5f);
        note.setPadding(0, (int) (10 * dp), 0, (int) (6 * dp));
        parent.addView(note, at++);

        android.widget.CheckBox relay = new android.widget.CheckBox(this);
        relay.setText(R.string.call_relay_only);
        relay.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.text1));
        relay.setPadding(0, (int) (10 * dp), 0, (int) (10 * dp));
        final com.talksy.messenger.data.Prefs pr = new com.talksy.messenger.data.Prefs(this);
        relay.setChecked(pr.getBool("call_relay_only", false));
        relay.setOnCheckedChangeListener((b, on) -> pr.putBool("call_relay_only", on));
        parent.addView(relay, at++);

        // обычное шифрование трафика с сервером (TSC1)
        android.widget.CheckBox sc = new android.widget.CheckBox(this);
        sc.setText(R.string.sc_toggle);
        sc.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.text1));
        sc.setPadding(0, (int) (10 * dp), 0, (int) (2 * dp));
        sc.setChecked(com.talksy.messenger.net.SecureChannel.enabled(this));
        sc.setOnCheckedChangeListener((b, on) -> com.talksy.messenger.net.SecureChannel.setEnabled(this, on));
        parent.addView(sc, at++);
        TextView scNote = new TextView(this);
        scNote.setText(R.string.sc_note);
        scNote.setTextColor(muted);
        scNote.setTextSize(12.5f);
        scNote.setPadding(0, 0, 0, (int) (6 * dp));
        parent.addView(scNote, at++);
        Button reset = new Button(this, null, 0, R.style.TalksyButton);
        reset.setText(R.string.sc_forget_key);
        reset.setOnClickListener(v -> new TDialog.Builder(this).setTitle(R.string.sc_forget_key).setMessage(R.string.sc_forget_msg)
                .setPositiveButton(R.string.sc_forget_key, (d, w) -> {
                    com.talksy.messenger.net.SecureChannel.forgetPin(this, new com.talksy.messenger.net.ApiClient(this).getBaseUrl());
                    Toast.makeText(this, R.string.sc_forgotten, Toast.LENGTH_SHORT).show();
                }).setNegativeButton(android.R.string.cancel, null).show());
        parent.addView(reset, at);
    }

    private String selectedMode() {
        if (radioSocks5.isChecked()) return ProxyManager.MODE_SOCKS5;
        if (radioCustom.isChecked()) return ProxyManager.MODE_CUSTOM;
        return ProxyManager.MODE_OFF;
    }

    private void updateFieldsVisibility() {
        String mode = selectedMode();
        boolean showFields = !ProxyManager.MODE_OFF.equals(mode);
        groupFields.setVisibility(showFields ? View.VISIBLE : View.GONE);

        boolean isSocks5 = ProxyManager.MODE_SOCKS5.equals(mode);
        lblUser.setVisibility(isSocks5 ? View.VISIBLE : View.GONE);
        inpUser.setVisibility(isSocks5 ? View.VISIBLE : View.GONE);
        lblPass.setVisibility(isSocks5 ? View.VISIBLE : View.GONE);
        inpPass.setVisibility(isSocks5 ? View.VISIBLE : View.GONE);

        boolean isCustom = ProxyManager.MODE_CUSTOM.equals(mode);
        lblSecret.setVisibility(isCustom ? View.VISIBLE : View.GONE);
        inpSecret.setVisibility(isCustom ? View.VISIBLE : View.GONE);

        txtResult.setVisibility(View.GONE);
    }

    private void save(boolean showToast) {
        String mode = selectedMode();
        String host = inpHost.getText().toString().trim();
        int port = parsePort();
        String user = inpUser.getText().toString().trim();
        String pass = inpPass.getText().toString();
        String secret = inpSecret.getText().toString().trim();

        proxyManager.save(mode, host, port, user, pass, secret);
        if (showToast) Toast.makeText(this, R.string.save, Toast.LENGTH_SHORT).show();
    }

    private int parsePort() {
        try { return Integer.parseInt(inpPort.getText().toString().trim()); }
        catch (Exception e) { return 0; }
    }

    private void runTest() {
        save(false);
        if (ProxyManager.MODE_OFF.equals(selectedMode()) || inpHost.getText().toString().trim().isEmpty() || parsePort() <= 0) {
            Toast.makeText(this, R.string.proxy_need_host, Toast.LENGTH_SHORT).show(); return;
        }
        setStatus(2, -1);
        final long t0 = System.currentTimeMillis();
        txtResult.setVisibility(View.VISIBLE);
        txtResult.setText("…");
        txtResult.setTextColor(getResources().getColor(R.color.text2));

        new AsyncTask<Void, Void, Boolean>() {
            @Override
            protected Boolean doInBackground(Void... voids) {
                return proxyManager.testConnection();
            }
            @Override
            protected void onPostExecute(Boolean ok) {
                if (isFinishing()) return;
                setStatus(ok ? 3 : 4, System.currentTimeMillis() - t0);
                txtResult.setText(ok ? getString(R.string.proxy_ok) : getString(R.string.proxy_fail));
                txtResult.setTextColor(getResources().getColor(ok ? R.color.ok : R.color.err));
            }
        }.executeOnExecutor(AsyncTask.THREAD_POOL_EXECUTOR);
    }
}
