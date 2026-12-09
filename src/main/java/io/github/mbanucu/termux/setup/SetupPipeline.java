/*
 * Copyright (C) 2026 MBanucu
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.mbanucu.termux.setup;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * The setup pipeline, derived from the facts the flow already holds.
 *
 * <p>It presents the setup the way a CI run presents its steps: the two Termux
 * prerequisites, the private allow-external-apps setting, the install command
 * and the read-only status check, each with a state and, when a command ran, its
 * duration. The pipeline is a view, not a second source of truth: the preflight
 * report, the parsed {@link SetupStatus} and the flow's {@link CommandRun}
 * history are its only inputs.
 *
 * <p>Nothing here is Android-specific and nothing names an agent. The activity
 * supplies the labels; this class supplies the step ids and the states.
 */
public final class SetupPipeline {

    /** The state of one step or of the whole pipeline. */
    public enum State {
        /** The step passed. */
        SUCCESS,
        /** The step failed. */
        FAILURE,
        /** A command for the step is running. */
        RUNNING,
        /** The step has not run yet. */
        PENDING,
        /** The facts are not known yet. */
        UNKNOWN,
        /** The user stopped listening before the command finished. */
        INTERRUPTED
    }

    /** Stable ids for the five steps, in display order. */
    public static final String STEP_TERMUX = "termux";
    public static final String STEP_PERMISSION = "permission";
    public static final String STEP_ALLOW_EXTERNAL_APPS = "allow-external-apps";
    public static final String STEP_INSTALL = "install";
    public static final String STEP_VERIFY = "verify";

    /** One step of the pipeline. */
    public static final class Step {

        private final String id;
        private final State state;
        private final String detail;
        private final long durationMillis;

        private Step(String id, State state, String detail, long durationMillis) {
            this.id = id;
            this.state = state;
            this.detail = detail == null ? "" : detail;
            this.durationMillis = durationMillis;
        }

        /** @return the stable step id */
        public String id() {
            return id;
        }

        /** @return the step state */
        public State state() {
            return state;
        }

        /** @return a short explanation, or an empty string */
        public String detail() {
            return detail;
        }

        /** @return the command duration in milliseconds, or {@code -1} when none ran */
        public long durationMillis() {
            return durationMillis;
        }

        @Override
        public String toString() {
            return "Step{id='" + id + "', state=" + state + ", duration=" + durationMillis + "}";
        }
    }

    private final List<Step> steps;
    private final State overall;
    private final long durationMillis;

    private SetupPipeline(List<Step> steps, State overall) {
        this.steps = Collections.unmodifiableList(new ArrayList<>(steps));
        this.overall = overall;
        long total = 0L;
        for (Step step : steps) {
            if (step.durationMillis() > 0L) {
                total += step.durationMillis();
            }
        }
        this.durationMillis = total;
    }

    /**
     * Builds the pipeline from the current flow facts.
     *
     * <p>Every argument may be {@code null} before the corresponding screen has
     * run: a missing report makes the readiness steps unknown, a missing status
     * leaves the install and verify steps pending, and an empty run map means no
     * command has been sent in this flow.
     *
     * @param preflight the last readiness report, or {@code null}
     * @param status the last parsed status, or {@code null}
     * @param runs the flow's last attempt per command purpose, or {@code null}
     * @return the pipeline, never {@code null}
     */
    public static SetupPipeline from(TermuxPreflight.Report preflight, SetupStatus status,
            Map<Command.Purpose, CommandRun> runs) {
        Map<Command.Purpose, CommandRun> attempts = runs == null
                ? Collections.emptyMap() : runs;
        List<Step> steps = new ArrayList<>(5);
        steps.add(readinessStep(preflight, TermuxPreflight.Check.TERMUX_INSTALLED,
                STEP_TERMUX));
        steps.add(readinessStep(preflight, TermuxPreflight.Check.RUN_COMMAND_PERMISSION,
                STEP_PERMISSION));
        steps.add(readinessStep(preflight, TermuxPreflight.Check.ALLOW_EXTERNAL_APPS,
                STEP_ALLOW_EXTERNAL_APPS));
        steps.add(installStep(status, attempts.get(Command.Purpose.INSTALL)));
        steps.add(verifyStep(status, attempts.get(Command.Purpose.CHECK)));
        return new SetupPipeline(steps, overallState(preflight, status, steps));
    }

    /** @return the five steps, in display order, never {@code null} */
    public List<Step> steps() {
        return steps;
    }

    /** @return the combined state */
    public State overall() {
        return overall;
    }

    /** @return the sum of the known command durations, or {@code 0} when none ran */
    public long durationMillis() {
        return durationMillis;
    }

    /**
     * Looks up one step.
     *
     * @param id the stable step id
     * @return the step, or {@code null} when the id is unknown
     */
    public Step step(String id) {
        if (id == null) {
            return null;
        }
        for (Step step : steps) {
            if (id.equals(step.id())) {
                return step;
            }
        }
        return null;
    }

    private static Step readinessStep(TermuxPreflight.Report report,
            TermuxPreflight.Check check, String id) {
        if (report == null) {
            return new Step(id, State.UNKNOWN, "", -1L);
        }
        TermuxPreflight.Result result = report.result(check);
        switch (result.state()) {
            case OK:
                return new Step(id, State.SUCCESS, "", -1L);
            case MISSING:
                return new Step(id, State.FAILURE, problem(result), -1L);
            case UNKNOWN:
            default:
                return new Step(id, State.UNKNOWN, problem(result), -1L);
        }
    }

    private static Step installStep(SetupStatus status, CommandRun run) {
        if (run != null) {
            if (run.isAbandoned()) {
                return new Step(STEP_INSTALL, State.INTERRUPTED,
                        "Stopped listening. The install may still be running in Termux.", -1L);
            }
            if (run.running()) {
                return new Step(STEP_INSTALL, State.RUNNING, "", -1L);
            }
            CommandResult result = run.result();
            if (result != null && result.success()) {
                return new Step(STEP_INSTALL, State.SUCCESS, "", run.durationMillis());
            }
            return new Step(STEP_INSTALL, State.FAILURE, problem(result),
                    run.durationMillis());
        }
        if (status != null && status.installed()) {
            return new Step(STEP_INSTALL, State.SUCCESS, "Already installed.", -1L);
        }
        return new Step(STEP_INSTALL, State.PENDING,
                status == null ? "" : "Not installed.", -1L);
    }

    private static Step verifyStep(SetupStatus status, CommandRun run) {
        if (run != null) {
            if (run.isAbandoned()) {
                return new Step(STEP_VERIFY, State.INTERRUPTED,
                        "Stopped listening. The check may still be running in Termux.", -1L);
            }
            if (run.running()) {
                return new Step(STEP_VERIFY, State.RUNNING, "", -1L);
            }
            CommandResult result = run.result();
            boolean installed = status != null && status.installed();
            boolean success = result != null && result.success() && installed;
            return new Step(STEP_VERIFY, success ? State.SUCCESS : State.FAILURE,
                    success ? statusDetail(status) : problem(status, result),
                    run.durationMillis());
        }
        if (status != null) {
            return new Step(STEP_VERIFY,
                    status.installed() ? State.SUCCESS : State.FAILURE,
                    status.installed() ? statusDetail(status) : problem(status, null), -1L);
        }
        return new Step(STEP_VERIFY, State.PENDING, "", -1L);
    }

    private static State overallState(TermuxPreflight.Report preflight, SetupStatus status,
            List<Step> steps) {
        boolean running = false;
        boolean failure = false;
        boolean interrupted = false;
        for (Step step : steps) {
            switch (step.state()) {
                case RUNNING:
                    running = true;
                    break;
                case FAILURE:
                    failure = true;
                    break;
                case INTERRUPTED:
                    interrupted = true;
                    break;
                default:
                    break;
            }
        }
        if (running) {
            return State.RUNNING;
        }
        if (failure) {
            return State.FAILURE;
        }
        if (interrupted) {
            return State.INTERRUPTED;
        }
        if (status != null && status.installed()) {
            return State.SUCCESS;
        }
        if (preflight == null && status == null) {
            return State.UNKNOWN;
        }
        return State.PENDING;
    }

    private static String statusDetail(SetupStatus status) {
        if (status == null) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        if (status.version() != null && !status.version().trim().isEmpty()) {
            parts.add("Version " + status.version());
        }
        if (status.packageState() != null && !status.packageState().trim().isEmpty()) {
            parts.add("Package " + status.packageState());
        }
        if (status.runtimeState() != null && !status.runtimeState().trim().isEmpty()) {
            parts.add("Runtime " + status.runtimeState());
        }
        if (status.lastError() != null && !status.lastError().trim().isEmpty()) {
            return status.lastError();
        }
        if (parts.isEmpty()) {
            return "Installed.";
        }
        StringBuilder detail = new StringBuilder();
        for (String part : parts) {
            if (detail.length() > 0) {
                detail.append(" \u00b7 ");
            }
            detail.append(part);
        }
        return detail.toString();
    }

    private static String problem(SetupStatus status, CommandResult result) {
        if (result != null) {
            String detail = problem(result);
            if (!detail.isEmpty()) {
                return detail;
            }
        }
        if (status != null && status.lastError() != null
                && !status.lastError().trim().isEmpty()) {
            return status.lastError();
        }
        return "Not installed.";
    }

    private static String problem(TermuxPreflight.Result result) {
        StringBuilder value = new StringBuilder(result.detail());
        if (!result.remediation().isEmpty()) {
            if (value.length() > 0) {
                value.append(' ');
            }
            value.append(result.remediation());
        }
        return value.toString();
    }

    private static String problem(CommandResult result) {
        if (result == null) {
            return "";
        }
        if (result.error() != null && !result.error().trim().isEmpty()) {
            return result.error();
        }
        if (result.success()) {
            return "";
        }
        // The first output line is what the command itself said; an exit code
        // alone tells the user nothing they can act on.
        for (String line : result.output().replace("\r\n", "\n").replace('\r', '\n')
                .split("\n")) {
            if (!line.trim().isEmpty()) {
                return "Command failed: " + line.trim();
            }
        }
        return "Command failed: exit code " + result.exitCode();
    }

}
