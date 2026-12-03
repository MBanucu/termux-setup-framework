/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.mbanucu.R;
import org.hamcrest.Matcher;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Verifies that the screens resolve the night palette from {@code uiMode}.
 *
 * <p>The test host can force the night configuration without changing the
 * emulator's system setting, so the screenshots and these assertions are
 * deterministic. The same path runs when the user switches the system theme:
 * the activity is recreated and {@link SetupTheme#from(Context)} sees the new
 * configuration.
 */
@RunWith(AndroidJUnit4.class)
public final class SetupThemeInstrumentationTest {

    private static final long READY_TIMEOUT_MS = 30_000L;

    private ActivityScenario<SetupTestActivity> scenario;
    private boolean forcedNight;

    @After
    public void tearDown() {
        if (scenario != null) {
            scenario.close();
            scenario = null;
        }
        if (forcedNight) {
            SetupTestActivity.forceNight(false);
            forcedNight = false;
        }
    }

    @Test
    public void nightConfigurationResolvesTheNightPalette() {
        Context base = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Configuration configuration = new Configuration(
                base.getResources().getConfiguration());
        configuration.uiMode = (configuration.uiMode
                & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_YES;

        Context lightThemeNight = new ContextThemeWrapper(
                base.createConfigurationContext(configuration),
                android.R.style.Theme_Material_Light_NoActionBar);
        SetupTheme theme = SetupTheme.from(lightThemeNight);

        assertTrue(theme.dark());
        assertEquals(SetupTheme.NIGHT_BACKGROUND, theme.background());
        assertEquals(SetupTheme.NIGHT_SURFACE, theme.surface());
        assertEquals(SetupTheme.NIGHT_TEXT, theme.text());
        assertEquals(SetupTheme.NIGHT_MUTED, theme.muted());
        assertEquals(SetupTheme.NIGHT_BORDER, theme.border());
        assertEquals(SetupTheme.NIGHT_OK, theme.ok());
        assertEquals(SetupTheme.NIGHT_ERROR, theme.error());
    }

    @Test
    public void dayConfigurationResolvesTheDayPalette() {
        Context base = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Configuration configuration = new Configuration(
                base.getResources().getConfiguration());
        configuration.uiMode = (configuration.uiMode
                & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_NO;

        Context lightTheme = new ContextThemeWrapper(
                base.createConfigurationContext(configuration),
                android.R.style.Theme_Material_Light_NoActionBar);
        SetupTheme theme = SetupTheme.from(lightTheme);

        assertTrue(!theme.dark());
        assertTrue(SetupTheme.contrastRatio(theme.text(), theme.background())
                >= SetupTheme.MIN_TEXT_CONTRAST);
        assertTrue(SetupTheme.contrastRatio(theme.muted(), theme.background())
                >= SetupTheme.MIN_TEXT_CONTRAST);
    }

    @Test
    public void nightActivityDrawsDarkWithLightStatusBarIcons() {
        launch(true);
        waitForRoot();

        scenario.onActivity(activity -> {
            SetupTheme theme = activity.setupTheme();
            assertTrue(theme.dark());
            assertPageBackground(activity, theme);

            Button primary = activity.findViewById(R.id.setup_install);
            assertNotNull(primary);
            int fill = colorOf(primary.getBackground());
            assertEquals(theme.accent(), fill);
            assertEquals(theme.onAccent(), primary.getCurrentTextColor());
            assertTrue("the primary label must be readable",
                    SetupTheme.contrastRatio(primary.getCurrentTextColor(), fill)
                            >= SetupTheme.MIN_TEXT_CONTRAST);
            assertTrue("the primary button must stand out from the page",
                    SetupTheme.contrastRatio(fill, theme.background())
                            >= SetupTheme.MIN_TEXT_CONTRAST);

            assertStatusBarColor(activity, theme);
            assertLightStatusBar(activity, false);
        });
    }

    @Test
    public void dayActivityKeepsDarkStatusBarIcons() {
        launch(false);
        waitForRoot();

        scenario.onActivity(activity -> {
            SetupTheme theme = activity.setupTheme();
            assertTrue(!theme.dark());
            assertPageBackground(activity, theme);
            assertStatusBarColor(activity, theme);
            assertLightStatusBar(activity, true);
        });
    }

    @Test
    public void forcedNightConfigurationSurvivesRecreation() {
        launch(true);
        waitForRoot();

        scenario.recreate();
        waitForRoot();

        scenario.onActivity(activity -> assertTrue(activity.setupTheme().dark()));
    }

    @Test
    public void nightUninstallChoiceRingsUseThePaletteAndMeetContrast() {
        launch(true, SetupTestAgent.FULL);
        waitForRoot();

        onView(withId(R.id.setup_menu)).perform(click());
        waitFor(R.id.setup_menu_setup, isDisplayed());
        onView(withId(R.id.setup_menu_setup)).perform(click());
        waitFor(R.id.setup_uninstall, isEnabled());
        onView(withId(R.id.setup_uninstall)).perform(scrollTo(), click());
        waitFor(R.id.setup_uninstall_options, isDisplayed());

        scenario.onActivity(activity -> {
            SetupTheme theme = activity.setupTheme();
            assertTrue(theme.dark());
            RadioGroup group = activity.findViewById(R.id.setup_uninstall_options);
            assertNotNull(group);

            int checked = 0;
            int unchecked = 0;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (!(child instanceof RadioButton)) {
                    continue;
                }
                RadioButton choice = (RadioButton) child;
                ColorStateList tint = choice.getButtonTintList();
                assertNotNull("the choice ring has no palette tint", tint);
                assertEquals("checked ring", theme.accent(), tint.getColorForState(
                        new int[] {android.R.attr.state_checked}, Color.TRANSPARENT));
                assertEquals("unchecked ring", theme.muted(), tint.getColorForState(
                        new int[] {}, Color.TRANSPARENT));
                if (choice.isChecked()) {
                    checked++;
                } else {
                    unchecked++;
                }
            }
            assertEquals("the recipe must show one checked choice", 1, checked);
            assertTrue("the recipe must show an unchecked choice", unchecked > 0);
            assertTrue("the checked ring is below the non-text contrast floor",
                    SetupTheme.contrastRatio(theme.accent(), theme.background())
                            >= SetupTheme.MIN_UI_CONTRAST);
            assertTrue("the unchecked ring is below the non-text contrast floor",
                    SetupTheme.contrastRatio(theme.muted(), theme.background())
                            >= SetupTheme.MIN_UI_CONTRAST);
        });
    }

    private void launch(boolean night) {
        launch(night, SetupTestAgent.MINIMAL);
    }

    private void launch(boolean night, String recipe) {
        SetupTestActivity.forceNight(night);
        forcedNight = night;
        Context context = InstrumentationRegistry.getInstrumentation().getContext();
        Intent intent = new Intent(context, SetupTestActivity.class);
        intent.putExtra(SetupTestActivity.EXTRA_RECIPE, recipe);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        scenario = ActivityScenario.launch(intent);
    }

    private void waitForRoot() {
        waitFor(R.id.setup_root, isDisplayed());
    }

    private static void waitFor(int id, Matcher<? super View> check) {
        long deadline = SystemClock.uptimeMillis() + READY_TIMEOUT_MS;
        AssertionError last = null;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                onView(withId(id)).check(matches(check));
                return;
            } catch (AssertionError | RuntimeException notYet) {
                last = notYet instanceof AssertionError
                        ? (AssertionError) notYet : new AssertionError(notYet);
                SystemClock.sleep(200L);
            }
        }
        throw last == null ? new AssertionError("view " + id + " never appeared") : last;
    }

    private static void assertPageBackground(SetupTestActivity activity, SetupTheme theme) {
        assertEquals(theme.background(),
                ((ColorDrawable) activity.findViewById(R.id.setup_root)
                        .getBackground()).getColor());
    }

    private static void assertStatusBarColor(SetupTestActivity activity, SetupTheme theme) {
        // Apps targeting 35 draw edge to edge and the platform ignores the
        // status-bar colour; the page background covers the transparent bar.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            assertEquals(theme.background(), activity.getWindow().getStatusBarColor());
        }
    }

    private static void assertLightStatusBar(SetupTestActivity activity, boolean light) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller =
                    activity.getWindow().getDecorView().getWindowInsetsController();
            assertNotNull(controller);
            int appearance = controller.getSystemBarsAppearance();
            boolean actual = (appearance
                    & WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS) != 0;
            assertEquals(light, actual);
        } else {
            int flags = activity.getWindow().getDecorView().getSystemUiVisibility();
            boolean actual = (flags & View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) != 0;
            assertEquals(light, actual);
        }
    }

    private static int colorOf(Drawable drawable) {
        if (drawable instanceof ColorDrawable) {
            return ((ColorDrawable) drawable).getColor();
        }
        if (drawable instanceof GradientDrawable) {
            ColorStateList colour = ((GradientDrawable) drawable).getColor();
            return colour == null ? Color.TRANSPARENT : colour.getDefaultColor();
        }
        return Color.TRANSPARENT;
    }
}
