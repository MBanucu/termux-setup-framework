/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

/**
 * The horizontal measurements the setup screens share.
 *
 * <p>The run and result terminals must have the same view width: the result
 * page replays the raw PTY bytes, and a narrower grid wraps them at different
 * cells than the live screen did. The result output section therefore uses the
 * run page's side inset instead of the page and card padding the other result
 * cards keep.
 */
final class SetupLayout {

    /** The standard page inset for HOME and the non-terminal flow content. */
    static final int PAGE_SIDE_INSET_DP = 20;
    /** The run page's terminal inset, which the result terminal also uses. */
    static final int RUN_TERMINAL_SIDE_INSET_DP = 12;
    /** The result output section keeps the run terminal's grid width. */
    static final int RESULT_TERMINAL_SIDE_INSET_DP = RUN_TERMINAL_SIDE_INSET_DP;

    private SetupLayout() {
    }

    /**
     * Converts dp to pixels with the same rounding as the activity.
     *
     * @param valueDp the measurement in density-independent pixels
     * @param density the display density
     * @return the rounded pixel measurement
     */
    static int px(int valueDp, float density) {
        return Math.round(valueDp * density);
    }

    /**
     * The width a terminal gets when it is inset equally on both sides.
     *
     * @param screenWidthPx the available screen width in pixels
     * @param sideInsetDp the inset on each side in dp
     * @param density the display density
     * @return the terminal width in pixels, never negative
     */
    static int terminalWidthPx(int screenWidthPx, int sideInsetDp, float density) {
        return Math.max(0, screenWidthPx - 2 * px(sideInsetDp, density));
    }
}
