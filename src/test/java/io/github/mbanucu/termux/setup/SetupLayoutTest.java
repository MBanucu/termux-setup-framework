/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class SetupLayoutTest {

    @Test
    public void resultTerminalKeepsTheRunTerminalSideInset() {
        assertEquals(SetupLayout.RUN_TERMINAL_SIDE_INSET_DP,
                SetupLayout.RESULT_TERMINAL_SIDE_INSET_DP);
    }

    @Test
    public void bothTerminalsSpanTheSameWidthAtEveryDensity() {
        int[] widths = {1080, 1600, 2560};
        float[] densities = {2f, 2.625f, 3f};
        for (int width : widths) {
            for (float density : densities) {
                assertEquals(
                        SetupLayout.terminalWidthPx(width,
                                SetupLayout.RUN_TERMINAL_SIDE_INSET_DP, density),
                        SetupLayout.terminalWidthPx(width,
                                SetupLayout.RESULT_TERMINAL_SIDE_INSET_DP, density));
            }
        }
    }

    @Test
    public void terminalWidthSubtractsBothSideInsets() {
        assertEquals(1600 - 2 * Math.round(12 * 2.5f),
                SetupLayout.terminalWidthPx(1600, 12, 2.5f));
    }

    @Test
    public void contentColumnStopsAtTheReadableMeasure() {
        assertEquals(600 * 2,
                SetupLayout.contentColumnWidthPx(3200, 2f));
        assertEquals(Math.round(600 * 2.625f),
                SetupLayout.contentColumnWidthPx(2560, 2.625f));
    }

    @Test
    public void contentColumnKeepsThePortraitPhoneWidth() {
        assertEquals(1080, SetupLayout.contentColumnWidthPx(1080, 2.625f));
    }

    @Test
    public void cappedContentColumnIsCentred() {
        assertEquals((3200 - 1200) / 2,
                SetupLayout.contentColumnLeftPx(3200, 2f));
        assertEquals(0, SetupLayout.contentColumnLeftPx(1080, 2.625f));
    }

    @Test
    public void diagnosticsHeightCapKeepsTheScreenFractionAndDpLimit() {
        assertEquals(640 * 3,
                SetupLayout.diagnosticsHeightCap(3200, 3f));
        assertEquals((int) (1000 * 0.82f),
                SetupLayout.diagnosticsHeightCap(1000, 3f));
    }

    @Test
    public void diagnosticsTerminalHeightStaysBounded() {
        assertEquals(240, SetupLayout.diagnosticsTerminalHeight(100, 2f));
        assertEquals(440, SetupLayout.diagnosticsTerminalHeight(5000, 2f));
        assertEquals(333, SetupLayout.diagnosticsTerminalHeight(1000, 2f));
    }

    @Test
    public void menuUsesThePhoneAndTabletWidths() {
        assertEquals(SetupLayout.MENU_PHONE_WIDTH_DP * 2,
                SetupLayout.menuWidthPx(1080, 411, 2f));
        assertEquals(SetupLayout.MENU_TABLET_WIDTH_DP * 2,
                SetupLayout.menuWidthPx(2560, 800, 2f));
        assertEquals(SetupLayout.MENU_TABLET_WIDTH_DP * 2,
                SetupLayout.menuWidthPx(2560, SetupLayout.MENU_TABLET_MIN_WIDTH_DP, 2f));
    }

    @Test
    public void menuKeepsAScrimMarginInANarrowWindow() {
        int windowWidth = 600;
        float density = 2f;
        int width = SetupLayout.menuWidthPx(windowWidth, 411, density);
        assertEquals(windowWidth
                        - SetupLayout.px(SetupLayout.MENU_SIDE_MARGIN_DP, density)
                        - SetupLayout.px(SetupLayout.MENU_MIN_TRAILING_GAP_DP, density),
                width);
        assertTrue(width < windowWidth);
    }
}
