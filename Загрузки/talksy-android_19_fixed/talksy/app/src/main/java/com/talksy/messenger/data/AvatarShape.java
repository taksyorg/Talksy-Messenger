package com.talksy.messenger.data;

import android.graphics.Outline;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;

/**
 * Единая круглая форма для аватарок (фото) по всему приложению — списки чатов,
 * шапка чата, профиль и т.д. Один раз вызывается на View при её создании
 * (findViewById / создании ViewHolder), дальше система сама обрезает контент
 * любого размера в круг через ViewOutlineProvider, независимо от того, как
 * именно во View попадает картинка (Bitmap, Drawable и т.п.).
 */
public final class AvatarShape {
    private AvatarShape() {}

    private static final ViewOutlineProvider OVAL = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            outline.setOval(0, 0, view.getWidth(), view.getHeight());
        }
    };

    public static void round(View v) {
        if (v == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return;
        v.setOutlineProvider(OVAL);
        v.setClipToOutline(true);
    }
}
