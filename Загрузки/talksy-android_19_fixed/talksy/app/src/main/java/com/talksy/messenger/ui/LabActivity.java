package com.talksy.messenger.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.talksy.messenger.BaseActivity;
import com.talksy.messenger.R;
import com.talksy.messenger.net.ApiClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** «Лаборатория»: функции features_v3, не привязанные к конкретному сообщению. Интерфейс строится кодом — без новых layout-файлов. */
public class LabActivity extends BaseActivity {
    private static final int REQ_PICK = 4711;
    private ApiClient api;
    private LinearLayout box;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        api = new ApiClient(this);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(ContextCompat.getColor(this, R.color.bg));
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (16 * getResources().getDisplayMetrics().density);
        box.setPadding(p, p, p, p * 2);
        sv.addView(box, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(sv);

        title(getString(R.string.lab_title));
        section("🛡 Паника и вход");
        button("Задать PIN «Паника» (фальшивый пустой аккаунт)", v -> prompt("PIN (мин. 4 символа)", true, s -> call("/panic/set", new JSONObject().put("pin", s), "PIN сохранён")));
        button("Стереть данные на всех других моих устройствах", v -> confirm("Остальные устройства разлогинятся и сотрут локальные данные при следующем запуске.", () -> call("/panic/wipe", null, "Команда отправлена")));
        button("Запросы на вход с новых устройств", v -> loadLoginRequests());

        section("🔗 Одноразовые приглашения");
        button("Создать одноразовую ссылку (знакомство)", v -> invite(0));
        button("Принять приглашение по коду", v -> prompt("Код или ссылка talksy://invite/…", false, s -> call("/invite1/" + Uri.encode(s.substring(s.lastIndexOf('/') + 1).trim()) + "/redeem", null, "Приглашение принято")));

        section("⏳ Закрытые до времени");
        button("Отправить сообщение, которое откроется позже", v -> sealedDialog());
        button("Мои закрытые сообщения", v -> loadSealed());

        section("📋 Между моими устройствами");
        button("Отправить буфер обмена на другие устройства", v -> pushClip());
        button("Вставить буфер с другого устройства", v -> pullClip());
        button("Отправить файл на другое устройство (до 8 МБ)", v -> { Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"); startActivityForResult(i, REQ_PICK); });
        button("Получить файлы с других устройств", v -> receiveDrops());
    }

    // ───────── UI-хелперы ─────────
    private interface Str { void ok(String s) throws Exception; }

    private void title(String t) { TextView v = text(t, 20, R.color.text1); v.setTypeface(null, android.graphics.Typeface.BOLD); box.addView(v); }
    private void section(String t) { TextView v = text(t, 14, R.color.accent); v.setPadding(0, dp(18), 0, dp(6)); box.addView(v); }
    private TextView text(String t, int sp, int color) { TextView v = new TextView(this); v.setText(t); v.setTextSize(sp); v.setTextColor(ContextCompat.getColor(this, color)); return v; }
    private int dp(int d) { return (int) (d * getResources().getDisplayMetrics().density); }

    private void button(String t, View.OnClickListener l) {
        Button bt = new Button(this);
        bt.setText(t); bt.setAllCaps(false); bt.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
        bt.setTextColor(ContextCompat.getColor(this, R.color.text1));
        bt.setBackgroundResource(R.drawable.bg_card_round);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        bt.setOnClickListener(l);
        box.addView(bt, lp);
    }

    private void toast(String s) { runOnUiThread(() -> Toast.makeText(this, s, Toast.LENGTH_LONG).show()); }

    private void prompt(String hint, boolean password, Str cb) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setTextColor(ContextCompat.getColor(this, R.color.text1));
        if (password) e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        new TDialog.Builder(this).setTitle(hint).setView(e)
                .setPositiveButton(android.R.string.ok, (d, w) -> { try { String s = e.getText().toString().trim(); if (!s.isEmpty()) cb.ok(s); } catch (Exception ex) { toast("Ошибка: " + ex.getMessage()); } })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void confirm(String msg, Runnable ok) {
        new TDialog.Builder(this).setMessage(msg).setPositiveButton(android.R.string.ok, (d, w) -> ok.run()).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void call(String path, JSONObject body, String okMsg) {
        api.rawPost(path, body, (ok, json, err) -> toast(ok ? okMsg : (err == null ? "Ошибка" : err)));
    }

    // ───────── функции ─────────
    private void invite(long groupId) {
        try {
            JSONObject o = new JSONObject().put("max_uses", 1).put("ttl", 86400);
            if (groupId > 0) o.put("group_id", groupId);
            api.rawPost("/invite1/create", o, (ok, json, err) -> {
                if (!ok) { toast(err == null ? "Ошибка" : err); return; }
                String link = json.optString("link");
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("invite", link));
                toast("Ссылка скопирована: сработает один раз, 24 часа\n" + link);
            });
        } catch (Exception e) { toast(e.getMessage()); }
    }

    private void loadLoginRequests() {
        api.rawGet("/loginreq/pending", (ok, json, err) -> {
            if (!ok) { toast(err == null ? "Ошибка" : err); return; }
            JSONArray a = json.optJSONArray("requests");
            if (a == null || a.length() == 0) { toast("Запросов нет"); return; }
            JSONObject r = a.optJSONObject(0);
            new TDialog.Builder(this).setTitle("Вход с нового устройства")
                    .setMessage(r.optString("device", "?") + "\nIP: " + r.optString("ip", "?") + "\nЭто вы?")
                    .setPositiveButton("Разрешить", (d, w) -> decide(r.optLong("id"), true))
                    .setNegativeButton("Запретить", (d, w) -> decide(r.optLong("id"), false)).show();
        });
    }

    private void decide(long id, boolean approve) {
        try { call("/loginreq/" + id + "/decide", new JSONObject().put("approve", approve), approve ? "Вход разрешён" : "Вход запрещён"); } catch (Exception e) { toast(e.getMessage()); }
    }

    private void sealedDialog() {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        EditText to = new EditText(this); to.setHint("ID получателя"); to.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        EditText txt = new EditText(this); txt.setHint("Текст");
        EditText mins = new EditText(this); mins.setHint("Откроется через (минут)"); mins.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        for (EditText e : new EditText[]{to, txt, mins}) { e.setTextColor(ContextCompat.getColor(this, R.color.text1)); l.addView(e); }
        new TDialog.Builder(this).setTitle("Закрытое сообщение").setView(l)
                .setPositiveButton("Отправить", (d, w) -> {
                    try {
                        double at = System.currentTimeMillis() / 1000.0 + Long.parseLong(mins.getText().toString().trim()) * 60;
                        call("/sealed/send", new JSONObject().put("to_id", Long.parseLong(to.getText().toString().trim())).put("text", txt.getText().toString()).put("unlock_at", at), "Отправлено — получатель увидит только «закрыто до …»");
                    } catch (Exception e) { toast("Проверьте поля"); }
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void loadSealed() {
        api.rawGet("/sealed/inbox", (ok, json, err) -> {
            if (!ok) { toast(err == null ? "Ошибка" : err); return; }
            JSONArray a = json.optJSONArray("items");
            if (a == null || a.length() == 0) { toast("Пусто"); return; }
            JSONObject it = a.optJSONObject(0);   // самое свежее; полный список — в чате
            api.rawGet("/sealed/" + it.optLong("id"), (ok2, j2, e2) -> {
                if (!ok2) { toast(e2 == null ? "Ошибка" : e2); return; }
                if (j2.optBoolean("locked")) toast("Откроется через " + (j2.optLong("seconds_left") / 60 + 1) + " мин");
                else new TDialog.Builder(this).setTitle("От " + j2.optLong("from_id")).setMessage(j2.optString("text")).setPositiveButton(android.R.string.ok, null).show();
            });
        });
    }

    private void pushClip() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        CharSequence t = cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0 ? cm.getPrimaryClip().getItemAt(0).coerceToText(this) : null;
        if (t == null || t.length() == 0) { toast("Буфер пуст"); return; }
        try { call("/clip/set", new JSONObject().put("text", t.toString()).put("device", android.os.Build.MODEL), "Отправлено (живёт 10 минут)"); } catch (Exception e) { toast(e.getMessage()); }
    }

    private void pullClip() {
        api.rawGet("/clip/get", (ok, json, err) -> {
            if (!ok) { toast(err == null ? "Ошибка" : err); return; }
            if (json.isNull("text")) { toast("На других устройствах буфер пуст"); return; }
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("talksy", json.optString("text")));
            toast("Вставлено из буфера (" + json.optString("from_device", "?") + ")");
        });
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[16384]; int n;
                while ((n = in.read(buf)) > 0) { bo.write(buf, 0, n); if (bo.size() > 8 * 1024 * 1024) { toast("Файл больше 8 МБ — отправьте через чат"); return; } }
                String name = "file";
                try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) { if (c != null && c.moveToFirst()) { int i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME); if (i >= 0) name = c.getString(i); } }
                JSONObject o = new JSONObject().put("name", name).put("data_b64", Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP)).put("device", android.os.Build.MODEL);
                runOnUiThread(() -> call("/drop/send", o, "Файл отправлен на ваши другие устройства"));
            } catch (Exception e) { toast("Не удалось прочитать файл: " + e.getMessage()); }
        }).start();
    }

    private void receiveDrops() {
        api.rawGet("/drop/inbox?with_data=1", (ok, json, err) -> {
            if (!ok) { toast(err == null ? "Ошибка" : err); return; }
            JSONArray a = json.optJSONArray("files");
            if (a == null || a.length() == 0) { toast("Новых файлов нет"); return; }
            File dir = getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS);
            int saved = 0;
            for (int i = 0; i < a.length(); i++) {
                JSONObject f = a.optJSONObject(i);
                try {
                    String safe = new File(f.optString("name", "file")).getName().replaceAll("[^\\p{L}\\p{N}._ -]", "_");
                    File out = new File(dir, System.currentTimeMillis() + "_" + safe);
                    try (FileOutputStream fo = new FileOutputStream(out)) { fo.write(Base64.decode(f.optString("data_b64"), Base64.DEFAULT)); }
                    api.rawPost("/drop/" + f.optLong("id") + "/ack", null, (o, j, e) -> { });
                    saved++;
                } catch (Exception e) { toast("Ошибка сохранения: " + e.getMessage()); }
            }
            toast("Сохранено файлов: " + saved + "\n" + (dir == null ? "" : dir.getAbsolutePath()));
        });
    }
}
