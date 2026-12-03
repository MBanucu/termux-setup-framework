/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

/**
 * The measurements the setup screens share.
 *
 * <p>Every page keeps its content in a {@link ContentColumn}: the column takes
 * the available width on a phone and stops at {@link #CONTENT_MAX_WIDTH_DP} on
 * a tablet or in landscape. The page then centres the capped column, so the
 * cards keep a readable measure instead of stretching across the window.
 *
 * <p>The run and result terminals must have the same view width: the result
 * page replays the raw PTY bytes, and a narrower grid wraps them at different
 * cells than the live screen did. Both stages keep the terminal in the content
 * column and use the same side inset, while the result output card may still
 * be full-bleed within that column instead of taking the page inset. The
 * command preview keeps one fixed height on consent and uninstall so neither
 * page grows with the command.
 */
final class SetupLayout {

    /** The standard page inset for HOME and the non-terminal flow content. */
    static final int PAGE_SIDE_INSET_DP = 20;
    /** The widest the page content column grows on a tablet or in landscape. */
    static final int CONTENT_MAX_WIDTH_DP = 600;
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

    /** The navigation menu width on a phone. */
    static final int MENU_PHONE_WIDTH_DP = 320;
    /** The navigation menu width on a tablet. */
    static final int MENU_TABLET_WIDTH_DP = 360;
    /** From this width the menu uses the tablet measurement. */
    static final int MENU_TABLET_MIN_WIDTH_DP = 600;
    /** The menu surface starts this far from the left edge, under the hamburger. */
    static final int MENU_SIDE_MARGIN_DP = 8;
    /** The scrim stays visible on the trailing edge by at least this much. */
    static final int MENU_MIN_TRAILING_GAP_DP = 24;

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
     * The width the page content column gets inside the available window.
     *
     * @param availableWidthPx the window width available to the column
     * @param density the display density
     * @return the column width in pixels, capped at the readable measure
     */
    static int contentColumnWidthPx(int availableWidthPx, float density) {
        return Math.max(0, Math.min(availableWidthPx,
                px(CONTENT_MAX_WIDTH_DP, density)));
    }

    /**
     * The left offset that centres the capped content column.
     *
     * <p>It is zero while the column still fills the window, which keeps a
     * phone portrait page at its existing position.
     *
     * @param availableWidthPx the window width available to the column
     * @param density the display density
     * @return the left offset in pixels
     */
    static int contentColumnLeftPx(int availableWidthPx, float density) {
        return Math.max(0,
                (availableWidthPx - contentColumnWidthPx(availableWidthPx, density)) / 2);
    }

    /**
     * The width of the navigation menu surface.
     *
     * <p>A phone gets a 320dp drawer and a tablet a 360dp one, capped so the
     * scrim remains visible on the right. A narrow window, such as a split
     * screen, keeps a smaller drawer rather than filling the page.
     *
     * @param windowWidthPx the current window width in pixels
     * @param smallestWidthDp the configuration's smallest screen width in dp
     * @param density the display density
     * @return the drawer width in pixels, never negative
     */
    static int menuWidthPx(int windowWidthPx, int smallestWidthDp, float density) {
        int capDp = smallestWidthDp >= MENU_TABLET_MIN_WIDTH_DP
                ? MENU_TABLET_WIDTH_DP : MENU_PHONE_WIDTH_DP;
        int available = windowWidthPx - px(MENU_SIDE_MARGIN_DP, density)
                - px(MENU_MIN_TRAILING_GAP_DP, density);
        return Math.max(0, Math.min(px(capDp, density), available));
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
