/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import android.content.Context;
import android.graphics.Color;
import android.util.TypedValue;

/**
 * The colours the shared screens draw with.
 *
 * <p>The screens are unbranded: they contain no logo, product colour or agent
 * name. They resolve their colours from the activity theme the consuming app
 * supplied, and a host that wants a different accent can override {@link
 * SetupActivity#setupTheme()} and return {@link #withAccent(int)}.
 *
 * <p>The type is immutable. Every value is an ARGB colour.
 */
public final class SetupTheme {

    private final int background;
    private final int surface;
    private final int text;
    private final int muted;
    private final int accent;
    private final int onAccent;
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
        this.border = border;
        this.ok = ok;
        this.warning = warning;
        this.error = error;
        this.dark = dark;
    }

    /**
     * Resolves the palette from the current activity theme.
     *
     * <p>The standard Android attributes are used, so the host's theme decides
     * the result. A resource that does not resolve falls back to a neutral
     * light or dark value rather than failing the screen.
     *
     * @param context the activity context
     * @return the palette, never {@code null}
     */
    public static SetupTheme from(Context context) {
        int background = color(context, android.R.attr.colorBackground, 0xFFF6F7F9);
        int surface = color(context, android.R.attr.colorBackgroundFloating, 0xFFFFFFFF);
        int text = color(context, android.R.attr.textColorPrimary, 0xFF1B1B1B);
        int muted = color(context, android.R.attr.textColorSecondary, 0xFF5F6368);
        int accent = color(context, android.R.attr.colorAccent, 0xFF2F6FB2);
        int error = color(context, android.R.attr.colorError, 0xFFB3261E);
        boolean dark = luminance(background) < 0.5f;
        int border = blend(muted, surface, dark ? 0.30f : 0.22f);
        int ok = dark ? 0xFF81C784 : 0xFF2E7D32;
        int warning = dark ? 0xFFFFCC80 : 0xFF9A5B00;
        int onAccent = luminance(accent) > 0.55f ? 0xFF101010 : 0xFFFFFFFF;
        return new SetupTheme(background, surface, text, muted, accent, onAccent, border,
                ok, warning, error, dark);
    }

    /**
     * Returns a copy with another accent colour.
     *
     * @param accent the new accent
     * @return a copy, never {@code null}
     */
    public SetupTheme withAccent(int accent) {
        int onAccent = luminance(accent) > 0.55f ? 0xFF101010 : 0xFFFFFFFF;
        return new SetupTheme(background, surface, text, muted, accent, onAccent, border,
                ok, warning, error, dark);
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

    /** @return whether the palette is dark */
    public boolean dark() {
        return dark;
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
        int r = Math.round(Color.red(foreground) * amount + Color.red(background) * inverse);
        int g = Math.round(Color.green(foreground) * amount + Color.green(background) * inverse);
        int b = Math.round(Color.blue(foreground) * amount + Color.blue(background) * inverse);
        return Color.argb(0xFF, r, g, b);
    }

    private static float luminance(int color) {
        return (0.2126f * Color.red(color) + 0.7152f * Color.green(color)
                + 0.0722f * Color.blue(color)) / 255f;
    }
}
