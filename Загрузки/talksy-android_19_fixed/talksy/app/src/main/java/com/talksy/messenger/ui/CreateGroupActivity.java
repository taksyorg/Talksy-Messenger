package com.talksy.messenger.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.data.AnimUtils;
import com.talksy.messenger.net.ApiClient;
import com.talksy.messenger.net.CryptoManager;

public class CreateGroupActivity extends BaseActivity {

    /** Передай true, чтобы созданная группа сразу стала каналом (меняется и подпись экрана). */
    public static final String EXTRA_IS_CHANNEL = "is_channel";

    private ApiClient apiClient;
    private boolean asChannel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_create_group);

        apiClient = new ApiClient(this);
        asChannel = getIntent().getBooleanExtra(EXTRA_IS_CHANNEL, false);

        ImageButton btnBack = findViewById(R.id.btn_back);
        EditText inpName = findViewById(R.id.inp_name);
        Button btnCreate = findViewById(R.id.btn_create);

        if (asChannel) {
            ((TextView) findViewById(R.id.txt_title_bar)).setText(R.string.lx_0a7425de);
            ((TextView) findViewById(R.id.txt_name_label)).setText(R.string.create_channel_name_label);
            inpName.setHint(R.string.create_channel_name_hint);
            ((TextView) findViewById(R.id.txt_hint_desc)).setText(R.string.create_channel_hint_desc);
            btnCreate.setText(R.string.create_channel_button);
        }

        btnBack.setOnClickListener(v -> { finish(); AnimUtils.back(this); });

        btnCreate.setOnClickListener(v -> {
            String name = inpName.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, getString(asChannel ? R.string.enter_channel_name : R.string.enter_group_name), Toast.LENGTH_SHORT).show();
                return;
            }
            btnCreate.setEnabled(false);
            ApiClient.Callback<com.talksy.messenger.data.model.Group> created = (ok, group, error) -> {
                if (!ok || group == null) {
                    btnCreate.setEnabled(true);
                    Toast.makeText(this, error != null ? error : getString(asChannel ? R.string.channel_create_failed : R.string.group_create_failed), Toast.LENGTH_LONG).show();
                    return;
                }
                setupEncryptionAndOpen(group);
            };
            if (asChannel) apiClient.createChannel(name, created);
            else apiClient.createGroup(name, created);
        });
    }

    private void setupEncryptionAndOpen(com.talksy.messenger.data.model.Group group) {
        new Thread(() -> {
            try {
                CryptoManager.ensureKeyPairExists();
                byte[] groupKey = CryptoManager.generateGroupKey();
                String wrapped = CryptoManager.wrapGroupKeyForSelf(groupKey);
                runOnUiThread(() -> apiClient.setOwnGroupKey(group.id, wrapped, (ok, d, error) -> {
                    Intent i = new Intent(this, GroupChatActivity.class);
                    i.putExtra("group_id", group.id);
                    i.putExtra("group_name", group.name);
                    i.putExtra("my_role", group.myRole);
                    i.putExtra("admin_only_mode", group.adminOnlyMode);
                    i.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    startActivity(i);
                    AnimUtils.forward(this);
                    finish();
                }));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    findViewById(R.id.btn_create).setEnabled(true);
                    Toast.makeText(this, getString(R.string.encryption_setup_error) + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }
}
