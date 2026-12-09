/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.action.ViewActions.swipeDown;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.intent.Intents.intended;
import static androidx.test.espresso.intent.Intents.intending;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasAction;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasData;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra;
import static androidx.test.espresso.intent.matcher.IntentMatchers.hasType;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.anything;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.intent.Intents;
import androidx.test.espresso.matcher.BoundedMatcher;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.UiDevice;
import io.github.mbanucu.R;
import io.github.mbanucu.terminal.TerminalView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Drives the shared screens on a real Termux installation.
 *
 * <p>The emulator workflow installs Termux, enables {@code allow-external-apps}
 * and grants the test APK the RUN_COMMAND permission. The recipes are synthetic
 * and their commands only print, so the suite exercises the real transport,
 * preflight, navigation, consent, run, status and uninstall screens without
 * installing a product or touching the network.
 */
@RunWith(AndroidJUnit4.class)
public final class SetupScreensTest {

    private static final long READY_TIMEOUT_MS = 30_000L;
    private static final long COMMAND_TIMEOUT_MS = 60_000L;

    private ActivityScenario<SetupTestActivity> scenario;
    private String recipe;

    @After
    public void tearDown() {
        if (scenario != null) {
            scenario.close();
            scenario = null;
        }
    }

    @Test
    public void minimalRecipeInstallsThenChecks() {
        launch(SetupTestAgent.MINIMAL);

        waitForEnabled(R.id.setup_install, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_uninstall)).check(doesNotExist());
        onView(withId(R.id.setup_open)).check(doesNotExist());
        onView(withId(R.id.setup_diagnostics)).check(doesNotExist());
        onView(withId(R.id.setup_nav_setup)).perform(scrollTo())
                .check(matches(isDisplayed()));

        onView(withId(R.id.setup_install)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_consent_command, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_consent_command))
                .check(matches(withText(containsString("synthetic install"))));
        onView(withId(R.id.setup_primary)).perform(click());

        waitForTerminal(SetupTestAgent.INSTALL_OUTPUT, COMMAND_TIMEOUT_MS);
        waitForPresent(R.id.setup_copy, READY_TIMEOUT_MS);
        pressBack();

        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_uninstall)).check(doesNotExist());
        onView(withId(R.id.setup_open)).check(doesNotExist());
        onView(withId(R.id.setup_diagnostics)).check(doesNotExist());

        onView(withId(R.id.setup_check)).perform(scrollTo(), click());

        waitForPresent(R.id.setup_status, COMMAND_TIMEOUT_MS);
        onView(withText(containsString("1.2.3"))).perform(scrollTo())
                .check(matches(isDisplayed()));
        onView(withId(R.id.setup_uninstall)).check(doesNotExist());
        onView(withId(R.id.setup_open)).check(doesNotExist());
    }

    @Test
    public void overviewChecksTheAgentInTheBackground() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        // The check starts with the page: the tile fills itself in and no
        // result screen takes over.
        waitForContentDescription(R.string.setup_status_installed, COMMAND_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_overview)));
        onView(withId(R.id.setup_status)).perform(scrollTo())
                .check(matches(isDisplayed()));
        onView(withId(R.id.setup_check_now)).check(doesNotExist());
        onView(withId(R.id.setup_install)).perform(scrollTo()).check(matches(
                allOf(isDisplayed(), withText("Reinstall Synthetic Minimal"))));
        // The compact tile keeps the version off the page while all is well.
        onView(withText(containsString("1.2.3"))).check(doesNotExist());
    }

    /**
     * A tap held while the startup check lands must still reach its action.
     *
     * <p>The check's state change rebuilds Overview, and a rebuild that replaced
     * the pressed button would leave the up with nothing to reach. The delayed
     * recipe keeps the check in flight long enough to hold the button across its
     * completion, which is the moment the lost tap used to disappear.
     */
    @Test
    public void aHeldInstallTapSurvivesTheStartupCheckLanding() {
        launchDuringCheck(SetupTestAgent.DELAYED);
        waitForEnabled(R.id.setup_install, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_install)).perform(scrollTo()).check(matches(
                allOf(isDisplayed(), withText("Install Synthetic Delayed"))));
        // The check has not landed yet, so the tile still reads Checking.
        onView(withContentDescription(R.string.setup_status_checking))
                .check(matches(anything()));

        pressAndHold(R.id.setup_install, 8_000L);

        waitForPresent(R.id.setup_consent_command, READY_TIMEOUT_MS);
    }

    @Test
    public void overviewNotInstalledStatusKeepsInstallPrimary() {
        launch(SetupTestAgent.LF_ONLY);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        waitForContentDescription(R.string.setup_status_not_installed, COMMAND_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_overview)));
        onView(withContentDescription(R.string.setup_status_not_installed))
                .perform(scrollTo())
                .check(matches(isDisplayed()));
        // A problem keeps its details on the tile for the setup hint.
        onView(withText(containsString("Package:"))).perform(scrollTo())
                .check(matches(isDisplayed()));
        onView(withId(R.id.setup_install)).perform(scrollTo()).check(matches(
                allOf(isDisplayed(), withText("Install Synthetic LF Only"))));
        onView(withId(R.id.setup_open)).check(doesNotExist());
        onView(withId(R.id.setup_check_now)).check(doesNotExist());
    }

    @Test
    public void overviewInstalledAgentShowsOpenPrimaryAndReinstall() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        waitForContentDescription(R.string.setup_status_installed, COMMAND_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_overview)));
        onView(withId(R.id.setup_preflight)).check(doesNotExist());

        waitForEnabled(R.id.setup_open, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_open)).perform(scrollTo()).check(matches(
                allOf(isDisplayed(), withText("Open Synthetic Full"))));
        onView(withId(R.id.setup_install)).perform(scrollTo()).check(matches(
                allOf(isDisplayed(), withText("Reinstall Synthetic Full"))));
        onView(withId(R.id.setup_check_now)).check(doesNotExist());
    }

    @Test
    public void statusTileOpensTheCheckCommandAndOutput() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        waitForContentDescription(R.string.setup_status_installed, COMMAND_TIMEOUT_MS);

        onView(withId(R.id.setup_status)).perform(scrollTo(), click());

        waitForPresent(R.id.setup_details_command, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_agent_status)));
        onView(withId(R.id.setup_details_command))
                .check(matches(hasTerminalText("SETUP_INSTALLED=true")));
        onView(withId(R.id.setup_details_copy))
                .check(matches(allOf(isDisplayed(), isEnabled())));
        onView(withId(R.id.setup_details_output)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_details_copy_output))
                .check(matches(allOf(isDisplayed(), isEnabled())));
        onView(withText(R.string.setup_details_nothing_to_fix))
                .perform(scrollTo()).check(matches(isDisplayed()));

        pressBack();
        waitForPresent(R.id.setup_status, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_overview)));
    }

    @Test
    public void readinessTileOpensItsChecksAndProbeExplanation() {
        // No command has run, so allow-external-apps is still unknown and the
        // page has to hand over the command that settles it.
        launchWithoutAutoCheck(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        onView(withId(R.id.setup_readiness)).perform(scrollTo(), click());

        waitForPresent(R.id.setup_page_title, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_preflight_title)));
        onView(withText(R.string.setup_details_probes_body))
                .perform(scrollTo()).check(matches(isDisplayed()));
        // allow-external-apps is unknowable before a command runs, so its fix
        // card hands over the command instead of claiming nothing to fix.
        onView(withId(R.id.setup_details_allow_external_command))
                .perform(scrollTo()).check(matches(isDisplayed()));
        onView(withId(R.id.setup_details_copy_allow_external))
                .perform(scrollTo()).check(matches(allOf(isDisplayed(), isEnabled())));
        onView(withId(R.id.setup_open_termux))
                .perform(scrollTo()).check(matches(isDisplayed()));
        onView(withText(R.string.setup_details_nothing_to_fix)).check(doesNotExist());
    }

    @Test
    public void successfulCheckShowsOneSummaryAndRevealsRawOutputOnDemand() {
        launch(SetupTestAgent.DETAILS);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());

        waitForPresent(R.id.setup_status, COMMAND_TIMEOUT_MS);
        onView(withText(R.string.setup_status_installed)).check(matches(isDisplayed()));
        onView(withText(containsString("1.2.3"))).perform(scrollTo())
                .check(matches(isDisplayed()));
        onView(withText(R.string.setup_success)).check(doesNotExist());
        onView(withId(R.id.setup_terminal)).check(matches(not(isDisplayed())));
        onView(withId(R.id.setup_copy)).check(matches(not(isDisplayed())));
        onView(withId(R.id.setup_raw_toggle)).perform(scrollTo())
                .check(matches(allOf(isDisplayed(),
                        withText(R.string.setup_show_raw_output))));

        onView(withId(R.id.setup_raw_toggle)).perform(click());
        onView(withId(R.id.setup_raw_toggle))
                .check(matches(withText(R.string.setup_hide_raw_output)));
        waitForTerminal(SetupTestAgent.DETAILS_LINE, COMMAND_TIMEOUT_MS);
        onView(withId(R.id.setup_terminal)).check(matches(allOf(
                isDisplayed(), hasTerminalText("SETUP_INSTALLED=true"))));

        onView(withId(R.id.setup_copy))
                .check(matches(allOf(isDisplayed(),
                        withContentDescription(R.string.setup_copy_output))))
                .perform(scrollTo(), click());
        String[] copied = new String[1];
        scenario.onActivity(activity -> copied[0] = clipboardText(activity));
        assertNotNull(copied[0]);
        assertTrue("the copy action must include the captured detail",
                copied[0].contains(SetupTestAgent.DETAILS_LINE));
        assertTrue("the copy action must include the logical status lines",
                copied[0].contains("SETUP_VERSION=1.2.3"));

        onView(withId(R.id.setup_raw_toggle)).perform(scrollTo(), click());
        onView(withId(R.id.setup_raw_toggle))
                .check(matches(withText(R.string.setup_show_raw_output)));
        onView(withId(R.id.setup_terminal)).check(matches(not(isDisplayed())));
    }

    @Test
    public void checkWithOnlyStatusLinesOmitsTheRawPane() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());

        waitForPresent(R.id.setup_status, COMMAND_TIMEOUT_MS);
        onView(withText(R.string.setup_status_installed)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_terminal)).check(doesNotExist());
        onView(withId(R.id.setup_copy)).check(doesNotExist());
        onView(withId(R.id.setup_raw_toggle)).check(doesNotExist());
    }

    @Test
    public void installResultKeepsItsOutputAndCopy() {
        launch(SetupTestAgent.MINIMAL);
        waitForEnabled(R.id.setup_install, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_install)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_consent_command, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_primary)).perform(click());

        waitForTerminal(SetupTestAgent.INSTALL_OUTPUT, COMMAND_TIMEOUT_MS);
        waitForPresent(R.id.setup_copy, READY_TIMEOUT_MS);
        onView(withText(R.string.setup_output)).check(matches(isDisplayed()));
        onView(withText(R.string.setup_success)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_terminal)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_raw_toggle)).check(doesNotExist());
        onView(withId(R.id.setup_copy))
                .check(matches(allOf(isDisplayed(),
                        withContentDescription(R.string.setup_copy_output))))
                .perform(scrollTo(), click());

        String[] copied = new String[1];
        scenario.onActivity(activity -> copied[0] = clipboardText(activity));
        assertNotNull(copied[0]);
        assertTrue("Copy must keep the install output",
                copied[0].contains(SetupTestAgent.INSTALL_OUTPUT));
    }

    @Test
    public void consentPreviewIsBoundedCopyableAndShowsTheChecksum() {
        launch(SetupTestAgent.MINIMAL);
        openConsent();

        onView(withId(R.id.setup_consent_command))
                .check(matches(withText(SetupTestAgent.INSTALL_COMMAND)));
        assertCommandBlockBounded();
        assertFixedActions(R.id.setup_primary, R.id.setup_secondary);
        onView(withId(R.id.setup_command_sha))
                .perform(scrollTo())
                .check(matches(allOf(isDisplayed(),
                        withText(SetupTestAgent.INSTALL_SHA256))));
        onView(withId(R.id.setup_command_copy))
                .perform(scrollTo())
                .check(matches(allOf(isDisplayed(),
                        withContentDescription(R.string.setup_command_copy))))
                .perform(click());

        scenario.onActivity(activity -> {
            assertEquals("the copy action changed the exact command",
                    SetupTestAgent.INSTALL_COMMAND, clipboardText(activity));
            TextView status = activity.findViewById(R.id.setup_command_copy_status);
            assertNotNull("the copy state is missing", status);
            assertEquals(View.VISIBLE, status.getVisibility());
            assertEquals(activity.getString(R.string.setup_command_copied_status),
                    status.getText().toString());
            TextView sha = activity.findViewById(R.id.setup_command_sha);
            assertNotNull("the SHA-256 line is missing", sha);
            assertTrue("the SHA-256 line must be selectable", sha.isTextSelectable());
        });
    }

    @Test
    public void consentSourcesOpenTheirRepositoryInABrowser() {
        launch(SetupTestAgent.MINIMAL);
        openConsent();

        Intents.init();
        try {
            intending(hasAction(Intent.ACTION_VIEW)).respondWith(
                    new Instrumentation.ActivityResult(Activity.RESULT_OK, null));
            for (String value : SetupTestAgent.SOURCES) {
                CommandText.Source source = CommandText.source(value);
                assertTrue("the fixture source has no URL: " + value, source.hasUrl());
                onView(withContentDescription(containsString(source.url())))
                        .perform(scrollTo(), click());
                intended(allOf(
                        hasAction(Intent.ACTION_VIEW),
                        hasData(Uri.parse(source.url()))));
            }
        } finally {
            Intents.release();
        }
    }

    @Test
    public void uninstallPreviewIsBoundedCopyableAndTracksTheSelectedCommand() {
        launch(SetupTestAgent.FULL);
        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_uninstall, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_uninstall)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_uninstall_options, READY_TIMEOUT_MS);
        waitFor(R.id.setup_consent_command, READY_TIMEOUT_MS,
                withText(SetupTestAgent.UNINSTALL_COMMAND));

        assertCommandBlockBounded();
        assertFixedActions(R.id.setup_primary, R.id.setup_secondary);
        onView(withId(R.id.setup_command_sha))
                .perform(scrollTo())
                .check(matches(withText(SetupTestAgent.UNINSTALL_SHA256)));
        onView(withId(R.id.setup_command_copy)).perform(scrollTo(), click());
        scenario.onActivity(activity -> assertEquals(SetupTestAgent.UNINSTALL_COMMAND,
                clipboardText(activity)));

        onView(withText("Remove everything")).perform(scrollTo(), click());
        waitFor(R.id.setup_consent_command, READY_TIMEOUT_MS,
                withText(SetupTestAgent.PURGE_COMMAND));
        onView(withId(R.id.setup_command_sha))
                .perform(scrollTo())
                .check(matches(withText(SetupTestAgent.PURGE_SHA256)));
        onView(withId(R.id.setup_command_copy)).perform(scrollTo(), click());
        scenario.onActivity(activity -> assertEquals(SetupTestAgent.PURGE_COMMAND,
                clipboardText(activity)));
    }

    @Test
    public void consentAndUninstallActionsStayFixedAtLargeFont() throws IOException {
        UiDevice device = UiDevice.getInstance(
                InstrumentationRegistry.getInstrumentation());
        try {
            setFontScale(device, "1.3");

            launch(SetupTestAgent.MINIMAL);
            openConsent();
            assertLargeFont();
            assertFixedActions(R.id.setup_primary, R.id.setup_secondary);

            scenario.close();
            scenario = null;

            launch(SetupTestAgent.FULL);
            navigateTo(R.id.setup_menu_setup);
            waitForEnabled(R.id.setup_uninstall, READY_TIMEOUT_MS);
            onView(withId(R.id.setup_uninstall)).perform(scrollTo(), click());
            waitForPresent(R.id.setup_uninstall_options, READY_TIMEOUT_MS);
            assertLargeFont();
            assertFixedActions(R.id.setup_primary, R.id.setup_secondary);
        } finally {
            if (scenario != null) {
                scenario.close();
                scenario = null;
            }
            setFontScale(device, "1.0");
        }
    }

    @Test
    public void lfOnlyCheckOutputRendersLeftAligned() {
        launch(SetupTestAgent.LF_ONLY);

        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());

        revealRawOutput();
        waitForTerminal(SetupTestAgent.LF_ONLY_FIRST_LINE, COMMAND_TIMEOUT_MS);
        onView(withId(R.id.setup_terminal))
                .check(matches(hasTerminalRow(SetupTestAgent.LF_ONLY_SECOND_LINE)));
    }

    @Test
    public void progressCheckReplaysTheStreamedPtyAsOneRow() {
        launch(SetupTestAgent.PROGRESS);

        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());

        revealRawOutput();
        waitForTerminal(SetupTestAgent.PROGRESS_FINAL, COMMAND_TIMEOUT_MS);

        int[] rows = new int[3];
        scenario.onActivity(activity -> {
            TerminalView view = activity.findViewById(R.id.setup_terminal);
            String screen = view == null ? "" : view.screenText();
            for (String row : screen.split("\n", -1)) {
                if (row.startsWith(SetupTestAgent.PROGRESS_FINAL)) {
                    rows[0]++;
                } else if (row.startsWith(SetupTestAgent.PROGRESS_PREFIX)) {
                    rows[1]++;
                }
                if (row.contains("50%")) {
                    rows[2]++;
                }
            }
        });
        assertEquals(1, rows[0]);
        assertEquals(0, rows[1]);
        assertEquals(0, rows[2]);
    }

    @Test
    public void diagnosticsRendersTheProgressCheckInTerminal() {
        launch(SetupTestAgent.PROGRESS);

        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());

        waitForPresent(R.id.setup_status, COMMAND_TIMEOUT_MS);
        pressBack();
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);

        navigateTo(R.id.setup_menu_tools);
        waitForEnabled(R.id.setup_diagnostics, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_diagnostics)).perform(scrollTo(), click());

        onView(withId(R.id.setup_diagnostics_terminal)).inRoot(isDialog())
                .check(matches(hasSingleTerminalRow(SetupTestAgent.PROGRESS_FINAL)));
        onView(withId(R.id.setup_diagnostics_terminal)).inRoot(isDialog())
                .check(matches(not(hasTerminalText("50%"))));
        onView(withText(R.string.setup_diagnostics_close)).inRoot(isDialog())
                .perform(click());
    }

    @Test
    public void diagnosticsCopyAndShareCarryTheCompleteReport() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_status, COMMAND_TIMEOUT_MS);
        pressBack();
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);

        navigateTo(R.id.setup_menu_tools);
        waitForEnabled(R.id.setup_diagnostics, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_diagnostics)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_diagnostics_copy, READY_TIMEOUT_MS);

        onView(withId(R.id.setup_diagnostics_copy)).inRoot(isDialog())
                .check(matches(allOf(isDisplayed(),
                        withContentDescription(R.string.setup_diagnostics_copy))))
                .perform(click());

        String[] values = new String[7];
        scenario.onActivity(activity -> {
            values[0] = clipboardText(activity);
            values[1] = activity.getString(R.string.setup_diagnostics_output);
            values[2] = activity.getString(R.string.setup_about_app_label) + ": ";
            values[3] = activity.getString(R.string.setup_about_framework_label) + ": ";
            values[4] = activity.getString(R.string.setup_about_recipe_label) + ": ";
            values[5] = activity.getString(R.string.setup_diagnostics_readiness);
            values[6] = activity.getString(R.string.setup_diagnostics_last);
        });
        assertNotNull("Copy diagnostics left the clipboard empty", values[0]);
        int outputAt = values[0].indexOf("\n\n" + values[1] + "\n");
        assertTrue("the copied report has no output section", outputAt > 0);
        String metadata = values[0].substring(0, outputAt);
        assertTrue("the copied report has no app label", metadata.contains(values[2]));
        assertTrue("the copied report has no framework version",
                metadata.contains(values[3]));
        assertTrue("the copied report has no recipe", metadata.contains(values[4]));
        assertTrue("the copied report has no readiness section",
                metadata.contains(values[5]));
        assertTrue("the copied report has no last-command section",
                metadata.contains(values[6]));
        assertTrue("the copied report has no parsed status",
                metadata.contains("Installed: Yes"));
        assertFalse("metadata still exposes raw status keys", metadata.contains("SETUP_"));
        assertTrue("the copied report has no command transcript",
                values[0].substring(outputAt).contains("SETUP_INSTALLED=true"));

        Intents.init();
        try {
            intending(hasAction(Intent.ACTION_CHOOSER)).respondWith(
                    new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null));
            onView(withId(R.id.setup_diagnostics_share)).inRoot(isDialog())
                    .check(matches(allOf(isDisplayed(),
                            withContentDescription(R.string.setup_diagnostics_share))))
                    .perform(click());
            intended(allOf(
                    hasAction(Intent.ACTION_CHOOSER),
                    hasExtra(Intent.EXTRA_INTENT, allOf(
                            hasAction(Intent.ACTION_SEND),
                            hasType("text/plain"),
                            hasExtra(Intent.EXTRA_TEXT, values[0])))));
        } finally {
            Intents.release();
        }
        onView(withId(R.id.setup_diagnostics_close)).inRoot(isDialog()).perform(click());
    }

    @Test
    public void diagnosticsDialogSizesToContentAndBoundsTheLongReport() {
        // Before a command runs there is no output, so the report is short.
        launchWithoutAutoCheck(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_tools);
        waitForEnabled(R.id.setup_diagnostics, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_diagnostics)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_diagnostics_copy, READY_TIMEOUT_MS);

        int[] cap = new int[1];
        scenario.onActivity(activity -> cap[0] = diagnosticsHeightCap(activity));
        assertDiagnosticsDialogHeight(cap[0], true);
        onView(withId(R.id.setup_diagnostics_close)).inRoot(isDialog()).perform(click());
        waitForGone(R.id.setup_diagnostics_copy, READY_TIMEOUT_MS);

        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_status, COMMAND_TIMEOUT_MS);
        pressBack();
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);

        navigateTo(R.id.setup_menu_tools);
        waitForEnabled(R.id.setup_diagnostics, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_diagnostics)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_diagnostics_terminal, READY_TIMEOUT_MS);

        assertDiagnosticsDialogHeight(cap[0], false);
        onView(withId(R.id.setup_diagnostics_details)).inRoot(isDialog())
                .check((view, noView) -> {
                    if (noView != null) {
                        throw noView;
                    }
                    assertTrue("a long report must scroll its metadata",
                            ((ScrollView) view).canScrollVertically(1));
                });
        int[] terminalMax = new int[1];
        scenario.onActivity(activity -> terminalMax[0] = SetupLayout.px(
                SetupLayout.DIAGNOSTICS_TERMINAL_MAX_HEIGHT_DP,
                activity.getResources().getDisplayMetrics().density));
        onView(withId(R.id.setup_diagnostics_terminal)).inRoot(isDialog())
                .check(matches(withHeightAtMost(terminalMax[0])));
    }

    @Test
    public void wideResultReplaysAtTheLiveGridWidth() throws IOException {
        UiDevice device = UiDevice.getInstance(
                InstrumentationRegistry.getInstrumentation());
        try {
            device.executeShellCommand("wm size 1600x2560");
            SystemClock.sleep(500L);
            launch(SetupTestAgent.GRID);

            waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
            navigateTo(R.id.setup_menu_setup);
            waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
            onView(withId(R.id.setup_check)).perform(scrollTo(), click());

            waitForTerminal(SetupTestAgent.GRID_LINE, COMMAND_TIMEOUT_MS);
            waitForTerminal("SETUP_RUNTIME=ready", COMMAND_TIMEOUT_MS);

            String[] running = new String[1];
            int[] runningWidth = new int[1];
            boolean[] stillRunning = new boolean[1];
            scenario.onActivity(activity -> {
                stillRunning[0] = activity.findViewById(R.id.setup_secondary) != null
                        && activity.findViewById(R.id.setup_primary) == null;
                TerminalView view = activity.findViewById(R.id.setup_terminal);
                if (view != null) {
                    runningWidth[0] = view.getWidth();
                    running[0] = view.screenText();
                }
            });
            assertTrue("the command finished before the running grid was captured",
                    stillRunning[0]);
            assertTrue("the run terminal was not laid out", runningWidth[0] > 0);

            revealRawOutput();
            waitForTerminal(SetupTestAgent.GRID_LINE, COMMAND_TIMEOUT_MS);

            String[] result = new String[1];
            int[] resultWidth = new int[1];
            scenario.onActivity(activity -> {
                TerminalView view = activity.findViewById(R.id.setup_terminal);
                resultWidth[0] = view.getWidth();
                result[0] = view.screenText();
                // The result pane is shorter than the live run pane, so the
                // cursor row legitimately differs; the text and grid width are
                // what prove the replay kept the live wrapping.
            });
            assertTrue("the result terminal was not laid out", resultWidth[0] > 0);
            assertEquals(runningWidth[0], resultWidth[0]);
            assertEquals(running[0], result[0]);
        } finally {
            device.executeShellCommand("wm size reset");
            SystemClock.sleep(500L);
        }
    }

    @Test
    public void resultTerminalDragScrollsHistoryWithoutMovingThePage() throws IOException {
        UiDevice device = UiDevice.getInstance(
                InstrumentationRegistry.getInstrumentation());
        try {
            // A shorter page leaves room for the result to scroll, so the drag
            // has a page offset that must survive.
            device.executeShellCommand("wm size 1080x1600");
            SystemClock.sleep(500L);
            launch(SetupTestAgent.HISTORY);

            waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
            navigateTo(R.id.setup_menu_setup);
            waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
            onView(withId(R.id.setup_check)).perform(scrollTo(), click());

            revealRawOutput();
            waitForTerminal(SetupTestAgent.HISTORY_LAST_LINE, COMMAND_TIMEOUT_MS);

            int[] before = new int[3];
            scenario.onActivity(activity -> {
                ScrollView page = activity.findViewById(R.id.setup_root);
                TerminalView terminal = activity.findViewById(R.id.setup_terminal);
                int maxScroll = Math.max(0,
                        page.getChildAt(0).getHeight() - page.getHeight());
                page.scrollTo(0, maxScroll);
                before[0] = maxScroll;
                before[1] = page.getScrollY();
                before[2] = terminal.scrollOffset();
            });
            assertTrue("the result page must scroll for the check to be meaningful",
                    before[0] > 0);
            assertTrue("the result page did not reach an offset", before[1] > 0);
            assertEquals("the result terminal must start at the bottom", 0, before[2]);
            onView(withId(R.id.setup_terminal)).check(matches(isDisplayed()));

            onView(withId(R.id.setup_terminal)).perform(swipeDown());

            int[] after = new int[2];
            long deadline = SystemClock.uptimeMillis() + 5_000L;
            do {
                scenario.onActivity(activity -> {
                    ScrollView page = activity.findViewById(R.id.setup_root);
                    TerminalView terminal = activity.findViewById(R.id.setup_terminal);
                    after[0] = page.getScrollY();
                    after[1] = terminal.scrollOffset();
                });
                if (after[1] > before[2]) {
                    break;
                }
                SystemClock.sleep(100L);
            } while (SystemClock.uptimeMillis() < deadline);

            assertTrue("a drag in the result terminal must scroll its history",
                    after[1] > before[2]);
            assertEquals("a terminal drag must not move the result page",
                    before[1], after[0]);
        } finally {
            device.executeShellCommand("wm size reset");
            SystemClock.sleep(500L);
        }
    }

    @Test
    public void fullRecipeExposesOpenUninstallAndDiagnosticsOnTheirPages() {
        launch(SetupTestAgent.FULL);

        // The startup check installs the synthetic agent, so Overview offers
        // Open and Reinstall; the other pages keep their own actions.
        onView(withId(R.id.setup_open)).perform(scrollTo())
                .check(matches(allOf(isDisplayed(), isEnabled())));
        onView(withId(R.id.setup_uninstall)).check(doesNotExist());
        onView(withId(R.id.setup_diagnostics)).check(doesNotExist());

        navigateTo(R.id.setup_menu_setup);
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_uninstall)).perform(scrollTo())
                .check(matches(allOf(isDisplayed(), isEnabled())));
        onView(withId(R.id.setup_open)).check(doesNotExist());
        onView(withId(R.id.setup_diagnostics)).check(doesNotExist());

        onView(withId(R.id.setup_check)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_status, COMMAND_TIMEOUT_MS);
        onView(withText(containsString("1.2.3"))).perform(scrollTo())
                .check(matches(isDisplayed()));

        pressBack();
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);

        navigateTo(R.id.setup_menu_tools);
        waitForEnabled(R.id.setup_diagnostics, READY_TIMEOUT_MS);
        onView(withText(R.string.setup_tools_explanation)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_diagnostics)).perform(scrollTo(), click());
        onView(withId(R.id.setup_diagnostics_terminal)).inRoot(isDialog())
                .check(matches(hasTerminalText("SETUP_INSTALLED=true")));
        onView(withText(R.string.setup_diagnostics_close)).inRoot(isDialog())
                .perform(click());

        navigateTo(R.id.setup_menu_overview);
        waitForEnabled(R.id.setup_open, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_open)).perform(scrollTo(), click());
        waitForTerminal(SetupTestAgent.OPEN_OUTPUT, COMMAND_TIMEOUT_MS);
        waitForPresent(R.id.setup_copy, READY_TIMEOUT_MS);
        pressBack();
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);

        waitForEnabled(R.id.setup_uninstall, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_uninstall)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_uninstall_options, READY_TIMEOUT_MS);
        onView(withText("Remove everything")).perform(scrollTo(), click());
        waitForText("--purge", READY_TIMEOUT_MS);
        onView(withId(R.id.setup_consent_command))
                .check(matches(withText(containsString("--purge"))));
        onView(withId(R.id.setup_secondary)).perform(click());

        waitForEnabled(R.id.setup_uninstall, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_uninstall)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_uninstall_options, READY_TIMEOUT_MS);
        onView(withText("Uninstall Synthetic Full")).perform(scrollTo(), click());
        waitForText("synthetic uninstall", READY_TIMEOUT_MS);
        waitForEnabled(R.id.setup_primary, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_primary)).perform(click());

        waitForTerminal(SetupTestAgent.UNINSTALL_OUTPUT, COMMAND_TIMEOUT_MS);
        waitForPresent(R.id.setup_copy, READY_TIMEOUT_MS);
        pressBack();
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
    }

    @Test
    public void destructiveUninstallConfirmsBeforeSendingAndDismissalStaysOnThePage() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_uninstall, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_uninstall)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_uninstall_options, READY_TIMEOUT_MS);

        // Keep my settings is the default, so the CTA keeps its normal label.
        onView(withId(R.id.setup_primary))
                .check(matches(withText(R.string.setup_uninstall_confirm)));

        onView(withText("Remove everything")).perform(scrollTo(), click());
        waitForText("--purge", READY_TIMEOUT_MS);
        onView(withId(R.id.setup_primary))
                .check(matches(withText("Remove everything")));

        onView(withText("Uninstall Synthetic Full")).perform(scrollTo(), click());
        onView(withId(R.id.setup_primary))
                .check(matches(withText(R.string.setup_uninstall_confirm)));
        onView(withText("Remove everything")).perform(scrollTo(), click());
        waitForText("--purge", READY_TIMEOUT_MS);
        onView(withId(R.id.setup_primary))
                .check(matches(withText("Remove everything")));

        onView(withId(R.id.setup_primary)).perform(click());
        onView(withText("Remove everything?")).inRoot(isDialog())
                .check(matches(isDisplayed()));
        onView(withText(containsString("~/.config/synthetic"))).inRoot(isDialog())
                .check(matches(isDisplayed()));
        onView(withText(containsString("~/.local/share/synthetic"))).inRoot(isDialog())
                .check(matches(isDisplayed()));
        onView(withText(R.string.setup_cancel)).inRoot(isDialog()).perform(click());
        onView(withText("Remove everything?")).check(doesNotExist());
        onView(withId(R.id.setup_uninstall_options)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_terminal)).check(doesNotExist());

        onView(withId(R.id.setup_primary)).perform(click());
        onView(withText("Remove everything?")).inRoot(isDialog())
                .check(matches(isDisplayed()));
        pressBack();
        onView(withText("Remove everything?")).check(doesNotExist());
        onView(withId(R.id.setup_uninstall_options)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_terminal)).check(doesNotExist());

        onView(withId(R.id.setup_primary)).perform(click());
        onView(withText("Remove everything")).inRoot(isDialog()).perform(click());
        waitForTerminal(SetupTestAgent.PURGE_OUTPUT, COMMAND_TIMEOUT_MS);
    }

    @Test
    public void missingPermissionActionsLiveInTheFixTermuxGroup() {
        launch(SetupTestAgent.MINIMAL, SetupTestActivity.PROBES_MISSING_PERMISSION);

        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        onView(withContentDescription(R.string.setup_state_attention))
                .check(matches(isDisplayed()));
        onView(withId(R.id.setup_install)).check(matches(not(isEnabled())));
        onView(withId(R.id.setup_check_now)).check(matches(not(isEnabled())));
        navigateTo(R.id.setup_menu_setup);

        waitForPresent(R.id.setup_grant, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_fix_termux_title)).perform(scrollTo())
                .check(matches(allOf(isDisplayed(),
                        withText(R.string.setup_fix_termux_title))));
        onView(withId(R.id.setup_grant)).perform(scrollTo())
                .check(matches(allOf(isDisplayed(), withText(R.string.setup_grant),
                        not(isDescendantOfA(withId(R.id.setup_preflight))))));
        onView(withId(R.id.setup_open_settings)).perform(scrollTo())
                .check(matches(allOf(isDisplayed(),
                        not(isDescendantOfA(withId(R.id.setup_preflight))))));
    }

    @Test
    public void menuOpensAndClosesOnBack() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        openMenu();
        onView(withId(R.id.setup_menu_overview)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_menu_setup)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_menu_tools)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_menu_about)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_menu_footer)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_menu_app_actions)).check(doesNotExist());
        onView(withId(R.id.setup_menu_scrim)).check(matches(isDisplayed()));

        pressBack();
        waitForGone(R.id.setup_menu_overview, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_overview)));
    }

    @Test
    public void menuIsAnAnchoredRoundedOverlayBelowTheAppBar() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        openMenu();
        waitForPresent(R.id.setup_menu_footer, READY_TIMEOUT_MS);

        int[] geometry = new int[9];
        float[] cornerRadius = new float[1];
        scenario.onActivity(activity -> {
            View drawer = activity.findViewById(R.id.setup_menu_drawer);
            View scrim = activity.findViewById(R.id.setup_menu_scrim);
            View button = activity.findViewById(R.id.setup_menu);
            View decor = activity.getWindow().getDecorView();
            int[] drawerLocation = new int[2];
            int[] buttonLocation = new int[2];
            drawer.getLocationInWindow(drawerLocation);
            button.getLocationInWindow(buttonLocation);
            geometry[0] = drawerLocation[1];
            geometry[1] = buttonLocation[1] + button.getHeight();
            geometry[2] = drawer.getWidth();
            geometry[3] = SetupLayout.menuWidthPx(
                    decor.getWidth(),
                    activity.getResources().getConfiguration().smallestScreenWidthDp,
                    activity.getResources().getDisplayMetrics().density);
            geometry[4] = decor.getWidth();
            geometry[5] = Math.round(drawer.getElevation());
            geometry[6] = scrim.getWidth();
            geometry[7] = drawer.getRootView() == decor ? 1 : 0;
            geometry[8] = drawer.getHeight();
            cornerRadius[0] = ((GradientDrawable) drawer.getBackground())
                    .getCornerRadius();
        });

        assertTrue("the drawer must start below the hamburger bar",
                geometry[0] >= geometry[1]);
        assertEquals("the drawer must use the phone/tablet width decision",
                geometry[3], geometry[2]);
        assertTrue("the drawer must leave a scrim margin",
                geometry[2] < geometry[4]);
        assertTrue("the drawer must be elevated", geometry[5] > 0);
        assertEquals("the scrim must cover the window", geometry[4], geometry[6]);
        assertEquals("the overlay must live in the activity window", 1, geometry[7]);
        assertTrue("the drawer must have content", geometry[8] > 0);
        assertTrue("the drawer must have rounded corners", cornerRadius[0] > 0f);
    }

    @Test
    public void menuClosesWhenTheScrimIsTapped() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        openMenu();
        waitForPresent(R.id.setup_menu_footer, READY_TIMEOUT_MS);

        UiDevice device = UiDevice.getInstance(
                InstrumentationRegistry.getInstrumentation());
        int[] outside = new int[2];
        scenario.onActivity(activity -> {
            View drawer = activity.findViewById(R.id.setup_menu_drawer);
            int[] location = new int[2];
            drawer.getLocationOnScreen(location);
            int drawerRight = location[0] + drawer.getWidth();
            outside[0] = (drawerRight + device.getDisplayWidth()) / 2;
            outside[1] = location[1] + drawer.getHeight() / 2;
        });
        device.click(outside[0], outside[1]);

        waitForGone(R.id.setup_menu_drawer, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_menu_scrim)).check(doesNotExist());
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_overview)));
    }

    @Test
    public void menuSurfaceAbsorbsTapsOutsideItsRows() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        openMenu();
        waitForPresent(R.id.setup_menu_heading, READY_TIMEOUT_MS);

        onView(inMenu(withId(R.id.setup_menu_heading))).perform(click());

        onView(withId(R.id.setup_menu_drawer)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_menu_heading)).check(matches(isDisplayed()));
    }

    @Test
    public void menuMarksTheCurrentPageAndKeepsTheTalkBackOrder() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
        openMenu();
        waitForPresent(R.id.setup_menu_footer, READY_TIMEOUT_MS);

        String[] expected = new String[2];
        int[] rowIds = new int[1];
        scenario.onActivity(activity -> {
            expected[0] = activity.getString(R.string.setup_menu_current_label,
                    activity.getString(R.string.setup_page_setup));
            expected[1] = activity.getString(R.string.setup_menu_current,
                    activity.getString(R.string.setup_page_setup));
            LinearLayout content = activity.findViewById(R.id.setup_menu_content);
            rowIds[0] = content.getChildCount();
        });

        onView(inMenu(withId(R.id.setup_menu_setup)))
                .check(matches(allOf(isDisplayed(), withText(expected[0]),
                        withContentDescription(expected[1]))));
        onView(inMenu(withId(R.id.setup_menu_overview)))
                .check(matches(withText(R.string.setup_page_overview)));
        assertEquals("the menu must not gain or lose a row", 8, rowIds[0]);

        int[] ids = new int[rowIds[0]];
        scenario.onActivity(activity -> {
            LinearLayout content = activity.findViewById(R.id.setup_menu_content);
            for (int i = 0; i < content.getChildCount(); i++) {
                ids[i] = content.getChildAt(i).getId();
            }
        });
        assertArrayEquals(
                "the TalkBack order must stay heading, destinations, footer",
                new int[] {
                        R.id.setup_menu_heading,
                        R.id.setup_menu_overview,
                        R.id.setup_menu_setup,
                        R.id.setup_menu_status,
                        R.id.setup_menu_tools,
                        R.id.setup_menu_help,
                        R.id.setup_menu_about,
                        R.id.setup_menu_footer,
                },
                ids);
    }

    @Test
    public void setupStatusPageListsThePipelineSteps() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_status);
        waitForPresent(R.id.setup_pipeline_steps, READY_TIMEOUT_MS);

        onView(withId(R.id.setup_pipeline_summary)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_pipeline_steps)).perform(scrollTo())
                .check(matches(isDisplayed()));

        int[] rows = new int[1];
        scenario.onActivity(activity -> {
            LinearLayout steps = activity.findViewById(R.id.setup_pipeline_steps);
            int count = 0;
            for (int i = 0; i < steps.getChildCount(); i++) {
                if (steps.getChildAt(i).getId() == R.id.setup_pipeline_step) {
                    count++;
                }
            }
            rows[0] = count;
        });
        assertEquals("the pipeline must list all five steps", 5, rows[0]);
    }

    @Test
    public void hostActionsAppearOnOverviewInDeclaredOrder() {
        launch(SetupTestAgent.MINIMAL, null, SetupTestActivity.HOST_ACTIONS_SINGLE);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        onView(withText(SetupTestActivity.HOST_ACTION_LABEL)).perform(scrollTo())
                .check(matches(allOf(isDisplayed(), withContentDescription(
                        SetupTestActivity.HOST_ACTION_DESCRIPTION))));
        onView(withText(SetupTestActivity.HOST_ACTION_SECONDARY_LABEL)).perform(scrollTo())
                .check(matches(isDisplayed()));

        String[] labels = new String[2];
        int[] children = new int[1];
        scenario.onActivity(activity -> {
            LinearLayout actions = activity.findViewById(R.id.setup_host_actions);
            children[0] = actions.getChildCount();
            labels[0] = ((TextView) actions.getChildAt(0)).getText().toString();
            labels[1] = ((TextView) actions.getChildAt(1)).getText().toString();
        });
        assertEquals(2, children[0]);
        assertEquals(SetupTestActivity.HOST_ACTION_LABEL, labels[0]);
        assertEquals(SetupTestActivity.HOST_ACTION_SECONDARY_LABEL, labels[1]);
    }

    @Test
    public void gatedHostActionEnablesAfterInstalledCheck() {
        launch(SetupTestAgent.FULL, null, SetupTestActivity.HOST_ACTIONS_GATED);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        // The startup check installs the synthetic agent; the gated host action
        // follows the status without a manual check.
        waitForContentDescription(R.string.setup_status_installed, COMMAND_TIMEOUT_MS);
        onView(withText(SetupTestActivity.HOST_ACTION_GATED_LABEL))
                .perform(scrollTo())
                .check(matches(allOf(isDisplayed(), isEnabled())));
        onView(withText(SetupTestActivity.HOST_ACTION_GATED_LABEL))
                .perform(scrollTo(), click());

        int[] runs = new int[1];
        scenario.onActivity(activity -> runs[0] = activity.hostActionRuns(
                SetupTestActivity.HOST_ACTION_GATED_ID));
        assertEquals(1, runs[0]);
    }

    @Test
    public void hostActionTapOnOverviewRunsOnceOnMainThread() {
        launch(SetupTestAgent.MINIMAL, null, SetupTestActivity.HOST_ACTIONS_SINGLE);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        onView(withText(SetupTestActivity.HOST_ACTION_LABEL))
                .perform(scrollTo(), click());

        int[] runs = new int[3];
        scenario.onActivity(activity -> {
            runs[0] = activity.hostActionRuns(SetupTestActivity.HOST_ACTION_ID);
            runs[1] = activity.hostActionRuns(SetupTestActivity.HOST_ACTION_SECONDARY_ID);
            runs[2] = activity.hostActionRanOffMainThread() ? 1 : 0;
        });
        assertEquals(1, runs[0]);
        assertEquals(0, runs[1]);
        assertEquals(0, runs[2]);
    }

    @Test
    public void hostActionsAppearInMenuUnderAppActionsAndRunOnce() {
        launch(SetupTestAgent.MINIMAL, null, SetupTestActivity.HOST_ACTIONS_SINGLE);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        openMenu();
        waitForPresent(R.id.setup_menu_app_actions, READY_TIMEOUT_MS);

        onView(inMenu(withId(R.id.setup_menu_app_actions)))
                .check(matches(allOf(isDisplayed(),
                        withText(R.string.setup_menu_app_actions))));
        onView(inMenu(withText(SetupTestActivity.HOST_ACTION_LABEL)))
                .check(matches(withContentDescription(
                        SetupTestActivity.HOST_ACTION_DESCRIPTION)));
        onView(inMenu(withText(SetupTestActivity.HOST_ACTION_LABEL)))
                .perform(click());
        waitForGone(R.id.setup_menu_app_actions, READY_TIMEOUT_MS);

        int[] runs = new int[3];
        scenario.onActivity(activity -> {
            runs[0] = activity.hostActionRuns(SetupTestActivity.HOST_ACTION_ID);
            runs[1] = activity.hostActionRuns(SetupTestActivity.HOST_ACTION_SECONDARY_ID);
            runs[2] = activity.hostActionRanOffMainThread() ? 1 : 0;
        });
        assertEquals(1, runs[0]);
        assertEquals(0, runs[1]);
        assertEquals(0, runs[2]);
    }

    @Test
    public void hostActionsAreAbsentFromSetupToolsHelpAndAbout() {
        launch(SetupTestAgent.FULL, null, SetupTestActivity.HOST_ACTIONS_SINGLE);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        onView(withText(SetupTestActivity.HOST_ACTION_LABEL)).perform(scrollTo())
                .check(matches(isDisplayed()));

        navigateTo(R.id.setup_menu_setup);
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
        onView(withText(SetupTestActivity.HOST_ACTION_LABEL)).check(doesNotExist());
        onView(withText(SetupTestActivity.HOST_ACTION_SECONDARY_LABEL))
                .check(doesNotExist());

        navigateTo(R.id.setup_menu_tools);
        waitForPresent(R.id.setup_diagnostics, READY_TIMEOUT_MS);
        onView(withText(SetupTestActivity.HOST_ACTION_LABEL)).check(doesNotExist());

        navigateTo(R.id.setup_menu_help);
        waitForPresent(R.id.setup_help_group_before, READY_TIMEOUT_MS);
        onView(withText(SetupTestActivity.HOST_ACTION_LABEL)).check(doesNotExist());

        navigateTo(R.id.setup_menu_about);
        waitForPresent(R.id.setup_about_app, READY_TIMEOUT_MS);
        onView(withText(SetupTestActivity.HOST_ACTION_LABEL)).check(doesNotExist());
    }

    @Test
    public void duplicateHostActionIdsKeepTheFirstAction() {
        launch(SetupTestAgent.MINIMAL, null, SetupTestActivity.HOST_ACTIONS_DUPLICATE);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        onView(withText(SetupTestActivity.HOST_ACTION_FIRST_LABEL)).perform(scrollTo())
                .check(matches(isDisplayed()));
        onView(withText(SetupTestActivity.HOST_ACTION_SECOND_LABEL))
                .check(doesNotExist());
        onView(withText(SetupTestActivity.HOST_ACTION_FIRST_LABEL))
                .perform(scrollTo(), click());

        openMenu();
        waitForPresent(R.id.setup_menu_app_actions, READY_TIMEOUT_MS);
        onView(inMenu(withText(SetupTestActivity.HOST_ACTION_FIRST_LABEL)))
                .check(matches(isDisplayed()));
        onView(inMenu(withText(SetupTestActivity.HOST_ACTION_SECOND_LABEL)))
                .check(doesNotExist());

        int[] runs = new int[2];
        scenario.onActivity(activity -> {
            runs[0] = activity.hostActionRuns(SetupTestActivity.HOST_ACTION_FIRST_RUN);
            runs[1] = activity.hostActionRuns(SetupTestActivity.HOST_ACTION_SECOND_RUN);
        });
        assertEquals(1, runs[0]);
        assertEquals(0, runs[1]);
    }

    @Test
    public void nullHostActionListIsTreatedAsEmpty() {
        launch(SetupTestAgent.MINIMAL, null, SetupTestActivity.HOST_ACTIONS_NULL_LIST);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        onView(withText(SetupTestActivity.HOST_ACTION_LABEL)).check(doesNotExist());
        openMenu();
        waitForPresent(R.id.setup_menu_about, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_menu_app_actions)).check(doesNotExist());
        onView(withId(R.id.setup_menu_about)).check(matches(isDisplayed()));
    }

    @Test
    public void nullHostActionEntriesAreSkipped() {
        launch(SetupTestAgent.MINIMAL, null, SetupTestActivity.HOST_ACTIONS_NULL_ENTRIES);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        onView(withText(SetupTestActivity.HOST_ACTION_NULL_ENTRY_LABEL))
                .perform(scrollTo(), click());

        int[] runs = new int[1];
        scenario.onActivity(activity -> runs[0] = activity.hostActionRuns(
                SetupTestActivity.HOST_ACTION_NULL_ENTRY_ID));
        assertEquals(1, runs[0]);

        openMenu();
        waitForPresent(R.id.setup_menu_app_actions, READY_TIMEOUT_MS);
        onView(inMenu(withText(SetupTestActivity.HOST_ACTION_NULL_ENTRY_LABEL)))
                .check(matches(isDisplayed()));
    }

    @Test
    public void menuShowsEachDestinationAndOnlyTheSelectedPage() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        navigateTo(R.id.setup_menu_setup);
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_setup)));
        onView(withId(R.id.setup_nav_setup)).check(doesNotExist());

        navigateTo(R.id.setup_menu_tools);
        waitForPresent(R.id.setup_diagnostics, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_tools)));
        onView(withText(R.string.setup_tools_explanation)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_preflight)).check(doesNotExist());

        navigateTo(R.id.setup_menu_overview);
        waitForPresent(R.id.setup_readiness, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_overview)));
        onView(withId(R.id.setup_nav_setup)).perform(scrollTo())
                .check(matches(isDisplayed()));
        onView(withId(R.id.setup_preflight)).check(doesNotExist());
    }

    @Test
    public void backFromSetupReturnsToOverview() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);

        scenario.onActivity(activity -> activity.onBackPressed());

        waitForPresent(R.id.setup_nav_setup, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_overview)));
        onView(withId(R.id.setup_preflight)).check(doesNotExist());
    }

    @Test
    public void backFromConsentReturnsToTheOpeningPageWithoutSending() {
        launch(SetupTestAgent.FULL);
        waitForEnabled(R.id.setup_install, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_install)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_consent_command, READY_TIMEOUT_MS);

        pressBack();

        waitForPresent(R.id.setup_nav_setup, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_overview)));
        onView(withId(R.id.setup_consent_command)).check(doesNotExist());
        // The startup status check is the only command sent.
        assertSentCommands(1);

        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_install, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_install)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_consent_command, READY_TIMEOUT_MS);

        pressBack();

        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_setup)));
        onView(withId(R.id.setup_consent_command)).check(doesNotExist());
        assertSentCommands(1);
    }

    @Test
    public void backFromUninstallReturnsToSetupWithoutSending() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForPresent(R.id.setup_uninstall, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_uninstall)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_uninstall_options, READY_TIMEOUT_MS);

        pressBack();

        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_setup)));
        onView(withId(R.id.setup_uninstall_options)).check(doesNotExist());
        assertSentCommands(1);
    }

    @Test
    public void backWhileRunningStaysThenStopsListening() {
        launchDuringCheck(SetupTestAgent.SLOW);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());
        waitForTerminal("SETUP_RUNTIME=ready", COMMAND_TIMEOUT_MS);

        pressBack();
        onView(withText(R.string.setup_stop_listening_title)).inRoot(isDialog())
                .check(matches(isDisplayed()));
        onView(withText(R.string.setup_stop_listening_stay)).inRoot(isDialog())
                .perform(click());

        onView(withId(R.id.setup_secondary)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_terminal)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_copy)).check(doesNotExist());
        // The startup check's handle was closed when the slow check took over.
        assertClosedHandles(1);

        onView(withId(R.id.setup_secondary)).perform(click());
        onView(withText(R.string.setup_stop_listening_title)).inRoot(isDialog())
                .check(matches(isDisplayed()));
        onView(withText(R.string.setup_stop_listening_stay)).inRoot(isDialog())
                .perform(click());
        onView(withId(R.id.setup_terminal)).check(matches(isDisplayed()));
        assertClosedHandles(1);

        pressBack();
        onView(withText(R.string.setup_stop_listening)).inRoot(isDialog())
                .perform(click());

        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
        onView(withText(containsString("may still be running"))).perform(scrollTo())
                .check(matches(isDisplayed()));
        onView(withId(R.id.setup_terminal)).check(doesNotExist());
        // The startup check, then the check this test started.
        assertSentCommands(2);
        assertClosedHandles(2);
    }

    @Test
    public void setupScrollSurvivesCheckAndBack() throws IOException {
        UiDevice device = UiDevice.getInstance(
                InstrumentationRegistry.getInstrumentation());
        try {
            device.executeShellCommand("wm size 1080x1600");
            SystemClock.sleep(500L);
            launch(SetupTestAgent.FULL);
            waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
            navigateTo(R.id.setup_menu_setup);
            waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);

            // Reach the bottom first so the status card cannot already be
            // visible without a real scroll on a tall emulator.
            onView(withId(R.id.setup_refresh)).perform(scrollTo());
            int before = scrollHomeToViewTop(R.id.setup_status);
            assertTrue("the Setup page must be scrollable for this check", before > 0);
            onView(withId(R.id.setup_status)).check(matches(isDisplayed()));

            scenario.onActivity(activity ->
                    activity.findViewById(R.id.setup_check).performClick());
            waitForPresent(R.id.setup_status, COMMAND_TIMEOUT_MS);
            pressBack();
            waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);

            waitForHomeScrollY(before, READY_TIMEOUT_MS);
            onView(withId(R.id.setup_status)).check(matches(isDisplayed()));
            onView(withText(containsString("1.2.3"))).check(matches(isDisplayed()));
        } finally {
            device.executeShellCommand("wm size reset");
            SystemClock.sleep(500L);
        }
    }

    @Test
    public void destinationSwitchKeepsEachPageScroll() throws IOException {
        UiDevice device = UiDevice.getInstance(
                InstrumentationRegistry.getInstrumentation());
        try {
            device.executeShellCommand("wm size 1080x1600");
            SystemClock.sleep(500L);
            launch(SetupTestAgent.FULL);
            waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
            navigateTo(R.id.setup_menu_setup);
            waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);

            int[] setupOffset = new int[1];
            scenario.onActivity(activity -> {
                ScrollView scroll = activity.findViewById(R.id.setup_scroll);
                int max = Math.max(0,
                        scroll.getChildAt(0).getHeight() - scroll.getHeight());
                scroll.scrollTo(0, max);
                setupOffset[0] = max;
            });
            assertTrue("the Setup page must be scrollable for this check",
                    setupOffset[0] > 0);

            navigateTo(R.id.setup_menu_overview);
            waitForPresent(R.id.setup_readiness, READY_TIMEOUT_MS);
            assertEquals("Overview opens at the top", 0, homeScrollY());

            navigateTo(R.id.setup_menu_help);
            waitForPresent(R.id.setup_help_group_before, READY_TIMEOUT_MS);
            assertEquals("an unvisited page opens at the top", 0, homeScrollY());

            navigateTo(R.id.setup_menu_setup);
            waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
            waitForHomeScrollY(setupOffset[0], READY_TIMEOUT_MS);
        } finally {
            device.executeShellCommand("wm size reset");
            SystemClock.sleep(500L);
        }
    }

    @Test
    public void backFromOverviewFinishesActivity() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        scenario.onActivity(activity -> activity.onBackPressed());

        long deadline = SystemClock.uptimeMillis() + READY_TIMEOUT_MS;
        Lifecycle.State state = scenario.getState();
        while (state != Lifecycle.State.DESTROYED
                && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(100L);
            state = scenario.getState();
        }
        assertEquals(Lifecycle.State.DESTROYED, state);
    }

    @Test
    public void rotationRetainsSelectedDestination() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_tools);
        waitForPresent(R.id.setup_diagnostics, READY_TIMEOUT_MS);

        scenario.recreate();

        waitForPresent(R.id.setup_diagnostics, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_tools)));
        onView(withId(R.id.setup_menu)).check(matches(isDisplayed()));
    }

    @Test
    public void menuFooterMatchesPackageManagerAndOpensAbout() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        String[] expected = new String[1];
        scenario.onActivity(activity -> expected[0] = expectedMenuVersion(activity));

        openMenu();
        onView(withId(R.id.setup_menu_footer)).check(matches(allOf(
                isDisplayed(), withContentDescription(expected[0]))));
        onView(withId(R.id.setup_menu_footer)).perform(click());

        waitForPresent(R.id.setup_about_app, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_about)));
        onView(withId(R.id.setup_preflight)).check(doesNotExist());

        scenario.onActivity(activity -> activity.onBackPressed());
        waitForPresent(R.id.setup_nav_setup, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_overview)));
    }

    @Test
    public void aboutShowsAppFrameworkRecipeAndLicense() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_about);
        waitForPresent(R.id.setup_about_app, READY_TIMEOUT_MS);

        String[] expected = new String[4];
        scenario.onActivity(activity -> {
            PackageInfo info = packageInfo(activity);
            expected[0] = appLabel(activity);
            expected[1] = activity.getPackageName();
            expected[2] = SetupVersionText.appVersionWithBuild(
                    info == null ? null : info.versionName, versionCode(info));
            expected[3] = SetupVersionText.frameworkVersion(
                    activity.getString(R.string.setup_framework_version));
        });

        onView(withId(R.id.setup_about_app)).perform(scrollTo()).check(matches(
                allOf(withText(expected[0]), isDisplayed())));
        onView(withId(R.id.setup_about_package)).perform(scrollTo()).check(matches(
                allOf(withText(expected[1]), isDisplayed())));
        onView(withId(R.id.setup_about_version)).perform(scrollTo()).check(matches(
                allOf(withText(expected[2]), isDisplayed())));
        onView(withId(R.id.setup_about_framework)).perform(scrollTo()).check(matches(
                allOf(withText(expected[3]), isDisplayed())));
        onView(withId(R.id.setup_about_recipe)).perform(scrollTo()).check(matches(
                allOf(withText(SetupTestAgent.of(recipe).displayName()), isDisplayed())));
        onView(withText(containsString("synthetic-minimal"))).check(doesNotExist());
        onView(withId(R.id.setup_about_capabilities)).perform(scrollTo()).check(matches(
                allOf(withText(R.string.setup_about_capabilities_none), isDisplayed())));
        onView(withId(R.id.setup_about_license)).perform(scrollTo()).check(matches(
                allOf(withText(SetupVersionText.LICENSE), isDisplayed())));
        onView(withId(R.id.setup_about_source)).perform(scrollTo()).check(matches(
                allOf(withText(R.string.setup_about_source_link), isDisplayed())));
        onView(withId(R.id.setup_about_source_url)).perform(scrollTo()).check(matches(
                allOf(withText(SetupVersionText.SOURCE_URL), isDisplayed())));
    }

    @Test
    public void aboutHasOneRecipeHeadingAndCopyBesideTheAppVersion() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_about);
        waitForPresent(R.id.setup_about_recipe, READY_TIMEOUT_MS);

        String[] recipeHeading = new String[1];
        int[] headings = new int[1];
        scenario.onActivity(activity -> {
            recipeHeading[0] = activity.getString(R.string.setup_about_recipe_section);
            headings[0] = countShownText(activity.findViewById(R.id.setup_content),
                    recipeHeading[0]);
        });
        assertEquals("the Recipe section heading must not be repeated", 1, headings[0]);

        onView(withId(R.id.setup_about_copy)).perform(scrollTo()).check(matches(allOf(
                isDisplayed(),
                withContentDescription(R.string.setup_about_copy),
                isDescendantOfA(withId(R.id.setup_about_version_block)))));
    }

    @Test
    public void aboutSourceLinkOpensTheRepositoryInABrowser() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_about);
        waitForPresent(R.id.setup_about_source, READY_TIMEOUT_MS);

        onView(withId(R.id.setup_about_source)).perform(scrollTo()).check(matches(
                allOf(withText(R.string.setup_about_source_link),
                        withContentDescription(R.string.setup_about_source_description),
                        isDisplayed())));
        onView(withId(R.id.setup_about_source_url)).perform(scrollTo()).check(matches(
                allOf(withText(SetupVersionText.SOURCE_URL), isDisplayed())));

        Intents.init();
        try {
            intending(hasAction(Intent.ACTION_VIEW)).respondWith(
                    new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null));
            onView(withId(R.id.setup_about_source)).perform(scrollTo(), click());
            intended(allOf(
                    hasAction(Intent.ACTION_VIEW),
                    hasData(Uri.parse(SetupVersionText.SOURCE_URL))));
        } finally {
            Intents.release();
        }
    }

    @Test
    public void aboutShowsCapabilitiesInHumanReadableForm() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_about);
        waitForPresent(R.id.setup_about_capabilities, READY_TIMEOUT_MS);

        onView(withId(R.id.setup_about_capabilities)).perform(scrollTo()).check(matches(
                allOf(withText("Open agent, Data purge, Diagnostics"), isDisplayed())));
    }

    @Test
    public void aboutCopyPutsSupportBlockOnClipboard() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_about);
        waitForPresent(R.id.setup_about_copy, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_about_copy)).perform(scrollTo()).check(matches(allOf(
                isDisplayed(),
                withContentDescription(R.string.setup_about_copy),
                isDescendantOfA(withId(R.id.setup_about_version_block)))));

        String[] expected = new String[1];
        scenario.onActivity(activity -> expected[0] = expectedSupportBlock(activity));

        onView(withId(R.id.setup_about_copy)).perform(scrollTo(), click());

        String[] actual = new String[1];
        scenario.onActivity(activity -> {
            ClipboardManager clipboard =
                    (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
            actual[0] = clip == null || clip.getItemCount() == 0
                    ? null : clip.getItemAt(0).coerceToText(activity).toString();
        });
        assertEquals(expected[0], actual[0]);
    }

    @Test
    public void aboutSurvivesRotation() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_about);
        waitForPresent(R.id.setup_about_app, READY_TIMEOUT_MS);

        scenario.recreate();

        waitForPresent(R.id.setup_about_app, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_about)));
    }

    @Test
    public void toolsHiddenWhenRecipeHasNoDiagnostics() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        openMenu();

        onView(withId(R.id.setup_menu_tools)).check(doesNotExist());
        onView(withId(R.id.setup_menu_setup)).check(matches(isDisplayed()));
    }

    @Test
    public void flowResultReturnsToSetup() {
        launch(SetupTestAgent.MINIMAL);
        waitForEnabled(R.id.setup_install, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_install)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_consent_command, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_primary)).perform(click());

        waitForTerminal(SetupTestAgent.INSTALL_OUTPUT, COMMAND_TIMEOUT_MS);
        waitForPresent(R.id.setup_copy, READY_TIMEOUT_MS);
        pressBack();

        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_setup)));
        onView(withId(R.id.setup_refresh)).check(matches(isDisplayed()));
        onView(withId(R.id.setup_nav_setup)).check(doesNotExist());
    }

    @Test
    public void checkFromSetupReturnsToSetupWithRefreshedStatus() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);

        onView(withId(R.id.setup_check)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_status, COMMAND_TIMEOUT_MS);
        pressBack();

        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_setup)));
        onView(withId(R.id.setup_nav_setup)).check(doesNotExist());
        onView(withId(R.id.setup_status)).check(matches(isDisplayed()));
        onView(withContentDescription(R.string.setup_status_installed))
                .perform(scrollTo())
                .check(matches(isDisplayed()));
        onView(withText(containsString("1.2.3"))).perform(scrollTo())
                .check(matches(isDisplayed()));
    }

    @Test
    public void resultPageShrinksOutputAndOffersMenuAndIconCopy() {
        launch(SetupTestAgent.LF_ONLY);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());

        revealRawOutput();
        waitForPresent(R.id.setup_copy, COMMAND_TIMEOUT_MS);
        onView(withId(R.id.setup_primary)).check(doesNotExist());
        onView(withId(R.id.setup_menu)).check(matches(isDisplayed()));

        float density = InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getResources().getDisplayMetrics().density;
        waitForTerminalHeightBelow(Math.round(240 * density), COMMAND_TIMEOUT_MS);

        int[] height = new int[1];
        scenario.onActivity(activity -> {
            TerminalView view = activity.findViewById(R.id.setup_terminal);
            height[0] = view == null ? 0 : view.getHeight();
        });
        assertTrue("the result terminal was not laid out", height[0] > 0);

        onView(withId(R.id.setup_copy)).perform(scrollTo(), click());
        scenario.onActivity(activity -> {
            ClipboardManager clipboard =
                    (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            assertTrue("the copy icon must put the output on the clipboard",
                    clipboard != null && clipboard.hasPrimaryClip()
                            && clipboard.getPrimaryClip().getItemAt(0)
                                    .coerceToText(activity).toString()
                                    .contains(SetupTestAgent.LF_ONLY_FIRST_LINE));
        });

        pressBack();
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_status, COMMAND_TIMEOUT_MS);

        openMenu();
        waitForPresent(R.id.setup_menu_overview, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_menu_overview)).perform(click());
        waitForPresent(R.id.setup_readiness, READY_TIMEOUT_MS);
    }

    @Test
    public void overviewKeepsOneInfoPerCardAndActionGroup() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);

        openInfo(R.id.setup_info_readiness, SetupHelp.HOW_READINESS_IS_CHECKED);
        closeInfo();
        openInfo(R.id.setup_info_status, SetupHelp.STATUS);
        closeInfo();
        openInfo(R.id.setup_info_actions, SetupHelp.PRIMARY_ACTION);
        closeInfo();

        assertEquals(3, infoTargetCount());
        assertInfoTargetsDoNotOverlap();
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_overview)));
    }

    @Test
    public void setupReadinessHasOneInfoAndLabelledRows() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);

        openInfo(R.id.setup_info_readiness, SetupHelp.HOW_READINESS_IS_CHECKED);
        closeInfo();

        assertReadinessRow(R.id.setup_readiness_row_termux, R.string.setup_check_termux);
        assertReadinessRow(R.id.setup_readiness_row_permission,
                R.string.setup_check_permission);
        assertReadinessRow(R.id.setup_readiness_row_external, R.string.setup_check_external);
        onView(allOf(isAssignableFrom(ImageButton.class),
                isDescendantOfA(withId(R.id.setup_readiness_row_termux))))
                .check(doesNotExist());
        onView(allOf(isAssignableFrom(ImageButton.class),
                isDescendantOfA(withId(R.id.setup_readiness_row_permission))))
                .check(doesNotExist());
        onView(allOf(isAssignableFrom(ImageButton.class),
                isDescendantOfA(withId(R.id.setup_readiness_row_external))))
                .check(doesNotExist());

        onView(withId(R.id.setup_actions_title)).perform(scrollTo())
                .check(matches(withText(R.string.setup_help_group_setup)));
        onView(withId(R.id.setup_info_actions)).perform(scrollTo())
                .check(matches(withContentDescription(
                        SetupHelp.PRIMARY_ACTION.contentDescriptionRes())));
        onView(withId(R.id.setup_refresh)).perform(scrollTo())
                .check(matches(isDisplayed()));
        assertEquals(3, infoTargetCount());
        assertInfoTargetsDoNotOverlap();
    }

    @Test
    public void setupMissingPermissionHasOneFixGroupInfo() {
        launch(SetupTestAgent.MINIMAL, SetupTestActivity.PROBES_MISSING_PERMISSION);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForPresent(R.id.setup_info_fix_termux, READY_TIMEOUT_MS);

        openInfo(R.id.setup_info_fix_termux, SetupHelp.GRANT_TERMUX_PERMISSION);
        closeInfo();
        onView(withId(R.id.setup_grant)).perform(scrollTo()).check(matches(
                allOf(isDisplayed(), withText(R.string.setup_grant))));
        onView(withId(R.id.setup_open_settings)).perform(scrollTo()).check(matches(
                allOf(isDisplayed(), withText(R.string.setup_open_settings))));
        assertEquals(4, infoTargetCount());
        assertInfoTargetsDoNotOverlap();

        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_setup)));
    }

    @Test
    public void setupMissingTermuxHasOneFixGroupInfo() {
        launch(SetupTestAgent.MINIMAL, SetupTestActivity.PROBES_NO_TERMUX);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForPresent(R.id.setup_info_fix_termux, READY_TIMEOUT_MS);

        openInfo(R.id.setup_info_fix_termux, SetupHelp.INSTALL_TERMUX);
        closeInfo();
        onView(withId(R.id.setup_install_termux)).perform(scrollTo())
                .check(matches(allOf(isDisplayed(),
                        withText(R.string.setup_install_termux))));
        assertEquals(4, infoTargetCount());
        assertInfoTargetsDoNotOverlap();
    }

    @Test
    public void toolsAndAboutKeepOneInfoPerActionGroup() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_tools);
        waitForPresent(R.id.setup_info_diagnostics, READY_TIMEOUT_MS);
        openInfo(R.id.setup_info_diagnostics, SetupHelp.DIAGNOSTICS);
        closeInfo();
        onView(withId(R.id.setup_diagnostics)).check(matches(isDisplayed()));
        assertEquals(1, infoTargetCount());

        navigateTo(R.id.setup_menu_about);
        waitForPresent(R.id.setup_info_about_version, READY_TIMEOUT_MS);
        openInfo(R.id.setup_info_about_version, SetupHelp.BUG_REPORT);
        closeInfo();
        assertEquals(1, infoTargetCount());
        assertInfoTargetsDoNotOverlap();

        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_about)));
    }

    @Test
    public void learnMoreInHelpExpandsTheTopicAndBackReturnsToSetup() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForPresent(R.id.setup_info_status, READY_TIMEOUT_MS);

        onView(withId(R.id.setup_info_status)).perform(scrollTo(), click());
        assertHelpDialog(SetupHelp.STATUS);
        onView(withText(R.string.setup_help_learn_more)).inRoot(isDialog())
                .check(matches(allOf(isDisplayed(),
                        withText(R.string.setup_help_learn_more))))
                .perform(click());

        waitForPage(R.string.setup_page_help);
        waitFor(SetupHelp.STATUS.rowId(), READY_TIMEOUT_MS, isDisplayed());
        onView(withId(SetupHelp.STATUS.rowId()))
                .check(matches(withContentDescription(
                        helpRowDescription(SetupHelp.STATUS, true))));
        onView(withText(expectedBody(SetupHelp.STATUS))).perform(scrollTo())
                .check(matches(isDisplayed()));

        pressBack();

        waitForPage(R.string.setup_page_setup);
        onView(withId(R.id.setup_info_status)).check(matches(isDisplayed()));
    }

    @Test
    public void menuHelpStillReturnsToOverview() {
        launch(SetupTestAgent.FULL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_setup);
        waitForPresent(R.id.setup_preflight, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_help);
        waitForPage(R.string.setup_page_help);

        pressBack();

        waitForPage(R.string.setup_page_overview);
        onView(withId(R.id.setup_preflight)).check(doesNotExist());
    }

    @Test
    public void infoTargetsDoNotOverlapAtLargeFontScale() {
        SetupTestActivity.setFontScaleOverride(1.3f);
        try {
            launch(SetupTestAgent.FULL);
            waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
            scenario.onActivity(activity -> assertEquals("font scale override",
                    1.3f, activity.getResources().getConfiguration().fontScale, 0.01f));
            navigateTo(R.id.setup_menu_setup);
            waitForPresent(R.id.setup_info_actions, READY_TIMEOUT_MS);

            assertInfoTargetsDoNotOverlap();
            assertEquals(3, infoTargetCount());
        } finally {
            SetupTestActivity.setFontScaleOverride(0f);
        }
    }

    @Test
    public void infoButtonClosesAnOpenMenuBeforeShowingHelp() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        openMenu();
        waitForPresent(R.id.setup_menu_overview, READY_TIMEOUT_MS);

        scenario.onActivity(activity ->
                activity.findViewById(R.id.setup_info_readiness).performClick());

        assertHelpDialog(SetupHelp.HOW_READINESS_IS_CHECKED);
        closeInfo();

        onView(withId(R.id.setup_menu_overview)).check(doesNotExist());
        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_overview)));
    }

    private void assertReadinessRow(int rowId, int labelRes) {
        scenario.onActivity(activity -> {
            ViewGroup row = activity.findViewById(rowId);
            assertNotNull("missing readiness row " + rowId, row);
            TextView state = null;
            for (int i = 0; i < row.getChildCount(); i++) {
                View child = row.getChildAt(i);
                if (child instanceof TextView) {
                    state = (TextView) child;
                }
            }
            assertNotNull("readiness row has no state", state);
            assertEquals(activity.getString(R.string.setup_readiness_row_description,
                            activity.getString(labelRes), state.getText()),
                    String.valueOf(row.getContentDescription()));
        });
    }

    private int infoTargetCount() {
        int[] count = new int[1];
        scenario.onActivity(activity -> count[0] = infoTargets(activity).size());
        return count[0];
    }

    private void assertInfoTargetsDoNotOverlap() {
        scenario.onActivity(activity -> {
            List<ImageButton> targets = infoTargets(activity);
            assertFalse("no info targets on the page", targets.isEmpty());
            int minimum = Math.round(48f * activity.getResources()
                    .getDisplayMetrics().density);
            List<Rect> bounds = new ArrayList<>();
            for (ImageButton target : targets) {
                assertTrue("info target is shorter than 48dp: " + target.getId(),
                        target.getHeight() >= minimum);
                assertTrue("info target is narrower than 48dp: " + target.getId(),
                        target.getWidth() >= minimum);
                int[] location = new int[2];
                target.getLocationOnScreen(location);
                bounds.add(new Rect(location[0], location[1],
                        location[0] + target.getWidth(),
                        location[1] + target.getHeight()));
            }
            for (int i = 0; i < bounds.size(); i++) {
                for (int j = i + 1; j < bounds.size(); j++) {
                    assertFalse("info targets overlap: " + targets.get(i).getId()
                                    + " and " + targets.get(j).getId(),
                            Rect.intersects(bounds.get(i), bounds.get(j)));
                }
            }
        });
    }

    private static List<ImageButton> infoTargets(Activity activity) {
        List<View> images = new ArrayList<>();
        View root = activity.findViewById(R.id.setup_scroll);
        collectImages(root, images);
        List<ImageButton> targets = new ArrayList<>();
        for (View image : images) {
            if (!(image instanceof ImageButton)) {
                continue;
            }
            CharSequence description = image.getContentDescription();
            if (description == null) {
                continue;
            }
            for (SetupHelp topic : SetupHelp.values()) {
                if (description.equals(activity.getString(topic.contentDescriptionRes()))) {
                    targets.add((ImageButton) image);
                    break;
                }
            }
        }
        return targets;
    }

    private static void collectImages(View view, List<View> images) {
        if (view instanceof ImageButton) {
            images.add(view);
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectImages(group.getChildAt(i), images);
            }
        }
    }

    private void waitForPage(int titleRes) {
        waitFor(R.id.setup_page_title, READY_TIMEOUT_MS, withText(titleRes));
    }

    @Test
    public void helpPageListsEveryRegistryTopicInItsGroup() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_help);
        waitForPresent(R.id.setup_help_group_before, READY_TIMEOUT_MS);

        onView(withId(R.id.setup_help_group_before)).check(matches(
                withText(R.string.setup_help_group_before)));
        onView(withId(R.id.setup_help_group_setup)).check(matches(
                withText(R.string.setup_help_group_setup)));
        onView(withId(R.id.setup_help_group_failures)).check(matches(
                withText(R.string.setup_help_group_failures)));
        onView(withId(R.id.setup_help_group_about)).check(matches(
                withText(R.string.setup_help_group_about)));

        for (SetupHelp topic : SetupHelp.values()) {
            onView(withId(topic.rowId())).perform(scrollTo())
                    .check(matches(allOf(isDisplayed(),
                            withContentDescription(helpRowDescription(topic, false)))));
            onView(allOf(isAssignableFrom(ImageView.class),
                    isDescendantOfA(withId(topic.rowId()))))
                    .check(matches(isDisplayed()));
            onView(withText(topic.titleRes())).check(matches(isDisplayed()));
        }

        onView(withId(R.id.setup_page_title))
                .check(matches(withText(R.string.setup_page_help)));
    }

    @Test
    public void helpRowsExpandOneAtATimeAndAnnounceTheirState() {
        launch(SetupTestAgent.MINIMAL);
        waitForPresent(R.id.setup_menu, READY_TIMEOUT_MS);
        navigateTo(R.id.setup_menu_help);
        waitForPresent(R.id.setup_help_group_before, READY_TIMEOUT_MS);

        onView(withId(SetupHelp.TERMUX.rowId())).perform(scrollTo())
                .check(matches(withContentDescription(
                        helpRowDescription(SetupHelp.TERMUX, false))));
        assertHelpRowExpanded(SetupHelp.TERMUX, false);
        assertHelpChevronRotation(SetupHelp.TERMUX, 0f);

        onView(withId(SetupHelp.TERMUX.rowId())).perform(scrollTo(), click());
        onView(withText(expectedBody(SetupHelp.TERMUX))).perform(scrollTo())
                .check(matches(isDisplayed()));
        onView(withId(SetupHelp.TERMUX.rowId()))
                .check(matches(withContentDescription(
                        helpRowDescription(SetupHelp.TERMUX, true))));
        assertHelpRowExpanded(SetupHelp.TERMUX, true);
        assertHelpChevronRotation(SetupHelp.TERMUX, 90f);

        onView(withId(SetupHelp.TERMUX.rowId())).perform(scrollTo(), click());
        onView(withText(expectedBody(SetupHelp.TERMUX)))
                .check(matches(not(isDisplayed())));
        onView(withId(SetupHelp.TERMUX.rowId()))
                .check(matches(withContentDescription(
                        helpRowDescription(SetupHelp.TERMUX, false))));
        assertHelpRowExpanded(SetupHelp.TERMUX, false);
        assertHelpChevronRotation(SetupHelp.TERMUX, 0f);

        onView(withId(SetupHelp.TERMUX.rowId())).perform(scrollTo(), click());
        onView(withId(SetupHelp.RUN_COMMAND_PERMISSION.rowId()))
                .perform(scrollTo(), click());
        onView(withText(expectedBody(SetupHelp.TERMUX)))
                .check(matches(not(isDisplayed())));
        onView(withText(expectedBody(SetupHelp.RUN_COMMAND_PERMISSION)))
                .perform(scrollTo()).check(matches(isDisplayed()));
        onView(withId(SetupHelp.TERMUX.rowId()))
                .check(matches(withContentDescription(
                        helpRowDescription(SetupHelp.TERMUX, false))));
        onView(withId(SetupHelp.RUN_COMMAND_PERMISSION.rowId()))
                .check(matches(withContentDescription(
                        helpRowDescription(SetupHelp.RUN_COMMAND_PERMISSION, true))));
        assertHelpRowExpanded(SetupHelp.TERMUX, false);
        assertHelpRowExpanded(SetupHelp.RUN_COMMAND_PERMISSION, true);
        assertHelpChevronRotation(SetupHelp.TERMUX, 0f);
        assertHelpChevronRotation(SetupHelp.RUN_COMMAND_PERMISSION, 90f);
    }

    private void openInfo(int id, SetupHelp topic) {
        onView(withId(id)).check(matches(
                withContentDescription(topic.contentDescriptionRes())));
        onView(withId(id)).perform(scrollTo(), click());
        assertHelpDialog(topic);
    }

    private void assertHelpDialog(SetupHelp topic) {
        onView(withText(topic.titleRes())).inRoot(isDialog())
                .check(matches(isDisplayed()));
        onView(withText(expectedBody(topic))).inRoot(isDialog())
                .check(matches(isDisplayed()));
    }

    private String expectedBody(SetupHelp topic) {
        String[] value = new String[1];
        scenario.onActivity(activity -> value[0] = activity.getString(
                topic.bodyRes(), SetupTestAgent.of(recipe).displayName()));
        return value[0];
    }

    private String helpRowDescription(SetupHelp topic, boolean expanded) {
        String[] value = new String[1];
        scenario.onActivity(activity -> {
            String description = activity.getString(
                    expanded ? R.string.setup_help_row_expanded
                            : R.string.setup_help_row_collapsed,
                    activity.getString(topic.titleRes()));
            value[0] = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? description
                    : activity.getString(R.string.setup_help_row_state, description,
                            activity.getString(expanded
                                    ? R.string.setup_help_state_expanded
                                    : R.string.setup_help_state_collapsed));
        });
        return value[0];
    }

    private String helpRowState(boolean expanded) {
        String[] value = new String[1];
        scenario.onActivity(activity -> value[0] = activity.getString(
                expanded ? R.string.setup_help_state_expanded
                        : R.string.setup_help_state_collapsed));
        return value[0];
    }

    private void assertHelpRowExpanded(SetupHelp topic, boolean expanded) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return;
        }
        String[] state = new String[1];
        scenario.onActivity(activity -> {
            CharSequence description = activity.findViewById(topic.rowId())
                    .getStateDescription();
            state[0] = description == null ? null : description.toString();
        });
        assertEquals(helpRowState(expanded), state[0]);
    }

    private void assertHelpChevronRotation(SetupHelp topic, float expected) {
        float[] rotation = new float[1];
        scenario.onActivity(activity -> {
            ViewGroup row = activity.findViewById(topic.rowId());
            for (int i = 0; i < row.getChildCount(); i++) {
                View child = row.getChildAt(i);
                if (child instanceof ImageView) {
                    rotation[0] = child.getRotation();
                    return;
                }
            }
        });
        assertEquals(expected, rotation[0], 0.1f);
    }

    private static void closeInfo() {
        onView(withText(R.string.setup_help_close)).inRoot(isDialog()).perform(click());
    }

    private static String expectedMenuVersion(SetupTestActivity activity) {
        PackageInfo info = packageInfo(activity);
        return activity.getString(R.string.setup_menu_version, appLabel(activity),
                SetupVersionText.appVersion(
                        info == null ? null : info.versionName, versionCode(info)),
                SetupVersionText.frameworkVersion(
                        activity.getString(R.string.setup_framework_version)));
    }

    private static String expectedSupportBlock(SetupTestActivity activity) {
        PackageInfo info = packageInfo(activity);
        return SetupVersionText.supportBlock(appLabel(activity),
                info == null ? null : info.versionName, versionCode(info),
                activity.getString(R.string.setup_framework_version),
                "synthetic-minimal", Build.VERSION.SDK_INT);
    }

    private static String clipboardText(Activity activity) {
        ClipboardManager clipboard =
                (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = clipboard == null ? null : clipboard.getPrimaryClip();
        return clip == null || clip.getItemCount() == 0
                ? null : clip.getItemAt(0).coerceToText(activity).toString();
    }

    private static int countShownText(View view, String expected) {
        int count = 0;
        if (view instanceof TextView && view.isShown()
                && expected.contentEquals(((TextView) view).getText())) {
            count++;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                count += countShownText(group.getChildAt(i), expected);
            }
        }
        return count;
    }

    private static int diagnosticsHeightCap(Activity activity) {
        DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        return SetupLayout.diagnosticsHeightCap(metrics.heightPixels, metrics.density);
    }

    private static void assertDiagnosticsDialogHeight(int capPx, boolean strictlyBelowCap) {
        onView(withId(R.id.setup_diagnostics_content)).inRoot(isDialog())
                .check((view, noView) -> {
                    if (noView != null) {
                        throw noView;
                    }
                    int height = view.getRootView().getHeight();
                    assertTrue("diagnostics dialog is taller than its cap: "
                            + height + " > " + capPx, height <= capPx);
                    if (strictlyBelowCap) {
                        assertTrue("a short report used the full dialog cap: " + height,
                                height < capPx);
                    }
                });
    }

    private static Matcher<View> isFullyVisible() {
        return new BoundedMatcher<View, View>(View.class) {
            @Override
            public void describeTo(Description description) {
                description.appendText("view is fully visible");
            }

            @Override
            protected boolean matchesSafely(View view) {
                Rect visible = new Rect();
                return view.getGlobalVisibleRect(visible)
                        && visible.width() == view.getWidth()
                        && visible.height() == view.getHeight();
            }
        };
    }

    private static Matcher<View> withHeightAtMost(final int maxPx) {
        return new BoundedMatcher<View, View>(View.class) {
            @Override
            public void describeTo(Description description) {
                description.appendText("view height at most ").appendValue(maxPx);
            }

            @Override
            protected boolean matchesSafely(View view) {
                return view.getHeight() > 0 && view.getHeight() <= maxPx;
            }
        };
    }

    private static String appLabel(SetupTestActivity activity) {
        try {
            ApplicationInfo info = activity.getPackageManager()
                    .getApplicationInfo(activity.getPackageName(), 0);
            CharSequence label = info.loadLabel(activity.getPackageManager());
            return label == null || label.length() == 0
                    ? activity.getString(R.string.setup_app_fallback) : label.toString();
        } catch (PackageManager.NameNotFoundException missing) {
            return activity.getString(R.string.setup_app_fallback);
        }
    }

    private static PackageInfo packageInfo(SetupTestActivity activity) {
        try {
            return activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException missing) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private static long versionCode(PackageInfo info) {
        if (info == null) {
            return -1L;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return info.getLongVersionCode();
        }
        return info.versionCode;
    }

    private void launch(String recipe) {
        launch(recipe, null, null, true, true);
    }

    private void launch(String recipe, String probes) {
        launch(recipe, probes, null, true, true);
    }

    private void launch(String recipe, String probes, String hostActions) {
        launch(recipe, probes, hostActions, true, true);
    }

    /**
     * Launches with the startup check off.
     *
     * <p>For a screen that must show what no command has settled yet, such as
     * the allow-external-apps fix or a diagnostics report without output.
     */
    private void launchWithoutAutoCheck(String recipe) {
        launch(recipe, null, null, false, false);
    }

    /**
     * Launches and returns while the startup check is still in flight.
     *
     * <p>For a test that watches the check itself, or taps while it runs.
     */
    private void launchDuringCheck(String recipe) {
        launch(recipe, null, null, true, false);
    }

    private void launch(String recipe, String probes, String hostActions,
            boolean autoCheck, boolean settle) {
        this.recipe = recipe;
        Context context = InstrumentationRegistry.getInstrumentation().getContext();
        Intent intent = new Intent(context, SetupTestActivity.class);
        intent.putExtra(SetupTestActivity.EXTRA_RECIPE, recipe);
        if (probes != null) {
            intent.putExtra(SetupTestActivity.EXTRA_PROBES, probes);
        }
        if (hostActions != null) {
            intent.putExtra(SetupTestActivity.EXTRA_HOST_ACTIONS, hostActions);
        }
        if (!autoCheck) {
            intent.putExtra(SetupTestActivity.EXTRA_AUTO_CHECK,
                    SetupTestActivity.AUTO_CHECK_OFF);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        scenario = ActivityScenario.launch(intent);
        if (settle) {
            settleAutoCheck();
        }
    }

    private void openConsent() {
        waitForEnabled(R.id.setup_install, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_install)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_consent_command, READY_TIMEOUT_MS);
    }

    /**
     * Sends a real down, waits, then sends the matching up.
     *
     * <p>{@code click()} sends both events back to back, so it cannot express a
     * tap that straddles another state change.
     */
    private void pressAndHold(int id, long holdMillis) {
        final int[] location = new int[2];
        final int[] size = new int[2];
        scenario.onActivity(activity -> {
            View view = activity.findViewById(id);
            view.getLocationOnScreen(location);
            size[0] = view.getWidth();
            size[1] = view.getHeight();
        });
        float x = location[0] + size[0] / 2f;
        float y = location[1] + size[1] / 2f;
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        long downTime = SystemClock.uptimeMillis();
        instrumentation.sendPointerSync(MotionEvent.obtain(
                downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0));
        SystemClock.sleep(holdMillis);
        instrumentation.sendPointerSync(MotionEvent.obtain(
                downTime, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y, 0));
    }

    /**
     * Waits for the startup check to land and the page to be rebuilt.
     *
     * <p>Returns without waiting when Termux is not ready for a command, since
     * no startup check will run in that state.
     */
    private void settleAutoCheck() {
        waitForPresent(R.id.setup_install, READY_TIMEOUT_MS);
        if (!waitForEnabledOrGiveUp(R.id.setup_install, 5_000L)) {
            return;
        }
        long deadline = SystemClock.uptimeMillis() + COMMAND_TIMEOUT_MS;
        while (SystemClock.uptimeMillis() < deadline) {
            if (isShowing(withContentDescription(R.string.setup_status_installed))
                    || isShowing(withContentDescription(R.string.setup_status_not_installed))) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                SystemClock.sleep(200L);
                return;
            }
            SystemClock.sleep(100L);
        }
        throw new AssertionError("the startup check never settled a status");
    }

    private static boolean isShowing(Matcher<View> matcher) {
        try {
            onView(matcher).check(matches(anything()));
            return true;
        } catch (AssertionError | RuntimeException notShowing) {
            return false;
        }
    }

    private static boolean waitForEnabledOrGiveUp(int id, long timeoutMillis) {
        long deadline = SystemClock.uptimeMillis() + timeoutMillis;
        while (SystemClock.uptimeMillis() < deadline) {
            if (isShowing(allOf(withId(id), isEnabled()))) {
                return true;
            }
            SystemClock.sleep(100L);
        }
        return false;
    }

    private void assertCommandBlockBounded() {
        float density = InstrumentationRegistry.getInstrumentation()
                .getTargetContext().getResources().getDisplayMetrics().density;
        int maxPx = SetupLayout.px(SetupLayout.COMMAND_PREVIEW_HEIGHT_DP, density);
        int[] measured = new int[3];
        long deadline = SystemClock.uptimeMillis() + READY_TIMEOUT_MS;
        do {
            scenario.onActivity(activity -> {
                ScrollView block = activity.findViewById(R.id.setup_command_scroll);
                TextView command = activity.findViewById(R.id.setup_consent_command);
                measured[0] = block == null ? -1 : block.getHeight();
                measured[1] = command == null ? -1 : command.getHeight();
                measured[2] = block != null && block.canScrollVertically(1) ? 1 : 0;
            });
            if (measured[0] == maxPx && measured[1] > measured[0]) {
                break;
            }
            SystemClock.sleep(50L);
        } while (SystemClock.uptimeMillis() < deadline);

        assertEquals("the command block must keep its fixed height",
                maxPx, measured[0]);
        assertTrue("the complete command must be taller than its window; command="
                + measured[1] + " window=" + measured[0], measured[1] > measured[0]);
        assertEquals("the command block must scroll internally", 1, measured[2]);
    }

    private void assertFixedActions(int primaryId, int secondaryId) {
        onView(withId(R.id.setup_actions))
                .check(matches(not(isDescendantOfA(withId(R.id.setup_scroll)))));
        onView(withId(primaryId)).check(matches(allOf(
                isFullyVisible(), isDescendantOfA(withId(R.id.setup_actions)))));
        onView(withId(secondaryId)).check(matches(allOf(
                isFullyVisible(), isDescendantOfA(withId(R.id.setup_actions)))));

        int[] bounds = new int[2];
        scenario.onActivity(activity -> {
            View root = activity.findViewById(R.id.setup_root);
            View actions = activity.findViewById(R.id.setup_actions);
            Rect visible = new Rect();
            assertTrue("the action bar is not visible", actions.getGlobalVisibleRect(visible));
            bounds[0] = actions.getBottom();
            bounds[1] = root.getHeight();
        });
        assertTrue("the action bar must stay inside the page: "
                + bounds[0] + " > " + bounds[1], bounds[0] <= bounds[1]);
    }

    private void assertLargeFont() {
        scenario.onActivity(activity -> {
            float scale = activity.getResources().getConfiguration().fontScale;
            assertTrue("the large-font configuration did not apply: " + scale,
                    scale >= 1.25f);
        });
    }

    private static void setFontScale(UiDevice device, String value) throws IOException {
        device.executeShellCommand("settings put system font_scale " + value);
        SystemClock.sleep(800L);
    }

    private static void openMenu() {
        onView(withId(R.id.setup_menu)).perform(click());
    }

    private static void revealRawOutput() {
        waitForPresent(R.id.setup_raw_toggle, COMMAND_TIMEOUT_MS);
        onView(withId(R.id.setup_raw_toggle)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_copy, COMMAND_TIMEOUT_MS);
    }

    /** Limits a lookup to the menu surface, which can repeat page text. */
    private static Matcher<View> inMenu(Matcher<View> matcher) {
        return allOf(matcher, isDescendantOfA(withId(R.id.setup_menu_drawer)));
    }

    private static void navigateTo(int destinationId) {
        openMenu();
        waitForPresent(destinationId, READY_TIMEOUT_MS);
        onView(withId(destinationId)).perform(click());
    }

    private void waitForTerminalHeightBelow(final int maxPx, long timeoutMillis) {
        long deadline = SystemClock.uptimeMillis() + timeoutMillis;
        final int[] height = new int[1];
        final String[] text = new String[1];
        final String[] state = new String[1];
        while (SystemClock.uptimeMillis() < deadline) {
            scenario.onActivity(activity -> {
                TerminalView view = activity.findViewById(R.id.setup_terminal);
                if (view != null) {
                    height[0] = view.getHeight();
                    text[0] = view.screenText();
                    state[0] = terminalState(view);
                }
            });
            if (height[0] > 0 && height[0] < maxPx) {
                return;
            }
            SystemClock.sleep(200L);
        }
        throw new AssertionError("terminal height " + height[0] + "px is not below "
                + maxPx + "px (" + state[0] + "); screen text:\n" + text[0]);
    }

    /** Public view state for a failed fit assertion. */
    private static String terminalState(TerminalView view) {
        StringBuilder state = new StringBuilder();
        state.append("height=").append(view.getHeight())
                .append(" width=").append(view.getWidth())
                .append(" laidOut=").append(view.isLaidOut())
                .append(" layoutRequested=").append(view.isLayoutRequested())
                .append(" readOnly=").append(view.isReadOnly());
        ViewGroup.LayoutParams params = view.getLayoutParams();
        state.append(" paramsHeight=").append(params == null ? "null" : params.height);
        return state.toString();
    }

    private void assertSentCommands(int expected) {
        int[] count = new int[1];
        scenario.onActivity(activity -> count[0] = activity.sentCommandCount());
        assertEquals(expected, count[0]);
    }

    private void assertClosedHandles(int expected) {
        int[] count = new int[1];
        scenario.onActivity(activity -> count[0] = activity.closedHandleCount());
        assertEquals(expected, count[0]);
    }

    private static void waitForPresent(int id, long timeoutMillis) {
        waitFor(id, timeoutMillis, anything());
    }

    private int homeScrollY() {
        int[] value = new int[1];
        scenario.onActivity(activity -> {
            ScrollView scroll = activity.findViewById(R.id.setup_scroll);
            value[0] = scroll == null ? -1 : scroll.getScrollY();
        });
        return value[0];
    }

    /** Scrolls the HOME page so the view is at the top, or as close as it can get. */
    private int scrollHomeToViewTop(int viewId) {
        int[] value = new int[1];
        scenario.onActivity(activity -> {
            ScrollView scroll = activity.findViewById(R.id.setup_scroll);
            View view = activity.findViewById(viewId);
            int max = Math.max(0,
                    scroll.getChildAt(0).getHeight() - scroll.getHeight());
            int target = Math.min(view.getTop(), max);
            scroll.scrollTo(0, target);
            value[0] = target;
        });
        return value[0];
    }

    private void waitForHomeScrollY(final int expected, long timeoutMillis) {
        long deadline = SystemClock.uptimeMillis() + timeoutMillis;
        int[] actual = new int[1];
        while (SystemClock.uptimeMillis() < deadline) {
            actual[0] = homeScrollY();
            if (actual[0] == expected) {
                return;
            }
            SystemClock.sleep(100L);
        }
        assertEquals("the HOME page offset must be preserved", expected, actual[0]);
    }

    private static void waitForEnabled(int id, long timeoutMillis) {
        waitFor(id, timeoutMillis, isEnabled());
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

    private static void waitForGone(int id, long timeoutMillis) {
        long deadline = SystemClock.uptimeMillis() + timeoutMillis;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                onView(withId(id)).check(doesNotExist());
                return;
            } catch (AssertionError stillPresent) {
                if (!isPresentFailure(stillPresent)) {
                    throw stillPresent;
                }
                SystemClock.sleep(200L);
            }
        }
        onView(withId(id)).check(doesNotExist());
    }

    private static boolean isPresentFailure(AssertionError error) {
        String message = error.getMessage();
        return message != null && message.contains("View is present in the hierarchy");
    }

    private static void waitForText(String expected, long timeoutMillis) {
        long deadline = SystemClock.uptimeMillis() + timeoutMillis;
        AssertionError last = null;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                onView(withText(containsString(expected))).check(matches(anything()));
                return;
            } catch (AssertionError | RuntimeException notYet) {
                last = notYet instanceof AssertionError
                        ? (AssertionError) notYet : new AssertionError(notYet);
                SystemClock.sleep(200L);
            }
        }
        throw last == null
                ? new AssertionError("text '" + expected + "' never appeared") : last;
    }

    /**
     * Waits for a view whose content description is the string resource.
     *
     * <p>The status and readiness verdicts are carried by the coloured mark's
     * content description, not by visible text, so they are found this way.
     */
    private static void waitForContentDescription(int textRes, long timeoutMillis) {
        long deadline = SystemClock.uptimeMillis() + timeoutMillis;
        AssertionError last = null;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                onView(withContentDescription(textRes)).check(matches(anything()));
                return;
            } catch (AssertionError | RuntimeException notYet) {
                last = notYet instanceof AssertionError
                        ? (AssertionError) notYet : new AssertionError(notYet);
                SystemClock.sleep(200L);
            }
        }
        throw last == null
                ? new AssertionError("description " + textRes + " never appeared") : last;
    }

    private static void waitForTerminal(String expected, long timeoutMillis) {
        long deadline = SystemClock.uptimeMillis() + timeoutMillis;
        AssertionError last = null;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                onView(withId(R.id.setup_terminal))
                        .check(matches(hasTerminalText(expected)));
                return;
            } catch (AssertionError | RuntimeException notYet) {
                last = notYet instanceof AssertionError
                        ? (AssertionError) notYet : new AssertionError(notYet);
                SystemClock.sleep(200L);
            }
        }
        throw last == null
                ? new AssertionError("terminal never showed " + expected) : last;
    }

    private static Matcher<View> hasTerminalText(final String expected) {
        return new BoundedMatcher<View, TerminalView>(TerminalView.class) {
            @Override
            public void describeTo(Description description) {
                description.appendText("terminal containing ").appendText(expected);
            }

            @Override
            protected boolean matchesSafely(TerminalView view) {
                return view.screenText().contains(expected);
            }
        };
    }

    private static Matcher<View> hasTerminalRow(final String expected) {
        return new BoundedMatcher<View, TerminalView>(TerminalView.class) {
            @Override
            public void describeTo(Description description) {
                description.appendText("terminal row starting at column 0 with ")
                        .appendText(expected);
            }

            @Override
            protected boolean matchesSafely(TerminalView view) {
                for (String row : view.screenText().split("\n", -1)) {
                    if (row.startsWith(expected)) {
                        return true;
                    }
                }
                return false;
            }
        };
    }

    private static Matcher<View> hasSingleTerminalRow(final String expected) {
        return new BoundedMatcher<View, TerminalView>(TerminalView.class) {
            @Override
            public void describeTo(Description description) {
                description.appendText("terminal with exactly one row starting at column 0 with ")
                        .appendText(expected);
            }

            @Override
            protected boolean matchesSafely(TerminalView view) {
                int rows = 0;
                for (String row : view.screenText().split("\n", -1)) {
                    if (row.startsWith(expected)) {
                        rows++;
                    }
                }
                return rows == 1;
            }
        };
    }
}
