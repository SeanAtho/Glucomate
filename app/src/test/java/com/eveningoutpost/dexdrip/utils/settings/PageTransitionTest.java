package com.eveningoutpost.dexdrip.utils.settings;

import android.animation.ValueAnimator;
import android.os.Looper;

import androidx.preference.PreferenceScreen;
import androidx.recyclerview.widget.RecyclerView;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;

import org.junit.After;
import org.junit.Test;

import java.time.Duration;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

/**
 * Fork: moving between a settings screen and its sub-screens slides the page the way you're
 * going, ends exactly in place, and does nothing when Android's animations are off.
 */
public class PageTransitionTest extends RobolectricTestWithConfig {

    @After
    public void animationsBackOn() throws Exception {
        setAnimatorScale(1f);
    }

    @Test
    public void openingASubScreenSlidesInFromTheRight() {
        final PreferenceTestHost host = PreferenceTestHost.start();
        final SubScreenNavigator navigator = navigator(host);
        final RecyclerView list = host.fragment.getListView();

        navigator.show(sub(tree(host)));

        assertThat(list.getTranslationX()).isGreaterThan(0f);
        assertThat(list.getAlpha()).isLessThan(1f);
        assertThat(list.getLayoutAnimation()).isNotNull(); // the rows settle in
        settle();
        assertThat(list.getTranslationX()).isEqualTo(0f);
        assertThat(list.getAlpha()).isEqualTo(1f);
    }

    @Test
    public void goingBackSlidesTheParentInFromTheLeft() {
        final PreferenceTestHost host = PreferenceTestHost.start();
        final SubScreenNavigator navigator = navigator(host);
        final RecyclerView list = host.fragment.getListView();
        navigator.show(sub(tree(host)));
        settle();

        assertThat(navigator.back()).isTrue();

        assertThat(list.getTranslationX()).isLessThan(0f);
        settle();
        assertThat(list.getTranslationX()).isEqualTo(0f);
        assertThat(list.getAlpha()).isEqualTo(1f);
    }

    @Test
    public void nothingMovesWithAnimationsOff() throws Exception {
        setAnimatorScale(0f);
        final PreferenceTestHost host = PreferenceTestHost.start();
        final SubScreenNavigator navigator = navigator(host);
        final RecyclerView list = host.fragment.getListView();

        navigator.show(sub(tree(host)));

        assertThat(list.getTranslationX()).isEqualTo(0f);
        assertThat(list.getAlpha()).isEqualTo(1f);
        assertThat(list.getLayoutAnimation()).isNull();
    }

    @Test
    public void reopeningScreensAfterARestartDoesNotAnimate() {
        final PreferenceTestHost host = PreferenceTestHost.start();
        final SubScreenNavigator navigator = navigator(host);
        final RecyclerView list = host.fragment.getListView();
        tree(host);

        navigator.restore(java.util.Arrays.asList("sub", "deep"));

        assertThat(navigator.shownKey()).isEqualTo("deep");
        assertThat(list.getTranslationX()).isEqualTo(0f);
        assertThat(list.getAlpha()).isEqualTo(1f);
    }

    // ===== Helpers ===================================================================================================

    private static void settle() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1));
    }

    /** Android's animator duration scale, as "Remove animations" sets it. */
    private static void setAnimatorScale(final float scale) throws Exception {
        ValueAnimator.class.getMethod("setDurationScale", float.class).invoke(null, scale);
    }

    private static PreferenceScreen tree(final PreferenceTestHost host) {
        final PreferenceScreen root = host.screen("root", "Root");
        host.checkBox(root, "master", true);
        final PreferenceScreen sub = host.screen("sub", "Sub");
        root.addPreference(sub);
        host.plain(sub, "inner");
        final PreferenceScreen deep = host.screen("deep", "Deep");
        sub.addPreference(deep);
        host.plain(deep, "deep_item");
        host.setRoot(root);
        return root;
    }

    private static PreferenceScreen sub(final PreferenceScreen root) {
        return root.findPreference("sub");
    }

    private static SubScreenNavigator navigator(final PreferenceTestHost host) {
        return new SubScreenNavigator(host.fragment, host.fragment::adapterFor);
    }
}
