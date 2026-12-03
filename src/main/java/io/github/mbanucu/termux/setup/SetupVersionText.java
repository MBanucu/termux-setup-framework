/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

/**
 * Formats the version and support text shown by the setup screens.
 *
 * <p>The class is pure Java on purpose: the activity resolves resources,
 * {@link android.content.pm.PackageManager} and
 * {@link android.os.Build.VERSION#SDK_INT}, then passes the plain values here.
 * The JVM tests can therefore cover the formatting without an Android runtime.
 *
 * <p>A blank value is rendered as {@link #UNKNOWN}; no value is ever omitted
 * silently. The support block contains only the four fields listed in
 * {@link #supportBlock(String, String, long, String, String, int)}; it never
 * reads a device identifier, an account or command output.
 */
public final class SetupVersionText {

    /** The placeholder used for a value the host could not resolve. */
    public static final String UNKNOWN = "unknown";

    /** The license the framework is published under. */
    public static final String LICENSE = "GPL-3.0-or-later";

    /** The public framework repository shown on the About page. */
    public static final String SOURCE_URL =
            "https://github.com/MBanucu/termux-setup-framework";

    private SetupVersionText() {
    }

    /**
     * Formats an app version as {@code versionName (versionCode)}.
     *
     * @param versionName the PackageManager version name, may be blank
     * @param versionCode the PackageManager version code; negative means unknown
     * @return the display value, never {@code null}
     */
    public static String appVersion(String versionName, long versionCode) {
        String name = known(versionName);
        String code = versionCode < 0 ? UNKNOWN : Long.toString(versionCode);
        if (UNKNOWN.equals(name) && UNKNOWN.equals(code)) {
            return UNKNOWN;
        }
        return name + " (" + code + ")";
    }

    /**
     * Formats the About page version as {@code versionName · build versionCode}.
     *
     * <p>The explicit "build" word separates the PackageManager version code
     * from the version name for a person reading the page. Both parts are still
     * shown when the other one is unknown.
     *
     * @param versionName the PackageManager version name, may be blank
     * @param versionCode the PackageManager version code; negative means unknown
     * @return the display value, never {@code null}
     */
    public static String appVersionWithBuild(String versionName, long versionCode) {
        String name = known(versionName);
        String code = versionCode < 0 ? UNKNOWN : Long.toString(versionCode);
        if (UNKNOWN.equals(name) && UNKNOWN.equals(code)) {
            return UNKNOWN;
        }
        return name + " \u00b7 build " + code;
    }

    /**
     * Formats the framework version, replacing a missing value with
     * {@link #UNKNOWN}.
     *
     * @param version the generated framework version, may be blank
     * @return the display value, never {@code null}
     */
    public static String frameworkVersion(String version) {
        return known(version);
    }

    /**
     * Builds the short support block copied from the About page.
     *
     * <p>The block intentionally has no device identifier, account, command
     * output or secret. It is plain text so a user can paste it into a bug
     * report.
     *
     * @param appLabel the host app label, may be blank
     * @param versionName the PackageManager version name, may be blank
     * @param versionCode the PackageManager version code; negative means unknown
     * @param frameworkVersion the generated framework version, may be blank
     * @param recipeId the recipe id, may be blank
     * @param apiLevel the Android API level; non-positive means unknown
     * @return a four-line support block, never {@code null}
     */
    public static String supportBlock(String appLabel, String versionName, long versionCode,
            String frameworkVersion, String recipeId, int apiLevel) {
        String label = known(appLabel);
        String appVersion = appVersion(versionName, versionCode);
        String app = UNKNOWN.equals(label) && UNKNOWN.equals(appVersion)
                ? UNKNOWN : label + " " + appVersion;
        String api = apiLevel > 0 ? Integer.toString(apiLevel) : UNKNOWN;
        return "App: " + app + "\n"
                + "Framework: " + frameworkVersion(frameworkVersion) + "\n"
                + "Recipe: " + known(recipeId) + "\n"
                + "Android API: " + api;
    }

    private static String known(String value) {
        if (value == null) {
            return UNKNOWN;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? UNKNOWN : trimmed;
    }
}
