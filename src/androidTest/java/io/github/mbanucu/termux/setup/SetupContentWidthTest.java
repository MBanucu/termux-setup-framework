/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.SystemClock;
import android.view.View;
import android.widget.ScrollView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.UiDevice;
import io.github.mbanucu.R;
import java.io.IOException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Proves the page content stops at the readable measure on a wide window.
 *
 * <p>The test resizes the emulator display instead of drawing a mock: the
 * activity goes through a real configuration change and the assertions read
 * the laid-out {@link R.id#setup_content_column} and a card inside it. The
 * 3200x1440 case is the landscape window from the issue; 2560x1600 is the
 * tablet-like width. The portrait case keeps the old full-width phone layout.
 */
@RunWith(AndroidJUnit4.class)
public final class SetupContentWidthTest {

    private static final long READY_TIMEOUT_MS = 30_000L;

    private ActivityScenario<SetupTestActivity> scenario;
    private UiDevice device;

    @Before
    public void setUp() {
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
    }

    @After
    public void tearDown() {
        if (scenario != null) {
            scenario.close();
            scenario = null;
        }
        try {
            if (device != null) {
                device.executeShellCommand("wm size reset");
            }
        } catch (IOException ignored) {
            // The next test asks for the size it needs explicitly.
        }
        SystemClock.sleep(500L);
    }

    @Test
    public void landscapeContentColumnIsCappedAndCentred() throws IOException {
        assertCapped("3200x1440", true);
    }

    @Test
    public void tabletContentColumnIsCappedAndCentred() throws IOException {
        assertCapped("2560x1600", false);
    }

    @Test
    public void landscapeFlowActionBarStaysInsideTheCap() throws IOException {
        assertFlowActionBar("3200x1440");
    }

    @Test
    public void tabletFlowActionBarStaysInsideTheCap() throws IOException {
        assertFlowActionBar("2560x1600");
    }

    @Test
    public void portraitPhoneContentColumnStillUsesTheFullWidth() throws IOException {
        device.executeShellCommand("wm size 1080x2400");
        SystemClock.sleep(500L);
        launch();
        waitForView(R.id.setup_readiness);

        final boolean[] found = new boolean[2];
        final int[] measured = new int[5];
        final float[] density = new float[1];
        measureContentColumn(found, measured, density);

        assertTrue("the HOME scroll view must be laid out", found[0]);
        assertTrue("the content column must be laid out", found[1]);
        int available = measured[0];
        assertTrue("the HOME scroll view must have a width", available > 0);
        assertEquals("a phone portrait page must keep the available width",
                available, measured[1]);
        assertEquals("a phone portrait page must keep the old left edge",
                0, measured[2]);
        assertEquals("the readiness card must keep the old page inset",
                available - 2 * SetupLayout.px(SetupLayout.PAGE_SIDE_INSET_DP, density[0]),
                measured[3], 1);
    }

    private void assertCapped(String size, boolean expectLandscape) throws IOException {
        device.executeShellCommand("wm size " + size);
        SystemClock.sleep(500L);
        launch();
        waitForView(R.id.setup_readiness);

        final boolean[] found = new boolean[2];
        final int[] measured = new int[5];
        final float[] density = new float[1];
        measureContentColumn(found, measured, density);

        assertTrue("the HOME scroll view must be laid out", found[0]);
        assertTrue("the content column must be laid out", found[1]);
        if (expectLandscape) {
            assertEquals("the 3200x1440 capture must be landscape",
                    Configuration.ORIENTATION_LANDSCAPE, measured[4]);
        }

        int available = measured[0];
        int column = measured[1];
        int max = SetupLayout.px(SetupLayout.CONTENT_MAX_WIDTH_DP, density[0]);
        assertTrue("the content column must be measurable", available > 0);
        assertTrue("the window must be wider than the cap for this test",
                available > max);
        assertTrue("the content column must not exceed " + max + "px, was " + column,
                column <= max + 1);
        assertEquals("the content column must use the capped width",
                SetupLayout.contentColumnWidthPx(available, density[0]), column);
        assertEquals("the capped column must be centred",
                SetupLayout.contentColumnLeftPx(available, density[0]), measured[2], 1);
        assertEquals("the readiness card must stay inside the column",
                column - 2 * SetupLayout.px(SetupLayout.PAGE_SIDE_INSET_DP, density[0]),
                measured[3], 1);
    }

    /**
     * Opens the consent flow and proves its fixed action bar keeps the cap.
     *
     * <p>Consent and uninstall share {@code createFlowPage}, so this verifies
     * the bar that stays outside the scroll as well as the scroll column.
     */
    private void assertFlowActionBar(String size) throws IOException {
        device.executeShellCommand("wm size " + size);
        SystemClock.sleep(500L);
        launch();
        waitForView(R.id.setup_install);
        waitForEnabled(R.id.setup_install);
        // This test measures the laid-out flow page, not touch dispatch: click
        // the view itself, so a rebuild after the display resize cannot swallow
        // an injected tap and leave the consent page closed.
        scenario.onActivity(activity -> activity.findViewById(R.id.setup_install)
                .performClick());
        waitForView(R.id.setup_actions);
        waitForView(R.id.setup_command_card);

        final boolean[] found = new boolean[2];
        final int[] measured = new int[8];
        final float[] density = new float[1];
        measureFlowPage(found, measured, density);

        assertTrue("the flow page must expose its column, actions and card", found[0]);
        assertTrue("the action bar must stay outside the page scroll", found[1]);

        int root = measured[0];
        int scroll = measured[1];
        int column = measured[2];
        int columnLeft = measured[3];
        int actions = measured[4];
        int actionsLeft = measured[5];
        int card = measured[6];
        int scrollLeft = measured[7];
        int max = SetupLayout.px(SetupLayout.CONTENT_MAX_WIDTH_DP, density[0]);

        assertTrue("the flow root must be measurable", root > 0);
        assertTrue("the window must be wider than the cap for this test", root > max);
        assertTrue("the flow column must not exceed " + max + "px, was " + column,
                column <= max + 1);
        assertEquals("the flow column must use the capped width",
                SetupLayout.contentColumnWidthPx(scroll, density[0]), column);
        assertEquals("the flow column must be centred",
                SetupLayout.contentColumnLeftPx(scroll, density[0]), columnLeft, 1);
        assertTrue("the fixed action bar must not exceed " + max + "px, was " + actions,
                actions <= max + 1);
        assertEquals("the fixed action bar must use the capped width",
                SetupLayout.contentColumnWidthPx(root, density[0]), actions);
        assertEquals("the fixed action bar must be centred",
                SetupLayout.contentColumnLeftPx(root, density[0]), actionsLeft, 1);
        assertEquals("the fixed action bar must align with the flow column",
                scrollLeft + columnLeft, actionsLeft, 1);
        assertEquals("the command card must stay inside the flow column",
                column - 2 * SetupLayout.px(SetupLayout.PAGE_SIDE_INSET_DP, density[0]),
                card, 1);
    }

    private void measureFlowPage(final boolean[] found, final int[] measured,
            final float[] density) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        SystemClock.sleep(300L);
        scenario.onActivity(activity -> {
            View root = activity.findViewById(R.id.setup_root);
            ScrollView scroll = activity.findViewById(R.id.setup_scroll);
            View column = activity.findViewById(R.id.setup_content_column);
            View actions = activity.findViewById(R.id.setup_actions);
            View card = activity.findViewById(R.id.setup_command_card);
            found[0] = root != null && scroll != null && column != null
                    && actions != null && card != null;
            found[1] = root != null && actions != null && root == actions.getParent();
            if (found[0]) {
                measured[0] = root.getWidth();
                measured[1] = scroll.getWidth();
                measured[2] = column.getWidth();
                measured[3] = column.getLeft();
                measured[4] = actions.getWidth();
                measured[5] = actions.getLeft();
                measured[6] = card.getWidth();
                measured[7] = scroll.getLeft();
                density[0] = activity.getResources().getDisplayMetrics().density;
            }
        });
    }

    private void measureContentColumn(final boolean[] found, final int[] measured,
            final float[] density) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        SystemClock.sleep(300L);
        scenario.onActivity(activity -> {
            ScrollView scroll = activity.findViewById(R.id.setup_scroll);
            View column = activity.findViewById(R.id.setup_content_column);
            View card = activity.findViewById(R.id.setup_readiness);
            found[0] = scroll != null && column != null && card != null;
            found[1] = column != null;
            if (scroll != null && column != null && card != null) {
                measured[0] = scroll.getWidth();
                measured[1] = column.getWidth();
                measured[2] = column.getLeft();
                measured[3] = card.getWidth();
                measured[4] = activity.getResources().getConfiguration().orientation;
                density[0] = activity.getResources().getDisplayMetrics().density;
            }
        });
    }

    private void waitForView(final int id) {
        long deadline = SystemClock.uptimeMillis() + READY_TIMEOUT_MS;
        while (SystemClock.uptimeMillis() < deadline) {
            final boolean[] present = new boolean[1];
            scenario.onActivity(activity -> present[0] = activity.findViewById(id) != null);
            if (present[0]) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                return;
            }
            SystemClock.sleep(100L);
        }
        throw new AssertionError("view " + id + " never appeared");
    }

    private void waitForEnabled(final int id) {
        long deadline = SystemClock.uptimeMillis() + READY_TIMEOUT_MS;
        while (SystemClock.uptimeMillis() < deadline) {
            final boolean[] enabled = new boolean[1];
            scenario.onActivity(activity -> {
                View view = activity.findViewById(id);
                enabled[0] = view != null && view.isEnabled();
            });
            if (enabled[0]) {
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                return;
            }
            SystemClock.sleep(100L);
        }
        throw new AssertionError("view " + id + " never became enabled");
    }

    private void launch() {
        Context context = InstrumentationRegistry.getInstrumentation().getContext();
        Intent intent = new Intent(context, SetupTestActivity.class);
        intent.putExtra(SetupTestActivity.EXTRA_RECIPE, SetupTestAgent.MINIMAL);
        // These tests measure a laid-out page, not the status check, and the
        // check's rebuild can swallow the install tap that opens the flow page.
        intent.putExtra(SetupTestActivity.EXTRA_AUTO_CHECK, SetupTestActivity.AUTO_CHECK_OFF);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        scenario = ActivityScenario.launch(intent);
    }
}
