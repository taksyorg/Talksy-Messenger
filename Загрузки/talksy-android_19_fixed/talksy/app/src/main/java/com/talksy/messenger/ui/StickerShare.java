package com.talksy.messenger.ui;

import android.app.Activity;
import android.content.Context;

import com.talksy.messenger.net.ApiClient;

import org.json.JSONObject;

public final class StickerShare {
    private StickerShare() {}

    public static void onTap(Context ctx, String mediaUrl) {
        if (!(ctx instanceof Activity) || mediaUrl == null || mediaUrl.isEmpty()) return;
        final Activity a = (Activity) ctx;
        final ApiClient api = new ApiClient(a);
        String q;
        try { q = java.net.URLEncoder.encode(mediaUrl, "UTF-8"); } catch (Exception e) { return; }
        api.economyGet("/stickers/lookup?media_url=" + q, (ok, json, err) -> {
            if (!ok || json == null) return;
            JSONObject pack = json.optJSONObject("pack");
            if (pack == null) return;
            if (pack.optBoolean("installed")) { EconomyUi.toast(a, com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_1e86cd25) + pack.optString("name") + com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_20749593)); return; }
            new TDialog.Builder(a).setTitle(pack.optString("name"))
                    .setMessage(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_dba4c216) + pack.optInt("sticker_count") + com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_e1d6d10c))
                    .setPositiveButton(com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_6b9b8f0a), (d, w) ->
                            api.economyPost("/stickers/packs/" + pack.optLong("id") + "/install", new JSONObject(), (ok2, j2, e2) ->
                                    EconomyUi.toast(a, ok2 ? com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_6937c994) : (e2 != null ? e2 : com.talksy.messenger.data.Str.t(com.talksy.messenger.R.string.s_34310f55)))))
                    .setNegativeButton(android.R.string.cancel, null).show();
        });
    }
}
