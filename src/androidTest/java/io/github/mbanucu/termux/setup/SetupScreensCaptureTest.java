/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.anything;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.UiDevice;
import io.github.mbanucu.R;
import java.io.File;
import java.io.IOException;
import org.hamcrest.Matcher;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Captures the real screen pixels for {@code docs/ui.md} on the emulator.
 *
 * <p>The tests drive the same synthetic host, menu and controls as
 * {@link SetupScreensTest}, then ask {@link UiDevice#takeScreenshot(File)} for
 * the framebuffer. Nothing is drawn or composited here: each file is exactly
 * what the emulator displayed for that state. The files go to the test app's
 * external files directory, which
 * {@code .github/scripts/emulator-setup-test.sh} pulls before the emulator
 * shuts down.
 */
@RunWith(AndroidJUnit4.class)
public final class SetupScreensCaptureTest {

    private static final long READY_TIMEOUT_MS = 30_000L;
    private static final long COMMAND_TIMEOUT_MS = 60_000L;
    private static final String CAPTURE_DIR = "ui-captures";

    private ActivityScenario<SetupTestActivity> scenario;
    private UiDevice device;
    private File outputDir;
    private boolean forcedNight;
    private boolean forcedSize;

    @Before
    public void setUp() {
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
        outputDir = InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getExternalFilesDir(CAPTURE_DIR);
        assertNotNull("the test app has no external files directory", outputDir);
        assertTrue("cannot create " + outputDir, outputDir.isDirectory() || outputDir.mkdirs());
    }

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
        if (forcedSize) {
            try {
                if (device != null) {
                    device.executeShellCommand("wm size reset");
                }
            } catch (IOException ignored) {
                // The next capture asks for the size it needs explicitly.
            }
            forcedSize = false;
            SystemClock.sleep(500L);
        }
    }

    @Test
    public void capturesOverviewWithHostActions() {
        launch(SetupTestAgent.MINIMAL, null, SetupTestActivity.HOST_ACTIONS_SINGLE);
        waitForPage(R.string.setup_page_overview);
        onView(withText(SetupTestActivity.HOST_ACTION_LABEL)).perform(scrollTo())
                .check(matches(isDisplayed()));

        capture("overview");
    }

    @Test
    public void capturesSetupWithReadyTermux() {
        launch(SetupTestAgent.MINIMAL);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_setup);
        waitForPage(R.string.setup_page_setup);
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);

        capture("setup-ready");
    }

    @Test
    public void capturesCheckResultWithRawOutputCollapsed() {
        launch(SetupTestAgent.DETAILS);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_setup);
        waitForPage(R.string.setup_page_setup);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());

        waitFor(R.id.setup_raw_toggle, COMMAND_TIMEOUT_MS,
                withText(R.string.setup_show_raw_output));
        onView(withId(R.id.setup_terminal)).check(matches(not(isDisplayed())));

        capture("check-result");
    }

    @Test
    public void capturesCheckResultWithRawOutputRevealed() {
        launch(SetupTestAgent.DETAILS);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_setup);
        waitForPage(R.string.setup_page_setup);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());

        waitFor(R.id.setup_raw_toggle, COMMAND_TIMEOUT_MS,
                withText(R.string.setup_show_raw_output));
        onView(withId(R.id.setup_raw_toggle)).perform(scrollTo(), click());
        waitFor(R.id.setup_copy, COMMAND_TIMEOUT_MS, isDisplayed());
        waitFor(R.id.setup_terminal, COMMAND_TIMEOUT_MS, isDisplayed());

        capture("check-result-raw");
    }

    @Test
    public void capturesSetupWithMissingPermission() {
        launch(SetupTestAgent.MINIMAL, SetupTestActivity.PROBES_MISSING_PERMISSION);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_setup);
        waitForPage(R.string.setup_page_setup);
        waitForPresent(R.id.setup_grant, READY_TIMEOUT_MS);
        waitForPresent(R.id.setup_open_settings, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_open_settings)).perform(scrollTo())
                .check(matches(isDisplayed()));

        capture("setup-missing-permission");
    }

    @Test
    public void capturesConsentWithBoundedCommand() {
        launch(SetupTestAgent.MINIMAL);
        waitForPage(R.string.setup_page_overview);
        openConsent();
        waitForPresent(R.id.setup_command_card, READY_TIMEOUT_MS);
        waitForPresent(R.id.setup_command_sha, READY_TIMEOUT_MS);

        capture("consent");
    }

    @Test
    public void capturesConsentAtLargeFont() throws IOException {
        UiDevice device = UiDevice.getInstance(
                InstrumentationRegistry.getInstrumentation());
        try {
            setFontScale(device, "1.3");
            launch(SetupTestAgent.MINIMAL);
            waitForPage(R.string.setup_page_overview);
            openConsent();
            waitForPresent(R.id.setup_command_card, READY_TIMEOUT_MS);
            waitForPresent(R.id.setup_command_sha, READY_TIMEOUT_MS);
            onView(withId(R.id.setup_primary)).check(matches(isDisplayed()));
            onView(withId(R.id.setup_secondary)).check(matches(isDisplayed()));

            capture("consent-large-font");
        } finally {
            setFontScale(device, "1.0");
        }
    }

    @Test
    public void capturesUninstallWithBoundedCommand() {
        launch(SetupTestAgent.FULL);
        waitForPage(R.string.setup_page_overview);
        openUninstall();
        waitForPresent(R.id.setup_command_card, READY_TIMEOUT_MS);
        waitForPresent(R.id.setup_command_sha, READY_TIMEOUT_MS);

        capture("uninstall");
    }

    @Test
    public void capturesUninstallAtLargeFont() throws IOException {
        UiDevice device = UiDevice.getInstance(
                InstrumentationRegistry.getInstrumentation());
        try {
            setFontScale(device, "1.3");
            launch(SetupTestAgent.FULL);
            waitForPage(R.string.setup_page_overview);
            openUninstall();
            waitForPresent(R.id.setup_command_card, READY_TIMEOUT_MS);
            waitForPresent(R.id.setup_command_sha, READY_TIMEOUT_MS);
            onView(withId(R.id.setup_primary)).check(matches(isDisplayed()));
            onView(withId(R.id.setup_secondary)).check(matches(isDisplayed()));

            capture("uninstall-large-font");
        } finally {
            setFontScale(device, "1.0");
        }
    }

    @Test
    public void capturesSetupInfoDialog() {
        launch(SetupTestAgent.MINIMAL);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_setup);
        waitForPage(R.string.setup_page_setup);
        waitForPresent(R.id.setup_info_readiness, READY_TIMEOUT_MS);

        onView(withId(R.id.setup_info_readiness)).perform(scrollTo(), click());
        onView(withText(R.string.setup_help_learn_more)).inRoot(isDialog())
                .check(matches(isDisplayed()));

        capture("setup-info-dialog");
    }

    @Test
    public void capturesNightHelpDialog() {
        launchNight(SetupTestAgent.MINIMAL);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_setup);
        waitForPage(R.string.setup_page_setup);
        waitForPresent(R.id.setup_info_readiness, READY_TIMEOUT_MS);

        onView(withId(R.id.setup_info_readiness)).perform(scrollTo(), click());
        onView(withText(R.string.setup_help_learn_more)).inRoot(isDialog())
                .check(matches(isDisplayed()));

        capture("night-help-dialog");
    }

    @Test
    public void capturesHelpLinkedFromSetup() {
        launch(SetupTestAgent.MINIMAL);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_setup);
        waitForPage(R.string.setup_page_setup);
        waitForPresent(R.id.setup_info_status, READY_TIMEOUT_MS);

        onView(withId(R.id.setup_info_status)).perform(scrollTo(), click());
        onView(withText(R.string.setup_help_learn_more)).inRoot(isDialog())
                .perform(click());
        waitForPage(R.string.setup_page_help);
        waitFor(SetupHelp.STATUS.rowId(), READY_TIMEOUT_MS, isDisplayed());

        capture("help-linked");
    }

    @Test
    public void capturesSetupAtLargeFontScale() {
        SetupTestActivity.setFontScaleOverride(1.3f);
        try {
            launch(SetupTestAgent.MINIMAL);
            waitForPage(R.string.setup_page_overview);
            navigateTo(R.id.setup_menu_setup);
            waitForPage(R.string.setup_page_setup);
            waitForPresent(R.id.setup_info_actions, READY_TIMEOUT_MS);
            onView(withId(R.id.setup_refresh)).perform(scrollTo())
                    .check(matches(isDisplayed()));

            capture("setup-large-font");
        } finally {
            SetupTestActivity.setFontScaleOverride(0f);
        }
    }

    @Test
    public void capturesToolsPage() {
        launch(SetupTestAgent.FULL);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_tools);
        waitForPage(R.string.setup_page_tools);
        waitForPresent(R.id.setup_diagnostics, READY_TIMEOUT_MS);

        capture("tools");
    }

    @Test
    public void capturesHelpPage() {
        launch(SetupTestAgent.MINIMAL);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_help);
        waitForPage(R.string.setup_page_help);
        waitForPresent(R.id.setup_help_group_before, READY_TIMEOUT_MS);

        capture("help");
    }

    @Test
    public void capturesAboutPage() {
        launch(SetupTestAgent.MINIMAL);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_about);
        waitForPage(R.string.setup_page_about);
        waitForPresent(R.id.setup_about_app, READY_TIMEOUT_MS);

        capture("about");
    }

    @Test
    public void capturesMenuWithCurrentPageMarkerAndVersionFooter() {
        launch(SetupTestAgent.FULL);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_setup);
        waitForPage(R.string.setup_page_setup);
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);

        openMenu();
        waitForPresent(R.id.setup_menu_footer, READY_TIMEOUT_MS);
        String[] currentLabel = new String[1];
        scenario.onActivity(activity -> currentLabel[0] = activity.getString(
                R.string.setup_menu_current_label,
                activity.getString(R.string.setup_page_setup)));
        onView(allOf(withId(R.id.setup_menu_setup), inMenuDrawer()))
                .check(matches(allOf(isDisplayed(), withText(currentLabel[0]))));

        capture("menu");
    }

    @Test
    public void capturesDestructiveUninstallConfirmation() {
        openDestructiveUninstall(false);

        capture("uninstall-destructive");
    }

    @Test
    public void capturesNightDestructiveUninstallState() {
        openDestructiveUninstall(true);

        capture("night-uninstall-destructive");
    }

    @Test
    public void capturesNightDestructiveUninstallConfirmation() {
        openDestructiveUninstall(true);
        onView(withId(R.id.setup_primary)).perform(click());
        onView(withText("Remove everything?")).inRoot(isDialog())
                .check(matches(isDisplayed()));

        capture("night-uninstall-confirm");
    }

    private void openDestructiveUninstall(boolean night) {
        if (night) {
            launchNight(SetupTestAgent.FULL);
        } else {
            launch(SetupTestAgent.FULL);
        }
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_uninstall, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_uninstall)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_uninstall_options, READY_TIMEOUT_MS);
        onView(withText("Remove everything")).perform(scrollTo(), click());
        waitFor(R.id.setup_primary, READY_TIMEOUT_MS,
                allOf(withText("Remove everything"), isEnabled()));
        onView(withId(R.id.setup_primary)).check(matches(allOf(
                isDisplayed(), not(isDescendantOfA(withId(R.id.setup_scroll))))));
    }

    @Test
    public void capturesNightOverviewWithHostActions() {
        launchNight(SetupTestAgent.MINIMAL, null, SetupTestActivity.HOST_ACTIONS_SINGLE);
        waitForPage(R.string.setup_page_overview);
        onView(withText(SetupTestActivity.HOST_ACTION_LABEL)).perform(scrollTo())
                .check(matches(isDisplayed()));

        capture("night-overview");
    }

    @Test
    public void capturesNightSetupWithReadyTermux() {
        launchNight(SetupTestAgent.MINIMAL);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_setup);
        waitForPage(R.string.setup_page_setup);
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);

        capture("night-setup");
    }

    @Test
    public void capturesNightConsent() {
        launchNight(SetupTestAgent.MINIMAL);
        waitForEnabled(R.id.setup_install, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_install)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_consent_command, READY_TIMEOUT_MS);

        capture("night-consent");
    }

    @Test
    public void capturesNightResult() {
        launchNight(SetupTestAgent.MINIMAL);
        waitForEnabled(R.id.setup_install, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_install)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_consent_command, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_primary)).perform(click());
        waitForEnabled(R.id.setup_check, COMMAND_TIMEOUT_MS);

        capture("night-result");
    }

    @Test
    public void capturesNightUninstall() {
        launchNight(SetupTestAgent.FULL);
        waitForPage(R.string.setup_page_overview);
        openUninstall();
        waitForPresent(R.id.setup_command_card, READY_TIMEOUT_MS);
        waitForPresent(R.id.setup_command_sha, READY_TIMEOUT_MS);

        capture("night-uninstall");
    }

    @Test
    public void capturesNightHelpPage() {
        launchNight(SetupTestAgent.MINIMAL);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_help);
        waitForPage(R.string.setup_page_help);
        waitForPresent(R.id.setup_help_group_before, READY_TIMEOUT_MS);

        capture("night-help");
    }

    @Test
    public void capturesNightAboutPage() {
        launchNight(SetupTestAgent.MINIMAL);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_about);
        waitForPage(R.string.setup_page_about);
        waitForPresent(R.id.setup_about_app, READY_TIMEOUT_MS);

        capture("night-about");
    }

    @Test
    public void capturesLandscapeOverview() throws IOException {
        setSize("3200x1440");
        launch(SetupTestAgent.MINIMAL, null, SetupTestActivity.HOST_ACTIONS_SINGLE);
        waitForPage(R.string.setup_page_overview);
        waitForPresent(R.id.setup_readiness, READY_TIMEOUT_MS);
        waitForPresent(R.id.setup_host_actions, READY_TIMEOUT_MS);

        capture("landscape");
    }

    @Test
    public void capturesTabletSetup() throws IOException {
        setSize("2560x1600");
        launch(SetupTestAgent.MINIMAL);
        waitForPage(R.string.setup_page_overview);
        navigateTo(R.id.setup_menu_setup);
        waitForPage(R.string.setup_page_setup);
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);

        capture("tablet");
    }

    private void capture(String name) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        SystemClock.sleep(300L);
        File file = new File(outputDir, name + ".png");
        if (file.exists() && !file.delete()) {
            throw new AssertionError("cannot replace " + file);
        }
        assertTrue("UiDevice could not write " + file, device.takeScreenshot(file));
        assertTrue("screenshot is missing: " + file, file.isFile());
        assertTrue("screenshot is empty: " + file, file.length() > 0L);
    }

    private void waitForPage(int titleRes) {
        waitFor(R.id.setup_page_title, READY_TIMEOUT_MS, withText(titleRes));
    }

    private void setSize(String size) throws IOException {
        device.executeShellCommand("wm size " + size);
        forcedSize = true;
        SystemClock.sleep(500L);
    }

    private void launch(String recipe) {
        launch(recipe, null, null);
    }

    private void launch(String recipe, String probes) {
        launch(recipe, probes, null);
    }

    private void launch(String recipe, String probes, String hostActions) {
        Context context = InstrumentationRegistry.getInstrumentation().getContext();
        Intent intent = new Intent(context, SetupTestActivity.class);
        intent.putExtra(SetupTestActivity.EXTRA_RECIPE, recipe);
        if (probes != null) {
            intent.putExtra(SetupTestActivity.EXTRA_PROBES, probes);
        }
        if (hostActions != null) {
            intent.putExtra(SetupTestActivity.EXTRA_HOST_ACTIONS, hostActions);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        scenario = ActivityScenario.launch(intent);
    }

    private void launchNight(String recipe) {
        launchNight(recipe, null, null);
    }

    private void launchNight(String recipe, String probes, String hostActions) {
        SetupTestActivity.forceNight(true);
        forcedNight = true;
        launch(recipe, probes, hostActions);
    }

    private void openConsent() {
        waitForEnabled(R.id.setup_install, READY_TIMEOUT_MS);
        // The startup check rebuilds Overview when it lands; a tap that races
        // that rebuild is dropped, so wait for the status first.
        settleAutoCheck();
        onView(withId(R.id.setup_install)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_consent_command, READY_TIMEOUT_MS);
    }

    /** Waits for the startup check to land and the page to be rebuilt. */
    private void settleAutoCheck() {
        long deadline = SystemClock.uptimeMillis() + COMMAND_TIMEOUT_MS;
        while (SystemClock.uptimeMillis() < deadline) {
            if (hasDescription(R.string.setup_status_installed)
                    || hasDescription(R.string.setup_status_not_installed)) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                SystemClock.sleep(200L);
                return;
            }
            SystemClock.sleep(100L);
        }
        throw new AssertionError("the startup check never settled a status");
    }

    private static boolean hasDescription(int textRes) {
        try {
            onView(withContentDescription(textRes)).check(matches(anything()));
            return true;
        } catch (AssertionError | RuntimeException notShowing) {
            return false;
        }
    }

    private static void openUninstall() {
        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_uninstall, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_uninstall)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_uninstall_options, READY_TIMEOUT_MS);
    }

    private static void setFontScale(UiDevice device, String value) throws IOException {
        device.executeShellCommand("settings put system font_scale " + value);
        SystemClock.sleep(800L);
    }

    private static void waitForEnabled(int id, long timeoutMillis) {
        waitFor(id, timeoutMillis, isEnabled());
    }

    private static void openMenu() {
        onView(withId(R.id.setup_menu)).perform(click());
    }

    private static Matcher<View> inMenuDrawer() {
        return isDescendantOfA(withId(R.id.setup_menu_drawer));
    }

    private static void navigateTo(int destinationId) {
        openMenu();
        waitForPresent(destinationId, READY_TIMEOUT_MS);
        onView(withId(destinationId)).perform(click());
    }

    private static void waitForPresent(int id, long timeoutMillis) {
        waitFor(id, timeoutMillis, anything());
    }

    private static void waitFor(int id, long timeoutMillis, Matcher<? super View> check) {
        long deadline = SystemClock.uptimeMillis() + timeoutMillis;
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
}
