/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import android.content.Context;
import android.content.res.Configuration;
import android.util.TypedValue;

/**
 * The colours the shared screens draw with.
 *
 * <p>The screens are unbranded: they contain no logo, product colour or agent
 * name. They resolve their colours from the activity theme the consuming app
 * supplied, and a host that wants a different accent can override {@link
 * SetupActivity#setupTheme()} and return {@link #withAccent(int)}.
 *
 * <p>The palette follows the system night mode. When the current {@code uiMode}
 * is {@link Configuration#UI_MODE_NIGHT_YES}, the fixed night palette below is
 * used so a host with a light-only activity theme still gets dark screens. A
 * host that already uses a dark theme is detected from its background colour as
 * well. Switching the system theme recreates the activity, which resolves the
 * palette again.
 *
 * <p>Text and status colours are kept at a readable contrast on both the page
 * background and the card surface. A host accent that is too dark or too light
 * for the resolved background is lifted toward white or black until it reaches
 * that contrast; the primary button's label is then the darker or lighter of
 * the two on-colours, whichever contrasts more. The destructive action's label
 * is picked the same way from the error fill.
 *
 * <p>The type is immutable. Every value is an ARGB colour.
 */
public final class SetupTheme {

    /** The minimum contrast for body, muted, status and accent text. */
    static final float MIN_TEXT_CONTRAST = 4.5f;
    /** The minimum contrast for borders and other non-text UI boundaries. */
    static final float MIN_UI_CONTRAST = 3.0f;

    static final int LIGHT_BACKGROUND = 0xFFF6F7F9;
    static final int LIGHT_SURFACE = 0xFFFFFFFF;
    static final int LIGHT_TEXT = 0xFF1B1B1B;
    static final int LIGHT_MUTED = 0xFF5F6368;
    static final int LIGHT_BORDER = 0xFF858D96;
    static final int LIGHT_ACCENT = 0xFF2F6FB2;
    static final int LIGHT_OK = 0xFF2E7D32;
    static final int LIGHT_WARNING = 0xFF9A5B00;
    static final int LIGHT_ERROR = 0xFFB3261E;

    static final int NIGHT_BACKGROUND = 0xFF101418;
    static final int NIGHT_SURFACE = 0xFF181D23;
    static final int NIGHT_TEXT = 0xFFF2F4F6;
    static final int NIGHT_MUTED = 0xFFB8C0C9;
    static final int NIGHT_BORDER = 0xFF606C7C;
    static final int NIGHT_ACCENT = 0xFF8AB4F8;
    static final int NIGHT_OK = 0xFF7FD18B;
    static final int NIGHT_WARNING = 0xFFFFCC80;
    static final int NIGHT_ERROR = 0xFFFF9A8F;
    static final int DARK_ON_ACCENT = 0xFF101418;
    static final int LIGHT_ON_ACCENT = 0xFFFFFFFF;

    private final int background;
    private final int surface;
    private final int text;
    private final int muted;
    private final int accent;
    private final int onAccent;
    private final int onError;
    private final int border;
    private final int ok;
    private final int warning;
    private final int error;
    private final boolean dark;

    /**
     * Creates a theme.
     *
     * @param background the page background
     * @param surface the card and secondary-button background
     * @param text the primary text colour
     * @param muted the secondary text colour
     * @param accent the primary action colour
     * @param onAccent the text colour on the accent
     * @param border the hairline around cards and secondary buttons
     * @param ok the ready/success colour
     * @param warning the unknown/caution colour
     * @param error the missing/failure colour
     * @param dark whether the palette is dark
     */
    public SetupTheme(int background, int surface, int text, int muted, int accent,
            int onAccent, int border, int ok, int warning, int error, boolean dark) {
        this.background = background;
        this.surface = surface;
        this.text = text;
        this.muted = muted;
        this.accent = accent;
        this.onAccent = onAccent;
        this.onError = onColor(error);
        this.border = border;
        this.ok = ok;
        this.warning = warning;
        this.error = error;
        this.dark = dark;
    }

    /**
     * Resolves the palette from the current activity theme and night mode.
     *
     * <p>The standard Android attributes are used in the day palette, so the
     * host's theme decides the result; a resource that does not resolve falls
     * back to a neutral value rather than failing the screen. The night palette
     * is fixed and only takes the host accent, which is kept legible.
     *
     * @param context the activity context
     * @return the palette, never {@code null}
     */
    public static SetupTheme from(Context context) {
        int background = color(context, android.R.attr.colorBackground, LIGHT_BACKGROUND);
        int accent = color(context, android.R.attr.colorAccent,
                isNight(context) ? NIGHT_ACCENT : LIGHT_ACCENT);
        if (isNight(context) || relativeLuminance(background) < 0.5f) {
            return nightPalette(accent);
        }

        int surface = color(context, android.R.attr.colorBackgroundFloating, LIGHT_SURFACE);
        int text = color(context, android.R.attr.textColorPrimary, LIGHT_TEXT);
        int muted = color(context, android.R.attr.textColorSecondary, LIGHT_MUTED);
        int error = color(context, android.R.attr.colorError, LIGHT_ERROR);
        return lightPalette(background, surface, text, muted, accent, error);
    }

    /**
     * Builds the day palette from resolved host colours.
     *
     * <p>Package-private so the JVM tests can check the contrast contract
     * without an Android runtime.
     */
    static SetupTheme lightPalette(int background, int surface, int text, int muted,
            int accent, int error) {
        int readableText = ensureContrast(text, background, surface, MIN_TEXT_CONTRAST);
        int readableMuted = ensureContrast(muted, background, surface, MIN_TEXT_CONTRAST);
        int readableAccent = ensureContrast(accent, background, surface, MIN_TEXT_CONTRAST);
        int readableError = ensureContrast(error, background, surface, MIN_TEXT_CONTRAST);
        int readableBorder = ensureContrast(LIGHT_BORDER, background, surface, MIN_UI_CONTRAST);
        int readableOk = ensureContrast(LIGHT_OK, background, surface, MIN_TEXT_CONTRAST);
        int readableWarning = ensureContrast(LIGHT_WARNING, background, surface,
                MIN_TEXT_CONTRAST);
        return new SetupTheme(background, surface, readableText, readableMuted,
                readableAccent, onColor(readableAccent), readableBorder, readableOk,
                readableWarning, readableError, false);
    }

    /**
     * Builds the fixed night palette and lifts the host accent if needed.
     *
     * <p>Package-private so the JVM tests can check the contrast contract
     * without an Android runtime.
     */
    static SetupTheme nightPalette(int hostAccent) {
        int accent = ensureContrast(hostAccent, NIGHT_BACKGROUND, NIGHT_SURFACE,
                MIN_TEXT_CONTRAST);
        return new SetupTheme(NIGHT_BACKGROUND, NIGHT_SURFACE, NIGHT_TEXT, NIGHT_MUTED,
                accent, onColor(accent), NIGHT_BORDER, NIGHT_OK, NIGHT_WARNING,
                NIGHT_ERROR, true);
    }

    /**
     * Returns a copy with another accent colour.
     *
     * <p>The accent is kept legible on the page background and card surface; a
     * colour that is too dark or too light is moved toward white or black. This
     * keeps a black primary button from disappearing on the night background.
     *
     * @param accent the new accent
     * @return a copy, never {@code null}
     */
    public SetupTheme withAccent(int accent) {
        int readable = ensureContrast(accent, background, surface, MIN_TEXT_CONTRAST);
        return new SetupTheme(background, surface, text, muted, readable,
                onColor(readable), border, ok, warning, error, dark);
    }

    /** @return the page background */
    public int background() {
        return background;
    }

    /** @return the card and secondary-button background */
    public int surface() {
        return surface;
    }

    /** @return the primary text colour */
    public int text() {
        return text;
    }

    /** @return the secondary text colour */
    public int muted() {
        return muted;
    }

    /** @return the primary action colour */
    public int accent() {
        return accent;
    }

    /** @return the text colour on the accent */
    public int onAccent() {
        return onAccent;
    }

    /** @return the hairline around cards and secondary buttons */
    public int border() {
        return border;
    }

    /** @return the ready/success colour */
    public int ok() {
        return ok;
    }

    /** @return the unknown/caution colour */
    public int warning() {
        return warning;
    }

    /** @return the missing/failure colour */
    public int error() {
        return error;
    }

    /** @return the text colour on the error fill */
    public int onError() {
        return onError;
    }

    /** @return whether the palette is dark */
    public boolean dark() {
        return dark;
    }

    private static boolean isNight(Context context) {
        int mode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int color(Context context, int attribute, int fallback) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(attribute, value, true)) {
            if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT
                    && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return value.data;
            }
            if (value.resourceId != 0) {
                return context.getColor(value.resourceId);
            }
        }
        return fallback;
    }

    private static int blend(int foreground, int background, float amount) {
        float inverse = 1f - amount;
        int r = Math.round(((foreground >> 16) & 0xFF) * amount
                + ((background >> 16) & 0xFF) * inverse);
        int g = Math.round(((foreground >> 8) & 0xFF) * amount
                + ((background >> 8) & 0xFF) * inverse);
        int b = Math.round((foreground & 0xFF) * amount
                + (background & 0xFF) * inverse);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /**
     * Moves a foreground toward white or black until it reaches a minimum
     * contrast on both surfaces.
     */
    static int ensureContrast(int foreground, int background, int surface, float minimum) {
        if (contrastRatio(foreground, background) >= minimum
                && contrastRatio(foreground, surface) >= minimum) {
            return foreground;
        }
        int target = relativeLuminance(background) < 0.5f ? 0xFFFFFFFF : 0xFF000000;
        // blend(target, foreground, 0) is the host colour and 1 is the target,
        // so the search keeps the smallest move that satisfies the contract.
        float failing = 0f;
        float passing = 1f;
        for (int i = 0; i < 20; i++) {
            float mid = (failing + passing) / 2f;
            int candidate = blend(target, foreground, mid);
            if (contrastRatio(candidate, background) >= minimum
                    && contrastRatio(candidate, surface) >= minimum) {
                passing = mid;
            } else {
                failing = mid;
            }
        }
        return blend(target, foreground, passing);
    }

    /** The text colour with the higher contrast on the supplied fill. */
    static int onColor(int fill) {
        return contrastRatio(LIGHT_ON_ACCENT, fill) >= contrastRatio(DARK_ON_ACCENT, fill)
                ? LIGHT_ON_ACCENT : DARK_ON_ACCENT;
    }

    /** The WCAG 2 contrast ratio between two opaque colours. */
    static float contrastRatio(int first, int second) {
        float a = relativeLuminance(first);
        float b = relativeLuminance(second);
        float lighter = Math.max(a, b);
        float darker = Math.min(a, b);
        return (lighter + 0.05f) / (darker + 0.05f);
    }

    /** The WCAG 2 relative luminance of an opaque colour. */
    static float relativeLuminance(int color) {
        return 0.2126f * linear((color >> 16) & 0xFF)
                + 0.7152f * linear((color >> 8) & 0xFF)
                + 0.0722f * linear(color & 0xFF);
    }

    private static float linear(int channel) {
        float value = channel / 255f;
        return value <= 0.04045f
                ? value / 12.92f
                : (float) Math.pow((value + 0.055f) / 1.055f, 2.4);
    }
}
