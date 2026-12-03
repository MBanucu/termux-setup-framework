/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.Objects;

/**
 * The common result of running an agent's check command.
 *
 * <p>Every consuming app renders this same model, so a status card does not
 * depend on the agent. The fields are deliberately free-form where installers
 * differ: {@link #packageState()} carries the package or repository state and
 * {@link #runtimeState()} carries an agent runtime detail such as a shim or
 * compatibility layer. A check that cannot produce a status returns the raw
 * output with {@link #installed()} false and an explanation in {@link
 * #lastError()}.
 *
 * <p>Use {@link SetupStatusParser#parse(String, long)} to build a status from
 * the line-oriented check output documented in the README. Instances are
 * immutable.
 *
 * <p>A status carries the time its check ran. The shared screens treat a status
 * older than {@link #STALE_AFTER_MILLIS} as stale and offer a fresh check beside
 * it instead of silently presenting old state as current.
 */
public final class SetupStatus {

    /**
     * How long a status remains fresh before the shared screens offer a new
     * check. Fifteen minutes is short enough to catch a package removed in
     * Termux and long enough not to nag during ordinary navigation.
     */
    public static final long STALE_AFTER_MILLIS = 15L * 60L * 1000L;

    private final boolean installed;
    private final String version;
    private final String packageState;
    private final String runtimeState;
    private final String lastError;
    private final String rawOutput;
    private final long checkedAtEpochMillis;

    /**
     * Creates a status value.
     *
     * @param installed whether the check found a usable installation
     * @param version the installed version, or {@code null} when unknown
     * @param packageState the package or repository state, or {@code null}
     * @param runtimeState the agent runtime state, or {@code null}
     * @param lastError the last error, or {@code null} when there is none
     * @param rawOutput the check output, never {@code null}
     * @param checkedAtEpochMillis when the check ran, in epoch milliseconds
     */
    public SetupStatus(boolean installed, String version, String packageState,
            String runtimeState, String lastError, String rawOutput,
            long checkedAtEpochMillis) {
        this.installed = installed;
        this.version = version;
        this.packageState = packageState;
        this.runtimeState = runtimeState;
        this.lastError = lastError;
        this.rawOutput = rawOutput == null ? "" : rawOutput;
        this.checkedAtEpochMillis = checkedAtEpochMillis;
    }

    /**
     * A successful status with no error.
     *
     * @param version the installed version, or {@code null}
     * @param packageState the package or repository state, or {@code null}
     * @param runtimeState the runtime state, or {@code null}
     * @param rawOutput the check output
     * @param checkedAtEpochMillis when the check ran, in epoch milliseconds
     * @return a status with {@link #installed()} true
     */
    public static SetupStatus installed(String version, String packageState,
            String runtimeState, String rawOutput, long checkedAtEpochMillis) {
        return new SetupStatus(true, version, packageState, runtimeState, null, rawOutput,
                checkedAtEpochMillis);
    }

    /**
     * A failed check with an explanation.
     *
     * @param lastError why the check could not confirm an installation
     * @param rawOutput the check output
     * @param checkedAtEpochMillis when the check ran, in epoch milliseconds
     * @return a status with {@link #installed()} false
     */
    public static SetupStatus failed(String lastError, String rawOutput,
            long checkedAtEpochMillis) {
        return new SetupStatus(false, null, null, null, lastError, rawOutput,
                checkedAtEpochMillis);
    }

    /**
     * Whether the check found a usable installation.
     *
     * @return {@code true} when the agent is installed
     */
    public boolean installed() {
        return installed;
    }

    /**
     * The installed version.
     *
     * @return the version, or {@code null} when the check did not report one
     */
    public String version() {
        return version;
    }

    /**
     * The package or repository state reported by the check.
     *
     * @return the state, or {@code null} when the check did not report one
     */
    public String packageState() {
        return packageState;
    }

    /**
     * The agent runtime state reported by the check.
     *
     * @return the state, or {@code null} when the check did not report one
     */
    public String runtimeState() {
        return runtimeState;
    }

    /**
     * The last error reported by the check.
     *
     * @return the error, or {@code null} when the check succeeded
     */
    public String lastError() {
        return lastError;
    }

    /**
     * The raw check output, for the read-only log pane.
     *
     * @return the output, never {@code null}
     */
    public String rawOutput() {
        return rawOutput;
    }

    /**
     * When the check ran, in epoch milliseconds.
     *
     * @return the check time
     */
    public long checkedAtEpochMillis() {
        return checkedAtEpochMillis;
    }

    /**
     * Whether the check is older than the shared screens' freshness window.
     *
     * <p>A future timestamp, for example after a manual clock change, is not
     * stale. The comparison is deliberately strict: a status exactly
     * {@link #STALE_AFTER_MILLIS} old is still fresh.
     *
     * @param nowEpochMillis the current time in epoch milliseconds
     * @return {@code true} when the check is older than
     *     {@link #STALE_AFTER_MILLIS}
     */
    public boolean isStale(long nowEpochMillis) {
        return nowEpochMillis - checkedAtEpochMillis > STALE_AFTER_MILLIS;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SetupStatus)) {
            return false;
        }
        SetupStatus that = (SetupStatus) other;
        return installed == that.installed
                && checkedAtEpochMillis == that.checkedAtEpochMillis
                && Objects.equals(version, that.version)
                && Objects.equals(packageState, that.packageState)
                && Objects.equals(runtimeState, that.runtimeState)
                && Objects.equals(lastError, that.lastError)
                && rawOutput.equals(that.rawOutput);
    }

    @Override
    public int hashCode() {
        return Objects.hash(installed, version, packageState, runtimeState, lastError,
                rawOutput, checkedAtEpochMillis);
    }

    @Override
    public String toString() {
        return "SetupStatus{installed=" + installed + ", version='" + version
                + "', packageState='" + packageState + "', runtimeState='" + runtimeState
                + "', lastError='" + lastError + "', checkedAtEpochMillis="
                + checkedAtEpochMillis + "}";
    }
}
