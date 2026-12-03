/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

/**
 * The measurements the setup screens share.
 *
 * <p>The run and result terminals must have the same view width: the result
 * page replays the raw PTY bytes, and a narrower grid wraps them at different
 * cells than the live screen did. The result output section therefore uses the
 * run page's side inset instead of the page and card padding the other result
 * cards keep. The command preview keeps one fixed height on consent and
 * uninstall so neither page grows with the command.
 */
final class SetupLayout {

    /** The standard page inset for HOME and the non-terminal flow content. */
    static final int PAGE_SIDE_INSET_DP = 20;
    /** The run page's terminal inset, which the result terminal also uses. */
    static final int RUN_TERMINAL_SIDE_INSET_DP = 12;
    /** The result output section keeps the run terminal's grid width. */
    static final int RESULT_TERMINAL_SIDE_INSET_DP = RUN_TERMINAL_SIDE_INSET_DP;

    /** The diagnostics dialog never takes more than this share of the screen. */
    static final float DIAGNOSTICS_MAX_HEIGHT_FRACTION = 0.82f;
    /** The diagnostics dialog never takes more than this height. */
    static final int DIAGNOSTICS_MAX_HEIGHT_DP = 640;
    /** The diagnostics terminal keeps at least this height. */
    static final int DIAGNOSTICS_TERMINAL_MIN_HEIGHT_DP = 120;
    /** The diagnostics terminal never takes more than this height. */
    static final int DIAGNOSTICS_TERMINAL_MAX_HEIGHT_DP = 220;

    /**
     * The fixed height of the scrollable command preview.
     *
     * <p>The exact command is always fully present in the block, but the block
     * does not grow the page: it keeps this height and scrolls internally. The
     * primary and cancel actions live in a separate bar below the page scroll.
     */
    static final int COMMAND_PREVIEW_HEIGHT_DP = 160;

    private SetupLayout() {
    }

    /**
     * The tallest a content-sized diagnostics dialog may grow.
     *
     * @param screenHeightPx the current display height in pixels
     * @param density the display density
     * @return the cap in pixels, never above {@link #DIAGNOSTICS_MAX_HEIGHT_DP}
     */
    static int diagnosticsHeightCap(int screenHeightPx, float density) {
        return Math.min((int) (screenHeightPx * DIAGNOSTICS_MAX_HEIGHT_FRACTION),
                px(DIAGNOSTICS_MAX_HEIGHT_DP, density));
    }

    /**
     * The height of the bounded diagnostics terminal inside the dialog.
     *
     * @param dialogCapPx the dialog's height cap in pixels
     * @param density the display density
     * @return the terminal height in pixels
     */
    static int diagnosticsTerminalHeight(int dialogCapPx, float density) {
        return Math.min(px(DIAGNOSTICS_TERMINAL_MAX_HEIGHT_DP, density),
                Math.max(px(DIAGNOSTICS_TERMINAL_MIN_HEIGHT_DP, density),
                        dialogCapPx / 3));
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
