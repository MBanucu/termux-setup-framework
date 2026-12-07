/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import io.github.mbanucu.termux.TermuxContract;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Checks the Termux facts that have to be true before the first command runs.
 *
 * <p>The preflight has three checks and reports a typed result for each:
 *
 * <ul>
 *   <li>Termux is installed and visible to this app;</li>
 *   <li>this app holds {@code com.termux.permission.RUN_COMMAND};</li>
 *   <li>whether {@code allow-external-apps} is known to be enabled.</li>
 * </ul>
 *
 * <p>The last check is deliberately not guessed. Termux stores
 * {@code allow-external-apps} in its private home, which no other app can read.
 * A probe may report {@link AllowExternalApps#ALLOWED} or {@link
 * AllowExternalApps#NOT_ALLOWED} when the host has another trustworthy source,
 * but the default answer is {@link AllowExternalApps#UNKNOWN}. Unknown does not
 * block the flow: the first command is the only reliable test, and its failure
 * is explained with the exact setting to change.
 *
 * <p>All probes are injectable, so the JVM tests exercise every combination
 * without a device. The Android probes live in {@link AndroidTermuxProbes} in
 * the AAR; this class stays free of Android imports.
 */
public final class TermuxPreflight {

    /** One check in the preflight report. */
    public enum Check {
        /** Whether Termux is installed and visible to this app. */
        TERMUX_INSTALLED,
        /** Whether this app holds Termux's RUN_COMMAND permission. */
        RUN_COMMAND_PERMISSION,
        /** Whether allow-external-apps is known to be enabled. */
        ALLOW_EXTERNAL_APPS
    }

    /** The outcome of one check. */
    public enum State {
        /** The check passed. */
        OK,
        /** The check failed and the flow cannot send a command until it is fixed. */
        MISSING,
        /** The check cannot be answered from this app; the user may still proceed. */
        UNKNOWN
    }

    /** What a probe knows about Termux's private allow-external-apps setting. */
    public enum AllowExternalApps {
        /** The host has a trustworthy source that says the setting is enabled. */
        ALLOWED,
        /** The host has a trustworthy source that says the setting is disabled. */
        NOT_ALLOWED,
        /** No app can read Termux's private properties file; this is the default. */
        UNKNOWN
    }

    /**
     * The device facts the preflight needs.
     *
     * <p>Implementations must not read Termux's private files. The Android
     * implementation uses {@code PackageManager}; tests use a fake.
     */
    public interface Probes {

        /** @return whether Termux is installed and visible to this app */
        boolean isTermuxInstalled();

        /** @return whether this app holds Termux's RUN_COMMAND permission */
        boolean isRunCommandPermissionGranted();

        /**
         * What the host knows about {@code allow-external-apps}.
         *
         * <p>The default is {@link AllowExternalApps#UNKNOWN}: another app cannot
         * read Termux's private properties file. A host that has the user's own
         * copy of the file may override this, but must not present a guess as a
         * verified setting.
         *
         * @return the known state, never {@code null}
         */
        default AllowExternalApps allowExternalApps() {
            return AllowExternalApps.UNKNOWN;
        }
    }

    /** The typed result of one check. */
    public static final class Result {

        private final Check check;
        private final State state;
        private final String detail;
        private final String remediation;

        /**
         * Creates a result.
         *
         * @param check the check this result belongs to
         * @param state the typed outcome
         * @param detail a short explanation for the status card
         * @param remediation what the user can do, or an empty string when the
         *     check passed
         */
        public Result(Check check, State state, String detail, String remediation) {
            this.check = Objects.requireNonNull(check, "check");
            this.state = Objects.requireNonNull(state, "state");
            this.detail = detail == null ? "" : detail;
            this.remediation = remediation == null ? "" : remediation;
        }

        /** @return the check this result belongs to */
        public Check check() {
            return check;
        }

        /** @return the typed outcome */
        public State state() {
            return state;
        }

        /** @return {@code true} when the check passed */
        public boolean ok() {
            return state == State.OK;
        }

        /** @return a short explanation for the status card, never {@code null} */
        public String detail() {
            return detail;
        }

        /** @return what the user can do, or an empty string when the check passed */
        public String remediation() {
            return remediation;
        }

        @Override
        public String toString() {
            return "Result{check=" + check + ", state=" + state + ", detail='" + detail
                    + "', remediation='" + remediation + "'}";
        }
    }

    /** The three results, in display order. */
    public static final class Report {

        private final List<Result> results;

        private Report(List<Result> results) {
            this.results = Collections.unmodifiableList(new ArrayList<>(results));
        }

        /** @return the three results, in display order */
        public List<Result> results() {
            return results;
        }

        /**
         * Looks up one check.
         *
         * @param check the check to look up
         * @return its result, never {@code null}
         */
        public Result result(Check check) {
            Objects.requireNonNull(check, "check");
            for (Result result : results) {
                if (result.check() == check) {
                    return result;
                }
            }
            throw new IllegalStateException("missing preflight result for " + check);
        }

        /** @return whether Termux is installed and visible */
        public boolean isTermuxInstalled() {
            return result(Check.TERMUX_INSTALLED).ok();
        }

        /** @return whether this app holds the RUN_COMMAND permission */
        public boolean hasRunCommandPermission() {
            return result(Check.RUN_COMMAND_PERMISSION).ok();
        }

        /** @return whether allow-external-apps is known to be disabled */
        public boolean isAllowExternalAppsMissing() {
            return result(Check.ALLOW_EXTERNAL_APPS).state() == State.MISSING;
        }

        /** @return whether allow-external-apps could not be read */
        public boolean isAllowExternalAppsUnknown() {
            return result(Check.ALLOW_EXTERNAL_APPS).state() == State.UNKNOWN;
        }

        /**
         * Whether the flow may send a command.
         *
         * <p>A missing install or permission is a hard stop. An unknown
         * allow-external-apps setting is not: the app cannot read Termux's
         * private file, and the first command is the honest test. A setting the
         * host reports as disabled is a hard stop because the command will be
         * refused.
         *
         * @return {@code true} when a command may be attempted
         */
        public boolean canRunCommands() {
            return hasTermuxAccess() && !isAllowExternalAppsMissing();
        }

        /**
         * Whether Termux can be asked to run a command, whatever
         * allow-external-apps is known to say.
         *
         * <p>A refused setting is the one thing a command can disprove, so the
         * check that settles a repair is allowed to run while the setting is
         * known to be off; without that the app could never find out that the
         * repair worked.
         *
         * @return whether Termux is installed and the RUN_COMMAND permission is
         *     held
         */
        public boolean hasTermuxAccess() {
            return isTermuxInstalled() && hasRunCommandPermission();
        }

        /**
         * Every result that did not pass, in display order.
         *
         * @return an unmodifiable list, possibly empty
         */
        public List<Result> problems() {
            List<Result> problems = new ArrayList<>();
            for (Result result : results) {
                if (!result.ok()) {
                    problems.add(result);
                }
            }
            return Collections.unmodifiableList(problems);
        }

        /**
         * A single sentence naming the first blocking problem.
         *
         * @return the explanation, or an empty string when nothing is blocked
         */
        public String blockingSummary() {
            for (Result result : results) {
                if (result.state() == State.MISSING) {
                    return result.detail()
                            + (result.remediation().isEmpty()
                                    ? "" : " " + result.remediation());
                }
            }
            return "";
        }

        @Override
        public String toString() {
            return "Report{results=" + results + "}";
        }
    }

    private final Probes probes;

    /**
     * Creates a preflight.
     *
     * @param probes the device probes; tests inject a fake
     */
    public TermuxPreflight(Probes probes) {
        this.probes = Objects.requireNonNull(probes, "probes");
    }

    /**
     * Runs all three checks.
     *
     * <p>A probe that throws is treated as a missing or unknown answer rather
     * than crashing the screen. A broken package manager must not take the app
     * down before it can explain itself.
     *
     * @return the report, never {@code null}
     */
    /** Confirmed by a command that Termux actually ran. */
    private volatile boolean allowExternalAppsConfirmed;

    /** Refused by Termux, which names allow-external-apps when it is off. */
    private volatile boolean allowExternalAppsRefused;

    /**
     * Records that Termux ran a command for this app.
     *
     * <p>Termux refuses RUN_COMMAND unless allow-external-apps is enabled, so a
     * command that ran is proof of the setting even though its file cannot be
     * read. This settles only an UNKNOWN probe; a host that reports the setting
     * as disabled stays authoritative.
     */
    public void confirmAllowExternalApps() {
        allowExternalAppsRefused = false;
        allowExternalAppsConfirmed = true;
    }

    /**
     * Records that Termux refused a command for want of allow-external-apps.
     *
     * <p>Termux names the setting in its refusal, so a refusal is proof it is
     * disabled, just as a command that ran is proof it is enabled. Without this
     * the setting would stay UNKNOWN after a refusal and the readiness card
     * would keep its ready mark while every command was being refused. This
     * settles only an UNKNOWN probe; a host that reports the setting stays
     * authoritative.
     */
    public void refuseAllowExternalApps() {
        allowExternalAppsConfirmed = false;
        allowExternalAppsRefused = true;
    }

    public Report check() {
        List<Result> results = new ArrayList<>(3);

        boolean installed;
        String installDetail;
        try {
            installed = probes.isTermuxInstalled();
            installDetail = installed
                    ? "Termux is installed."
                    : "Termux is not installed or is not visible to this app.";
        } catch (RuntimeException failed) {
            installed = false;
            installDetail = "Termux could not be queried: " + describe(failed) + ".";
        }
        results.add(new Result(
                Check.TERMUX_INSTALLED,
                installed ? State.OK : State.MISSING,
                installDetail,
                installed ? "" : "Install Termux from F-Droid (com.termux), then open this app again."));

        boolean permission = false;
        boolean permissionUnknown = !installed;
        String permissionDetail;
        String permissionRemediation;
        if (!installed) {
            permissionDetail = "Termux is not installed, so its RUN_COMMAND permission cannot be held.";
            permissionRemediation = "Install Termux first.";
        } else {
            String probeFailure = null;
            try {
                permission = probes.isRunCommandPermissionGranted();
            } catch (RuntimeException failed) {
                probeFailure = describe(failed);
                permissionUnknown = true;
            }
            if (probeFailure != null) {
                permissionDetail = "The RUN_COMMAND permission could not be queried: "
                        + probeFailure + ".";
                permissionRemediation = permissionRemediation();
            } else if (permission) {
                permissionDetail = "Termux RUN_COMMAND permission is granted.";
                permissionRemediation = "";
            } else {
                permissionDetail = "Termux RUN_COMMAND permission is not granted.";
                permissionRemediation = permissionRemediation();
            }
        }
        results.add(new Result(
                Check.RUN_COMMAND_PERMISSION,
                permissionUnknown ? State.UNKNOWN : permission ? State.OK : State.MISSING,
                permissionDetail,
                permissionRemediation));

        AllowExternalApps allowExternalApps;
        String externalDetail;
        try {
            allowExternalApps = probes.allowExternalApps();
            if (allowExternalApps == null) {
                allowExternalApps = AllowExternalApps.UNKNOWN;
            }
        } catch (RuntimeException failed) {
            allowExternalApps = AllowExternalApps.UNKNOWN;
        }
        boolean confirmed = allowExternalAppsConfirmed
                && allowExternalApps == AllowExternalApps.UNKNOWN;
        if (confirmed) {
            allowExternalApps = AllowExternalApps.ALLOWED;
        }
        State externalState;
        switch (allowExternalApps) {
            case ALLOWED:
                externalState = State.OK;
                externalDetail = confirmed
                        ? "allow-external-apps is enabled: Termux ran a command."
                        : "allow-external-apps is reported as enabled.";
                break;
            case NOT_ALLOWED:
                externalState = State.MISSING;
                externalDetail = "allow-external-apps is reported as disabled.";
                break;
            case UNKNOWN:
            default:
                if (allowExternalAppsRefused) {
                    externalState = State.MISSING;
                    externalDetail =
                            "Termux refused a command because allow-external-apps is disabled.";
                } else {
                    externalState = State.UNKNOWN;
                    externalDetail =
                            "allow-external-apps cannot be read from Termux's private files.";
                }
                break;
        }
        results.add(new Result(
                Check.ALLOW_EXTERNAL_APPS,
                externalState,
                externalDetail,
                externalState == State.OK ? "" : allowExternalAppsRemediation()));

        return new Report(results);
    }

    private static String permissionRemediation() {
        return "Tap Grant Termux permission, or allow "
                + TermuxContract.PERMISSION_RUN_COMMAND
                + " for this app in Android Settings.";
    }

    private static String allowExternalAppsRemediation() {
        return "If Termux refuses the first command, run this inside Termux: "
                + TermuxContract.ALLOW_EXTERNAL_APPS_COMMAND + ".";
    }

    private static String describe(RuntimeException failed) {
        String message = failed.getMessage();
        return message == null || message.trim().isEmpty()
                ? failed.getClass().getSimpleName()
                : message;
    }
}
