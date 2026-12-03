/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Parses the structured output of an agent's check command into a {@link
 * SetupStatus}.
 *
 * <p>The format is line-oriented and shell friendly. Each recognized line is
 * {@code KEY=value}; unknown lines are kept only in {@link
 * SetupStatus#rawOutput()} so an installer can print progress freely. The keys
 * are:
 *
 * <pre>
 * SETUP_INSTALLED=true|false
 * SETUP_VERSION=1.2.3
 * SETUP_PACKAGE=installed
 * SETUP_RUNTIME=ready
 * SETUP_ERROR=optional explanation
 * </pre>
 *
 * <p>{@code SETUP_INSTALLED} is the only required key. A missing or
 * unrecognized value means not installed, which is the safe default for a
 * status card. Empty values become {@code null}; ANSI colour sequences and
 * trailing carriage returns are ignored.
 */
public final class SetupStatusParser {

    /** The key that says whether the agent is installed. */
    public static final String KEY_INSTALLED = "SETUP_INSTALLED";

    /** The key that carries the installed version. */
    public static final String KEY_VERSION = "SETUP_VERSION";

    /** The key that carries the package or repository state. */
    public static final String KEY_PACKAGE = "SETUP_PACKAGE";

    /** The key that carries the agent runtime state. */
    public static final String KEY_RUNTIME = "SETUP_RUNTIME";

    /** The key that carries the last error. */
    public static final String KEY_ERROR = "SETUP_ERROR";

    private static final Pattern ANSI_ESCAPE = Pattern.compile("\u001B\\[[0-9;]*[A-Za-z]");

    private SetupStatusParser() {
    }

    /**
     * Parses check output.
     *
     * @param checkOutput the command output, possibly {@code null}
     * @param checkedAtEpochMillis when the check ran, in epoch milliseconds
     * @return the parsed status, never {@code null}
     */
    public static SetupStatus parse(String checkOutput, long checkedAtEpochMillis) {
        String raw = checkOutput == null ? "" : checkOutput;
        String installed = null;
        String version = null;
        String packageState = null;
        String runtimeState = null;
        String error = null;

        for (String line : raw.split("\\r\\n|\\r|\\n", -1)) {
            String clean = ANSI_ESCAPE.matcher(line).replaceAll("").trim();
            int equals = clean.indexOf('=');
            if (equals <= 0) {
                continue;
            }
            String key = clean.substring(0, equals).trim().toUpperCase(Locale.ROOT);
            String value = clean.substring(equals + 1).trim();
            switch (key) {
                case KEY_INSTALLED:
                    installed = value;
                    break;
                case KEY_VERSION:
                    version = emptyToNull(value);
                    break;
                case KEY_PACKAGE:
                    packageState = emptyToNull(value);
                    break;
                case KEY_RUNTIME:
                    runtimeState = emptyToNull(value);
                    break;
                case KEY_ERROR:
                    error = emptyToNull(value);
                    break;
                default:
                    // Unknown output belongs to rawOutput, not the model.
                    break;
            }
        }

        return new SetupStatus(isTrue(installed), version, packageState, runtimeState, error,
                raw, checkedAtEpochMillis);
    }

    /**
     * Whether every non-blank line is a recognized status key.
     *
     * <p>The result screen uses this to omit a raw pane that would only repeat
     * what the parsed status card already shows. ANSI colour sequences, bare
     * carriage returns and surrounding whitespace are ignored like in {@link
     * #parse(String, long)}. An unknown key or any other text makes the output
     * non-redundant, because the parser kept it only in the raw output.
     *
     * @param output the check output, possibly {@code null}
     * @return {@code true} when the output has at least one status key and no
     *     other content
     */
    static boolean isStatusOnly(String output) {
        if (output == null) {
            return false;
        }
        boolean sawStatusKey = false;
        for (String line : output.split("\\r\\n|\\r|\\n", -1)) {
            String clean = ANSI_ESCAPE.matcher(line).replaceAll("").trim();
            if (clean.isEmpty()) {
                continue;
            }
            int equals = clean.indexOf('=');
            if (equals <= 0) {
                return false;
            }
            String key = clean.substring(0, equals).trim().toUpperCase(Locale.ROOT);
            switch (key) {
                case KEY_INSTALLED:
                case KEY_VERSION:
                case KEY_PACKAGE:
                case KEY_RUNTIME:
                case KEY_ERROR:
                    sawStatusKey = true;
                    break;
                default:
                    return false;
            }
        }
        return sawStatusKey;
    }

    private static boolean isTrue(String value) {
        if (value == null) {
            return false;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return normalized.equals("true") || normalized.equals("yes") || normalized.equals("1");
    }

    private static String emptyToNull(String value) {
        return value.isEmpty() ? null : value;
    }
}
