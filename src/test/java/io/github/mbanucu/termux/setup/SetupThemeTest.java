/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Checks the palettes' contrast contract without an Android runtime.
 *
 * <p>The night palette has to stay readable even when the host accent is the
 * black primary colour both consumer apps use. The day palette has to keep the
 * same guarantee for a host accent that is too light for its background.
 */
public final class SetupThemeTest {

    private static SetupTheme day() {
        return SetupTheme.lightPalette(SetupTheme.LIGHT_BACKGROUND, SetupTheme.LIGHT_SURFACE,
                SetupTheme.LIGHT_TEXT, SetupTheme.LIGHT_MUTED, SetupTheme.LIGHT_ACCENT,
                SetupTheme.LIGHT_ERROR);
    }

    @Test
    public void dayPaletteMeetsItsContrastContract() {
        SetupTheme theme = day();

        assertTrue(!theme.dark());
        assertEquals(SetupTheme.LIGHT_BACKGROUND, theme.background());
        assertEquals(SetupTheme.LIGHT_SURFACE, theme.surface());
        assertEquals(SetupTheme.LIGHT_TEXT, theme.text());
        assertEquals(SetupTheme.LIGHT_MUTED, theme.muted());
        assertEquals(SetupTheme.LIGHT_ACCENT, theme.accent());
        assertEquals(SetupTheme.LIGHT_ON_ACCENT, theme.onAccent());
        assertEquals(SetupTheme.LIGHT_BORDER, theme.border());
        assertEquals(SetupTheme.LIGHT_OK, theme.ok());
        assertEquals(SetupTheme.LIGHT_WARNING, theme.warning());
        assertEquals(SetupTheme.LIGHT_ERROR, theme.error());
        assertReadable(theme);
    }

    @Test
    public void nightPaletteMeetsItsContrastContract() {
        SetupTheme theme = SetupTheme.nightPalette(SetupTheme.NIGHT_ACCENT);

        assertTrue(theme.dark());
        assertEquals(SetupTheme.NIGHT_BACKGROUND, theme.background());
        assertEquals(SetupTheme.NIGHT_SURFACE, theme.surface());
        assertEquals(SetupTheme.NIGHT_TEXT, theme.text());
        assertEquals(SetupTheme.NIGHT_MUTED, theme.muted());
        assertEquals(SetupTheme.NIGHT_BORDER, theme.border());
        assertEquals(SetupTheme.NIGHT_OK, theme.ok());
        assertEquals(SetupTheme.NIGHT_WARNING, theme.warning());
        assertEquals(SetupTheme.NIGHT_ERROR, theme.error());
        assertEquals(SetupTheme.NIGHT_ACCENT, theme.accent());
        assertEquals(SetupTheme.DARK_ON_ACCENT, theme.onAccent());
        assertReadable(theme);
    }

    @Test
    public void blackPrimaryStaysReadableOnTheNightPalette() {
        SetupTheme theme = SetupTheme.nightPalette(0xFF000000);

        assertNotEquals(0xFF000000, theme.accent());
        assertTrue("the primary must stand out from the page",
                SetupTheme.contrastRatio(theme.accent(), theme.background())
                        >= SetupTheme.MIN_TEXT_CONTRAST);
        assertTrue("the primary label must stay readable",
                SetupTheme.contrastRatio(theme.onAccent(), theme.accent())
                        >= SetupTheme.MIN_TEXT_CONTRAST);
    }

    @Test
    public void tooLightAccentIsDarkenedForTheDayPalette() {
        SetupTheme theme = SetupTheme.lightPalette(SetupTheme.LIGHT_BACKGROUND,
                SetupTheme.LIGHT_SURFACE, SetupTheme.LIGHT_TEXT, SetupTheme.LIGHT_MUTED,
                0xFFFFF59D, SetupTheme.LIGHT_ERROR);

        assertNotEquals(0xFFFFF59D, theme.accent());
        assertReadable(theme);
    }

    @Test
    public void withAccentKeepsTheResolvedBackgroundAndContrast() {
        SetupTheme night = SetupTheme.nightPalette(SetupTheme.NIGHT_ACCENT);
        SetupTheme changed = night.withAccent(0xFF000000);

        assertEquals(night.background(), changed.background());
        assertEquals(night.surface(), changed.surface());
        assertEquals(night.dark(), changed.dark());
        assertReadable(changed);
    }

    @Test
    public void borderMeetsTheNonTextContrast() {
        for (SetupTheme theme : new SetupTheme[] {
                day(), SetupTheme.nightPalette(SetupTheme.NIGHT_ACCENT)}) {
            assertTrue("border on background",
                    SetupTheme.contrastRatio(theme.border(), theme.background())
                            >= SetupTheme.MIN_UI_CONTRAST);
            assertTrue("border on surface",
                    SetupTheme.contrastRatio(theme.border(), theme.surface())
                            >= SetupTheme.MIN_UI_CONTRAST);
        }
    }

    @Test
    public void onColorPicksTheHigherContrast() {
        for (int fill : new int[] {
                0xFF000000, 0xFFFFFFFF, SetupTheme.NIGHT_ACCENT,
                SetupTheme.LIGHT_ACCENT, 0xFF2F8F5B, 0xFF777777}) {
            int on = SetupTheme.onColor(fill);
            int other = on == 0xFFFFFFFF ? SetupTheme.DARK_ON_ACCENT
                    : SetupTheme.LIGHT_ON_ACCENT;
            assertTrue("on-colour for " + Integer.toHexString(fill),
                    SetupTheme.contrastRatio(on, fill)
                            >= SetupTheme.contrastRatio(other, fill));
        }
    }

    @Test
    public void adjustedAccentStopsAtTheContrastThreshold() {
        SetupTheme day = SetupTheme.lightPalette(SetupTheme.LIGHT_BACKGROUND,
                SetupTheme.LIGHT_SURFACE, SetupTheme.LIGHT_TEXT, SetupTheme.LIGHT_MUTED,
                0xFFFFF59D, SetupTheme.LIGHT_ERROR);
        SetupTheme night = SetupTheme.nightPalette(0xFF000000);

        assertTrue("the day accent is darkened, not turned black",
                SetupTheme.contrastRatio(day.accent(), day.background()) < 6f);
        assertTrue("the night accent is lightened, not turned white",
                SetupTheme.contrastRatio(night.accent(), night.background()) < 6f);
        assertNotEquals(0xFF000000, day.accent());
        assertNotEquals(0xFFFFFFFF, night.accent());
    }

    private static void assertReadable(SetupTheme theme) {
        assertForeground(theme, theme.text(), "text");
        assertForeground(theme, theme.muted(), "muted");
        assertForeground(theme, theme.accent(), "accent");
        assertForeground(theme, theme.ok(), "ok");
        assertForeground(theme, theme.warning(), "warning");
        assertForeground(theme, theme.error(), "error");
        assertTrue("onAccent",
                SetupTheme.contrastRatio(theme.onAccent(), theme.accent())
                        >= SetupTheme.MIN_TEXT_CONTRAST);
    }

    private static void assertForeground(SetupTheme theme, int colour, String label) {
        assertTrue(label + " on background",
                SetupTheme.contrastRatio(colour, theme.background())
                        >= SetupTheme.MIN_TEXT_CONTRAST);
        assertTrue(label + " on surface",
                SetupTheme.contrastRatio(colour, theme.surface())
                        >= SetupTheme.MIN_TEXT_CONTRAST);
    }
}
