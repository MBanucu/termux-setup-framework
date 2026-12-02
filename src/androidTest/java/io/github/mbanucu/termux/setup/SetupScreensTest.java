/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.doesNotExist;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.anything;
import static org.hamcrest.Matchers.containsString;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.matcher.BoundedMatcher;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.mbanucu.R;
import io.github.mbanucu.terminal.TerminalView;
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
 * preflight, consent, run, status and uninstall screens without installing a
 * product or touching the network.
 */
@RunWith(AndroidJUnit4.class)
public final class SetupScreensTest {

    private static final long READY_TIMEOUT_MS = 30_000L;
    private static final long COMMAND_TIMEOUT_MS = 60_000L;

    private ActivityScenario<SetupTestActivity> scenario;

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

        onView(withId(R.id.setup_install)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_consent_command, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_consent_command)).perform(scrollTo())
                .check(matches(withText(containsString("synthetic install"))));
        onView(withId(R.id.setup_primary)).perform(scrollTo(), click());

        waitForTerminal(SetupTestAgent.INSTALL_OUTPUT, COMMAND_TIMEOUT_MS);
        waitForEnabled(R.id.setup_primary, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_primary)).perform(scrollTo(), click());

        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());

        waitForPresent(R.id.setup_status, COMMAND_TIMEOUT_MS);
        onView(withText(containsString("1.2.3"))).perform(scrollTo())
                .check(matches(isDisplayed()));
        onView(withId(R.id.setup_uninstall)).check(doesNotExist());
        onView(withId(R.id.setup_open)).check(doesNotExist());
    }

    @Test
    public void lfOnlyCheckOutputRendersLeftAligned() {
        launch(SetupTestAgent.LF_ONLY);

        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_check)).perform(scrollTo(), click());

        waitForTerminal(SetupTestAgent.LF_ONLY_FIRST_LINE, COMMAND_TIMEOUT_MS);
        onView(withId(R.id.setup_terminal))
                .check(matches(hasTerminalRow(SetupTestAgent.LF_ONLY_SECOND_LINE)));
    }

    @Test
    public void fullRecipeExposesOpenUninstallAndDiagnostics() {
        launch(SetupTestAgent.FULL);

        waitForEnabled(R.id.setup_install, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_open)).perform(scrollTo())
                .check(matches(allOf(isDisplayed(), isEnabled())));
        onView(withId(R.id.setup_uninstall)).perform(scrollTo())
                .check(matches(allOf(isDisplayed(), isEnabled())));
        onView(withId(R.id.setup_diagnostics)).perform(scrollTo())
                .check(matches(allOf(isDisplayed(), isEnabled())));

        onView(withId(R.id.setup_check)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_status, COMMAND_TIMEOUT_MS);
        onView(withText(containsString("1.2.3"))).perform(scrollTo())
                .check(matches(isDisplayed()));

        waitForEnabled(R.id.setup_primary, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_primary)).perform(scrollTo(), click());

        waitForEnabled(R.id.setup_diagnostics, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_diagnostics)).perform(scrollTo(), click());
        onView(withText(containsString("SETUP_INSTALLED=true")))
                .check(matches(anything()));
        onView(withText("Close")).perform(click());

        waitForEnabled(R.id.setup_open, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_open)).perform(scrollTo(), click());
        waitForTerminal(SetupTestAgent.OPEN_OUTPUT, COMMAND_TIMEOUT_MS);
        waitForEnabled(R.id.setup_primary, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_primary)).perform(scrollTo(), click());

        waitForEnabled(R.id.setup_uninstall, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_uninstall)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_uninstall_options, READY_TIMEOUT_MS);
        onView(withText("Remove everything")).perform(scrollTo(), click());
        waitForText("--purge", READY_TIMEOUT_MS);
        onView(withText(containsString("--purge"))).perform(scrollTo())
                .check(matches(isDisplayed()));
        onView(withId(R.id.setup_secondary)).perform(scrollTo(), click());

        waitForEnabled(R.id.setup_uninstall, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_uninstall)).perform(scrollTo(), click());
        waitForPresent(R.id.setup_uninstall_options, READY_TIMEOUT_MS);
        onView(withText("Uninstall Synthetic Full")).perform(scrollTo(), click());
        waitForText("synthetic uninstall", READY_TIMEOUT_MS);
        waitForEnabled(R.id.setup_primary, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_primary)).perform(scrollTo(), click());

        waitForTerminal(SetupTestAgent.UNINSTALL_OUTPUT, COMMAND_TIMEOUT_MS);
        waitForEnabled(R.id.setup_primary, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_primary)).perform(scrollTo(), click());
        waitForEnabled(R.id.setup_check, READY_TIMEOUT_MS);
    }

    @Test
    public void missingPermissionActionsLiveInThePreflightCard() {
        launch(SetupTestAgent.MINIMAL, SetupTestActivity.PROBES_MISSING_PERMISSION);

        waitForPresent(R.id.setup_grant, READY_TIMEOUT_MS);
        onView(withId(R.id.setup_grant))
                .check(matches(allOf(
                        isDescendantOfA(withId(R.id.setup_preflight)), isDisplayed())));
        onView(withId(R.id.setup_open_settings))
                .check(matches(allOf(
                        isDescendantOfA(withId(R.id.setup_preflight)), isDisplayed())));
    }

    private void launch(String recipe) {
        launch(recipe, null);
    }

    private void launch(String recipe, String probes) {
        Context context = InstrumentationRegistry.getInstrumentation().getContext();
        Intent intent = new Intent(context, SetupTestActivity.class);
        intent.putExtra(SetupTestActivity.EXTRA_RECIPE, recipe);
        if (probes != null) {
            intent.putExtra(SetupTestActivity.EXTRA_PROBES, probes);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        scenario = ActivityScenario.launch(intent);
    }

    private static void waitForPresent(int id, long timeoutMillis) {
        waitFor(id, timeoutMillis, anything());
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
}
