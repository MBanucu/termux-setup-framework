/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Checks the palette's error label without an Android runtime.
 *
 * <p>The destructive uninstall button is filled with {@link SetupTheme#error()}
 * and labelled with {@link SetupTheme#onError()}; that pair has to stay at or
 * above the WCAG AA text contrast floor for the default day and night palettes
 * and for light error colours supplied by a host theme. The label is derived
 * from the error fill, not from the accent. The ordinary primary label still
 * follows the accent.
 */
public final class SetupThemePaletteTest {

    /** A light error fill such as a host could resolve from its own theme. */
    private static final int HOST_LIGHT_ERROR = 0xFFF8D7DA;
    /** The platform Material light theme's {@code colorError}. */
    private static final int MATERIAL_LIGHT_ERROR = 0xFFF4511E;

    @Test
    public void defaultDayErrorLabelMeetsTheContrastFloor() {
        SetupTheme theme = SetupTheme.lightPalette(SetupTheme.LIGHT_BACKGROUND,
                SetupTheme.LIGHT_SURFACE, SetupTheme.LIGHT_TEXT, SetupTheme.LIGHT_MUTED,
                SetupTheme.LIGHT_ACCENT, SetupTheme.LIGHT_ERROR);

        assertEquals(SetupTheme.LIGHT_ERROR, theme.error());
        assertEquals(SetupTheme.LIGHT_ON_ACCENT, theme.onError());
        assertContrast(theme.onError(), theme.error(), "day error");
    }

    @Test
    public void defaultNightErrorLabelMeetsTheContrastFloor() {
        SetupTheme theme = SetupTheme.nightPalette(SetupTheme.NIGHT_ACCENT);

        assertEquals(SetupTheme.NIGHT_ERROR, theme.error());
        assertEquals(SetupTheme.DARK_ON_ACCENT, theme.onError());
        assertContrast(theme.onError(), theme.error(), "night error");
    }

    @Test
    public void hostLightErrorLabelMeetsTheContrastFloor() {
        // The host resolves a pale error colour; the darker label has to win
        // even though it does not follow the accent.
        SetupTheme theme = theme(HOST_LIGHT_ERROR, SetupTheme.DARK_ON_ACCENT);

        assertEquals(SetupTheme.DARK_ON_ACCENT, theme.onError());
        assertContrast(theme.onError(), theme.error(), "host light error");
    }

    @Test
    public void liftedHostLightErrorKeepsAReadableLabel() {
        // The palette lifts a pale host colour until the fill itself meets the
        // text floor; the label is then derived from the lifted fill.
        SetupTheme theme = SetupTheme.lightPalette(SetupTheme.LIGHT_BACKGROUND,
                SetupTheme.LIGHT_SURFACE, SetupTheme.LIGHT_TEXT, SetupTheme.LIGHT_MUTED,
                SetupTheme.LIGHT_ACCENT, HOST_LIGHT_ERROR);

        assertTrue("the pale host error was not lifted",
                theme.error() != HOST_LIGHT_ERROR);
        assertEquals(SetupTheme.onColor(theme.error()), theme.onError());
        assertContrast(theme.onError(), theme.error(), "lifted host light error");
    }

    @Test
    public void materialLightErrorLabelMeetsTheContrastFloor() {
        // The platform Material colorError is a mid-tone orange, so the
        // darker label wins on contrast even though the fill is fairly light.
        SetupTheme theme = theme(MATERIAL_LIGHT_ERROR, SetupTheme.LIGHT_ON_ACCENT);

        assertEquals(SetupTheme.DARK_ON_ACCENT, theme.onError());
        assertContrast(theme.onError(), theme.error(), "material light error");
    }

    @Test
    public void errorLabelDoesNotFollowTheAccentLabel() {
        // A theme with a light accent gets a dark accent label, but the light
        // error fill still needs the light label.
        SetupTheme theme = theme(SetupTheme.LIGHT_ERROR, SetupTheme.DARK_ON_ACCENT);

        assertEquals(SetupTheme.DARK_ON_ACCENT, theme.onAccent());
        assertEquals(SetupTheme.LIGHT_ON_ACCENT, theme.onError());
        assertContrast(theme.onError(), theme.error(), "error");
    }

    @Test
    public void withAccentKeepsTheErrorLabel() {
        SetupTheme original = theme(SetupTheme.LIGHT_ERROR, SetupTheme.LIGHT_ON_ACCENT);
        SetupTheme changed = original.withAccent(0xFF000000);

        assertEquals(original.onError(), changed.onError());
        assertContrast(changed.onError(), changed.error(), "error");
    }

    @Test
    public void ordinaryPrimaryLabelStillFollowsTheAccent() {
        SetupTheme theme = theme(SetupTheme.LIGHT_ERROR, SetupTheme.LIGHT_ON_ACCENT);

        assertEquals(SetupTheme.LIGHT_ON_ACCENT, theme.onAccent());
        assertEquals(SetupTheme.onColor(theme.accent()), theme.onAccent());
        assertContrast(theme.onAccent(), theme.accent(), "accent");
    }

    private static SetupTheme theme(int error, int onAccent) {
        return new SetupTheme(SetupTheme.LIGHT_BACKGROUND, SetupTheme.LIGHT_SURFACE,
                SetupTheme.LIGHT_TEXT, SetupTheme.LIGHT_MUTED, SetupTheme.LIGHT_ACCENT,
                onAccent, SetupTheme.LIGHT_BORDER, SetupTheme.LIGHT_OK,
                SetupTheme.LIGHT_WARNING, error, false);
    }

    private static void assertContrast(int foreground, int background, String label) {
        float ratio = SetupTheme.contrastRatio(foreground, background);
        assertTrue(label + " contrast " + ratio + " is below "
                + SetupTheme.MIN_TEXT_CONTRAST, ratio >= SetupTheme.MIN_TEXT_CONTRAST);
    }
}
