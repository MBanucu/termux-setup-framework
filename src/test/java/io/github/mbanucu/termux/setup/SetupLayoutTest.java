/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;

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
}
