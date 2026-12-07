package com.gathin.tvhome;

import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/** Keeps the previous wallpaper opaque until its replacement has faded in. Main thread only. */
final class CcWallpaperFade {
    private static final long DURATION_MS = 2000L;
    private ImageView target, incoming;

    void show(ImageView view, Drawable next) {
        finish();
        if (view.getDrawable() == null || !(view.getParent() instanceof FrameLayout)
                || !(view.getLayoutParams() instanceof FrameLayout.LayoutParams)) {
            view.setImageDrawable(next);
            return;
        }
        FrameLayout parent = (FrameLayout) view.getParent();
        ImageView layer = new ImageView(view.getContext());
        layer.setScaleType(view.getScaleType());
        layer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        layer.setFocusable(false);
        layer.setClickable(false);
        layer.setImageDrawable(next);
        layer.setAlpha(0f);
        target = view;
        incoming = layer;
        parent.addView(layer, parent.indexOfChild(view) + 1,
                new FrameLayout.LayoutParams((FrameLayout.LayoutParams) view.getLayoutParams()));
        layer.animate().alpha(1f).setDuration(DURATION_MS)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .withEndAction(() -> { if (incoming == layer) finish(); }).start();
    }

    void finish() {
        if (incoming == null) return;
        ImageView layer = incoming, view = target;
        incoming = null;
        target = null;
        layer.animate().cancel();
        Drawable next = layer.getDrawable();
        layer.setImageDrawable(null);
        view.setImageDrawable(next);
        if (layer.getParent() instanceof FrameLayout)
            ((FrameLayout) layer.getParent()).removeView(layer);
        // No explicit recycle: Android may still have queued GPU frames using the old bitmap.
    }
}
