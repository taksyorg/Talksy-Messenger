package com.talksy.messenger.ui.anim;

import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.RecyclerView;

public class PopItemAnimator extends DefaultItemAnimator {

    public PopItemAnimator() {
        setAddDuration(420);
        setRemoveDuration(260);
        setMoveDuration(300);
        setChangeDuration(200);
    }

    @Override
    public boolean animateAdd(final RecyclerView.ViewHolder holder) {
        final View v = holder.itemView;
        final float d = v.getResources().getDisplayMetrics().density;
        v.setAlpha(0f);
        v.setScaleX(0.7f);
        v.setScaleY(0.7f);
        v.setTranslationY(48f * d);
        v.setPivotY(v.getHeight());
        v.setPivotX(v.getWidth() * 0.5f);
        dispatchAddStarting(holder);
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setDuration(getAddDuration())
                .setInterpolator(new OvershootInterpolator(1.7f))
                .withEndAction(() -> {
                    v.setAlpha(1f);
                    v.setScaleX(1f);
                    v.setScaleY(1f);
                    v.setTranslationY(0f);
                    dispatchAddFinished(holder);
                    dispatchFinishedWhenDone();
                }).start();
        return false;
    }

    @Override
    public boolean animateRemove(final RecyclerView.ViewHolder holder) {
        final View v = holder.itemView;
        final float d = v.getResources().getDisplayMetrics().density;
        dispatchRemoveStarting(holder);
        v.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).translationX(-60f * d)
                .setDuration(getRemoveDuration())
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    v.setAlpha(1f);
                    v.setScaleX(1f);
                    v.setScaleY(1f);
                    v.setTranslationX(0f);
                    dispatchRemoveFinished(holder);
                    dispatchFinishedWhenDone();
                }).start();
        return false;
    }

    private void dispatchFinishedWhenDone() {
        if (!isRunning()) dispatchAnimationsFinished();
    }
}
