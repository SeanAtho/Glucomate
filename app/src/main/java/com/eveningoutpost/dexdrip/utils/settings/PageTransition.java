package com.eveningoutpost.dexdrip.utils.settings;

import android.animation.ValueAnimator;
import android.view.animation.AlphaAnimation;
import android.view.animation.AnimationSet;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LayoutAnimationController;
import android.view.animation.TranslateAnimation;

import androidx.recyclerview.widget.RecyclerView;

/**
 * Fork: the transition between a settings screen and its sub-screens, which are shown in place
 * in the same list by {@link SubScreenNavigator}.
 * <p>
 * Going into a sub-screen, the list slides in a little from the right and fades in, and its
 * rows settle into place one after another. Going back, the parent slides in from the left.
 * Nothing moves when Android's animations are turned off.
 */
public final class PageTransition {

    static final long SLIDE_MS = 240;
    static final long ROW_MS = 200;
    static final float ROW_STAGGER = 0.05f;
    /** How far the page starts from its place, as a share of the list's width. */
    static final float SHIFT = 0.07f;

    private PageTransition() {
    }

    /** True when Android's animations are on (they are off with "Remove animations" or animator scale 0). */
    static boolean enabled() {
        return ValueAnimator.areAnimatorsEnabled();
    }

    /**
     * Plays the transition on a list whose adapter was just changed.
     *
     * @param forward true when opening a sub-screen, false when going back to its parent
     */
    public static void play(final RecyclerView list, final boolean forward) {
        if (list == null || !enabled()) {
            return;
        }
        final float density = list.getResources().getDisplayMetrics().density;
        final float shift = list.getWidth() > 0 ? list.getWidth() * SHIFT : 28 * density;

        list.animate().cancel();
        list.setTranslationX(forward ? shift : -shift);
        list.setAlpha(0f);
        list.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(SLIDE_MS)
                .setInterpolator(new DecelerateInterpolator(1.6f))
                .withEndAction(() -> {
                    list.setTranslationX(0f);
                    list.setAlpha(1f);
                })
                .start();

        if (forward) {
            // the rows of the new screen settle in, top first
            final AnimationSet row = new AnimationSet(true);
            row.addAnimation(new AlphaAnimation(0f, 1f));
            row.addAnimation(new TranslateAnimation(0, 0, 14 * density, 0));
            row.setDuration(ROW_MS);
            row.setInterpolator(new DecelerateInterpolator(1.4f));
            final LayoutAnimationController rows = new LayoutAnimationController(row, ROW_STAGGER);
            rows.setOrder(LayoutAnimationController.ORDER_NORMAL);
            list.setLayoutAnimation(rows);
            list.scheduleLayoutAnimation();
        } else {
            list.setLayoutAnimation(null);
        }
    }
}
